package lab3.svag.chat.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import lab3.svag.chat.R

@Composable
fun ImageScreen(link: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        val imageUrl = stringResource(R.string.image_url, link)
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
        )
        Button(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.back))
        }
    }
}
