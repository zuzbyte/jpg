package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import com.example.core.BackgroundMode
import com.example.core.ChromaSubsampling
import com.example.core.ConflictPolicy
import com.example.core.ConversionPreset
import com.example.core.ConversionSettings
import com.example.core.EncoderProfile
import com.example.core.MetadataMode
import com.example.core.MultiFrameMode
import com.example.core.OutputDestination
import com.example.core.ResizeMode
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.toJpgDataStore by preferencesDataStore(name = "tojpg_preferences")

data class PersistedAppState(
    val settings: ConversionSettings = ConversionSettings(),
    val customPresets: List<ConversionPreset> = emptyList(),
    val activePresetId: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.RUSSIAN
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
    }

    val stateFlow: Flow<PersistedAppState> = context.toJpgDataStore.data.map { prefs ->
        val settings = prefs[Keys.SETTINGS_JSON]?.let { parseSettingsJson(it) } ?: ConversionSettings()
        val presets = prefs[Keys.CUSTOM_PRESETS_JSON]?.let { parsePresetsJson(it) } ?: emptyList()
        val presetId = prefs[Keys.ACTIVE_PRESET_ID]?.takeIf { it.isNotBlank() }
        val theme = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
            ?: AppThemeMode.SYSTEM
        val lang = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.RUSSIAN

        PersistedAppState(
            settings = settings,
            customPresets = presets,
            activePresetId = presetId,
            themeMode = theme,
            language = lang
        )
    }

    suspend fun saveSettings(settings: ConversionSettings, activePresetId: String?) {
        context.toJpgDataStore.edit { prefs ->
            prefs[Keys.SETTINGS_JSON] = settingsToJson(settings).toString()
            prefs[Keys.ACTIVE_PRESET_ID] = activePresetId.orEmpty()
        }
    }

    suspend fun saveCustomPresets(presets: List<ConversionPreset>) {
        context.toJpgDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_PRESETS_JSON] = presetsToJsonString(presets)
        }
    }

    suspend fun saveThemeMode(themeMode: AppThemeMode) {
        context.toJpgDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun saveLanguage(language: AppLanguage) {
        context.toJpgDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.name
        }
    }

    fun exportPresetsToJson(presets: List<ConversionPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("settings", settingsToJson(p.settings))
                }
            )
        }
        return JSONObject().apply {
            put("app", "ToJPG")
            put("version", 1)
            put("presets", arr)
        }.toString(2)
    }

    fun importPresetsFromJson(rawJson: String): List<ConversionPreset>? {
        return try {
            val trimmed = rawJson.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                if (root.has("presets")) root.getJSONArray("presets")
                else JSONArray().apply { put(root) }
            }
            val parsed = mutableListOf<ConversionPreset>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val settingsObj = obj.optJSONObject("settings") ?: continue
                parsed.add(
                    ConversionPreset(
                        id = "custom_${UUID.randomUUID()}",
                        name = name,
                        description = obj.optString("description", ""),
                        isBuiltIn = false,
                        settings = jsonToSettings(settingsObj)
                    )
                )
            }
            parsed.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun presetsToJsonString(presets: List<ConversionPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("settings", settingsToJson(p.settings))
                }
            )
        }
        return arr.toString()
    }

    private fun parsePresetsJson(raw: String): List<ConversionPreset> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val sObj = obj.optJSONObject("settings") ?: continue
                    add(
                        ConversionPreset(
                            id = obj.optString("id", "custom_${UUID.randomUUID()}"),
                            name = obj.optString("name", "Preset"),
                            description = obj.optString("description", ""),
                            isBuiltIn = false,
                            settings = jsonToSettings(sObj)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSettingsJson(raw: String): ConversionSettings {
        return try {
            jsonToSettings(JSONObject(raw))
        } catch (_: Exception) {
            ConversionSettings()
        }
    }

    private fun settingsToJson(s: ConversionSettings): JSONObject = JSONObject().apply {
        put("quality", s.quality)
        put("targetSizeEnabled", s.targetSizeEnabled)
        put("targetSizeKb", s.targetSizeKb)
        put("minQualityFloor", s.minQualityFloor)
        put("subsampling", s.subsampling.name)
        put("progressive", s.progressive)
        put("optimizeHuffman", s.optimizeHuffman)
        put("encoderProfile", s.encoderProfile.name)
        put("backgroundMode", s.backgroundMode.name)
        put("customBackgroundHex", s.customBackgroundHex)
        put("grayscale", s.grayscale)
        put("preserveColorProfile", s.preserveColorProfile)
        put("exposureEv", s.exposureEv.toDouble())
        put("autoRotateExif", s.autoRotateExif)
        put("metadataMode", s.metadataMode.name)
        put("preserveTimestamps", s.preserveTimestamps)
        put("multiFrameMode", s.multiFrameMode.name)
        put("pageRangeSpec", s.pageRangeSpec)
        put("vectorDpi", s.vectorDpi)
        put("rawUseEmbeddedPreview", s.rawUseEmbeddedPreview)
        put("resizeMode", s.resizeMode.name)
        put("resizeValue", s.resizeValue)
        put("resizeBoxWidth", s.resizeBoxWidth)
        put("resizeBoxHeight", s.resizeBoxHeight)
        put("noUpscale", s.noUpscale)
        put("outputDestination", s.outputDestination.name)
        put("customOutputTreeUri", s.customOutputTreeUri ?: "")
        put("customOutputFolderLabel", s.customOutputFolderLabel ?: "")
        put("keepSubfolderStructure", s.keepSubfolderStructure)
        put("filenameTemplate", s.filenameTemplate)
        put("fileExtension", s.fileExtension)
        put("conflictPolicy", s.conflictPolicy.name)
        put("deleteOriginalsAfterSuccess", s.deleteOriginalsAfterSuccess)
        put("includeSubfoldersOnImport", s.includeSubfoldersOnImport)
        put("workerThreads", s.workerThreads)
        put("maxMegapixelsLimit", s.maxMegapixelsLimit)
    }

    private fun jsonToSettings(o: JSONObject): ConversionSettings {
        val d = ConversionSettings()
        return ConversionSettings(
            quality = o.optInt("quality", d.quality).coerceIn(1, 100),
            targetSizeEnabled = o.optBoolean("targetSizeEnabled", d.targetSizeEnabled),
            targetSizeKb = o.optInt("targetSizeKb", d.targetSizeKb).coerceIn(10, 50000),
            minQualityFloor = o.optInt("minQualityFloor", d.minQualityFloor).coerceIn(5, 95),
            subsampling = enumOrDefault(o.optString("subsampling"), d.subsampling),
            progressive = o.optBoolean("progressive", d.progressive),
            optimizeHuffman = o.optBoolean("optimizeHuffman", d.optimizeHuffman),
            encoderProfile = enumOrDefault(o.optString("encoderProfile"), d.encoderProfile),
            backgroundMode = enumOrDefault(o.optString("backgroundMode"), d.backgroundMode),
            customBackgroundHex = o.optString("customBackgroundHex", d.customBackgroundHex),
            grayscale = o.optBoolean("grayscale", d.grayscale),
            preserveColorProfile = o.optBoolean("preserveColorProfile", d.preserveColorProfile),
            exposureEv = o.optDouble("exposureEv", d.exposureEv.toDouble()).toFloat().coerceIn(-3f, 3f),
            autoRotateExif = o.optBoolean("autoRotateExif", d.autoRotateExif),
            metadataMode = enumOrDefault(o.optString("metadataMode"), d.metadataMode),
            preserveTimestamps = o.optBoolean("preserveTimestamps", d.preserveTimestamps),
            multiFrameMode = enumOrDefault(o.optString("multiFrameMode"), d.multiFrameMode),
            pageRangeSpec = o.optString("pageRangeSpec", d.pageRangeSpec),
            vectorDpi = o.optInt("vectorDpi", d.vectorDpi).coerceIn(72, 600),
            rawUseEmbeddedPreview = o.optBoolean("rawUseEmbeddedPreview", d.rawUseEmbeddedPreview),
            resizeMode = enumOrDefault(o.optString("resizeMode"), d.resizeMode),
            resizeValue = o.optInt("resizeValue", d.resizeValue).coerceIn(1, 65535),
            resizeBoxWidth = o.optInt("resizeBoxWidth", d.resizeBoxWidth).coerceIn(16, 65535),
            resizeBoxHeight = o.optInt("resizeBoxHeight", d.resizeBoxHeight).coerceIn(16, 65535),
            noUpscale = o.optBoolean("noUpscale", d.noUpscale),
            outputDestination = enumOrDefault(o.optString("outputDestination"), d.outputDestination),
            customOutputTreeUri = o.optString("customOutputTreeUri", "").ifBlank { null },
            customOutputFolderLabel = o.optString("customOutputFolderLabel", "").ifBlank { null },
            keepSubfolderStructure = o.optBoolean("keepSubfolderStructure", d.keepSubfolderStructure),
            filenameTemplate = o.optString("filenameTemplate", d.filenameTemplate),
            fileExtension = o.optString("fileExtension", d.fileExtension),
            conflictPolicy = enumOrDefault(o.optString("conflictPolicy"), d.conflictPolicy),
            deleteOriginalsAfterSuccess = o.optBoolean("deleteOriginalsAfterSuccess", d.deleteOriginalsAfterSuccess),
            includeSubfoldersOnImport = o.optBoolean("includeSubfoldersOnImport", d.includeSubfoldersOnImport),
            workerThreads = o.optInt("workerThreads", d.workerThreads).coerceIn(1, 8),
            maxMegapixelsLimit = o.optInt("maxMegapixelsLimit", d.maxMegapixelsLimit).coerceIn(10, 1000)
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
