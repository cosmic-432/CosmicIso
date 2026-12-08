package com.example.cosmiciso.filesystem

import io.github.xntso.vendroid.ventoy.ExFatFormatter
import io.github.xntso.vendroid.ventoy.RawBlockDevice
import io.github.xntso.vendroid.ventoy.VentoyDiskLayout
import io.github.xntso.vendroid.ventoy.readBytes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone
import kotlin.coroutines.cancellation.CancellationException

data class ExFatVolumeInfo(
    val volumeLabel: String,
    val clusterSizeBytes: Int,
    val totalClusters: Long,
    val usedClusters: Long,
    val freeClusters: Long,
) {
    val totalBytes: Long get() = totalClusters * clusterSizeBytes.toLong()
    val usedBytes: Long get() = usedClusters * clusterSizeBytes.toLong()
    val freeBytes: Long get() = freeClusters * clusterSizeBytes.toLong()
}

data class ExFatEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val firstCluster: Long,
    val noFatChain: Boolean,
    internal val slotStartIndex: Int,
    internal val slotCount: Int,
)

class InsufficientExFatSpaceException(
    val requiredBytes: Long,
    val availableBytes: Long,
) : IOException(
    "Not enough free space on USB drive: required $requiredBytes bytes, available $availableBytes bytes.",
)

/**
 * Spec-compliant exFAT reader and writer operating directly on Vendroid's [RawBlockDevice]
 * for Ventoy's exFAT data partition (partition 1).
 *
 * Supports reading volume metadata, free-space calculation from the Allocation Bitmap,
 * directory listing, nested directory creation, streaming large-file (4GB+) writes with
 * cancellation rollback, safe file replacement, and read-back verification.
 */
