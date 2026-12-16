package com.satwikr.stickerbridge

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Optional cloud cut-out using remove.bg. The user supplies their own API key. */
object CloudBackgroundRemovalProcessor {
    fun removeBackground(context: Context, source: Uri, apiKey: String): File {
        require(apiKey.isNotBlank()) { "Add a remove.bg API key first." }
        val input = context.contentResolver.openInputStream(source)
            ?: error("Unable to open the selected image.")
        val bytes = input.use { it.readBytes() }
        require(bytes.size <= 12 * 1024 * 1024) { "Cloud background removal accepts images up to 12 MB." }

        val boundary = "StickerBridge-${UUID.randomUUID()}"
        val connection = (URL("https://api.remove.bg/v1.0/removebg").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("X-Api-Key", apiKey)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "image/png")
        }
        try {
            connection.outputStream.use { out ->
                fun write(value: String) = out.write(value.toByteArray(Charsets.UTF_8))
                write("--$boundary\r\nContent-Disposition: form-data; name=\"size\"\r\n\r\nauto\r\n")
                write("--$boundary\r\nContent-Disposition: form-data; name=\"format\"\r\n\r\npng\r\n")
                write("--$boundary\r\nContent-Disposition: form-data; name=\"image_file\"; filename=\"source.jpg\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                out.write(bytes)
                write("\r\n--$boundary--\r\n")
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("remove.bg request failed ($status). ${message.take(400)}")
            }
            val directory = File(context.filesDir, "stickers").apply { mkdirs() }
            val destination = File(directory, "cloud-cutout-${UUID.randomUUID()}.png")
            BufferedInputStream(connection.inputStream).use { inputStream ->
                FileOutputStream(destination).use { output -> inputStream.copyTo(output) }
            }
            return destination
        } finally {
            connection.disconnect()
        }
    }
}
