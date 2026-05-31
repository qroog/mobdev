package lab3.svag.chat.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import lab3.svag.chat.data.ChatMessage
import lab3.svag.chat.data.MessageData

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val name: String
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val fromUser: String,
    val toChat: String,
    val text: String?,
    val imageLink: String?,
    val time: String?
)

@Entity(tableName = "pending_messages")
data class PendingMessageEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val toChat: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

fun ChatMessage.toEntity(chatName: String): MessageEntity {
    val text = (data as? MessageData.Text)?.text
    val image = (data as? MessageData.Image)?.link
    return MessageEntity(
        id = id,
        fromUser = from,
        toChat = chatName,
        text = text,
        imageLink = image,
        time = time
    )
}

fun MessageEntity.toDomain(): ChatMessage {
    val data = when {
        imageLink != null -> MessageData.Image(imageLink)
        else -> MessageData.Text(text ?: "")
    }
    return ChatMessage(
        id = id,
        from = fromUser,
        to = toChat,
        data = data,
        time = time
    )
}

fun PendingMessageEntity.toDomain(currentUser: String): ChatMessage {
    return ChatMessage(
        id = "pending_$localId",
        from = currentUser,
        to = toChat,
        data = MessageData.Text(text),
        time = (timestamp / 1000).toString()
    )
}
