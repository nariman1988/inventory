package com.nardeban.inventory.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.exifinterface.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

const val MAX_STACK = 64
private const val ICON_SIZE = 128

class InventoryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("inventory", Context.MODE_PRIVATE)
    private val imageDir = File(appContext.filesDir, "images").apply { mkdirs() }

    val items = mutableStateListOf<Item>()

    init {
        load()
    }

    private fun load() {
        val raw = prefs.getString("items", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(
                    Item(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        category = o.optString("category", "Other"),
                        count = o.optInt("count", 1).coerceIn(1, MAX_STACK),
                        imageFile = if (o.isNull("image")) null else o.optString("image").ifBlank { null },
                        description = o.optString("description", "")
                    )
                )
            }
        } catch (_: Exception) {
            // corrupted data: start empty rather than crash
        }
    }

    private fun serialize(): String {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("description", it.description)
                    .put("category", it.category)
                    .put("count", it.count)
                    .put("image", it.imageFile ?: JSONObject.NULL)
            )
        }
        return arr.toString()
    }

    private fun save() {
        prefs.edit().putString("items", serialize()).apply()
    }

    fun upsert(item: Item) {
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            val old = items[idx].imageFile
            if (old != null && old != item.imageFile) deleteImage(old)
            items[idx] = item
        } else {
            items.add(item)
        }
        save()
    }

    fun delete(id: String) {
        items.firstOrNull { it.id == id }?.imageFile?.let { deleteImage(it) }
        items.removeAll { it.id == id }
        save()
    }

    fun imageFile(name: String) = File(imageDir, name)

    fun deleteImage(name: String) {
        File(imageDir, name).delete()
    }

    /** Copies a picked picture into app storage as a centered square icon. Returns its file name. */
    fun importImage(uri: Uri): String? {
        return try {
            val resolver = appContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= ICON_SIZE) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null

            val rotation = try {
                resolver.openInputStream(uri)?.use { s ->
                    when (ExifInterface(s).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (_: Exception) {
                0f
            }

            val side = minOf(decoded.width, decoded.height)
            val matrix = Matrix().apply {
                postRotate(rotation)
                val s = ICON_SIZE.toFloat() / side
                postScale(s, s)
            }
            val icon = Bitmap.createBitmap(
                decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side, matrix, true
            )
            val name = "img_${UUID.randomUUID()}.png"
            File(imageDir, name).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
            name
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Writes the whole inventory (items JSON + picture files) as a zip into [uri],
     * which the caller gets from the system file picker. Returns false on failure.
     */
    fun exportTo(uri: Uri): Boolean {
        return try {
            val stream = appContext.contentResolver.openOutputStream(uri) ?: return false
            stream.use { out ->
                ZipOutputStream(out.buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry("inventory.json"))
                    zip.write(serialize().toByteArray())
                    zip.closeEntry()
                    items.mapNotNull { it.imageFile }.distinct().forEach { name ->
                        val file = File(imageDir, name)
                        if (file.exists()) {
                            zip.putNextEntry(ZipEntry("images/$name"))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Replaces the current inventory with the contents of a backup zip created by
     * [exportTo]. Returns false (and leaves the current data alone) if the file is invalid.
     */
    fun importFrom(uri: Uri): Boolean {
        return try {
            var json: String? = null
            val imageMap = mutableMapOf<String, String>()
            val stream = appContext.contentResolver.openInputStream(uri) ?: return false
            stream.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        when {
                            entry.name == "inventory.json" -> json = zip.readBytes().decodeToString()
                            entry.name.startsWith("images/") -> {
                                val old = entry.name.removePrefix("images/")
                                if (old.isNotBlank() && old != ".." && !old.contains('/')) {
                                    val newName = "img_${UUID.randomUUID()}.png"
                                    File(imageDir, newName).outputStream().use { zip.copyTo(it) }
                                    imageMap[old] = newName
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            val data = json ?: return false
            val arr = JSONArray(data)
            val restored = mutableListOf<Item>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val oldImage = if (o.isNull("image")) null else o.optString("image").ifBlank { null }
                restored.add(
                    Item(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        category = o.optString("category", "Other"),
                        count = o.optInt("count", 1).coerceIn(1, MAX_STACK),
                        imageFile = oldImage?.let { imageMap[it] },
                        description = o.optString("description", "")
                    )
                )
            }
            items.clear()
            items.addAll(restored)
            save()
            true
        } catch (_: Exception) {
            false
        }
    }
}
