package com.satwikr.stickerbridge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor

/**
 * Implements WhatsApp's documented sticker ContentProvider contract for dynamically imported packs.
 */
class StickerPackContentProvider : ContentProvider() {
    companion object {
        const val AUTHORITY_SUFFIX = ".stickercontentprovider"
        private const val METADATA = 1
        private const val SINGLE_METADATA = 2
        private const val STICKERS = 3
        private const val ASSET = 4
        private const val C_ID = "sticker_pack_identifier"
        private const val C_NAME = "sticker_pack_name"
        private const val C_PUBLISHER = "sticker_pack_publisher"
        private const val C_ICON = "sticker_pack_icon"
        private const val C_ANDROID_LINK = "android_play_store_link"
        private const val C_IOS_LINK = "ios_app_download_link"
        private const val C_EMAIL = "sticker_pack_publisher_email"
        private const val C_WEBSITE = "sticker_pack_publisher_website"
        private const val C_PRIVACY = "sticker_pack_privacy_policy_website"
        private const val C_LICENSE = "sticker_pack_license_agreement_website"
        private const val C_VERSION = "image_data_version"
        private const val C_AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        private const val C_ANIMATED = "animated_sticker_pack"
        private const val C_FILE = "sticker_file_name"
        private const val C_EMOJI = "sticker_emoji"
        private const val C_ACCESSIBILITY = "sticker_accessibility_text"
    }

    private lateinit var matcher: UriMatcher
    private lateinit var authority: String

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = ctx.packageName + AUTHORITY_SUFFIX
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "metadata", METADATA)
            addURI(authority, "metadata/*", SINGLE_METADATA)
            addURI(authority, "stickers/*", STICKERS)
            addURI(authority, "stickers_asset/*/*", ASSET)
        }
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val ctx = context ?: throw IllegalStateException("Provider has no context")
        return when (matcher.match(uri)) {
            METADATA -> metadata(uri, StickerPackStore.all(ctx))
            SINGLE_METADATA -> metadata(uri, listOfNotNull(StickerPackStore.read(ctx, uri.lastPathSegment.orEmpty())))
            STICKERS -> {
                val pack = StickerPackStore.read(ctx, uri.lastPathSegment.orEmpty())
                MatrixCursor(arrayOf(C_FILE, C_EMOJI, C_ACCESSIBILITY)).apply {
                    pack?.stickers?.forEach { addRow(arrayOf(it.fileName, it.emojis.joinToString(","), it.accessibilityText)) }
                    setNotificationUri(ctx.contentResolver, uri)
                }
            }
            else -> throw IllegalArgumentException("Unknown sticker provider URI: $uri")
        }
    }

    private fun metadata(uri: Uri, packs: List<StickerPackStore.Pack>): Cursor {
        val ctx = context ?: throw IllegalStateException("Provider has no context")
        return MatrixCursor(arrayOf(C_ID, C_NAME, C_PUBLISHER, C_ICON, C_ANDROID_LINK, C_IOS_LINK,
            C_EMAIL, C_WEBSITE, C_PRIVACY, C_LICENSE, C_VERSION, C_AVOID_CACHE, C_ANIMATED)).apply {
            packs.forEach { pack ->
                addRow(arrayOf(pack.id, pack.name, pack.publisher, pack.trayImageFile, "", "", "", "", "", "",
                    pack.imageDataVersion, 0, if (pack.animated) 1 else 0))
            }
            setNotificationUri(ctx.contentResolver, uri)
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        require(mode == "r") { "Sticker assets are read-only" }
        val ctx = context ?: return null
        if (matcher.match(uri) != ASSET) return null
        val segments = uri.pathSegments
        if (segments.size != 3) return null
        val file = StickerPackStore.asset(ctx, segments[1], segments[2]) ?: return null
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(descriptor, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        METADATA -> "vnd.android.cursor.dir/vnd.$authority.metadata"
        SINGLE_METADATA -> "vnd.android.cursor.item/vnd.$authority.metadata"
        STICKERS -> "vnd.android.cursor.dir/vnd.$authority.stickers"
        ASSET -> if (uri.lastPathSegment?.endsWith(".png", true) == true) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("Unknown sticker provider URI: $uri")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
}
