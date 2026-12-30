package com.satwikr.stickerbridge

/** Pure WhatsApp sticker-pack sizing and archive rules, kept separate so they can be unit tested. */
internal object StickerPackRules {
    /**
     * Validates and normalizes an archive entry path before it is used for lookup.
     * Entries are extracted to generated filenames, but unsafe archive paths are rejected.
     */
    fun safeZipEntryPath(entryName: String): String {
        val normalized = entryName.replace('\\', '/')
        require(normalized.isNotBlank() && normalized.none { it.code < 0x20 || it.code == 0x7f }) {
            "The ZIP contains an invalid file path."
        }
        require(!normalized.startsWith("/") && !normalized.matches(Regex("^[A-Za-z]:.*")) &&
            normalized.split('/').none { it == ".." }) {
            "The ZIP contains an unsafe file path."
        }
        val segments = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        require(segments.isNotEmpty()) { "The ZIP contains an invalid file path." }
        return segments.joinToString("/")
    }

    /** Uses locale-independent matching for ZIP paths on every Android device. */
    fun zipEntryLookupKey(entryName: String): String =
        safeZipEntryPath(entryName).lowercase(java.util.Locale.ROOT)

    /** Validates a manifest-provided sticker path before archive lookup. */
    fun manifestStickerLookupKey(fileName: String): String {
        val manifestPath = fileName.replace('\\', '/')
        val finalSegment = manifestPath.substringAfterLast('/')
        require(manifestPath.isNotBlank() && finalSegment.isNotBlank() && finalSegment != ".") {
            "The ZIP manifest contains an invalid sticker path."
        }
        return zipEntryLookupKey(fileName)
    }

    /** Recognizes the image extensions accepted by the plain-ZIP importer. */
    fun isSupportedStickerImageName(fileName: String): Boolean {
        val baseName = fileName.substringAfterLast('/').substringAfterLast('\\\\')
        val extensionSeparator = baseName.lastIndexOf('.')
        if (extensionSeparator <= 0 || extensionSeparator == baseName.lastIndex) return false
        val extension = baseName.substring(extensionSeparator + 1).lowercase(java.util.Locale.ROOT)
        return extension in SUPPORTED_IMAGE_EXTENSIONS
    }

    /** Adds an uncompressed byte count without allowing negative values or Long overflow. */
    fun checkedUnpackedTotal(currentBytes: Long, addedBytes: Long, maximumBytes: Long): Long {
        require(currentBytes >= 0L && addedBytes >= 0L && maximumBytes >= 0L &&
            currentBytes <= maximumBytes && addedBytes <= maximumBytes - currentBytes) {
            "The uncompressed import exceeds its size limit."
        }
        return currentBytes + addedBytes
    }

    fun <T> partitionIntoPacks(items: List<T>): List<List<T>> {
        val chunks = items.chunked(30).toMutableList()
        if (chunks.size > 1 && chunks.last().size in 1..2) {
            val tail = chunks.removeAt(chunks.lastIndex)
            val previous = chunks.removeAt(chunks.lastIndex)
            val move = 3 - tail.size
            val split = previous.size - move
            chunks += previous.take(split)
            chunks += previous.drop(split) + tail
        }
        require(chunks.all { it.size in 3..30 }) {
            "Each WhatsApp sticker pack must contain between 3 and 30 stickers."
        }
        return chunks
    }

    private val SUPPORTED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")
}
