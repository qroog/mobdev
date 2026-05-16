package lab3.svag.chat.network

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.*

import lab3.svag.chat.data.ChatMessage
import lab3.svag.chat.data.appGson

sealed class WsEvent {
    data class NewMessage(val msg: ChatMessage) : WsEvent()
    data class TypingChanged(val map: Map<String, List<String>>) : WsEvent()
    object Connected : WsEvent()
    data class Disconnected(val code: Int, val reason: String) : WsEvent()
}

class WebSocketManager(
    private val client: OkHttpClient,
    private val wsBaseUrl: String,
    private val onEvent: (WsEvent) -> Unit
) {

    private val lock = Any()

    @Volatile private var socket: WebSocket? = null
    @Volatile private var isConnecting = false
    @Volatile private var intentionallyClosed = false

    private val TAG = "WebSocketManager"

    fun connect(user: String, token: String) {
        synchronized(lock) {
            if (isConnecting || socket != null) return

            isConnecting = true
            intentionallyClosed = false
        }

        val url = "$wsBaseUrl$user?token=$token"

        Log.i(TAG, "Connecting WS: $url")

        val request = Request.Builder()
            .url(url)
            .build()

        val newSocket = client.newWebSocket(request, createListener())

        synchronized(lock) {
            socket = newSocket
        }
    }

    private fun createListener() = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            synchronized(lock) {
                isConnecting = false
            }
            Log.i(TAG, "CONNECTED")
            onEvent(WsEvent.Connected)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Log.d(TAG, "RAW: $text")

            runCatching {
                val root = JsonParser.parseString(text).asJsonObject
                parseMessage(root)
            }.onFailure {
                Log.e(TAG, "Parse error", it)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            synchronized(lock) {
                isConnecting = false
                socket = null
            }

            Log.e(TAG, "FAIL: ${t.message}")

            if (!intentionallyClosed) {
                onEvent(WsEvent.Disconnected(-1, t.message ?: "unknown"))
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            synchronized(lock) {
                isConnecting = false
                socket = null
            }

            Log.i(TAG, "CLOSED: $code / $reason")

            if (!intentionallyClosed) {
                onEvent(WsEvent.Disconnected(code, reason))
            }
        }
    }

    private fun parseMessage(root: JsonObject) {
        when {
            root.has("NewMessage") -> {
                val msgObj = extractMessageObject(root.getAsJsonObject("NewMessage"))
                val msg = appGson.fromJson(msgObj, ChatMessage::class.java)
                onEvent(WsEvent.NewMessage(msg))
            }

            root.has("TypingChanged") -> {
                val map = parseTyping(root.getAsJsonObject("TypingChanged"))
                onEvent(WsEvent.TypingChanged(map))
            }
        }
    }

    private fun extractMessageObject(obj: JsonObject): JsonObject {
        return if (obj.has("msg")) obj.getAsJsonObject("msg") else obj
    }

    private fun parseTyping(obj: JsonObject): Map<String, List<String>> {
        return obj.entrySet().mapNotNull { entry ->
            val arr = entry.value.asJsonArrayOrNull() ?: return@mapNotNull null
            entry.key to arr.map { it.asString }
        }.toMap()
    }

    fun send(json: String): Boolean {
        val ws = socket ?: run {
            Log.w(TAG, "send() dropped: socket null")
            return false
        }
        return ws.send(json)
    }

    fun close() {
        val ws = synchronized(lock) {
            intentionallyClosed = true
            isConnecting = false
            val current = socket
            socket = null
            current
        }
        ws?.close(1000, "bye")
    }
}

private fun com.google.gson.JsonElement.asJsonArrayOrNull() =
    if (isJsonArray) asJsonArray else null