package com.myinputmethod.ime.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myinputmethod.ime.BuildConfig
import com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes
import com.myinputmethod.ime.core.prefs.ImePreferences
import com.myinputmethod.ime.core.prefs.ImeSettings
import com.myinputmethod.ime.core.theme.PresetThemes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SettingsRoute(val title: String) {
    HOME("墨韵输入法"),
    INPUT("输入设置"),
    SHUANGPIN_SCHEMES("双拼方案"),
    KEYBOARD("键盘设置"),
    NUMPAD_SLOTS("数字键盘符号栏"),
    APPEARANCE("外观与皮肤"),
    VOICE("语音设置"),
    TEST_SANDBOX("打字测试沙盒"),
    ABOUT("关于与路线图")
}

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
                    background = Color(0xFFF3F6F5),
                    surface = Color(0xFFF3F6F5)
                )
            ) {
                SettingsApp(preferences = prefs)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsApp(preferences: ImePreferences) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by preferences.settingsFlow.collectAsState(initial = ImeSettings())

    val backStack = remember { mutableStateListOf(SettingsRoute.HOME) }
    val currentRoute = backStack.last()

    var showCustomEditor by remember { mutableStateOf(false) }
    var showDictManager by remember { mutableStateOf(false) }
    var showSymbolPackManager by remember { mutableStateOf(false) }

    var imeEnabled by remember { mutableStateOf(isImeEnabled(context)) }
    var imeSelected by remember { mutableStateOf(isImeSelected(context)) }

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

    fun navigateTo(route: SettingsRoute) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    BackHandler(enabled = backStack.size > 1) { popBack() }

    val activeScheme = remember(settings.schemeId, settings.customSchemeJson) {
        settings.resolvedActiveScheme()
    }
    val customScheme = remember(settings.customSchemeJson) {
        settings.customSchemeOrDefault()
    }
    val activeTheme = remember(settings.themeId) {
        PresetThemes.findById(settings.themeId)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = currentRoute.title,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (backStack.size > 1) {
                        IconButton(onClick = { popBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            when (currentRoute) {
                SettingsRoute.HOME -> HomeSettingsPage(
                    imeEnabled = imeEnabled,
                    imeSelected = imeSelected,
                    activeSchemeName = activeScheme.name,
                    activeThemeName = activeTheme.name,
                    onOpenImeSettings = {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    },
                    onSwitchIme = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                    onNavigate = ::navigateTo,
                    onOpenDictManager = { showDictManager = true },
                    onOpenSymbolPackManager = { showSymbolPackManager = true }
                )

                SettingsRoute.INPUT -> InputSettingsPage(
                    activeSchemeName = activeScheme.name,
                    showShuangpinHints = settings.showShuangpinHints,
                    showAuxHints = settings.showAuxHints,
                    onOpenSchemes = { navigateTo(SettingsRoute.SHUANGPIN_SCHEMES) },
                    onOpenCustomEditor = { showCustomEditor = true },
                    onToggleShuangpinHints = { scope.launch { preferences.setShowShuangpinHints(it) } },
                    onToggleAuxHints = { scope.launch { preferences.setShowAuxHints(it) } }
                )

                SettingsRoute.SHUANGPIN_SCHEMES -> ShuangpinSchemesPage(
                    selectedSchemeId = settings.schemeId,
                    customScheme = customScheme,
                    onSelectScheme = { scope.launch { preferences.setSchemeId(it) } },
                    onOpenCustomEditor = { showCustomEditor = true }
                )

                SettingsRoute.KEYBOARD -> KeyboardSettingsPage(
                    settings = settings,
                    onOpenNumpadSlots = { navigateTo(SettingsRoute.NUMPAD_SLOTS) },
                    onOpenSymbolPackManager = { showSymbolPackManager = true },
                    onToggleSwipeUp = { scope.launch { preferences.setEnableSwipeUpSymbols(it) } },
                    onToggleHaptic = { scope.launch { preferences.setHapticFeedback(it) } },
                    onHeightScaleChange = { scope.launch { preferences.setKeyboardHeightScale(it) } },
                    onBottomPaddingChange = { scope.launch { preferences.setBottomPaddingExtraDp(it) } }
                )

                SettingsRoute.NUMPAD_SLOTS -> NumpadSymbolSlotsContent(
                    slots = settings.numpadSlots(),
                    onUpdateSlots = { updated -> scope.launch { preferences.setNumpadSlots(updated) } },
                    onResetDefault = { scope.launch { preferences.resetNumpadSlots() } }
                )

                SettingsRoute.APPEARANCE -> AppearanceSettingsPage(
                    settings = settings,
                    onSelectTheme = { id ->
                        scope.launch {
                            preferences.setFollowSystemDark(false)
                            preferences.setThemeId(id)
                        }
                    },
                    onToggleFollowDark = { scope.launch { preferences.setFollowSystemDark(it) } }
                )

                SettingsRoute.VOICE -> VoiceSettingsPage()

                SettingsRoute.TEST_SANDBOX -> TestSandboxPage()

                SettingsRoute.ABOUT -> AboutPage()
            }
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

    if (showSymbolPackManager) {
        SymbolPackManagerDialog(
            preferences = preferences,
            onDismiss = { showSymbolPackManager = false }
        )
    }
}

@Composable
private fun HomeSettingsPage(
    imeEnabled: Boolean,
    imeSelected: Boolean,
    activeSchemeName: String,
    activeThemeName: String,
    onOpenImeSettings: () -> Unit,
    onSwitchIme: () -> Unit,
    onNavigate: (SettingsRoute) -> Unit,
    onOpenDictManager: () -> Unit,
    onOpenSymbolPackManager: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (imeEnabled && imeSelected) "输入法已启用并设为默认" else "完成以下两步开始使用",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (imeEnabled && imeSelected) Color(0xFF1F5F5B) else Color(0xFF111827)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "启用状态：${if (imeEnabled) "已启用" else "未启用"}  ·  当前键盘：${if (imeSelected) "墨韵双拼" else "未选中"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenImeSettings, modifier = Modifier.weight(1f)) {
                            Text("启用输入法")
                        }
                        OutlinedButton(onClick = onSwitchIme, modifier = Modifier.weight(1f)) {
                            Text("切换默认键盘")
                        }
                    }
                }
            }
        }

        // Group 1: Core settings (inspired by Xiaomi / Sogou hierarchical menu)
        item {
            MenuGroupCard {
                MenuEntryRow(
                    icon = Icons.Outlined.Translate,
                    title = "输入设置",
                    subtitle = activeSchemeName,
                    onClick = { onNavigate(SettingsRoute.INPUT) }
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Keyboard,
                    title = "键盘设置",
                    subtitle = "高度、底栏抬高、上滑符号、数字栏自定义",
                    onClick = { onNavigate(SettingsRoute.KEYBOARD) }
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Palette,
                    title = "外观与皮肤",
                    subtitle = activeThemeName,
                    onClick = { onNavigate(SettingsRoute.APPEARANCE) }
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Book,
                    title = "词库设置",
                    subtitle = "扩展大词库、分类词库按需下载与导入",
                    onClick = onOpenDictManager
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.EmojiEmotions,
                    title = "符号与表情扩展包",
                    subtitle = "角标、音标、拼音、注音、制表、土音、藏文、假名、俄语、颜文字、Emoji",
                    onClick = onOpenSymbolPackManager
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Mic,
                    title = "语音设置",
                    subtitle = "Phase 3：离线中英混合语音识别",
                    onClick = { onNavigate(SettingsRoute.VOICE) }
                )
            }
        }

        // Group 2: Sandbox & About
        item {
            MenuGroupCard {
                MenuEntryRow(
                    icon = Icons.Outlined.BugReport,
                    title = "打字测试沙盒",
                    subtitle = "普通框、密码框、数字框实时验证",
                    onClick = { onNavigate(SettingsRoute.TEST_SANDBOX) }
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Info,
                    title = "关于与路线图",
                    subtitle = "v${BuildConfig.VERSION_NAME}",
                    onClick = { onNavigate(SettingsRoute.ABOUT) }
                )
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun InputSettingsPage(
    activeSchemeName: String,
    showShuangpinHints: Boolean,
    showAuxHints: Boolean,
    onOpenSchemes: () -> Unit,
    onOpenCustomEditor: () -> Unit,
    onToggleShuangpinHints: (Boolean) -> Unit,
    onToggleAuxHints: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MenuGroupCard {
                MenuEntryRow(
                    icon = Icons.Outlined.Translate,
                    title = "双拼方案选择",
                    subtitle = activeSchemeName,
                    onClick = onOpenSchemes
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Keyboard,
                    title = "自定义双拼键位编辑器",
                    subtitle = "可视化编辑 26 键声母/韵母与形辅",
                    onClick = onOpenCustomEditor
                )
            }
        }

        item {
            SectionCard(title = "辅助提示") {
                ToggleRow(
                    title = "键面显示双拼韵母提示",
                    subtitle = "新手熟悉自然码/小鹤或自定义键位时推荐开启",
                    checked = showShuangpinHints,
                    onCheckedChange = onToggleShuangpinHints
                )
                ToggleRow(
                    title = "候选单字显示形辅反查提示",
                    subtitle = "如候选字「形」旁显示 pk，边打边记辅助码",
                    checked = showAuxHints,
                    onCheckedChange = onToggleAuxHints
                )
            }
        }
    }
}

