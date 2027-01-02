package com.myinputmethod.ime.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myinputmethod.ime.core.engine.BuiltinShuangpinSchemes
import com.myinputmethod.ime.core.engine.ShuangpinScheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.SymbolCatalog
import com.myinputmethod.ime.ime.model.ToolbarAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.imeDataStore: DataStore<Preferences> by preferencesDataStore(name = "ime_settings")

private val prefsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

data class ImeSettings(
    val schemeId: String = BuiltinShuangpinSchemes.MOQI_ZIRANMA.id,
    val customSchemeJson: String = "",
    /** Active theme when followSystemDark is OFF. */
    val themeId: String = PresetThemes.MOQI_CELADON.id,
    /** Preferred light theme when followSystemDark is ON. */
    val lightThemeId: String = PresetThemes.MOQI_CELADON.id,
    /** Preferred dark theme when followSystemDark is ON. */
    val darkThemeId: String = PresetThemes.OBSIDIAN_DARK.id,
    val followSystemDark: Boolean = true,
    val showShuangpinHints: Boolean = true,
    val showAuxHints: Boolean = true,
    val enableSwipeUpSymbols: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keyboardHeightScale: Float = 1.0f,
    /** Extra bottom lift in dp for HyperOS/MIUI/ColorOS full-screen gesture bar comfort. */
    val bottomPaddingExtraDp: Int = 8,
    /** Incremented whenever an extra dictionary pack is downloaded, imported, or deleted. */
    val dictReloadVersion: Int = 0,
    /** Incremented whenever a symbol/emoji extension pack is installed or removed. */
    val symbolPackReloadVersion: Int = 0,
    /** JSON-encoded fixed-capacity [MAX_NUMPAD_SLOTS] slot list (or legacy space-separated string). */
    val numpadCustomSymbols: String = DEFAULT_NUMPAD_SYMBOLS_JSON,
    /** JSON-encoded LRU list (capacity 48) driving the "常用" tab in the Symbol panel. */
    val commonSymbolsLruJson: String = "",
    /** JSON-encoded list of up to 4 customizable toolbar shortcut action IDs. */
    val toolbarActionsJson: String = DEFAULT_TOOLBAR_ACTIONS_JSON
) {
    fun toolbarActions(): List<ToolbarAction> {
        val ids = runCatching { prefsJson.decodeFromString<List<String>>(toolbarActionsJson) }
            .getOrElse { ToolbarAction.DEFAULT_TOOLBAR_IDS }
        val resolved = ids.mapNotNull { ToolbarAction.findById(it) }.take(ToolbarAction.MAX_TOOLBAR_SLOTS)
        return resolved.ifEmpty { ToolbarAction.DEFAULT_TOOLBAR_IDS.mapNotNull { ToolbarAction.findById(it) } }
    }

    fun resolveEffectiveTheme(systemIsDark: Boolean): com.myinputmethod.ime.core.theme.KeyboardTheme {
        return if (followSystemDark) {
            if (systemIsDark) PresetThemes.findDarkById(darkThemeId)
            else PresetThemes.findLightById(lightThemeId)
        } else {
            PresetThemes.findById(themeId)
        }
    }
    fun commonSymbolsLru(): List<String> {
        if (commonSymbolsLruJson.isBlank()) return SymbolCatalog.DEFAULT_COMMON_SYMBOLS
        return runCatching { prefsJson.decodeFromString<List<String>>(commonSymbolsLruJson) }
            .getOrElse { SymbolCatalog.DEFAULT_COMMON_SYMBOLS }
            .ifEmpty { SymbolCatalog.DEFAULT_COMMON_SYMBOLS }
    }
    /** Fixed-size 16-slot list for the fill-in-the-blank editor (empty string = empty slot). */
    fun numpadSlots(): List<String> {
        val parsed = runCatching {
            prefsJson.decodeFromString<List<String>>(numpadCustomSymbols)
        }.getOrElse {
            // Backward compatibility with v0.2.5 space-separated preference string
            numpadCustomSymbols.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        }
        return List(MAX_NUMPAD_SLOTS) { idx -> parsed.getOrNull(idx)?.trim().orEmpty() }
    }

    /** Active non-empty symbols shown in the scrollable numpad left rail. */
    fun numpadSymbolList(): List<String> =
        numpadSlots().filter { it.isNotEmpty() }.ifEmpty { DEFAULT_NUMPAD_SYMBOL_LIST }

    companion object {
        const val MAX_NUMPAD_SLOTS = 12
        val DEFAULT_NUMPAD_SYMBOL_LIST: List<String> = listOf(
            "+", "-", "*", "/", "=", ":", "%", "@", "#", ",", "_", "~"
        )
        val DEFAULT_NUMPAD_SYMBOLS_JSON: String = prefsJson.encodeToString(DEFAULT_NUMPAD_SYMBOL_LIST)
        val DEFAULT_TOOLBAR_ACTIONS_JSON: String = prefsJson.encodeToString(ToolbarAction.DEFAULT_TOOLBAR_IDS)
    }
    fun customSchemeOrDefault(): ShuangpinScheme {
        if (customSchemeJson.isBlank()) return BuiltinShuangpinSchemes.defaultCustomScheme()
        return runCatching {
            prefsJson.decodeFromString<ShuangpinScheme>(customSchemeJson)
        }.getOrElse {
            BuiltinShuangpinSchemes.defaultCustomScheme()
        }
    }

    fun resolvedActiveScheme(): ShuangpinScheme =
        BuiltinShuangpinSchemes.resolve(schemeId, customSchemeOrDefault())
}

