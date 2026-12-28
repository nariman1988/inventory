package com.nardeban.inventory.data

data class Item(
    val id: String,
    val name: String,
    val category: String,
    val count: Int,
    val imageFile: String? = null,
    val description: String = ""
)
