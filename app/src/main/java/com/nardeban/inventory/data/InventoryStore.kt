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

    private fun save() {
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
        prefs.edit().putString("items", arr.toString()).apply()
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
            val name = "img_${System.currentTimeMillis()}.png"
            File(imageDir, name).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
            name
        } catch (_: Exception) {
            null
        }
    }
}
