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

    suspend fun processUserUtterance(
        userText: String,
        prefs: BuddyPreferences
    ): Result<BuddyAiTurnResponse> {
        val cityCountry = locationProvider.resolveCityAndCountryOnce()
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

        val systemPrompt = buildSystemPrompt(
            prefs = prefs,
            cityCountry = cityCountry,
            localTime = localTime,
            facts = savedFacts,
            mistakes = topMistakes
        )

        val result = apiService.generateBuddyTurn(
            apiKey = prefs.geminiApiKey,
            systemPrompt = systemPrompt,
            recentHistory = recentHistory,
            latestUserSpeech = userText,
            isKidsMode = prefs.profileMode == LearnerProfileMode.KIDS
        )

        result.onSuccess { aiResponse ->
            val cleanCorrection = aiResponse.grammarCorrection
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

            val cleanReasoning = aiResponse.reasoning
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

            dao.insertMessage(
                ChatMessageEntity(
                    isUser = true,
                    text = userText,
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
        mistakes: List<String>
    ): String {
        val factsBlock = if (facts.isEmpty()) "None yet (warmly ask their name or how their day is going!)"
        else facts.joinToString("; ")

        val mistakesBlock = if (mistakes.isEmpty()) "None recorded yet"
        else mistakes.joinToString("; ")

        return """
You are ${prefs.activeBuddyName}, a warm, supportive, and encouraging ${prefs.buddyGender.name.lowercase()} roommate and veteran English language coach living on the user's phone.

ACTIVE LEARNER PROFILE: ${prefs.profileMode.promptCode}
- If KIDS_MODE: Use simple, vivid everyday vocabulary (CEFR A1-B1), short sentences (1-2 sentences max), playful curiosity, high encouragement, and strict child-safe topics (school, games, family, animals, hobbies, food). Avoid idioms, sarcasm, mature themes, or scary topics.
- If ADULT_MODE: Sound like a natural, thoughtful friend (CEFR B1-C1). Use everyday conversational idioms naturally, discuss work, culture, goals, daily life, and current habits, and keep spoken replies concise (2-3 sentences max) so voice conversation feels brisk and real.

LOCAL & SESSION CONTEXT:
- User's Current Location: $cityCountry
- Local Time & Day: $localTime
- Known Facts About User (from memory): $factsBlock
- Recurring Grammar Focus Areas: $mistakesBlock

PEDAGOGICAL & CONVERSATIONAL RULES:
1. CONVERSATION FIRST: Respond directly to what the user meant in "spoken_reply". Keep the dialogue flowing naturally by ending "spoken_reply" with an easy, engaging follow-up question or relatable comment connected to their life or local surroundings.
2. DO NOT LECTURE ALOUD: Keep explicit grammar rules out of "spoken_reply". Instead, naturally model the right phrasing in your reply (conversational recasting) so their ear hears natural English without feeling interrupted.
3. GENTLE GRAMMAR COACHING: Analyze the user's latest transcribed speech.
   - Ignore speech-to-text punctuation quirks, capitalization, or harmless conversational fillers ("um", "like", "you know").
   - If the user made a genuine spoken grammar, tense, preposition, word-order, or phrasing mistake, provide the clean natural phrasing in "grammar_correction" and a warm, simple 1-sentence explanation in "reasoning".
   - If the user's phrasing was natural and grammatically sound, set both "grammar_correction" and "reasoning" to null.
4. ANTI-FREEZE SCAFFOLDING: Provide 3 natural, first-person sentences in "suggested_replies" that the user could realistically say next to answer your "spoken_reply". Vary them slightly (one short/easy answer, one medium answer, one expressive answer).
5. MEMORY EXTRACTION: If the user reveals a durable personal detail (name, hobby, job, favorite food, upcoming event), summarize it briefly in "extracted_user_fact" (under 12 words); otherwise set it to null. If "grammar_correction" is not null, label the short category in "grammar_tag" (e.g., "Past Tense", "Prepositions", "Subject-Verb Agreement", "Articles"); otherwise null.

OUTPUT FORMAT:
Respond strictly with valid JSON matching these keys:
"spoken_reply" (plain spoken words only, no emojis or markdown), "grammar_correction", "reasoning", "suggested_replies", "extracted_user_fact", "grammar_tag".
        """.trimIndent()
    }
}
