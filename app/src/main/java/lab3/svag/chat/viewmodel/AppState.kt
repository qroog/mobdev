package lab3.svag.chat.viewmodel

import lab3.svag.chat.data.ChatMessage

data class AppState(
    val loggedIn: Boolean = false,
    val user: String = "",
    val wsConnected: Boolean = false,
    val channels: List<String> = emptyList(),
    val selectedChat: String? = null,
    val imageLink: String? = null,
    val messages: Map<String, List<ChatMessage>> = emptyMap(),
    val loadingChats: Boolean = false,
    val loadingMessages: Set<String> = emptySet(),
    val moreOlder: Map<String, Boolean> = emptyMap(),
    val typing: Map<String, List<String>> = emptyMap(),
    val error: String? = null,
    val lastSentChat: String? = null
)
