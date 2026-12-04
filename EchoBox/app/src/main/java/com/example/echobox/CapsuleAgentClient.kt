package com.example.echobox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone

class CapsuleAgentClient(
    private val apiKey: String,
    private val tools: CapsuleAgentTools,
    private val model: String = "gemini-3.5-flash-lite",
    private val fallbackModels: List<String> = emptyList()
) {
    private fun endpointFor(modelName: String): String =
        "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"

    suspend fun sendPrompt(userPrompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || apiKey == "YOUR_GEMINI_API_KEY") {
            return@withContext "Please set your Gemini API key before using the AI Agent."
        }

        val nowMillis = System.currentTimeMillis()
        val systemInstruction = """
            You are the EchoBox AI Assistant. Help the user manage their time capsules using the provided tools.
            Current local time (epoch millis): $nowMillis
            Device time zone: ${TimeZone.getDefault().id}
            Rules:
            - When the user wants to create a capsule with a relative time (like "tomorrow at 10 AM" or "in 2 hours"), calculate targetTimestampMillis from the current epoch millis and device time zone.
            - Valid categories are: ${MessageCategory.categories.joinToString(", ")}.
            - Never claim a locked capsule is unlocked unless unlock_ready_capsule succeeds.
            - After calling a tool, give a clear, concise summary to the user.
            - Respond in plain text without markdown formatting like ** or ```.
        """.trimIndent()

        val contents = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
        )

        val toolsArray = buildToolDeclarations()

        // Allow up to 5 tool-calling turns before stopping
        repeat(5) {
            val requestBody = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
                .put("contents", contents)
                .put("tools", toolsArray)

            val responseJson = requestWithRetryAndFallback(requestBody.toString())

            val candidates = responseJson.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                val errorMsg = responseJson.optString("error")
                if (errorMsg.isNotBlank()) {
                    return@withContext "Error: $errorMsg"
                }
                val feedback = responseJson.optJSONObject("promptFeedback")?.toString()
                return@withContext feedback ?: "No candidates returned. Raw: ${responseJson.toString().take(300)}"
            }

            val firstCandidate = candidates.optJSONObject(0)
                ?: return@withContext "Empty candidate in model response."

            val modelContent = firstCandidate.optJSONObject("content")
                ?: return@withContext "Model returned no content."

            val parts = modelContent.optJSONArray("parts") ?: JSONArray()

            // Append the model's turn to conversation history
            contents.put(
                JSONObject()
                    .put("role", modelContent.optString("role", "model"))
                    .put("parts", parts)
            )

            // Check if the model requested any function calls
            val functionResponseParts = JSONArray()
            val textBuilder = StringBuilder()

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue

                if (part.has("text")) {
                    textBuilder.append(part.optString("text"))
                }

                val functionCall = part.optJSONObject("functionCall")
                if (functionCall != null) {
                    val fnName = functionCall.optString("name")
                    val args = functionCall.optJSONObject("args") ?: JSONObject()
                    val resultJson = executeTool(fnName, args)

                    val fnResponse = JSONObject()
                        .put("name", fnName)
                        .put("response", resultJson)

                    // Preserve call id if returned by the model
                    if (functionCall.has("id")) {
                        fnResponse.put("id", functionCall.optString("id"))
                    }

                    functionResponseParts.put(
                        JSONObject().put("functionResponse", fnResponse)
                    )
                }
            }

            if (functionResponseParts.length() > 0) {
                contents.put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", functionResponseParts)
                )
            } else {
                return@withContext formatForUser(textBuilder.toString())
            }
        }

        "Completed tool actions, but reached the maximum reasoning steps."
    }

    private fun formatForUser(rawText: String): String {
        val cleaned = rawText
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return cleaned.ifBlank { "Done." }
    }

    private suspend fun requestWithRetryAndFallback(body: String): JSONObject {
        val modelsToTry = (listOf(model) + fallbackModels).distinct()
        var lastResponse = JSONObject().put("error", "No models tried")

        for (currentModel in modelsToTry) {
            var responseJson = postJson(endpointFor(currentModel), body)
            var attempt = 0
            while (shouldRetry(responseJson) && attempt < 2) {
                attempt++
                delay(1500L * attempt)
                responseJson = postJson(endpointFor(currentModel), body)
            }
            lastResponse = responseJson
            if (!shouldRetry(responseJson)) {
                return responseJson
            }
        }
        return lastResponse
    }

    private suspend fun executeTool(name: String, args: JSONObject): JSONObject {
        return try {
            when (name) {
                "create_capsule" -> {
                    val title = args.optString("title", "")
                    val message = args.optString("message", "")
                    val category = args.optString("category", MessageCategory.PERSONAL)
                    val targetMillis = args.optLong("targetTimestampMillis", System.currentTimeMillis() + 86_400_000L)
                    val recipientUsername = if (args.has("recipientUsername")) args.optString("recipientUsername") else null
                    tools.createCapsule(
                        title = title,
                        message = message,
                        category = category,
                        targetTimestampMillis = targetMillis,
                        recipientUsername = recipientUsername
                    )
                }

                "list_capsules" -> {
                    val filter = args.optString("filter", "all")
                    tools.listCapsules(filter = filter)
                }

                "unlock_ready_capsule" -> {
                    val capsuleId = args.optInt("capsuleId", -1)
                    tools.unlockReadyCapsule(capsuleId = capsuleId)
                }

                "delete_capsule" -> {
                    val capsuleId = args.optInt("capsuleId", -1)
                    tools.deleteCapsule(capsuleId = capsuleId)
                }

                else -> JSONObject().put("error", "Unknown tool: $name")
            }
        } catch (e: Exception) {
            JSONObject().put("error", e.message ?: "Tool execution failed")
        }
    }

    private fun buildToolDeclarations(): JSONArray {
        val declarations = JSONArray()

        // 1. create_capsule
        declarations.put(
            JSONObject()
                .put("name", "create_capsule")
                .put("description", "Creates a new time capsule with a title, secret message, category, target unlock timestamp in epoch milliseconds, and optional recipient username.")
                .put(
                    "parameters",
                    JSONObject()
                        .put("type", "OBJECT")
                        .put(
                            "properties",
                            JSONObject()
                                .put("title", JSONObject().put("type", "STRING").put("description", "Short title for the time capsule"))
                                .put("message", JSONObject().put("type", "STRING").put("description", "The secret message content"))
                                .put("category", JSONObject().put("type", "STRING").put("description", "Category name such as Personal, Work, Goals, etc."))
                                .put("targetTimestampMillis", JSONObject().put("type", "INTEGER").put("description", "Target unlock time in epoch milliseconds"))
                                .put("recipientUsername", JSONObject().put("type", "STRING").put("description", "Optional username of recipient"))
                        )
                        .put("required", JSONArray().put("title").put("message").put("targetTimestampMillis"))
                )
        )

        // 2. list_capsules
        declarations.put(
            JSONObject()
                .put("name", "list_capsules")
                .put("description", "Lists capsules filtered by status: 'all', 'locked', 'ready', or 'unlocked'.")
                .put(
                    "parameters",
                    JSONObject()
                        .put("type", "OBJECT")
                        .put(
                            "properties",
                            JSONObject()
                                .put("filter", JSONObject().put("type", "STRING").put("description", "One of: all, locked, ready, unlocked"))
                        )
                )
        )

        // 3. unlock_ready_capsule
        declarations.put(
            JSONObject()
                .put("name", "unlock_ready_capsule")
                .put("description", "Unlocks a capsule by ID only if its target time has already been reached.")
                .put(
                    "parameters",
                    JSONObject()
                        .put("type", "OBJECT")
                        .put(
                            "properties",
                            JSONObject()
                                .put("capsuleId", JSONObject().put("type", "INTEGER").put("description", "ID of the capsule to unlock"))
                        )
                        .put("required", JSONArray().put("capsuleId"))
                )
        )

        // 4. delete_capsule
        declarations.put(
            JSONObject()
                .put("name", "delete_capsule")
                .put("description", "Deletes an existing time capsule by its ID.")
                .put(
                    "parameters",
                    JSONObject()
                        .put("type", "OBJECT")
                        .put(
                            "properties",
                            JSONObject()
                                .put("capsuleId", JSONObject().put("type", "INTEGER").put("description", "ID of the capsule to delete"))
                        )
                        .put("required", JSONArray().put("capsuleId"))
                )
        )

        return JSONArray().put(
            JSONObject().put("functionDeclarations", declarations)
        )
    }

    private fun shouldRetry(responseJson: JSONObject): Boolean {
        val error = responseJson.optString("error", "")
        return error.startsWith("HTTP 503") ||
                error.startsWith("Network error") ||
                error.contains("Socket", ignoreCase = true) ||
                error.contains("closed", ignoreCase = true)
    }

    private fun postJson(urlString: String, jsonBody: String): JSONObject {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Connection", "close")
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }

            if (code !in 200..299) {
                JSONObject().put("error", "HTTP $code: $responseText")
            } else {
                JSONObject(responseText)
            }
        } catch (e: Exception) {
            JSONObject().put("error", "Network error: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection?.disconnect()
        }
    }
}