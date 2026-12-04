package com.example.echobox.ui.main.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.echobox.agent.CapsuleAgentClient
import kotlinx.coroutines.launch

@Composable
fun AgentAssistantDialog(
    agentClient: CapsuleAgentClient,
    onDismiss: () -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Ask me to create, list, unlock, or delete a time capsule.") }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EchoBox AI Agent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = reply,
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Tell the agent what to do...") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    minLines = 2
                )

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && prompt.isNotBlank(),
                onClick = {
                    val textToSend = prompt.trim()
                    prompt = ""
                    isLoading = true
                    coroutineScope.launch {
                        try {
                            reply = agentClient.sendPrompt(textToSend)
                        } catch (e: Exception) {
                            reply = "Error: ${e.message ?: "Network request failed"}"
                        } finally {
                            isLoading = false
                        }
                    }
                }
            ) {
                Text("Run")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
