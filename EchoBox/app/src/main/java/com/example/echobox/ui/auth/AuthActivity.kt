package com.example.echobox.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.echobox.data.local.MessagesDatabase
import com.example.echobox.data.local.SessionManager
import com.example.echobox.data.local.UserDao
import com.example.echobox.data.local.UserEntity
import com.example.echobox.ui.main.MainActivity
import com.example.echobox.ui.theme.EchoBoxTheme
import kotlinx.coroutines.launch

class AuthActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sessionManager = SessionManager(this)
        if (sessionManager.isLoggedIn()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        val database = MessagesDatabase.getInstance(applicationContext)
        val userDao = database.userDao()

        setContent {
            EchoBoxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AuthScreen(
                        onLoginSuccess = { username ->
                            sessionManager.saveLoggedInUser(username)
                            startActivity(Intent(this@AuthActivity, MainActivity::class.java))
                            finish()
                        },
                        userDao = userDao
                    )
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    onLoginSuccess: (String) -> Unit,
    userDao: UserDao
) {
    var isRegisterMode by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "EchoBox",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isRegisterMode) "Create an Account" else "Welcome Back",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (isRegisterMode) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val trimmedUsername = username.trim()
                val trimmedPassword = password
                val trimmedDisplayName = displayName.trim()

                if (isRegisterMode) {
                    if (trimmedDisplayName.isEmpty() || trimmedUsername.isEmpty() || trimmedPassword.isEmpty()) {
                        errorMessage = "Please fill in all fields"
                        return@Button
                    }
                } else {
                    if (trimmedUsername.isEmpty() || trimmedPassword.isEmpty()) {
                        errorMessage = "Please fill in all fields"
                        return@Button
                    }
                }

                isLoading = true
                errorMessage = ""

                coroutineScope.launch {
                    if (isRegisterMode) {
                        val existingUser = userDao.getUserByUsername(trimmedUsername)
                        if (existingUser != null) {
                            errorMessage = "Username is already taken"
                            isLoading = false
                        } else {
                            val newUser = UserEntity(
                                username = trimmedUsername,
                                password = trimmedPassword,
                                displayName = trimmedDisplayName
                            )
                            userDao.insertUser(newUser)
                            isLoading = false
                            onLoginSuccess(trimmedUsername)
                        }
                    } else {
                        val user = userDao.login(trimmedUsername, trimmedPassword)
                        if (user != null) {
                            isLoading = false
                            onLoginSuccess(user.username)
                        } else {
                            errorMessage = "Invalid username or password"
                            isLoading = false
                        }
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(if (isRegisterMode) "Register" else "Login")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TextButton(
            onClick = {
                isRegisterMode = !isRegisterMode
                errorMessage = ""
            }
        ) {
            Text(
                if (isRegisterMode) "Already have an account? Login" else "Don't have an account? Register"
            )
        }
    }
}
