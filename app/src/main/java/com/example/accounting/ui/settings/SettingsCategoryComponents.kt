package com.example.accounting.ui.settings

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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions
import com.example.accounting.widget.WidgetTheme

@Composable
internal fun CategoryRow(
    category: CategoryEntity,
    subcategories: List<SubcategoryEntity>,
    onManageSubcategories: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catColor = Color(category.colorHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(catColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = IconRegistry.resolve(category.iconKey),
                contentDescription = category.name,
                tint = catColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (category.isLivingAllowance) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "生活費專屬",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.sageDark
                        )
                    }
                } else if (category.isDefault) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "預設",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (subcategories.isNotEmpty()) {
                val preview = subcategories.take(4).joinToString("、") { it.name } +
                    if (subcategories.size > 4) " 等${subcategories.size}項" else ""
                Text(
                    text = preview,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ext.sageLight)
                .clickable(onClick = onManageSubcategories)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (subcategories.isEmpty()) "+小分類" else "小分類(${subcategories.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = ext.sageDark
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "編輯分類",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        if (!category.isDefault) {
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "刪除分類",
                    tint = ext.expense,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubcategoryManagerDialog(
    category: CategoryEntity,
    subcategories: List<SubcategoryEntity>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onDelete: (SubcategoryEntity) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catColor = Color(category.colorHex)
    var newName by remember(category.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("「${category.name}」小分類管理") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subcategories.isEmpty()) {
                    Text(
                        text = "尚未建立小分類，新增後即可在記帳與圖表分析中使用。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        subcategories.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(catColor.copy(alpha = 0.14f))
                                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sub.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "刪除${sub.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .clickable { onDelete(sub) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(16) },
                        label = { Text("新增小分類") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground
                        )
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onAdd(newName.trim())
                            newName = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("新增", color = Color.White)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成")
            }
        }
    )
}

@Composable
internal fun CategoryEditorDialog(
    type: CategoryType,
    initialCategory: CategoryEntity?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var name by remember(initialCategory?.id) { mutableStateOf(initialCategory?.name.orEmpty()) }
    var iconKey by remember(initialCategory?.id) {
        mutableStateOf(initialCategory?.iconKey ?: IconRegistry.categoryIconOptions.first().key)
    }
    var colorHex by remember(initialCategory?.id) {
        mutableLongStateOf(initialCategory?.colorHex ?: MorandiColorHexOptions.first())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialCategory == null) "新增${type.displayName}分類" else "編輯${type.displayName}分類"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分類名稱") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                Text("圖示", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconRegistry.categoryIconOptions.forEach { opt ->
                        val selected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(colorHex) else ext.contentCard)
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Text("代表色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MorandiColorHexOptions.forEach { hex ->
                        val selected = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (selected) Modifier.border(2.5.dp, ext.sageDark, CircleShape) else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, iconKey, colorHex) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("儲存", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
internal fun WidgetThemePickerCard(
    selectedTheme: WidgetTheme,
    onSelectTheme: (WidgetTheme) -> Unit,
) {
    val ext = AccountingTheme.extendedColors
    val primaryColor = Color(selectedTheme.primaryTextColor)
    val secondaryColor = Color(selectedTheme.secondaryTextColor)
    val mutedColor = Color(selectedTheme.mutedTextColor)
    val tileBgColor = if (selectedTheme.isLightSurface) {
        Color.White.copy(alpha = 0.50f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "主題配色",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = selectedTheme.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "點選柔和莫蘭迪色系，App 介面與桌面小工具會同步換色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 即時迷你預覽卡片（極簡留白 2×2 桌面小工具樣式）
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(204.dp)
                        .height(172.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(selectedTheme.previewStartColor),
                                    Color(selectedTheme.previewEndColor),
                                ),
                                start = Offset.Zero,
                                end = Offset(500f, 500f)
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = if (selectedTheme.isLightSurface) {
                                Color(0xFF5B6E58).copy(alpha = 0.20f)
                            } else {
                                Color.White.copy(alpha = 0.22f)
                            },
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 頂部：簡潔標題 + 右上柔和記帳鍵
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "本月支出",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryColor
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(selectedTheme.buttonPreviewBgColor))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "+ 記帳",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(selectedTheme.buttonTextColor)
                            )
                        }
                    }

                    // 中央留白大字
                    Text(
                        text = "NT$ 12,480",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // 底部單一毛玻璃資訊列
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(tileBgColor)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本日支出",
                                fontSize = 9.5.sp,
                                color = mutedColor,
                                maxLines = 1
                            )
                            Text(
                                text = "$320",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                maxLines = 1
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "可用結餘",
                                fontSize = 9.5.sp,
                                color = mutedColor,
                                maxLines = 1
                            )
                            Text(
                                text = "$17,520",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 8 款柔和莫蘭迪色票（2 列 × 4 欄）
            val themeRows = WidgetTheme.entries.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                themeRows.forEach { rowThemes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowThemes.forEach { theme ->
                            val isSelected = theme == selectedTheme
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent
                                    )
                                    .clickable { onSelectTheme(theme) }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color(theme.previewStartColor),
                                                    Color(theme.previewEndColor),
                                                )
                                            )
                                        )
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                ext.sageDark
                                            } else {
                                                Color.Black.copy(alpha = 0.08f)
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已選取",
                                            tint = Color(theme.primaryTextColor),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
