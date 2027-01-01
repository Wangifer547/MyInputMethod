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
    val themeId: String = PresetThemes.MOQI_CELADON.id,
    val followSystemDark: Boolean = true,
    val showShuangpinHints: Boolean = true,
    val showAuxHints: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keyboardHeightScale: Float = 1.0f,
    /** Extra bottom lift in dp for HyperOS/MIUI/ColorOS full-screen gesture bar comfort. */
    val bottomPaddingExtraDp: Int = 8,
    /** Incremented whenever an extra dictionary pack is downloaded, imported, or deleted. */
    val dictReloadVersion: Int = 0,
    /** Space-separated customizable symbols for the scrollable left rail in Number mode. */
    val numpadCustomSymbols: String = DEFAULT_NUMPAD_SYMBOLS
) {
    fun numpadSymbolList(): List<String> =
        numpadCustomSymbols
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .ifEmpty { DEFAULT_NUMPAD_SYMBOL_LIST }

    companion object {
        val DEFAULT_NUMPAD_SYMBOL_LIST: List<String> = listOf(
            "+", "-", "*", "/", "=", ":", "%", "@", "#", ",", "_", "~", "(", ")", "¥", "$"
        )
        val DEFAULT_NUMPAD_SYMBOLS: String = DEFAULT_NUMPAD_SYMBOL_LIST.joinToString(" ")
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
        val FOLLOW_SYSTEM_DARK = booleanPreferencesKey("follow_system_dark")
        val SHOW_SHUANGPIN_HINTS = booleanPreferencesKey("show_shuangpin_hints")
        val SHOW_AUX_HINTS = booleanPreferencesKey("show_aux_hints")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val KEYBOARD_HEIGHT_SCALE = floatPreferencesKey("keyboard_height_scale")
        val BOTTOM_PADDING_EXTRA_DP = intPreferencesKey("bottom_padding_extra_dp")
        val DICT_RELOAD_VERSION = intPreferencesKey("dict_reload_version")
        val NUMPAD_CUSTOM_SYMBOLS = stringPreferencesKey("numpad_custom_symbols")
    }

    val settingsFlow: Flow<ImeSettings> = context.imeDataStore.data.map { prefs ->
        ImeSettings(
            schemeId = prefs[Keys.SCHEME_ID] ?: BuiltinShuangpinSchemes.MOQI_ZIRANMA.id,
            customSchemeJson = prefs[Keys.CUSTOM_SCHEME_JSON] ?: "",
            themeId = prefs[Keys.THEME_ID] ?: PresetThemes.MOQI_CELADON.id,
            followSystemDark = prefs[Keys.FOLLOW_SYSTEM_DARK] ?: true,
            showShuangpinHints = prefs[Keys.SHOW_SHUANGPIN_HINTS] ?: true,
            showAuxHints = prefs[Keys.SHOW_AUX_HINTS] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keyboardHeightScale = prefs[Keys.KEYBOARD_HEIGHT_SCALE] ?: 1.0f,
            bottomPaddingExtraDp = prefs[Keys.BOTTOM_PADDING_EXTRA_DP] ?: 8,
            dictReloadVersion = prefs[Keys.DICT_RELOAD_VERSION] ?: 0,
            numpadCustomSymbols = prefs[Keys.NUMPAD_CUSTOM_SYMBOLS] ?: ImeSettings.DEFAULT_NUMPAD_SYMBOLS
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
        context.imeDataStore.edit { it[Keys.THEME_ID] = id }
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

    suspend fun setNumpadCustomSymbols(symbols: String) {
        val cleaned = symbols.trim().ifEmpty { ImeSettings.DEFAULT_NUMPAD_SYMBOLS }
        context.imeDataStore.edit { it[Keys.NUMPAD_CUSTOM_SYMBOLS] = cleaned }
    }
}