@Composable
private fun ShuangpinSchemesPage(
    selectedSchemeId: String,
    customScheme: com.myinputmethod.ime.core.engine.ShuangpinScheme,
    onSelectScheme: (String) -> Unit,
    onOpenCustomEditor: () -> Unit
) {
    val allSchemes = BuiltinShuangpinSchemes.ALL_BUILTIN + customScheme
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "选择内置或自定义双拼方案") {
                allSchemes.forEach { scheme ->
                    val selected = selectedSchemeId == scheme.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectScheme(scheme.id) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectScheme(scheme.id) }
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
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenCustomEditor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("编辑自定义双拼方案")
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun KeyboardSettingsPage(
    settings: ImeSettings,
    onOpenNumpadSlots: () -> Unit,
    onOpenSymbolPackManager: () -> Unit,
    onToggleSwipeUp: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onHeightScaleChange: (Float) -> Unit,
    onBottomPaddingChange: (Int) -> Unit
) {
    val filledCount = settings.numpadSlots().count { it.isNotEmpty() }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MenuGroupCard {
                MenuEntryRow(
                    icon = Icons.Outlined.Keyboard,
                    title = "数字键盘左侧符号栏",
                    subtitle = "已填 $filledCount / ${ImeSettings.MAX_NUMPAD_SLOTS} 个符号（填空式编辑）",
                    onClick = onOpenNumpadSlots
                )
                MenuDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.EmojiEmotions,
                    title = "符号与 Emoji 扩展包",
                    subtitle = "16 套按需下载：角标/音标/注音/制表/藏文/假名/颜文字/Emoji",
                    onClick = onOpenSymbolPackManager
                )
            }
        }

        item {
            SectionCard(title = "手势与触感") {
                ToggleRow(
                    title = "26 键上滑输入数字与符号",
                    subtitle = "键面顶部显示对应数字/符号，按键向上滑动直接上屏",
                    checked = settings.enableSwipeUpSymbols,
                    onCheckedChange = onToggleSwipeUp
                )
                ToggleRow(
                    title = "按键震动反馈",
                    subtitle = "在红米 K80 X 轴线性马达上提供清脆点击感",
                    checked = settings.hapticFeedback,
                    onCheckedChange = onToggleHaptic
                )
            }
        }

        item {
            SectionCard(title = "尺寸与全面屏适配") {
                Text(
                    "键盘高度缩放：${(settings.keyboardHeightScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.keyboardHeightScale,
                    onValueChange = onHeightScaleChange,
                    valueRange = 0.85f..1.25f
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    "全面屏手势底部额外抬高：${settings.bottomPaddingExtraDp} dp",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.bottomPaddingExtraDp.toFloat(),
                    onValueChange = { onBottomPaddingChange(it.roundToInt()) },
                    valueRange = 0f..32f
                )
            }
        }
    }
}

