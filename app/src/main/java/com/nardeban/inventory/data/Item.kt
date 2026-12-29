package com.nardeban.inventory.data

const val DEFAULT_CONTAINER = "Inventory"
const val DEFAULT_CONTAINER_SLOTS = 256

/** Container types and their hard slot limits. */
enum class ContainerType(
    val id: String,
    val label: String,
    val slotCount: Int,
    val iconName: String
) {
    CHEST("chest", "Chest", 27, "chest"),
    DOUBLE_CHEST("double_chest", "Double chest", 54, "double_chest"),
    BARREL("barrel", "Barrel", 27, "barrel"),
    ENDER_CHEST("ender_chest", "Ender chest", 27, "ender_chest"),
    SHULKER_BOX("shulker_box", "Shulker box", 27, "shulker_box");

    companion object {
        fun fromId(value: String?): ContainerType? {
            if (value == null) return null
            return entries.firstOrNull {
                it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
            }
        }

        fun fromName(value: String): ContainerType {
            val normalized = value.trim().lowercase().replace('-', '_').replace(' ', '_')
            return when (normalized) {
                "double_chest", "doublechest" -> DOUBLE_CHEST
                "barrel" -> BARREL
                "ender_chest", "enderchest", "ender" -> ENDER_CHEST
                "shulker_box", "shulkerbox", "shulker", "chunker" -> SHULKER_BOX
                else -> CHEST
            }
        }

        fun fromIconName(value: String): ContainerType? {
            val normalized = value.trim().lowercase().replace('-', '_').replace(' ', '_')
            return when (normalized) {
                "chest" -> CHEST
                "double_chest", "doublechest" -> DOUBLE_CHEST
                "barrel" -> BARREL
                "ender_chest", "enderchest", "ender" -> ENDER_CHEST
                "shulker_box", "shulkerbox", "shulker", "chunker" -> SHULKER_BOX
                else -> null
            }
        }
    }
}

enum class ContainerSortMode {
    MANUAL,
    TIME_MODIFIED,
    DEFAULT_LAYOUT
}

data class Item(
    val id: String,
    val name: String,
    val category: String,
    val count: Int,
    val imageFile: String? = null,
    val description: String = "",
    val container: String = DEFAULT_CONTAINER,
    val slot: Int = -1
)
