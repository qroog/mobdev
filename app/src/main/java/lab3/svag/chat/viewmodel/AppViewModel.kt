package lab3.svag.chat.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import lab3.svag.chat.R
import lab3.svag.chat.data.*
import lab3.svag.chat.network.*

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val api = ApiFactory.api
    private val store = SessionStore(app.applicationContext)
    private val ws = WebSocketManager(ApiFactory.okHttp, ApiFactory.WS_BASE) { event ->
        onWsEvent(event)
    }

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var sessionToken: String? = null
    private var retryJob: Job? = null
    private var typingSent = false
    private var isLoggingIn = false
    private var lastSendAtMs = 0L
    private val sendDebounceMs = 350L

    init {
        viewModelScope.launch {
            store.session
                .distinctUntilChanged()
                .collectLatest { session ->
                    val user = session.user.orEmpty()
                    val password = session.password.orEmpty()

                    if (user.isBlank() || password.isBlank()) {
                        clearSessionState()
                    } else if (sessionToken.isNullOrBlank() || !_state.value.loggedIn) {
                        loginWithStoredCredentials(user, password)
                    }
                }
        }
    }

    private fun onWsEvent(event: WsEvent) {
        viewModelScope.launch {
            when (event) {
                WsEvent.Connected -> {
                    _state.update { it.copy(wsConnected = true) }
                    _state.value.selectedChat?.let { loadMessages(it, initial = false) }
                }

                is WsEvent.Disconnected -> {
                    _state.update { it.copy(wsConnected = false) }
                }

                is WsEvent.NewMessage -> {
                    onIncomingMessage(event.msg)
                }

                is WsEvent.TypingChanged -> {
                    _state.update { it.copy(typing = event.map) }
                }
            }
        }
    }

    private fun startWsRetryLoop(user: String, token: String) {
        retryJob?.cancel()
        ws.connect(user, token)

        retryJob = viewModelScope.launch {
            var delayMs = 2_000L
            while (true) {
                delay(delayMs)
                val state = _state.value

                when {
                    !state.wsConnected && state.loggedIn -> {
                        Log.i("AppViewModel", "Reconnecting WS (delay: $delayMs)...")
                        ws.connect(user, token)
                        delayMs = (delayMs * 2).coerceAtMost(30_000L)
                    }

                    state.wsConnected -> {
                        delayMs = 2_000L
                    }
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun onScrolledDown(chat: String) {
        if (_state.value.lastSentChat == chat) {
            _state.update { it.copy(lastSentChat = null) }
        }
    }

    fun login(name: String, pwd: String) {
        loginInternal(name.trim(), pwd, persist = true)
    }

    private fun loginWithStoredCredentials(user: String, password: String) {
        loginInternal(user, password, persist = false)
    }

    private fun loginInternal(user: String, password: String, persist: Boolean) {
        if (isLoggingIn) return
        isLoggingIn = true
        sessionToken = null

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = api.login(LoginRequest(user, password)).string().trim()
                sessionToken = token

                if (persist) {
                    store.saveCredentials(user, password)
                }

                _state.update {
                    it.copy(
                        loggedIn = true,
                        user = user,
                        wsConnected = false,
                        error = null
                    )
                }

                loadChannels()
                startWsRetryLoop(user, token)
            } catch (e: HttpException) {
                _state.update {
                    it.copy(
                        error = if (e.code() == 401) {
                            getApplication<Application>().getString(R.string.invalid_login)
                        } else {
                            getApplication<Application>().getString(R.string.network_error)
                        }
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(error = getApplication<Application>().getString(R.string.network_error))
                }
            } finally {
                isLoggingIn = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                sessionToken?.let { api.logout(it) }
            } catch (_: Exception) {
                // ignore logout errors
            } finally {
                forceRelogin(showError = false)
            }
        }
    }

    fun selectChat(chat: String) {
        _state.update { it.copy(selectedChat = chat, imageLink = null) }
        if (_state.value.moreOlder[chat] == null) {
            loadMessages(chat, initial = true)
        }
    }

    fun closeChat() {
        _state.value.selectedChat?.let { endTyping() }
        _state.update { it.copy(selectedChat = null, imageLink = null) }
    }

    fun openImage(link: String) {
        _state.update { it.copy(imageLink = link) }
    }

    fun closeImage() {
        _state.update { it.copy(imageLink = null) }
    }

    fun loadOlder(chat: String) {
        val list = _state.value.messages[chat].orEmpty()
        if (list.isEmpty() || _state.value.loadingMessages.contains(chat)) return
        loadMessages(chat, initial = false, lastKnownId = list.first().id)
    }

    fun sendMessage(chat: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        val now = System.currentTimeMillis()
        if (now - lastSendAtMs < sendDebounceMs) return
        lastSendAtMs = now

        endTyping()

        val tempId = "temp_${System.currentTimeMillis()}"
        val optimisticMsg = ChatMessage(
            id = tempId,
            from = _state.value.user,
            to = chat,
            data = MessageData.Text(clean),
            time = (System.currentTimeMillis() / 1000).toString(),
        )

        onIncomingMessage(optimisticMsg)
        _state.update { it.copy(lastSentChat = chat) }

        if (_state.value.wsConnected) {
            val wsMsg = JsonObject().apply {
                add("NewMessageText", JsonObject().apply {
                    addProperty("to", chat)
                    addProperty("text", clean)
                })
            }

            val sent = ws.send(wsMsg.toString())
            if (!sent) {
                sendMessageHttp(chat, clean, tempId)
            }
        } else {
            sendMessageHttp(chat, clean, tempId)
        }
    }

    private fun sendMessageHttp(chat: String, text: String, tempId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = sessionToken
                if (token.isNullOrBlank()) {
                    removeOptimisticMessage(tempId)
                    forceRelogin()
                    return@launch
                }

                val body = textMessageRequestBody(_state.value.user, chat, text)
                api.sendMessage(token, body)

                Log.i("AppViewModel", "HTTP fallback send success for tempId=$tempId")
            } catch (e: HttpException) {
                if (e.code() == 401) {
                    forceRelogin()
                } else {
                    Log.e("AppViewModel", "HTTP send failed: ${e.code()}", e)
                    removeOptimisticMessage(tempId)
                    _state.update {
                        it.copy(error = getApplication<Application>().getString(R.string.send_failed))
                    }
                }
            } catch (e: Exception) {
                Log.e("AppViewModel", "HTTP send failed", e)
                removeOptimisticMessage(tempId)
                _state.update {
                    it.copy(error = getApplication<Application>().getString(R.string.send_failed))
                }
            }
        }
    }

    private fun removeOptimisticMessage(tempId: String) {
        _state.update { s ->
            val updated = s.messages.mapValues { (_, msgs) ->
                msgs.filter { it.id != tempId }
            }
            s.copy(messages = updated)
        }
    }

    fun sendImage(chat: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@launch

                val token = sessionToken
                if (token.isNullOrBlank()) {
                    forceRelogin()
                    return@launch
                }

                val rawMime = context.contentResolver.getType(uri)
                val mediaType = rawMime?.toMediaTypeOrNull() ?: "image/jpeg".toMediaType()
                val mimeType = mediaType.toString().substringBefore(";").trim()

                val ext = when (mimeType) {
                    "image/png" -> "png"
                    "image/gif" -> "gif"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }

                val fileName = "img_${System.currentTimeMillis()}.$ext"

                val msgJson = buildImageMessageJson(_state.value.user, chat, fileName)
                val msgBody = msgJson
                    .toByteArray(Charsets.UTF_8)
                    .toRequestBody("application/json".toMediaType())

                val picturePart = okhttp3.MultipartBody.Part.createFormData(
                    "picture",
                    fileName,
                    bytes.toRequestBody(mediaType)
                )

                api.sendImage(token, picturePart, msgBody)
                loadMessages(chat, initial = false)
            } catch (e: HttpException) {
                Log.e(
                    "AppViewModel",
                    "sendImage HTTP error ${e.code()}: ${e.response()?.errorBody()?.string()}",
                    e
                )
                if (e.code() == 401) {
                    forceRelogin()
                } else {
                    _state.update {
                        it.copy(error = "${getApplication<Application>().getString(R.string.send_failed)}: ${e.code()}")
                    }
                }
            } catch (e: Exception) {
                Log.e("AppViewModel", "sendImage failed", e)
                _state.update {
                    it.copy(error = e.message ?: getApplication<Application>().getString(R.string.send_failed))
                }
            }
        }
    }

    fun startTyping(chat: String) {
        if (typingSent) return
        typingSent = true

        val root = JsonObject().apply {
            add("StartTyping", JsonObject().apply {
                addProperty("chat", chat)
            })
        }

        ws.send(root.toString())
    }

    fun endTyping() {
        if (!typingSent) return
        typingSent = false

        val root = JsonObject().apply {
            add("EndTyping", JsonObject())
        }

        ws.send(root.toString())
    }

    private fun loadChannels() {
        viewModelScope.launch(Dispatchers.IO) {
            val token = sessionToken
            if (token.isNullOrBlank()) {
                forceRelogin()
                return@launch
            }

            _state.update { it.copy(loadingChats = true) }

            try {
                val channels = api.channels(token).sorted()
                _state.update { it.copy(channels = channels, loadingChats = false) }
            } catch (e: HttpException) {
                if (e.code() == 401) forceRelogin()
                _state.update { it.copy(loadingChats = false) }
            } catch (_: Exception) {
                _state.update { it.copy(loadingChats = false) }
            }
        }
    }

    private fun loadMessages(chat: String, initial: Boolean, lastKnownId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val token = sessionToken
            if (token.isNullOrBlank()) {
                forceRelogin()
                return@launch
            }

            _state.update { it.copy(loadingMessages = it.loadingMessages + chat) }

            try {
                val response = if (chat.endsWith("@channel")) {
                    api.channelMessages(
                        token = token,
                        name = chat,
                        limit = 20,
                        lastKnownId = lastKnownId,
                        reverse = true
                    )
                } else {
                    api.inboxMessages(
                        token = token,
                        name = chat,
                        limit = 20,
                        lastKnownId = lastKnownId,
                        reverse = true
                    )
                }

                _state.update { state ->
                    val currentMessages = state.messages[chat].orEmpty()
                    val old = if (initial) emptyList() else currentMessages

                    val filteredOld = old.filter { oldMsg ->
                        if (!oldMsg.id.startsWith("temp_")) return@filter true

                        val hasRealMatch = response.any { realMsg ->
                            realMsg.from == oldMsg.from &&
                                    (realMsg.data as? MessageData.Text)?.text ==
                                    (oldMsg.data as? MessageData.Text)?.text
                        }

                        !hasRealMatch
                    }

                    val merged = (response + filteredOld)
                        .distinctBy { it.id }
                        .sortedBy { it.id.toLongOrNull() ?: Long.MAX_VALUE }

                    state.copy(
                        messages = state.messages + (chat to merged),
                        loadingMessages = state.loadingMessages - chat,
                        moreOlder = state.moreOlder + (chat to (response.size == 20))
                    )
                }
            } catch (e: HttpException) {
                if (e.code() == 401) forceRelogin()
                else _state.update { it.copy(loadingMessages = it.loadingMessages - chat) }
            } catch (e: Exception) {
                Log.e("AppViewModel", "Failed to load messages for $chat", e)
                _state.update { it.copy(loadingMessages = it.loadingMessages - chat) }
            }
        }
    }

    private fun onIncomingMessage(msg: ChatMessage) {
        val currentUser = _state.value.user
        val finalChat = resolveChat(msg, currentUser)

        _state.update { state ->
            val old = state.messages[finalChat].orEmpty()

            if (old.any { it.id == msg.id && !it.id.startsWith("temp_") }) {
                return@update state
            }

            val filteredOld = if (!msg.id.startsWith("temp_")) {
                val tempToRemove = old.find {
                    it.id.startsWith("temp_") &&
                            (it.data as? MessageData.Text)?.text ==
                            (msg.data as? MessageData.Text)?.text
                }
                if (tempToRemove != null) old - tempToRemove else old
            } else {
                old
            }

            val merged = (filteredOld + msg)
                .distinctBy { it.id }
                .sortedBy { it.id.toLongOrNull() ?: Long.MAX_VALUE }

            val newChannels = if (state.channels.contains(finalChat)) {
                state.channels
            } else {
                (state.channels + finalChat).sorted()
            }

            state.copy(
                messages = state.messages + (finalChat to merged),
                channels = newChannels
            )
        }
    }

    private fun resolveChat(msg: ChatMessage, currentUser: String): String {
        return when {
            msg.to?.endsWith("@channel") == true -> msg.to
            msg.to == currentUser -> msg.from
            msg.from == currentUser -> msg.to ?: _state.value.selectedChat ?: "1@channel"
            else -> msg.to ?: msg.from
        } ?: "1@channel"
    }

    private fun clearSessionState() {
        sessionToken = null
        retryJob?.cancel()
        ws.close()
        _state.update {
            it.copy(
                loggedIn = false,
                user = "",
                wsConnected = false
            )
        }
    }

    private fun forceRelogin(showError: Boolean = true) {
        viewModelScope.launch {
            retryJob?.cancel()
            ws.close()
            store.clear()
            sessionToken = null
            typingSent = false

            _state.update {
                AppState(
                    error = if (showError) {
                        getApplication<Application>().getString(R.string.session_expired)
                    } else null
                )
            }
        }
    }
}