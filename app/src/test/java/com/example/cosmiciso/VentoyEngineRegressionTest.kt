package com.example.cosmiciso

import com.example.cosmiciso.filesystem.ExFatFileSystem
import com.example.cosmiciso.theme.BootThemeVariant
import com.example.cosmiciso.theme.CosmicThemeInstaller
import com.example.cosmiciso.theme.CosmicThemeStatus
import com.example.cosmiciso.theme.ThemeAssetSource
import com.example.cosmiciso.theme.VentoyConfigManager
import io.github.xntso.vendroid.ventoy.VentoyCleaner
import io.github.xntso.vendroid.ventoy.VentoyClearMode
import io.github.xntso.vendroid.ventoy.VentoyClearOptions
import io.github.xntso.vendroid.ventoy.VentoyDiskLayout
import io.github.xntso.vendroid.ventoy.VentoyDiskScanner
import io.github.xntso.vendroid.ventoy.VentoyInstallOptions
import io.github.xntso.vendroid.ventoy.VentoyInstaller
import io.github.xntso.vendroid.ventoy.VentoyPartitionStyle
import io.github.xntso.vendroid.ventoy.VentoyPayload
import io.github.xntso.vendroid.ventoy.VentoyVersion
import io.github.xntso.vendroid.ventoy.VentoyVersionRelation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

class VentoyEngineRegressionTest {

    @Test
    fun `VentoyVersion compares semantic versions accurately`() {
        assertEquals(VentoyVersionRelation.Older, VentoyVersion.compare("1.1.05", "1.1.18"))
        assertEquals(VentoyVersionRelation.Same, VentoyVersion.compare("1.1.18", "1.1.18"))
        assertEquals(VentoyVersionRelation.Newer, VentoyVersion.compare("1.2.00", "1.1.18"))
        assertEquals(VentoyVersionRelation.Unknown, VentoyVersion.compare("custom", "1.1.18"))
    }

    @Test
    fun `VentoyDiskLayout plans MBR and GPT partition bounds within disk capacity`() {
        val diskBytes = 32L * 1024 * 1024 * 1024
        val mbrPlan = VentoyDiskLayout.plan(
            diskSizeBytes = diskBytes,
            blockSize = VentoyDiskLayout.SECTOR_SIZE,
            payloadVersion = "1.1.18",
            reservedSpaceBytes = 0L,
            partitionStyle = VentoyPartitionStyle.Mbr,
        )
        assertEquals(2048L, mbrPlan.partition1StartSector)
        assertTrue(mbrPlan.partition1SectorCount > 0L)
        assertEquals(VentoyDiskLayout.PARTITION2_SECTOR_COUNT, mbrPlan.partition2SectorCount)

        val gptPlan = VentoyDiskLayout.plan(
            diskSizeBytes = diskBytes,
            blockSize = VentoyDiskLayout.SECTOR_SIZE,
            payloadVersion = "1.1.18",
            reservedSpaceBytes = 0L,
            partitionStyle = VentoyPartitionStyle.Gpt,
        )
        assertEquals(2048L, gptPlan.partition1StartSector)
        assertTrue(gptPlan.partition2EndSector < diskBytes / VentoyDiskLayout.SECTOR_SIZE)
    }

    @Test
    fun `VentoyCleaner refuses to wipe a drive without an existing Ventoy installation`() {
        val device = MemoryRawBlockDevice(64 * 1024 * 1024)
        try {
            VentoyCleaner().clear(
                device = device,
                options = VentoyClearOptions(
                    mode = VentoyClearMode.Unallocated,
                    label = "USB",
                    allowLargeDrives = true,
                ),
            )
            fail("Expected VentoyCleaner to refuse clearing a non-Ventoy disk")
        } catch (_: IllegalStateException) {
            // Expected safety refusal
        }
    }

    @Test
    fun `full lifecycle installs real Ventoy 1_1_18 payload, CosmicISO GRUB theme, ISO file, and clears cleanly`() {
        val payloadDir = locateAssetDir("ventoy_payload")
        val themeDir = locateAssetDir("cosmiciso_theme")
        val scratchDir = Files.createTempDirectory("cosmiciso-test-scratch").toFile()

        try {
            val payload = VentoyPayload.fromDirectory(payloadDir)
            payload.validate()

            // 64 MiB virtual USB drive (enough for 32 MiB VTOYEFI + ~30 MiB exFAT data partition)
            val device = MemoryRawBlockDevice(64 * 1024 * 1024)

            val installer = VentoyInstaller(payload = payload, scratchDir = scratchDir)
            val plan = installer.install(
                device = device,
                options = VentoyInstallOptions(
                    forceInstall = false,
                    label = "CosmicISO",
                    partitionStyle = VentoyPartitionStyle.Mbr,
                    secureBoot = true,
                ),
            )

            // 1. Verify Vendroid scanner recognizes the installed Ventoy 1.1.18 disk
            val scanner = VentoyDiskScanner()
            val scanned = scanner.scan(device)
            assertNotNull("Expected scanner to detect Ventoy installation", scanned)
            assertEquals("1.1.18", scanned!!.installedVersion)
            assertEquals(VentoyPartitionStyle.Mbr, scanned.partitionStyle)
            assertEquals(true, scanned.secureBootEnabled)

            // 2. Mount exFAT data partition, install real bundled CosmicISO GRUB theme + copy an ISO
            val exFat = ExFatFileSystem(device, plan.partition1StartSector, plan.partition1SectorCount)
            val dirThemeSource = object : ThemeAssetSource {
                override fun listFiles(): List<String> =
                    themeDir.listFiles()?.filter { it.isFile }?.map { it.name }?.sorted().orEmpty()
                override fun readFile(name: String): ByteArray = File(themeDir, name).readBytes()
            }
            val themeInstaller = CosmicThemeInstaller(dirThemeSource)
            val themeResult = themeInstaller.install(exFat, BootThemeVariant.Standard)

            assertTrue(themeResult.filesWritten >= 30)
            assertEquals(CosmicThemeStatus.Installed, themeInstaller.inspect(exFat))
            assertTrue(exFat.fileExists(VentoyConfigManager.DEFAULT_THEME_FILE))
            assertTrue(exFat.fileExists(VentoyConfigManager.VENTOY_JSON_PATH))

            val isoContent = ByteArray(96 * 1024) { idx -> (idx and 0xFF).toByte() }
            exFat.writeBytes("/cosmic-live-test.iso", isoContent)
            assertTrue(exFat.fileExists("/cosmic-live-test.iso"))

            // 3. Clear Ventoy and verify scanner sees a clean unallocated disk
            VentoyCleaner().clear(
                device = device,
                options = VentoyClearOptions(
                    mode = VentoyClearMode.Unallocated,
                    label = "USB",
                    allowLargeDrives = true,
                ),
            )
            assertNull(scanner.scan(device))
            assertFalse(scanner.hasAnyPartition(device))
        } finally {
            scratchDir.deleteRecursively()
        }
    }

    private fun locateAssetDir(folderName: String): File {
        val candidates = listOf(
            File("src/main/assets/$folderName"),
            File("app/src/main/assets/$folderName"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate asset directory $folderName from ${File(".").absolutePath}")
    }
}
