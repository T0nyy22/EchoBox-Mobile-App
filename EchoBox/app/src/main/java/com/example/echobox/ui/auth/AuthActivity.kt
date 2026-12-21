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
import com.example.echobox.data.repository.AuthRepository
import com.example.echobox.data.repository.AuthResult
import android.net.Uri

class AuthActivity : ComponentActivity() {

    // Gift deep link waiting for the user to finish logging in.
    private var pendingGiftUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sessionManager = SessionManager(this)
        if (sessionManager.isLoggedIn()) {
            launchMain(intent?.data)
            return
        }

        pendingGiftUri = intent?.data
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
                            launchMain(pendingGiftUri)
                        },
                        userDao = userDao
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (SessionManager(this).isLoggedIn()) {
            launchMain(intent.data)
            return
        }
        pendingGiftUri = intent.data
    }

    // Opens MainActivity and forwards a gift deep link (if any) so it survives the login step.
    // CLEAR_TOP + SINGLE_TOP reuses an already-running MainActivity (delivering the link through
    // onNewIntent) instead of stacking duplicate instances.
    private fun launchMain(giftData: Uri?) {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                data = giftData
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        )
        finish()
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
    val authRepository = remember(userDao) { AuthRepository(userDao) }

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
                isLoading = true
                errorMessage = ""

                coroutineScope.launch {
                    val result = if (isRegisterMode) {
                        authRepository.register(displayName, username, password)
                    } else {
                        authRepository.login(username, password)
                    }
                    isLoading = false
                    when (result) {
                        is AuthResult.Success -> onLoginSuccess(result.username)
                        is AuthResult.Failure -> errorMessage = result.message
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
