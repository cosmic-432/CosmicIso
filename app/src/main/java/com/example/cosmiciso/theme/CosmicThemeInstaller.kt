package com.example.cosmiciso.theme

import android.content.res.AssetManager
import com.example.cosmiciso.filesystem.ExFatFileSystem
import java.io.IOException

interface ThemeAssetSource {
    fun listFiles(): List<String>
    fun readFile(name: String): ByteArray
}

class AndroidThemeAssetSource(
    private val assetManager: AssetManager,
    private val assetFolder: String = ASSET_FOLDER,
) : ThemeAssetSource {
    override fun listFiles(): List<String> =
        assetManager.list(assetFolder)?.sorted().orEmpty()

    override fun readFile(name: String): ByteArray =
        assetManager.open("$assetFolder/$name").use { it.readBytes() }

    companion object {
        const val ASSET_FOLDER = "cosmiciso_theme"
    }
}

data class ThemeInstallResult(
    val filesWritten: Int,
    val totalBytesWritten: Long,
    val preservedConfigKeys: Set<String>,
    val variant: BootThemeVariant,
)

/**
 * Installs the bundled CosmicISO GRUB2 boot theme onto a prepared Ventoy USB drive's
 * exFAT data partition, safely updates `/ventoy/ventoy.json`, flushes, and verifies readback.
 */
class CosmicThemeInstaller(
    private val assetSource: ThemeAssetSource,
) {
    fun install(
        exFat: ExFatFileSystem,
        variant: BootThemeVariant = BootThemeVariant.Standard,
        onProgress: (completedFiles: Int, totalFiles: Int, currentFile: String) -> Unit = { _, _, _ -> },
    ): ThemeInstallResult {
        val assetFiles = assetSource.listFiles()
        require(assetFiles.contains("theme.txt")) {
            "Bundled CosmicISO theme assets are missing theme.txt."
        }

        // 1. Validate existing /ventoy/ventoy.json BEFORE writing any theme files
        val existingJson = exFat.readText(VentoyConfigManager.VENTOY_JSON_PATH)
        val mergedConfig = VentoyConfigManager.mergeCosmicThemeConfig(existingJson, variant)

        // 2. Ensure /ventoy/themes/cosmiciso directory tree exists without touching unrelated user files
        exFat.ensureDirectory(VentoyConfigManager.THEME_INSTALL_DIR)

        val totalSteps = assetFiles.size + 1
        var bytesWritten = 0L

        // 3. Copy all CosmicISO theme assets
        assetFiles.forEachIndexed { index, fileName ->
            onProgress(index, totalSteps, fileName)
            val data = assetSource.readFile(fileName)
            val targetPath = "${VentoyConfigManager.THEME_INSTALL_DIR}/$fileName"
            exFat.writeBytes(targetPath, data)
            bytesWritten += data.size.toLong()
        }

        // 4. Safely write merged /ventoy/ventoy.json (UTF-8)
        onProgress(assetFiles.size, totalSteps, "ventoy.json")
        val configBytes = mergedConfig.jsonText.toByteArray(Charsets.UTF_8)
        exFat.writeBytes(VentoyConfigManager.VENTOY_JSON_PATH, configBytes)
        bytesWritten += configBytes.size.toLong()

        // 5. Read-back verification so we never claim success unless actually persisted
        val readBackJson = exFat.readText(VentoyConfigManager.VENTOY_JSON_PATH)
            ?: throw IOException("Verification failed: /ventoy/ventoy.json could not be read back.")
        VentoyConfigManager.validateCosmicConfig(readBackJson)

        val readBackTheme = exFat.readText(variant.themeFilePath)
            ?: throw IOException("Verification failed: ${variant.themeFilePath} could not be read back.")
        if (!readBackTheme.contains("boot_menu")) {
            throw IOException("Verification failed: ${variant.themeFilePath} content is incomplete.")
        }

        onProgress(totalSteps, totalSteps, "Verified")
        return ThemeInstallResult(
            filesWritten = totalSteps,
            totalBytesWritten = bytesWritten,
            preservedConfigKeys = mergedConfig.preservedTopLevelKeys,
            variant = variant,
        )
    }

    fun inspect(exFat: ExFatFileSystem): CosmicThemeStatus {
        val existingJson = exFat.readText(VentoyConfigManager.VENTOY_JSON_PATH)
        val themeExists = exFat.fileExists(VentoyConfigManager.DEFAULT_THEME_FILE) ||
            exFat.fileExists(VentoyConfigManager.COMPACT_THEME_FILE)
        return VentoyConfigManager.inspectStatus(existingJson, themeExists)
    }
}
