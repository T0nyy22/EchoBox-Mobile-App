package com.example.echobox.util

import com.example.echobox.data.local.MessagesEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class GiftLockPolicyTest {

    @Mock
    private lateinit var timeProvider: TimeProvider

    private lateinit var closeable: AutoCloseable
    private lateinit var policy: GiftLockPolicy

    private val unlockDate = 1_800_000_000_000L

    private fun giftCapsule(giftCode: String? = "GIFT-CODE-123") = MessagesEntity(
        id = 1,
        message = "Happy birthday",
        title = "Gift: Spotify",
        targetedDate = unlockDate,
        category = "Gifts",
        senderUsername = "userA",
        recipientUsername = "userB",
        giftName = "Spotify",
        giftCode = giftCode
    )

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        policy = GiftLockPolicy(timeProvider)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun giftCode_isHidden_beforeUnlockDate() {
        whenever(timeProvider.now()).thenReturn(unlockDate - 1)

        assertNull(policy.visibleGiftCode(giftCapsule()))
        assertFalse(policy.isUnlockDateReached(giftCapsule()))
    }

    @Test
    fun giftCode_isHidden_longBeforeUnlockDate() {
        whenever(timeProvider.now()).thenReturn(unlockDate - 7L * 24 * 60 * 60 * 1000)

        assertNull(policy.visibleGiftCode(giftCapsule()))
    }

    @Test
    fun giftCode_isVisible_exactlyAtUnlockDate() {
        whenever(timeProvider.now()).thenReturn(unlockDate)

        assertEquals("GIFT-CODE-123", policy.visibleGiftCode(giftCapsule()))
        assertTrue(policy.isUnlockDateReached(giftCapsule()))
    }

    @Test
    fun giftCode_isVisible_afterUnlockDate() {
        whenever(timeProvider.now()).thenReturn(unlockDate + 5_000)

        assertEquals("GIFT-CODE-123", policy.visibleGiftCode(giftCapsule()))
    }

    @Test
    fun giftCode_becomesVisible_whenTimePasses() {
        whenever(timeProvider.now()).thenReturn(unlockDate - 1, unlockDate + 1)

        val capsule = giftCapsule()
        assertNull(policy.visibleGiftCode(capsule))                 // before
        assertEquals("GIFT-CODE-123", policy.visibleGiftCode(capsule)) // after
    }

    @Test
    fun capsuleWithoutGift_returnsNull_evenAfterUnlockDate() {
        whenever(timeProvider.now()).thenReturn(unlockDate + 1)

        assertNull(policy.visibleGiftCode(giftCapsule(giftCode = null)))
    }

    @Test
    fun policy_asksTheClockForTheCurrentTime() {
        whenever(timeProvider.now()).thenReturn(unlockDate + 1)

        policy.visibleGiftCode(giftCapsule())

        verify(timeProvider).now()
    }

    @Test
    fun explicitNow_doesNotUseTheClock() {
        // Used by the UI ticker (MessageCard passes its own currentTime).
        assertNull(policy.visibleGiftCode(giftCapsule(), now = unlockDate - 1))
        assertEquals("GIFT-CODE-123", policy.visibleGiftCode(giftCapsule(), now = unlockDate))

        verifyNoInteractions(timeProvider)
    }

    // ---------- visibleGift: both name and code are hidden until unlock ----------

    @Test
    fun visibleGift_isHidden_beforeUnlockDate() {
        assertNull(policy.visibleGift(giftCapsule(), now = unlockDate - 1))
        assertNull(policy.visibleGift(giftCapsule(), now = unlockDate - 86_400_000L))
    }

    @Test
    fun visibleGift_returnsNameAndCode_exactlyAtUnlockDate() {
        assertEquals(
            GiftLink("Spotify", "GIFT-CODE-123"),
            policy.visibleGift(giftCapsule(), now = unlockDate)
        )
    }

    @Test
    fun visibleGift_isHidden_whenNameOrCodeIsMissing() {
        assertNull(policy.visibleGift(giftCapsule(giftCode = null), now = unlockDate + 1))
        assertNull(policy.visibleGift(giftCapsule(giftCode = "   "), now = unlockDate + 1))
        assertNull(policy.visibleGift(giftCapsule().copy(giftName = null), now = unlockDate + 1))
        assertNull(policy.visibleGift(giftCapsule().copy(giftName = "  "), now = unlockDate + 1))
    }

    @Test
    fun visibleGift_usesClockByDefault() {
        whenever(timeProvider.now()).thenReturn(unlockDate)

        assertEquals(GiftLink("Spotify", "GIFT-CODE-123"), policy.visibleGift(giftCapsule()))
        verify(timeProvider).now()
    }

    @Test
    fun visibleGift_becomesVisible_whenTimePasses() {
        val capsule = giftCapsule()
        assertNull(policy.visibleGift(capsule, now = unlockDate - 1))
        assertEquals(GiftLink("Spotify", "GIFT-CODE-123"), policy.visibleGift(capsule, now = unlockDate))
    }

    @Test
    fun hasGift_detectsGiftFields() {
        assertTrue(policy.hasGift(giftCapsule()))
        assertTrue(policy.hasGift(giftCapsule(giftCode = null)))
        assertTrue(policy.hasGift(giftCapsule().copy(giftName = null)))
        assertFalse(policy.hasGift(giftCapsule().copy(giftName = null, giftCode = null)))
    }
}