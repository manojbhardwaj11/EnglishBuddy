package com.englishbuddy.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface BuddyDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFact(fact: UserFactEntity)

    @Query("SELECT * FROM user_facts ORDER BY createdAt DESC LIMIT 15")
    suspend fun getRecentFacts(): List<UserFactEntity>

    @Query("SELECT * FROM user_facts ORDER BY createdAt DESC")
    fun observeAllFacts(): Flow<List<UserFactEntity>>

    @Query("DELETE FROM user_facts WHERE id = :factId")
    suspend fun deleteFact(factId: Long)

    @Query("SELECT * FROM grammar_mistakes WHERE categoryTag = :tag LIMIT 1")
    suspend fun getMistakeByTag(tag: String): GrammarMistakeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMistake(mistake: GrammarMistakeEntity)

    @Query("SELECT * FROM grammar_mistakes ORDER BY occurrenceCount DESC, updatedAt DESC LIMIT 5")
    suspend fun getTopGrammarMistakes(): List<GrammarMistakeEntity>

    @Query("SELECT * FROM grammar_mistakes ORDER BY occurrenceCount DESC")
    fun observeAllGrammarMistakes(): Flow<List<GrammarMistakeEntity>>

    @Insert
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessagesDesc(limit: Int = 8): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeChatHistory(): Flow<List<ChatMessageEntity>>

    // FIFO cleanup: delete oldest messages older than cutoff timestamp
    @Query("DELETE FROM chat_messages WHERE timestamp < :cutoffTimestampMs")
    suspend fun purgeMessagesOlderThan(cutoffTimestampMs: Long): Int

    @Query("SELECT COUNT(*) FROM chat_messages")
    suspend fun getMessageCount(): Int

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatHistory()

    @Query("DELETE FROM user_facts")
    suspend fun clearAllFacts()

    @Query("DELETE FROM grammar_mistakes")
    suspend fun clearAllMistakes()
}

@Database(
    entities = [
        UserFactEntity::class,
        GrammarMistakeEntity::class,
        ChatMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BuddyDatabase : RoomDatabase() {
    abstract fun buddyDao(): BuddyDao

    companion object {
        @Volatile
        private var INSTANCE: BuddyDatabase? = null

        fun getInstance(context: Context): BuddyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BuddyDatabase::class.java,
                    "english_buddy_room.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
