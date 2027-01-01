package com.englishbuddy.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "user_facts",
    indices = [Index(value = ["factText"], unique = true)]
)
data class UserFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val factText: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "grammar_mistakes",
    indices = [Index(value = ["categoryTag"], unique = true)]
)
data class GrammarMistakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryTag: String,
    val lastUserSentence: String,
    val lastCorrection: String,
    val occurrenceCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val grammarCorrection: String? = null,
    val reasoning: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
