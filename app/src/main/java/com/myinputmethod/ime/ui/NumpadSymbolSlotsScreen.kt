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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.myinputmethod.ime.core.prefs.ImeSettings

private val PRESET_QUICK_SYMBOLS = listOf(
    "+", "-", "*", "/", "=", ":", "%", "@", "#", ",", ".", "_", "~",
    "(", ")", "[", "]", "¥", "$", "€", "°", "·", "—", "…"
)

/**
 * Fixed-capacity (16-slot) fill-in-the-blank visual editor for the scrollable numpad left symbol rail.
 * Tap any numbered slot to fill or replace its character via a clean popup picker/input dialog.
 */
@Composable
fun NumpadSymbolSlotsContent(
    slots: List<String>,
    onUpdateSlots: (List<String>) -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "数字键盘左侧滑动栏上限为 ${ImeSettings.MAX_NUMPAD_SLOTS} 个槽位。点击任意格子即可像填空一样设置或更换符号，留空的格子会自动跳过。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 4 x 4 grid of numbered slots
        for (row in 0 until 4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (col in 0 until 4) {
                    val idx = row * 4 + col
                    val value = slots.getOrNull(idx).orEmpty()
                    val isEmpty = value.isEmpty()

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isEmpty) Color(0xFFF3F5F7) else Color.White)
                            .border(
                                width = 1.dp,
                                color = if (isEmpty) Color(0xFFD5DCE3) else Color(0xFF1F5F5B).copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { editingSlotIndex = idx }
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                        Text(
                            text = if (isEmpty) "+ 空" else value,
                            fontSize = if (isEmpty) 13.sp else 22.sp,
                            fontWeight = if (isEmpty) FontWeight.Normal else FontWeight.SemiBold,
                            color = if (isEmpty) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF142E2C),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = onResetDefault,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("恢复默认 16 个常用符号（+ - * / = : % @ ...）")
        }
    }

    val activeIdx = editingSlotIndex
    if (activeIdx != null) {
        SlotInputDialog(
            slotNumber = activeIdx + 1,
            initialValue = slots.getOrNull(activeIdx).orEmpty(),
            onDismiss = { editingSlotIndex = null },
            onConfirm = { newVal ->
                val updated = slots.toMutableList()
                while (updated.size < ImeSettings.MAX_NUMPAD_SLOTS) updated.add("")
                updated[activeIdx] = newVal.trim().take(4)
                onUpdateSlots(updated)
                editingSlotIndex = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotInputDialog(
    slotNumber: Int,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(slotNumber, initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("填入第 #$slotNumber 格符号", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(4) },
                    label = { Text("输入任意符号（最多 4 个字符）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "或直接点选常用符号：",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PRESET_QUICK_SYMBOLS.forEach { sym ->
                        FilterChip(
                            selected = draft == sym,
                            onClick = { draft = sym },
                            label = { Text(sym, fontSize = 14.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(draft) }) {
                Text("确定")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onConfirm("") }) {
                    Text("清空此格", color = Color(0xFFDC2626))
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}
