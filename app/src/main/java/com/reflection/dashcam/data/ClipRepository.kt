package com.reflection.dashcam.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ClipRepository(private val context: Context) {

    val loopDir: File
        get() = File(getRecordingsBaseDir(context), "loop").apply { if (!exists()) mkdirs() }

    val lockedDir: File
        get() = File(getRecordingsBaseDir(context), "locked").apply { if (!exists()) mkdirs() }

    private val fileTimestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun createNewSegmentFile(locked: Boolean = false, timestampMs: Long = System.currentTimeMillis()): File {
        val dir = if (locked) lockedDir else loopDir
        val stamp = fileTimestampFormat.format(Date(timestampMs))
        val prefix = if (locked) "LOCK" else "LOOP"
        return File(dir, "${prefix}_$stamp.mp4")
    }

    fun sidecarFileFor(videoFile: File, ext: String): File {
        val baseName = videoFile.nameWithoutExtension
        return File(videoFile.parentFile, "$baseName.$ext")
    }

    suspend fun listClips(locked: Boolean): List<DashcamClip> = withContext(Dispatchers.IO) {
        val dir = if (locked) lockedDir else loopDir
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) }
            ?: emptyArray()

        files.sortedByDescending { it.lastModified() }.map { file ->
            val srt = sidecarFileFor(file, "srt").takeIf { it.exists() }
            val json = sidecarFileFor(file, "json").takeIf { it.exists() }
            val gpx = sidecarFileFor(file, "gpx").takeIf { it.exists() }
            val durationMs = extractDurationMs(file)
            DashcamClip(
                file = file,
                isLocked = locked,
                timestampMs = file.lastModified(),
                sizeBytes = file.length(),
                durationMs = durationMs,
                srtFile = srt,
                jsonFile = json,
                gpxFile = gpx
            )
        }
    }

    private fun extractDurationMs(file: File): Long {
        if (!file.exists() || file.length() < 1024) return 0L
        return runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            dur
        }.getOrDefault(0L)
    }

    suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val loopFiles = loopDir.listFiles { f -> f.isFile && f.extension.equals("mp4", true) } ?: emptyArray()
        val lockedFiles = lockedDir.listFiles { f -> f.isFile && f.extension.equals("mp4", true) } ?: emptyArray()

        val loopBytes = dirTotalSize(loopDir)
        val lockedBytes = dirTotalSize(lockedDir)

        val stat = runCatching { StatFs(getRecordingsBaseDir(context).absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L

        StorageStats(
            loopUsedBytes = loopBytes,
            lockedUsedBytes = lockedBytes,
            freeSpaceBytes = freeBytes,
            totalSpaceBytes = totalBytes,
            loopClipCount = loopFiles.size,
            lockedClipCount = lockedFiles.size
        )
    }

    private fun dirTotalSize(dir: File): Long {
        return dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    /**
     * Enforces FIFO ring buffer on unlocked loop clips and safety free-space reserve.
     * Never touches files in locked/.
     */
    suspend fun enforceLoopQuota(settings: AppSettings, activeFile: File? = null) = withContext(Dispatchers.IO) {
        val maxLoopBytes = settings.loopQuotaGb.toLong() * 1024L * 1024L * 1024L
        val reserveBytes = settings.safetyReserveGb.toLong() * 1024L * 1024L * 1024L
        val retentionCutoffMs = if (settings.maxRetentionDays > 0) {
            System.currentTimeMillis() - settings.maxRetentionDays.toLong() * 86_400_000L
        } else 0L

        val candidates = loopDir
            .listFiles { f -> f.isFile && f.extension.equals("mp4", true) && f.absolutePath != activeFile?.absolutePath }
            ?.sortedBy { it.lastModified() }
            ?.toMutableList() ?: return@withContext

        // Delete expired clips first
        if (retentionCutoffMs > 0L) {
            val expired = candidates.filter { it.lastModified() < retentionCutoffMs }
            expired.forEach { file ->
                deleteClipWithSidecars(file)
                candidates.remove(file)
            }
        }

        // Enforce quota & safety free-space reserve
        while (candidates.isNotEmpty()) {
            val currentLoopBytes = dirTotalSize(loopDir)
            val freeBytes = runCatching { StatFs(loopDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (currentLoopBytes <= maxLoopBytes && freeBytes >= reserveBytes) break
            val oldest = candidates.removeAt(0)
            deleteClipWithSidecars(oldest)
        }

        // Warn/rotate locked only when locked quota strictly overflows
        val maxLockedBytes = settings.lockedQuotaGb.toLong() * 1024L * 1024L * 1024L
        val lockedCandidates = lockedDir
            .listFiles { f -> f.isFile && f.extension.equals("mp4", true) && f.absolutePath != activeFile?.absolutePath }
            ?.sortedBy { it.lastModified() }
            ?.toMutableList() ?: return@withContext

        while (lockedCandidates.isNotEmpty() && dirTotalSize(lockedDir) > maxLockedBytes) {
            val oldestLocked = lockedCandidates.removeAt(0)
            deleteClipWithSidecars(oldestLocked)
        }
    }

    suspend fun lockClip(clipFile: File): File? = withContext(Dispatchers.IO) {
        if (!clipFile.exists() || clipFile.parentFile?.absolutePath == lockedDir.absolutePath) {
            return@withContext clipFile.takeIf { it.exists() }
        }
        val destName = clipFile.name.replaceFirst("LOOP_", "LOCK_")
        val destFile = File(lockedDir, destName)
        val moved = clipFile.renameTo(destFile) || run {
            clipFile.copyTo(destFile, overwrite = true)
            clipFile.delete()
        }
        if (!moved) return@withContext null

        // Move matching sidecars
        listOf("srt", "json", "gpx").forEach { ext ->
            val srcSide = sidecarFileFor(clipFile, ext)
            if (srcSide.exists()) {
                val dstSide = sidecarFileFor(destFile, ext)
                if (!srcSide.renameTo(dstSide)) {
                    srcSide.copyTo(dstSide, overwrite = true)
                    srcSide.delete()
                }
            }
        }
        destFile
    }

    suspend fun deleteClipWithSidecars(videoFile: File): Boolean = withContext(Dispatchers.IO) {
        listOf("srt", "json", "gpx").forEach { ext ->
            sidecarFileFor(videoFile, ext).takeIf { it.exists() }?.delete()
        }
        videoFile.delete()
    }

    suspend fun clearAllUnlockedClips(): Int = withContext(Dispatchers.IO) {
        val mp4s = loopDir.listFiles { f -> f.isFile && f.extension.equals("mp4", true) } ?: return@withContext 0
        var deleted = 0
        mp4s.forEach {
            if (deleteClipWithSidecars(it)) deleted++
        }
        deleted
    }

    suspend fun exportToGallery(clip: DashcamClip): Uri? = withContext(Dispatchers.IO) {
        if (!clip.file.exists()) return@withContext null
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, clip.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ReflectionDashcam")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        return@withContext runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(clip.file).use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrElse {
            resolver.delete(uri, null, null)
            null
        }
    }
}
