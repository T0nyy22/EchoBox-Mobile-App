package com.example.echobox.ui.main

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.echobox.BuildConfig
import com.example.echobox.agent.CapsuleAgentClient
import com.example.echobox.agent.CapsuleAgentTools
import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.SessionManager
import com.example.echobox.data.local.UserDao
import com.example.echobox.notifications.CapsuleNotificationHelper
import com.example.echobox.util.ImageStorageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        recipientUsername: String = currentUsername,
        giftName: String? = null,
        giftCode: String? = null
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
                recipientUsername = recipientUsername,
                giftName = giftName,
                giftCode = giftCode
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
