package com.example.echobox.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.echobox.data.local.MessagesDatabase
import com.example.echobox.data.local.SessionManager
import com.example.echobox.ui.auth.AuthActivity
import com.example.echobox.ui.theme.EchoBoxTheme
import android.widget.Toast
import com.example.echobox.util.GiftLinkParser

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sessionManager = SessionManager(this)
        val currentUsername = sessionManager.getLoggedInUser()
        if (currentUsername == null) {
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= 33) {
            if (
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
        val linkData = if (savedInstanceState == null) intent?.dataString else null
        val incomingGift = GiftLinkParser.parse(linkData)
        if (linkData != null && incomingGift == null) {
            Toast.makeText(this, "Invalid gift link", Toast.LENGTH_LONG).show()
        }
        val database = MessagesDatabase.getInstance(applicationContext)
        val dao = database.messagesDao()
        val userDao = database.userDao()

        setContent {
            EchoBoxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: MainViewModel = viewModel(
                        factory = object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                return MainViewModel(
                                    dao = dao,
                                    userDao = userDao,
                                    currentUsername = currentUsername,
                                    context = applicationContext
                                ) as T
                            }
                        }
                    )

                    MainScreen(
                        viewModel = viewModel,
                        sessionManager = sessionManager,
                        currentUsername = currentUsername,
                        incomingGift = incomingGift
                    )
                }
            }
        }
    }
}
