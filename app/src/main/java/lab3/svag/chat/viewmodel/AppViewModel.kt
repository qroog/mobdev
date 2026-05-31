package lab3.svag.chat.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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

import lab3.svag.chat.data.local.AppDatabase
import lab3.svag.chat.data.local.ChatEntity
import lab3.svag.chat.data.local.toDomain
import lab3.svag.chat.data.local.toEntity

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val api = ApiFactory.api
    private val store = SessionStore(app.applicationContext)
    private val db = AppDatabase.getDatabase(app)
    private val dao = db.chatDao()
    private val ws = WebSocketManager(ApiFactory.okHttp, ApiFactory.WS_BASE) { event ->
        onWsEvent(event)
    }

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var sessionToken: String? = null
    private var retryJob: Job? = null
    private var messagesJob: Job? = null
    private var typingSent = false
    private var isLoggingIn = false
    private var lastSendAtMs = 0L
    private val sendDebounceMs = 350L

    init {
        observeNetwork()

        viewModelScope.launch {
            dao.getChats().collect { chats ->
                _state.update { it.copy(channels = chats.map { c -> c.name }) }
            }
        }

        viewModelScope.launch {
            store.session
                .distinctUntilChanged()
                .collectLatest { session ->
                    val user = session.user.orEmpty()
                    val password = session.password.orEmpty()

                    if (user.isBlank() || password.isBlank()) {
                        clearSessionState()
                    } else {
                        _state.update { it.copy(loggedIn = true, user = user) }
                        if (sessionToken.isNullOrBlank()) {
                            loginWithStoredCredentials(user, password)
                        }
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
                    trySendPendingMessages()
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

    private fun startWsRetryLoop() {
        retryJob?.cancel()
        val user = _state.value.user
        val token = sessionToken
        if (user.isBlank() || token.isNullOrBlank()) return

        ws.connect(user, token)

        retryJob = viewModelScope.launch {
            var delayMs = 2_000L
            while (true) {
                delay(delayMs)
                val state = _state.value
                val currentToken = sessionToken

                when {
                    !state.wsConnected && state.loggedIn && !currentToken.isNullOrBlank() -> {
                        Log.i("AppViewModel", "Reconnecting WS (delay: $delayMs)...")
                        ws.connect(state.user, currentToken)
                        delayMs = (delayMs * 2).coerceAtMost(30_000L)
                    }

                    !state.wsConnected && state.loggedIn && currentToken.isNullOrBlank() -> {
                        Log.i("AppViewModel", "No token, attempting background login...")
                        store.session.firstOrNull()?.let { session ->
                            val pass = session.password.orEmpty()
                            if (pass.isNotBlank()) {
                                loginInternal(state.user, pass, persist = false)
                            }
                        }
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
                startWsRetryLoop()
                trySendPendingMessages()
            } catch (e: HttpException) {
                if (e.code() == 401) {
                    _state.update {
                        it.copy(
                            loggedIn = false,
                            error = getApplication<Application>().getString(R.string.invalid_login)
                        )
                    }
                } else {
                    Log.w("AppViewModel", "Network error during login", e)
                    if (persist) {
                        _state.update { it.copy(error = getApplication<Application>().getString(R.string.network_error)) }
                    }
                }
            } catch (e: Exception) {
                Log.w("AppViewModel", "Error during login", e)
                if (persist) {
                    _state.update { it.copy(error = getApplication<Application>().getString(R.string.network_error)) }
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

        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            combine(
                dao.getMessages(chat),
                dao.getPendingMessagesFlow(chat)
            ) { entities, pendingEntities ->
                val currentUser = _state.value.user
                val domainMessages = entities.map { it.toDomain() }
                val pendingMessages = pendingEntities.map { it.toDomain(currentUser) }
                
                (domainMessages + pendingMessages)
                    .distinctBy { it.id }
                    .sortedBy { it.id.toLongOrNull() ?: Long.MAX_VALUE }
            }.collect { merged ->
                _state.update { state ->
                    state.copy(messages = state.messages + (chat to merged))
                }
            }
        }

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

        _state.update { it.copy(lastSentChat = chat) }

        viewModelScope.launch {
            val pending = lab3.svag.chat.data.local.PendingMessageEntity(toChat = chat, text = clean)
            dao.insertPendingMessage(pending)
            trySendPendingMessages()
        }
    }

    private fun observeNetwork() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    Log.i("AppViewModel", "Network available callback")
                    viewModelScope.launch {
                        delay(1000) // Give OS time to settle network
                        val currentUser = _state.value.user
                        if (sessionToken.isNullOrBlank() && _state.value.loggedIn && currentUser.isNotBlank()) {
                            store.session.firstOrNull()?.let { session ->
                                val pass = session.password.orEmpty()
                                if (pass.isNotBlank()) {
                                    Log.i("AppViewModel", "Restoring session after network available...")
                                    loginInternal(currentUser, pass, persist = false)
                                }
                            }
                        } else {
                            trySendPendingMessages()
                        }
                    }
                }
            })
        } catch (e: Exception) {
            Log.w("AppViewModel", "Could not register network callback", e)
        }
    }

    private fun trySendPendingMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            val token = sessionToken
            if (token.isNullOrBlank()) return@launch

            val pendingList = dao.getPendingMessages()
            if (pendingList.isEmpty()) return@launch

            Log.i("AppViewModel", "Found ${pendingList.size} pending messages, trying to send...")

            for (pending in pendingList) {
                var success = false
                var attempts = 0
                while (!success && attempts < 3) {
                    try {
                        val body = textMessageRequestBody(_state.value.user, pending.toChat, pending.text)
                        api.sendMessage(token, body)
                        dao.deletePendingMessage(pending)
                        Log.i("AppViewModel", "Pending message sent: ${pending.localId}")
                        success = true
                    } catch (e: Exception) {
                        attempts++
                        Log.e("AppViewModel", "Failed to send pending ${pending.localId} (attempt $attempts)", e)
                        if (e is HttpException && e.code() == 401) {
                            forceRelogin()
                            return@launch
                        }
                        if (attempts < 3) delay(2000)
                    }
                }
                if (!success) break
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
                    _state.update { it.copy(error = getApplication<Application>().getString(R.string.network_error)) }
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
            val token = sessionToken ?: return@launch
            _state.update { it.copy(loadingChats = true) }

            try {
                val channels = api.channels(token).sorted()
                dao.insertChats(channels.map { ChatEntity(it) })
                _state.update { it.copy(loadingChats = false) }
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
            val token = sessionToken ?: return@launch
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
                    state.copy(
                        loadingMessages = state.loadingMessages - chat,
                        moreOlder = state.moreOlder + (chat to (response.size == 20))
                    )
                }
                dao.insertMessages(response.map { it.toEntity(chat) })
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

        viewModelScope.launch {
            dao.insertMessages(listOf(msg.toEntity(finalChat)))
            if (!_state.value.channels.contains(finalChat)) {
                dao.insertChats(listOf(ChatEntity(finalChat)))
            }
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

            dao.clearChats()
            dao.clearMessages()
            dao.clearPendingMessages()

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