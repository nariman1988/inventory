package com.nardeban.inventory.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.nardeban.inventory.audio.Sounds
import com.nardeban.inventory.data.DEFAULT_CONTAINER
import com.nardeban.inventory.data.DEFAULT_CONTAINER_SLOTS
import com.nardeban.inventory.data.InventoryStore
import com.nardeban.inventory.data.Item
import kotlinx.coroutines.delay

private const val TOTAL_SLOTS = DEFAULT_CONTAINER_SLOTS
private const val TELEGRAM_URL = "https://t.me/IMMORTAL_MGS"
private const val GITHUB_URL = "https://github.com/nariman1988/inventory"

private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
    }
}

/** Grid ordering, cycled with the Sort button. */
private enum class SortMode(val label: String) {
    DEFAULT("Default"),
    NAME("Name"),
    COUNT("Count")
}

data class EditorTarget(
    val item: Item?,
    val defaultCategory: String?,
    val defaultContainer: String = DEFAULT_CONTAINER,
    val defaultSlot: Int = -1
)

private val bitmapCache = object : android.util.LruCache<String, ImageBitmap>(128) {}

@Composable
fun rememberItemBitmap(store: InventoryStore, file: String?): ImageBitmap? =
    remember(file) {
        if (file == null) return@remember null
        bitmapCache.get(file) ?: store.loadIconBitmap(file)?.asImageBitmap()?.also {
            bitmapCache.put(file, it)
        }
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

/** Dimmed dirt background like Minecraft's menu screens, cached to avoid per-frame allocations. */
@Composable
fun DirtBackground() {
    Box(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val cell = 32.dp.toPx()
                val palette = listOf(Color(0xFF3B2A1C), Color(0xFF33241A), Color(0xFF45321F), Color(0xFF2B1F15))
                val rnd = java.util.Random(7)
                val cols = (size.width / cell).toInt() + 1
                val rows = (size.height / cell).toInt() + 1
                val rects = ArrayList<Pair<Color, Offset>>(cols * rows)
                for (y in 0 until rows) for (x in 0 until cols) {
                    rects.add(palette[rnd.nextInt(palette.size)] to Offset(x * cell, y * cell))
                }
                val cellSize = Size(cell, cell)
                onDrawBehind {
                    for (i in rects.indices) {
                        val (color, offset) = rects[i]
                        drawRect(color, offset, cellSize)
                    }
                }
            }
    )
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
    var selectedContainer by rememberSaveable { mutableStateOf(DEFAULT_CONTAINER) }
    var selectedTab by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var showMusic by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showContainers by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortOrdinal by rememberSaveable { mutableStateOf(0) }
    var pendingUndo by remember { mutableStateOf<Item?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }

    val sort = SortMode.entries.getOrElse(sortOrdinal) { SortMode.DEFAULT }

    // Keep selectedContainer valid if it was removed
    val container = if (selectedContainer in store.containers) selectedContainer else DEFAULT_CONTAINER
    val isDefaultContainer = container.equals(DEFAULT_CONTAINER, ignoreCase = true)
    val containerItems = store.items.filter { it.container == container }
    val containerIcon = if (isDefaultContainer) null else store.containerEffectiveIcon(container)
    val containerIconBitmap = rememberItemBitmap(store, containerIcon)
    val containerTypeLabel = store.containerTypeLabel(container)

    val categories = containerItems.map { it.category }.distinct().sortedBy { it.lowercase() }
    val counts = containerItems.groupingBy { it.category }.eachCount()
    val tab = selectedTab?.takeIf { it in categories }

    val q = query.trim()
    val shown = run {
        val base = if (tab == null) containerItems else containerItems.filter { it.category == tab }
        val matching = if (q.isEmpty()) base else base.filter {
            it.name.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
        }
        when (sort) {
            SortMode.DEFAULT -> matching
            SortMode.NAME -> matching.sortedBy { it.name.lowercase() }
            SortMode.COUNT -> matching.sortedByDescending { it.count }
        }
    }
    // Manual mode keeps real slot positions, including gaps, in both All and category tabs.
    // Search and explicit name/count sorting intentionally use compact result lists.
    val useSlotLayout = sort == SortMode.DEFAULT && q.isEmpty()
    val canReorder = useSlotLayout && tab == null
    val slotMap = if (useSlotLayout) containerItems.associateBy { it.slot } else emptyMap()
    val visibleSlotMap = if (useSlotLayout) shown.associateBy { it.slot } else emptyMap()
    val detailItem = detailId?.let { id -> store.items.firstOrNull { it.id == id } }
    val totalItems = containerItems.sumOf { it.count }

    // Auto-commit pending delete after 6 seconds and remove its image file
    LaunchedEffect(pendingUndo?.id) {
        val item = pendingUndo ?: return@LaunchedEffect
        delay(6000)
        item.imageFile?.let { file ->
            if (store.items.none { it.imageFile == file }) {
                store.deleteImageIfUnused(file)
            }
        }
        pendingUndo = null
    }

    fun deleteWithUndo(item: Item) {
        // Commit any previous pending delete immediately
        pendingUndo?.imageFile?.let { oldFile ->
            if (store.items.none { it.imageFile == oldFile }) {
                store.deleteImageIfUnused(oldFile)
            }
        }
        val removed = store.removeTemporarily(item.id)
        if (removed != null) {
            pendingUndo = removed
            Sounds.remove()
        }
    }

    val gridState = rememberLazyGridState()
    val context = LocalContext.current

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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            McButton(
                                containerTypeLabel,
                                { showContainers = true },
                                Modifier.weight(1f),
                                minHeight = 32.dp,
                                icon = containerIconBitmap,
                                iconDescription = containerTypeLabel,
                                showTextWithIcon = true
                            )
                            McButton(
                                sort.label,
                                { sortOrdinal = (sortOrdinal + 1) % SortMode.entries.size },
                                minHeight = 32.dp
                            )
                            McButton("Music", { showMusic = true }, minHeight = 32.dp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            McField(q, { query = it }, "Search items", Modifier.weight(1f))
                            if (q.isNotEmpty()) {
                                McButton("X", { query = "" }, Modifier.width(48.dp), minHeight = 32.dp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val cols = 8
                            val slotSize = maxWidth / cols
                            val maxItemSlot = if (useSlotLayout) {
                                shown.maxOfOrNull { it.slot } ?: -1
                            } else {
                                containerItems.maxOfOrNull { it.slot } ?: -1
                            }
                            // Custom containers show exactly their type's slot count, including a partial last row.
                            val slotCount = when {
                                !isDefaultContainer -> store.containerSlotLimit(container)
                                useSlotLayout && tab == null -> maxOf(TOTAL_SLOTS, maxItemSlot + 1)
                                useSlotLayout -> maxOf(6 * cols, maxItemSlot + 1)
                                tab == null -> maxOf(TOTAL_SLOTS, shown.size)
                                else -> maxOf(shown.size, 6 * cols)
                            }

                            val currentShown by rememberUpdatedState(shown)
                            val currentSlotMap by rememberUpdatedState(slotMap)
                            val currentVisibleSlotMap by rememberUpdatedState(visibleSlotMap)
                            val currentUseSlotLayout by rememberUpdatedState(useSlotLayout)
                            val currentCanReorder by rememberUpdatedState(canReorder)
                            val currentTab by rememberUpdatedState(tab)
                            val currentContainer by rememberUpdatedState(container)

                            fun indexAtPosition(pos: Offset): Int? {
                                val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    pos.x >= info.offset.x &&
                                        pos.x <= info.offset.x + info.size.width &&
                                        pos.y >= info.offset.y &&
                                        pos.y <= info.offset.y + info.size.height
                                }
                                return hit?.index
                            }

                            fun itemAtIndex(idx: Int): Item? =
                                if (currentUseSlotLayout) currentVisibleSlotMap[idx] else currentShown.getOrNull(idx)

                            fun itemAtPosition(pos: Offset): Item? =
                                indexAtPosition(pos)?.let { itemAtIndex(it) }

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(cols),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = { tapOffset ->
                                                val idx = indexAtPosition(tapOffset) ?: return@detectTapGestures
                                                val item = itemAtIndex(idx)
                                                val hiddenOccupant = item == null &&
                                                    currentUseSlotLayout && currentSlotMap[idx] != null
                                                if (item != null) {
                                                    Sounds.click()
                                                    detailId = item.id
                                                } else if (!hiddenOccupant) {
                                                    Sounds.click()
                                                    editor = EditorTarget(
                                                        item = null,
                                                        defaultCategory = currentTab,
                                                        defaultContainer = currentContainer,
                                                        defaultSlot = if (currentUseSlotLayout) idx else -1
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { startOffset ->
                                                if (!currentCanReorder) return@detectDragGesturesAfterLongPress
                                                val hitItem = itemAtPosition(startOffset)
                                                if (hitItem != null) {
                                                    draggingId = hitItem.id
                                                    dragPos = startOffset
                                                    Sounds.click()
                                                }
                                            },
                                            onDrag = { change, _ ->
                                                if (draggingId == null) return@detectDragGesturesAfterLongPress
                                                change.consume()
                                                dragPos = change.position
                                            },
                                            onDragEnd = {
                                                val currentId = draggingId
                                                if (currentId != null) {
                                                    val dropIdx = indexAtPosition(dragPos)
                                                    if (dropIdx != null) {
                                                        store.moveToSlot(currentId, dropIdx)
                                                    }
                                                    Sounds.pickup()
                                                }
                                                draggingId = null
                                            },
                                            onDragCancel = { draggingId = null }
                                        )
                                    }
                            ) {
                                items(
                                    count = slotCount,
                                    key = { index ->
                                        val item = if (useSlotLayout) visibleSlotMap[index] else shown.getOrNull(index)
                                        item?.id ?: "empty_$index"
                                    },
                                    contentType = { index ->
                                        val item = if (useSlotLayout) visibleSlotMap[index] else shown.getOrNull(index)
                                        if (item != null) "item" else "empty"
                                    }
                                ) { index ->
                                    val item = if (useSlotLayout) visibleSlotMap[index] else shown.getOrNull(index)
                                    val isDragging = item != null && item.id == draggingId
                                    McSlot(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .alpha(if (isDragging) 0.25f else 1f)
                                            .semantics {
                                                contentDescription = when {
                                                    item == null -> "Empty slot"
                                                    item.count > 1 -> "${item.name}, ${item.count}"
                                                    else -> item.name
                                                }
                                            },
                                        onClick = null
                                    ) {
                                        if (item != null) ItemIcon(item, store, slotSize)
                                    }
                                }
                            }
                            val draggedItem = draggingId?.let { id -> shown.firstOrNull { it.id == id } }
                            if (draggedItem != null) {
                                val floatSize = slotSize * 1.25f
                                val halfPx = with(LocalDensity.current) { (floatSize / 2).toPx() }
                                Box(
                                    Modifier
                                        .zIndex(10f)
                                        .offset {
                                            IntOffset(
                                                (dragPos.x - halfPx).roundToInt(),
                                                (dragPos.y - halfPx).roundToInt()
                                            )
                                        }
                                        .size(floatSize)
                                ) {
                                    ItemIcon(draggedItem, store, floatSize)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val undoItem = pendingUndo
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (undoItem != null) {
                                McText("Deleted ${undoItem.name}", Modifier.weight(1f), maxLines = 1)
                            } else {
                                McText(
                                    when {
                                        containerItems.isEmpty() -> "Tap a slot to add an item"
                                        q.isEmpty() -> "${containerItems.size} types · $totalItems items"
                                        else -> "${shown.size} of ${containerItems.size} types"
                                    },
                                    Modifier.weight(1f),
                                    maxLines = 1
                                )
                            }
                            if (undoItem != null) {
                                McButton(
                                    "Undo",
                                    {
                                        store.restore(undoItem)
                                        Sounds.pickup()
                                        pendingUndo = null
                                    },
                                    minHeight = 32.dp
                                )
                            } else {
                                McButton("Backup", { showBackup = true }, minHeight = 32.dp)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            McText(
                                "@IMMORTAL_MGS",
                                Modifier
                                    .clickable {
                                        Sounds.click()
                                        openLink(context, TELEGRAM_URL)
                                    }
                                    .padding(vertical = 2.dp)
                                    .semantics {
                                        contentDescription = "Open Telegram chat with @IMMORTAL_MGS"
                                    },
                                size = 12.dp,
                                color = Mc.ButtonHot,
                                maxLines = 1
                            )
                            McText(
                                "GitHub",
                                Modifier
                                    .clickable {
                                        Sounds.click()
                                        openLink(context, GITHUB_URL)
                                    }
                                    .padding(vertical = 2.dp)
                                    .semantics {
                                        contentDescription = "Open inventory project on GitHub"
                                    },
                                size = 12.dp,
                                color = Mc.ButtonHot,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(start = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    McTab("All (${containerItems.size})", tab == null) { selectedTab = null }
                    categories.forEach { c ->
                        McTab("$c (${counts[c] ?: 0})", tab == c) { selectedTab = c }
                    }
                }
            }
        }
    }

    if (showMusic) MusicDialog(onClose = { showMusic = false })
    if (showBackup) BackupDialog(store, onClose = { showBackup = false })
    if (showContainers) {
        ContainerDialog(
            store = store,
            current = container,
            onSelect = {
                selectedContainer = it
                selectedTab = null
            },
            onClose = { showContainers = false }
        )
    }

    detailItem?.let { item ->
        ItemDetailDialog(
            store = store,
            item = item,
            onEdit = {
                editor = EditorTarget(item, tab, container)
                detailId = null
            },
            onDelete = {
                deleteWithUndo(item)
                detailId = null
            },
            onClose = { detailId = null }
        )
    }

    editor?.let { target ->
        EditorDialog(
            store = store,
            target = target,
            categories = categories,
            onDelete = { deleteWithUndo(it) },
            onClose = { editor = null }
        )
    }
}
