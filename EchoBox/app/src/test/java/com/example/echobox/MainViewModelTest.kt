package com.example.echobox

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.echobox.data.local.MessagesDao
import com.example.echobox.data.local.MessagesEntity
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
class MainViewModelTest {

    private lateinit var dao: MessagesDao
    private lateinit var viewModel: MainViewModel
    private lateinit var appContext: Context

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        dao = mock()
        appContext = ApplicationProvider.getApplicationContext()

        runBlocking {
            whenever(dao.getAllMessages()).thenReturn(emptyList())
        }

        viewModel = MainViewModel(
            dao = dao,
            context = appContext,
            ioDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // Test 1: Add Message
    @Test
    fun testAddMessage() = runTest {
        whenever(dao.insertMessage(any())).thenReturn(1L)

        viewModel.addMessage(
            title = "Future Message",
            messageText = "Hello Future Me",
            category = "Personal",
            targetedDate = System.currentTimeMillis() - 1000,
            imageUri = null
        )

        advanceUntilIdle()

        val captor = argumentCaptor<MessagesEntity>()

        verify(dao).insertMessage(captor.capture())

        val insertedMessage = captor.firstValue

        assertEquals("Future Message", insertedMessage.title)
        assertEquals("Hello Future Me", insertedMessage.message)
        assertEquals("Personal", insertedMessage.category)
        assertNull(insertedMessage.image)
        assertTrue(insertedMessage.isUnlocked)
    }

    // Test 2: Update Message
    @Test
    fun testUpdateMessage() {
        runTest {
            val oldMessage = MessagesEntity(
                id = 5,
                title = "Old Title",
                message = "Old Message",
                targetedDate = System.currentTimeMillis() - 1000,
                image = "photos/old_image.jpg",
                isUnlocked = true,
                category = "Personal"
            )

            viewModel.updateMessage(
                oldMessage = oldMessage,
                title = "Updated Title",
                messageText = "Updated Message",
                category = "Work",
                targetedDate = System.currentTimeMillis() - 1000,
                imageUri = null
            )

            val captor = argumentCaptor<MessagesEntity>()
            advanceUntilIdle()
            verify(dao).updateMessage(captor.capture())

            val updatedMessage = captor.firstValue

            assertEquals("Updated Title", updatedMessage.title)
            assertEquals("Updated Message", updatedMessage.message)
            assertEquals("Work", updatedMessage.category)
            assertEquals("photos/old_image.jpg", updatedMessage.image)
            assertTrue(updatedMessage.isUnlocked)
        }
    }

    // Test 3: Delete Message
    @Test
    fun testDeleteMessage() {
        runTest {
            val message = MessagesEntity(
                id = 10,
                title = "Delete Me",
                message = "Test",
                targetedDate = System.currentTimeMillis() - 1000,
                image = null,
                isUnlocked = true,
                category = "Personal"
            )

            viewModel.deleteMessage(message)
            advanceUntilIdle()
            verify(dao).deleteMessage(message)
        }
    }

    // Test 4: Unlock Message
    @Test
    fun testUnlockMessage() {
        runTest {
            val message = MessagesEntity(
                id = 20,
                title = "Locked Message",
                message = "Unlock me",
                targetedDate = System.currentTimeMillis() - 1000,
                image = null,
                isUnlocked = false,
                category = "Personal"
            )

            viewModel.unlockMessage(message)

            val captor = argumentCaptor<MessagesEntity>()
            advanceUntilIdle()
            verify(dao).updateMessage(captor.capture())

            assertTrue(captor.firstValue.isUnlocked)
        }
    }

    // Test 5: Cannot unlock before target date
    @Test
    fun testUnlockFutureMessage() {
        runTest {
            val message = MessagesEntity(
                id = 21,
                title = "Future Message",
                message = "Not yet",
                targetedDate = System.currentTimeMillis() + 60_000,
                image = null,
                isUnlocked = false,
                category = "Personal"
            )

            viewModel.unlockMessage(message)
            advanceUntilIdle()
            verify(dao, never()).updateMessage(any())
        }
    }

    // Test 6: Load Messages
    @Test
    fun testLoadMessages() {
        runTest {
            viewModel.loadMessages()
            advanceUntilIdle()
            verify(dao, org.mockito.kotlin.atLeastOnce()).getAllMessages()
        }
    }
}
