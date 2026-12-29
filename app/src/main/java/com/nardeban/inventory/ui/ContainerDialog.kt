package com.nardeban.inventory.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.ContainerSortMode
import com.nardeban.inventory.data.ContainerType
import com.nardeban.inventory.data.DEFAULT_CONTAINER
import com.nardeban.inventory.data.InventoryStore

private enum class ContainerPanelTab {
    CONTAINERS,
    ADD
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
    val listState = rememberLazyListState()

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
        McPanel(Modifier.fillMaxWidth().heightIn(max = 600.dp)) {
            Column(
                Modifier.fillMaxWidth(),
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
                            "Long-press a container and drag to reorder it.",
                            size = 14.dp
                        )
                        if (showSort) {
                            McButton(
                                "Time modified",
                                {
                                    store.sortContainers(ContainerSortMode.TIME_MODIFIED)
                                    showSort = false
                                },
                                Modifier.fillMaxWidth()
                            )
                            McButton(
                                "Default",
                                {
                                    store.sortContainers(ContainerSortMode.DEFAULT_LAYOUT)
                                    showSort = false
                                },
                                Modifier.fillMaxWidth()
                            )
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .pointerInput(Unit) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                                startOffset.y >= info.offset.y &&
                                                    startOffset.y <= info.offset.y + info.size.height
                                            }
                                            val name = hit?.key as? String
                                            if (name != null) {
                                                draggingContainer = name
                                                dragPos = startOffset
                                            }
                                        },
                                        onDrag = { change, _ ->
                                            if (draggingContainer == null) return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            dragPos = change.position
                                        },
                                        onDragEnd = {
                                            val from = draggingContainer
                                            val to = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                                dragPos.y >= info.offset.y &&
                                                    dragPos.y <= info.offset.y + info.size.height
                                            }?.key as? String
                                            if (from != null && to != null && from != to) {
                                                store.reorderContainers(from, to)
                                            }
                                            draggingContainer = null
                                        },
                                        onDragCancel = { draggingContainer = null }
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
                                        .alpha(if (draggingContainer == name) 0.35f else 1f),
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

                        McButton(
                            "Add container",
                            { tab = ContainerPanelTab.ADD },
                            Modifier.fillMaxWidth()
                        )
                        McButton("Done", onClose, Modifier.fillMaxWidth())
                    }

                    ContainerPanelTab.ADD -> {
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
                        McButton("Done", onClose, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
