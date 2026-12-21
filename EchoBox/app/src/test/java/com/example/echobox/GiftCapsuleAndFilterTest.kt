package com.example.echobox

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.UserDao
import com.example.echobox.ui.main.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config


@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GiftCapsuleAndFilterTest {

    private lateinit var dao: MessagesDao
    private lateinit var userDao: UserDao
    private lateinit var appContext: Context
    private val testDispatcher = StandardTestDispatcher()

    private fun msg(id: Int, sender: String, recipient: String) = MessagesEntity(
        id = id,
        title = "Capsule $id",
        message = "text $id",
        targetedDate = System.currentTimeMillis() + 60_000,
        senderUsername = sender,
        recipientUsername = recipient
    )

    private fun viewModelFor(username: String) = MainViewModel(
        dao = dao,
        context = appContext,
        userDao = userDao,
        currentUsername = username,
        ioDispatcher = testDispatcher
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        dao = mock()
        userDao = mock()
        appContext = ApplicationProvider.getApplicationContext()

        runBlocking {
            whenever(dao.getAllMessages()).thenReturn(emptyList())
            whenever(dao.getReceivedMessages(any())).thenReturn(emptyList())
            whenever(dao.getSentMessages(any())).thenReturn(emptyList())
            whenever(dao.insertMessage(any())).thenReturn(1L)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun addMessage_withGift_savesGiftFieldsSenderAndRecipient() = runTest {
        val viewModel = viewModelFor("userA")

        viewModel.addMessage(
            title = "Gift: Spotify",
            messageText = "Happy birthday!",
            category = "Gifts",
            targetedDate = System.currentTimeMillis() + 86_400_000,
            imageUri = null,
            recipientUsername = "userB",
            giftName = "Spotify",
            giftCode = "ABCD-1234"
        )
        advanceUntilIdle()

        val captor = argumentCaptor<MessagesEntity>()
        verify(dao).insertMessage(captor.capture())
        val saved = captor.firstValue

        assertEquals("Spotify", saved.giftName)
        assertEquals("ABCD-1234", saved.giftCode)
        assertEquals("userA", saved.senderUsername)
        assertEquals("userB", saved.recipientUsername)
        assertEquals("Gifts", saved.category)
        assertTrue(!saved.isUnlocked) // future date -> still locked
    }

    @Test
    fun addMessage_withoutGift_hasNoGiftFields() = runTest {
        val viewModel = viewModelFor("userA")

        viewModel.addMessage(
            title = "Note",
            messageText = "to future me",
            category = "Personal",
            targetedDate = System.currentTimeMillis() + 86_400_000,
            imageUri = null
        )
        advanceUntilIdle()

        val captor = argumentCaptor<MessagesEntity>()
        verify(dao).insertMessage(captor.capture())
        assertNull(captor.firstValue.giftName)
        assertNull(captor.firstValue.giftCode)
        assertEquals("userA", captor.firstValue.recipientUsername) // defaults to self
    }

    @Test
    fun receivedTab_showsOnlyMessagesAddressedToTheLoggedInUser() = runTest {
        val forB = listOf(msg(1, "userA", "userB"))
        whenever(dao.getReceivedMessages("userB")).thenReturn(forB)

        val viewModel = viewModelFor("userB")
        advanceUntilIdle()

        assertEquals(forB, viewModel.messages.value)
        verify(dao).getReceivedMessages("userB")
        verify(dao, never()).getSentMessages(any())
    }

    @Test
    fun sentTab_showsOnlyMessagesSentByTheLoggedInUser() = runTest {
        val sentByA = listOf(msg(1, "userA", "userB"), msg(2, "userA", "userA"))
        whenever(dao.getSentMessages("userA")).thenReturn(sentByA)

        val viewModel = viewModelFor("userA")
        advanceUntilIdle()
        viewModel.loadMessages(isSent = true)
        advanceUntilIdle()

        assertEquals(sentByA, viewModel.messages.value)
        verify(dao).getSentMessages("userA")
    }

    @Test
    fun switchingUsers_neverMixesMessages() = runTest {
        val forA = listOf(msg(1, "userB", "userA"))
        val forB = listOf(msg(2, "userA", "userB"))
        whenever(dao.getReceivedMessages("userA")).thenReturn(forA)
        whenever(dao.getReceivedMessages("userB")).thenReturn(forB)

        val vmA = viewModelFor("userA")
        advanceUntilIdle()
        val vmB = viewModelFor("userB")
        advanceUntilIdle()

        assertEquals(forA, vmA.messages.value)
        assertEquals(forB, vmB.messages.value)
    }

    @Test
    fun receivedTab_fallback_doesNotLeakOtherUsersMessages() = runTest {
        // userC has nothing addressed to them -> ViewModel falls back to getAllMessages().
        whenever(dao.getAllMessages()).thenReturn(
            listOf(
                msg(1, "userA", "userB"),   // someone else's -> must NOT appear
                msg(2, "userA", "userC"),   // addressed to C
                msg(3, "legacy", "")        // old message with no recipient
            )
        )

        val viewModel = viewModelFor("userC")
        advanceUntilIdle()

        assertEquals(listOf(2, 3), viewModel.messages.value.map { it.id })
    }
}