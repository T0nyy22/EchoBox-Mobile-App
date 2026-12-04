package com.example.echobox.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface MessagesDao {

    @Insert
    suspend fun insertMessage(message: MessagesEntity) : Long

    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun getAllMessages() : List<MessagesEntity>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getMessageById(id: Int): MessagesEntity?

    @Query("SELECT * FROM messages WHERE targetedDate > :now ORDER BY createdAt ASC")
    suspend fun getLockedMessages(now: Long): List<MessagesEntity>

    @Query("SELECT * FROM messages WHERE targetedDate <= :now ORDER BY createdAt ASC")
    suspend fun getUnlockedMessages(now: Long): List<MessagesEntity>

    @Query("SELECT * FROM messages WHERE recipientUsername = :username ORDER BY createdAt ASC")
    suspend fun getReceivedMessages(username: String): List<MessagesEntity>

    @Query("SELECT * FROM messages WHERE senderUsername = :username ORDER BY createdAt ASC")
    suspend fun getSentMessages(username: String): List<MessagesEntity>

    @Update
    suspend fun updateMessage(message: MessagesEntity)

    @Delete
    suspend fun deleteMessage(message: MessagesEntity)
}
