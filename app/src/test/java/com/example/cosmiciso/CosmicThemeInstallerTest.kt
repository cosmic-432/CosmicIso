package com.example.cosmiciso

import com.example.cosmiciso.filesystem.ExFatFileSystem
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeInstaller
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.theme.ThemeAssetSource
import com.example.cosmiciso.theme.VentoyConfigManager
import io.github.xntso.vendroid.ventoy.ExFatFormatter
import io.github.xntso.vendroid.ventoy.VentoyDiskLayout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CosmicThemeInstallerTest {

    private class FakeThemeAssetSource : ThemeAssetSource {
        private val files = mapOf(
            "theme.txt" to """
                title-text: ""
                desktop-color: "#050609"
                + boot_menu {
                  left = 10%
                  width = 80%
                }
            """.trimIndent().toByteArray(Charsets.UTF_8),
            "theme_compact.txt" to """
                title-text: ""
                desktop-color: "#050609"
                + boot_menu {
                  left = 5%
                  width = 90%
                }
            """.trimIndent().toByteArray(Charsets.UTF_8),
            "background.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            "logo.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
        )

        override fun listFiles(): List<String> = files.keys.sorted()
        override fun readFile(name: String): ByteArray = files.getValue(name)
    }

    @Test
    fun `installs theme files and merges ventoy json onto formatted exFAT drive`() {
        val diskBytes = 16 * 1024 * 1024
        val device = MemoryRawBlockDevice(diskBytes)
        val startSector = 2048L
        val sectorCount = (diskBytes / VentoyDiskLayout.SECTOR_SIZE) - startSector

        ExFatFormatter().format(
            device = device,
            partitionStartSector = startSector,
            partitionSectorCount = sectorCount,
            label = "CosmicISO",
        )
        val exFat = ExFatFileSystem(device, startSector, sectorCount)

        // Pre-populate an existing user Ventoy config with custom menu_alias
        exFat.ensureDirectory("/ventoy")
        exFat.writeBytes(
            VentoyConfigManager.VENTOY_JSON_PATH,
            """{"menu_alias":[{"image":"/arch.iso","alias":"Arch Linux"}]}""".toByteArray(Charsets.UTF_8),
        )

        val installer = CosmicThemeInstaller(FakeThemeAssetSource())
        assertEquals(CosmicThemeStatus.NotInstalled, installer.inspect(exFat))

        val result = installer.install(exFat, BootThemeVariant.Standard)
        assertEquals(5, result.filesWritten) // 4 assets + ventoy.json
        assertEquals(setOf("menu_alias"), result.preservedConfigKeys)
        assertEquals(CosmicThemeStatus.Installed, installer.inspect(exFat))

        val savedJson = JSONObject(exFat.readText(VentoyConfigManager.VENTOY_JSON_PATH)!!)
        assertTrue(savedJson.has("menu_alias"))
        assertTrue(savedJson.has("theme"))
        assertTrue(exFat.fileExists("/ventoy/themes/cosmiciso/theme.txt"))
        assertTrue(exFat.fileExists("/ventoy/themes/cosmiciso/background.png"))
    }
}
