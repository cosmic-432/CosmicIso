package com.example.cosmiciso.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.usb.SelectedIsoFile
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cosmicDataStore: DataStore<Preferences> by preferencesDataStore(name = "cosmiciso_prefs")

enum class AppThemeMode(val label: String) {
    Dark("Dark"),
    Light("Light"),
    System("Follow System"),
}

data class CosmicUserSettings(
    val themeMode: AppThemeMode = AppThemeMode.Dark,
    val defaultPartitionStyle: VentoyPartitionStyle = VentoyPartitionStyle.Mbr,
    val defaultVolumeLabel: String = "CosmicISO",
    val smallUsbTransfers: Boolean = false,
    val autoInstallBootTheme: Boolean = true,
    val bootThemeVariant: BootThemeVariant = BootThemeVariant.Standard,
    val recentIsoFiles: List<SelectedIsoFile> = emptyList(),
)

class CosmicPreferencesRepository(
    private val context: Context,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PARTITION_STYLE = stringPreferencesKey("partition_style")
        val VOLUME_LABEL = stringPreferencesKey("volume_label")
        val SMALL_USB_TRANSFERS = booleanPreferencesKey("small_usb_transfers")
        val AUTO_INSTALL_THEME = booleanPreferencesKey("auto_install_theme")
        val THEME_VARIANT = stringPreferencesKey("theme_variant")
        val RECENT_ISOS = stringPreferencesKey("recent_isos_json")
    }

    val settingsFlow: Flow<CosmicUserSettings> = context.cosmicDataStore.data.map { prefs ->
        CosmicUserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.Dark,
            defaultPartitionStyle = prefs[Keys.PARTITION_STYLE]?.let {
                runCatching { VentoyPartitionStyle.valueOf(it) }.getOrNull()
            } ?: VentoyPartitionStyle.Mbr,
            defaultVolumeLabel = prefs[Keys.VOLUME_LABEL]?.takeIf { it.isNotBlank() }?.take(11)
                ?: "CosmicISO",
            smallUsbTransfers = prefs[Keys.SMALL_USB_TRANSFERS] ?: false,
            autoInstallBootTheme = prefs[Keys.AUTO_INSTALL_THEME] ?: true,
            bootThemeVariant = prefs[Keys.THEME_VARIANT]?.let {
                runCatching { BootThemeVariant.valueOf(it) }.getOrNull()
            } ?: BootThemeVariant.Standard,
            recentIsoFiles = decodeIsoList(prefs[Keys.RECENT_ISOS]),
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.cosmicDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultPartitionStyle(style: VentoyPartitionStyle) {
        context.cosmicDataStore.edit { it[Keys.PARTITION_STYLE] = style.name }
    }

    suspend fun setDefaultVolumeLabel(label: String) {
        val sanitized = label.trim().ifEmpty { "CosmicISO" }.take(11)
        context.cosmicDataStore.edit { it[Keys.VOLUME_LABEL] = sanitized }
    }

    suspend fun setSmallUsbTransfers(enabled: Boolean) {
        context.cosmicDataStore.edit { it[Keys.SMALL_USB_TRANSFERS] = enabled }
    }

    suspend fun setAutoInstallBootTheme(enabled: Boolean) {
        context.cosmicDataStore.edit { it[Keys.AUTO_INSTALL_THEME] = enabled }
    }

    suspend fun setBootThemeVariant(variant: BootThemeVariant) {
        context.cosmicDataStore.edit { it[Keys.THEME_VARIANT] = variant.name }
    }

    suspend fun saveRecentIsoFiles(files: List<SelectedIsoFile>) {
        context.cosmicDataStore.edit { prefs ->
            prefs[Keys.RECENT_ISOS] = encodeIsoList(files.take(20))
        }
    }

    private fun encodeIsoList(files: List<SelectedIsoFile>): String {
        val array = JSONArray()
        files.forEach { file ->
            array.put(
                JSONObject().apply {
                    put("uri", file.uriString)
                    put("name", file.displayName)
                    put("size", file.sizeBytes)
                    put("persisted", file.hasPersistedPermission)
                    put("provider", file.providerHint)
                },
            )
        }
        return array.toString()
    }

    private fun decodeIsoList(json: String?): List<SelectedIsoFile> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { idx ->
                val obj = array.optJSONObject(idx) ?: return@mapNotNull null
                val uri = obj.optString("uri")
                val name = obj.optString("name")
                if (uri.isBlank() || name.isBlank()) return@mapNotNull null
                SelectedIsoFile(
                    uriString = uri,
                    displayName = name,
                    sizeBytes = obj.optLong("size", -1L),
                    hasPersistedPermission = obj.optBoolean("persisted", false),
                    providerHint = obj.optString("provider", "Device storage"),
                )
            }
        }.getOrDefault(emptyList())
    }
}
