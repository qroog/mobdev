package lab3.svag.chat.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lab3.svag.chat.R
import lab3.svag.chat.ui.components.AddChatDialog
import lab3.svag.chat.viewmodel.AppState
import lab3.svag.chat.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(state: AppState, vm: AppViewModel) {
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.chats)) },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_chat))
                    }
                    TextButton(onClick = vm::logout) {
                        Text(stringResource(R.string.logout))
                    }
                }
            )
        }
    ) { pad ->
        if (showAddDialog) {
            AddChatDialog(
                onDismiss = { showAddDialog = false },
                onConfirm = { name ->
                    vm.selectChat(name)
                    showAddDialog = false
                }
            )
        }
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (state.loadingChats) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                items(state.channels) { chat ->
                    val selected = state.selectedChat == chat
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { vm.selectChat(chat) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(chat)
                            if (selected) Text(stringResource(R.string.selected_indicator))
                        }
                    }
                }
            }
        }
    }
}
