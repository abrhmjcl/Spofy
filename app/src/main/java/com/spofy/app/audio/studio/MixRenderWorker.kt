package com.spofy.app.audio.studio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.spofy.app.SpofyApplication
import com.spofy.app.data.cache.FilenameValidationResult
import com.spofy.app.data.cache.OfflineCacheManager
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import java.io.File
import java.util.UUID

class MixRenderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val rawName = inputData.getString(KEY_EXPORT_FILENAME).orEmpty()
        val validation = OfflineCacheManager.validateExportFilename(rawName)
        if (validation is FilenameValidationResult.Invalid) {
            return Result.failure(workDataOf(KEY_ERROR to "${validation.code}: ${validation.message}"))
        }
        val cleanName = (validation as FilenameValidationResult.Valid).sanitizedName

        val app = applicationContext as SpofyApplication
        val studio = app.container.studioEngine
        val dao = app.container.dao

        val state = studio.state.value
        val durA = state.deckATrack?.durationMs ?: 0L
        val durB = state.deckBTrack?.durationMs ?: 0L
        val estBytes = maxOf(durA, durB).coerceAtLeast(30_000L) / 1000L * 176_400L

        val stat = StatFs(applicationContext.cacheDir.absolutePath)
        val cacheGuard = OfflineCacheManager(applicationContext.cacheDir, dao)
        if (!cacheGuard.hasRenderStorageHeadroom(estBytes, stat.availableBytes)) {
            return Result.failure(workDataOf(KEY_ERROR to "Ruang penyimpanan bebas kurang dari 2.5x perkiraan file hasil."))
        }

        val stagingFile = File(applicationContext.cacheDir, "mix_${UUID.randomUUID()}.wav")
        return try {
            studio.renderOfflineMixToWav(stagingFile) { progress ->
                setProgressAsync(workDataOf(KEY_PROGRESS to (progress * 100f).toInt()))
            }

            val publishedUri = publishToMediaStore(stagingFile, "$cleanName.wav")
            val trackId = "mix:${UUID.randomUUID()}"
            dao.upsertTracks(
                listOf(
                    TrackEntity(
                        id = trackId,
                        sourceType = SourceType.MIX_EXPORT,
                        externalId = trackId,
                        title = cleanName,
                        artist = "Spofy Studio Mix",
                        album = "Mix Exports",
                        durationMs = maxOf(durA, durB),
                        codec = "WAV",
                        sampleRateHz = DualDeckStudioEngine.TARGET_SAMPLE_RATE,
                        bitDepth = 16,
                        bitrateKbps = 1411,
                        isLossless = true,
                        streamOrUri = publishedUri,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            )
            Result.success(workDataOf(KEY_OUTPUT_URI to publishedUri))
        } catch (t: Throwable) {
            Result.failure(workDataOf(KEY_ERROR to (t.message ?: "Render mix gagal.")))
        } finally {
            stagingFile.delete()
        }
    }

    private fun publishToMediaStore(sourceFile: File, displayName: String): String {
        val resolver = applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Spofy")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Tidak dapat membuat berkas output di MediaStore Music/Spofy.")

        try {
            val out = resolver.openOutputStream(uri)
                ?: error("Stream output MediaStore tidak tersedia.")
            out.use { stream ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(stream)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            return uri.toString()
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    companion object {
        const val KEY_EXPORT_FILENAME = "export_filename"
        const val KEY_PROGRESS = "render_progress"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_ERROR = "error_message"
    }
}
