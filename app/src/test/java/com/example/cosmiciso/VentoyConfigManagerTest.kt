package com.example.cosmiciso

import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.theme.VentoyConfigManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VentoyConfigManagerTest {

    @Test
    fun `creates valid ventoy json from scratch with Standard variant primary`() {
        val result = VentoyConfigManager.mergeCosmicThemeConfig(
            existingJson = null,
            variant = BootThemeVariant.Standard,
        )
        assertTrue(result.preservedTopLevelKeys.isEmpty())

        val root = JSONObject(result.jsonText)
        val theme = root.getJSONObject("theme")
        val files = theme.getJSONArray("file")
        assertEquals(VentoyConfigManager.DEFAULT_THEME_FILE, files.getString(0))
        assertEquals(VentoyConfigManager.COMPACT_THEME_FILE, files.getString(1))
        assertEquals("GUI", theme.getString("display_mode"))
        assertEquals("max", theme.getString("gfxmode"))
    }

    @Test
    fun `merges theme without disturbing existing Ventoy plugin sections`() {
        val existing = """
            {
              "control": [
                { "VTOY_DEFAULT_MENU_MODE": "0" }
              ],
              "persistence": [
                { "image": "/ubuntu.iso", "backend": "/persistence/ubuntu.dat" }
              ],
              "menu_alias": [
                { "image": "/ubuntu.iso", "alias": "Ubuntu 24.04 LTS" }
              ],
              "theme": {
                "fonts": [
                  "/ventoy/themes/custom/myfont.pf2"
                ]
              }
            }
        """.trimIndent()

        val result = VentoyConfigManager.mergeCosmicThemeConfig(
            existingJson = existing,
            variant = BootThemeVariant.Compact,
        )

        assertEquals(setOf("control", "persistence", "menu_alias"), result.preservedTopLevelKeys)

        val root = JSONObject(result.jsonText)
        assertTrue(root.has("control"))
        assertTrue(root.has("persistence"))
        assertTrue(root.has("menu_alias"))
        val theme = root.getJSONObject("theme")
        assertEquals(VentoyConfigManager.COMPACT_THEME_FILE, theme.getJSONArray("file").getString(0))
        assertEquals("/ventoy/themes/custom/myfont.pf2", theme.getJSONArray("fonts").getString(0))
    }

    @Test
    fun `refuses to silently overwrite malformed ventoy json`() {
        try {
            VentoyConfigManager.mergeCosmicThemeConfig("{ invalid json")
            fail("Expected IllegalArgumentException for malformed JSON")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun `inspectStatus accurately classifies Installed, Custom, Invalid, and NotInstalled`() {
        val valid = VentoyConfigManager.mergeCosmicThemeConfig(null).jsonText
        assertEquals(CosmicThemeStatus.Installed, VentoyConfigManager.inspectStatus(valid, themeFileExists = true))
        assertEquals(CosmicThemeStatus.NotInstalled, VentoyConfigManager.inspectStatus(valid, themeFileExists = false))
        assertEquals(CosmicThemeStatus.InvalidConfig, VentoyConfigManager.inspectStatus("{ broken", themeFileExists = true))
        assertEquals(
            CosmicThemeStatus.CustomThemeConfigured,
            VentoyConfigManager.inspectStatus("""{"theme":{"file":"/ventoy/themes/other/theme.txt"}}""", themeFileExists = true),
        )
    }
}
