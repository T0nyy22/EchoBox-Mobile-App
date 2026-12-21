package com.example.echobox.ui.main.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.echobox.data.local.MessagesEntity
import com.example.echobox.data.local.UserDao
import com.example.echobox.data.model.MessageCategory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AddMessageDialog(
    messageToEdit: MessagesEntity?,
    userDao: UserDao?,
    currentUsername: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, String?, String) -> Unit,
    giftName: String? = null

) {
    var title by remember(messageToEdit, giftName) {
        // Use a neutral title so the locked capsule card never reveals the gift name.
        mutableStateOf(messageToEdit?.title ?: if (giftName != null) "Gift Capsule" else "")
    }

    var content by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.message ?: "")
    }

    var recipientUsernameInput by remember(messageToEdit) {
        mutableStateOf(messageToEdit?.recipientUsername ?: "")
    }

    var recipientError by remember { mutableStateOf("") }
    var isCheckingUser by remember { mutableStateOf(false) }

    var selectedImageUri by remember(messageToEdit) {
        mutableStateOf<Uri?>(null)
    }

    var selectedCategory by remember(messageToEdit, giftName) {
        mutableStateOf(
            messageToEdit?.category
                ?: if (giftName != null) MessageCategory.GIFTS else MessageCategory.PERSONAL
        )
    }
    var expanded by remember {
        mutableStateOf(false)
    }

    val coroutineScope = rememberCoroutineScope()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    val calendar = remember(messageToEdit) {
        Calendar.getInstance().apply {
            if (messageToEdit != null) {
                timeInMillis = messageToEdit.targetedDate
            } else {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    var targetMillis by remember(messageToEdit) {
        mutableStateOf(calendar.timeInMillis)
    }

    val context = LocalContext.current
    val dateFormat = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (messageToEdit == null) "Create Time Capsule" else "Update Time Capsule")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (giftName != null && messageToEdit == null) {
                    Text(
                        text = "Gift attached: $giftName (code stays hidden until the unlock date)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Secret Message") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                OutlinedTextField(
                    value = recipientUsernameInput,
                    onValueChange = {
                        recipientUsernameInput = it
                        recipientError = ""
                    },
                    label = { Text("Recipient Username (leave empty for self)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = recipientError.isNotEmpty()
                )

                if (recipientError.isNotEmpty()) {
                    Text(
                        text = recipientError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Category: $selectedCategory")
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select Category"
                        )
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MessageCategory.categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (selectedImageUri == null) "Attach Image" else "Image Selected ✓")
                }

                if (selectedImageUri != null) {
                    AsyncImage(
                        model = selectedImageUri,
                        contentDescription = "Selected Image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                OutlinedTextField(
                    value = dateFormat.format(Date(targetMillis)),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Unlock Date & Time") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    calendar.set(Calendar.YEAR, year)
                                    calendar.set(Calendar.MONTH, month)
                                    calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                                            calendar.set(Calendar.MINUTE, minute)
                                            targetMillis = calendar.timeInMillis
                                        },
                                        calendar.get(Calendar.HOUR_OF_DAY),
                                        calendar.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                    enabled = false,
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isCheckingUser,
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        val trimmedRecipient = recipientUsernameInput.trim()
                        if (trimmedRecipient.isEmpty() || trimmedRecipient == currentUsername) {
                            onSave(
                                title,
                                content,
                                selectedCategory,
                                targetMillis,
                                selectedImageUri?.toString(),
                                currentUsername
                            )
                        } else if (userDao != null) {
                            isCheckingUser = true
                            recipientError = ""
                            coroutineScope.launch {
                                val user = userDao.getUserByUsername(trimmedRecipient)
                                isCheckingUser = false
                                if (user == null) {
                                    recipientError = "User not found"
                                } else {
                                    onSave(
                                        title,
                                        content,
                                        selectedCategory,
                                        targetMillis,
                                        selectedImageUri?.toString(),
                                        trimmedRecipient
                                    )
                                }
                            }
                        } else {
                            onSave(
                                title,
                                content,
                                selectedCategory,
                                targetMillis,
                                selectedImageUri?.toString(),
                                trimmedRecipient
                            )
                        }
                    }
                }
            ) {
                if (isCheckingUser) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(if (messageToEdit == null) "Seal Capsule" else "Save Changes")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
