package com.satwikr.stickerbridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.github.penfeizhou.animation.awebpencoder.WebPEncoder
import com.github.penfeizhou.animation.gif.GifDrawable
import java.io.File
import java.util.UUID
import kotlin.math.min

/** Converts GIF animations into WhatsApp-sized transparent animated WebP stickers. */
object AnimatedStickerProcessor {
    private const val MAX_FRAMES = 30
    private const val MAX_DURATION_MS = 10_000L
    private const val MAX_OUTPUT_BYTES = 500 * 1024

    fun convertGifToWebp(context: Context, source: File): File {
        require(source.extension.equals("gif", true)) { "Expected a GIF file." }
        val drawable = GifDrawable.fromFile(source.absolutePath)
        val decoder = drawable.frameSeqDecoder
        val frames = mutableListOf<Bitmap>()
        val durations = mutableListOf<Int>()
        try {
            val bounds = decoder.bounds
            require(bounds.width() in 1..2048 && bounds.height() in 1..2048) {
                "GIF dimensions must not exceed 2048×2048."
            }
            val count = decoder.frameCount
            require(count in 2..300) { "GIF must contain between 2 and 300 frames." }

            val selected = if (count <= MAX_FRAMES) (0 until count).toList()
                else (0 until MAX_FRAMES).map { it * count / MAX_FRAMES }
            val totalDuration = (0 until count).sumOf {
                (decoder.getFrame(it)?.frameDuration ?: 100).coerceAtLeast(8).toLong()
            }
            require(totalDuration <= MAX_DURATION_MS) {
                "GIF animations longer than 10 seconds cannot be imported as WhatsApp stickers."
            }

            for (index in selected.indices) {
                val frameIndex = selected[index]
                val nextIndex = selected.getOrNull(index + 1) ?: count
                val duration = (frameIndex until nextIndex).sumOf {
                    (decoder.getFrame(it)?.frameDuration ?: 100).coerceAtLeast(8)
                }.coerceAtLeast(8)
                val original = decoder.getFrameBitmap(frameIndex)
                    ?: error("Could not decode GIF frame ${frameIndex + 1}.")
                try {
                    val canvasBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                    val scale = min(512f / original.width, 512f / original.height)
                    val width = (original.width * scale).toInt().coerceAtLeast(1)
                    val height = (original.height * scale).toInt().coerceAtLeast(1)
                    Canvas(canvasBitmap).drawBitmap(original, null,
                        Rect((512 - width) / 2, (512 - height) / 2,
                            (512 + width) / 2, (512 + height) / 2),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    frames += canvasBitmap
                    durations += duration
                } finally {
                    original.recycle()
                }
            }

            for (quality in intArrayOf(80, 70, 60, 50, 40, 30)) {
                val encoder = WebPEncoder().loopCount(0).quality(quality)
                frames.forEachIndexed { index, bitmap ->
                    val frame = WebPEncoder.FrameBuilder()
                        .bitmap(bitmap)
                        .offsetX(0)
                        .offsetY(0)
                        .duration(durations[index])
                        .blending(true)
                        .disposal(true)
                        .build()
                    encoder.addFrame(frame)
                }
                val encoded = encoder.build()
                if (encoded.size <= MAX_OUTPUT_BYTES) {
                    val directory = File(context.cacheDir, "animated-import").apply { mkdirs() }
                    return File(directory, "gif-${UUID.randomUUID()}.webp").also {
                        it.writeBytes(encoded)
                    }
                }
            }
            error("This GIF cannot be compressed below WhatsApp's 500 KB animated sticker limit.")
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            decoder.stop()
        }
    }
}
