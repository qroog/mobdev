package lab2.svag.list

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.prosv.contacts.R

@Composable
fun ContactsApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var selected by remember { mutableStateOf<Contact?>(null) }

    fun reload() {
        contacts = if (hasPermission) context.fetchAllContacts() else emptyList()
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        reload()
    }

    LaunchedEffect(Unit) { reload() }

    DisposableEffect(lifecycleOwner, context) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_CONTACTS
                ) == PackageManager.PERMISSION_GRANTED
                reload()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    BackHandler(enabled = selected != null) { selected = null }

    Scaffold { pvs ->
        Box(Modifier.padding(pvs)) {
            when {
                !hasPermission -> NoPermissionScreen {
                    launcher.launch(Manifest.permission.READ_CONTACTS)
                }

                selected != null -> ContactDetailScreen(
                    contact = selected!!,
                    onBack = { selected = null }
                )

                contacts.isEmpty() -> EmptyContactsScreen(onRefresh = ::reload)

                else -> ContactListScreen(
                    contacts = contacts,
                    onContactClick = { selected = it },
                    onRefresh = ::reload
                )
            }
        }
    }
}

@Composable
private fun NoPermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.no_permission_message))
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) {
            Text(stringResource(R.string.grant_permission_button))
        }
    }
}

@Composable
private fun EmptyContactsScreen(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.no_contacts_message))
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRefresh) {
            Text(stringResource(R.string.refresh_button))
        }
    }
}

@Composable
private fun ContactListScreen(
    contacts: List<Contact>,
    onContactClick: (Contact) -> Unit,
    onRefresh: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        TextButton(
            onClick = onRefresh,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) { Text(stringResource(R.string.refresh_button)) }

        LazyColumn(Modifier.fillMaxSize()) {
            items(contacts, key = { it.id }) { c ->
                ListItem(
                    headlineContent = {
                        Text(c.name ?: stringResource(R.string.unknown_name))
                    },
                    modifier = Modifier.clickable { onContactClick(c) }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ContactDetailScreen(contact: Contact, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Button(onClick = onBack) {
            Text(stringResource(R.string.back_button))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(
                R.string.detail_name,
                contact.name ?: stringResource(R.string.not_available)
            ),
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(
                R.string.detail_phone,
                contact.phoneNumber ?: stringResource(R.string.not_available)
            )
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(
                R.string.detail_email,
                contact.email ?: stringResource(R.string.not_available)
            )
        )
    }
}