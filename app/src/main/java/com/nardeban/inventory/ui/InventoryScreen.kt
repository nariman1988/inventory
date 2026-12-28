package com.nardeban.inventory.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nardeban.inventory.audio.Sounds
import com.nardeban.inventory.data.InventoryStore
import com.nardeban.inventory.data.Item

private const val TOTAL_SLOTS = 256

data class EditorTarget(val item: Item?, val defaultCategory: String?)

@Composable
fun rememberItemBitmap(store: InventoryStore, file: String?): ImageBitmap? =
    remember(file) {
        file?.let { BitmapFactory.decodeFile(store.imageFile(it).path)?.asImageBitmap() }
    }

/** Picture (or first letter if there is none) plus the stack count in the bottom-right corner. */
@Composable
fun ItemIcon(item: Item, store: InventoryStore, slotSize: Dp) {
    val bitmap = rememberItemBitmap(store, item.imageFile)
    Box(
        Modifier.fillMaxSize().padding(slotSize * 0.12f),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None
            )
        } else {
            McText(
                item.name.take(1).uppercase(),
                size = slotSize * 0.5f,
                color = Color.White,
                shadow = true
            )
        }
    }
    if (item.count > 1) {
        Box(
            Modifier.fillMaxSize().padding(end = 3.dp, bottom = 1.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            McText(item.count.toString(), size = slotSize * 0.34f, color = Color.White, shadow = true)
        }
    }
}

/** Dimmed dirt background like Minecraft's menu screens. */
@Composable
fun DirtBackground() {
    Canvas(Modifier.fillMaxSize()) {
        val cell = 32.dp.toPx()
        val palette = listOf(Color(0xFF3B2A1C), Color(0xFF33241A), Color(0xFF45321F), Color(0xFF2B1F15))
        val rnd = java.util.Random(7)
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (y in 0 until rows) for (x in 0 until cols) {
            drawRect(palette[rnd.nextInt(palette.size)], Offset(x * cell, y * cell), Size(cell, cell))
        }
    }
}

@Composable
fun McTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val face = if (selected) Mc.Panel else Mc.Slot
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .height(if (selected) 40.dp else 34.dp)
            .drawBehind {
                val o = 3.dp.toPx()
                val e = 2.dp.toPx()
                val bottom = if (selected) 0f else o
                val h = size.height - o - bottom
                drawRect(Color.Black)
                drawRect(face, Offset(o, o), Size(size.width - 2 * o, h))
                drawRect(Mc.PanelLight, Offset(o, o), Size(size.width - 2 * o, e))
                drawRect(Mc.PanelLight, Offset(o, o), Size(e, h))
                drawRect(Mc.PanelDark, Offset(size.width - o - e, o), Size(e, h))
            }
            .clickable(interactionSource = source, indication = null, onClick = { Sounds.click(); onClick() })
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        McText(label, size = 16.dp, color = if (selected) Mc.Text else Color(0xFF2A2A2A))
    }
}

@Composable
fun InventoryScreen(store: InventoryStore) {
    var selectedTab by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var showMusic by remember { mutableStateOf(false) }

    val categories = store.items.map { it.category }.distinct().sortedBy { it.lowercase() }
    val tab = selectedTab?.takeIf { it in categories }
    val shown = if (tab == null) store.items.toList() else store.items.filter { it.category == tab }

    Box(Modifier.fillMaxSize()) {
        DirtBackground()
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                McPanel(Modifier.fillMaxSize().padding(top = 34.dp)) {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            McText(tab ?: "Inventory", Modifier.weight(1f), maxLines = 1)
                            McButton("Music", { showMusic = true }, minHeight = 32.dp)
                        }
                        Spacer(Modifier.height(8.dp))
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val cols = 8
                            val slotSize = maxWidth / cols
                            // 256 slots; grows only if there are ever more items than that
                            val rows = maxOf(TOTAL_SLOTS, shown.size + cols) / cols
                            LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize()) {
                                items(rows * cols) { index ->
                                    val item = shown.getOrNull(index)
                                    McSlot(
                                        Modifier.fillMaxWidth().aspectRatio(1f),
                                        onClick = { editor = EditorTarget(item, tab) }
                                    ) {
                                        if (item != null) ItemIcon(item, store, slotSize)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        McText(
                            if (store.items.isEmpty()) "Tap a slot to add an item"
                            else "${store.items.size} item types",
                            size = 16.dp
                        )
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(start = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    McTab("All", tab == null) { selectedTab = null }
                    categories.forEach { c -> McTab(c, tab == c) { selectedTab = c } }
                }
            }
        }
    }

    if (showMusic) MusicDialog(onClose = { showMusic = false })

    editor?.let { target ->
        EditorDialog(
            store = store,
            target = target,
            categories = categories,
            onClose = { editor = null }
        )
    }
}
