package com.example.accounting.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.example.accounting.data.local.entity.AccountEntity
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.PaymentCardEntity
import com.example.accounting.data.local.entity.RecurringExpenseEntity

data class RecurringExpenseWithDetails(
    @Embedded
    val recurring: RecurringExpenseEntity,
    @Relation(parentColumn = "accountId", entityColumn = "id")
    val account: AccountEntity?,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity?,
    @Relation(parentColumn = "cardId", entityColumn = "id")
    val card: PaymentCardEntity?
)
