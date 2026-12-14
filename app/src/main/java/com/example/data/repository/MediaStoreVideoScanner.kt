package com.example.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.model.VideoFolder
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreVideoScanner(private val context: Context) {

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm")
        private val SUPPORTED_MIME_TYPES = setOf(
            "video/mp4",
            "video/x-matroska",
            "video/matroska",
            "video/avi",
            "video/x-msvideo",
            "video/msvideo",
            "video/webm"
        )
    }

    suspend fun scanVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(displayNameCol) ?: "video_$id.mp4"
                    val mimeType = cursor.getString(mimeCol) ?: ""
                    val ext = displayName.substringAfterLast('.', "").lowercase()

                    if (ext !in SUPPORTED_EXTENSIONS && mimeType.lowercase() !in SUPPORTED_MIME_TYPES) {
                        continue
                    }

                    val sizeBytes = cursor.getLong(sizeCol)
                    if (sizeBytes <= 0L) continue

                    val rawTitle = cursor.getString(titleCol)
                    val title = if (!rawTitle.isNullOrBlank()) {
                        rawTitle
                    } else {
                        displayName.substringBeforeLast('.')
                    }
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val dateAddedSec = cursor.getLong(dateAddedCol)
                    val folderName = if (bucketNameCol >= 0) {
                        cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Device Storage"
                    } else {
                        "Device Storage"
                    }
                    val folderId = if (bucketIdCol >= 0) {
                        cursor.getString(bucketIdCol) ?: folderName
                    } else {
                        folderName
                    }
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    videos.add(
                        VideoItem(
                            id = id,
                            title = title,
                            displayName = displayName,
                            uri = contentUri,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            dateAddedSec = dateAddedSec,
                            folderName = folderName,
                            folderId = folderId,
                            mimeType = mimeType.ifBlank { "video/mp4" },
                            width = width,
                            height = height
                        )
                    )
                }
            }
        }
        videos
    }

    fun groupIntoFolders(videos: List<VideoItem>): List<VideoFolder> {
        return videos
            .groupBy { it.folderId }
            .map { (folderId, items) ->
                VideoFolder(
                    folderId = folderId,
                    name = items.first().folderName,
                    videoCount = items.size,
                    totalDurationMs = items.sumOf { it.durationMs },
                    thumbnailUri = items.firstOrNull()?.uri
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun resolvePickedVideo(uri: Uri): VideoItem? = withContext(Dispatchers.IO) {
        var displayName = "Picked Video"
        var sizeBytes = 0L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        var durationMs = 0L
        var width = 0
        var height = 0
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            retriever.release()
        }

        val mimeType = context.contentResolver.getType(uri) ?: "video/mp4"
        VideoItem(
            id = uri.toString().hashCode().toLong(),
            title = displayName.substringBeforeLast('.'),
            displayName = displayName,
            uri = uri.toString(),
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            folderName = "External File",
            folderId = "external_picked",
            mimeType = mimeType,
            width = width,
            height = height
        )
    }
}
