package com.englishbuddy.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BuddyAiTurnResponse(
    @SerialName("spoken_reply")
    val spokenReply: String,
    @SerialName("grammar_correction")
    val grammarCorrection: String? = null,
    @SerialName("reasoning")
    val reasoning: String? = null,
    @SerialName("suggested_replies")
    val suggestedReplies: List<String> = emptyList(),
    @SerialName("extracted_user_fact")
    val extractedUserFact: String? = null,
    @SerialName("grammar_tag")
    val grammarTag: String? = null
)
