package lab3.svag.chat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import lab3.svag.chat.R
import lab3.svag.chat.ui.components.MessageRow
import lab3.svag.chat.viewmodel.AppState
import lab3.svag.chat.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun MessagesScreen(state: AppState, chat: String, vm: AppViewModel, portrait: Boolean) {
    val messages = state.messages[chat].orEmpty()
    val typingUsers = state.typing[chat].orEmpty().filter { it != state.user }

    var text by rememberSaveable(key = chat) { mutableStateOf("") }
    val listState = rememberLazyListState()
    var lastFirstIndex by remember(chat) { mutableStateOf(0) }
    var initialScrollDone by remember(chat) { mutableStateOf(false) }
    
    val focus = LocalFocusManager.current
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { vm.sendImage(chat, it) }
    }

    LaunchedEffect(chat) {
        snapshotFlow { text }
            .debounce(500)
            .collectLatest { value ->
                if (value.isNotBlank()) {
                    vm.startTyping(chat)
                } else {
                    vm.endTyping()
                }
            }
    }

    val loadingMessages by rememberUpdatedState(state.loadingMessages)
    val moreOlderFlag by rememberUpdatedState(state.moreOlder[chat])
    val lastSentChat by rememberUpdatedState(state.lastSentChat)
    val messagesSnapshot by rememberUpdatedState(messages)

    LaunchedEffect(chat, messages.size) {
        if (!initialScrollDone && messages.isNotEmpty()) {
            try {
                listState.scrollToItem(messages.lastIndex)
                initialScrollDone = true
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(messages.size, lastSentChat) {
        if (messages.isNotEmpty() && lastSentChat == chat) {
            try {
                listState.animateScrollToItem(messages.lastIndex)
                vm.onScrolledDown(chat)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(listState, chat) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .collectLatest { index ->
                val loading = loadingMessages.contains(chat)
                val canLoad = moreOlderFlag != false
                if (index == 0 && lastFirstIndex > 0 && !loading && canLoad && messagesSnapshot.isNotEmpty()) {
                    vm.loadOlder(chat)
                }
                lastFirstIndex = index
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(chat) },
                navigationIcon = {
                    if (portrait) {
                        TextButton(onClick = vm::closeChat) { Text(stringResource(R.string.back)) }
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    if (typingUsers.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.typing_suffix, typingUsers.joinToString()),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    val doSend = {
                        val toSend = text
                        text = ""
                        focus.clearFocus()
                        vm.sendMessage(chat, toSend)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { imageLauncher.launch("image/*") }) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.attach_image))
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.message_hint)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { doSend() }),
                            singleLine = true
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { doSend() },
                            enabled = text.trim().isNotEmpty()
                        ) {
                            Text(stringResource(R.string.send))
                        }
                    }
                }
            }
        }
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageRow(
                    msg = msg,
                    mine = msg.from == state.user,
                    onImageClick = vm::openImage
                )
            }
        }
    }
}
