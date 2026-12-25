package com.satwikr.stickerbridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.min

/**
 * Imports ZIP sticker packs locally. No source image is uploaded.
 * Accepts a WhatsApp contents.json pack or a plain ZIP containing 3+ images.
 */
object StickerPackImporter {
    private const val MAX_ENTRIES = 120
    private const val MAX_PACKS = 10
    private const val MAX_UNPACKED_BYTES = 50L * 1024L * 1024L
    private const val MAX_STATIC_STICKER_BYTES = 100 * 1024
    private const val MAX_ANIMATED_STICKER_BYTES = 500 * 1024
    private const val SIZE = 512

    fun importImages(context: Context, sources: List<Uri>, packName: String = "Imported images"): List<StickerPackStore.Pack> {
        require(sources.size >= 3) { "Select at least 3 images to make a WhatsApp sticker pack." }
        require(sources.size <= MAX_PACKS * 30) { "A maximum of 300 shared images can be imported at once." }
        val availableSlots = (MAX_PACKS - StickerPackStore.all(context).size).coerceAtLeast(0)
        require(availableSlots > 0) { "Remove an existing pack before importing another." }
        val temp = File(context.cacheDir, "image-import-${UUID.randomUUID()}").apply { mkdirs() }
        val createdPackIds = mutableListOf<String>()
        var totalImageBytes = 0L
        try {
            val files = sources.mapIndexed { index, uri ->
                val extension = when (context.contentResolver.getType(uri)) {
                    "image/gif" -> "gif"
                    "image/webp" -> "webp"
                    "image/png" -> "png"
                    else -> "jpg"
                }
                val destination = File(temp, "image_${index + 1}.$extension")
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Could not open image ${index + 1}.")
                input.use { source -> FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        totalImageBytes = StickerPackRules.checkedUnpackedTotal(
                            totalImageBytes, read.toLong(), MAX_UNPACKED_BYTES
                        )
                        output.write(buffer, 0, read)
                    }
                } }
                destination
            }
            val staticFiles = files.filterNot { it.extension.equals("gif", true) || isAnimatedWebp(it) }
            val animatedFiles = files.filter { it.extension.equals("gif", true) || isAnimatedWebp(it) }
            val groups = listOf(false to staticFiles, true to animatedFiles).filter { it.second.isNotEmpty() }
            require(groups.all { it.second.size >= 3 }) {
                "Static and animated images must be imported as separate packs, with at least 3 of each type."
            }
            val chunks = groups.flatMap { (animated, group) ->
                StickerPackRules.partitionIntoPacks(group).map { animated to it }
            }
            require(chunks.size <= availableSlots) {
                "This import needs ${chunks.size} pack slots, but only ${availableSlots} are available."
            }
            val packs = mutableListOf<StickerPackStore.Pack>()
            for ((index, item) in chunks.withIndex()) {
                val (animated, chunk) = item
                val entries = chunk.map { Triple(it.name, it, listOf("🙂")) }
                val pack = buildPack(context, if (index == 0) packName else "$packName ${index + 1}", entries, animated)
                packs += pack
                createdPackIds += pack.id
            }
            return packs
        } catch (error: Throwable) {
            createdPackIds.forEach { StickerPackStore.delete(context, it) }
            throw error
        } finally {
            temp.deleteRecursively()
        }
    }

    fun importZip(context: Context, source: Uri): List<StickerPackStore.Pack> {
        val temp = File(context.cacheDir, "zip-import-${UUID.randomUUID()}").apply { mkdirs() }
        val createdPackIds = mutableListOf<String>()
        try {
            val files = linkedMapOf<String, File>()
            val seenEntryPaths = mutableSetOf<String>()
            val extractedFiles = mutableListOf<File>()
            var totalBytes = 0L
            var count = 0
            val input = context.contentResolver.openInputStream(source)
                ?: error("Android could not open this ZIP file.")
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    require(count <= MAX_ENTRIES) { "This ZIP contains too many files." }
                    val rawName = StickerPackRules.safeZipEntryPath(entry.name)
                    if (!entry.isDirectory) {
                        val pathKey = StickerPackRules.zipEntryLookupKey(rawName)
                        require(seenEntryPaths.add(pathKey)) { "The ZIP contains a duplicate file path: $rawName" }
                        val name = rawName.substringAfterLast('/').takeIf { it.isNotBlank() } ?: continue
                        val destination = File(temp, "${count}_${safeName(name)}")
                        FileOutputStream(destination).use { output ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalBytes = StickerPackRules.checkedUnpackedTotal(
                                    totalBytes, read.toLong(), MAX_UNPACKED_BYTES
                                )
                                output.write(buffer, 0, read)
                            }
                        }
                        extractedFiles += destination
                        files[pathKey] = destination
                        files.putIfAbsent(name.lowercase(java.util.Locale.ROOT), destination)
                    }
                    zip.closeEntry()
                }
            }
            require(files.isNotEmpty()) { "No files were found in this ZIP." }

            val availableSlots = (MAX_PACKS - StickerPackStore.all(context).size).coerceAtLeast(0)
            require(availableSlots > 0) { "WhatsApp supports up to 10 sticker packs in one sticker app. Remove an existing pack before importing another." }
            val manifestFile = files.entries.firstOrNull { it.key.substringAfterLast('/') == "contents.json" }?.value
            val manifest = manifestFile?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
            val manifestPacks = manifest?.optJSONArray("sticker_packs")
            val imported = mutableListOf<StickerPackStore.Pack>()

            if (manifestPacks != null && manifestPacks.length() > 0) {
                for (packIndex in 0 until manifestPacks.length()) {
                    if (imported.size >= availableSlots) break
                    val sourcePack = manifestPacks.getJSONObject(packIndex)
                    val stickers = sourcePack.optJSONArray("stickers") ?: continue
                    val names = (0 until stickers.length()).mapNotNull { i ->
                        val item = stickers.optJSONObject(i) ?: return@mapNotNull null
                        val fileName = item.optString("image_file").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val normalizedName = StickerPackRules.manifestStickerLookupKey(fileName)
                        val file = files[normalizedName] ?: files[normalizedName.substringAfterLast('/')] ?: return@mapNotNull null
                        val emojisJson = item.optJSONArray("emojis")
                        val emojis = if (emojisJson == null) listOf("🙂") else
                            (0 until emojisJson.length()).map { emojisJson.optString(it) }
                                .filter { it.isNotBlank() }.take(3)
                        Triple(fileName.substringAfterLast('/'), file, emojis.ifEmpty { listOf("🙂") })
                    }
                    if (names.size >= 3) {
                        val animated = sourcePack.optBoolean("animated_sticker_pack", false) ||
                            names.any { it.second.extension.equals("gif", true) || isAnimatedWebp(it.second) }
                        val packName = sourcePack.optString("name", "Imported stickers")
                        for ((part, chunk) in StickerPackRules.partitionIntoPacks(names).withIndex()) {
                            if (imported.size >= availableSlots) break
                            val pack = buildPack(context,
                                if (part == 0) packName else "$packName ${part + 1}", chunk, animated)
                            imported += pack
                            createdPackIds += pack.id
                        }
                    }
                }
            } else {
                val images = extractedFiles.filter { file ->
                    val originalName = file.name.substringAfter('_')
                    originalName.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif") &&
                        !originalName.startsWith("tray", true) &&
                        !originalName.startsWith("._") &&
                        !originalName.equals(".DS_Store", true)
                }
                require(images.size >= 3) {
                    "At least 3 sticker images are needed. ZIPs with contents.json are also supported."
                }
                val groups = listOf(
                    false to images.filterNot { it.extension.equals("gif", true) || isAnimatedWebp(it) },
                    true to images.filter { it.extension.equals("gif", true) || isAnimatedWebp(it) }
                ).filter { it.second.isNotEmpty() }
                require(groups.all { it.second.size >= 3 }) {
                    "Static and animated stickers cannot be mixed in one WhatsApp pack. Each type needs at least 3 stickers."
                }
                var packNumber = 0
                for ((animated, group) in groups) {
                    for (chunk in StickerPackRules.partitionIntoPacks(group)) {
                        if (imported.size >= availableSlots) break
                        val entries = chunk.map { file -> Triple(file.name, file, listOf("🙂")) }
                        packNumber++
                        val packName = if (packNumber == 1) "Imported stickers" else "Imported stickers $packNumber"
                        val pack = buildPack(context, packName, entries, animated)
                        imported += pack
                        createdPackIds += pack.id
                    }
                }
            }
            require(imported.isNotEmpty()) {
                "No valid packs were found. Each WhatsApp pack needs at least 3 supported stickers."
            }
            return imported
        } catch (error: Throwable) {
            createdPackIds.forEach { StickerPackStore.delete(context, it) }
            throw error
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun buildPack(
        context: Context,
        name: String,
        entries: List<Triple<String, File, List<String>>>,
        animated: Boolean
    ): StickerPackStore.Pack {
        require(entries.size <= 30) { "A WhatsApp pack can contain at most 30 stickers." }
        val id = UUID.randomUUID().toString().replace("-", "").take(20)
        val directory = StickerPackStore.packDirectory(context, id).apply { mkdirs() }
        val accepted = mutableListOf<StickerPackStore.Sticker>()
        try {
            entries.forEachIndexed { index, entry ->
                val source = entry.second
                val outputName = "sticker_${index + 1}.webp"
                if (animated) {
                    val animatedSource = if (source.extension.equals("gif", true))
                        AnimatedStickerProcessor.convertGifToWebp(context, source) else source
                    try {
                        val animation = animatedWebpInfo(animatedSource)
                            ?: error("Animated stickers must be valid animated WebP or GIF files.")
                        require(animation.frameDurations.all { it >= 8 }) {
                            "Animated stickers must keep every frame on screen for at least 8 ms."
                        }
                        require(animation.frameDurations.sumOf { it.toLong() } <= 10_000L) {
                            "An animated sticker cannot run longer than 10 seconds."
                        }
                        require(animatedSource.length() <= MAX_ANIMATED_STICKER_BYTES) {
                            "Animated sticker ${index + 1} exceeds WhatsApp's 500 KB limit."
                        }
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(animatedSource.absolutePath, bounds)
                        require(bounds.outWidth == SIZE && bounds.outHeight == SIZE) {
                            "Animated sticker ${index + 1} must be 512×512."
                        }
                        animatedSource.copyTo(File(directory, outputName), overwrite = true)
                    } finally {
                        if (animatedSource != source) animatedSource.delete()
                    }
                } else {
                    val bitmap = decodeSampled(source)
                        ?: throw IllegalArgumentException("Could not decode ${source.name}.")
                    try {
                        val output = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                        try {
                            val scale = min(SIZE.toFloat() / bitmap.width, SIZE.toFloat() / bitmap.height)
                            val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
                            val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
                            Canvas(output).drawBitmap(bitmap, null,
                                Rect((SIZE - width) / 2, (SIZE - height) / 2,
                                    (SIZE + width) / 2, (SIZE + height) / 2),
                                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                            val encoded = encodeStatic(output)
                            FileOutputStream(File(directory, outputName)).use { it.write(encoded) }
                        } finally { output.recycle() }
                    } finally { bitmap.recycle() }
                }
                accepted += StickerPackStore.Sticker(outputName, entry.third, "Sticker ${index + 1}")
            }
            require(accepted.size >= 3) { "A WhatsApp pack needs at least 3 valid stickers." }
            val trayName = "tray.png"
            val first = BitmapFactory.decodeFile(File(directory, accepted.first().fileName).absolutePath)
                ?: error("Could not create a tray image.")
            try {
                val tray = Bitmap.createScaledBitmap(first, 96, 96, true)
                try { FileOutputStream(File(directory, trayName)).use {
                    check(tray.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Tray image encoding failed." }
                } } finally { if (tray !== first) tray.recycle() }
            } finally { first.recycle() }
            require(File(directory, trayName).length() <= 50 * 1024) {
                "The generated WhatsApp tray icon exceeds 50 KB."
            }
            val safePackName = name.filter {
                it.isLetterOrDigit() || it in " _-.,'"
            }.trim().take(128).ifBlank { "Imported stickers" }
            return StickerPackStore.Pack(id, safePackName,
                "Sticker Bridge", trayName, animated, accepted, System.currentTimeMillis().toString())
                .also { StickerPackStore.save(context, it) }
        } catch (error: Throwable) {
            directory.deleteRecursively()
            throw error
        }
    }


    private data class AnimatedWebpInfo(val frameDurations: List<Int>)

    private fun isAnimatedWebp(file: File): Boolean = animatedWebpInfo(file) != null

    private fun animatedWebpInfo(file: File): AnimatedWebpInfo? {
        if (!file.extension.equals("webp", true) ||
            file.length() !in 30..MAX_ANIMATED_STICKER_BYTES.toLong()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size < 30) return null
        val header = String(bytes, 0, 12, Charsets.ISO_8859_1)
        if (!header.startsWith("RIFF") || !header.endsWith("WEBP")) return null
        var position = 12
        var hasAnimationControl = false
        val durations = mutableListOf<Int>()
        while (position + 8 <= bytes.size) {
            val type = String(bytes, position, 4, Charsets.ISO_8859_1)
            val chunkSize = (bytes[position + 4].toLong() and 0xff) or
                ((bytes[position + 5].toLong() and 0xff) shl 8) or
                ((bytes[position + 6].toLong() and 0xff) shl 16) or
                ((bytes[position + 7].toLong() and 0xff) shl 24)
            val payload = position + 8
            if (chunkSize > bytes.size - payload) return null
            if (type == "ANIM") hasAnimationControl = true
            if (type == "ANMF") {
                if (chunkSize < 16) return null
                val duration = (bytes[payload + 12].toInt() and 0xff) or
                    ((bytes[payload + 13].toInt() and 0xff) shl 8) or
                    ((bytes[payload + 14].toInt() and 0xff) shl 16)
                durations += duration
            }
            position = payload + chunkSize.toInt() + (chunkSize.toInt() and 1)
        }
        return if (hasAnimationControl && durations.size > 1) AnimatedWebpInfo(durations) else null
    }

    private fun decodeSampled(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        })
    }

    private fun encodeStatic(bitmap: Bitmap): ByteArray {
        for (quality in intArrayOf(95, 85, 75, 65, 55, 45, 35)) {
            val output = java.io.ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.WEBP, quality, output)) { "WebP encoding failed." }
            val bytes = output.toByteArray()
            if (bytes.size <= MAX_STATIC_STICKER_BYTES) return bytes
        }
        error("A sticker could not be compressed below 100 KB.")
    }

    private fun safeName(value: String): String =
        value.substringAfterLast('/').filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
            .take(100).ifBlank { "file" }
}
