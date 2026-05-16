package lab3.svag.chat.data

import com.google.gson.*
import java.lang.reflect.Type

data class LoginRequest(val name: String, val pwd: String)

data class ChatMessage(
    val id: String,
    val from: String,
    val to: String? = null,
    val data: MessageData,
    val time: String? = null
)

sealed class MessageData {
    data class Text(val text: String) : MessageData()
    data class Image(val link: String) : MessageData()
}

class MessageDataDeserializer : JsonDeserializer<MessageData> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): MessageData {
        val obj = json.asJsonObject
        return when {
            obj.has("Text") -> {
                val textData = obj["Text"].asJsonObject
                MessageData.Text(textData["text"]?.asString ?: "")
            }
            obj.has("Image") -> {
                val imageData = obj["Image"].asJsonObject
                MessageData.Image(imageData["link"]?.asString ?: "")
            }
            else -> MessageData.Text("")
        }
    }
}

val appGson: Gson = GsonBuilder()
    .registerTypeAdapter(MessageData::class.java, MessageDataDeserializer())
    .create()

fun buildTextMessageJson(from: String, to: String, text: String): String {
    val root = JsonObject()
    root.addProperty("from", from)
    root.addProperty("to", to)
    val data = JsonObject()
    val textObj = JsonObject()
    textObj.addProperty("text", text)
    data.add("Text", textObj)
    root.add("data", data)
    return root.toString()
}

fun buildImageMessageJson(from: String, to: String, link: String): String {
    val root = JsonObject()
    root.addProperty("from", from)
    root.addProperty("to", to)
    val data = JsonObject()
    val imgObj = JsonObject()
    imgObj.addProperty("link", link)
    data.add("Image", imgObj)
    root.add("data", data)
    return root.toString()
}
