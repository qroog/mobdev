package lab3.svag.chat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab3.svag.chat.R
import lab3.svag.chat.viewmodel.AppViewModel
import lab3.svag.chat.viewmodel.AppState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatApp(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val config = LocalConfiguration.current
    val landscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    BackHandler(enabled = ((state.imageLink != null || state.selectedChat != null))) {
        when {
            state.imageLink != null -> vm.closeImage()
            state.selectedChat != null -> vm.closeChat()
        }
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = { vm.clearError() },
            confirmButton = {
                TextButton(onClick = { vm.clearError() }) { Text(stringResource(R.string.ok)) }
            },
            title = { Text(stringResource(R.string.error_title)) },
            text = { Text(error) },
        )
    }

    when {
        !state.loggedIn -> LoginScreen(onLogin = vm::login)
        landscape -> LandscapeScreen(state = state, vm = vm)
        state.imageLink != null -> ImageScreen(
            link = state.imageLink!!,
            onClose = vm::closeImage
        )
        state.selectedChat == null -> ChatsScreen(state = state, vm = vm)
        else -> MessagesScreen(
            state = state,
            chat = state.selectedChat!!,
            vm = vm,
            portrait = true
        )
    }
}

@Composable
fun LandscapeScreen(state: AppState, vm: AppViewModel) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(280.dp).fillMaxHeight()) {
            ChatsScreen(state = state, vm = vm)
        }
        VerticalDivider(modifier = Modifier.fillMaxHeight().width(1.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val selected = state.selectedChat
            if (state.imageLink != null) {
                ImageScreen(link = state.imageLink!!, onClose = vm::closeImage)
            } else if (selected == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.choose_chat))
                }
            } else {
                MessagesScreen(state = state, chat = selected, vm = vm, portrait = false)
            }
        }
    }
}
