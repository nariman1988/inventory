package com.nardeban.inventory.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.ContainerSortMode
import com.nardeban.inventory.data.ContainerType
import com.nardeban.inventory.data.DEFAULT_CONTAINER
import com.nardeban.inventory.data.InventoryStore
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class ContainerPanelTab {
    CONTAINERS,
    ADD
}

private data class ContainerRowBounds(
    val index: Int,
    val top: Int,
    val height: Int
)

private data class ContainerDropTarget(
    /** The container's final index after the dragged row is removed. */
    val index: Int,
    /** Vertical position of the insertion indicator, in list-local pixels. */
    val y: Float
)

/**
 * Calculates an insertion gap from the visible rows. The gap is converted to a final index
 * after removing the dragged row, which makes drops before, between, and after rows consistent.
 */
private fun calculateContainerDropTarget(
    containerCount: Int,
    draggingIndex: Int,
    rows: List<ContainerRowBounds>,
    pointerY: Float,
    viewportHeight: Int,
    minimumTargetIndex: Int = 0
): ContainerDropTarget? {
    if (
        containerCount <= 0 ||
        draggingIndex !in 0 until containerCount ||
        rows.isEmpty() ||
        minimumTargetIndex !in 0 until containerCount
    ) return null
    val sortedRows = rows.sortedBy { it.top }
    val first = sortedRows.first()
    val last = sortedRows.last()
    val gap: Int
    val proposedMarkerY: Float

    when {
        // Dragging outside the list explicitly selects the corresponding end.
        pointerY < 0f -> {
            gap = 0
            proposedMarkerY = first.top.toFloat()
        }
        viewportHeight > 0 && pointerY > viewportHeight.toFloat() -> {
            gap = containerCount
            proposedMarkerY = (last.top + last.height).toFloat()
        }
        pointerY < first.top -> {
            gap = first.index
            proposedMarkerY = first.top.toFloat()
        }
        pointerY > last.top + last.height -> {
            gap = if (last.index == containerCount - 1) containerCount else last.index + 1
            proposedMarkerY = (last.top + last.height).toFloat()
        }
        else -> {
            // Use row midpoints so both halves of a row and the gaps between rows are droppable.
            val nextRow = sortedRows.firstOrNull { pointerY < it.top + it.height / 2f }
            if (nextRow != null) {
                gap = nextRow.index
                proposedMarkerY = nextRow.top.toFloat()
            } else {
                gap = if (last.index == containerCount - 1) containerCount else last.index + 1
                proposedMarkerY = (last.top + last.height).toFloat()
            }
        }
    }

    val rawTargetIndex = if (gap > draggingIndex) gap - 1 else gap
    val targetIndex = rawTargetIndex.coerceIn(minimumTargetIndex, containerCount - 1)
    val markerY = when {
        // If the drop would not change the order, show the original row rather than a misleading gap.
        targetIndex == draggingIndex ->
            sortedRows.firstOrNull { it.index == draggingIndex }?.top?.toFloat() ?: proposedMarkerY
        // If a fixed first row prevented the requested drop, show the actual permitted target.
        targetIndex != rawTargetIndex ->
            sortedRows.firstOrNull { it.index == targetIndex }?.top?.toFloat()
                ?: sortedRows.firstOrNull { it.index == 0 }?.let { (it.top + it.height).toFloat() }
                ?: proposedMarkerY
        else -> proposedMarkerY
    }
    return ContainerDropTarget(targetIndex, markerY)
}

