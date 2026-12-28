package com.nardeban.inventory.data

const val DEFAULT_CONTAINER = "Inventory"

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
