package com.example.echobox.ui.main

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GiftStoreLaunchTest {

    private class ThrowingContext(base: Context) : ContextWrapper(base) {
        override fun startActivity(intent: Intent?) {
            throw ActivityNotFoundException("No EchoGift installed")
        }
    }

    private class RecordingContext(base: Context) : ContextWrapper(base) {
        var startedIntent: Intent? = null

        override fun startActivity(intent: Intent?) {
            startedIntent = intent
        }
    }

    @Test
    fun giftStoreUri_usesEchoGiftBrowseDeepLink() {
        assertEquals("echogift://browse", GIFT_STORE_URI)
    }

    @Test
    fun openGiftStore_launchesEchoGiftBrowseIntent() {
        val context = RecordingContext(ApplicationProvider.getApplicationContext())

        assertTrue(openGiftStore(context))

        val intent = context.startedIntent
        assertNotNull(intent)
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals(Uri.parse("echogift://browse"), intent.data)
        assertEquals("echogift", intent.data?.scheme)
        assertEquals("browse", intent.data?.host)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun openGiftStore_whenEchoGiftIsNotInstalled_reportsFailureWithoutCrashing() {
        val context = ThrowingContext(ApplicationProvider.getApplicationContext())

        assertFalse(openGiftStore(context))
        assertEquals("EchoGift is not installed on this device", ShadowToast.getTextOfLatestToast())
    }
}
