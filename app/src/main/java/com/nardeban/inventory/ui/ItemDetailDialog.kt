package com.nardeban.inventory.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import com.nardeban.inventory.data.InventoryStore
import com.nardeban.inventory.data.Item

/** Read-only view of one item: big picture, name, category, amount and the notes. */
@Composable
fun ItemDetailDialog(
    store: InventoryStore,
    item: Item,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                McSlot(Modifier.size(120.dp)) {
                    ItemIcon(item, store, 120.dp)
                }
                McText(item.name, size = 24.dp, maxLines = 2)
                McText("${item.category} · ${item.count}", size = 16.dp)
                if (item.description.isNotBlank()) {
                    McText(item.description, Modifier.fillMaxWidth())
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    McButton("Edit", onEdit, Modifier.weight(1f))
                    McButton(
                        if (confirmDelete) "Really delete?" else "Delete",
                        { if (confirmDelete) onDelete() else confirmDelete = true },
                        Modifier.weight(1f),
                        face = Mc.Danger
                    )
                }
                McButton("Close", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