class ImePreferences(private val context: Context) {

    private object Keys {
        val SCHEME_ID = stringPreferencesKey("scheme_id")
        val CUSTOM_SCHEME_JSON = stringPreferencesKey("custom_scheme_json")
        val THEME_ID = stringPreferencesKey("theme_id")
        val LIGHT_THEME_ID = stringPreferencesKey("light_theme_id")
        val DARK_THEME_ID = stringPreferencesKey("dark_theme_id")
        val FOLLOW_SYSTEM_DARK = booleanPreferencesKey("follow_system_dark")
        val SHOW_SHUANGPIN_HINTS = booleanPreferencesKey("show_shuangpin_hints")
        val SHOW_AUX_HINTS = booleanPreferencesKey("show_aux_hints")
        val ENABLE_SWIPE_UP_SYMBOLS = booleanPreferencesKey("enable_swipe_up_symbols")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val KEYBOARD_HEIGHT_SCALE = floatPreferencesKey("keyboard_height_scale")
        val BOTTOM_PADDING_EXTRA_DP = intPreferencesKey("bottom_padding_extra_dp")
        val DICT_RELOAD_VERSION = intPreferencesKey("dict_reload_version")
        val SYMBOL_PACK_RELOAD_VERSION = intPreferencesKey("symbol_pack_reload_version")
        val NUMPAD_CUSTOM_SYMBOLS = stringPreferencesKey("numpad_custom_symbols")
        val COMMON_SYMBOLS_LRU_JSON = stringPreferencesKey("common_symbols_lru_json")
        val TOOLBAR_ACTIONS_JSON = stringPreferencesKey("toolbar_actions_json")
    }

    val settingsFlow: Flow<ImeSettings> = context.imeDataStore.data.map { prefs ->
        ImeSettings(
            schemeId = prefs[Keys.SCHEME_ID] ?: BuiltinShuangpinSchemes.MOQI_ZIRANMA.id,
            customSchemeJson = prefs[Keys.CUSTOM_SCHEME_JSON] ?: "",
            themeId = prefs[Keys.THEME_ID] ?: PresetThemes.MOQI_CELADON.id,
            lightThemeId = prefs[Keys.LIGHT_THEME_ID] ?: PresetThemes.MOQI_CELADON.id,
            darkThemeId = prefs[Keys.DARK_THEME_ID] ?: PresetThemes.OBSIDIAN_DARK.id,
            followSystemDark = prefs[Keys.FOLLOW_SYSTEM_DARK] ?: true,
            showShuangpinHints = prefs[Keys.SHOW_SHUANGPIN_HINTS] ?: true,
            showAuxHints = prefs[Keys.SHOW_AUX_HINTS] ?: true,
            enableSwipeUpSymbols = prefs[Keys.ENABLE_SWIPE_UP_SYMBOLS] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keyboardHeightScale = prefs[Keys.KEYBOARD_HEIGHT_SCALE] ?: 1.0f,
            bottomPaddingExtraDp = prefs[Keys.BOTTOM_PADDING_EXTRA_DP] ?: 8,
            dictReloadVersion = prefs[Keys.DICT_RELOAD_VERSION] ?: 0,
            symbolPackReloadVersion = prefs[Keys.SYMBOL_PACK_RELOAD_VERSION] ?: 0,
            numpadCustomSymbols = prefs[Keys.NUMPAD_CUSTOM_SYMBOLS] ?: ImeSettings.DEFAULT_NUMPAD_SYMBOLS_JSON,
            commonSymbolsLruJson = prefs[Keys.COMMON_SYMBOLS_LRU_JSON] ?: "",
            toolbarActionsJson = prefs[Keys.TOOLBAR_ACTIONS_JSON] ?: ImeSettings.DEFAULT_TOOLBAR_ACTIONS_JSON
        )
    }

    suspend fun setSchemeId(id: String) {
        context.imeDataStore.edit { it[Keys.SCHEME_ID] = id }
    }

    suspend fun saveCustomScheme(scheme: ShuangpinScheme, activate: Boolean = true) {
        val normalized = scheme.copy(
            id = BuiltinShuangpinSchemes.CUSTOM_SCHEME_ID,
            keyHints = ShuangpinScheme.buildKeyHints(scheme.initials, scheme.finals)
        )
        val encoded = prefsJson.encodeToString(normalized)
        context.imeDataStore.edit {
            it[Keys.CUSTOM_SCHEME_JSON] = encoded
            if (activate) {
                it[Keys.SCHEME_ID] = BuiltinShuangpinSchemes.CUSTOM_SCHEME_ID
            }
        }
    }

