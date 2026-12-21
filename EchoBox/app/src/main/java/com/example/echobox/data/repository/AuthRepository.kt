package com.example.echobox.data.repository

import com.example.echobox.data.local.UserDao
import com.example.echobox.data.local.UserEntity

sealed class AuthResult {
    data class Success(val username: String) : AuthResult()
    data class Failure(val message: String) : AuthResult()
}

class AuthRepository(private val userDao: UserDao) {

    suspend fun register(displayName: String, username: String, password: String): AuthResult {
        val trimmedName = displayName.trim()
        val trimmedUsername = username.trim()
        if (trimmedName.isEmpty() || trimmedUsername.isEmpty() || password.isEmpty()) {
            return AuthResult.Failure(MSG_FILL_ALL)
        }
        if (userDao.getUserByUsername(trimmedUsername) != null) {
            return AuthResult.Failure(MSG_USERNAME_TAKEN)
        }
        userDao.insertUser(
            UserEntity(
                username = trimmedUsername,
                password = password,
                displayName = trimmedName
            )
        )
        return AuthResult.Success(trimmedUsername)
    }

    suspend fun login(username: String, password: String): AuthResult {
        val trimmedUsername = username.trim()
        if (trimmedUsername.isEmpty() || password.isEmpty()) {
            return AuthResult.Failure(MSG_FILL_ALL)
        }
        val user = userDao.login(trimmedUsername, password)
            ?: return AuthResult.Failure(MSG_INVALID_CREDENTIALS)
        return AuthResult.Success(user.username)
    }

    companion object {
        const val MSG_FILL_ALL = "Please fill in all fields"
        const val MSG_USERNAME_TAKEN = "Username is already taken"
        const val MSG_INVALID_CREDENTIALS = "Invalid username or password"
    }
}