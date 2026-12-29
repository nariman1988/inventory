package com.nardeban.inventory.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nardeban.inventory.audio.Sounds
import com.nardeban.inventory.data.InventoryStore
import com.nardeban.inventory.data.Item
import com.nardeban.inventory.data.MAX_STACK
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private val DEFAULT_CATEGORIES = listOf("Food", "Kitchen", "Tools", "Bathroom", "Bedroom", "Other")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorDialog(
    store: InventoryStore,
    target: EditorTarget,
    categories: List<String>,
    onDelete: (Item) -> Unit,
    onClose: () -> Unit
) {
    val original = target.item
    val containerName = original?.container ?: target.defaultContainer
    val containerFull = original == null && store.nextFreeSlot(containerName) < 0
    var name by remember { mutableStateOf(original?.name ?: "") }
    var category by remember { mutableStateOf(original?.category ?: target.defaultCategory ?: "") }
    var countText by remember { mutableStateOf((original?.count ?: 1).toString()) }
    var imageFile by remember { mutableStateOf(original?.imageFile) }
    var description by remember { mutableStateOf(original?.description ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingCrop by remember { mutableStateOf<Bitmap?>(null) }
    var showPresets by remember { mutableStateOf(false) }
    val defaultIcons = remember { store.defaultIcons() }
    // pictures imported during this edit, so they can be cleaned up if the edit is cancelled
    val imported = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    fun dropImported(file: String) {
        if (file in imported) {
            store.deleteImage(file)
            imported.remove(file)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val preview = withContext(Dispatchers.IO) { store.decodePreview(uri) }
                if (preview != null) {
                    pendingCrop?.recycle()
                    pendingCrop = preview
                }
            }
        }
    }

    fun cancel() {
        pendingCrop?.recycle()
        pendingCrop = null
        imported.toList().forEach { store.deleteImage(it) }
        onClose()
    }

    val count = countText.toIntOrNull()?.coerceIn(1, MAX_STACK) ?: 1
    fun setCount(n: Int) {
        countText = n.coerceIn(1, MAX_STACK).toString()
    }

    val categoryChoices = (DEFAULT_CATEGORIES + categories).distinctBy { it.lowercase() }

    pendingCrop?.let { preview ->
        ImageCropDialog(
            bitmap = preview,
            onConfirm = { cx, cy, zoom ->
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        store.saveCroppedIcon(preview, cx, cy, zoom)
                    }
                    preview.recycle()
                    pendingCrop = null
                    if (file != null) {
                        imageFile?.let { dropImported(it) }
                        imported.add(file)
                        imageFile = file
                    }
                }
            },
            onCancel = {
                preview.recycle()
                pendingCrop = null
            }
        )
    }

    if (showPresets) {
        DefaultIconDialog(
            store = store,
            icons = defaultIcons,
            onSelect = { key ->
                imageFile?.let { dropImported(it) }
                imageFile = key
            },
            onClose = { showPresets = false }
        )
    }

    Dialog(
        onDismissRequest = { cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        McPanel(Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                McText(if (original == null) "Add Item" else "Edit Item")

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        McSlot(
                            Modifier.size(80.dp),
                            onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            val bitmap = rememberItemBitmap(store, imageFile)
                            if (bitmap != null) {
                                Image(
                                    bitmap, null,
                                    Modifier.fillMaxSize().padding(8.dp),
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.None
                                )
                            } else {
                                McText(
                                    "+", Modifier.align(Alignment.Center),
                                    size = 40.dp, color = Color.White, shadow = true
                                )
                            }
                        }
                        if (imageFile != null) {
                            McButton("Clear", {
                                imageFile?.let { dropImported(it) }
                                imageFile = null
                            }, minHeight = 32.dp)
                        } else {
                            McText("Picture")
                        }
                        if (defaultIcons.isNotEmpty()) {
                            McButton("Preset", { showPresets = true }, minHeight = 32.dp)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        McText("Name")
                        McField(name, { name = it.take(24) }, "Item name")
                    }
                }

                McText("Description")
                McField(description, { description = it.take(200) }, "Notes about it", singleLine = false)

                McText("Category")
                McField(category, { category = it.take(16) }, "e.g. Kitchen")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryChoices.forEach { c ->
                        McButton(
                            c, { category = c },
                            highlighted = category.trim().equals(c, ignoreCase = true),
                            minHeight = 32.dp
                        )
                    }
                }

                McText("Amount (1-$MAX_STACK)")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    McButton("MIN", { setCount(1) }, Modifier.weight(1f), enabled = count > 1)
                    McButton("-", { setCount(count - 1) }, Modifier.width(44.dp), enabled = count > 1)
                    McField(
                        countText,
                        { v ->
                            val digits = v.filter { it.isDigit() }.take(2)
                            countText = if (digits.isEmpty()) "" else digits.toInt().coerceAtMost(MAX_STACK).toString()
                        },
                        "1",
                        Modifier.width(64.dp),
                        keyboardType = KeyboardType.Number,
                        textAlign = TextAlign.Center
                    )
                    McButton("+", { setCount(count + 1) }, Modifier.width(44.dp), enabled = count < MAX_STACK)
                    McButton("MAX", { setCount(MAX_STACK) }, Modifier.weight(1f), enabled = count < MAX_STACK)
                }

                if (containerFull) {
                    McText(
                        "This container is full (${store.containerSlotLimit(containerName)} slots).",
                        size = 14.dp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    McButton(
                        "Save",
                        {
                            val item = Item(
                                id = original?.id ?: UUID.randomUUID().toString(),
                                name = name.trim(),
                                category = category.trim().ifBlank { "Other" },
                                count = count,
                                imageFile = imageFile,
                                description = description.trim(),
                                container = original?.container ?: target.defaultContainer,
                                slot = original?.slot ?: target.defaultSlot
                            )
                            imported.filter { it != imageFile }.forEach { store.deleteImage(it) }
                            store.upsert(item)
                            Sounds.pickup()
                            onClose()
                        },
                        Modifier.weight(1f),
                        enabled = name.isNotBlank() && !containerFull
                    )
                    McButton("Cancel", { cancel() }, Modifier.weight(1f))
                }

                if (original != null) {
                    McButton(
                        if (confirmDelete) "Really delete?" else "Delete",
                        {
                            if (confirmDelete) {
                                imported.toList().forEach { store.deleteImage(it) }
                                onDelete(original)
                                onClose()
                            } else {
                                confirmDelete = true
                            }
                        },
                        Modifier.fillMaxWidth(),
                        face = Mc.Danger
                    )
                }
            }
        }
    }
}
