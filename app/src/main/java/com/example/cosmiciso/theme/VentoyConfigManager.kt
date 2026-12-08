package com.example.cosmiciso.theme

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class CosmicThemeStatus {
    Installed,
    CustomThemeConfigured,
    NotInstalled,
    InvalidConfig,
}

enum class BootThemeVariant(val themeFilePath: String, val label: String) {
    Standard("/ventoy/themes/cosmiciso/theme.txt", "Standard (1080p / Auto)"),
    Compact("/ventoy/themes/cosmiciso/theme_compact.txt", "Compact (1024x768 / BIOS)"),
}

data class VentoyThemeConfigResult(
    val jsonText: String,
    val preservedTopLevelKeys: Set<String>,
)

/**
 * Manages `/ventoy/ventoy.json` according to Ventoy's official Plugin and Theme Plugin schema
 * (https://www.ventoy.net/en/plugin.html and https://www.ventoy.net/en/plugin_theme.html).
 *
 * Safely merges CosmicISO's `theme` object while preserving all unrelated Ventoy configuration
 * sections (`control`, `persistence`, `auto_install`, `menu_alias`, `menu_class`, etc.).
 */
object VentoyConfigManager {
    const val VENTOY_DIR = "/ventoy"
    const val VENTOY_JSON_PATH = "/ventoy/ventoy.json"
    const val THEME_INSTALL_DIR = "/ventoy/themes/cosmiciso"
    const val DEFAULT_THEME_FILE = "/ventoy/themes/cosmiciso/theme.txt"
    const val COMPACT_THEME_FILE = "/ventoy/themes/cosmiciso/theme_compact.txt"

    /**
     * Builds or safely updates `/ventoy/ventoy.json` with CosmicISO's theme configuration.
     *
     * @throws IllegalArgumentException if [existingJson] is non-blank and cannot be parsed as a
     *   JSON object (refusing to silently overwrite a corrupted or manually customized config).
     */
    fun mergeCosmicThemeConfig(
        existingJson: String?,
        variant: BootThemeVariant = BootThemeVariant.Standard,
    ): VentoyThemeConfigResult {
        val root: JSONObject = if (existingJson.isNullOrBlank()) {
            JSONObject()
        } else {
            try {
                JSONObject(existingJson.trim())
            } catch (error: JSONException) {
                throw IllegalArgumentException(
                    "Existing /ventoy/ventoy.json is not valid JSON (${error.message}). " +
                        "Fix or back it up before modifying to avoid losing custom configuration.",
                    error,
                )
            }
        }

        val preservedKeys = root.keys().asSequence().filter { it != "theme" }.toSet()

        // Preserve any existing custom theme subkeys that do not conflict (e.g. custom fonts),
        // while writing the verified CosmicISO theme keys.
        val existingTheme = root.optJSONObject("theme")
        val themeObject = if (existingTheme != null) {
            JSONObject(existingTheme.toString())
        } else {
            JSONObject()
        }

        // Provide both primary and compact variants in Ventoy's theme file list or selected primary
        val orderedFiles = JSONArray().apply {
            if (variant == BootThemeVariant.Standard) {
                put(DEFAULT_THEME_FILE)
                put(COMPACT_THEME_FILE)
            } else {
                put(COMPACT_THEME_FILE)
                put(DEFAULT_THEME_FILE)
            }
        }

        themeObject.put("file", orderedFiles)
        themeObject.put("default_file", 0)
        themeObject.put("gfxmode", "max")
        themeObject.put("display_mode", "GUI")
        themeObject.put("ventoy_left", "10%")
        themeObject.put("ventoy_top", "95%")
        themeObject.put("ventoy_color", "#9299A6")

        root.put("theme", themeObject)

        val formatted = root.toString(2) + "\n"
        validateCosmicConfig(formatted)
        return VentoyThemeConfigResult(
            jsonText = formatted,
            preservedTopLevelKeys = preservedKeys,
        )
    }

    /**
     * Validates that [jsonText] is syntactically valid UTF-8 JSON conforming to Ventoy's
     * Theme Plugin specification and referencing CosmicISO's theme file.
     */
    fun validateCosmicConfig(jsonText: String) {
        val root = try {
            JSONObject(jsonText)
        } catch (error: JSONException) {
            throw IllegalArgumentException("Generated ventoy.json is not valid JSON: ${error.message}", error)
        }
        val theme = root.optJSONObject("theme")
            ?: throw IllegalArgumentException("ventoy.json is missing required 'theme' object.")

        val fileValue = theme.opt("file")
        val files = when (fileValue) {
            is String -> listOf(fileValue)
            is JSONArray -> (0 until fileValue.length()).map { fileValue.optString(it) }
            else -> emptyList()
        }
        require(files.any { it == DEFAULT_THEME_FILE || it == COMPACT_THEME_FILE }) {
            "ventoy.json theme.file does not point to CosmicISO theme."
        }
        require(theme.optString("display_mode") in setOf("GUI", "CLI", "serial", "serial_console")) {
            "Invalid Ventoy display_mode in ventoy.json."
        }
        require(theme.optString("gfxmode").isNotBlank()) {
            "ventoy.json theme.gfxmode cannot be blank."
        }
    }

    fun inspectStatus(existingJson: String?, themeFileExists: Boolean): CosmicThemeStatus {
        if (existingJson.isNullOrBlank()) {
            return CosmicThemeStatus.NotInstalled
        }
        val root = try {
            JSONObject(existingJson.trim())
        } catch (_: JSONException) {
            return CosmicThemeStatus.InvalidConfig
        }
        val theme = root.optJSONObject("theme") ?: return CosmicThemeStatus.NotInstalled
        val fileValue = theme.opt("file")
        val referencedFiles = when (fileValue) {
            is String -> listOf(fileValue)
            is JSONArray -> (0 until fileValue.length()).map { fileValue.optString(it) }
            else -> emptyList()
        }
        val referencesCosmic = referencedFiles.any {
            it.startsWith(THEME_INSTALL_DIR, ignoreCase = true)
        }
        return when {
            referencesCosmic && themeFileExists -> CosmicThemeStatus.Installed
            referencesCosmic && !themeFileExists -> CosmicThemeStatus.NotInstalled
            referencedFiles.isNotEmpty() -> CosmicThemeStatus.CustomThemeConfigured
            else -> CosmicThemeStatus.NotInstalled
        }
    }
}
