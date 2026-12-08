package com.example.accounting.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.AccountType
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.model.AccountWithBalance
import com.example.accounting.data.local.model.PaymentCardWithStats
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry

@Composable
internal fun AccountSelectorSection(
    title: String,
    accounts: List<AccountWithBalance>,
    selectedId: Long?,
    disabledId: Long? = null,
    onSelect: (Long) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            accounts.forEach { acc ->
                val isLocked = acc.account.isLocked
                val isSelected = !isLocked && acc.account.id == selectedId
                val isDisabled = isLocked || acc.account.id == disabledId
                val accColor = Color(acc.account.colorHex)

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> ext.sageLight
                                isLocked -> ext.contentCard.copy(alpha = 0.65f)
                                else -> ext.contentCard
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(14.dp))
                            } else if (isLocked) {
                                Modifier.border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(enabled = !isDisabled) { onSelect(acc.account.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isLocked -> ext.expense.copy(alpha = 0.14f)
                                    isDisabled -> accColor.copy(alpha = 0.08f)
                                    else -> accColor.copy(alpha = 0.18f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else IconRegistry.resolve(acc.account.iconKey),
                            contentDescription = if (isLocked) "${acc.account.name}（已鎖定）" else acc.account.name,
                            tint = when {
                                isLocked -> ext.expense.copy(alpha = 0.78f)
                                isDisabled -> accColor.copy(alpha = 0.35f)
                                else -> accColor
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = acc.account.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDisabled) 0.45f else 1f)
                            )
                            if (isLocked) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "已鎖定",
                                    tint = ext.expense.copy(alpha = 0.78f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                isLocked -> "已鎖定 · 不可動用"
                                acc.account.type == AccountType.CREDIT_CARD -> {
                                    val debt = (-acc.currentBalance).coerceAtLeast(0L)
                                    "待繳 ${DateAndCurrencyUtils.formatAmount(debt, showCurrency = false)}"
                                }
                                else -> DateAndCurrencyUtils.formatAmount(acc.currentBalance, showCurrency = false)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLocked) {
                                ext.expense.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDisabled) 0.38f else 1f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CardSelectorSection(
    cards: List<PaymentCardWithStats>,
    selectedCardId: Long?,
    lockedAccountIds: Set<Long>,
    onSelectCard: (PaymentCardWithStats) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "刷卡記帳（選填，累計刷卡額）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            cards.forEach { cardStats ->
                val card = cardStats.card
                val isLinkedAccountLocked = card.cardType == CardType.DEBIT && card.linkedAccountId in lockedAccountIds
                val isSelected = !isLinkedAccountLocked && card.id == selectedCardId
                val cardColor = Color(card.colorHex)

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> ext.sageLight
                                isLinkedAccountLocked -> ext.contentCard.copy(alpha = 0.65f)
                                else -> ext.contentCard
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, ext.headerBackground, RoundedCornerShape(14.dp))
                            } else if (isLinkedAccountLocked) {
                                Modifier.border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(enabled = !isLinkedAccountLocked) { onSelectCard(cardStats) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isLinkedAccountLocked) ext.expense.copy(alpha = 0.14f) else cardColor.copy(alpha = 0.18f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLinkedAccountLocked) Icons.Rounded.Lock else Icons.Rounded.CreditCard,
                            contentDescription = card.name,
                            tint = if (isLinkedAccountLocked) ext.expense.copy(alpha = 0.78f) else cardColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (card.lastFourDigits.isNotBlank()) {
                                "${card.name} (${card.lastFourDigits})"
                            } else {
                                card.name
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isLinkedAccountLocked) 0.45f else 1f)
                        )
                        Text(
                            text = when {
                                isLinkedAccountLocked -> "綁定帳戶已鎖定"
                                card.cardType == CardType.DEBIT -> "簽帳卡 → ${cardStats.linkedAccountName}"
                                else -> "信用卡 · 餘額度 ${DateAndCurrencyUtils.formatAmount(cardStats.remainingCreditLimit, false)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isLinkedAccountLocked -> ext.expense.copy(alpha = 0.75f)
                                cardStats.isOverCreditLimit -> ext.expense
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionCategoryAndSubcategorySection(
    selectedType: TransactionType,
    effectiveType: TransactionType,
    transferMode: TransferMode,
    activeCategories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    selectedCategoryEntity: CategoryEntity?,
    activeSubcategories: List<SubcategoryEntity>,
    selectedSubcategoryId: Long?,
    autoMatchedKeyword: String?,
    onSelectCategory: (CategoryEntity) -> Unit,
    onSelectSubcategory: (Long?) -> Unit,
    onRequestAddSubcategory: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Text(
        text = when {
            selectedType == TransactionType.TRANSFER && transferMode == TransferMode.TO_OTHER ->
                "支出分類（轉給他人將計入此支出分類）"
            selectedType == TransactionType.TRANSFER && transferMode == TransferMode.FROM_OTHER ->
                "收入分類（家人轉生活費已自動帶入「生活費」）"
            effectiveType == TransactionType.INCOME ->
                "收入分類（父母生活費請選「生活費」）"
            else ->
                "支出分類"
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        activeCategories.forEach { category ->
            val isSelected = category.id == selectedCategoryId
            val catColor = Color(category.colorHex)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) catColor else ext.contentCard)
                    .clickable { onSelectCategory(category) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = IconRegistry.resolve(category.iconKey),
                    contentDescription = category.name,
                    tint = if (isSelected) Color.White else catColor,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (selectedCategoryEntity != null) {
        val parentColor = Color(selectedCategoryEntity.colorHex)
        val matchedSubName = activeSubcategories
            .firstOrNull { it.id == selectedSubcategoryId }
            ?.name
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "「${selectedCategoryEntity.name}」小分類（可由備註自動辨識）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (autoMatchedKeyword != null && matchedSubName != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(parentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = parentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "自動：$matchedSubName",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = parentColor
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            activeSubcategories.forEach { sub ->
                val isSubSelected = sub.id == selectedSubcategoryId
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSubSelected) parentColor.copy(alpha = 0.22f) else ext.contentCard)
                        .then(
                            if (isSubSelected) {
                                Modifier.border(1.3.dp, parentColor, RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectSubcategory(if (isSubSelected) null else sub.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSubSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSubSelected) parentColor else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, ext.subtleDivider, RoundedCornerShape(12.dp))
                    .clickable(onClick = onRequestAddSubcategory)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "新增小分類",
                    tint = ext.sageDark,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "新增小分類",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.sageDark
                )
            }
        }
    }
}

internal enum class TransferMode(val label: String) {
    INTERNAL("帳戶互轉"),
    TO_OTHER("轉給他人"),
    FROM_OTHER("他人轉入")
}

internal fun buildExternalTransferNote(
    isOutgoing: Boolean,
    counterparty: String,
    userNote: String
): String {
    val target = counterparty.trim().ifBlank { "他人" }
    val prefix = if (isOutgoing) "轉給$target" else "${target}轉入"
    val trimmedNote = userNote.trim()
    return when {
        trimmedNote.isEmpty() -> prefix
        trimmedNote.startsWith(prefix) -> trimmedNote
        else -> "$prefix · $trimmedNote"
    }
}

internal fun findPreferredCashAccount(accounts: List<AccountWithBalance>): AccountWithBalance? {
    val unlocked = accounts.filter { !it.account.isLocked }
    return unlocked.firstOrNull { it.account.type == AccountType.CASH }
        ?: unlocked.firstOrNull { it.account.name.contains("現金") }
        ?: unlocked.firstOrNull()
}
