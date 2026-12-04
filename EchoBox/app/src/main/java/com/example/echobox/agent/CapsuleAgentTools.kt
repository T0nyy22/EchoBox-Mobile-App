package com.example.echobox.agent

import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.SessionManager
import com.example.echobox.data.model.MessageCategory
import com.example.echobox.util.ImageStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CapsuleAgentTools(
    private val dao: MessagesDao,
    private val imageStorageManager: ImageStorageManager,
    private val sessionManager: SessionManager? = null,
    private val onDataChanged: () -> Unit = {}
) {
    private val formatter = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault())

    suspend fun createCapsule(
        title: String,
        message: String,
        category: String = MessageCategory.PERSONAL,
        targetTimestampMillis: Long,
        recipientUsername: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        if (title.isBlank() || message.isBlank()) {
            return@withContext JSONObject().put("error", "Title and message cannot be blank.")
        }

        val validCategory = if (category in MessageCategory.categories) {
            category
        } else {
            MessageCategory.PERSONAL
        }

        val activeUser = sessionManager?.getLoggedInUser() ?: ""
        val targetRecipient = recipientUsername?.trim()?.ifEmpty { null } ?: activeUser

        val now = System.currentTimeMillis()
        val entity = MessagesEntity(
            title = title.trim(),
            message = message.trim(),
            category = validCategory,
            targetedDate = targetTimestampMillis,
            image = null,
            isUnlocked = targetTimestampMillis <= now,
            senderUsername = activeUser,
            recipientUsername = targetRecipient
        )

        val insertedId = dao.insertMessage(entity)
        withContext(Dispatchers.Main) { onDataChanged() }

        JSONObject()
            .put("status", "created")
            .put("id", insertedId)
            .put("title", entity.title)
            .put("category", entity.category)
            .put("targetDate", formatter.format(Date(entity.targetedDate)))
            .put("isUnlocked", entity.isUnlocked)
            .put("senderUsername", entity.senderUsername)
            .put("recipientUsername", entity.recipientUsername)
    }

    suspend fun listCapsules(filter: String = "all"): JSONObject = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val activeUser = sessionManager?.getLoggedInUser() ?: ""

        val all = dao.getAllMessages().let { list ->
            if (activeUser.isNotEmpty()) {
                list.filter {
                    it.recipientUsername == activeUser ||
                    it.senderUsername == activeUser ||
                    (it.recipientUsername.isEmpty() && it.senderUsername.isEmpty())
                }
            } else {
                list
            }
        }

        val selected = when (filter.lowercase(Locale.ROOT)) {
            "locked" -> all.filter { !it.isUnlocked && it.targetedDate > now }
            "ready" -> all.filter { !it.isUnlocked && it.targetedDate <= now }
            "unlocked" -> all.filter { it.isUnlocked }
            else -> all
        }

        val array = JSONArray()
        for (item in selected) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("category", item.category)
                    .put("targetDate", formatter.format(Date(item.targetedDate)))
                    .put("isUnlocked", item.isUnlocked)
                    .put("isTimeReached", item.targetedDate <= now)
                    .put("senderUsername", item.senderUsername)
                    .put("recipientUsername", item.recipientUsername)
            )
        }

        JSONObject()
            .put("count", selected.size)
            .put("capsules", array)
    }

    suspend fun unlockReadyCapsule(capsuleId: Int): JSONObject = withContext(Dispatchers.IO) {
        val existing = dao.getMessageById(capsuleId)
            ?: return@withContext JSONObject().put("error", "Capsule #$capsuleId not found.")

        val now = System.currentTimeMillis()
        if (existing.isUnlocked) {
            return@withContext JSONObject()
                .put("status", "already_unlocked")
                .put("id", existing.id)
                .put("title", existing.title)
        }

        if (existing.targetedDate > now) {
            return@withContext JSONObject()
                .put("status", "denied_locked")
                .put("reason", "Target date has not been reached yet.")
                .put("targetDate", formatter.format(Date(existing.targetedDate)))
        }

        dao.updateMessage(existing.copy(isUnlocked = true))
        withContext(Dispatchers.Main) { onDataChanged() }

        JSONObject()
            .put("status", "unlocked")
            .put("id", existing.id)
            .put("title", existing.title)
            .put("message", existing.message)
    }

    suspend fun deleteCapsule(capsuleId: Int): JSONObject = withContext(Dispatchers.IO) {
        val existing = dao.getMessageById(capsuleId)
            ?: return@withContext JSONObject().put("error", "Capsule #$capsuleId not found.")

        dao.deleteMessage(existing)
        imageStorageManager.deleteImage(existing.image)
        withContext(Dispatchers.Main) { onDataChanged() }

        JSONObject()
            .put("status", "deleted")
            .put("id", existing.id)
            .put("title", existing.title)
    }
}
