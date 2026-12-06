package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.RecordedVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OutputRecordingTarget(
    val uri: Uri,
    val displayName: String,
    val pfd: ParcelFileDescriptor,
    val isMediaStorePending: Boolean,
    val legacyFile: File? = null
)

class RecordingStorageRepository(private val context: Context) {

    private val thumbnailCache = object : LruCache<String, Bitmap>(24) {}

    fun generateFileName(): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "TV_REC_${formatter.format(Date())}.mp4"
    }

    fun resolveFolderDisplayName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parts = docId.split(":")
            val suffix = parts.lastOrNull()?.takeIf { it.isNotBlank() }
            val volume = parts.firstOrNull()?.takeIf { it.isNotBlank() }
            when {
                suffix != null && volume != null && volume != "primary" -> "$volume/$suffix"
                suffix != null -> suffix
                else -> treeUri.lastPathSegment ?: "USB / Custom"
            }
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: "USB / Custom"
        }
    }

    fun createOutputTarget(customTreeUriString: String?): OutputRecordingTarget {
        val fileName = generateFileName()

        if (!customTreeUriString.isNullOrBlank()) {
            val treeUri = Uri.parse(customTreeUriString)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "video/mp4",
                fileName
            ) ?: throw IllegalStateException(context.getString(R.string.err_create_folder_file))

            val pfd = context.contentResolver.openFileDescriptor(createdUri, "rw")
                ?: throw IllegalStateException(context.getString(R.string.err_open_folder_file))

            return OutputRecordingTarget(
                uri = createdUri,
                displayName = fileName,
                pfd = pfd,
                isMediaStorePending = false
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/TVRecorder"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: throw IllegalStateException(context.getString(R.string.err_create_mediastore_file))

            val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException(context.getString(R.string.err_open_mediastore_file))

            return OutputRecordingTarget(
                uri = uri,
                displayName = fileName,
                pfd = pfd,
                isMediaStorePending = true
            )
        }

        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "TVRecorder")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, fileName)
        val pfd = ParcelFileDescriptor.open(
            file,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE
        )
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return OutputRecordingTarget(
            uri = contentUri,
            displayName = fileName,
            pfd = pfd,
            isMediaStorePending = false,
            legacyFile = file
        )
    }

    fun finalizeOutputTarget(target: OutputRecordingTarget, deleteIfFailed: Boolean = false) {
        try {
            target.pfd.close()
        } catch (_: Exception) {
        }

        if (deleteIfFailed) {
            try {
                if (target.legacyFile != null) {
                    target.legacyFile.delete()
                } else {
                    context.contentResolver.delete(target.uri, null, null)
                }
            } catch (_: Exception) {
            }
            return
        }

        if (target.isMediaStorePending && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            try {
                context.contentResolver.update(target.uri, values, null, null)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun loadRecordings(customTreeUriString: String?): List<RecordedVideo> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<RecordedVideo>()

            if (!customTreeUriString.isNullOrBlank()) {
                results += querySafTreeRecordings(Uri.parse(customTreeUriString))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                results += queryMediaStoreRecordings()
            } else {
                results += queryLegacyAppFolderRecordings()
            }

            results.distinctBy { it.uri.toString() }
                .sortedByDescending { it.dateAddedSeconds }
        }

    private fun querySafTreeRecordings(treeUri: Uri): List<RecordedVideo> {
        val list = mutableListOf<RecordedVideo>()
        val folderName = resolveFolderDisplayName(treeUri)
        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "video.mp4" else "video.mp4"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    if (!mime.startsWith("video/") && !name.endsWith(".mp4", ignoreCase = true)) {
                        continue
                    }
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (size <= 0L) continue
                    val modMs = if (modCol >= 0) cursor.getLong(modCol) else System.currentTimeMillis()
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val meta = extractVideoMetadata(docUri)
                    list += RecordedVideo(
                        id = docUri.toString(),
                        uri = docUri,
                        displayName = name,
                        durationMs = meta.first,
                        sizeBytes = size,
                        dateAddedSeconds = modMs / 1000L,
                        width = meta.second,
                        height = meta.third,
                        folderLabel = folderName,
                        isFromTreeUri = true
                    )
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun queryMediaStoreRecordings(): List<RecordedVideo> {
        val list = mutableListOf<RecordedVideo>()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return list
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0"
        val selectionArgs = arrayOf("%TVRecorder%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    list += RecordedVideo(
                        id = uri.toString(),
                        uri = uri,
                        displayName = cursor.getString(nameCol) ?: "TV_REC.mp4",
                        durationMs = cursor.getLong(durCol),
                        sizeBytes = size,
                        dateAddedSeconds = cursor.getLong(dateCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol),
                        folderLabel = "Movies/TVRecorder",
                        isFromTreeUri = false
                    )
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun queryLegacyAppFolderRecordings(): List<RecordedVideo> {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "TVRecorder")
        if (!dir.exists()) return emptyList()
        return dir.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) && file.length() > 0 }
            ?.map { file ->
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val meta = extractVideoMetadata(uri)
                RecordedVideo(
                    id = uri.toString(),
                    uri = uri,
                    displayName = file.name,
                    durationMs = meta.first,
                    sizeBytes = file.length(),
                    dateAddedSeconds = file.lastModified() / 1000L,
                    width = meta.second,
                    height = meta.third,
                    folderLabel = "Movies/TVRecorder",
                    isFromTreeUri = false
                )
            } ?: emptyList()
    }

    private fun extractVideoMetadata(uri: Uri): Triple<Long, Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            Triple(duration, width, height)
        } catch (_: Exception) {
            Triple(0L, 0, 0)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        thumbnailCache.get(key)?.let { return@withContext it }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            if (frame != null) {
                thumbnailCache.put(key, frame)
            }
            frame
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun deleteRecording(video: RecordedVideo): Boolean = withContext(Dispatchers.IO) {
        try {
            thumbnailCache.remove(video.uri.toString())
            if (video.isFromTreeUri) {
                DocumentsContract.deleteDocument(context.contentResolver, video.uri)
            } else {
                val deletedRows = context.contentResolver.delete(video.uri, null, null)
                if (deletedRows > 0) {
                    true
                } else {
                    val legacyDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "TVRecorder")
                    val candidate = File(legacyDir, video.displayName)
                    candidate.exists() && candidate.delete()
                }
            }
        } catch (_: Exception) {
            false
        }
    }
}
