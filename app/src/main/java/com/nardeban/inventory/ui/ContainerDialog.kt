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
import com.nardeban.inventory.data.ContainerType
import com.nardeban.inventory.data.DEFAULT_CONTAINER
import com.nardeban.inventory.data.InventoryStore

/** Switch between containers, add typed containers, choose icons, or delete custom containers. */
@Composable
fun ContainerDialog(
    store: InventoryStore,
    current: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var iconTarget by remember { mutableStateOf<String?>(null) }
    var addingType by remember { mutableStateOf<ContainerType?>(null) }

    addingType?.let { type ->
        ChestIconDialog(
            store = store,
            containerName = null,
            containerType = type,
            onSelect = { icon ->
                val added = store.addChest(icon, type)
                if (added != null) {
                    onSelect(added)
                    onClose()
                }
            },
            onClose = { addingType = null }
        )
    }

    iconTarget?.let { target ->
        ChestIconDialog(
            store = store,
            containerName = target,
            containerType = store.containerType(target),
            onSelect = { icon ->
                store.setContainerIcon(target, icon)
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
                McText("Containers")
                McText("Type label on the left, icon on the right. Icons are optional.", size = 14.dp)
                store.containers.forEach { name ->
                    val count = store.items.count { it.container == name }
                    val isDefault = name.equals(DEFAULT_CONTAINER, ignoreCase = true)
                    val selected = name == current
                    val typeLabel = store.containerTypeLabel(name)
                    val effectiveIcon = if (isDefault) null else store.containerEffectiveIcon(name)
                    val iconBitmap = rememberItemBitmap(store, effectiveIcon)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        McButton(
                            text = "$typeLabel ($count)",
                            onClick = { onSelect(name); onClose() },
                            modifier = Modifier.weight(1f),
                            highlighted = selected
                        )
                        if (!isDefault) {
                            McButton(
                                text = if (iconBitmap == null) "+" else typeLabel,
                                onClick = { iconTarget = name },
                                modifier = Modifier.width(56.dp),
                                icon = iconBitmap,
                                iconDescription = typeLabel
                            )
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

                McText("Add a container", size = 14.dp)
                ContainerType.entries.forEach { type ->
                    McButton(
                        "Add ${type.label.lowercase()}",
                        { addingType = type },
                        Modifier.fillMaxWidth()
                    )
                }
                McButton("Done", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
