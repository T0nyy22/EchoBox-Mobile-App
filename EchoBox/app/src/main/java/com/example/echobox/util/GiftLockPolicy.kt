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

    /**
     * The gift name and code, but only once the unlock date has been reached.
     * While the capsule is still locked both values stay hidden (null).
     */
    fun visibleGift(message: MessagesEntity, now: Long = timeProvider.now()): GiftLink? {
        if (!isUnlockDateReached(message, now)) return null
        val name = message.giftName?.trim().orEmpty()
        val code = message.giftCode?.trim().orEmpty()
        if (name.isEmpty() || code.isEmpty()) return null
        return GiftLink(giftName = name, giftCode = code)
    }

    /** The gift code if it may be shown right now, otherwise null. */
    fun visibleGiftCode(message: MessagesEntity, now: Long = timeProvider.now()): String? =
        if (isUnlockDateReached(message, now)) message.giftCode else null

    /** True when the capsule has gift data that must stay hidden while it is locked. */
    fun hasGift(message: MessagesEntity): Boolean =
        !message.giftName.isNullOrBlank() || !message.giftCode.isNullOrBlank()

    /**
     * Title that is safe to show while the capsule is locked. Capsules created by older
     * builds prefilled "Gift: <name>"; mask that so the gift name stays hidden until unlock.
     */
    fun displayTitle(message: MessagesEntity, now: Long = timeProvider.now()): String {
        val title = message.title
        val giftName = message.giftName?.trim().orEmpty()
        if (giftName.isEmpty() || isUnlockDateReached(message, now)) return title
        val trimmedTitle = title.trim()
        val leaksGiftName = trimmedTitle.equals(giftName, ignoreCase = true) ||
            trimmedTitle.equals("Gift: $giftName", ignoreCase = true)
        return if (leaksGiftName) "Gift Capsule" else title
    }
}