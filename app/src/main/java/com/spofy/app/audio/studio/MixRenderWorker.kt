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
import kotlinx.coroutines.CancellationException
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

        val leadSeconds = inputData.getInt(KEY_LEAD_SECONDS, DualDeckStudioEngine.DEFAULT_EXPORT_LEAD_SECONDS)
            .coerceIn(0, DualDeckStudioEngine.MAX_EXPORT_LEAD_SECONDS)
        val tailSeconds = inputData.getInt(KEY_TAIL_SECONDS, DualDeckStudioEngine.DEFAULT_EXPORT_TAIL_SECONDS)
            .coerceIn(0, DualDeckStudioEngine.MAX_EXPORT_TAIL_SECONDS)
        val deckAId = inputData.getString(KEY_DECK_A_TRACK_ID)
        val deckBId = inputData.getString(KEY_DECK_B_TRACK_ID)
        val chartRegion = inputData.getString(KEY_REGION)?.takeIf { it in setOf("ID", "US", "GLOBAL") } ?: "ID"

        val liveSnap = studio.captureRenderSnapshot()
        val renderSnapshot = if (liveSnap != null &&
            (deckAId.isNullOrBlank() || liveSnap.bufA.track.id == deckAId) &&
            (deckBId.isNullOrBlank() || liveSnap.bufB.track.id == deckBId)
        ) {
            liveSnap
        } else if (!deckAId.isNullOrBlank() && !deckBId.isNullOrBlank()) {
            val trackA = dao.getTrackById(deckAId)
            val trackB = dao.getTrackById(deckBId)
            if (trackA == null || trackB == null) {
                return Result.failure(workDataOf(KEY_ERROR to "Data lagu Deck A/B tidak ditemukan untuk render ulang."))
            }
            val bufA = try {
                studio.decodeTrackForWorker(isDeckA = true, track = trackA, shouldCancel = { isStopped }, region = chartRegion)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return Result.failure(workDataOf(KEY_ERROR to "Gagal memuat ulang Deck A setelah proses restart."))
            }
            val bufB = try {
                studio.decodeTrackForWorker(isDeckA = false, track = trackB, shouldCancel = { isStopped }, region = chartRegion)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return Result.failure(workDataOf(KEY_ERROR to "Gagal memuat ulang Deck B setelah proses restart."))
            }
            val recoveryBase = studio.state.value.copy(
                deckATrack = trackA.copy(
                    durationMs = if (trackA.durationMs > 0L) trackA.durationMs else bufA.durationMs,
                    bpmTenths = bufA.analysis.estimatedBpmTenths,
                    camelotKey = bufA.keyLabel
                ),
                deckBTrack = trackB.copy(
                    durationMs = if (trackB.durationMs > 0L) trackB.durationMs else bufB.durationMs,
                    bpmTenths = bufB.analysis.estimatedBpmTenths,
                    camelotKey = bufB.keyLabel
                ),
                deckABpmTenths = bufA.analysis.estimatedBpmTenths,
                deckBBpmTenths = bufB.analysis.estimatedBpmTenths,
                deckAKeyLabel = bufA.keyLabel,
                deckBKeyLabel = bufB.keyLabel
            )
            DualDeckStudioEngine.OfflineRenderSnapshot(
                bufA = bufA,
                bufB = bufB,
                uiState = studio.normalizeStateForBuffers(recoveryBase, bufA, bufB)
            )
        } else {
            return Result.failure(workDataOf(KEY_ERROR to "Snapshot Deck A/B tidak tersedia."))
        }

        val estDurationMs = studio.estimateExportDurationMs(renderSnapshot, leadSeconds, tailSeconds).coerceAtLeast(3_000L)
        val estBytes = ((estDurationMs / 1000L) * 176_400L) + 44L

        val stat = StatFs(applicationContext.cacheDir.absolutePath)
        val cacheGuard = OfflineCacheManager(applicationContext.cacheDir, dao)
        if (!cacheGuard.hasRenderStorageHeadroom(estBytes, stat.availableBytes)) {
            return Result.failure(workDataOf(KEY_ERROR to "Ruang penyimpanan bebas kurang dari 2.5x perkiraan file hasil."))
        }

        val stagingFile = File(applicationContext.cacheDir, "mix_${UUID.randomUUID()}.wav")
        return try {
            var lastReportedPct = -10
            val renderedDurationMs = studio.renderOfflineMixToWav(
                targetWavFile = stagingFile,
                leadSeconds = leadSeconds,
                tailSeconds = tailSeconds,
                snapshot = renderSnapshot,
                isCancelled = { isStopped }
            ) { progress ->
                val pct = (progress * 100f).toInt().coerceIn(0, 100)
                if (pct == 100 || pct - lastReportedPct >= 4) {
                    lastReportedPct = pct
                    setProgress(workDataOf(KEY_PROGRESS to pct))
                }
            }
            if (isStopped) throw CancellationException("Mix render cancelled")

            val publishedUri = publishToMediaStore(stagingFile, "$cleanName.wav", renderedDurationMs)
            val parsedUri = android.net.Uri.parse(publishedUri)
            val trackId = "mix:${UUID.randomUUID()}"
            try {
                dao.upsertTracks(
                    listOf(
                        TrackEntity(
                            id = trackId,
                            sourceType = SourceType.MIX_EXPORT,
                            externalId = trackId,
                            title = cleanName,
                            artist = "Spofy Studio Mix",
                            album = "Mix Exports",
                            durationMs = renderedDurationMs,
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
            } catch (t: Throwable) {
                runCatching { applicationContext.contentResolver.delete(parsedUri, null, null) }
                throw t
            }
            Result.success(
                workDataOf(
                    KEY_OUTPUT_URI to publishedUri,
                    KEY_DURATION_MS to renderedDurationMs,
                    KEY_EXPORT_FILENAME to cleanName
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(workDataOf(KEY_ERROR to (t.message ?: "Render mix gagal.")))
        } finally {
            stagingFile.delete()
        }
    }

    private fun publishToMediaStore(sourceFile: File, displayName: String, durationMs: Long): String {
        val resolver = applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            if (durationMs > 0L) {
                put(MediaStore.Audio.Media.DURATION, durationMs)
            }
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
                val updatedRows = resolver.update(uri, values, null, null)
                if (updatedRows <= 0) {
                    error("Gagal memfinalisasi berkas output di MediaStore.")
                }
            }
            return uri.toString()
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    companion object {
        const val KEY_EXPORT_FILENAME = "export_filename"
        const val KEY_LEAD_SECONDS = "export_lead_seconds"
        const val KEY_TAIL_SECONDS = "export_tail_seconds"
        const val KEY_DECK_A_TRACK_ID = "deck_a_track_id"
        const val KEY_DECK_B_TRACK_ID = "deck_b_track_id"
        const val KEY_REGION = "chart_region"
        const val KEY_DURATION_MS = "rendered_duration_ms"
        const val KEY_PROGRESS = "render_progress"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_ERROR = "error_message"
    }
}
