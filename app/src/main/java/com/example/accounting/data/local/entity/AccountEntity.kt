package com.example.accounting.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.accounting.data.local.AccountType

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: AccountType = AccountType.CASH,
    val bankCode: String? = null,
    val initialBalance: Long = 0L,
    val iconKey: String = "wallet",
    val colorHex: Long = 0xFF8A9A86,
    val isLocked: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)
