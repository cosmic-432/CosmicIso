package com.example.cosmiciso

import io.github.xntso.vendroid.ventoy.RawBlockDevice

/**
 * Deterministic in-memory [RawBlockDevice] for verifying Vendroid's partitioning/exFAT formatter
 * and CosmicISO's exFAT reader/writer and GRUB theme installer without hardware dependencies.
 */
class MemoryRawBlockDevice(
    sizeBytes: Int,
    override val blockSize: Int = 512,
) : RawBlockDevice {
    val data = ByteArray(sizeBytes)
    var flushCount: Int = 0
        private set

    override val sizeBytes: Long
        get() = data.size.toLong()

    override fun read(offset: Long, destination: ByteArray, destinationOffset: Int, length: Int) {
        val off = offset.toInt()
        System.arraycopy(data, off, destination, destinationOffset, length)
    }

    override fun write(offset: Long, source: ByteArray, sourceOffset: Int, length: Int) {
        val off = offset.toInt()
        System.arraycopy(source, sourceOffset, data, off, length)
    }

    override fun flush() {
        flushCount++
    }
}
