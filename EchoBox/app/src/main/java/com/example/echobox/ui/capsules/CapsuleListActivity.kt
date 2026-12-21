package com.example.echobox.ui.capsules

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesDatabase
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.SessionManager
import com.example.echobox.ui.auth.AuthActivity
import com.example.echobox.util.GiftLockPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CapsuleListActivity : ComponentActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_LOCKED = "locked"
        const val MODE_UNLOCKED = "unlocked"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sessionManager = SessionManager(this)
        val currentUsername = sessionManager.getLoggedInUser()
        if (currentUsername == null) {
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
            return
        }

        val isLockedMode = intent.getStringExtra(EXTRA_MODE) != MODE_UNLOCKED

        val database = MessagesDatabase.getInstance(applicationContext)
        val dao = database.messagesDao()

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                val viewModel: CapsuleListViewModel = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return CapsuleListViewModel(
                                dao = dao,
                                isLockedMode = isLockedMode,
                                currentUsername = currentUsername
                            ) as T
                        }
                    }
                )

                CapsuleListScreen(
                    viewModel = viewModel,
                    isLockedMode = isLockedMode,
                    onBack = { finish() }
                )
            }
        }
    }
}

class CapsuleListViewModel(
    private val dao: MessagesDao,
    private val isLockedMode: Boolean,
    private val currentUsername: String
) : ViewModel() {

    private val _messages = MutableStateFlow<List<MessagesEntity>>(emptyList())
    val messages: StateFlow<List<MessagesEntity>> = _messages.asStateFlow()

    var isSentMode by mutableStateOf(false)
        private set

    init {
        loadMessages()
    }

    fun loadMessages(isSent: Boolean = isSentMode) {
        isSentMode = isSent
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val userMessages = if (isSentMode) {
                dao.getSentMessages(currentUsername)
            } else {
                val received = dao.getReceivedMessages(currentUsername)
                if (received.isEmpty()) {
                    dao.getAllMessages().filter {
                        it.recipientUsername == currentUsername || it.recipientUsername.isEmpty()
                    }
                } else {
                    received
                }
            }

            _messages.value = if (isLockedMode) {
                userMessages.filter { it.targetedDate > now }
            } else {
                userMessages.filter { it.targetedDate <= now }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsuleListScreen(
    viewModel: CapsuleListViewModel,
    isLockedMode: Boolean,
    onBack: () -> Unit
) {
    val messages by viewModel.messages.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isLockedMode) "Locked Capsules" else "Unlocked Capsules")
                },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            TabRow(selectedTabIndex = if (viewModel.isSentMode) 1 else 0) {
                Tab(
                    selected = !viewModel.isSentMode,
                    onClick = { viewModel.loadMessages(isSent = false) }
                ) {
                    Text("Inbox", modifier = Modifier.padding(12.dp))
                }
                Tab(
                    selected = viewModel.isSentMode,
                    onClick = { viewModel.loadMessages(isSent = true) }
                ) {
                    Text("Sent", modifier = Modifier.padding(12.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
            ) {
                if (messages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isLockedMode) {
                                "No locked capsules."
                            } else {
                                "No unlocked capsules yet."
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        items(messages) { message ->
                            if (isLockedMode) {
                                LockedCapsuleCard(message = message)
                            } else {
                                UnlockedCapsuleCard(
                                    message = message,
                                    onClick = {
                                        if (message.isUnlocked) {
                                            val intent = Intent(context, MessageDetailsActivity::class.java)
                                            intent.putExtra("message_id", message.id)
                                            context.startActivity(intent)
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Open this capsule from the main screen first.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockedCapsuleCard(message: MessagesEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = GiftLockPolicy().displayTitle(message),
                    style = MaterialTheme.typography.titleMedium
                )
                if (message.senderUsername.isNotEmpty() || message.recipientUsername.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "From: ${message.senderUsername.ifEmpty { "Self" }} → To: ${message.recipientUsername.ifEmpty { "Self" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun UnlockedCapsuleCard(message: MessagesEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = message.title, style = MaterialTheme.typography.titleMedium)

                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = "Unlocked",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Category: ${message.category}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (message.senderUsername.isNotEmpty() || message.recipientUsername.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "From: ${message.senderUsername.ifEmpty { "Self" }} → To: ${message.recipientUsername.ifEmpty { "Self" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            val visibleGift = if (message.isUnlocked) GiftLockPolicy().visibleGift(message) else null
            if (visibleGift != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "🎁 ${visibleGift.giftName} — code: ${visibleGift.giftCode}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            if (!message.isUnlocked) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "✨ Ready to open from the main screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
