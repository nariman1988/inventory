package com.nardeban.inventory.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.exifinterface.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

const val MAX_STACK = 64
const val ASSET_ICON_PREFIX = "asset:"
private const val ASSET_ICON_DIR = "item_icons"
private const val CONTAINER_ICON_DIR = "container_icons"
private val ICON_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
private const val ICON_SIZE = 128
private const val PREVIEW_MAX_SIZE = 1024

class InventoryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("inventory", Context.MODE_PRIVATE)
    private val imageDir = File(appContext.filesDir, "images").apply { mkdirs() }

    val items = mutableStateListOf<Item>()
    val containers = mutableStateListOf<String>()
    /** Custom chest icons keyed by their internal container name. Inventory never uses this map. */
    val containerIcons = mutableStateMapOf<String, String>()
    /** Container type metadata; old containers without an entry default to Chest. */
    val containerTypes = mutableStateMapOf<String, ContainerType>()
    private val containerModifiedAt = mutableStateMapOf<String, Long>()

    init {
        load()
        cleanOrphanImages()
    }

    /** Keeps the main Inventory present and fixed at index 0. Returns whether the order changed. */
    private fun ensureDefaultContainer(): Boolean {
        val index = containers.indexOfFirst { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }
        if (index < 0) {
            containers.add(0, DEFAULT_CONTAINER)
            return true
        }
        if (index > 0) {
            val defaultContainer = containers.removeAt(index)
            containers.add(0, defaultContainer)
            return true
        }
        return false
    }

    private fun parseItems(arr: JSONArray): List<Item> {
        val result = mutableListOf<Item>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            result.add(
                Item(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    category = o.optString("category", "Other"),
                    count = o.optInt("count", 1).coerceIn(1, MAX_STACK),
                    imageFile = if (o.isNull("image")) null else o.optString("image").ifBlank { null },
                    description = o.optString("description", ""),
                    container = o.optString("container", DEFAULT_CONTAINER).ifBlank { DEFAULT_CONTAINER },
                    slot = o.optInt("slot", -1)
                )
            )
        }
        return result
    }

    private fun load() {
        containers.clear()
        items.clear()
        containerIcons.clear()
        containerTypes.clear()
        containerModifiedAt.clear()
        val rawContainers = prefs.getString("containers", null)
        if (rawContainers != null) {
            try {
                val arr = JSONArray(rawContainers)
                for (i in 0 until arr.length()) {
                    val name = arr.optString(i).trim()
                    if (name.isNotEmpty() && containers.none { it.equals(name, ignoreCase = true) }) {
                        containers.add(name)
                    }
                }
            } catch (_: Exception) {
                // ignore corrupted container list
            }
        }
        val containerOrderChanged = ensureDefaultContainer()

        val raw = prefs.getString("items", null)
        if (raw != null) {
            try {
                val loaded = parseItems(JSONArray(raw))
                items.addAll(loaded)
                loaded.forEach { item ->
                    if (containers.none { it.equals(item.container, ignoreCase = true) }) {
                        containers.add(item.container)
                    }
                }
            } catch (_: Exception) {
                // corrupted data: start empty rather than crash
            }
        }
        loadContainerIcons()
        loadContainerTypes()
        loadContainerModifiedAt()
        if (normalizeSlots() || containerOrderChanged) save()
    }

    private fun loadContainerIcons() {
        val raw = prefs.getString("container_icons", null) ?: return
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val savedName = keys.next()
                if (savedName.equals(DEFAULT_CONTAINER, ignoreCase = true) || obj.isNull(savedName)) continue
                val name = containers.firstOrNull { it.equals(savedName, ignoreCase = true) } ?: continue
                val icon = obj.optString(savedName, "").ifBlank { null } ?: continue
                containerIcons[name] = icon
            }
        } catch (_: Exception) {
            // Ignore a corrupted icon map without losing the containers or items.
        }
    }

    private fun loadContainerTypes() {
        val raw = prefs.getString("container_types", null)
        if (raw != null) {
            try {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val savedName = keys.next()
                    val name = containers.firstOrNull { it.equals(savedName, ignoreCase = true) } ?: continue
                    if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) continue
                    val type = ContainerType.fromId(obj.optString(savedName, "")) ?: continue
                    containerTypes[name] = type
                }
            } catch (_: Exception) {
                // Ignore corrupted type metadata and use the name-based defaults below.
            }
        }
        containers.filterNot { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }.forEach { name ->
            if (containerTypes[name] == null) containerTypes[name] = ContainerType.fromName(name)
        }
    }

    private fun loadContainerModifiedAt() {
        val raw = prefs.getString("container_modified_at", null)
        if (raw != null) {
            try {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val savedName = keys.next()
                    val name = containers.firstOrNull { it.equals(savedName, ignoreCase = true) } ?: continue
                    containerModifiedAt[name] = obj.optLong(savedName, 0L)
                }
            } catch (_: Exception) {
                // Missing timestamps simply keep the existing order when sorting by time.
            }
        }
        containers.forEach { name ->
            if (!containerModifiedAt.containsKey(name)) containerModifiedAt[name] = 0L
        }
    }

    fun containerType(name: String): ContainerType {
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
        return containerTypes[actualName] ?: ContainerType.fromName(actualName)
    }

    fun containerTypeLabel(name: String): String =
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) "Inventory" else containerType(name).label

    /** The main Inventory is expandable; custom container types have hard limits. */
    fun containerSlotLimit(name: String): Int =
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) Int.MAX_VALUE else containerType(name).slotCount

    private val defaultContainerIcons: Map<ContainerType, String> by lazy {
        val result = mutableMapOf<ContainerType, String>()
        try {
            appContext.assets.list(CONTAINER_ICON_DIR).orEmpty().forEach { file ->
                val extension = file.substringAfterLast('.', "").lowercase()
                if (extension in ICON_EXTENSIONS) {
                    val type = ContainerType.fromIconName(file.substringBeforeLast('.')) ?: return@forEach
                    if (type !in result) {
                        result[type] = "$ASSET_ICON_PREFIX$CONTAINER_ICON_DIR/$file"
                    }
                }
            }
        } catch (_: Exception) {
            // The directory is intentionally optional.
        }
        result
    }

    fun defaultContainerIcon(type: ContainerType): String? = defaultContainerIcons[type]

    /** A custom icon wins; removing it automatically reveals the type's asset default. */
    fun containerEffectiveIcon(name: String): String? {
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) return null
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: return null
        return containerIcons[actualName] ?: defaultContainerIcon(containerType(actualName))
    }

    private fun touchContainer(name: String) {
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: return
        containerModifiedAt[actualName] = System.currentTimeMillis()
    }

    private fun modifiedAt(name: String): Long {
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: return 0L
        return containerModifiedAt[actualName] ?: 0L
    }

    /** Persists a manual container order without changing modification timestamps. */
    fun reorderContainers(fromName: String, toName: String) {
        val orderChanged = ensureDefaultContainer()
        if (
            fromName == toName ||
            fromName.equals(DEFAULT_CONTAINER, ignoreCase = true) ||
            toName.equals(DEFAULT_CONTAINER, ignoreCase = true)
        ) {
            if (orderChanged) save()
            return
        }
        val fromIndex = containers.indexOfFirst { it.equals(fromName, ignoreCase = true) }
        val toIndex = containers.indexOfFirst { it.equals(toName, ignoreCase = true) }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
            if (orderChanged) save()
            return
        }
        val moving = containers.removeAt(fromIndex)
        containers.add(toIndex, moving)
        save()
    }

    /**
     * Moves a container to its final index after removal. Unlike [reorderContainers], this
     * supports insertion between rows and at either end of the list.
     */
    fun moveContainerToIndex(name: String, targetIndex: Int) {
        val orderChanged = ensureDefaultContainer()
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) {
            if (orderChanged) save()
            return
        }
        val fromIndex = containers.indexOfFirst { it.equals(name, ignoreCase = true) }
        if (fromIndex < 0) {
            if (orderChanged) save()
            return
        }
        val moving = containers.removeAt(fromIndex)
        // Index 0 is reserved for Inventory; all other containers can use every later index.
        val newIndex = targetIndex.coerceIn(1, containers.size)
        if (newIndex == fromIndex) {
            containers.add(fromIndex, moving)
            if (orderChanged) save()
            return
        }
        containers.add(newIndex, moving)
        save()
    }

    private fun defaultContainerRank(name: String): Int {
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) return 0
        return when (containerType(name)) {
            ContainerType.CHEST -> 1
            ContainerType.DOUBLE_CHEST -> 2
            ContainerType.BARREL -> 3
            ContainerType.ENDER_CHEST -> 4
            ContainerType.SHULKER_BOX -> 5
        }
    }

    fun sortContainers(mode: ContainerSortMode) {
        val orderChanged = ensureDefaultContainer()
        if (mode == ContainerSortMode.MANUAL) {
            if (orderChanged) save()
            return
        }
        val defaultName = containers.first { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }
        val originalOrder = containers.filterNot { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }
        val ordered = when (mode) {
            ContainerSortMode.TIME_MODIFIED -> originalOrder.sortedWith(
                compareByDescending<String> { modifiedAt(it) }.thenBy { originalOrder.indexOf(it) }
            )
            ContainerSortMode.DEFAULT_LAYOUT -> originalOrder.sortedWith(
                compareBy<String> { defaultContainerRank(it) }.thenBy { originalOrder.indexOf(it) }
            )
            ContainerSortMode.MANUAL -> originalOrder
        }
        containers.clear()
        containers.add(defaultName)
        containers.addAll(ordered)
        save()
    }

    private fun firstFreeSlot(used: Set<Int>, limit: Int): Int {
        var slot = 0
        while (slot < limit && slot in used) slot++
        return if (slot < limit) slot else -1
    }

    /** Normalizes slots and preserves overflow by moving it to the expandable main Inventory. */
    private fun normalizeSlots(): Boolean {
        var changed = false
        val normalized = mutableListOf<Item>()
        val overflow = mutableListOf<Item>()
        val usedByContainer = mutableMapOf<String, MutableSet<Int>>()
        for (original in items) {
            var item = original
            val containerName = containers.firstOrNull { it.equals(item.container, ignoreCase = true) }
                ?: item.container
            if (item.container != containerName) {
                item = item.copy(container = containerName)
                changed = true
            }
            val limit = containerSlotLimit(containerName)
            val used = usedByContainer.getOrPut(containerName) { mutableSetOf() }
            var slot = item.slot
            if (slot < 0 || slot >= limit || slot in used) {
                slot = firstFreeSlot(used, limit)
                if (slot < 0) {
                    overflow.add(item)
                    changed = true
                    continue
                }
                changed = true
            }
            if (slot != item.slot) {
                item = item.copy(slot = slot)
                changed = true
            }
            normalized.add(item)
            used.add(slot)
        }

        val defaultUsed = normalized
            .filter { it.container.equals(DEFAULT_CONTAINER, ignoreCase = true) }
            .map { it.slot }
            .toMutableSet()
        for (item in overflow) {
            var slot = 0
            while (slot in defaultUsed) slot++
            normalized.add(item.copy(container = DEFAULT_CONTAINER, slot = slot))
            defaultUsed.add(slot)
            changed = true
        }
        if (changed) {
            items.clear()
            items.addAll(normalized)
        }
        return changed
    }

    fun nextFreeSlot(container: String): Int {
        val used = items
            .filter { it.container.equals(container, ignoreCase = true) }
            .map { it.slot }
            .toSet()
        return firstFreeSlot(used, containerSlotLimit(container))
    }

    private fun serializeItems(): JSONArray {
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
                    .put("container", it.container)
                    .put("slot", it.slot)
            )
        }
        return arr
    }

    private fun serializeContainers(): JSONArray {
        val arr = JSONArray()
        containers.forEach { arr.put(it) }
        return arr
    }

    private fun serializeContainerIcons(): JSONObject {
        val obj = JSONObject()
        containerIcons.forEach { (name, icon) -> obj.put(name, icon) }
        return obj
    }

    private fun serializeContainerTypes(): JSONObject {
        val obj = JSONObject()
        containers.filterNot { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }.forEach { name ->
            val type = containerTypes[name] ?: ContainerType.fromName(name)
            obj.put(name, type.id)
        }
        return obj
    }

    private fun serializeContainerModifiedAt(): JSONObject {
        val obj = JSONObject()
        containers.forEach { name -> obj.put(name, modifiedAt(name)) }
        return obj
    }

    private fun save() {
        prefs.edit()
            .putString("items", serializeItems().toString())
            .putString("containers", serializeContainers().toString())
            .putString("container_icons", serializeContainerIcons().toString())
            .putString("container_types", serializeContainerTypes().toString())
            .putString("container_modified_at", serializeContainerModifiedAt().toString())
            .apply()
    }

    fun addContainer(name: String, type: ContainerType? = null): String? {
        val trimmed = name.trim().take(24)
        if (trimmed.isEmpty()) return null
        val existing = containers.firstOrNull { it.equals(trimmed, ignoreCase = true) }
        if (existing != null) return existing
        containers.add(trimmed)
        containerTypes[trimmed] = type ?: ContainerType.fromName(trimmed)
        touchContainer(trimmed)
        save()
        return trimmed
    }

    /** Creates a container of the requested type; [icon] is an optional custom override. */
    fun addChest(icon: String?, type: ContainerType = ContainerType.CHEST): String? {
        val base = when (type) {
            ContainerType.CHEST -> "Chest"
            ContainerType.DOUBLE_CHEST -> "Double Chest"
            ContainerType.BARREL -> "Barrel"
            ContainerType.ENDER_CHEST -> "Ender Chest"
            ContainerType.SHULKER_BOX -> "Shulker Box"
        }
        var number = 1
        while (true) {
            val candidate = if (number == 1) base else "$base $number"
            if (containers.none { it.equals(candidate, ignoreCase = true) }) {
                containers.add(candidate)
                containerTypes[candidate] = type
                if (!icon.isNullOrBlank()) containerIcons[candidate] = icon
                touchContainer(candidate)
                save()
                return candidate
            }
            number++
        }
    }

    fun setContainerIcon(name: String, icon: String?) {
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) return
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: return
        val oldIcon = containerIcons[actualName]
        val newIcon = icon?.takeIf { it.isNotBlank() }
        if (newIcon == null) containerIcons.remove(actualName) else containerIcons[actualName] = newIcon
        touchContainer(actualName)
        save()
        if (oldIcon != null && oldIcon != newIcon) deleteImageIfUnused(oldIcon)
    }

    fun deleteContainer(name: String) {
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) return
        val actualName = containers.firstOrNull { it.equals(name, ignoreCase = true) } ?: return
        val oldIcon = containerIcons[actualName]
        containers.remove(actualName)
        containerIcons.remove(actualName)
        containerTypes.remove(actualName)
        containerModifiedAt.remove(actualName)
        for (i in items.indices) {
            if (items[i].container.equals(actualName, ignoreCase = true)) {
                val slot = nextFreeSlot(DEFAULT_CONTAINER)
                items[i] = items[i].copy(container = DEFAULT_CONTAINER, slot = slot)
            }
        }
        normalizeSlots()
        touchContainer(DEFAULT_CONTAINER)
        save()
        if (oldIcon != null) deleteImageIfUnused(oldIcon)
    }

    fun upsert(item: Item) {
        val containerName = containers.firstOrNull { it.equals(item.container, ignoreCase = true) }
            ?: item.container
        if (containers.none { it.equals(containerName, ignoreCase = true) }) {
            containers.add(containerName)
            containerTypes[containerName] = ContainerType.fromName(containerName)
        }
        val normalizedItem = item.copy(container = containerName)
        val limit = containerSlotLimit(containerName)
        val slotTaken = items.any {
            it.id != normalizedItem.id &&
                it.container.equals(containerName, ignoreCase = true) &&
                it.slot == normalizedItem.slot
        }
        val withSlot = if (
            normalizedItem.slot < 0 || normalizedItem.slot >= limit || slotTaken
        ) {
            normalizedItem.copy(slot = nextFreeSlot(containerName))
        } else {
            normalizedItem
        }
        if (withSlot.slot < 0) return
        val idx = items.indexOfFirst { it.id == withSlot.id }
        val oldImage = if (idx >= 0) items[idx].imageFile else null
        if (idx >= 0) {
            items[idx] = withSlot
        } else {
            items.add(withSlot)
        }
        touchContainer(containerName)
        if (oldImage != null && oldImage != withSlot.imageFile) deleteImageIfUnused(oldImage)
        save()
    }

    fun delete(id: String) {
        val oldItem = items.firstOrNull { it.id == id }
        val oldImage = oldItem?.imageFile
        items.removeAll { it.id == id }
        if (oldItem != null) touchContainer(oldItem.container)
        if (oldImage != null) deleteImageIfUnused(oldImage)
        save()
    }

    /** Removes an item from the list without deleting its image so it can be restored via [restore]. */
    fun removeTemporarily(id: String): Item? {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val removed = items.removeAt(idx)
        touchContainer(removed.container)
        save()
        return removed
    }

    /** Restores a previously removed item. */
    fun restore(item: Item) {
        if (containers.none { it.equals(item.container, ignoreCase = true) }) {
            containers.add(item.container)
        }
        if (items.none { it.id == item.id }) {
            items.add(item)
            normalizeSlots()
            touchContainer(item.container)
            save()
        }
    }

    /** Moves item [fromId] into [targetSlot] (swapping if occupied, leaving gaps if empty). */
    fun moveToSlot(fromId: String, targetSlot: Int) {
        if (targetSlot < 0) return
        val fromIdx = items.indexOfFirst { it.id == fromId }
        if (fromIdx < 0) return
        val moving = items[fromIdx]
        if (targetSlot >= containerSlotLimit(moving.container)) return
        if (moving.slot == targetSlot) return
        val otherIdx = items.indexOfFirst { it.container == moving.container && it.slot == targetSlot }
        if (otherIdx >= 0) {
            val other = items[otherIdx]
            items[otherIdx] = other.copy(slot = moving.slot)
        }
        items[fromIdx] = moving.copy(slot = targetSlot)
        touchContainer(moving.container)
        save()
    }

    /** Moves item [fromId] to the position of item [toId] in the backing list. */
    fun moveItem(fromId: String, toId: String) {
        if (fromId == toId) return
        val fromIdx = items.indexOfFirst { it.id == fromId }
        val toIdx = items.indexOfFirst { it.id == toId }
        if (fromIdx < 0 || toIdx < 0) return
        val moved = items.removeAt(fromIdx)
        items.add(toIdx, moved)
        touchContainer(moved.container)
        save()
    }

    fun imageFile(name: String) = File(imageDir, name)

    /** Lists bundled default item icons from app/src/main/assets/item_icons/ as "asset:<filename>". */
    fun defaultIcons(): List<String> = try {
        appContext.assets.list(ASSET_ICON_DIR).orEmpty()
            .filter { it.substringAfterLast('.', "").lowercase() in ICON_EXTENSIONS }
            .sortedBy { it.lowercase() }
            .map { "$ASSET_ICON_PREFIX$it" }
    } catch (_: Exception) {
        emptyList()
    }

    /** Decodes an item icon from either app storage or bundled assets. */
    fun loadIconBitmap(name: String): Bitmap? = try {
        if (name.startsWith(ASSET_ICON_PREFIX)) {
            val assetName = name.removePrefix(ASSET_ICON_PREFIX)
            val path = if (assetName.contains('/')) assetName else "$ASSET_ICON_DIR/$assetName"
            appContext.assets.open(path).use { BitmapFactory.decodeStream(it) }
        } else {
            BitmapFactory.decodeFile(imageFile(name).path)
        }
    } catch (_: Exception) {
        null
    }

    fun deleteImage(name: String) {
        if (name.startsWith(ASSET_ICON_PREFIX)) return
        File(imageDir, name).delete()
    }

    /** Deletes a picture only when neither an item nor a custom chest still uses it. */
    fun deleteImageIfUnused(name: String?) {
        if (name == null || name.startsWith(ASSET_ICON_PREFIX)) return
        val usedByItem = items.any { it.imageFile == name }
        val usedByChest = containerIcons.values.any { it == name }
        if (!usedByItem && !usedByChest) deleteImage(name)
    }

    /** Removes image files on disk that are no longer referenced by an item or chest. */
    fun cleanOrphanImages(keep: Set<String> = emptySet()) {
        val used = items.mapNotNull { it.imageFile }.toSet() + containerIcons.values + keep
        imageDir.listFiles().orEmpty().forEach { file ->
            if (file.isFile && file.name !in used) {
                file.delete()
            }
        }
    }

    /** Decodes a picked picture (EXIF-rotated, capped in size) for the crop/zoom preview. */
    fun decodePreview(uri: Uri): Bitmap? {
        return try {
            val resolver = appContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_MAX_SIZE) sample *= 2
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

            if (rotation == 0f) return decoded
            val matrix = Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves a square crop of [source] as a 128x128 PNG icon.
     * [centerX]/[centerY] are normalized (0..1) inside [source]; [zoom] >= 1f zooms into the short side.
     */
    fun saveCroppedIcon(source: Bitmap, centerX: Float, centerY: Float, zoom: Float): String? {
        return try {
            val baseSide = minOf(source.width, source.height).toFloat()
            val cropSide = (baseSide / zoom.coerceAtLeast(1f)).toInt().coerceIn(1, minOf(source.width, source.height))
            val half = cropSide / 2f
            val cx = (centerX * source.width).coerceIn(half, source.width - half)
            val cy = (centerY * source.height).coerceIn(half, source.height - half)
            val left = (cx - half).toInt().coerceIn(0, source.width - cropSide)
            val top = (cy - half).toInt().coerceIn(0, source.height - cropSide)

            val scale = ICON_SIZE.toFloat() / cropSide
            val matrix = Matrix().apply { postScale(scale, scale) }
            val icon = Bitmap.createBitmap(source, left, top, cropSide, cropSide, matrix, true)
            val name = "img_${UUID.randomUUID()}.png"
            File(imageDir, name).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (icon !== source) icon.recycle()
            name
        } catch (_: Exception) {
            null
        }
    }

    /** Copies a picked picture into app storage as a centered square icon. Returns its file name. */
    fun importImage(uri: Uri): String? {
        val preview = decodePreview(uri) ?: return null
        return try {
            saveCroppedIcon(preview, 0.5f, 0.5f, 1f)
        } finally {
            preview.recycle()
        }
    }

    /**
     * Writes the whole inventory (items + containers JSON + picture files) as a zip into [uri],
     * which the caller gets from the system file picker. Returns false on failure.
     */
    fun exportTo(uri: Uri): Boolean {
        return try {
            val stream = appContext.contentResolver.openOutputStream(uri) ?: return false
            stream.use { out ->
                ZipOutputStream(out.buffered()).use { zip ->
                    val root = JSONObject()
                        .put("containers", serializeContainers())
                        .put("containerIcons", serializeContainerIcons())
                        .put("containerTypes", serializeContainerTypes())
                        .put("containerModifiedAt", serializeContainerModifiedAt())
                        .put("items", serializeItems())
                    zip.putNextEntry(ZipEntry("inventory.json"))
                    zip.write(root.toString().toByteArray())
                    zip.closeEntry()
                    (items.mapNotNull { it.imageFile } + containerIcons.values)
                        .filterNot { it.startsWith(ASSET_ICON_PREFIX) }
                        .distinct()
                        .forEach { name ->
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
            val data = json?.trim() ?: return false
            val restoredContainers = mutableListOf<String>()
            var iconData: JSONObject? = null
            var typeData: JSONObject? = null
            var modifiedData: JSONObject? = null
            val arr: JSONArray
            if (data.startsWith("{")) {
                val root = JSONObject(data)
                iconData = root.optJSONObject("containerIcons")
                typeData = root.optJSONObject("containerTypes")
                modifiedData = root.optJSONObject("containerModifiedAt")
                val cArr = root.optJSONArray("containers")
                if (cArr != null) {
                    for (i in 0 until cArr.length()) {
                        val name = cArr.optString(i).trim()
                        if (name.isNotEmpty() && restoredContainers.none { it.equals(name, ignoreCase = true) }) {
                            restoredContainers.add(name)
                        }
                    }
                }
                arr = root.getJSONArray("items")
            } else {
                arr = JSONArray(data)
            }
            val restored = parseItems(arr).map { item ->
                val img = item.imageFile
                item.copy(
                    imageFile = when {
                        img == null -> null
                        img.startsWith(ASSET_ICON_PREFIX) -> img
                        else -> imageMap[img]
                    }
                )
            }
            restored.forEach { item ->
                if (restoredContainers.none { it.equals(item.container, ignoreCase = true) }) {
                    restoredContainers.add(item.container)
                }
            }
            val restoredIcons = mutableMapOf<String, String>()
            iconData?.let { icons ->
                val keys = icons.keys()
                while (keys.hasNext()) {
                    val savedName = keys.next()
                    if (savedName.equals(DEFAULT_CONTAINER, ignoreCase = true) || icons.isNull(savedName)) continue
                    val name = restoredContainers.firstOrNull { it.equals(savedName, ignoreCase = true) } ?: continue
                    val savedIcon = icons.optString(savedName, "").ifBlank { null } ?: continue
                    val mappedIcon = when {
                        savedIcon.startsWith(ASSET_ICON_PREFIX) -> savedIcon
                        else -> imageMap[savedIcon]
                    }
                    if (mappedIcon != null) restoredIcons[name] = mappedIcon
                }
            }
            val restoredTypes = mutableMapOf<String, ContainerType>()
            typeData?.let { types ->
                val keys = types.keys()
                while (keys.hasNext()) {
                    val savedName = keys.next()
                    val name = restoredContainers.firstOrNull { it.equals(savedName, ignoreCase = true) }
                        ?: continue
                    if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) continue
                    val type = ContainerType.fromId(types.optString(savedName, "")) ?: continue
                    restoredTypes[name] = type
                }
            }
            restoredContainers.filterNot { it.equals(DEFAULT_CONTAINER, ignoreCase = true) }.forEach { name ->
                if (restoredTypes[name] == null) restoredTypes[name] = ContainerType.fromName(name)
            }
            val restoredModifiedAt = mutableMapOf<String, Long>()
            modifiedData?.let { times ->
                val keys = times.keys()
                while (keys.hasNext()) {
                    val savedName = keys.next()
                    val name = restoredContainers.firstOrNull { it.equals(savedName, ignoreCase = true) } ?: continue
                    restoredModifiedAt[name] = times.optLong(savedName, 0L)
                }
            }
            containers.clear()
            containers.addAll(restoredContainers)
            ensureDefaultContainer()
            containerIcons.clear()
            restoredIcons.forEach { (name, icon) -> containerIcons[name] = icon }
            containerTypes.clear()
            restoredTypes.forEach { (name, type) -> containerTypes[name] = type }
            containerModifiedAt.clear()
            restoredModifiedAt.forEach { (name, time) -> containerModifiedAt[name] = time }
            containers.forEach { name ->
                if (!containerModifiedAt.containsKey(name)) containerModifiedAt[name] = 0L
            }
            items.clear()
            items.addAll(restored)
            normalizeSlots()
            save()
            cleanOrphanImages()
            true
        } catch (_: Exception) {
            false
        }
    }
}