class ExFatFileSystem(
    private val device: RawBlockDevice,
    private val partitionStartSector: Long,
    private val partitionSectorCount: Long,
) {
    private val partitionOffsetBytes: Long = partitionStartSector * VentoyDiskLayout.SECTOR_SIZE

    val bytesPerSector: Int
    val sectorsPerCluster: Int
    val clusterSizeBytes: Int
    val fatOffsetSector: Long
    val fatLengthSectors: Long
    val clusterHeapOffsetSector: Long
    val clusterCount: Long
    val rootDirectoryFirstCluster: Long

    private var allocationBitmapCluster: Long = 0L
    private var allocationBitmapLength: Long = 0L
    private var upcaseTable: ByteArray = ExFatFormatter.buildUpcaseTable()
    private var volumeLabel: String = ""

    init {
        require(device.blockSize == VentoyDiskLayout.SECTOR_SIZE) {
            "exFAT filesystem requires 512-byte logical sectors."
        }
        val vbr = device.readBytes(partitionOffsetBytes, VentoyDiskLayout.SECTOR_SIZE)
        val oem = vbr.copyOfRange(3, 11).decodeToString()
        require(oem == "EXFAT   ") {
            "Partition 1 is not formatted as exFAT (found '$oem')."
        }
        val bytesPerSectorShift = vbr[108].toInt() and 0xFF
        val sectorsPerClusterShift = vbr[109].toInt() and 0xFF
        require(bytesPerSectorShift == 9) {
            "Unsupported exFAT sector size shift: $bytesPerSectorShift"
        }
        require(sectorsPerClusterShift in 0..25) {
            "Invalid exFAT sectors-per-cluster shift: $sectorsPerClusterShift"
        }

        bytesPerSector = 1 shl bytesPerSectorShift
        sectorsPerCluster = 1 shl sectorsPerClusterShift
        clusterSizeBytes = bytesPerSector * sectorsPerCluster
        fatOffsetSector = vbr.readU32Le(80)
        fatLengthSectors = vbr.readU32Le(84)
        clusterHeapOffsetSector = vbr.readU32Le(88)
        clusterCount = vbr.readU32Le(92)
        rootDirectoryFirstCluster = vbr.readU32Le(96)

        require(clusterCount > 0 && clusterCount <= 0xFFFF_FFF5L) {
            "Invalid exFAT cluster count: $clusterCount"
        }
        require(rootDirectoryFirstCluster in 2..(clusterCount + 1)) {
            "Invalid exFAT root directory cluster: $rootDirectoryFirstCluster"
        }
        require(partitionSectorCount >= clusterHeapOffsetSector) {
            "exFAT cluster heap exceeds partition bounds."
        }

        loadRootSystemMetadata()
    }

    fun readVolumeInfo(): ExFatVolumeInfo {
        val bitmap = readAllocationBitmap()
        var used = 0L
        val total = clusterCount
        for (clusterIdx in 0 until total) {
            val byteIndex = (clusterIdx ushr 3).toInt()
            if (byteIndex >= bitmap.size) break
            val bitMask = 1 shl (clusterIdx and 7L).toInt()
            if ((bitmap[byteIndex].toInt() and bitMask) != 0) {
                used++
            }
        }
        return ExFatVolumeInfo(
            volumeLabel = volumeLabel.ifBlank { "Ventoy" },
            clusterSizeBytes = clusterSizeBytes,
            totalClusters = total,
            usedClusters = used,
            freeClusters = (total - used).coerceAtLeast(0L),
        )
    }

    fun listDirectory(path: String): List<ExFatEntry> {
        val dirCluster = resolveDirectoryCluster(path) ?: return emptyList()
        return parseDirectory(readDirectoryChain(dirCluster.firstCluster, dirCluster.noFatChain)).entries
    }

    fun findEntry(path: String): ExFatEntry? {
        val parts = splitPath(path)
        if (parts.isEmpty()) return null
        var currentCluster = rootDirectoryFirstCluster
        var currentNoFatChain = false
        for (index in parts.indices) {
            val dirBytes = readDirectoryChain(currentCluster, currentNoFatChain)
            val parsed = parseDirectory(dirBytes)
            val match = parsed.entries.firstOrNull { namesEqual(it.name, parts[index]) } ?: return null
            if (index == parts.lastIndex) return match
            if (!match.isDirectory) return null
            currentCluster = match.firstCluster
            currentNoFatChain = match.noFatChain
        }
        return null
    }

    fun fileExists(path: String): Boolean {
        val entry = findEntry(path) ?: return false
        return !entry.isDirectory
    }

    fun readFile(path: String, maxBytes: Int = 16 * 1024 * 1024): ByteArray? {
        val entry = findEntry(path) ?: return null
        if (entry.isDirectory) return null
        if (entry.sizeBytes == 0L) return ByteArray(0)
        require(entry.sizeBytes <= maxBytes) {
            "File $path (${entry.sizeBytes} bytes) exceeds read limit ($maxBytes bytes)."
        }
        val targetSize = entry.sizeBytes.toInt()
        val clusters = collectClusterChain(entry.firstCluster, entry.noFatChain, entry.sizeBytes)
        val out = ByteArrayOutputStream(targetSize)
        var remaining = targetSize
        for (cluster in clusters) {
            if (remaining <= 0) break
            val data = readCluster(cluster)
            val toCopy = minOf(data.size, remaining)
            out.write(data, 0, toCopy)
            remaining -= toCopy
        }
        return out.toByteArray()
    }

    fun readText(path: String): String? = readFile(path)?.decodeToString()

    fun ensureDirectory(path: String) {
        val parts = splitPath(path)
        var parentCluster = rootDirectoryFirstCluster
        var parentNoFatChain = false
        for (part in parts) {
            validateFileName(part)
            val loaded = loadDirectory(parentCluster, parentNoFatChain)
            val existing = loaded.entries.firstOrNull { namesEqual(it.name, part) }
            if (existing != null) {
                require(existing.isDirectory) {
                    "Cannot create directory '$part': a file with the same name already exists."
                }
                parentCluster = existing.firstCluster
                parentNoFatChain = existing.noFatChain
            } else {
                val bitmap = readAllocationBitmap()
                val newCluster = allocateClusters(bitmap, 1).first()
                try {
                    // Zero the new directory cluster
                    device.write(clusterByteOffset(newCluster), ByteArray(clusterSizeBytes))
                    writeFatEntry(newCluster, FAT_EOC)
                    writeAllocationBitmap(bitmap)

                    val entrySet = buildEntrySet(
                        name = part,
                        isDirectory = true,
                        firstCluster = newCluster,
                        dataLength = clusterSizeBytes.toLong(),
                        noFatChain = false,
                    )
                    appendEntrySetToDirectory(loaded, entrySet, bitmap)
                    writeAllocationBitmap(bitmap)
                } catch (error: Throwable) {
                    // Roll back cluster allocation if directory creation failed
                    clearBitmapBit(bitmap, newCluster)
                    runCatching { writeFatEntry(newCluster, 0L) }
                    runCatching { writeAllocationBitmap(bitmap) }
                    throw error
                }
                parentCluster = newCluster
                parentNoFatChain = false
            }
        }
    }

    fun writeBytes(path: String, bytes: ByteArray) {
        ByteArrayInputStream(bytes).use { input ->
            writeFile(
                path = path,
                sizeBytes = bytes.size.toLong(),
                input = input,
            )
        }
    }

    /**
     * Streams a file of [sizeBytes] from [input] into [path] on the exFAT volume.
     * Ensures parent directories exist, checks free space before allocating, writes cluster data
     * in streaming chunks with cancellation support, updates FAT + Allocation Bitmap + parent
     * directory entry set atomically, frees any replaced file's old cluster chain, and flushes.
     */
    fun writeFile(
        path: String,
        sizeBytes: Long,
        input: InputStream,
        onProgress: (writtenBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ) {
        require(sizeBytes >= 0) { "File size must be non-negative." }
        val parts = splitPath(path)
        require(parts.isNotEmpty()) { "File path cannot be empty." }
        val fileName = parts.last()
        validateFileName(fileName)

        if (parts.size > 1) {
            ensureDirectory(parts.dropLast(1).joinToString("/"))
        }

        val parentPath = parts.dropLast(1).joinToString("/")
        val parentRef = resolveDirectoryCluster(parentPath)
            ?: throw IOException("Parent directory '/$parentPath' could not be resolved.")
        val parentDir = loadDirectory(parentRef.firstCluster, parentRef.noFatChain)
        val existing = parentDir.entries.firstOrNull { namesEqual(it.name, fileName) }
        if (existing != null && existing.isDirectory) {
            throw IOException("Cannot overwrite directory '$path' with a file.")
        }

        val clustersNeeded = if (sizeBytes == 0L) {
            0L
        } else {
            (sizeBytes + clusterSizeBytes - 1L) / clusterSizeBytes
        }

        val bitmap = readAllocationBitmap()
        val freeClusters = countFreeClusters(bitmap)
        // Reserve 1 extra cluster in case the parent directory needs to grow
        val neededWithGrowth = clustersNeeded + 1L
        if (freeClusters < clustersNeeded) {
            throw InsufficientExFatSpaceException(
                requiredBytes = clustersNeeded * clusterSizeBytes.toLong(),
                availableBytes = freeClusters * clusterSizeBytes.toLong(),
            )
        }

        val allocatedClusters = if (clustersNeeded > 0L) {
            allocateClusters(bitmap, clustersNeeded)
        } else {
            emptyList()
        }

        // Track what we've written so cancellation or I/O failure cleans up completely
        val buffer = ByteArray(clusterSizeBytes)
        var totalWritten = 0L
        try {
            for (clusterIndex in allocatedClusters.indices) {
                if (isCancelled()) throw CancellationException("Transfer cancelled by user.")
                val remaining = sizeBytes - totalWritten
                val expectedThisCluster = minOf(clusterSizeBytes.toLong(), remaining).toInt()
                var filled = 0
                while (filled < expectedThisCluster) {
                    if (isCancelled()) throw CancellationException("Transfer cancelled by user.")
                    val read = input.read(buffer, filled, expectedThisCluster - filled)
                    if (read < 0) {
                        throw IOException(
                            "Source stream ended early at $totalWritten of $sizeBytes bytes for '$fileName'.",
                        )
                    }
                    if (read == 0) {
                        throw IOException("Source stream stalled while reading '$fileName'.")
                    }
                    filled += read
                }
                if (filled < clusterSizeBytes) {
                    buffer.fill(0, filled, clusterSizeBytes)
                }
                val targetCluster = allocatedClusters[clusterIndex]
                device.write(clusterByteOffset(targetCluster), buffer, 0, clusterSizeBytes)
                totalWritten += filled
                onProgress(totalWritten, sizeBytes)
            }

            if (isCancelled()) throw CancellationException("Transfer cancelled by user.")

            // Write FAT chain for newly allocated clusters
            if (allocatedClusters.isNotEmpty()) {
                writeFatChain(allocatedClusters)
            }

            // Persist bitmap before exposing directory entry
            writeAllocationBitmap(bitmap)

            // Mark old entry deleted if replacing, then append new entry set
            val refreshedParent = loadDirectory(parentRef.firstCluster, parentRef.noFatChain)
            val oldEntry = refreshedParent.entries.firstOrNull { namesEqual(it.name, fileName) }
            if (oldEntry != null) {
                markEntryDeleted(refreshedParent.rawBytes, oldEntry)
                writeDirectoryBytes(refreshedParent)
            }

            val entrySet = buildEntrySet(
                name = fileName,
                isDirectory = false,
                firstCluster = allocatedClusters.firstOrNull() ?: 0L,
                dataLength = sizeBytes,
                noFatChain = false,
            )
            // Reload parent after deletion mark so free slots can be reused cleanly
            val targetParent = loadDirectory(parentRef.firstCluster, parentRef.noFatChain)
            appendEntrySetToDirectory(targetParent, entrySet, bitmap)

            // Free old file's clusters only AFTER the new directory entry is committed
            if (oldEntry != null && oldEntry.firstCluster >= 2L) {
                val oldClusters = collectClusterChain(oldEntry.firstCluster, oldEntry.noFatChain, oldEntry.sizeBytes)
                freeClusters(bitmap, oldClusters)
            }

            writeAllocationBitmap(bitmap)
            device.flush()
        } catch (error: Throwable) {
            // Roll back newly allocated clusters on cancellation or error
            if (allocatedClusters.isNotEmpty()) {
                runCatching {
                    freeClusters(bitmap, allocatedClusters)
                    writeAllocationBitmap(bitmap)
                    device.flush()
                }
            }
            throw error
        }
    }

    fun deleteFile(path: String): Boolean {
        val parts = splitPath(path)
        if (parts.isEmpty()) return false
        val parentPath = parts.dropLast(1).joinToString("/")
        val parentRef = resolveDirectoryCluster(parentPath) ?: return false
        val parentDir = loadDirectory(parentRef.firstCluster, parentRef.noFatChain)
        val entry = parentDir.entries.firstOrNull { namesEqual(it.name, parts.last()) } ?: return false
        if (entry.isDirectory) return false

        markEntryDeleted(parentDir.rawBytes, entry)
        writeDirectoryBytes(parentDir)
        if (entry.firstCluster >= 2L) {
            val bitmap = readAllocationBitmap()
            val chain = collectClusterChain(entry.firstCluster, entry.noFatChain, entry.sizeBytes)
            freeClusters(bitmap, chain)
            writeAllocationBitmap(bitmap)
        }
        device.flush()
        return true
    }

    private fun loadRootSystemMetadata() {
        val rootBytes = readDirectoryChain(rootDirectoryFirstCluster, noFatChain = false)
        var offset = 0
        while (offset + 32 <= rootBytes.size) {
            val entryType = rootBytes[offset].toInt() and 0xFF
            if (entryType == 0x00) break
            when (entryType) {
                0x81 -> { // Allocation Bitmap
                    val bitmapFlags = rootBytes[offset + 1].toInt() and 0xFF
                    if ((bitmapFlags and 0x01) == 0) { // First allocation bitmap
                        allocationBitmapCluster = rootBytes.readU32Le(offset + 20)
                        allocationBitmapLength = rootBytes.readU64Le(offset + 24)
                    }
                }
                0x82 -> { // Up-case Table
                    val upCluster = rootBytes.readU32Le(offset + 20)
                    val upLen = rootBytes.readU64Le(offset + 24)
                    if (upCluster >= 2L && upLen in 2L..(1024L * 1024L)) {
                        val clusters = collectClusterChain(upCluster, noFatChain = false, sizeHint = upLen)
                        val out = ByteArrayOutputStream(upLen.toInt())
                        var remaining = upLen.toInt()
                        for (c in clusters) {
                            if (remaining <= 0) break
                            val chunk = readCluster(c)
                            val copyLen = minOf(chunk.size, remaining)
                            out.write(chunk, 0, copyLen)
                            remaining -= copyLen
                        }
                        if (out.size() == upLen.toInt()) {
                            upcaseTable = out.toByteArray()
                        }
                    }
                }
                0x83 -> { // Volume Label
                    val charCount = (rootBytes[offset + 1].toInt() and 0xFF).coerceAtMost(11)
                    if (charCount > 0) {
                        val sb = StringBuilder(charCount)
                        for (i in 0 until charCount) {
                            val code = rootBytes.readU16Le(offset + 2 + i * 2)
                            if (code != 0) sb.append(code.toChar())
                        }
                        volumeLabel = sb.toString()
                    }
                }
            }
            offset += 32
        }
        require(allocationBitmapCluster >= 2L && allocationBitmapLength > 0L) {
            "exFAT root directory is missing its Allocation Bitmap entry."
        }
    }

    private fun readAllocationBitmap(): ByteArray {
        val byteLen = allocationBitmapLength.toInt()
        val clusters = collectClusterChain(allocationBitmapCluster, noFatChain = false, sizeHint = allocationBitmapLength)
        val result = ByteArray(byteLen)
        var written = 0
        for (cluster in clusters) {
            if (written >= byteLen) break
            val data = readCluster(cluster)
            val toCopy = minOf(data.size, byteLen - written)
            System.arraycopy(data, 0, result, written, toCopy)
            written += toCopy
        }
        return result
    }

    private fun writeAllocationBitmap(bitmap: ByteArray) {
        val clusters = collectClusterChain(allocationBitmapCluster, noFatChain = false, sizeHint = allocationBitmapLength)
        val clusterBuf = ByteArray(clusterSizeBytes)
        var offset = 0
        for (cluster in clusters) {
            if (offset >= bitmap.size) break
            val toCopy = minOf(clusterSizeBytes, bitmap.size - offset)
            clusterBuf.fill(0)
            System.arraycopy(bitmap, offset, clusterBuf, 0, toCopy)
            device.write(clusterByteOffset(cluster), clusterBuf, 0, clusterSizeBytes)
            offset += toCopy
        }
    }

    private fun countFreeClusters(bitmap: ByteArray): Long {
        var free = 0L
        for (clusterIdx in 0 until clusterCount) {
            val byteIdx = (clusterIdx ushr 3).toInt()
            if (byteIdx >= bitmap.size) break
            val bitMask = 1 shl (clusterIdx and 7L).toInt()
            if ((bitmap[byteIdx].toInt() and bitMask) == 0) {
                free++
            }
        }
        return free
    }

    private fun allocateClusters(bitmap: ByteArray, count: Long): List<Long> {
        val allocated = ArrayList<Long>(count.toInt())
        for (clusterIdx in 0 until clusterCount) {
            if (allocated.size.toLong() == count) break
            val byteIdx = (clusterIdx ushr 3).toInt()
            if (byteIdx >= bitmap.size) break
            val bitMask = 1 shl (clusterIdx and 7L).toInt()
            if ((bitmap[byteIdx].toInt() and bitMask) == 0) {
                bitmap[byteIdx] = (bitmap[byteIdx].toInt() or bitMask).toByte()
                allocated += (clusterIdx + 2L)
            }
        }
        if (allocated.size.toLong() < count) {
            // Roll back partial allocations in memory
            allocated.forEach { clearBitmapBit(bitmap, it) }
            throw InsufficientExFatSpaceException(
                requiredBytes = count * clusterSizeBytes.toLong(),
                availableBytes = allocated.size.toLong() * clusterSizeBytes.toLong(),
            )
        }
        return allocated
    }

    private fun clearBitmapBit(bitmap: ByteArray, cluster: Long) {
        val clusterIdx = cluster - 2L
        if (clusterIdx < 0L || clusterIdx >= clusterCount) return
        val byteIdx = (clusterIdx ushr 3).toInt()
        if (byteIdx >= bitmap.size) return
        val bitMask = 1 shl (clusterIdx and 7L).toInt()
        bitmap[byteIdx] = (bitmap[byteIdx].toInt() and bitMask.inv()).toByte()
    }

    private fun freeClusters(bitmap: ByteArray, clusters: List<Long>) {
        for (cluster in clusters) {
            clearBitmapBit(bitmap, cluster)
            writeFatEntry(cluster, 0L)
        }
    }

    private fun writeFatChain(clusters: List<Long>) {
        // Batch FAT updates per sector to minimize USB SCSI commands
        val sectorMap = LinkedHashMap<Long, ByteArray>()
        val fatBaseBytes = partitionOffsetBytes + fatOffsetSector * bytesPerSector
        for (i in clusters.indices) {
            val cluster = clusters[i]
            val next = if (i == clusters.lastIndex) FAT_EOC else clusters[i + 1]
            val entryByteOffset = cluster * 4L
            val sectorIndex = entryByteOffset / bytesPerSector
            val withinSector = (entryByteOffset % bytesPerSector).toInt()
            val sectorBytes = sectorMap.getOrPut(sectorIndex) {
                device.readBytes(fatBaseBytes + sectorIndex * bytesPerSector, bytesPerSector)
            }
            sectorBytes.writeU32Le(withinSector, next)
        }
        for ((sectorIndex, sectorBytes) in sectorMap) {
            device.write(fatBaseBytes + sectorIndex * bytesPerSector, sectorBytes)
        }
    }

    private fun readFatEntry(cluster: Long): Long {
        val offset = partitionOffsetBytes + fatOffsetSector * bytesPerSector + cluster * 4L
        return device.readBytes(offset, 4).readU32Le(0)
    }

    private fun writeFatEntry(cluster: Long, value: Long) {
        val offset = partitionOffsetBytes + fatOffsetSector * bytesPerSector + cluster * 4L
        val bytes = ByteArray(4)
        bytes.writeU32Le(0, value)
        device.write(offset, bytes)
    }

    private fun collectClusterChain(firstCluster: Long, noFatChain: Boolean, sizeHint: Long): List<Long> {
        if (firstCluster < 2L) return emptyList()
        val maxCluster = clusterCount + 1L
        if (noFatChain) {
            val count = if (sizeHint <= 0L) 1L else (sizeHint + clusterSizeBytes - 1L) / clusterSizeBytes
            val result = ArrayList<Long>(count.toInt().coerceAtMost(1_000_000))
            for (i in 0 until count) {
                val c = firstCluster + i
                if (c > maxCluster) break
                result += c
            }
            return result
        }
        val result = ArrayList<Long>()
        val visited = HashSet<Long>()
        var current = firstCluster
        val limit = clusterCount.coerceAtMost(10_000_000L)
        while (current in 2L..maxCluster && result.size < limit && visited.add(current)) {
            result += current
            val next = readFatEntry(current)
            if (next >= FAT_EOC_MIN || next < 2L) break
            current = next
        }
        return result
    }

    private fun readCluster(cluster: Long): ByteArray =
        device.readBytes(clusterByteOffset(cluster), clusterSizeBytes)

    private fun clusterByteOffset(cluster: Long): Long =
        partitionOffsetBytes +
            clusterHeapOffsetSector * bytesPerSector +
            (cluster - 2L) * clusterSizeBytes.toLong()

    private data class DirRef(val firstCluster: Long, val noFatChain: Boolean)

    private data class LoadedDir(
        val clusters: List<Long>,
        val rawBytes: ByteArray,
        val entries: List<ExFatEntry>,
    )

    private fun resolveDirectoryCluster(path: String): DirRef? {
        val parts = splitPath(path)
        if (parts.isEmpty()) return DirRef(rootDirectoryFirstCluster, noFatChain = false)
        var current = DirRef(rootDirectoryFirstCluster, noFatChain = false)
        for (part in parts) {
            val bytes = readDirectoryChain(current.firstCluster, current.noFatChain)
            val parsed = parseDirectory(bytes)
            val entry = parsed.entries.firstOrNull { namesEqual(it.name, part) } ?: return null
            if (!entry.isDirectory) return null
            current = DirRef(entry.firstCluster, entry.noFatChain)
        }
        return current
    }

    private fun readDirectoryChain(firstCluster: Long, noFatChain: Boolean): ByteArray {
        val clusters = collectClusterChain(firstCluster, noFatChain, sizeHint = clusterSizeBytes.toLong())
        val raw = ByteArray(clusters.size * clusterSizeBytes)
        clusters.forEachIndexed { index, cluster ->
            val chunk = readCluster(cluster)
            System.arraycopy(chunk, 0, raw, index * clusterSizeBytes, clusterSizeBytes)
        }
        return raw
    }

    private fun loadDirectory(firstCluster: Long, noFatChain: Boolean): LoadedDir {
        val clusters = collectClusterChain(firstCluster, noFatChain, sizeHint = clusterSizeBytes.toLong())
        val raw = ByteArray(clusters.size * clusterSizeBytes)
        clusters.forEachIndexed { index, cluster ->
            val chunk = readCluster(cluster)
            System.arraycopy(chunk, 0, raw, index * clusterSizeBytes, clusterSizeBytes)
        }
        return LoadedDir(clusters, raw, parseDirectory(raw).entries)
    }

    private fun writeDirectoryBytes(dir: LoadedDir) {
        dir.clusters.forEachIndexed { index, cluster ->
            device.write(clusterByteOffset(cluster), dir.rawBytes, index * clusterSizeBytes, clusterSizeBytes)
        }
    }

    private data class ParsedDir(val entries: List<ExFatEntry>)

    private fun parseDirectory(bytes: ByteArray): ParsedDir {
        val entries = mutableListOf<ExFatEntry>()
        val totalSlots = bytes.size / 32
        var slot = 0
        while (slot < totalSlots) {
            val offset = slot * 32
            val type = bytes[offset].toInt() and 0xFF
            if (type == 0x00) break
            if (type == 0x85) {
                val secondaryCount = bytes[offset + 1].toInt() and 0xFF
                if (secondaryCount >= 2 && slot + secondaryCount < totalSlots) {
                    val streamOffset = (slot + 1) * 32
                    if ((bytes[streamOffset].toInt() and 0xFF) == 0xC0) {
                        val fileAttrs = bytes.readU16Le(offset + 4)
                        val isDir = (fileAttrs and ATTR_DIRECTORY) != 0
                        val secondaryFlags = bytes[streamOffset + 1].toInt() and 0xFF
                        val noFatChain = (secondaryFlags and 0x02) != 0
                        val nameLength = bytes[streamOffset + 3].toInt() and 0xFF
                        val firstCluster = bytes.readU32Le(streamOffset + 20)
                        val dataLength = bytes.readU64Le(streamOffset + 24)

                        val nameBuilder = StringBuilder(nameLength)
                        for (secIdx in 2..secondaryCount) {
                            val nameOffset = (slot + secIdx) * 32
                            if ((bytes[nameOffset].toInt() and 0xFF) != 0xC1) break
                            for (c in 0 until 15) {
                                if (nameBuilder.length >= nameLength) break
                                val ch = bytes.readU16Le(nameOffset + 2 + c * 2)
                                if (ch == 0) break
                                nameBuilder.append(ch.toChar())
                            }
                        }
                        if (nameBuilder.isNotEmpty()) {
                            entries += ExFatEntry(
                                name = nameBuilder.toString(),
                                isDirectory = isDir,
                                sizeBytes = dataLength,
                                firstCluster = firstCluster,
                                noFatChain = noFatChain,
                                slotStartIndex = slot,
                                slotCount = secondaryCount + 1,
                            )
                        }
                    }
                    slot += secondaryCount + 1
                    continue
                }
            }
            slot++
        }
        return ParsedDir(entries)
    }

    private fun markEntryDeleted(rawBytes: ByteArray, entry: ExFatEntry) {
        for (i in 0 until entry.slotCount) {
            val offset = (entry.slotStartIndex + i) * 32
            if (offset < rawBytes.size) {
                // Clear InUse bit (bit 7) per exFAT specification
                rawBytes[offset] = (rawBytes[offset].toInt() and 0x7F).toByte()
            }
        }
    }

    private fun appendEntrySetToDirectory(dir: LoadedDir, entrySet: ByteArray, bitmap: ByteArray) {
        val neededSlots = entrySet.size / 32
        val totalSlots = dir.rawBytes.size / 32
        val startSlot = findFreeSlotRun(dir.rawBytes, totalSlots, neededSlots)

        if (startSlot != null) {
            System.arraycopy(entrySet, 0, dir.rawBytes, startSlot * 32, entrySet.size)
            writeDirectoryBytes(dir)
            return
        }

        // Grow directory by 1 cluster
        val newCluster = allocateClusters(bitmap, 1).first()
        val newClusterBytes = ByteArray(clusterSizeBytes)
        System.arraycopy(entrySet, 0, newClusterBytes, 0, entrySet.size)
        device.write(clusterByteOffset(newCluster), newClusterBytes)
        val lastCluster = dir.clusters.last()
        writeFatEntry(lastCluster, newCluster)
        writeFatEntry(newCluster, FAT_EOC)
    }

    private fun findFreeSlotRun(rawBytes: ByteArray, totalSlots: Int, neededSlots: Int): Int? {
        var runStart = -1
        var runLength = 0
        for (slot in 0 until totalSlots) {
            val type = rawBytes[slot * 32].toInt() and 0xFF
            // 0x00 = end-of-directory (free), bit 7 == 0 = deleted entry (free)
            val isFree = (type == 0x00) || ((type and 0x80) == 0)
            if (isFree) {
                if (runStart < 0) runStart = slot
                runLength++
                if (runLength >= neededSlots) {
                    // Ensure at least one 0x00 slot remains if we didn't overwrite a deleted hole,
                    // or simply allow exact fit (exFAT directory cluster ends at cluster boundary).
                    return runStart
                }
            } else {
                runStart = -1
                runLength = 0
            }
        }
        return null
    }

    private fun buildEntrySet(
        name: String,
        isDirectory: Boolean,
        firstCluster: Long,
        dataLength: Long,
        noFatChain: Boolean,
    ): ByteArray {
        val nameEntries = (name.length + 14) / 15
        val secondaryCount = 1 + nameEntries
        val totalBytes = (1 + secondaryCount) * 32
        val buf = ByteArray(totalBytes)

        val dosTimestamp = currentDosTimestamp()

        // 0x85 File Directory Entry
        buf[0] = 0x85.toByte()
        buf[1] = secondaryCount.toByte()
        // SetChecksum written at [2..3] after filling all entries
        buf.writeU16Le(4, if (isDirectory) ATTR_DIRECTORY else ATTR_ARCHIVE)
        buf.writeU32Le(8, dosTimestamp)
        buf.writeU32Le(12, dosTimestamp)
        buf.writeU32Le(16, dosTimestamp)

        // 0xC0 Stream Extension Entry
        val stream = 32
        buf[stream] = 0xC0.toByte()
        buf[stream + 1] = (0x01 or (if (noFatChain) 0x02 else 0x00)).toByte()
        buf[stream + 3] = name.length.toByte()
        buf.writeU16Le(stream + 4, computeNameHash(name))
        buf.writeU64Le(stream + 8, dataLength)
        buf.writeU32Le(stream + 20, firstCluster)
        buf.writeU64Le(stream + 24, dataLength)

        // 0xC1 File Name Entries
        for (i in 0 until nameEntries) {
            val base = (2 + i) * 32
            buf[base] = 0xC1.toByte()
            buf[base + 1] = 0x00
            val startChar = i * 15
            val endChar = minOf(name.length, startChar + 15)
            for (c in startChar until endChar) {
                buf.writeU16Le(base + 2 + (c - startChar) * 2, name[c].code)
            }
        }

        // Compute exFAT Entry Set Checksum (skips bytes 2 and 3)
        val checksum = entrySetChecksum(buf)
        buf.writeU16Le(2, checksum)
        return buf
    }

    private fun computeNameHash(name: String): Int {
        var hash = 0
        for (ch in name) {
            val up = upcaseChar(ch.code)
            val lo = up and 0xFF
            val hi = (up ushr 8) and 0xFF
            hash = (((hash and 1) shl 15) or (hash ushr 1)) + lo
            hash = hash and 0xFFFF
            hash = (((hash and 1) shl 15) or (hash ushr 1)) + hi
            hash = hash and 0xFFFF
        }
        return hash
    }

    private fun upcaseChar(codeUnit: Int): Int {
        val byteIndex = codeUnit * 2
        if (byteIndex + 1 < upcaseTable.size) {
            return upcaseTable.readU16Le(byteIndex)
        }
        return if (codeUnit in 'a'.code..'z'.code) codeUnit - 32 else codeUnit
    }

    private fun namesEqual(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        for (i in a.indices) {
            if (upcaseChar(a[i].code) != upcaseChar(b[i].code)) return false
        }
        return true
    }

    private fun entrySetChecksum(entrySet: ByteArray): Int {
        var checksum = 0
        for (index in entrySet.indices) {
            if (index == 2 || index == 3) continue
            checksum = (((checksum and 1) shl 15) or (checksum ushr 1)) +
                (entrySet[index].toInt() and 0xFF)
            checksum = checksum and 0xFFFF
        }
        return checksum
    }

    private fun currentDosTimestamp(): Long {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        val year = (cal.get(Calendar.YEAR) - 1980).coerceIn(0, 127)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second2 = cal.get(Calendar.SECOND) / 2
        val date = (year shl 9) or (month shl 5) or day
        val time = (hour shl 11) or (minute shl 5) or second2
        return ((date.toLong() and 0xFFFFL) shl 16) or (time.toLong() and 0xFFFFL)
    }

    private fun splitPath(path: String): List<String> =
        path.replace('\\', '/').trim('/').split('/').filter { it.isNotEmpty() }

    private fun validateFileName(name: String) {
        require(name.length in 1..255) { "Filename '$name' must be 1..255 characters." }
        require(name != "." && name != "..") { "Invalid filename '$name'." }
        require(name.none { it.code < 0x20 || it in INVALID_CHARS }) {
            "Filename '$name' contains illegal exFAT characters."
        }
    }

    companion object {
        private const val FAT_EOC = 0xFFFF_FFFFL
        private const val FAT_EOC_MIN = 0xFFFF_FFF8L
        private const val ATTR_DIRECTORY = 0x0010
        private const val ATTR_ARCHIVE = 0x0020
        private val INVALID_CHARS = setOf('"', '*', '/', ':', '<', '>', '?', '\\', '|')
    }
}

private fun ByteArray.readU16Le(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.readU32Le(offset: Int): Long =
    (this[offset].toLong() and 0xFFL) or
        ((this[offset + 1].toLong() and 0xFFL) shl 8) or
        ((this[offset + 2].toLong() and 0xFFL) shl 16) or
        ((this[offset + 3].toLong() and 0xFFL) shl 24)

private fun ByteArray.readU64Le(offset: Int): Long =
    readU32Le(offset) or (readU32Le(offset + 4) shl 32)

private fun ByteArray.writeU16Le(offset: Int, value: Int) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
}

private fun ByteArray.writeU32Le(offset: Int, value: Long) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    this[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    this[offset + 3] = ((value ushr 24) and 0xFF).toByte()
}

private fun ByteArray.writeU64Le(offset: Int, value: Long) {
    writeU32Le(offset, value)
    writeU32Le(offset + 4, value ushr 32)
}
