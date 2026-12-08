/*
 * Adapted from Vendroid (https://github.com/xntsO/Vendroid), GNU GPLv3.
 * Preserves Vendroid's fatal/recoverable USB & Ventoy exception hierarchy.
 */
package io.github.xntso.vendroid.utils.exception

import android.content.Context
import io.github.xntso.vendroid.utils.exception.base.FatalException
import io.github.xntso.vendroid.utils.exception.base.RecoverableException
import kotlinx.parcelize.Parcelize

@Parcelize
class InitException(
    override val message: String = "USB mass storage initialization failed.",
    override val cause: Throwable? = null,
) : RecoverableException(message, cause) {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class MissingPermissionException :
    RecoverableException("USB permission was not granted for the selected drive.") {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class WriteProtectedException :
    FatalException("This USB drive or card is write-protected. Unlock it and try again.") {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class NoMediaInsertedException :
    FatalException("No storage media is inserted in the selected USB slot.") {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class MediaChangedException :
    FatalException("The USB storage medium changed or was swapped mid-operation. Operation aborted safely.") {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class UsbCommunicationException(
    override val cause: Throwable? = null,
) : RecoverableException(
    cause?.message?.takeIf { it.isNotBlank() } ?: "USB communication error. Reconnect the drive and retry.",
    cause,
) {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class VentoyVerificationFailedException(
    val byteOffset: Long,
) : FatalException("Verification failed at byte offset $byteOffset. The drive may have disconnected or rejected writes.") {
    override fun getUiMessage(context: Context): String = message
}

@Parcelize
class VentoyClearVerificationFailedException(
    val detail: String,
) : FatalException("Clear Ventoy verification failed: $detail") {
    override fun getUiMessage(context: Context): String = message
}
