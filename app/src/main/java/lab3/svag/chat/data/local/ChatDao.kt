package lab3.svag.chat.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY name ASC")
    fun getChats(): Flow<List<ChatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChats(chats: List<ChatEntity>)

    @Query("SELECT * FROM messages WHERE toChat = :chatName ORDER BY id ASC")
    fun getMessages(chatName: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("SELECT * FROM pending_messages WHERE toChat = :chatName ORDER BY timestamp ASC")
    fun getPendingMessagesFlow(chatName: String): Flow<List<PendingMessageEntity>>

    @Query("SELECT * FROM pending_messages ORDER BY timestamp ASC")
    suspend fun getPendingMessages(): List<PendingMessageEntity>

    @Insert
    suspend fun insertPendingMessage(msg: PendingMessageEntity)

    @Delete
    suspend fun deletePendingMessage(msg: PendingMessageEntity)

    @Query("DELETE FROM chats")
    suspend fun clearChats()

    @Query("DELETE FROM messages")
    suspend fun clearMessages()

    @Query("DELETE FROM pending_messages")
    suspend fun clearPendingMessages()
}
