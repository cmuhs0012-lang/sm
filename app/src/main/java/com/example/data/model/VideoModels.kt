package com.example.data.model

data class VideoItem(
    val id: Long,
    val title: String,
    val displayName: String,
    val uri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val folderName: String,
    val folderId: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0
) {
    val formatLabel: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase()
            return when {
                ext in listOf("MP4", "MKV", "AVI", "WEBM") -> ext
                mimeType.contains("matroska", ignoreCase = true) -> "MKV"
                mimeType.contains("webm", ignoreCase = true) -> "WEBM"
                mimeType.contains("avi", ignoreCase = true) || mimeType.contains("msvideo", ignoreCase = true) -> "AVI"
                else -> "MP4"
            }
        }

    val resolutionLabel: String
        get() = when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1440 || width >= 2560 -> "2K"
            height >= 1080 || width >= 1920 -> "1080p"
            height >= 720 || width >= 1280 -> "720p"
            height > 0 -> "${height}p"
            else -> ""
        }
}

data class VideoFolder(
    val folderId: String,
    val name: String,
    val videoCount: Int,
    val totalDurationMs: Long,
    val thumbnailUri: String?
)

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom");

    fun next(): AspectRatioMode = when (this) {
        FIT -> FILL
        FILL -> ZOOM
        ZOOM -> FIT
    }
}

enum class SortOrder(val label: String) {
    DATE_DESC("Newest"),
    NAME_ASC("Name A-Z"),
    DURATION_DESC("Longest"),
    SIZE_DESC("Largest")
}
