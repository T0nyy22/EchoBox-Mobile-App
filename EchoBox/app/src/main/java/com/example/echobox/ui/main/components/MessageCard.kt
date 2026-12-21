package com.example.echobox.ui.main.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.echobox.data.local.MessagesEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.echobox.util.GiftLockPolicy

@Composable
fun MessageCard(
    message: MessagesEntity,
    currentTime: Long,
    onUnlock: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: () -> Unit,
    onClick: () -> Unit
) {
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

            if (message.giftName != null) {
                Spacer(modifier = Modifier.height(4.dp))
                val visibleCode = GiftLockPolicy().visibleGiftCode(message, currentTime)
                Text(
                    text = if (visibleCode != null) {
                        "${message.giftName} — code: $visibleCode"
                    } else {
                        "${message.giftName} — code hidden until unlock date"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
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
