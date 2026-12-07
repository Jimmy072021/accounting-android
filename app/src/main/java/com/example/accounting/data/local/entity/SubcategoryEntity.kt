package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 隸屬於主分類（[CategoryEntity]）底下的小分類，例如「餐飲」底下的早餐、午餐、晚餐、飲料/點心。
 */
@Entity(
    tableName = "subcategories",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["categoryId", "name"], unique = true),
        Index(value = ["categoryId", "sortOrder"])
    ]
)
data class SubcategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val categoryId: Long,
    val name: String,
    val sortOrder: Int = 0
)
