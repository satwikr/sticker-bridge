package com.satwikr.stickerbridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Offline person cut-out using Google's bundled ML Kit selfie segmentation model.
 * The source image stays on-device. It is a person segmenter, not a general object remover.
 */
object BackgroundRemovalProcessor {
    fun removePersonBackground(context: Context, source: Uri): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: error("Unable to open the selected image.")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image format." }

        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        val bitmap = context.contentResolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } ?: error("Could not decode the selected image.")

        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter: Segmenter = Segmentation.getClient(options)
        try {
            val result = Tasks.await(segmenter.process(InputImage.fromBitmap(bitmap, 0)))
            val mask = result.buffer
            val maskWidth = result.width
            val maskHeight = result.height
            require(maskWidth > 0 && maskHeight > 0) { "The segmentation model returned an empty mask." }

            val output = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                ?: error("Could not create transparent output.")
            try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val maskPixels = FloatArray(maskWidth * maskHeight)
                mask.rewind()
                for (index in maskPixels.indices) maskPixels[index] = mask.float
                for (y in 0 until bitmap.height) {
                    val my = min(maskHeight - 1, y * maskHeight / bitmap.height)
                    for (x in 0 until bitmap.width) {
                        val mx = min(maskWidth - 1, x * maskWidth / bitmap.width)
                        val confidence = maskPixels[my * maskWidth + mx].coerceIn(0f, 1f)
                        // Keep a soft edge; fully discard confident background.
                        val alpha = (confidence * 255f).toInt().coerceIn(0, 255)
                        val index = y * bitmap.width + x
                        pixels[index] = (pixels[index] and 0x00FFFFFF) or (alpha shl 24)
                    }
                }
                output.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val stickerCanvas = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                try {
                    val scale = min(512f / output.width, 512f / output.height)
                    val width = max(1, (output.width * scale).toInt())
                    val height = max(1, (output.height * scale).toInt())
                    val canvas = android.graphics.Canvas(stickerCanvas)
                    canvas.drawBitmap(output, null, android.graphics.Rect(
                        (512 - width) / 2, (512 - height) / 2,
                        (512 + width) / 2, (512 + height) / 2
                    ), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
                    val encoded = encodeSticker(stickerCanvas)
                    val directory = File(context.filesDir, "stickers").apply { mkdirs() }
                    return File(directory, "cutout-${UUID.randomUUID()}.webp").also {
                        FileOutputStream(it).use { stream -> stream.write(encoded) }
                    }
                } finally {
                    stickerCanvas.recycle()
                }
            } finally {
                output.recycle()
            }
        } finally {
            segmenter.close()
            bitmap.recycle()
        }
    }

    private fun encodeSticker(bitmap: Bitmap): ByteArray {
        for (quality in intArrayOf(95, 85, 75, 65, 55, 45, 35)) {
            val stream = java.io.ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.WEBP, quality, stream)) { "WebP encoding failed." }
            val bytes = stream.toByteArray()
            if (bytes.size <= 100 * 1024) return bytes
        }
        error("The cut-out could not be compressed below WhatsApp's 100 KB limit.")
    }
}
