package com.nardeban.inventory.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.InventoryStore

/** Grid picker for bundled default item icons placed in app/src/main/assets/item_icons/. */
@Composable
fun DefaultIconDialog(
    store: InventoryStore,
    icons: List<String>,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                McText("Default icons")
                if (icons.isEmpty()) {
                    McText("No default icons added yet.", size = 14.dp)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(icons) { key ->
                            val bitmap = rememberItemBitmap(store, key)
                            McSlot(
                                Modifier.fillMaxWidth().aspectRatio(1f),
                                onClick = {
                                    onSelect(key)
                                    onClose()
                                }
                            ) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = key.substringAfterLast('/'),
                                        modifier = Modifier.fillMaxSize().padding(6.dp),
                                        contentScale = ContentScale.Fit,
                                        filterQuality = FilterQuality.None
                                    )
                                }
                            }
                        }
                    }
                }
                McButton("Cancel", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
