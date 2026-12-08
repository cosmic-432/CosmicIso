package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.cosmiciso.theme.AndroidThemeAssetSource
import com.example.cosmiciso.theme.CosmicThemeInstaller
import io.github.xntso.vendroid.ventoy.VentoyPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and bundled Ventoy payload pass SHA-256 integrity checks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CosmicISO", context.getString(R.string.app_name))

        val payload = VentoyPayload.fromAssets(context.assets)
        payload.validate()
        assertEquals(BuildConfig.VENTOY_VERSION, payload.version)
        assertTrue(payload.bootImage().isNotEmpty())
    }

    @Test
    fun `bundled CosmicISO GRUB boot theme assets include valid theme definitions and PNGs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = AndroidThemeAssetSource(context.assets)
        val files = source.listFiles()

        assertTrue("Expected theme.txt in cosmiciso_theme assets", files.contains("theme.txt"))
        assertTrue("Expected theme_compact.txt in cosmiciso_theme assets", files.contains("theme_compact.txt"))
        assertTrue("Expected background.png in cosmiciso_theme assets", files.contains("background.png"))
        assertTrue("Expected logo.png in cosmiciso_theme assets", files.contains("logo.png"))

        val themeTxt = String(source.readFile("theme.txt"), Charsets.UTF_8)
        assertTrue(themeTxt.contains("#050609"))
        assertTrue(themeTxt.contains("+ boot_menu"))
        assertTrue(themeTxt.contains("@VTOY_HOTKEY_TIP@"))
    }

    @Test
    fun `bundled GPL-3_0 and NOTICE license files are packaged in assets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gpl = context.assets.open("licenses/GPL-3.0.txt").bufferedReader().use { it.readText() }
        val notice = context.assets.open("licenses/NOTICE.txt").bufferedReader().use { it.readText() }

        assertTrue(gpl.contains("GNU GENERAL PUBLIC LICENSE"))
        assertTrue(notice.contains("Vendroid"))
        assertTrue(notice.contains("NOT an official Ventoy product"))
    }
}
