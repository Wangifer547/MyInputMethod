package com.myinputmethod.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myinputmethod.ime.ime.model.ToolbarAction

/**
 * Interactive 4-slot customizer for the top Keyboard Toolbar (between fixed Menu `☰` and Hide `⌄`).
 */
@Composable
fun ToolbarCustomizerPage(
    selectedActions: List<ToolbarAction>,
    onUpdateActionIds: (List<String>) -> Unit,
    onResetDefault: () -> Unit
) {
    var editingSlot by remember { mutableStateOf<Int?>(null) }
    val slots = remember(selectedActions) {
        List(ToolbarAction.MAX_TOOLBAR_SLOTS) { idx ->
            selectedActions.getOrNull(idx) ?: ToolbarAction.findById(ToolbarAction.DEFAULT_TOOLBAR_IDS[idx])!!
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(UiLayoutSpec.ListContentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "顶部工具栏最左侧固定为「☰ 菜单」，最右侧固定为「⌄ 收起」；中间 4 个常用快捷位可点击自由替换，实时生效。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Live toolbar preview bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("工具栏实时预览（点击中间 4 个槽位修改）", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFEAF1EE))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Fixed menu button preview
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1F5F5B))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("☰", color = Color.White, fontSize = 14.sp)
                    }

                    slots.forEachIndexed { idx, action ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, Color(0xFF1F5F5B).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .clickable { editingSlot = idx }
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${action.icon} ${action.shortLabel}",
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                color = Color(0xFF142E2C)
                            )
                        }
                    }

                    // Fixed hide button preview
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFD2E3DD))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⌄", color = Color(0xFF142E2C), fontSize = 15.sp)
                    }
                }
            }
        }

        // Slot list cards
        slots.forEachIndexed { idx, action ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingSlot = idx },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "槽位 #${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    Text(
                        text = "${action.icon}  ${action.label}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "更换",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onResetDefault,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("恢复默认工具栏（语音 / Emoji / 换肤 / 方案）")
        }
    }

    val activeSlot = editingSlot
    if (activeSlot != null) {
        ToolbarActionPickerDialog(
            slotNumber = activeSlot + 1,
            current = slots[activeSlot],
            onDismiss = { editingSlot = null },
            onPick = { picked ->
                val updated = slots.map { it.id }.toMutableList()
                // If picked action already occupies another slot, swap cleanly!
                val existingIdx = updated.indexOf(picked.id)
                if (existingIdx >= 0 && existingIdx != activeSlot) {
                    updated[existingIdx] = updated[activeSlot]
                }
                updated[activeSlot] = picked.id
                onUpdateActionIds(updated)
                editingSlot = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolbarActionPickerDialog(
    slotNumber: Int,
    current: ToolbarAction,
    onDismiss: () -> Unit,
    onPick: (ToolbarAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("为工具栏槽位 #$slotNumber 选择功能", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolbarAction.entries.forEach { action ->
                        FilterChip(
                            selected = action == current,
                            onClick = { onPick(action) },
                            label = {
                                Text(
                                    text = if (action.isImplemented) {
                                        "${action.icon} ${action.label}"
                                    } else {
                                        "${action.icon} ${action.label}(规划)"
                                    },
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