@Composable
private fun AppearanceSettingsPage(
    settings: ImeSettings,
    onSelectTheme: (String) -> Unit,
    onToggleFollowDark: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(title = "内置精选皮肤") {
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
                                .clickable { onSelectTheme(preset.id) }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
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
                Spacer(Modifier.height(12.dp))
                ToggleRow(
                    title = "深浅色自动跟随系统",
                    subtitle = "根据系统夜间模式自动在浅色/暗色皮肤之间切换",
                    checked = settings.followSystemDark,
                    onCheckedChange = onToggleFollowDark
                )
            }
        }

        item {
            SectionCard(title = "Phase 4 皮肤扩展计划") {
                Text(
                    "后续将支持自定义相册底图、高斯模糊度、按键透明度、圆角半径、自定义字体以及 .zip 皮肤包导入导出。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VoiceSettingsPage() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(title = "Phase 3 · 键盘内置中英混合语音") {
                Text(
                    "正在规划接入：\n• 工具栏麦克风 + 长按空格直达语音（无需切换输入法）\n• 离线端侧 sherpa-onnx + SenseVoiceSmall（支持带口音普通话与中英混说，按需下载不占初始包体）\n• Silero VAD + 前后防吞字环形缓冲\n• 可选云端高精度 ASR API 接口",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TestSandboxPage() {
    var normalText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("") }
    var numberText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "真机全功能测试区") {
                Text(
                    "• 词内单形辅：xyfu / xypfu / xypfui / xyfui（形辅）\n• 预编辑删空：输入任意字母或选词后全删，验证无首字残留\n• 候选下拉：打字时点候选栏「⌄ 展开」多列选词\n• 上滑快输：26 键向上滑动直接输出顶部数字或符号\n• 数字栏滑动：切到 123 键盘体验左侧可滑动符号栏",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = normalText,
                    onValueChange = { normalText = it },
                    label = { Text("普通文本输入框（中文双拼 / 上滑符号）") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = passwordText,
                    onValueChange = { passwordText = it },
                    label = { Text("密码框（自动切英文，切回恢复中文）") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = numberText,
                    onValueChange = { numberText = it },
                    label = { Text("数字框（验证左侧自定义符号栏）") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    )
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AboutPage() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(title = "墨韵双拼 (MyInputMethod)") {
                Text("当前版本：v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "已完成：\n• Phase 1：原生稳固 Canvas 键盘底座与全面屏适配\n• Phase 2：12 万核心词库 + 墨奇自然码词内形辅 + 可视化自定义双拼\n• Phase 2.5：SQLite 磁盘扩展词库并行下载与预览、渐进自学习、动态分词、候选下拉网格、26 键上滑快输、16 槽位数字栏与多级设置页\n\n下一步：\n• Phase 3：内置离线中英混合语音识别\n• Phase 4：自定义相册底图与可分享皮肤包",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MenuGroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
private fun MenuEntryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF1F5F5B),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF9CA3AF)
        )
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
        color = Color(0xFFF0F2F5)
    )
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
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
