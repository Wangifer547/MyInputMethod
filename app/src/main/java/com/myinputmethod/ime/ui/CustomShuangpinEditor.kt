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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myinputmethod.ime.core.engine.AuxCodeType
import com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes
import com.myinputmethod.ime.core.engine.ShuangpinScheme
import com.myinputmethod.ime.core.engine.ZeroInitialRule

private val QWERTY_ROWS = listOf(
    listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
    listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
    listOf("z", "x", "c", "v", "b", "n", "m")
)

private val ALL_SHUANGPIN_FINALS = listOf(
    "a", "o", "e", "i", "u", "v",
    "ai", "ei", "ui", "ao", "ou", "iu", "ie", "ue", "ve", "er",
    "an", "en", "in", "un", "vn",
    "ang", "eng", "ing", "ong", "iong",
    "ia", "ua", "uo", "iao", "uai", "ian", "uan", "van", "iang", "uang"
)

private val SPECIAL_INITIALS = listOf("zh", "ch", "sh")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomShuangpinEditorDialog(
    initialScheme: ShuangpinScheme,
    onDismiss: () -> Unit,
    onSave: (ShuangpinScheme) -> Unit
) {
    var initials by remember(initialScheme) { mutableStateOf(initialScheme.initials) }
    var finals by remember(initialScheme) { mutableStateOf(initialScheme.finals) }
    var zeroInitialRule by remember(initialScheme) { mutableStateOf(initialScheme.zeroInitialRule) }
    var auxCodeType by remember(initialScheme) { mutableStateOf(initialScheme.auxCodeType) }
    var editingKey by remember { mutableStateOf<String?>(null) }

    val previewHints = remember(initials, finals) {
        ShuangpinScheme.buildKeyHints(initials, finals)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("自定义双拼键位编辑器", fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            TextButton(onClick = onDismiss) { Text("取消") }
                        },
                        actions = {
                            Button(
                                onClick = {
                                    onSave(
                                        ShuangpinScheme(
                                            id = BuiltinShuangpinSchemes.CUSTOM_SCHEME_ID,
                                            name = "自定义双拼 (${auxCodeType.displayName})",
                                            shortName = "自定义双拼",
                                            description = "已自定义键位 · ${auxCodeType.displayName}",
                                            zeroInitialRule = zeroInitialRule,
                                            auxCodeType = auxCodeType,
                                            initials = initials,
                                            finals = finals,
                                            keyHints = previewHints
                                        )
                                    )
                                }
                            ) {
                                Text("保存并启用")
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 52.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Base template shortcuts
                    Text("从预设模板快速初始化", fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val templates = listOf(
                            BuiltinShuangpinSchemes.MOQI_ZIRANMA to "自然码模板",
                            BuiltinShuangpinSchemes.MOQI_XIAOHE to "小鹤模板",
                            BuiltinShuangpinSchemes.MICROSOFT to "微软模板",
                            BuiltinShuangpinSchemes.ABC to "智能ABC模板",
                            BuiltinShuangpinSchemes.ZIGUANG to "紫光模板"
                        )
                        templates.forEach { (tpl, label) ->
                            OutlinedButton(
                                onClick = {
                                    initials = tpl.initials
                                    finals = tpl.finals
                                    zeroInitialRule = tpl.zeroInitialRule
                                    if (tpl.auxCodeType != AuxCodeType.NONE) {
                                        auxCodeType = tpl.auxCodeType
                                    }
                                }
                            ) {
                                Text(label, fontSize = 12.sp)
                            }
                        }
                    }

                    // 2. Aux code mode
                    Text("叠加形辅规则", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuxCodeType.entries.forEach { type ->
                            FilterChip(
                                selected = auxCodeType == type,
                                onClick = { auxCodeType = type },
                                label = { Text(type.displayName) }
                            )
                        }
                    }

                    // 3. Zero-initial rule
                    Text("零声母规则（如 an / ang / a / e / o）", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = zeroInitialRule == ZeroInitialRule.DOUBLE_FIRST_VOWEL,
                            onClick = { zeroInitialRule = ZeroInitialRule.DOUBLE_FIRST_VOWEL },
                            label = { Text("双写首字母（自然码/小鹤）") }
                        )
                        FilterChip(
                            selected = zeroInitialRule == ZeroInitialRule.FIXED_O_PREFIX,
                            onClick = { zeroInitialRule = ZeroInitialRule.FIXED_O_PREFIX },
                            label = { Text("固定 O 开头（微软/搜狗）") }
                        )
                    }

                    // 4. Interactive 26-key QWERTY visual keyboard editor
                    Text(
                        "点击任意按键修改其对应的声母（zh/ch/sh）与韵母：",
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFE5EEEB))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QWERTY_ROWS.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                row.forEach { key ->
                                    val hint = previewHints[key].orEmpty()
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White)
                                            .border(
                                                width = 1.dp,
                                                color = if (initials.containsKey(key)) Color(0xFF1F5F5B) else Color(0xFFD0DDD8),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { editingKey = key }
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = hint,
                                                fontSize = 8.5.sp,
                                                color = Color(0xFF4D736F),
                                                maxLines = 1,
                                                textAlign = TextAlign.Center
                                            )
                                            Text(
                                                text = key.uppercase(),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF142E2C)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    // Per-key mapping picker dialog
    val activeKey = editingKey
    if (activeKey != null) {
        KeyMappingEditDialog(
            keyChar = activeKey,
            currentInitial = initials[activeKey],
            currentFinals = finals[activeKey].orEmpty(),
            onDismiss = { editingKey = null },
            onApply = { newInit, newFinals ->
                val updatedInitials = initials.toMutableMap()
                // Remove this initial from any other key to avoid duplicate conflicts
                if (newInit != null) {
                    updatedInitials.entries.removeAll { it.value == newInit }
                    updatedInitials[activeKey] = newInit
                } else {
                    updatedInitials.remove(activeKey)
                }

                val updatedFinals = finals.toMutableMap()
                if (newFinals.isEmpty()) {
                    updatedFinals.remove(activeKey)
                } else {
                    updatedFinals[activeKey] = newFinals
                }

                initials = updatedInitials
                finals = updatedFinals
                editingKey = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyMappingEditDialog(
    keyChar: String,
    currentInitial: String?,
    currentFinals: List<String>,
    onDismiss: () -> Unit,
    onApply: (String?, List<String>) -> Unit
) {
    var selectedInitial by remember(keyChar) { mutableStateOf(currentInitial) }
    var selectedFinals by remember(keyChar) { mutableStateOf(currentFinals.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑按键 ${keyChar.uppercase()} 的双拼映射", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("声母映射（仅 zh / ch / sh 需要指定键位）", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedInitial == null,
                        onClick = { selectedInitial = null },
                        label = { Text("无") }
                    )
                    SPECIAL_INITIALS.forEach { init ->
                        FilterChip(
                            selected = selectedInitial == init,
                            onClick = { selectedInitial = init },
                            label = { Text(init) }
                        )
                    }
                }

                Text("韵母映射（可多选）", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ALL_SHUANGPIN_FINALS.forEach { fin ->
                        val isSelected = fin in selectedFinals
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedFinals = if (isSelected) {
                                    selectedFinals - fin
                                } else {
                                    selectedFinals + fin
                                }
                            },
                            label = { Text(fin, fontSize = 12.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(selectedInitial, selectedFinals.toList()) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
