package com.example.cosmiciso

import com.example.cosmiciso.filesystem.ExFatFileSystem
import com.example.cosmiciso.filesystem.InsufficientExFatSpaceException
import io.github.xntso.vendroid.ventoy.ExFatFormatter
import io.github.xntso.vendroid.ventoy.VentoyDiskLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.concurrent.CancellationException

class ExFatFileSystemTest {
    private fun createFormattedFs(totalMiB: Int = 16): Pair<MemoryRawBlockDevice, ExFatFileSystem> {
        val diskBytes = totalMiB * 1024 * 1024
        val device = MemoryRawBlockDevice(diskBytes)
        val partitionStartSector = 2048L
        val partitionSectors = (diskBytes / VentoyDiskLayout.SECTOR_SIZE) - partitionStartSector
        ExFatFormatter().format(
            device = device,
            partitionStartSector = partitionStartSector,
            partitionSectorCount = partitionSectors,
            label = "CosmicISO",
        )
        val fs = ExFatFileSystem(device, partitionStartSector, partitionSectors)
        return device to fs
    }

    @Test
    fun `reads volume label and free space from Vendroid-formatted exFAT partition`() {
        val (_, fs) = createFormattedFs(16)
        val info = fs.readVolumeInfo()
        assertEquals("CosmicISO", info.volumeLabel)
        assertTrue(info.totalBytes > 12L * 1024 * 1024)
        assertTrue(info.freeBytes > 12L * 1024 * 1024)
        assertEquals(32 * 1024, info.clusterSizeBytes)
    }

    @Test
    fun `creates nested directories and writes and reads multi-cluster files accurately`() {
        val (device, fs) = createFormattedFs(16)
        fs.ensureDirectory("/ventoy/themes/cosmiciso")

        // 140 KiB spans multiple 32 KiB clusters
        val payload = ByteArray(140 * 1024) { idx -> ((idx * 31 + 17) and 0xFF).toByte() }
        val flushesBefore = device.flushCount

        fs.writeBytes("/ventoy/themes/cosmiciso/background.png", payload)

        assertTrue(device.flushCount > flushesBefore)
        assertTrue(fs.fileExists("/ventoy/themes/cosmiciso/background.png"))
        val readBack = fs.readFile("/ventoy/themes/cosmiciso/background.png")
        assertNotNull(readBack)
        assertArrayEquals(payload, readBack)

        val entries = fs.listDirectory("/ventoy/themes/cosmiciso")
        assertEquals(1, entries.size)
        assertEquals("background.png", entries.first().name)
        assertEquals(payload.size.toLong(), entries.first().sizeBytes)
    }

    @Test
    fun `overwriting a file replaces content and reclaims previous clusters`() {
        val (_, fs) = createFormattedFs(16)
        val initialFree = fs.readVolumeInfo().freeBytes

        val firstPayload = ByteArray(128 * 1024) { 0x41 }
        fs.writeBytes("/ubuntu-test.iso", firstPayload)
        val freeAfterFirst = fs.readVolumeInfo().freeBytes
        assertTrue(freeAfterFirst < initialFree)

        val smallerPayload = ByteArray(32 * 1024) { 0x5A }
        fs.writeBytes("/ubuntu-test.iso", smallerPayload)
        val freeAfterReplace = fs.readVolumeInfo().freeBytes

        assertArrayEquals(smallerPayload, fs.readFile("/ubuntu-test.iso"))
        assertTrue(freeAfterReplace > freeAfterFirst)
    }

    @Test
    fun `rejects file larger than free exFAT space`() {
        val (_, fs) = createFormattedFs(8)
        val tooLarge = ByteArray(16)
        try {
            fs.writeFile(
                path = "/huge.iso",
                sizeBytes = 64L * 1024 * 1024,
                input = ByteArrayInputStream(tooLarge),
            )
            fail("Expected InsufficientExFatSpaceException")
        } catch (_: InsufficientExFatSpaceException) {
            // Expected
        }
        assertFalse(fs.fileExists("/huge.iso"))
    }

    @Test
    fun `cancellation during streaming write rolls back clusters and does not leave corrupt file`() {
        val (_, fs) = createFormattedFs(16)
        val freeBefore = fs.readVolumeInfo().freeBytes
        val payload = ByteArray(256 * 1024) { 0x22 }
        var callbacks = 0

        try {
            fs.writeFile(
                path = "/cancelled.iso",
                sizeBytes = payload.size.toLong(),
                input = ByteArrayInputStream(payload),
                onProgress = { _, _ -> callbacks++ },
                isCancelled = { callbacks >= 2 },
            )
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // Expected
        }

        assertFalse(fs.fileExists("/cancelled.iso"))
        assertEquals(freeBefore, fs.readVolumeInfo().freeBytes)
    }
}
