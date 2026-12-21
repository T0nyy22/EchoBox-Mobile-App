package com.example.echobox.data

import com.example.echobox.data.local.UserDao
import com.example.echobox.data.local.UserEntity
import com.example.echobox.data.repository.AuthRepository
import com.example.echobox.data.repository.AuthResult
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class AuthRepositoryTest {

    @Mock
    private lateinit var userDao: UserDao

    private lateinit var closeable: AutoCloseable
    private lateinit var repository: AuthRepository

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        repository = AuthRepository(userDao)
    }

    @After
    fun tearDown() {
        closeable.close()
    }

    @Test
    fun register_newUser_isInsertedAndSucceeds() = runTest {
        whenever(userDao.getUserByUsername("userA")).thenReturn(null)
        whenever(userDao.insertUser(any())).thenReturn(1L)

        val result = repository.register("User A", "  userA  ", "pass123")

        assertEquals(AuthResult.Success("userA"), result)
        val captor = argumentCaptor<UserEntity>()
        verify(userDao).insertUser(captor.capture())
        assertEquals(UserEntity("userA", "pass123", "User A"), captor.firstValue)
    }

    @Test
    fun register_existingUsername_failsAndDoesNotInsert() = runTest {
        whenever(userDao.getUserByUsername("userA"))
            .thenReturn(UserEntity("userA", "old", "Old A"))

        val result = repository.register("User A", "userA", "pass123")

        assertEquals(AuthResult.Failure(AuthRepository.MSG_USERNAME_TAKEN), result)
        verify(userDao, never()).insertUser(any())
    }

    @Test
    fun register_blankFields_failWithoutTouchingTheDatabase() = runTest {
        val expected = AuthResult.Failure(AuthRepository.MSG_FILL_ALL)

        assertEquals(expected, repository.register("", "userA", "pass"))
        assertEquals(expected, repository.register("User A", "   ", "pass"))
        assertEquals(expected, repository.register("User A", "userA", ""))

        verifyNoInteractions(userDao)
    }

    // ---------- login ----------

    @Test
    fun login_correctCredentials_succeeds() = runTest {
        whenever(userDao.login("userB", "secret"))
            .thenReturn(UserEntity("userB", "secret", "User B"))

        val result = repository.login(" userB ", "secret")

        assertEquals(AuthResult.Success("userB"), result)
        verify(userDao).login("userB", "secret")
    }

    @Test
    fun login_wrongPassword_fails() = runTest {
        whenever(userDao.login("userB", "wrong")).thenReturn(null)

        val result = repository.login("userB", "wrong")

        assertEquals(AuthResult.Failure(AuthRepository.MSG_INVALID_CREDENTIALS), result)
    }

    @Test
    fun login_blankFields_failWithoutTouchingTheDatabase() = runTest {
        val expected = AuthResult.Failure(AuthRepository.MSG_FILL_ALL)

        assertEquals(expected, repository.login("", "secret"))
        assertEquals(expected, repository.login("userB", ""))

        verifyNoInteractions(userDao)
    }
}