/** A non-interactive floating copy of the container being dragged. */
@Composable
private fun ContainerDragPreview(store: InventoryStore, name: String) {
    val isDefault = name.equals(DEFAULT_CONTAINER, ignoreCase = true)
    val icon = if (isDefault) null else store.containerEffectiveIcon(name)
    val bitmap = rememberItemBitmap(store, icon)
    val count = store.items.count { it.container.equals(name, ignoreCase = true) }
    McPanel(Modifier.width(240.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            McText(
                "${store.containerTypeLabel(name)} ($count)",
                Modifier.weight(1f),
                maxLines = 1
            )
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "${store.containerTypeLabel(name)} icon",
                    modifier = Modifier.size(32.dp),
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}

/** Switch between containers, add typed containers, choose icons, sort, or delete custom containers. */
@Composable
fun ContainerDialog(
    store: InventoryStore,
    current: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    var tab by remember { mutableStateOf(ContainerPanelTab.CONTAINERS) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var iconTarget by remember { mutableStateOf<String?>(null) }
    var addingType by remember { mutableStateOf<ContainerType?>(null) }
    var showSort by remember { mutableStateOf(false) }
    var draggingContainer by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var dropTarget by remember { mutableStateOf<ContainerDropTarget?>(null) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var dragEdge by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()

    fun updateDropTarget(position: Offset) {
        val name = draggingContainer ?: return
        if (name.equals(DEFAULT_CONTAINER, ignoreCase = true)) {
            dropTarget = null
            return
        }
        val snapshot = store.containers.toList()
        val draggingIndex = snapshot.indexOfFirst { it.equals(name, ignoreCase = true) }
        if (draggingIndex < 0) {
            dropTarget = null
            return
        }
        val layout = listState.layoutInfo
        val rows = layout.visibleItemsInfo.map {
            ContainerRowBounds(it.index, it.offset, it.size)
        }
        val viewportHeight = layout.viewportSize.height
        // Keep the pointer in the viewport while edge auto-scrolling reveals more rows.
        val pointerY = if (viewportHeight > 0) {
            position.y.coerceIn(0f, viewportHeight.toFloat())
        } else {
            position.y
        }
        dropTarget = calculateContainerDropTarget(
            containerCount = snapshot.size,
            draggingIndex = draggingIndex,
            rows = rows,
            pointerY = pointerY,
            viewportHeight = viewportHeight,
            // Inventory always occupies index 0 and cannot be a drop destination.
            minimumTargetIndex = 1
        )
    }

    fun updateDragEdge(position: Offset) {
        val viewportHeight = listState.layoutInfo.viewportSize.height
        dragEdge = when {
            viewportHeight <= 0 -> 0
            position.y < viewportHeight.toFloat() * 0.15f -> -1
            position.y > viewportHeight.toFloat() * 0.85f -> 1
            else -> 0
        }
    }

    LaunchedEffect(draggingContainer, dragEdge) {
        val name = draggingContainer ?: return@LaunchedEffect
        if (dragEdge == 0) return@LaunchedEffect
        while (draggingContainer == name && dragEdge != 0) {
            val lastIndex = store.containers.lastIndex
            if (lastIndex >= 0) {
                val direction = if (dragEdge < 0) -1 else 1
                val nextIndex = (listState.firstVisibleItemIndex + direction).coerceIn(0, lastIndex)
                if (nextIndex != listState.firstVisibleItemIndex) {
                    listState.scrollToItem(nextIndex)
                }
            }
            delay(80)
            updateDropTarget(dragPos)
        }
    }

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
        McPanel(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    McTab(
                        "Containers",
                        tab == ContainerPanelTab.CONTAINERS,
                        { tab = ContainerPanelTab.CONTAINERS; showSort = false }
                    )
                    McTab(
                        "Add container",
                        tab == ContainerPanelTab.ADD,
                        { tab = ContainerPanelTab.ADD; showSort = false }
                    )
                }

                when (tab) {
                    ContainerPanelTab.CONTAINERS -> {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            McText("Containers", Modifier.weight(1f))
                            McButton(
                                "Sort",
                                { showSort = !showSort },
                                minHeight = 32.dp
                            )
                        }
                        McText(
                            "Inventory stays first. Long-press and drag other containers; drop between rows or at either end; drag to an edge to scroll.",
                            size = 14.dp
                        )
                        if (showSort) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                McButton(
                                    "Time modified",
                                    {
                                        store.sortContainers(ContainerSortMode.TIME_MODIFIED)
                                        showSort = false
                                    },
                                    Modifier.weight(1f)
                                )
                                McButton(
                                    "Default",
                                    {
                                        store.sortContainers(ContainerSortMode.DEFAULT_LAYOUT)
                                        showSort = false
                                    },
                                    Modifier.weight(1f)
                                )
                            }
                        }

                        Box(
                            Modifier.weight(1f).fillMaxWidth()
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { startOffset ->
                                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                                    startOffset.y >= info.offset &&
                                                        startOffset.y <= info.offset + info.size
                                                }
                                                val name = hit?.key as? String
                                                if (name != null && !name.equals(DEFAULT_CONTAINER, ignoreCase = true)) {
                                                    draggingContainer = name
                                                    dragPos = startOffset
                                                    updateDropTarget(startOffset)
                                                    updateDragEdge(startOffset)
                                                } else {
                                                    draggingContainer = null
                                                    dropTarget = null
                                                    dragEdge = 0
                                                }
                                            },
                                            onDrag = { change, _ ->
                                                if (draggingContainer == null) return@detectDragGesturesAfterLongPress
                                                change.consume()
                                                dragPos = change.position
                                                updateDropTarget(change.position)
                                                updateDragEdge(change.position)
                                            },
                                            onDragEnd = {
                                                updateDropTarget(dragPos)
                                                val from = draggingContainer
                                                val target = dropTarget
                                                if (from != null && target != null) {
                                                    store.moveContainerToIndex(from, target.index)
                                                }
                                                draggingContainer = null
                                                dropTarget = null
                                                dragPos = Offset.Zero
                                                dragEdge = 0
                                            },
                                            onDragCancel = {
                                                draggingContainer = null
                                                dropTarget = null
                                                dragPos = Offset.Zero
                                                dragEdge = 0
                                            }
                                        )
                                    },
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(store.containers, key = { it }) { name ->
                                    val count = store.items.count { it.container.equals(name, ignoreCase = true) }
                                    val isDefault = name.equals(DEFAULT_CONTAINER, ignoreCase = true)
                                    val selected = name == current
                                    val typeLabel = store.containerTypeLabel(name)
                                    val effectiveIcon = if (isDefault) null else store.containerEffectiveIcon(name)
                                    val iconBitmap = rememberItemBitmap(store, effectiveIcon)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .alpha(if (draggingContainer == name) 0.25f else 1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        McButton(
                                            text = "$typeLabel ($count)",
                                            onClick = { onSelect(name); onClose() },
                                            modifier = Modifier.weight(1f),
                                            highlighted = selected,
                                            icon = iconBitmap,
                                            iconDescription = "$typeLabel icon",
                                            showTextWithIcon = true
                                        )
                                        if (!isDefault) {
                                            McButton(
                                                text = "Icon",
                                                onClick = { iconTarget = name },
                                                modifier = Modifier.width(64.dp)
                                            )
                                            val confirming = confirmDelete == name
                                            McButton(
                                                if (confirming) "Sure?" else "X",
                                                {
                                                    if (confirming) {
                                                        store.deleteContainer(name)
                                                        if (current.equals(name, ignoreCase = true)) {
                                                            onSelect(DEFAULT_CONTAINER)
                                                        }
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
                            }

                            // A bright insertion line previews the exact gap where the row will land.
                            val target = dropTarget
                            if (target != null && draggingContainer != null) {
                                Box(
                                    Modifier
                                        .zIndex(9f)
                                        .fillMaxWidth()
                                        .offset { IntOffset(0, target.y.roundToInt()) }
                                        .height(4.dp)
                                        .background(Mc.ButtonHot)
                                )
                            }

                            // The floating card follows the finger without intercepting the drag.
                            draggingContainer?.let { name ->
                                Box(
                                    Modifier
                                        .zIndex(10f)
                                        .onSizeChanged { previewSize = it }
                                        .offset {
                                            IntOffset(
                                                (dragPos.x - previewSize.width / 2f).roundToInt(),
                                                (dragPos.y - previewSize.height / 2f).roundToInt()
                                            )
                                        }
                                ) {
                                    ContainerDragPreview(store, name)
                                }
                            }
                        }

                        McButton(
                            "Add container",
                            { tab = ContainerPanelTab.ADD },
                            Modifier.fillMaxWidth()
                        )
                        McButton("Done", onClose, Modifier.fillMaxWidth())
                    }

                    ContainerPanelTab.ADD -> {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            McText("Add container")
                            McText(
                                "Choose a type. A name is generated automatically and the icon is optional.",
                                size = 14.dp
                            )
                            val addTypes = listOf(
                                ContainerType.CHEST,
                                ContainerType.BARREL,
                                ContainerType.DOUBLE_CHEST,
                                ContainerType.SHULKER_BOX,
                                ContainerType.ENDER_CHEST
                            )
                            addTypes.forEach { type ->
                                McButton(
                                    "Add ${type.label}",
                                    { addingType = type },
                                    Modifier.fillMaxWidth()
                                )
                            }
                            McButton(
                                "Back to containers",
                                { tab = ContainerPanelTab.CONTAINERS },
                                Modifier.fillMaxWidth()
                            )
                        }
                        McButton("Done", onClose, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
