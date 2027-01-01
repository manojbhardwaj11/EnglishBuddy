package com.englishbuddy.app.data.remote

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class DialogueTurn(
    val role: String,
    val text: String
)

class GeminiApiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val requestMutex = Mutex()
    private var lastRequestElapsedMs = 0L
    private val minTurnIntervalMs = 2_200L

    // Active 2027 Google AI Studio Free-Tier multimodal models (billing not required)
    private val candidateModels = listOf(
        "gemini-3.5-flash-lite",
        "gemini-4-hydrogen",
        "gemini-3.8-flash"
    )

    suspend fun generateBuddyTurn(
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<DialogueTurn>,
        latestUserSpeech: String,
        isKidsMode: Boolean,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ): Result<BuddyAiTurnResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Missing free Gemini API Key. Open Settings (top-right gear) or set GEMINI_API_KEY in local.properties.")
            )
        }

        requestMutex.withLock {
            val elapsed = SystemClock.elapsedRealtime() - lastRequestElapsedMs
            if (elapsed in 0 until minTurnIntervalMs) {
                delay(minTurnIntervalMs - elapsed)
            }
            lastRequestElapsedMs = SystemClock.elapsedRealtime()
        }

        runCatching {
            val requestPayload = buildRequestPayload(
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                latestUserSpeech = latestUserSpeech,
                isKidsMode = isKidsMode,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType
            )

            executeWithRetryAndFallback(cleanKey, requestPayload)
        }
    }

    private suspend fun executeWithRetryAndFallback(
        apiKey: String,
        payload: JsonObject
    ): BuddyAiTurnResponse {
        var activeModelIndex = 0
        var attempt = 0
        val maxAttempts = 3
        var backoffMs = 1_800L
        var lastException: Exception? = null

        while (attempt < maxAttempts) {
            val model = candidateModels[activeModelIndex]
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            try {
                val parsed = client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()

                    if (response.code == 404 && activeModelIndex + 1 < candidateModels.size) {
                        activeModelIndex++
                        null
                    } else if (response.code == 429 || response.code == 503) {
                        throw RateLimitRetryException(
                            "Free-tier rate limit reached (HTTP ${response.code}). Slowing down briefly..."
                        )
                    } else if (!response.isSuccessful) {
                        val friendlyMessage = when (response.code) {
                            400, 403 -> "Invalid Gemini API key or permission error (HTTP ${response.code}). Verify your Google AI Studio key."
                            else -> "Gemini API error (HTTP ${response.code}). Please check your connection."
                        }
                        throw IOException(friendlyMessage)
                    } else {
                        parseStructuredResponseSafely(rawBody)
                    }
                }

                if (parsed != null) return parsed
            } catch (retryEx: RateLimitRetryException) {
                lastException = retryEx
                attempt++
                if (attempt < maxAttempts) {
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
        }

        throw lastException ?: IOException("Unable to reach AI Buddy right now. Please try again in a few seconds.")
    }

    private fun parseStructuredResponseSafely(rawBody: String): BuddyAiTurnResponse {
        val rootObj = json.parseToJsonElement(rawBody).jsonObject
        val candidate = rootObj["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw IOException("AI safety filter blocked that response. Try rephrasing gently!")

        val rawText = candidate["content"]
            ?.jsonObject?.get("parts")
            ?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("text")
            ?.jsonPrimitive?.content
            ?.trim()
            ?: throw IOException("Empty reply from AI Buddy.")

        val firstBrace = rawText.indexOf('{')
        val lastBrace = rawText.lastIndexOf('}')
        val jsonSlice = if (firstBrace != -1 && lastBrace > firstBrace) {
            rawText.substring(firstBrace, lastBrace + 1)
        } else {
            rawText
        }

        return runCatching {
            json.decodeFromString<BuddyAiTurnResponse>(jsonSlice)
        }.getOrElse {
            val fallbackSpoken = rawText
                .replace(Regex("""[{}\[\]"]"""), " ")
                .substringAfter("spoken_reply", "Could you tell me a little more about that?")
                .removePrefix(":")
                .substringBefore("grammar_correction")
                .trim()
                .ifBlank { "I caught that! Tell me a little more." }

            BuddyAiTurnResponse(
                spokenReply = fallbackSpoken.take(280),
                suggestedReplies = listOf(
                    "Sure, let me explain more.",
                    "Can we try another topic?",
                    "How did my English sound just now?"
                )
            )
        }
    }

    private fun buildRequestPayload(
        systemPrompt: String,
        recentHistory: List<DialogueTurn>,
        latestUserSpeech: String,
        isKidsMode: Boolean,
        imageBase64: String?,
        imageMimeType: String
    ): JsonObject {
        val safetyThreshold = if (isKidsMode) "BLOCK_LOW_AND_ABOVE" else "BLOCK_MEDIUM_AND_ABOVE"

        return buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt) })
                }
            }

            putJsonArray("contents") {
                recentHistory.forEach { turn ->
                    add(buildJsonObject {
                        put("role", if (turn.role == "user") "user" else "model")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", turn.text) })
                        }
                    })
                }
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        if (!imageBase64.isNullOrBlank()) {
                            add(buildJsonObject {
                                putJsonObject("inlineData") {
                                    put("mimeType", imageMimeType)
                                    put("data", imageBase64)
                                }
                            })
                        }
                        add(buildJsonObject { put("text", latestUserSpeech) })
                    }
                })
            }

            putJsonArray("safetySettings") {
                listOf(
                    "HARM_CATEGORY_HARASSMENT",
                    "HARM_CATEGORY_HATE_SPEECH",
                    "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                    "HARM_CATEGORY_DANGEROUS_CONTENT"
                ).forEach { category ->
                    add(buildJsonObject {
                        put("category", category)
                        put("threshold", safetyThreshold)
                    })
                }
            }

            putJsonObject("generationConfig") {
                put("temperature", 0.65)
                put("maxOutputTokens", 950)
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("spoken_reply") { put("type", "STRING") }
                        putJsonObject("grammar_correction") {
                            put("type", "STRING")
                            put("nullable", true)
                        }
                        putJsonObject("reasoning") {
                            put("type", "STRING")
                            put("nullable", true)
                        }
                        putJsonObject("suggested_replies") {
                            put("type", "ARRAY")
                            putJsonObject("items") { put("type", "STRING") }
                        }
                        putJsonObject("extracted_user_fact") {
                            put("type", "STRING")
                            put("nullable", true)
                        }
                        putJsonObject("grammar_tag") {
                            put("type", "STRING")
                            put("nullable", true)
                        }
                    }
                    put("required", buildJsonArray {
                        add("spoken_reply")
                        add("suggested_replies")
                    })
                }
            }
        }
    }

    private class RateLimitRetryException(message: String) : IOException(message)
}