    suspend fun setThemeId(id: String) {
        val picked = PresetThemes.findById(id)
        context.imeDataStore.edit {
            it[Keys.THEME_ID] = picked.id
            // Also keep matching light/dark slot updated so toggling followSystemDark stays harmonious!
            if (picked.isDark) {
                it[Keys.DARK_THEME_ID] = picked.id
            } else {
                it[Keys.LIGHT_THEME_ID] = picked.id
            }
        }
    }

    suspend fun setLightThemeId(id: String) {
        val picked = PresetThemes.findLightById(id)
        context.imeDataStore.edit {
            it[Keys.LIGHT_THEME_ID] = picked.id
            it[Keys.THEME_ID] = picked.id
        }
    }

    suspend fun setDarkThemeId(id: String) {
        val picked = PresetThemes.findDarkById(id)
        context.imeDataStore.edit {
            it[Keys.DARK_THEME_ID] = picked.id
            it[Keys.THEME_ID] = picked.id
        }
    }

    suspend fun setFollowSystemDark(enabled: Boolean) {
        context.imeDataStore.edit { it[Keys.FOLLOW_SYSTEM_DARK] = enabled }
    }

    suspend fun setShowShuangpinHints(show: Boolean) {
        context.imeDataStore.edit { it[Keys.SHOW_SHUANGPIN_HINTS] = show }
    }

    suspend fun setShowAuxHints(show: Boolean) {
        context.imeDataStore.edit { it[Keys.SHOW_AUX_HINTS] = show }
    }

    suspend fun setEnableSwipeUpSymbols(enabled: Boolean) {
        context.imeDataStore.edit { it[Keys.ENABLE_SWIPE_UP_SYMBOLS] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.imeDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setKeyboardHeightScale(scale: Float) {
        context.imeDataStore.edit { it[Keys.KEYBOARD_HEIGHT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setBottomPaddingExtraDp(dp: Int) {
        context.imeDataStore.edit { it[Keys.BOTTOM_PADDING_EXTRA_DP] = dp.coerceIn(0, 36) }
    }

    suspend fun bumpDictReloadVersion() {
        context.imeDataStore.edit {
            val current = it[Keys.DICT_RELOAD_VERSION] ?: 0
            it[Keys.DICT_RELOAD_VERSION] = current + 1
        }
    }

    suspend fun bumpSymbolPackReloadVersion() {
        context.imeDataStore.edit {
            val current = it[Keys.SYMBOL_PACK_RELOAD_VERSION] ?: 0
            it[Keys.SYMBOL_PACK_RELOAD_VERSION] = current + 1
        }
    }

    suspend fun setNumpadSlots(slots: List<String>) {
        val normalized = List(ImeSettings.MAX_NUMPAD_SLOTS) { idx ->
            slots.getOrNull(idx)?.trim()?.take(4).orEmpty()
        }
        val encoded = prefsJson.encodeToString(normalized)
        context.imeDataStore.edit { it[Keys.NUMPAD_CUSTOM_SYMBOLS] = encoded }
    }

    suspend fun resetNumpadSlots() {
        context.imeDataStore.edit { it[Keys.NUMPAD_CUSTOM_SYMBOLS] = ImeSettings.DEFAULT_NUMPAD_SYMBOLS_JSON }
    }

    suspend fun touchCommonSymbolLru(symbol: String) {
        if (symbol.isEmpty()) return
        context.imeDataStore.edit { prefs ->
            val raw = prefs[Keys.COMMON_SYMBOLS_LRU_JSON].orEmpty()
            val prev = if (raw.isBlank()) {
                SymbolCatalog.DEFAULT_COMMON_SYMBOLS
            } else {
                runCatching { prefsJson.decodeFromString<List<String>>(raw) }
                    .getOrElse { SymbolCatalog.DEFAULT_COMMON_SYMBOLS }
            }
            val updated = SymbolCatalog.promoteLru(prev, symbol)
            prefs[Keys.COMMON_SYMBOLS_LRU_JSON] = prefsJson.encodeToString(updated)
        }
    }

    suspend fun resetCommonSymbolsLru() {
        context.imeDataStore.edit { it[Keys.COMMON_SYMBOLS_LRU_JSON] = "" }
    }

    suspend fun setToolbarActionIds(ids: List<String>) {
        val valid = ids.mapNotNull { ToolbarAction.findById(it)?.id }
            .distinct()
            .take(ToolbarAction.MAX_TOOLBAR_SLOTS)
            .ifEmpty { ToolbarAction.DEFAULT_TOOLBAR_IDS }
        context.imeDataStore.edit { it[Keys.TOOLBAR_ACTIONS_JSON] = prefsJson.encodeToString(valid) }
    }

    suspend fun resetToolbarActions() {
        context.imeDataStore.edit { it[Keys.TOOLBAR_ACTIONS_JSON] = ImeSettings.DEFAULT_TOOLBAR_ACTIONS_JSON }
    }
}
