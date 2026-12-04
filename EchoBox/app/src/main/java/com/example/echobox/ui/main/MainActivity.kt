package com.example.echobox.ui.main

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.echobox.BuildConfig
import com.example.echobox.agent.CapsuleAgentClient
import com.example.echobox.agent.CapsuleAgentTools
import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesDatabase
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.SessionManager
import com.example.echobox.data.local.UserDao
import com.example.echobox.data.model.MessageCategory
import com.example.echobox.notifications.CapsuleNotificationHelper
import com.example.echobox.ui.auth.AuthActivity
import com.example.echobox.ui.capsules.CapsuleListActivity
import com.example.echobox.ui.capsules.MessageDetailsActivity
import com.example.echobox.ui.theme.EchoBoxTheme
import com.example.echobox.util.ImageStorageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sessionManager = SessionManager(this)
        val currentUsername = sessionManager.getLoggedInUser()
        if (currentUsername == null) {
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= 33) {
            if (
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
        val database = MessagesDatabase.getInstance(applicationContext)
        val dao = database.messagesDao()
        val userDao = database.userDao()

        setContent {
            EchoBoxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: MainViewModel = viewModel(
                        factory = object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                return MainViewModel(
                                    dao = dao,
                                    userDao = userDao,
                                    currentUsername = currentUsername,
                                    context = applicationContext
                                ) as T
                            }
                        }
                    )

                    MainScreen(
                        viewModel = viewModel,
                        sessionManager = sessionManager,
                        currentUsername = currentUsername
                    )
                }
            }
        }
    }
}

