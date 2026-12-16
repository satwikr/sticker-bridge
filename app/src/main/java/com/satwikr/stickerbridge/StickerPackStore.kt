package com.satwikr.stickerbridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Runtime sticker-pack catalogue. WhatsApp reads this catalogue through StickerPackContentProvider.
 * Files live in app-private storage and are never exposed as broad filesystem paths.
 */
object StickerPackStore {
    data class Sticker(val fileName: String, val emojis: List<String> = listOf("🙂"), val accessibilityText: String = "Sticker")
    data class Pack(
        val id: String,
        val name: String,
        val publisher: String,
        val trayImageFile: String,
        val animated: Boolean,
        val stickers: List<Sticker>,
        val imageDataVersion: String = "1"
    )

    private fun root(context: Context) = File(context.filesDir, "sticker_packs").apply { mkdirs() }
    fun packDirectory(context: Context, id: String) = File(root(context), id)

    fun all(context: Context): List<Pack> = root(context).listFiles()?.filter { it.isDirectory }
        ?.mapNotNull { read(context, it.name) } ?: emptyList()

    fun read(context: Context, id: String): Pack? = runCatching {
        val file = File(packDirectory(context, id), "pack.json")
        if (!file.isFile) return null
        val json = JSONObject(file.readText())
        val stickersJson = json.getJSONArray("stickers")
        val stickers = (0 until stickersJson.length()).map { i ->
            val item = stickersJson.getJSONObject(i)
            val emojis = item.optJSONArray("emojis") ?: JSONArray()
            Sticker(item.getString("file"), (0 until emojis.length()).map { emojis.getString(it) },
                item.optString("accessibility", "Sticker"))
        }
        Pack(json.getString("id"), json.getString("name"), json.getString("publisher"),
            json.getString("tray"), json.optBoolean("animated", false), stickers,
            json.optString("version", "1"))
    }.getOrNull()

    fun save(context: Context, pack: Pack) {
        val directory = packDirectory(context, pack.id).apply { mkdirs() }
        val stickers = JSONArray()
        pack.stickers.forEach { sticker ->
            stickers.put(JSONObject().put("file", sticker.fileName)
                .put("emojis", JSONArray(sticker.emojis)).put("accessibility", sticker.accessibilityText))
        }
        val json = JSONObject().put("id", pack.id).put("name", pack.name)
            .put("publisher", pack.publisher).put("tray", pack.trayImageFile)
            .put("animated", pack.animated).put("version", pack.imageDataVersion)
            .put("stickers", stickers)
        File(directory, "pack.json").writeText(json.toString())
    }

    fun delete(context: Context, id: String): Boolean {
        val directory = packDirectory(context, id)
        return directory.isDirectory && directory.canonicalFile.parentFile == root(context).canonicalFile && directory.deleteRecursively()
    }

    fun asset(context: Context, id: String, name: String): File? {
        val pack = read(context, id) ?: return null
        if (name != pack.trayImageFile && pack.stickers.none { it.fileName == name }) return null
        val file = File(packDirectory(context, id), name)
        return file.takeIf { it.isFile && it.canonicalFile.parentFile == packDirectory(context, id).canonicalFile }
    }
}
