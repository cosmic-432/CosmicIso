package io.github.xntso.vendroid.utils.ktexts

import android.hardware.usb.UsbDevice

fun formatID(id: Int): String = Integer.toHexString(id).padStart(4, '0')

val UsbDevice.vidpid: String
    get() = "${formatID(this.vendorId)}:${formatID(this.productId)}"

val UsbDevice.name: String
    get() {
        val parts = listOfNotNull(
            this.manufacturerName?.trim()?.takeIf { it.isNotEmpty() },
            this.productName?.trim()?.takeIf { it.isNotEmpty() },
        )
        return if (parts.isNotEmpty()) parts.joinToString(" ") else "USB Storage ($vidpid)"
    }
