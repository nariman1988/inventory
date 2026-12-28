package com.nardeban.inventory.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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

/** Switch between named containers (chests), add new ones, or delete custom ones. */
@Composable
fun ContainerDialog(
    store: InventoryStore,
    current: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                McText("Containers")
                store.containers.forEach { name ->
                    val count = store.items.count { it.container == name }
                    val isDefault = name.equals(DEFAULT_CONTAINER, ignoreCase = true)
                    val selected = name == current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        McButton(
                            "$name ($count)",
                            { onSelect(name); onClose() },
                            Modifier.weight(1f),
                            highlighted = selected
                        )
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    McField(newName, { newName = it.take(24) }, "New container", Modifier.weight(1f))
                    McButton(
                        "Add",
                        {
                            val added = store.addContainer(newName)
                            if (added != null) {
                                newName = ""
                                onSelect(added)
                                onClose()
                            }
                        },
                        enabled = newName.isNotBlank()
                    )
                }

                McButton("Done", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
