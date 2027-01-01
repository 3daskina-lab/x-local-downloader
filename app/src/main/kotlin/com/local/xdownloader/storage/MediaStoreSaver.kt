package com.local.xdownloader.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.local.xdownloader.model.SavedFileResult
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Writes downloaded videos strictly into Movies/XLocalDL using Scoped Storage (MediaStore) on API 29+
 * and public Movies directory with MediaScanner on API 26-28.
 * Never requests MANAGE_EXTERNAL_STORAGE or reads other apps' files.
 */
class MediaStoreSaver(private val context: Context) {

    companion object {
        const val ALBUM_FOLDER = "XLocalDL"
        val RELATIVE_VIDEO_PATH = "${Environment.DIRECTORY_MOVIES}/$ALBUM_FOLDER"
    }

    /**
     * Streams data from [inputStream] into a new MediaStore video item.
     * Automatically cleans up pending/partial files on error or cancellation.
     */
    fun saveVideoStream(
        displayName: String,
        inputStream: InputStream,
        expectedBytes: Long = -1L,
        onBytesWritten: (written: Long, total: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): SavedFileResult {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStoreQ(displayName, inputStream, expectedBytes, onBytesWritten, isCancelled)
        } else {
            saveLegacyPreQ(displayName, inputStream, expectedBytes, onBytesWritten, isCancelled)
        }
    }

    private fun saveWithMediaStoreQ(
        displayName: String,
        inputStream: InputStream,
        expectedBytes: Long,
        onBytesWritten: (Long, Long) -> Unit,
        isCancelled: () -> Boolean
    ): SavedFileResult {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_VIDEO_PATH)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val itemUri: Uri = resolver.insert(collection, values)
            ?: throw IOException("Galeri kaydı oluşturulamadı (MediaStore).")

        var writtenTotal = 0L
        try {
            val out = resolver.openOutputStream(itemUri, "w")
                ?: throw IOException("Video çıkış akışı açılamadı.")

            out.use { outputStream ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                while (true) {
                    if (isCancelled()) {
                        throw InterruptedException("İndirme iptal edildi.")
                    }
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    outputStream.write(buffer, 0, read)
                    writtenTotal += read
                    onBytesWritten(writtenTotal, expectedBytes)
                }
                outputStream.flush()
            }

            val finishValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(itemUri, finishValues, null, null)

            return SavedFileResult(
                contentUri = itemUri.toString(),
                displayName = displayName,
                fileSizeBytes = writtenTotal
            )
        } catch (t: Throwable) {
            try {
                resolver.delete(itemUri, null, null)
            } catch (_: Throwable) {
                // Best effort cleanup
            }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPreQ(
        displayName: String,
        inputStream: InputStream,
        expectedBytes: Long,
        onBytesWritten: (Long, Long) -> Unit,
        isCancelled: () -> Boolean
    ): SavedFileResult {
        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val targetDir = File(moviesDir, ALBUM_FOLDER)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IOException("Hedef klasör oluşturulamadı: ${targetDir.absolutePath}")
        }

        var targetFile = File(targetDir, displayName)
        if (targetFile.exists()) {
            val base = displayName.removeSuffix(".mp4")
            targetFile = File(targetDir, "${base}_${System.currentTimeMillis()}.mp4")
        }

        var writtenTotal = 0L
        try {
            targetFile.outputStream().use { outputStream ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                while (true) {
                    if (isCancelled()) {
                        throw InterruptedException("İndirme iptal edildi.")
                    }
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    outputStream.write(buffer, 0, read)
                    writtenTotal += read
                    onBytesWritten(writtenTotal, expectedBytes)
                }
                outputStream.flush()
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )

            return SavedFileResult(
                contentUri = Uri.fromFile(targetFile).toString(),
                displayName = targetFile.name,
                fileSizeBytes = writtenTotal
            )
        } catch (t: Throwable) {
            if (targetFile.exists()) {
                targetFile.delete()
            }
            throw t
        }
    }
}
