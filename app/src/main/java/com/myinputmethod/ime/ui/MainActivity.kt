package com.myinputmethod.ime.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes
import com.myinputmethod.ime.core.prefs.ImePreferences
import com.myinputmethod.ime.core.prefs.ImeSettings
import com.myinputmethod.ime.core.theme.PresetThemes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = ImePreferences(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1F5F5B),
                    secondary = Color(0xFF3B82F6),
                    background = Color(0xFFF4F7F6)
                )
            ) {
                MainScreen(preferences = prefs)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(preferences: ImePreferences) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by preferences.settingsFlow.collectAsState(initial = ImeSettings())

    var imeEnabled by remember { mutableStateOf(isImeEnabled(context)) }
    var imeSelected by remember { mutableStateOf(isImeSelected(context)) }
    var showCustomEditor by remember { mutableStateOf(false) }
    var showDictManager by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                imeEnabled = isImeEnabled(context)
                imeSelected = isImeSelected(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var normalText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("") }
    var numberText by remember { mutableStateOf("") }

    val customScheme = remember(settings.customSchemeJson) { settings.customSchemeOrDefault() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("墨韵双拼 · Phase 2", fontWeight = FontWeight.Bold)
                        Text(
                            "12万词库 + 墨奇自然码词内形辅 + 自定义双拼",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // 1. Enable & switch guide
            item {
                SectionCard(title = "1. 启用与切换输入法") {
                    Text(
                        text = buildString {
                            append("系统启用状态：")
                            append(if (imeEnabled) "已启用" else "未启用")
                            append("  |  当前默认：")
                            append(if (imeSelected) "已设为默认" else "未选中")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (imeEnabled && imeSelected) Color(0xFF1F5F5B) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("打开输入法设置")
                        }
                        OutlinedButton(
                            onClick = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showInputMethodPicker()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("切换默认键盘")
                        }
                    }
                }
            }

            // 2. Built-in sandbox
            item {
                SectionCard(title = "2. 全词库 & 墨奇自然码形辅测试区") {
                    Text(
                        text = "试着连续整句打字，或测试词内单形辅：xyfu / xypfu / xypfui / xyfui（形辅），单字精确形辅 xypk（形）/ fuif（辅）。长按候选词可移除/降权。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = normalText,
                        onValueChange = { normalText = it },
                        label = { Text("普通文本输入框（整句双拼 + 词内形辅）") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = { passwordText = it },
                        label = { Text("密码框（自动切英文 & 切回恢复中文）") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = numberText,
                        onValueChange = { numberText = it },
                        label = { Text("数字框（自动弹数字键盘）") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        )
                    )
                }
            }

            // 3. Shuangpin scheme picker + visual custom editor
            item {
                SectionCard(title = "3. 双拼方案与自定义键位") {
                    val allSchemes = BuiltinShuangpinSchemes.ALL_BUILTIN + customScheme
                    allSchemes.forEach { scheme ->
                        val selected = settings.schemeId == scheme.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { scope.launch { preferences.setSchemeId(scheme.id) } }
                                .padding(vertical = 5.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { scope.launch { preferences.setSchemeId(scheme.id) } }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(scheme.name, fontWeight = FontWeight.Medium)
                                Text(
                                    scheme.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showCustomEditor = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("编辑自定义双拼方案（可视化 26 键映射）")
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { showDictManager = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("词库扩展与分类词库按需下载 / 导入")
                    }

                    Spacer(Modifier.height(6.dp))
                    ToggleRow(
                        title = "键面显示双拼韵母提示",
                        subtitle = "新手熟悉自然码/小鹤或自定义键位时推荐开启",
                        checked = settings.showShuangpinHints,
                        onCheckedChange = { scope.launch { preferences.setShowShuangpinHints(it) } }
                    )
                    ToggleRow(
                        title = "候选单字显示形辅反查提示",
                        subtitle = "如候选字「形」旁显示 pk，边打边记辅助码",
                        checked = settings.showAuxHints,
                        onCheckedChange = { scope.launch { preferences.setShowAuxHints(it) } }
                    )
                }
            }

            // 4. Skin & ergonomics
            item {
                SectionCard(title = "4. 键盘皮肤与手感调节") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetThemes.ALL.forEach { preset ->
                            val isSelected = settings.themeId == preset.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFFD5DCE6),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        scope.launch {
                                            preferences.setFollowSystemDark(false)
                                            preferences.setThemeId(preset.id)
                                        }
                                    }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.backgroundColor))
                                        .border(3.dp, Color(preset.accentKeyColor), CircleShape)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ToggleRow(
                        title = "深浅色自动跟随系统",
                        subtitle = "开启后根据系统夜间模式自动切换明暗皮肤",
                        checked = settings.followSystemDark,
                        onCheckedChange = { scope.launch { preferences.setFollowSystemDark(it) } }
                    )
                    ToggleRow(
                        title = "按键震动反馈",
                        subtitle = "在红米 K80 X 轴线性马达上提供清脆点击感",
                        checked = settings.hapticFeedback,
                        onCheckedChange = { scope.launch { preferences.setHapticFeedback(it) } }
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(
                        "键盘高度缩放：${(settings.keyboardHeightScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.keyboardHeightScale,
                        onValueChange = { scope.launch { preferences.setKeyboardHeightScale(it) } },
                        valueRange = 0.85f..1.25f
                    )

                    Text(
                        "全面屏手势底部额外抬高：${settings.bottomPaddingExtraDp} dp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.bottomPaddingExtraDp.toFloat(),
                        onValueChange = { scope.launch { preferences.setBottomPaddingExtraDp(it.roundToInt()) } },
                        valueRange = 0f..32f
                    )

                    Spacer(Modifier.height(10.dp))
                    var numpadSymbolsDraft by remember(settings.numpadCustomSymbols) {
                        mutableStateOf(settings.numpadCustomSymbols)
                    }
                    Text(
                        "数字键盘左侧自定义符号栏（空格分隔，上下可滑动）",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = numpadSymbolsDraft,
                        onValueChange = { numpadSymbolsDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("默认：+ - * / = : % @ # , _ ~ ( ) ¥ $") }
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { scope.launch { preferences.setNumpadCustomSymbols(numpadSymbolsDraft) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存符号栏")
                        }
                        OutlinedButton(
                            onClick = {
                                numpadSymbolsDraft = ImeSettings.DEFAULT_NUMPAD_SYMBOLS
                                scope.launch { preferences.setNumpadCustomSymbols(ImeSettings.DEFAULT_NUMPAD_SYMBOLS) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("恢复默认")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCustomEditor) {
        CustomShuangpinEditorDialog(
            initialScheme = customScheme,
            onDismiss = { showCustomEditor = false },
            onSave = { updated ->
                scope.launch {
                    preferences.saveCustomScheme(updated, activate = true)
                    showCustomEditor = false
                }
            }
        )
    }

    if (showDictManager) {
        DictManagerDialog(
            preferences = preferences,
            onDismiss = { showDictManager = false }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun isImeEnabled(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    return imm.enabledInputMethodList.any { it.packageName == context.packageName }
}

private fun isImeSelected(context: Context): Boolean {
    val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    return current?.startsWith("${context.packageName}/") == true
}
