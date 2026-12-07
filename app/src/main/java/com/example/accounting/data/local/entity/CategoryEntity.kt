package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.accounting.data.local.CategoryType

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["type", "name"], unique = true),
        Index(value = ["type", "sortOrder"])
    ]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: CategoryType,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = false,
    val isLivingAllowance: Boolean = false,
    val sortOrder: Int = 0
)
