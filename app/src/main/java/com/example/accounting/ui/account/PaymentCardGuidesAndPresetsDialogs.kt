package com.example.accounting.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.local.CardType
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.remote.RewardExclusionRuleManager
import com.example.accounting.domain.calculator.CardRewardExclusionRules
import com.example.accounting.domain.calculator.CardRewardPreset
import com.example.accounting.domain.calculator.CardRewardPresetsCatalog
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

private enum class RewardGuideTab(val label: String) {
    BY_BANK("各銀行規則"),
    EXCLUDED("共通不回饋"),
    REWARDED("常見有回饋")
}

@Composable
fun RewardExclusionReferenceDialog(
    onDismiss: () -> Unit,
    initialBankFilter: String? = null,
    rulesUrl: String? = null,
    isSyncing: Boolean = false,
    lastSyncedAt: Long = 0L,
    onSyncNow: (() -> Unit)? = null,
    onUpdateUrl: ((String) -> Unit)? = null,
    onResetUrl: (() -> Unit)? = null
) {
    val ext = AccountingTheme.extendedColors
    val ruleSet by CardRewardExclusionRules.activeRuleSet.collectAsStateWithLifecycle()
    var showUrlEditor by remember { mutableStateOf(false) }
    var urlInput by remember(rulesUrl) { mutableStateOf(rulesUrl.orEmpty()) }
    var bankQuery by remember(initialBankFilter) { mutableStateOf(initialBankFilter.orEmpty()) }
    var selectedTab by remember(initialBankFilter, ruleSet.bankSpecificNotes.isNotEmpty()) {
        mutableStateOf(
            if (ruleSet.bankSpecificNotes.isNotEmpty()) RewardGuideTab.BY_BANK else RewardGuideTab.EXCLUDED
        )
    }

    val filteredBankRules = remember(ruleSet.bankSpecificNotes, bankQuery) {
        val q = bankQuery.trim()
        if (q.isEmpty()) {
            ruleSet.bankSpecificNotes
        } else {
            val matchedBankByCode = TaiwanBankCatalog.banks.firstOrNull {
                it.code.equals(q, ignoreCase = true) ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.aliases.any { alias -> alias.contains(q, ignoreCase = true) }
            }
            ruleSet.bankSpecificNotes.filter { rule ->
                rule.bank.contains(q, ignoreCase = true) ||
                    rule.bankCodes.any { it.contains(q, ignoreCase = true) } ||
                    rule.note.contains(q, ignoreCase = true) ||
                    rule.rewarded.any { it.contains(q, ignoreCase = true) } ||
                    rule.excluded.any { it.contains(q, ignoreCase = true) } ||
                    (matchedBankByCode != null && (
                        matchedBankByCode.code in rule.bankCodes ||
                            rule.bank.contains(matchedBankByCode.name, ignoreCase = true)
                        ))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("各銀行回饋與不回饋指南")
                Text(
                    text = ruleSet.updatedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 雲端 JSON 自動同步狀態與手動更新區
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (ruleSet.isFromRemote) ext.income.copy(alpha = 0.16f) else ext.sageLight
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (ruleSet.isFromRemote) "GitHub 雲端規則" else "內建離線規則",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (ruleSet.isFromRemote) ext.income else ext.sageDark
                                    )
                                }
                                Text(
                                    text = "v${ruleSet.schemaVersion} · ${ruleSet.groups.size} 排除類",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = buildString {
                                    append("規則版本：${ruleSet.updatedAt}")
                                    if (lastSyncedAt > 0L) {
                                        append(" · 同步 ${DateAndCurrencyUtils.formatFullDate(lastSyncedAt)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (onSyncNow != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "立即更新規則",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSyncing) "同步中" else "立即更新",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (onUpdateUrl != null && rulesUrl != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showUrlEditor = !showUrlEditor }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showUrlEditor) "收合 GitHub 規則來源網址" else "檢視／更換 GitHub 規則來源網址 ›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }

                        if (showUrlEditor) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it.take(300) },
                                label = { Text("GitHub Raw 或 Blob JSON 網址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ext.headerBackground
                                )
                            )
                            Text(
                                text = "支援 schemaVersion 1 與 2；貼入 GitHub 檔案連結會原樣保留 Commit SHA 或分支並轉為 Raw 網址。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            RuleUrlHashPinningNotice(urlInput = urlInput)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (onResetUrl != null) {
                                    TextButton(
                                        enabled = !isSyncing,
                                        onClick = { onResetUrl() }
                                    ) {
                                        Text("恢復預設")
                                    }
                                }
                                TextButton(
                                    enabled = !isSyncing && urlInput.isNotBlank(),
                                    onClick = { onUpdateUrl(urlInput) }
                                ) {
                                    Text("儲存並同步", color = ext.sageDark, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 分頁切換：各銀行規則 / 共通不回饋 / 常見有回饋
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.contentCard)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RewardGuideTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) ext.headerBackground else Color.Transparent)
                                .clickable { selectedTab = tab }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                when (selectedTab) {
                    RewardGuideTab.BY_BANK -> {
                        OutlinedTextField(
                            value = bankQuery,
                            onValueChange = { bankQuery = it.take(24) },
                            placeholder = { Text("搜尋銀行或代碼（例：822、中信、國泰）") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "搜尋銀行",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (bankQuery.isNotBlank()) {
                                {
                                    TextButton(onClick = { bankQuery = "" }) {
                                        Text("全部", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.headerBackground,
                                unfocusedBorderColor = ext.subtleDivider
                            )
                        )

                        if (filteredBankRules.isEmpty()) {
                            Text(
                                text = if (ruleSet.bankSpecificNotes.isEmpty()) {
                                    "目前規則檔尚未收錄個別銀行規則，請先參考「共通不回饋」分頁。"
                                } else {
                                    "找不到符合「$bankQuery」的銀行規則，請改查其他關鍵字或點選「全部」。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredBankRules.forEach { bankRule ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ext.contentCard)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = bankRule.bank,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (bankRule.bankCodes.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ext.sageLight)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = bankRule.bankCodes.take(3).joinToString("/"),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = ext.sageDark
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.rewarded.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ext.income.copy(alpha = 0.08f))
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "有回饋重點",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.income
                                            )
                                            bankRule.rewarded.forEach { line ->
                                                Text(
                                                    text = "• $line",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.excluded.isNotEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ext.expense.copy(alpha = 0.08f))
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "不回饋排除",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.expense
                                            )
                                            bankRule.excluded.forEach { line ->
                                                Text(
                                                    text = "• $line",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    if (bankRule.note.isNotBlank()) {
                                        Text(
                                            text = bankRule.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    RewardGuideTab.EXCLUDED -> {
                        if (ruleSet.bankNotes.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ext.sageLight)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "全行共通提醒",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                                ruleSet.bankNotes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        ruleSet.groups.forEach { group ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ext.contentCard)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = group.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ext.expense.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = group.badge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.expense
                                        )
                                    }
                                }
                                if (group.summary.isNotBlank()) {
                                    Text(
                                        text = group.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "自動偵測關鍵字：${group.examples}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.sageDark
                                )
                            }
                        }
                    }

                    RewardGuideTab.REWARDED -> {
                        if (ruleSet.rewardedGroups.isEmpty()) {
                            Text(
                                text = "目前規則檔未提供「常見有回饋」清單，一般餐廳、百貨、網購與非歐洲海外消費多數均計入回饋。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            ruleSet.rewardedGroups.forEach { group ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(ext.contentCard)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = group.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ext.income.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = group.badge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.income
                                            )
                                        }
                                    }
                                    if (group.summary.isNotBlank()) {
                                        Text(
                                            text = group.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "常見通路：${group.examples}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.income
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "※ 記帳刷卡命中「共通不回饋」關鍵字時會自動關閉該筆回饋（可隨時手動切換）；App 每 12 小時自動檢查 GitHub 最新規則，實際資格仍以各銀行官網公告為準。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("我知道了", color = Color.White)
            }
        }
    )
}

@Composable
fun CardPresetPickerDialog(
    initialBankFilter: String? = null,
    lockedCardType: CardType? = null,
    presetsUrl: String? = null,
    isSyncing: Boolean = false,
    lastSyncedAt: Long = 0L,
    onSyncNow: (() -> Unit)? = null,
    onUpdateUrl: ((String) -> Unit)? = null,
    onResetUrl: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onPresetSelected: (CardRewardPreset) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catalog by CardRewardPresetsCatalog.activeCatalog.collectAsStateWithLifecycle()
    var query by remember(initialBankFilter) { mutableStateOf(initialBankFilter.orEmpty()) }
    var filterCardType by remember(lockedCardType) { mutableStateOf(lockedCardType) }
    var showUrlEditor by remember { mutableStateOf(false) }
    var urlInput by remember(presetsUrl) { mutableStateOf(presetsUrl.orEmpty()) }

    val filteredPresets = remember(catalog.presets, query, filterCardType) {
        CardRewardPresetsCatalog.search(
            query = query,
            bankCodeFilter = null,
            cardTypeFilter = filterCardType
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("選擇台灣銀行卡片回饋範本")
                Text(
                    text = catalog.updatedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // GitHub card_presets.json 同步狀態列
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .border(1.dp, ext.subtleDivider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (catalog.isFromRemote) ext.income.copy(alpha = 0.16f) else ext.sageLight
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (catalog.isFromRemote) "GitHub 雲端卡片庫" else "內建全銀行卡片庫",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (catalog.isFromRemote) ext.income else ext.sageDark
                                    )
                                }
                                Text(
                                    text = "${catalog.presets.size} 張",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = buildString {
                                    append("版本：${catalog.updatedAt}")
                                    if (lastSyncedAt > 0L) {
                                        append(" · 同步 ${DateAndCurrencyUtils.formatFullDate(lastSyncedAt)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (onSyncNow != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "同步卡片庫",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSyncing) "同步中" else "立即更新",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (onUpdateUrl != null && presetsUrl != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showUrlEditor = !showUrlEditor }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = ext.sageDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showUrlEditor) "收合 card_presets.json 網址" else "檢視／更換 card_presets.json 網址 ›",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ext.sageDark
                            )
                        }
                        if (showUrlEditor) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it.take(300) },
                                label = { Text("GitHub card_presets.json 網址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ext.headerBackground)
                            )
                            RuleUrlHashPinningNotice(urlInput = urlInput)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (onResetUrl != null) {
                                    TextButton(enabled = !isSyncing, onClick = onResetUrl) {
                                        Text("恢復預設")
                                    }
                                }
                                TextButton(
                                    enabled = !isSyncing && urlInput.isNotBlank(),
                                    onClick = { onUpdateUrl(urlInput) }
                                ) {
                                    Text("儲存並同步", color = ext.sageDark, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 搜尋欄
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(24) },
                    placeholder = { Text("搜尋卡名、銀行或代碼（例：822、LINE Pay、CUBE）") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜尋卡片",
                            tint = ext.sageDark,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            TextButton(onClick = { query = "" }) {
                                Text("全部", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground,
                        unfocusedBorderColor = ext.subtleDivider
                    )
                )

                // 卡別篩選（編輯既有卡時自動鎖定同卡別，新增卡時可自由切換）
                if (lockedCardType == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val options = listOf(null to "全部", CardType.DEBIT to "簽帳金融卡", CardType.CREDIT to "信用卡")
                        options.forEach { option ->
                            val typeOpt = option.first
                            val label = option.second
                            val active = filterCardType == typeOpt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) ext.headerBackground else Color.Transparent)
                                    .clickable { filterCardType = typeOpt }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (filteredPresets.isEmpty()) {
                    Text(
                        text = "找不到符合「$query」的卡片範本，可點選「全部」瀏覽所有銀行卡片。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredPresets.forEach { preset ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ext.contentCard)
                                .clickable { onPresetSelected(preset) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (preset.bankCode.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ext.sageLight)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = preset.bankCode,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.sageDark
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ext.income.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = preset.formatBadge(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.income
                                    )
                                }
                            }

                            Text(
                                text = "${preset.bankName} · ${preset.cardType.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            preset.bonusHighlights.take(2).forEach { bonus ->
                                Text(
                                    text = "＋ $bonus",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.income
                                )
                            }
                            preset.exclusions.take(1).forEach { excl ->
                                Text(
                                    text = "－ 不回饋：$excl",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.expense
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉")
            }
        }
    )
}

@Composable
private fun RuleUrlHashPinningNotice(urlInput: String) {
    val trimmed = urlInput.trim()
    if (trimmed.isEmpty()) return
    val ext = AccountingTheme.extendedColors
    val hasSha256Pin = remember(trimmed) {
        RewardExclusionRuleManager.extractSha256PinFromUrl(trimmed) != null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (hasSha256Pin) ext.sageLight else ext.expense.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (hasSha256Pin) Icons.Rounded.VerifiedUser else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (hasSha256Pin) ext.sageDark else ext.expense,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(15.dp)
        )
        Text(
            text = if (hasSha256Pin) {
                "已指定 #sha256= 雜湊釘選，同步時將驗證檔案內容完整性。"
            } else {
                "未指定 #sha256= 雜湊釘選，建議使用包含 40 碼 Commit SHA 與 #sha256= 雜湊值的連結。"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (hasSha256Pin) ext.sageDark else ext.expense
        )
    }
}
