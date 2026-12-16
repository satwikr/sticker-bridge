package com.satwikr.stickerbridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min

/**
 * Converts a picked image into a WhatsApp-style static sticker canvas.
 *
 * Output: transparent 512x512 WebP, with the source fitted (not cropped)
 * into the canvas. The encoder targets WhatsApp's 100 KB static-sticker limit.
 */
object StickerImageProcessor {
    const val CANVAS_SIZE = 512
    const val MAX_FILE_BYTES = 100 * 1024

    fun createStaticSticker(context: Context, source: Uri): File {
        val input = context.contentResolver.openInputStream(source)
            ?: error("Unable to open the selected image")

        val decoded = input.use { BitmapFactory.decodeStream(it) }
            ?: error("The selected file is not a supported image")

        try {
            val outputBitmap = Bitmap.createBitmap(
                CANVAS_SIZE,
                CANVAS_SIZE,
                Bitmap.Config.ARGB_8888
            )
            try {
                val scale = min(
                    CANVAS_SIZE.toFloat() / decoded.width,
                    CANVAS_SIZE.toFloat() / decoded.height
                )
                val width = (decoded.width * scale).toInt().coerceAtLeast(1)
                val height = (decoded.height * scale).toInt().coerceAtLeast(1)
                val left = (CANVAS_SIZE - width) / 2
                val top = (CANVAS_SIZE - height) / 2

                Canvas(outputBitmap).drawBitmap(
                    decoded,
                    null,
                    Rect(left, top, left + width, top + height),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )

                val encoded = encodeWithinLimit(outputBitmap)
                val directory = File(context.filesDir, "stickers").apply { mkdirs() }
                val destination = File(directory, "${UUID.randomUUID()}.webp")
                FileOutputStream(destination).use { it.write(encoded) }
                return destination
            } finally {
                outputBitmap.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun encodeWithinLimit(bitmap: Bitmap): ByteArray {
        // Android's WebP encoder preserves the canvas alpha channel.
        for (quality in intArrayOf(95, 85, 75, 65, 55, 45, 35)) {
            val stream = ByteArrayOutputStream()
            val success = bitmap.compress(Bitmap.CompressFormat.WEBP, quality, stream)
            check(success) { "WebP encoding failed" }
            val bytes = stream.toByteArray()
            if (bytes.size <= MAX_FILE_BYTES) return bytes
        }
        error("This image cannot be compressed below 100 KB at 512×512. Try a simpler image.")
    }
}
