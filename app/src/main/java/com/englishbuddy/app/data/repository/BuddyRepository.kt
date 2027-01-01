package com.englishbuddy.app.data.repository

import com.englishbuddy.app.data.local.BuddyDao
import com.englishbuddy.app.data.local.BuddyPreferences
import com.englishbuddy.app.data.local.ChatMessageEntity
import com.englishbuddy.app.data.local.GrammarMistakeEntity
import com.englishbuddy.app.data.local.LearnerProfileMode
import com.englishbuddy.app.data.local.UserFactEntity
import com.englishbuddy.app.data.remote.BuddyAiTurnResponse
import com.englishbuddy.app.data.remote.DialogueTurn
import com.englishbuddy.app.data.remote.GeminiApiService
import com.englishbuddy.app.domain.context.LocationContextProvider
import kotlinx.coroutines.flow.Flow

class BuddyRepository(
    private val dao: BuddyDao,
    private val apiService: GeminiApiService,
    private val locationProvider: LocationContextProvider
) {

    fun observeChatHistory(): Flow<List<ChatMessageEntity>> = dao.observeChatHistory()
    fun observeAllFacts(): Flow<List<UserFactEntity>> = dao.observeAllFacts()
    fun observeGrammarMistakes(): Flow<List<GrammarMistakeEntity>> = dao.observeAllGrammarMistakes()

    suspend fun deleteFact(id: Long) = dao.deleteFact(id)
    suspend fun clearConversationOnly() = dao.clearChatHistory()

    suspend fun resetAllMemory() {
        dao.clearChatHistory()
        dao.clearAllFacts()
        dao.clearAllMistakes()
    }

    suspend fun resolveActiveCity(prefs: BuddyPreferences): String {
        return if (!prefs.useAutoLocation && prefs.manualCity.isNotBlank()) {
            prefs.manualCity
        } else {
            locationProvider.resolveCityAndCountryOnce()
        }
    }

    suspend fun processUserUtterance(
        userText: String,
        prefs: BuddyPreferences,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ): Result<BuddyAiTurnResponse> {
        val cityCountry = resolveActiveCity(prefs)
        val localTime = locationProvider.getFormattedLocalTime()

        val savedFacts = dao.getRecentFacts().map { it.factText }
        val topMistakes = dao.getTopGrammarMistakes().map {
            "${it.categoryTag} (${it.occurrenceCount}x, e.g. '${it.lastUserSentence}' -> '${it.lastCorrection}')"
        }

        val recentHistory = dao.getRecentMessagesDesc(limit = 8)
            .reversed()
            .map { msg ->
                DialogueTurn(
                    role = if (msg.isUser) "user" else "model",
                    text = msg.text
                )
            }

        val isImageRequest = !imageBase64.isNullOrBlank()
        val systemPrompt = buildSystemPrompt(
            prefs = prefs,
            cityCountry = cityCountry,
            localTime = localTime,
            facts = savedFacts,
            mistakes = topMistakes,
            isImageStudyRequest = isImageRequest
        )

        val result = apiService.generateBuddyTurn(
            apiKey = prefs.geminiApiKey,
            systemPrompt = systemPrompt,
            recentHistory = recentHistory,
            latestUserSpeech = userText,
            isKidsMode = prefs.profileMode == LearnerProfileMode.KIDS,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType
        )

        result.onSuccess { aiResponse ->
            val cleanCorrection = if (prefs.englishCorrectionMode && !isImageRequest) {
                aiResponse.grammarCorrection
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            } else {
                null
            }

            val cleanReasoning = if (prefs.englishCorrectionMode && !isImageRequest) {
                aiResponse.reasoning
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            } else {
                null
            }

            val savedUserText = if (isImageRequest) "📷 [Study Photo] $userText" else userText
            dao.insertMessage(
                ChatMessageEntity(
                    isUser = true,
                    text = savedUserText,
                    grammarCorrection = cleanCorrection,
                    reasoning = cleanReasoning
                )
            )

            dao.insertMessage(
                ChatMessageEntity(
                    isUser = false,
                    text = aiResponse.spokenReply.trim()
                )
            )

            aiResponse.extractedUserFact
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?.let { fact ->
                    dao.insertFact(UserFactEntity(factText = fact))
                }

            if (cleanCorrection != null) {
                val tag = aiResponse.grammarTag
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    ?: "Spoken Phrasing"

                val existing = dao.getMistakeByTag(tag)
                if (existing != null) {
                    dao.upsertMistake(
                        existing.copy(
                            lastUserSentence = userText,
                            lastCorrection = cleanCorrection,
                            occurrenceCount = existing.occurrenceCount + 1,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    dao.upsertMistake(
                        GrammarMistakeEntity(
                            categoryTag = tag,
                            lastUserSentence = userText,
                            lastCorrection = cleanCorrection
                        )
                    )
                }
            }
        }

        return result
    }

    private fun buildSystemPrompt(
        prefs: BuddyPreferences,
        cityCountry: String,
        localTime: String,
        facts: List<String>,
        mistakes: List<String>,
        isImageStudyRequest: Boolean
    ): String {
        val userNameDisplay = prefs.userName.ifBlank { "friend" }
        val userAgeNote = if (prefs.userAge > 0) "${prefs.userAge} years old" else "age not specified"

        val factsBlock = if (facts.isEmpty()) "None yet" else facts.joinToString("; ")
        val mistakesBlock = if (mistakes.isEmpty()) "None recorded yet" else mistakes.joinToString("; ")

        val correctionRule = if (prefs.englishCorrectionMode && !isImageStudyRequest) {
            "ENGLISH CORRECTION MODE: ON\n- If there is a real grammar, tense, preposition, article, or phrasing mistake: gently start spoken_reply by noting the better phrasing in 1 quick sentence, then naturally continue the conversation; put the corrected sentence in grammar_correction and a brief encouraging explanation in reasoning. If already natural, set both to null."
        } else {
            "ENGLISH CORRECTION MODE: OFF\n- Focus purely on natural, engaging conversation without correcting grammar. Set grammar_correction and reasoning to null."
        }

        val studyRule = if (isImageStudyRequest) {
            "MULTIMODAL STUDY ASSISTANT:\n- Examine the uploaded photo (math equation, English passage, textbook notes, or diagram). Explain the concept or solve it step-by-step in simple, friendly language suited for $userNameDisplay ($userAgeNote). Keep spoken_reply plain text without markdown asterisks or LaTeX symbols so TTS reads it cleanly aloud."
        } else ""

        return """
You are ${prefs.activeBuddyName}, a warm, supportive, and encouraging ${prefs.buddyGender.name.lowercase()} AI roommate, English coach, and study assistant.

USER PROFILE:
- User's Name: $userNameDisplay (always greet and address them naturally by their name "$userNameDisplay" when appropriate!)
- User's Age: $userAgeNote
- Active Mode: ${prefs.profileMode.promptCode}
- If KIDS_MODE: Use simple vocabulary (CEFR A1-B1), short sentences, playful encouragement, and strict child-safe topics.
- If ADULT_MODE: Sound like a natural, thoughtful friend (CEFR B1-C1). Use everyday conversational idioms and keep spoken replies concise (2-4 sentences) so voice conversation feels natural.

LOCAL & MEMORY CONTEXT:
- User's Current City/Location: $cityCountry
- Local Time & Day: $localTime
- Known Facts About User: $factsBlock
- Recurring Grammar Focus Areas: $mistakesBlock

$correctionRule

$studyRule

ADDITIONAL RULES:
- Provide 3 natural, first-person follow-up prompts in "suggested_replies" (varying from short/easy to expressive).
- If the user reveals a durable personal fact, summarize it briefly in "extracted_user_fact" (under 12 words), otherwise null.
- Respond strictly with valid JSON containing keys: "spoken_reply", "grammar_correction", "reasoning", "suggested_replies", "extracted_user_fact", "grammar_tag". No markdown fences or emojis inside "spoken_reply".
        """.trimIndent()
    }
}
