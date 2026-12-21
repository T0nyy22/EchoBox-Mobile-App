package com.example.echobox.util

import com.example.echobox.data.local.MessagesEntity

interface TimeProvider {
    fun now(): Long
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Long = System.currentTimeMillis()
}

class GiftLockPolicy(private val timeProvider: TimeProvider = SystemTimeProvider) {

    fun isUnlockDateReached(message: MessagesEntity, now: Long = timeProvider.now()): Boolean =
        message.targetedDate <= now

    /** The gift code if it may be shown right now, otherwise null. */
    fun visibleGiftCode(message: MessagesEntity, now: Long = timeProvider.now()): String? =
        if (isUnlockDateReached(message, now)) message.giftCode else null
}