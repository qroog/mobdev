package lab3.svag.chat.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import lab3.svag.chat.R
import lab3.svag.chat.data.ChatMessage
import lab3.svag.chat.data.MessageData

@Composable
fun MessageRow(
    msg: ChatMessage,
    mine: Boolean,
    onImageClick: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 300.dp),
            colors = if (mine) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) 
                     else CardDefaults.cardColors()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!mine) {
                    Text(
                        text = msg.from,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(4.dp))
                }
                when (val data = msg.data) {
                    is MessageData.Text -> {
                        Text(text = data.text)
                    }
                    is MessageData.Image -> {
                        val thumbUrl = stringResource(R.string.thumb_url, data.link)
                        AsyncImage(
                            model = thumbUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .sizeIn(maxWidth = 220.dp, maxHeight = 220.dp)
                                .clickable { onImageClick(data.link) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddChatDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_chat_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.chat_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.create_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
