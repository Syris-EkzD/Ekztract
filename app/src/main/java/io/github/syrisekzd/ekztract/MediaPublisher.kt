// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.io.File
import java.util.UUID

internal class MediaPublisher(private val context: Context) {
    private val resolver = context.contentResolver
    private val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val folder = "${Environment.DIRECTORY_MOVIES}/Ekztract/"

    /** Called only before a new service worker starts; no active task can own these rows. */
    fun recover(): Boolean {
        val pending = MediaStore.setIncludePending(collection)
        val ids = mutableListOf<Long>()
        return try {
            resolver.query(
                pending, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.IS_PENDING}=1 AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? " +
                    "AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf(folder, context.packageName, "Ekztract-%"), null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (ids.size >= 100) return false
                    ids += cursor.getLong(0)
                }
            } ?: return false
            ids.map { resolver.delete(ContentUris.withAppendedId(collection, it), null, null) == 1 }.all { it }
        } catch (_: Exception) { false }
    }

    fun publish(file: File, engine: DownloadEngine, progress: (String) -> Unit): Uri {
        val mime = when (file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            else -> error("This video format cannot be published safely.")
        }
        val free = StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes
        check(free >= file.length() + 64_000_000L) { "Not enough free space to save the video." }
        engine.checkActive()
        val name = "Ekztract-${System.currentTimeMillis()}-${UUID.randomUUID()}.${file.extension.lowercase()}"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("Gallery could not create a pending video.")
        var committed = false
        try {
            progress("Saving to gallery…")
            val stream = resolver.openOutputStream(uri, "w") ?: error("Gallery could not open the video.")
            stream.use { output ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        engine.checkActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        copied += count
                        check(copied <= 100_000_000L) { "Video exceeds 100 MB." }
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                    check(copied == file.length()) { "Gallery copy was incomplete." }
                }
            }
            val copiedSize = resolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                ?: error("Gallery could not verify the copied video.")
            check(copiedSize == file.length()) { "Gallery copy size did not match." }
            engine.checkActive()
            committed = engine.commitPublication {
                val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, ready, null, null) == 1
            }
            check(committed) { "Canceled or gallery publication failed." }
            return uri
        } catch (error: Exception) {
            val cleaned = committed || try { resolver.delete(uri, null, null) == 1 } catch (_: Exception) { false }
            throw PublicationProblem(engine.isCanceled(), cleaned, error)
        }
    }
}

internal class PublicationProblem(val canceled: Boolean, val cleanupSucceeded: Boolean, cause: Exception) : Exception(cause)
