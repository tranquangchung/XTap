package com.xtap.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "xtap_settings")

/**
 * Settings repository backed by DataStore. One key per setting.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    companion object {
        val OCR_ENGINE = stringPreferencesKey("OCR")
        val TRANSLATION_ENGINE = stringPreferencesKey("TRANSLATION")
        val LANGUAGE_SOURCE = stringPreferencesKey("languageSource")
        val LANGUAGE_TARGET = stringPreferencesKey("languageTarget")
        val LIST_USED_SOURCE = stringPreferencesKey("listUsedSource")
        val LIST_USED_TARGET = stringPreferencesKey("listUsedTarget")
        val MULTI_LANGUAGE = stringPreferencesKey("multiLanguage")
        val THEME = stringPreferencesKey("THEME")
        val ICON_INDEX = intPreferencesKey("ICON")
        val ICON_SIZE = intPreferencesKey("ICON_SIZE")
        val ICON_COLOR = stringPreferencesKey("ICON_COLOR")
        val ICON_ALPHA = intPreferencesKey("ICON_ALPHA")
        val ICON_EDGE_HIDE = intPreferencesKey("ICON_EDGE_HIDE_PERCENT")
        val BG_TRANS = intPreferencesKey("BG_TRANS")
        val BG_STROKE = booleanPreferencesKey("BG_STROKE")
        val FONT = stringPreferencesKey("FONT_FULL")
        val MANGA_MODE = booleanPreferencesKey("MANGA_MODE")
        val MANGA_FONT = booleanPreferencesKey("MANGA_FONT")
        val VERTICAL = booleanPreferencesKey("VERTICAL")
        val UPPERCASE = booleanPreferencesKey("UPCASE")
        val CENTER = booleanPreferencesKey("CENTER")
        val TAP_CLOSE_RESULT = booleanPreferencesKey("TAP_CLOSE_RESULT")
        val AUTO_MOVE_DIM = booleanPreferencesKey("AUTO_MOVE_DIM")
        val AUTO_TOUCH_THROUGH = booleanPreferencesKey("AUTO_TOUCH_THROUGH")
        val ACTIVE_REGION_MODE = booleanPreferencesKey("AUTO_ACTIVE_REGION_MODE")
        val DETECT_MODE = booleanPreferencesKey("AUTO_DETECT_MODE")
        val SMART_LANGUAGE = booleanPreferencesKey("SMART_LANGUAGE")
        val CHAT_MODE = booleanPreferencesKey("CHAT_MODE_NEW")
        val SINGLE_APP = booleanPreferencesKey("OPTION_SINGLE_APP")
        val HIDE_CLOSE = booleanPreferencesKey("HIDE_CLOSE-Medium")
        val HIDE_SETTING = booleanPreferencesKey("HIDE_SETTING-Medium")
        val TEXT_STYLE = intPreferencesKey("text_style")
        val CUSTOM_BG_COLOR = stringPreferencesKey("text_style_custom_bg_color")
        val CUSTOM_TEXT_COLOR = stringPreferencesKey("text_style_custom_text_color")
        val ONBOARDED = booleanPreferencesKey("onboarded_v2")
        val DICT_UK_VOICE = booleanPreferencesKey("dict_uk_voice")
    }

    /**
     * Immutable, all-val data class => stable for Compose (no recomposition
     * storms). Lives inside the repository; referenced as
     * SettingsRepository.Settings from the UI.
     */
    data class Settings(
        val ocrEngine: String = "Device Text Recognition",
        val translationEngine: String = "Google Translate",
        val sourceLanguage: String = "English",
        val targetLanguage: String = "Vietnamese",
        val recentSource: List<String> = listOf("English"),
        val recentTarget: List<String> = listOf("Vietnamese"),
        val multiLanguage: String = "",
        val theme: String = "system", // system | light | dark
        val iconIndex: Int = 0,
        val iconSize: Int = 52,
        val iconColor: String = "iconColorDefault",
        val iconAlpha: Int = 55,
        val iconEdgeHide: Int = 60,
        val bgTrans: Int = 236,
        val bgStroke: Boolean = true,
        val font: String = "Roboto-Medium",
        val mangaMode: Boolean = false,
        val mangaFont: Boolean = true,
        val vertical: Boolean = false,
        val uppercase: Boolean = true,
        val center: Boolean = true,
        val tapCloseResult: Boolean = false,
        val autoMoveDim: Boolean = true,
        val autoTouchThrough: Boolean = false,
        val activeRegionMode: Boolean = true,
        val detectMode: Boolean = true,
        val smartLanguage: Boolean = false,
        val chatMode: Boolean = false,
        val singleApp: Boolean = false,
        val hideClose: Boolean = false,
        val hideSetting: Boolean = false,
        val textStyle: Int = 3,
        val customBgColor: String = "#000000",
        val customTextColor: String = "#FFFFFF",
        val onboarded: Boolean = false,
        val dictUkVoice: Boolean = false
    )

    val settingsFlow: Flow<Settings> = dataStore.data.map { p ->
        Settings(
            ocrEngine = p[OCR_ENGINE] ?: "Device Text Recognition",
            translationEngine = p[TRANSLATION_ENGINE] ?: "Google Translate",
            sourceLanguage = p[LANGUAGE_SOURCE] ?: "English",
            targetLanguage = p[LANGUAGE_TARGET] ?: "Vietnamese",
            recentSource = (p[LIST_USED_SOURCE] ?: "English").split(",").filter { it.isNotBlank() },
            recentTarget = (p[LIST_USED_TARGET] ?: "Vietnamese").split(",").filter { it.isNotBlank() },
            multiLanguage = p[MULTI_LANGUAGE] ?: "",
            theme = p[THEME] ?: "system",
            iconIndex = p[ICON_INDEX] ?: 0,
            iconSize = p[ICON_SIZE] ?: 52,
            iconColor = p[ICON_COLOR] ?: "iconColorDefault",
            iconAlpha = p[ICON_ALPHA] ?: 55,
            iconEdgeHide = p[ICON_EDGE_HIDE] ?: 60,
            bgTrans = p[BG_TRANS] ?: 236,
            bgStroke = p[BG_STROKE] ?: true,
            font = p[FONT] ?: "Roboto-Medium",
            mangaMode = p[MANGA_MODE] ?: false,
            mangaFont = p[MANGA_FONT] ?: true,
            vertical = p[VERTICAL] ?: false,
            uppercase = p[UPPERCASE] ?: true,
            center = p[CENTER] ?: true,
            tapCloseResult = p[TAP_CLOSE_RESULT] ?: false,
            autoMoveDim = p[AUTO_MOVE_DIM] ?: true,
            autoTouchThrough = p[AUTO_TOUCH_THROUGH] ?: false,
            activeRegionMode = p[ACTIVE_REGION_MODE] ?: true,
            detectMode = p[DETECT_MODE] ?: true,
            smartLanguage = p[SMART_LANGUAGE] ?: false,
            chatMode = p[CHAT_MODE] ?: false,
            singleApp = p[SINGLE_APP] ?: false,
            hideClose = p[HIDE_CLOSE] ?: false,
            hideSetting = p[HIDE_SETTING] ?: false,
            textStyle = p[TEXT_STYLE] ?: 3,
            customBgColor = p[CUSTOM_BG_COLOR] ?: "#000000",
            customTextColor = p[CUSTOM_TEXT_COLOR] ?: "#FFFFFF",
            onboarded = p[ONBOARDED] ?: false,
            dictUkVoice = p[DICT_UK_VOICE] ?: false
        )
    }

    suspend fun update(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    suspend fun setSourceLanguage(language: String) = update { p ->
        p[LANGUAGE_SOURCE] = language
        p[LIST_USED_SOURCE] = moveToFront(p[LIST_USED_SOURCE], language)
    }

    suspend fun setTargetLanguage(language: String) = update { p ->
        p[LANGUAGE_TARGET] = language
        p[LIST_USED_TARGET] = moveToFront(p[LIST_USED_TARGET], language)
    }

    private fun moveToFront(current: String?, language: String): String {
        val list = (current ?: "English").split(",").filter { it.isNotBlank() && it != language }.toMutableList()
        list.add(0, language)
        return list.joinToString(",")
    }

    suspend fun setOnboarded(value: Boolean) = update { it[ONBOARDED] = value }
}