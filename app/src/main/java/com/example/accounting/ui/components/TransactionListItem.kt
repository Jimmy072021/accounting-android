package com.example.accounting.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry

@Composable
fun TransactionListItem(
    item: TransactionWithDetails,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    perspectiveAccountId: Long? = null
) {
    val ext = AccountingTheme.extendedColors
    val tx = item.transaction

    val iconKey = when (tx.type) {
        TransactionType.TRANSFER -> "transfer"
        else -> item.category?.iconKey ?: "more_horiz"
    }
    val badgeColor = when (tx.type) {
        TransactionType.TRANSFER -> ext.transfer
        else -> item.category?.colorHex?.let { Color(it) } ?: ext.headerBackground
    }

    val title = when (tx.type) {
        TransactionType.TRANSFER -> {
            val fromName = item.account.name
            val toName = item.toAccount?.name ?: "未知帳戶"
            "轉帳：$fromName → $toName"
        }
        else -> {
            val categoryName = item.category?.name ?: "未分類"
            val subcategoryName = item.subcategory?.name
            if (!subcategoryName.isNullOrBlank()) "$categoryName · $subcategoryName" else categoryName
        }
    }

    val subtitleParts = buildList {
        if (tx.type != TransactionType.TRANSFER) {
            add(item.account.name)
            val cardName = item.card?.name
            if (!cardName.isNullOrBlank() && cardName != item.account.name) {
                add(cardName)
            }
        }
        if (perspectiveAccountId != null) {
            add(DateAndCurrencyUtils.formatFullDate(tx.timestamp))
        }
        if (tx.note.isNotBlank()) {
            add(tx.note)
        }
    }
    val subtitle = subtitleParts.joinToString(" · ")

    val (amountText, amountColor) = when (tx.type) {
        TransactionType.INCOME ->
            "+${DateAndCurrencyUtils.formatAmount(tx.amount, showCurrency = false)}" to ext.income
        TransactionType.EXPENSE -> {
            val formatted = DateAndCurrencyUtils.formatAmount(tx.amount, showCurrency = false)
            if (tx.amount == 0L && tx.discountAmount > 0L) {
                "0" to ext.sageDark
            } else {
                "-$formatted" to ext.expense
            }
        }
        TransactionType.TRANSFER -> when {
            perspectiveAccountId != null && tx.toAccountId == perspectiveAccountId ->
                "+${DateAndCurrencyUtils.formatAmount(tx.amount, showCurrency = false)}" to ext.transfer
            perspectiveAccountId != null && tx.accountId == perspectiveAccountId ->
                "-${DateAndCurrencyUtils.formatAmount(tx.amount, showCurrency = false)}" to ext.transfer
            else ->
                DateAndCurrencyUtils.formatAmount(tx.amount, showCurrency = false) to ext.transfer
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = IconRegistry.resolve(iconKey),
                contentDescription = title,
                tint = badgeColor,
                modifier = Modifier.size(21.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = amountColor
            )
            if (tx.type == TransactionType.EXPENSE && tx.discountAmount > 0L) {
                val label = tx.discountLabel.ifBlank { "折抵" }
                Text(
                    text = "$label -${DateAndCurrencyUtils.formatAmount(tx.discountAmount, showCurrency = false)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.sageDark
                )
            }
            if (tx.type == TransactionType.TRANSFER) {
                Text(
                    text = "不計入收支",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (tx.type == TransactionType.EXPENSE && tx.cardId != null && !tx.isRewardEligible) {
                Text(
                    text = "不計回饋",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
