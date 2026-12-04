package com.example.echobox.util

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

class ImageStorageManager(private val appContext: Context) {

    suspend fun saveImage(sourceUriString: String): String? = withContext(Dispatchers.IO) {
        try {
            val sourceUri = Uri.parse(sourceUriString)
            val inputStream: InputStream? = appContext.contentResolver.openInputStream(sourceUri)

            if (inputStream == null) {
                Log.e("ImageStorageManager", "Cannot open input stream for URI: $sourceUriString")
                return@withContext null
            }

            val imagesDir = File(appContext.filesDir, "photos")
            if (!imagesDir.exists()) {
                imagesDir.mkdirs()
            }

            val fileName = "img_${UUID.randomUUID()}.jpg"
            val destFile = File(imagesDir, fileName)

            FileOutputStream(destFile).use { outputStream ->
                inputStream.use { input ->
                    input.copyTo(outputStream)
                }
            }

            Log.d("ImageStorageManager", "Image saved successfully at: ${destFile.absolutePath}")
            return@withContext destFile.absolutePath

        } catch (e: Exception) {
            Log.e("ImageStorageManager", "Error saving image", e)
            return@withContext null
        }
    }

    suspend fun deleteImage(filePath: String?): Boolean = withContext(Dispatchers.IO) {
        if (filePath.isNullOrBlank()) return@withContext false

        try {
            val file = File(filePath)
            if (file.exists()) {
                val deleted = file.delete()
                Log.d("ImageStorageManager", "Image deleted ($deleted): $filePath")
                return@withContext deleted
            }
        } catch (e: Exception) {
            Log.e("ImageStorageManager", "Error deleting image at: $filePath", e)
        }
        return@withContext false
    }
}
