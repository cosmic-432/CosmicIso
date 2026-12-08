package com.example.cosmiciso.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.cosmiciso.usb.SelectedIsoFile

/**
 * Resolves metadata and persists read URI permissions for files selected through Android's
 * native Storage Access Framework (internal storage, SD cards, and external document providers).
 */
object SafIsoPickerHelper {
    fun resolveSelectedUris(context: Context, uris: List<Uri>): List<SelectedIsoFile> {
        return uris.mapNotNull { uri -> resolveSingleUri(context, uri) }
    }

    fun resolveSingleUri(context: Context, uri: Uri): SelectedIsoFile? {
        val persisted = try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        }

        var displayName: String? = null
        var sizeBytes = -1L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        if (displayName.isNullOrBlank() || sizeBytes < 0L) {
            runCatching {
                val doc = DocumentFile.fromSingleUri(context, uri)
                if (displayName.isNullOrBlank()) {
                    displayName = doc?.name
                }
                if (sizeBytes < 0L) {
                    val len = doc?.length() ?: -1L
                    if (len >= 0L) sizeBytes = len
                }
            }
        }

        if (sizeBytes < 0L) {
            sizeBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
        }

        val finalName = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "boot-image.iso"

        return SelectedIsoFile(
            uriString = uri.toString(),
            displayName = finalName,
            sizeBytes = sizeBytes,
            hasPersistedPermission = persisted,
            providerHint = providerLabelFor(uri.authority),
        )
    }

    private fun providerLabelFor(authority: String?): String = when {
        authority == null -> "Device storage"
        authority.contains("externalstorage") -> "Internal / SD Storage"
        authority.contains("downloads") -> "Downloads"
        authority.contains("drive") -> "Cloud Provider"
        else -> authority.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
}
