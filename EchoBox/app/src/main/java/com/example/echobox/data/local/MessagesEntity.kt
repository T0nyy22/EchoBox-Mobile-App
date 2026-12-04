package com.example.echobox.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.echobox.data.model.MessageCategory

@Entity(tableName = "messages")
data class MessagesEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val message: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val targetedDate: Long,
    val image: String? = null,
    val isUnlocked: Boolean = false,
    val category: String = MessageCategory.PERSONAL,
    val senderUsername: String = "",
    val recipientUsername: String = "",
    val giftName: String? = null,
    val giftCode: String? = null
)
