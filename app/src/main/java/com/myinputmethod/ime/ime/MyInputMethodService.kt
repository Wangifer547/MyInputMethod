package com.myinputmethod.ime.ime

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.myinputmethod.ime.core.dict.SymbolPackManager
import com.myinputmethod.ime.core.engine.DictionaryRepository
import com.myinputmethod.ime.core.engine.EngineResult
import com.myinputmethod.ime.core.engine.InputEngine
import com.myinputmethod.ime.core.engine.MoqiShuangpinEngine
import com.myinputmethod.ime.core.engine.SqliteUserDictStore
import com.myinputmethod.ime.core.prefs.ImePreferences
import com.myinputmethod.ime.core.prefs.ImeSettings
import com.myinputmethod.ime.core.state.EnterAction
import com.myinputmethod.ime.core.state.ImeStateMachine
import com.myinputmethod.ime.core.state.InputLanguage
import com.myinputmethod.ime.core.state.KeyboardMode
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.core.voice.StubVoiceRecognizer
import com.myinputmethod.ime.core.voice.VoiceRecognizer
import com.myinputmethod.ime.core.voice.VoiceState
import com.myinputmethod.ime.ime.model.KeyAction
import com.myinputmethod.ime.ime.model.KeyboardLayouts
import com.myinputmethod.ime.ime.model.SymbolCatalog
import com.myinputmethod.ime.ime.model.SymbolCategory
import com.myinputmethod.ime.ime.model.ToolbarAction
import com.myinputmethod.ime.ime.view.CandidateBarView
import com.myinputmethod.ime.ime.view.CandidateGridView
import com.myinputmethod.ime.ime.view.KeyboardCanvasView
import com.myinputmethod.ime.ime.view.KeyboardMenuView
import com.myinputmethod.ime.ime.view.NumpadSymbolRailView
import com.myinputmethod.ime.ime.view.SymbolPanelView
import com.myinputmethod.ime.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rock-solid native Android InputMethodService.
 *
 * Phase 2 upgrades:
 * - Real 8,529-char + 120,000-word [DictionaryRepository] loaded asynchronously on Dispatchers.IO (~150ms).
 * - [MoqiShuangpinEngine] supporting exact Moqi Ziranma word-internal single aux + custom Shuangpin live reload.
 * - [SqliteUserDictStore] for automatic user frequency learning and long-press candidate deletion.
 */
