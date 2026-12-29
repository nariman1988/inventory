package com.nardeban.inventory.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.ContainerType
import com.nardeban.inventory.data.InventoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Icon-first picker for a custom chest. A null [containerName] creates a new chest. */
@Composable
fun ChestIconDialog(
    store: InventoryStore,
    containerName: String?,
    containerType: ContainerType = ContainerType.CHEST,
    onSelect: (String?) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val defaultIcons = remember(containerType) {
        (listOfNotNull(store.defaultContainerIcon(containerType)) + store.defaultIcons()).distinct()
    }
    var showPresets by remember { mutableStateOf(false) }
    var pendingCrop by remember { mutableStateOf<Bitmap?>(null) }
    var message by remember { mutableStateOf("") }
    val currentIcon = if (containerName != null) {
        store.containerEffectiveIcon(containerName)
    } else {
        store.defaultContainerIcon(containerType)
    }
    val currentCustomIcon = containerName?.let { store.containerIcons[it] }
    val currentBitmap = rememberItemBitmap(store, currentIcon)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val preview = withContext(Dispatchers.IO) { store.decodePreview(uri) }
            if (preview != null) {
                pendingCrop?.recycle()
                pendingCrop = preview
            } else {
                message = "Could not open that image"
            }
        }
    }

    fun cancel() {
        pendingCrop?.recycle()
        pendingCrop = null
        onClose()
    }

    pendingCrop?.let { preview ->
        ImageCropDialog(
            bitmap = preview,
            onConfirm = { centerX, centerY, zoom ->
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        store.saveCroppedIcon(preview, centerX, centerY, zoom)
                    }
                    preview.recycle()
                    pendingCrop = null
                    if (file != null) {
                        onSelect(file)
                        onClose()
                    } else {
                        message = "Could not save that image"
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
            onSelect = {
                onSelect(it)
                onClose()
            },
            onClose = { showPresets = false }
        )
    }

    Dialog(onDismissRequest = { cancel() }) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                McText(
                    if (containerName == null) "Add ${containerType.label.lowercase()}" else "${containerType.label} icon"
                )
                McText(
                    if (containerName == null) {
                        "Choose an icon, or add without one."
                    } else {
                        "Remove a custom icon to restore the type default."
                    },
                    size = 14.dp
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    McText(containerType.label, Modifier.weight(1f))
                    if (currentBitmap != null) {
                        McSlot(Modifier.size(72.dp)) {
                            Image(
                                bitmap = currentBitmap,
                                contentDescription = "Current ${containerType.label} icon",
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.None
                            )
                        }
                    } else {
                        McText("+", size = 32.dp)
                    }
                }
                McButton("Default icons", { showPresets = true }, Modifier.fillMaxWidth())
                McButton(
                    "From device",
                    {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    Modifier.fillMaxWidth()
                )
                if (containerName == null) {
                    McButton(
                        "Add without icon",
                        {
                            onSelect(null)
                            onClose()
                        },
                        Modifier.fillMaxWidth()
                    )
                } else if (currentCustomIcon != null) {
                    McButton(
                        "Remove custom icon",
                        {
                            onSelect(null)
                            onClose()
                        },
                        Modifier.fillMaxWidth(),
                        face = Mc.Danger
                    )
                }
                if (message.isNotEmpty()) McText(message, size = 14.dp)
                McButton("Cancel", { cancel() }, Modifier.fillMaxWidth())
            }
        }
    }
}
