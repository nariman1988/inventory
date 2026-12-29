package com.nardeban.inventory.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.DEFAULT_CONTAINER
import com.nardeban.inventory.data.InventoryStore

/** Switch between containers (chests), choose chest icons, or delete custom chests. */
@Composable
fun ContainerDialog(
    store: InventoryStore,
    current: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var iconTarget by remember { mutableStateOf<String?>(null) }
    var addingChest by remember { mutableStateOf(false) }

    if (addingChest) {
        ChestIconDialog(
            store = store,
            containerName = null,
            onSelect = { icon ->
                val added = store.addChest(icon)
                if (added != null) {
                    onSelect(added)
                    onClose()
                }
            },
            onClose = { addingChest = false }
        )
    }

    iconTarget?.let { target ->
        ChestIconDialog(
            store = store,
            containerName = target,
            onSelect = { icon ->
                store.setContainerIcon(target, icon.takeIf { it.isNotBlank() })
            },
            onClose = { iconTarget = null }
        )
    }

    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                McText("Chests")
                McText("Custom chests can be shown by icon instead of a name.", size = 14.dp)
                store.containers.forEach { name ->
                    val count = store.items.count { it.container == name }
                    val isDefault = name.equals(DEFAULT_CONTAINER, ignoreCase = true)
                    val selected = name == current
                    val icon = if (isDefault) null else store.containerIcons[name]
                    val iconBitmap = rememberItemBitmap(store, icon)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        McButton(
                            text = if (icon == null) "$name ($count)" else name,
                            onClick = { onSelect(name); onClose() },
                            modifier = Modifier.weight(1f),
                            highlighted = selected,
                            icon = iconBitmap
                        )
                        if (!isDefault) {
                            McButton(
                                "Icon",
                                { iconTarget = name },
                                Modifier.width(56.dp)
                            )
                        }
                        if (!isDefault) {
                            val confirming = confirmDelete == name
                            McButton(
                                if (confirming) "Sure?" else "X",
                                {
                                    if (confirming) {
                                        store.deleteContainer(name)
                                        if (current == name) onSelect(DEFAULT_CONTAINER)
                                        confirmDelete = null
                                    } else {
                                        confirmDelete = name
                                    }
                                },
                                face = Mc.Danger
                            )
                        }
                    }
                }

                McButton(
                    "Add chest",
                    { addingChest = true },
                    Modifier.fillMaxWidth()
                )
                McButton("Done", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