class MyInputMethodService :
    InputMethodService(),
    KeyboardCanvasView.Listener,
    CandidateBarView.Listener,
    CandidateGridView.Listener,
    SymbolPanelView.Listener,
    KeyboardMenuView.Listener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var preferences: ImePreferences
    private val dictionaryRepository = DictionaryRepository()
    private lateinit var userDictStore: SqliteUserDictStore
    private lateinit var inputEngine: InputEngine

    private val stateMachine = ImeStateMachine()
    private val voiceRecognizer: VoiceRecognizer = StubVoiceRecognizer()

    private var settings: ImeSettings = ImeSettings()
    private var loadedDictVersion: Int = -1
    private var loadedSymbolPackVersion: Int = -1
    private var installedExtraSymbolCategories: List<SymbolCategory> = emptyList()
    private var isCandidateGridExpanded: Boolean = false
    private var isMenuExpanded: Boolean = false
    // Fallback pairing toggle if an app refuses getTextBeforeCursor()
    private var fallbackDoubleQuoteOpen: Boolean = false
    private var fallbackSingleQuoteOpen: Boolean = false
    private var navBarBottomInsetPx: Int = 0
    private var bannerClearJob: Job? = null

    private var rootContainer: LinearLayout? = null
    private var candidateBarView: CandidateBarView? = null
    private var candidateGridView: CandidateGridView? = null
    private var menuView: KeyboardMenuView? = null
    private var symbolPanelView: SymbolPanelView? = null
    private var keyboardBodyRow: LinearLayout? = null
    private var numpadSymbolRailView: NumpadSymbolRailView? = null
    private var keyboardView: KeyboardCanvasView? = null
    private var bottomSpacer: View? = null

    override fun onCreate() {
        super.onCreate()
        preferences = ImePreferences(applicationContext)
        userDictStore = SqliteUserDictStore(applicationContext)
        inputEngine = MoqiShuangpinEngine(dictionaryRepository, userDictStore)

        // Load core bundled dictionary & installed symbol packs off the main thread
        loadCoreDictionaryAsync()
        loadSymbolPacksAsync()

        serviceScope.launch {
            preferences.settingsFlow.collectLatest { updated ->
                val dictChanged = loadedDictVersion >= 0 && updated.dictReloadVersion != loadedDictVersion
                val symbolPackChanged = loadedSymbolPackVersion >= 0 &&
                    updated.symbolPackReloadVersion != loadedSymbolPackVersion
                settings = updated
                val scheme = updated.resolvedActiveScheme()
                if (inputEngine.activeScheme != scheme) {
                    inputEngine.setScheme(scheme)
                    stateMachine.clearComposing()
                }
                if (dictChanged) {
                    loadedDictVersion = updated.dictReloadVersion
                    dictionaryRepository.invalidateExtraCache()
                    showTransientBanner("扩展词库已同步生效")
                } else if (loadedDictVersion < 0) {
                    loadedDictVersion = updated.dictReloadVersion
                }
                if (symbolPackChanged) {
                    loadedSymbolPackVersion = updated.symbolPackReloadVersion
                    loadSymbolPacksAsync()
                } else if (loadedSymbolPackVersion < 0) {
                    loadedSymbolPackVersion = updated.symbolPackReloadVersion
                }
                renderAll()
            }
        }

        serviceScope.launch {
            voiceRecognizer.state.collectLatest { voiceState ->
                when (voiceState) {
                    is VoiceState.Result -> {
                        commitDirectText(voiceState.text)
                        stateMachine.showStatusBanner(null)
                        renderAll()
                    }
                    is VoiceState.Notice -> {
                        showTransientBanner(voiceState.message)
                    }
                    is VoiceState.Listening -> {
                        stateMachine.showStatusBanner("正在聆听… ${voiceState.partialText}")
                        renderAll()
                    }
                    is VoiceState.Processing -> {
                        stateMachine.showStatusBanner("正在识别中英语音…")
                        renderAll()
                    }
                    VoiceState.Idle -> Unit
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        val candidateBar = CandidateBarView(this).also {
            it.listener = this
            candidateBarView = it
        }
        val candidateGrid = CandidateGridView(this).also {
            it.listener = this
            it.visibility = View.GONE
            candidateGridView = it
        }
        val menu = KeyboardMenuView(this).also {
            it.listener = this
            it.visibility = View.GONE
            menuView = it
        }
        val symbolPanel = SymbolPanelView(this).also {
            it.listener = this
            it.visibility = View.GONE
            symbolPanelView = it
        }
        val symbolRail = NumpadSymbolRailView(this).also {
            it.onSymbolClick = { symbol -> onKeyAction(KeyAction.Symbol(symbol)) }
            it.visibility = View.GONE
            numpadSymbolRailView = it
        }
        val keyboard = KeyboardCanvasView(this).also {
            it.listener = this
            keyboardView = it
        }
        val bodyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                symbolRail,
                LinearLayout.LayoutParams(
                    dpToPx(64),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                keyboard,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )
        }
        keyboardBodyRow = bodyRow

        val spacer = View(this).also {
            bottomSpacer = it
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                candidateBar,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                candidateGrid,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                menu,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                symbolPanel,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                bodyRow,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                spacer,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(settings.bottomPaddingExtraDp)
                )
            )
        }
        rootContainer = container

        ViewCompat.setOnApplyWindowInsetsListener(container) { _, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            if (navBarBottomInsetPx != navInsets.bottom) {
                navBarBottomInsetPx = navInsets.bottom
                updateBottomSpacer()
            }
            insets
        }
        // CRITICAL FIX (#1): proactively request & read WindowInsets immediately on attach so the
        // very first keyboard popup after an app update never loses its bottom gesture lift!
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                syncNavBarInsetFromWindow()
                ViewCompat.requestApplyInsets(v)
                v.post { syncNavBarInsetFromWindow() }
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })

        syncNavBarInsetFromWindow()
        renderAll()
        return container
    }

    override fun onWindowShown() {
        super.onWindowShown()
        syncNavBarInsetFromWindow()
        rootContainer?.let { ViewCompat.requestApplyInsets(it) }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        isCandidateGridExpanded = false
        isMenuExpanded = false
        menuView?.resetToMainGrid()
        inputEngine.reset()
        val inputType = attribute?.inputType ?: 0
        val imeOptions = attribute?.imeOptions ?: 0
        stateMachine.onStartEditor(inputType = inputType, imeOptions = imeOptions)
        renderAll()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardView?.cancelActiveTouches()
        syncNavBarInsetFromWindow()
        rootContainer?.let { v ->
            ViewCompat.requestApplyInsets(v)
            v.post { syncNavBarInsetFromWindow() }
        }
        renderAll()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        isCandidateGridExpanded = false
        isMenuExpanded = false
        menuView?.resetToMainGrid()
        keyboardView?.cancelActiveTouches()
        symbolPanelView?.cancelActiveTouches()
        currentInputConnection?.finishComposingText()
        inputEngine.reset()
        stateMachine.clearComposing()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        renderAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        if (::userDictStore.isInitialized) {
            userDictStore.close()
        }
    }

    // --- KeyboardCanvasView.Listener ---

    override fun onKeyAction(action: KeyAction) {
        val ic = currentInputConnection ?: return
        val currentState = stateMachine.state

        when (action) {
            is KeyAction.Letter -> {
                if (currentState.effectiveLanguage == InputLanguage.CHINESE) {
                    val result = inputEngine.onKey(action.lowerChar)
                    applyEngineResult(result)
                } else {
                    val out = if (currentState.isShiftActive) {
                        action.lowerChar.uppercaseChar().toString()
                    } else {
                        action.lowerChar.toString()
                    }
                    ic.commitText(out, 1)
                    stateMachine.consumeOneShotShift()
                    renderAll()
                }
            }

            is KeyAction.Symbol -> {
                if (currentState.isComposing) {
                    val committed = inputEngine.onSpace()
                    applyEngineResult(committed)
                }
                val textToCommit = resolveSmartSymbol(ic, action.text)
                ic.commitText(textToCommit, 1)
            }

            KeyAction.Backspace -> {
                if (currentState.isComposing) {
                    val result = inputEngine.onBackspace()
                    applyEngineResult(result)
                } else {
                    val selected = ic.getSelectedText(0)
                    if (!selected.isNullOrEmpty()) {
                        ic.commitText("", 1)
                    } else {
                        ic.deleteSurroundingText(1, 0)
                    }
                }
            }

            KeyAction.Space -> {
                if (currentState.isComposing) {
                    val result = inputEngine.onSpace()
                    applyEngineResult(result)
                } else {
                    ic.commitText(" ", 1)
                }
            }

            KeyAction.Enter -> {
                if (currentState.isComposing) {
                    val result = inputEngine.onEnter()
                    applyEngineResult(result)
                } else {
                    performEnterAction(currentState.enterAction)
                }
            }

            KeyAction.Shift -> {
                if (currentState.effectiveLanguage == InputLanguage.CHINESE && currentState.isComposing) {
                    // Quick commit raw English letters while typing in Chinese mode
                    val result = inputEngine.onEnter()
                    applyEngineResult(result)
                } else {
                    stateMachine.tapShift()
                    renderAll()
                }
            }

            KeyAction.SplitSyllable -> {
                if (currentState.effectiveLanguage == InputLanguage.CHINESE && currentState.isComposing) {
                    val result = inputEngine.onKey(MoqiShuangpinEngine.SPLIT_DELIMITER)
                    applyEngineResult(result)
                }
            }

            KeyAction.ToggleLanguage -> {
                if (currentState.isComposing) {
                    val committed = inputEngine.onEnter()
                    applyEngineResult(committed)
                }
                val updated = stateMachine.toggleLanguage()
                symbolPanelView?.selectCategoryForLanguage(updated.effectiveLanguage)
                renderAll()
            }

            is KeyAction.SwitchMode -> {
                if (currentState.isComposing) {
                    val committed = inputEngine.onSpace()
                    applyEngineResult(committed)
                }
                stateMachine.switchKeyboardMode(action.mode)
                renderAll()
            }
        }
    }

    override fun onCursorMove(delta: Int) {
        if (delta == 0) return
        if (stateMachine.state.isComposing) {
            // While composing Chinese, spacebar swipe moves the preedit cursor (stops at ends, no wrap)
            val result = inputEngine.onMoveCursor(delta)
            applyEngineResult(result)
            return
        }
        val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(delta)) {
            sendDownUpKeyEvents(keyCode)
        }
    }

    // --- CandidateBarView.Listener ---

    override fun onSelectCandidate(index: Int) {
        isCandidateGridExpanded = false
        val result = inputEngine.onSelectCandidate(index)
        applyEngineResult(result)
    }

    override fun onDeleteCandidate(index: Int) {
        val target = stateMachine.state.candidates.getOrNull(index) ?: return
        val result = inputEngine.onDeleteCandidate(index)
        applyEngineResult(result)
        showTransientBanner("已移除候选词：${target.text}")
    }

    override fun onToggleCandidateExpand() {
        if (!stateMachine.state.isComposing) return
        isCandidateGridExpanded = !isCandidateGridExpanded
        renderAll()
    }

    override fun onClearComposing() {
        isCandidateGridExpanded = false
        val result = inputEngine.reset()
        applyEngineResult(result)
    }

    override fun onToggleMenuClicked() {
        isCandidateGridExpanded = false
        isMenuExpanded = !isMenuExpanded
        if (!isMenuExpanded) {
            menuView?.resetToMainGrid()
        }
        renderAll()
    }

    override fun onToolbarActionClicked(action: ToolbarAction) {
        executeToolbarAction(action)
    }

    override fun onHideKeyboardClicked() {
        requestHideSelf(0)
    }

    // --- KeyboardMenuView.Listener ---

    override fun onMenuAction(action: ToolbarAction) {
        executeToolbarAction(action)
    }

    override fun onQuickSelectScheme(schemeId: String) {
        isMenuExpanded = false
        menuView?.resetToMainGrid()
        serviceScope.launch {
            preferences.setSchemeId(schemeId)
        }
        val scheme = com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes.resolve(
            schemeId,
            settings.customSchemeOrDefault()
        )
        showTransientBanner("已切换双拼方案：${scheme.shortName}")
    }

    override fun onCloseMenu() {
        isMenuExpanded = false
        menuView?.resetToMainGrid()
        renderAll()
    }

    private fun executeToolbarAction(action: ToolbarAction) {
        if (!action.isImplemented) {
            if (action == ToolbarAction.VOICE) {
                voiceRecognizer.startListening()
            } else {
                showTransientBanner(action.plannedHint ?: "${action.label} · 敬请期待")
            }
            return
        }

        when (action) {
            ToolbarAction.EMOJI -> {
                isMenuExpanded = false
                menuView?.resetToMainGrid()
                symbolPanelView?.openCategory(SymbolCatalog.EMOJI_ID)
                stateMachine.switchKeyboardMode(KeyboardMode.SYMBOL)
                renderAll()
            }

            ToolbarAction.SYMBOLS -> {
                isMenuExpanded = false
                menuView?.resetToMainGrid()
                symbolPanelView?.openCategory(SymbolCatalog.COMMON_ID)
                stateMachine.switchKeyboardMode(KeyboardMode.SYMBOL)
                renderAll()
            }

            ToolbarAction.SCHEME_SWITCH -> {
                isMenuExpanded = true
                menuView?.openSchemePicker()
                renderAll()
            }

            ToolbarAction.CYCLE_THEME -> {
                cycleActiveThemeRespectingFollowSystem()
            }

            ToolbarAction.TOGGLE_DARK_FOLLOW -> {
                val next = !settings.followSystemDark
                serviceScope.launch { preferences.setFollowSystemDark(next) }
                showTransientBanner(if (next) "已开启深浅色跟随系统" else "已关闭深浅色跟随系统")
            }

            ToolbarAction.KEYBOARD_SIZE -> {
                openSettingsPage(MainActivity.ROUTE_KEYBOARD_SIZE)
            }

            ToolbarAction.TOGGLE_HAPTIC -> {
                val next = !settings.hapticFeedback
                serviceScope.launch { preferences.setHapticFeedback(next) }
                showTransientBanner(if (next) "按键震动：已开启" else "按键震动：已关闭")
            }

            ToolbarAction.TOGGLE_SWIPE_UP -> {
                val next = !settings.enableSwipeUpSymbols
                serviceScope.launch { preferences.setEnableSwipeUpSymbols(next) }
                showTransientBanner(if (next) "上滑数字/符号：已开启" else "上滑数字/符号：已关闭")
            }

            ToolbarAction.TOGGLE_SP_HINTS -> {
                val next = !settings.showShuangpinHints
                serviceScope.launch { preferences.setShowShuangpinHints(next) }
                showTransientBanner(if (next) "键面双拼提示：已开启" else "键面双拼提示：已关闭")
            }

            ToolbarAction.DICT_MANAGER -> {
                openSettingsPage(MainActivity.ROUTE_DICT_MANAGER)
            }

            ToolbarAction.CUSTOMIZE_TOOLBAR -> {
                openSettingsPage(MainActivity.ROUTE_TOOLBAR_CUSTOMIZE)
            }

            ToolbarAction.MORE_SETTINGS -> {
                openSettingsPage(MainActivity.ROUTE_HOME)
            }

            else -> Unit
        }
    }

    private fun cycleActiveThemeRespectingFollowSystem() {
        val systemIsDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        if (settings.followSystemDark) {
            if (systemIsDark) {
                val darks = PresetThemes.DARK_THEMES
                val idx = darks.indexOfFirst { it.id == settings.darkThemeId }.coerceAtLeast(0)
                val next = darks[(idx + 1) % darks.size]
                serviceScope.launch { preferences.setDarkThemeId(next.id) }
                showTransientBanner("深色皮肤已切换：${next.name}（跟随系统保持开启）")
            } else {
                val lights = PresetThemes.LIGHT_THEMES
                val idx = lights.indexOfFirst { it.id == settings.lightThemeId }.coerceAtLeast(0)
                val next = lights[(idx + 1) % lights.size]
                serviceScope.launch { preferences.setLightThemeId(next.id) }
                showTransientBanner("浅色皮肤已切换：${next.name}（跟随系统保持开启）")
            }
        } else {
            val all = PresetThemes.ALL
            val idx = all.indexOfFirst { it.id == settings.themeId }.coerceAtLeast(0)
            val next = all[(idx + 1) % all.size]
            serviceScope.launch { preferences.setThemeId(next.id) }
            showTransientBanner("已切换皮肤：${next.name}")
        }
    }

    private fun openSettingsPage(routeKey: String) {
        isMenuExpanded = false
        menuView?.resetToMainGrid()
        requestHideSelf(0)
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_START_ROUTE, routeKey)
        }
        runCatching { startActivity(intent) }
    }

    // --- SymbolPanelView.Listener ---

    override fun onSymbolSelected(symbol: String) {
        onKeyAction(KeyAction.Symbol(symbol))
        serviceScope.launch {
            preferences.touchCommonSymbolLru(symbol)
        }
    }

    override fun onSymbolPanelKeyAction(action: KeyAction) {
        onKeyAction(action)
    }

    // --- Helpers ---

    private fun applyEngineResult(result: EngineResult) {
        val ic = currentInputConnection
        if (result.committedText != null) {
            ic?.commitText(result.committedText, 1)
            isCandidateGridExpanded = false
            stateMachine.clearComposing()
        } else if (result.composingRaw.isNotEmpty()) {
            ic?.setComposingText(result.composingRaw, 1)
            stateMachine.updateComposing(
                raw = result.composingRaw,
                display = result.composingDisplay,
                candidates = result.candidates
            )
        } else {
            // CRITICAL FIX (#3): replace composing span with "" BEFORE finishComposingText(),
            // otherwise Android commits the last residual letter or partial Chinese character!
            ic?.setComposingText("", 1)
            ic?.finishComposingText()
            isCandidateGridExpanded = false
            stateMachine.clearComposing()
        }
        renderAll()
    }

    private fun resolveSmartSymbol(ic: android.view.inputmethod.InputConnection, rawSymbol: String): String {
        return when (rawSymbol) {
            "“”" -> resolvePairedQuote(ic, open = '“', close = '”', isDouble = true)
            "‘’" -> resolvePairedQuote(ic, open = '‘', close = '’', isDouble = false)
            else -> rawSymbol
        }
    }

    /**
     * Context-aware Chinese quote pairing: scans text before the cursor to check whether
     * an opening quote is currently unclosed; automatically handles deletions & focus switches!
     */
    private fun resolvePairedQuote(
        ic: android.view.inputmethod.InputConnection,
        open: Char,
        close: Char,
        isDouble: Boolean
    ): String {
        val before = runCatching { ic.getTextBeforeCursor(200, 0)?.toString() }.getOrNull()
        if (before != null) {
            var depth = 0
            for (ch in before) {
                if (ch == open) depth++
                else if (ch == close && depth > 0) depth--
            }
            val shouldClose = depth > 0
            if (isDouble) fallbackDoubleQuoteOpen = !shouldClose else fallbackSingleQuoteOpen = !shouldClose
            return if (shouldClose) close.toString() else open.toString()
        }
        return if (isDouble) {
            val out = if (fallbackDoubleQuoteOpen) close.toString() else open.toString()
            fallbackDoubleQuoteOpen = !fallbackDoubleQuoteOpen
            out
        } else {
            val out = if (fallbackSingleQuoteOpen) close.toString() else open.toString()
            fallbackSingleQuoteOpen = !fallbackSingleQuoteOpen
            out
        }
    }

    private fun commitDirectText(text: String) {
        if (text.isEmpty()) return
        currentInputConnection?.commitText(text, 1)
    }

    private fun performEnterAction(action: EnterAction) {
        val ic = currentInputConnection ?: return
        val editorActionId = when (action) {
            EnterAction.GO -> EditorInfo.IME_ACTION_GO
            EnterAction.SEARCH -> EditorInfo.IME_ACTION_SEARCH
            EnterAction.SEND -> EditorInfo.IME_ACTION_SEND
            EnterAction.NEXT -> EditorInfo.IME_ACTION_NEXT
            EnterAction.DONE -> EditorInfo.IME_ACTION_DONE
            EnterAction.NEWLINE -> EditorInfo.IME_ACTION_NONE
        }
        if (editorActionId != EditorInfo.IME_ACTION_NONE) {
            val handled = ic.performEditorAction(editorActionId)
            if (!handled) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun resolveActiveTheme(): KeyboardTheme {
        val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemIsDark = nightMask == Configuration.UI_MODE_NIGHT_YES
        return settings.resolveEffectiveTheme(systemIsDark)
    }

    private fun syncNavBarInsetFromWindow() {
        val container = rootContainer
        val fromContainer = container?.let { ViewCompat.getRootWindowInsets(it) }
            ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val fromDecor = window?.window?.decorView?.rootWindowInsets?.let { raw ->
            WindowInsetsCompat.toWindowInsetsCompat(raw)
                .getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        } ?: 0
        val resolved = maxOf(fromContainer, fromDecor)
        if (resolved > 0 && navBarBottomInsetPx != resolved) {
            navBarBottomInsetPx = resolved
            updateBottomSpacer()
        }
    }

    private fun renderAll() {
        val theme = resolveActiveTheme()
        val scheme = inputEngine.activeScheme
        val state = stateMachine.state

        val showAux = settings.showAuxHints && scheme.supportsAux
        val expandGrid = isCandidateGridExpanded && state.isComposing && state.candidates.isNotEmpty()
        if (!state.isComposing) isCandidateGridExpanded = false
        if (state.isComposing) isMenuExpanded = false
        val showMenu = !expandGrid && isMenuExpanded
        val showSymbolPanel = !expandGrid && !showMenu && state.keyboardMode == KeyboardMode.SYMBOL

        rootContainer?.setBackgroundColor(theme.backgroundColor)
        keyboardBodyRow?.setBackgroundColor(theme.backgroundColor)
        candidateBarView?.render(
            state = state,
            toolbarActions = settings.toolbarActions(),
            theme = theme,
            showAuxHints = showAux,
            isCandidateExpanded = expandGrid,
            isMenuExpanded = showMenu
        )

        candidateGridView?.let { grid ->
            grid.visibility = if (expandGrid) View.VISIBLE else View.GONE
            if (expandGrid) {
                grid.render(
                    candidates = state.candidates,
                    theme = theme,
                    heightScale = settings.keyboardHeightScale,
                    showAuxHints = showAux
                )
            }
        }

        menuView?.let { menu ->
            menu.visibility = if (showMenu) View.VISIBLE else View.GONE
            if (showMenu) {
                menu.render(
                    settings = settings,
                    theme = theme,
                    heightScale = settings.keyboardHeightScale,
                    hapticEnabled = settings.hapticFeedback
                )
            }
        }

        symbolPanelView?.let { panel ->
            panel.visibility = if (showSymbolPanel) View.VISIBLE else View.GONE
            if (showSymbolPanel) {
                panel.render(
                    state = state,
                    commonSymbolsLru = settings.commonSymbolsLru(),
                    extraCategories = installedExtraSymbolCategories,
                    theme = theme,
                    heightScale = settings.keyboardHeightScale,
                    hapticEnabled = settings.hapticFeedback
                )
            }
        }

        keyboardBodyRow?.visibility = if (expandGrid || showMenu || showSymbolPanel) View.GONE else View.VISIBLE

        val showSymbolRail = !expandGrid && !showMenu && !showSymbolPanel && state.keyboardMode == KeyboardMode.NUMBER
        numpadSymbolRailView?.let { rail ->
            rail.visibility = if (showSymbolRail) View.VISIBLE else View.GONE
            if (showSymbolRail) {
                rail.updateState(
                    symbols = settings.numpadSymbolList(),
                    theme = theme,
                    heightScale = settings.keyboardHeightScale,
                    hapticEnabled = settings.hapticFeedback
                )
            }
        }

        if (!showSymbolPanel && !showMenu) {
            keyboardView?.updateState(
                rows = KeyboardLayouts.buildRows(
                    state = state,
                    scheme = scheme,
                    showShuangpinHints = settings.showShuangpinHints,
                    enableSwipeUpSymbols = settings.enableSwipeUpSymbols
                ),
                theme = theme,
                heightScale = settings.keyboardHeightScale,
                hapticEnabled = settings.hapticFeedback
            )
        }
        updateBottomSpacer(theme)
    }

    private fun updateBottomSpacer(theme: KeyboardTheme = resolveActiveTheme()) {
        val spacer = bottomSpacer ?: return
        val totalHeight = navBarBottomInsetPx + dpToPx(settings.bottomPaddingExtraDp)
        if (spacer.layoutParams.height != totalHeight || spacer.minimumHeight != totalHeight) {
            spacer.minimumHeight = totalHeight
            spacer.layoutParams = spacer.layoutParams.apply { height = totalHeight }
            spacer.requestLayout()
        }
        spacer.setBackgroundColor(theme.backgroundColor)
    }

    private fun showTransientBanner(message: String) {
        bannerClearJob?.cancel()
        stateMachine.showStatusBanner(message)
        renderAll()
        bannerClearJob = serviceScope.launch {
            delay(2600L)
            stateMachine.showStatusBanner(null)
            renderAll()
        }
    }

    private fun loadCoreDictionaryAsync() {
        serviceScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { dictionaryRepository.loadFromAssets(applicationContext) }
            }
            result.onSuccess { stats ->
                Log.i(
                    TAG,
                    "Core dict loaded: ${stats.charCount} chars, ${stats.coreWordEntries} core words, ${stats.extraPackCount} SQLite extra packs"
                )
                renderAll()
            }.onFailure { err ->
                Log.e(TAG, "Failed to load dictionary assets", err)
                showTransientBanner("词库加载失败：${err.javaClass.simpleName}")
            }
        }
    }

    private fun loadSymbolPacksAsync() {
        serviceScope.launch {
            val loaded = runCatching {
                SymbolPackManager.loadInstalledCategories(applicationContext)
            }.getOrElse { emptyList() }
            installedExtraSymbolCategories = loaded
            renderAll()
        }
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private const val TAG = "MyInputMethodService"
    }
}