class MainViewModel(
    private val dao: MessagesDao,
    context: Context,
    val userDao: UserDao? = null,
    val currentUsername: String = "",
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val imageStorageManager = ImageStorageManager(context)
    private val notificationHelper = CapsuleNotificationHelper(context)
    val agentTools = CapsuleAgentTools(
        dao = dao,
        imageStorageManager = imageStorageManager,
        sessionManager = SessionManager(context),
        onDataChanged = { loadMessages() }
    )

    val agentClient = CapsuleAgentClient(
        apiKey = BuildConfig.GEMINI_API_KEY,
        tools = agentTools
    )

    private val _messages = MutableStateFlow<List<MessagesEntity>>(emptyList())
    val messages: StateFlow<List<MessagesEntity>> = _messages.asStateFlow()

    var isSentTab by mutableStateOf(false)
        private set

    init {
        loadMessages()
    }

    fun loadMessages(isSent: Boolean = isSentTab) {
        isSentTab = isSent
        viewModelScope.launch {
            val fetched = if (currentUsername.isEmpty()) {
                dao.getAllMessages()
            } else if (isSentTab) {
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
            _messages.value = fetched
        }
    }

    fun addMessage(
        title: String,
        messageText: String,
        category: String,
        targetedDate: Long,
        imageUri: String?,
        recipientUsername: String = currentUsername
    ) {
        viewModelScope.launch {

            val permanentImagePath = withContext(ioDispatcher) {
                imageUri?.let {
                    imageStorageManager.saveImage(it)
                }
            }

            val newMessage = MessagesEntity(
                title = title,
                message = messageText,
                category = category,
                targetedDate = targetedDate,
                image = permanentImagePath,
                isUnlocked = targetedDate <= System.currentTimeMillis(),
                senderUsername = currentUsername,
                recipientUsername = recipientUsername
            )

            val insertedId = dao.insertMessage(newMessage)

            if (targetedDate > System.currentTimeMillis()) {
                notificationHelper.scheduleNotification(
                    messageId = insertedId.toInt(),
                    title = title,
                    targetDate = targetedDate
                )
            }

            loadMessages()
        }
    }

    fun updateMessage(
        oldMessage: MessagesEntity,
        title: String,
        messageText: String,
        category: String,
        targetedDate: Long,
        imageUri: String?,
        recipientUsername: String = oldMessage.recipientUsername
    ) {
        viewModelScope.launch {

            val newImagePath = withContext(ioDispatcher) {
                imageUri?.let {
                    imageStorageManager.saveImage(it)
                }
            }

            val finalImagePath = newImagePath ?: oldMessage.image

            val updatedMessage = oldMessage.copy(
                title = title,
                message = messageText,
                category = category,
                targetedDate = targetedDate,
                image = finalImagePath,
                isUnlocked = targetedDate <= System.currentTimeMillis(),
                recipientUsername = recipientUsername
            )
            dao.updateMessage(updatedMessage)
            notificationHelper.cancelNotification(oldMessage.id)

            if (targetedDate > System.currentTimeMillis()) {
                notificationHelper.scheduleNotification(
                    messageId = oldMessage.id,
                    title = title,
                    targetDate = targetedDate
                )
            }

            if (newImagePath != null && oldMessage.image != null) {
                withContext(ioDispatcher) {
                    imageStorageManager.deleteImage(oldMessage.image)
                }
            }

            loadMessages()
        }
    }

    fun unlockMessage(messageEntity: MessagesEntity) {
        if (messageEntity.targetedDate <= System.currentTimeMillis() && !messageEntity.isUnlocked) {
            viewModelScope.launch {
                val updatedMessage = messageEntity.copy(isUnlocked = true)
                dao.updateMessage(updatedMessage)
                loadMessages()
            }
        }
    }

    fun deleteMessage(messageEntity: MessagesEntity) {
        viewModelScope.launch {
            dao.deleteMessage(messageEntity)
            notificationHelper.cancelNotification(messageEntity.id)
            withContext(ioDispatcher) {
                imageStorageManager.deleteImage(messageEntity.image)
            }
            loadMessages()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    sessionManager: SessionManager,
    currentUsername: String
) {
    val messages by viewModel.messages.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var messageToEdit by remember { mutableStateOf<MessagesEntity?>(null) }
    var selectedFilterCategory by remember { mutableStateOf(MessageCategory.ALL) }
    var filterExpanded by remember { mutableStateOf(false) }
    var showAgentDialog by remember { mutableStateOf(false) }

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
                onDismiss = {
                    showAddDialog = false
                    messageToEdit = null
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
                            recipientUsername
                        )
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

@Composable
fun MessageCard(message: MessagesEntity, currentTime: Long, onUnlock: () -> Unit, onDelete: () -> Unit, onUpdate: () -> Unit, onClick: () -> Unit) {
    val isTimeReached = message.targetedDate <= currentTime
    val dateFormat = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault())
    val targetDateStr = dateFormat.format(Date(message.targetedDate))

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
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Category: ${message.category}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (message.isUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    contentDescription = "Status",
                    tint = if (message.isUnlocked || isTimeReached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Target Date: $targetDateStr", style = MaterialTheme.typography.bodySmall)
            if (message.senderUsername.isNotEmpty() || message.recipientUsername.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "From: ${message.senderUsername.ifEmpty { "Self" }}  →  To: ${message.recipientUsername.ifEmpty { "Self" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (!message.isUnlocked) {
                Text(
                    text = if (isTimeReached) {
                        "✨ Time capsule is ready to be opened!"
                    } else {
                        "🔒 Locked until target date is reached."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isTimeReached) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isTimeReached && !message.isUnlocked) {
                    Button(onClick = onUnlock) {
                        Text("Open Capsule")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (message.isUnlocked) {
                    TextButton(onClick = onUpdate) {
                        Text("Update", color = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun AddMessageDialog(
    messageToEdit: MessagesEntity?,
    userDao: UserDao?,
    currentUsername: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, String?, String) -> Unit
) {
    var title by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.title ?: "")
    }

    var content by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.message ?: "")
    }

    var recipientUsernameInput by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.recipientUsername ?: "")
    }

    var recipientError by remember { mutableStateOf("") }
    var isCheckingUser by remember { mutableStateOf(false) }

    var selectedImageUri by remember(messageToEdit) {
        mutableStateOf<Uri?>(null)
    }

    var selectedCategory by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.category ?: MessageCategory.PERSONAL)
    }
    var expanded by remember {
        mutableStateOf(false)
    }

    val coroutineScope = rememberCoroutineScope()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    val calendar = remember(messageToEdit) {
        Calendar.getInstance().apply {
            if (messageToEdit != null) {
                timeInMillis = messageToEdit.targetedDate
            } else {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    var targetMillis by remember(messageToEdit) {
        mutableStateOf(calendar.timeInMillis)
    }

    val context = LocalContext.current
    val dateFormat = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (messageToEdit == null) "Create Time Capsule" else "Update Time Capsule")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Secret Message") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                OutlinedTextField(
                    value = recipientUsernameInput,
                    onValueChange = {
                        recipientUsernameInput = it
                        recipientError = ""
                    },
                    label = { Text("Recipient Username (leave empty for self)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = recipientError.isNotEmpty()
                )

                if (recipientError.isNotEmpty()) {
                    Text(
                        text = recipientError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Category: $selectedCategory")
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select Category"
                        )
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MessageCategory.categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (selectedImageUri == null) "Attach Image" else "Image Selected ✓")
                }

                if (selectedImageUri != null) {
                    AsyncImage(
                        model = selectedImageUri,
                        contentDescription = "Selected Image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                OutlinedTextField(
                    value = dateFormat.format(Date(targetMillis)),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Unlock Date & Time") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    calendar.set(Calendar.YEAR, year)
                                    calendar.set(Calendar.MONTH, month)
                                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                                            calendar.set(Calendar.MINUTE, minute)
                                            targetMillis = calendar.timeInMillis
                                        },
                                        calendar.get(Calendar.HOUR_OF_DAY),
                                        calendar.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                    enabled = false,
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isCheckingUser,
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        val trimmedRecipient = recipientUsernameInput.trim()
                        if (trimmedRecipient.isEmpty() || trimmedRecipient == currentUsername) {
                            onSave(
                                title,
                                content,
                                selectedCategory,
                                targetMillis,
                                selectedImageUri?.toString(),
                                currentUsername
                            )
                        } else if (userDao != null) {
                            isCheckingUser = true
                            recipientError = ""
                            coroutineScope.launch {
                                val user = userDao.getUserByUsername(trimmedRecipient)
                                isCheckingUser = false
                                if (user == null) {
                                    recipientError = "User not found"
                                } else {
                                    onSave(
                                        title,
                                        content,
                                        selectedCategory,
                                        targetMillis,
                                        selectedImageUri?.toString(),
                                        trimmedRecipient
                                    )
                                }
                            }
                        } else {
                            onSave(
                                title,
                                content,
                                selectedCategory,
                                targetMillis,
                                selectedImageUri?.toString(),
                                trimmedRecipient
                            )
                        }
                    }
                }
            ) {
                if (isCheckingUser) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(if (messageToEdit == null) "Seal Capsule" else "Save Changes")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AgentAssistantDialog(
    agentClient: CapsuleAgentClient,
    onDismiss: () -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Ask me to create, list, unlock, or delete a time capsule.") }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EchoBox AI Agent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = reply,
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Tell the agent what to do...") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    minLines = 2
                )

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && prompt.isNotBlank(),
                onClick = {
                    val textToSend = prompt.trim()
                    prompt = ""
                    isLoading = true
                    coroutineScope.launch {
                        try {
                            reply = agentClient.sendPrompt(textToSend)
                        } catch (e: Exception) {
                            reply = "Error: ${e.message ?: "Network request failed"}"
                        } finally {
                            isLoading = false
                        }
                    }
                }
            ) {
                Text("Run")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
