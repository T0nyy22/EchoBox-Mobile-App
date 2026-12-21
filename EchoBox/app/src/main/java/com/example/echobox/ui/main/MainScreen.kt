package com.example.echobox.ui.main

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.SessionManager
import com.example.echobox.data.model.MessageCategory
import com.example.echobox.ui.auth.AuthActivity
import com.example.echobox.ui.capsules.CapsuleListActivity
import com.example.echobox.ui.capsules.MessageDetailsActivity
import com.example.echobox.ui.main.components.AddMessageDialog
import com.example.echobox.ui.main.components.AgentAssistantDialog
import com.example.echobox.ui.main.components.MessageCard
import kotlinx.coroutines.delay
import com.example.echobox.util.GiftLink

/** Deep link that opens the EchoGift Flutter app on its Gift Store screen. */
const val GIFT_STORE_URI = "echogift://browse"

/**
 * Opens EchoGift's Gift Store. Returns false and notifies the user when EchoGift
 * is not installed or cannot be opened, so the caller never crashes.
 */
fun openGiftStore(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GIFT_STORE_URI)).apply {
        // Launch the external EchoGift app in its own task (also required when
        // callers hand us a non-Activity context).
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(
            context,
            "EchoGift is not installed on this device",
            Toast.LENGTH_LONG
        ).show()
        false
    } catch (e: SecurityException) {
        Toast.makeText(context, "Unable to open EchoGift", Toast.LENGTH_LONG).show()
        false
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open EchoGift", Toast.LENGTH_LONG).show()
        false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    sessionManager: SessionManager,
    currentUsername: String,
    incomingGift: GiftLink? = null,
    onGiftConsumed: () -> Unit = {}
) {
    val messages by viewModel.messages.collectAsState()
    var pendingGift by remember { mutableStateOf(incomingGift) }
    var showAddDialog by remember { mutableStateOf(incomingGift != null) }
    var messageToEdit by remember { mutableStateOf<MessagesEntity?>(null) }
    var selectedFilterCategory by remember { mutableStateOf(MessageCategory.ALL) }
    var filterExpanded by remember { mutableStateOf(false) }
    var showAgentDialog by remember { mutableStateOf(false) }

    // Reacts to gift deep links that arrive while EchoBox is already running.
    LaunchedEffect(incomingGift) {
        val gift = incomingGift
        if (gift != null) {
            pendingGift = gift
            messageToEdit = null
            showAddDialog = true
            onGiftConsumed()
        }
    }

    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            currentTime = System.currentTimeMillis()
        }
    }
    val context = LocalContext.current

    val filteredMessages = remember(messages, selectedFilterCategory) {
        if (selectedFilterCategory == MessageCategory.ALL) {
            messages
        } else {
            messages.filter { it.category == selectedFilterCategory }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("EchoBox", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "User: $currentUsername",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            sessionManager.logout()
                            val intent = Intent(context, AuthActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            }
                            context.startActivity(intent)
                            (context as? android.app.Activity)?.finish()
                        }
                    ) {
                        Text("Logout", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Message")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            TabRow(selectedTabIndex = if (viewModel.isSentTab) 1 else 0) {
                Tab(
                    selected = !viewModel.isSentTab,
                    onClick = { viewModel.loadMessages(isSent = false) }
                ) {
                    Text("Inbox", modifier = Modifier.padding(12.dp))
                }
                Tab(
                    selected = viewModel.isSentTab,
                    onClick = { viewModel.loadMessages(isSent = true) }
                ) {
                    Text("Sent", modifier = Modifier.padding(12.dp))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter by Category:",
                    style = MaterialTheme.typography.titleMedium
                )
                Box {
                    OutlinedButton(onClick = { filterExpanded = true }) {
                        Text(selectedFilterCategory)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select Filter Category"
                        )
                    }

                    DropdownMenu(
                        expanded = filterExpanded,
                        onDismissRequest = { filterExpanded = false }
                    ) {
                        MessageCategory.filterCategories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedFilterCategory = category
                                    filterExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(context, CapsuleListActivity::class.java)
                        intent.putExtra(
                            CapsuleListActivity.EXTRA_MODE,
                            CapsuleListActivity.MODE_LOCKED
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Locked")
                }

                OutlinedButton(
                    onClick = {
                        val intent = Intent(context, CapsuleListActivity::class.java)
                        intent.putExtra(
                            CapsuleListActivity.EXTRA_MODE,
                            CapsuleListActivity.MODE_UNLOCKED
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(imageVector = Icons.Default.LockOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unlocked")
                }

                OutlinedButton(
                    onClick = { showAgentDialog = true }
                ) {
                    Text("AI Agent")
                }
            }

            OutlinedButton(
                onClick = { openGiftStore(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Icon(imageVector = Icons.Default.CardGiftcard, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Browse Gift Store")
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (filteredMessages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (messages.isEmpty()) {
                                "No time capsules found. Tap '+' to create one!"
                            } else {
                                "No time capsules found for \"$selectedFilterCategory\" category."
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredMessages) { message ->
                            MessageCard(
                                message = message,
                                currentTime = currentTime,
                                onUnlock = { viewModel.unlockMessage(message) },
                                onDelete = { viewModel.deleteMessage(message) },
                                onUpdate = {
                                    messageToEdit = message
                                    showAddDialog = true
                                },
                                onClick = {
                                    if (message.isUnlocked) {
                                        val intent = Intent(context, MessageDetailsActivity::class.java)
                                        intent.putExtra("message_id", message.id)
                                        context.startActivity(intent)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AddMessageDialog(
                messageToEdit = messageToEdit,
                userDao = viewModel.userDao,
                currentUsername = currentUsername,
                giftName = if (messageToEdit == null) pendingGift?.giftName else null,
                onDismiss = {
                    showAddDialog = false
                    messageToEdit = null
                    pendingGift = null
                },
                onSave = { title, content, category, targetDate, imageUri, recipientUsername ->
                    if (messageToEdit != null) {
                        viewModel.updateMessage(
                            messageToEdit!!,
                            title,
                            content,
                            category,
                            targetDate,
                            imageUri,
                            recipientUsername
                        )
                    } else {
                        viewModel.addMessage(
                            title,
                            content,
                            category,
                            targetDate,
                            imageUri,
                            recipientUsername,
                            giftName = pendingGift?.giftName,
                            giftCode = pendingGift?.giftCode
                        )
                        pendingGift = null
                    }

                    showAddDialog = false
                    messageToEdit = null
                }
            )
        }
        if (showAgentDialog) {
            AgentAssistantDialog(
                agentClient = viewModel.agentClient,
                onDismiss = { showAgentDialog = false }
            )
        }
    }
}
