package com.spofy.app.data.local

import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.spofy.app.core.security.SecurityGuard
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SpofyDao
import com.spofy.app.data.db.TrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

class LocalMediaScanner(
    private val context: Context,
    private val dao: SpofyDao
) {
    suspend fun scanMediaStore(): Int = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val batch = mutableListOf<TrackEntity>()
        var total = 0
        val now = System.currentTimeMillis()

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                if (idCol < 0) return@use

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val durationMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    if (durationMs in 1L..2_999L) continue

                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val probe = probeAudioFormat(uri, mime)
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val artworkUri = if (albumId > 0L) {
                        "content://media/external/audio/albumart/$albumId"
                    } else {
                        null
                    }
                    val externalId = sha256Short(uri.toString())
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""

                    batch.add(
                        TrackEntity(
                            id = "local:$externalId",
                            sourceType = SourceType.LOCAL_SAF,
                            externalId = externalId,
                            title = rawTitle?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                                ?: "Unknown Title",
                            artist = rawArtist?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                                ?: "Unknown Artist",
                            album = rawAlbum,
                            durationMs = durationMs,
                            codec = probe.codec,
                            sampleRateHz = probe.sampleRateHz,
                            bitDepth = probe.bitDepth,
                            bitrateKbps = probe.bitrateKbps,
                            isLossless = probe.isLossless,
                            streamOrUri = uri.toString(),
                            artworkUri = artworkUri,
                            updatedAtMs = now
                        )
                    )
                    total++
                    if (batch.size >= 50) {
                        dao.upsertTracksPreservingMeta(batch.toList())
                        batch.clear()
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            throw se
        } catch (_: Throwable) {
            // Leave already-flushed tracks intact on partial MediaStore read errors
        }
        if (batch.isNotEmpty()) {
            dao.upsertTracksPreservingMeta(batch.toList())
        }
        total
    }

    suspend fun scanSafTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        if (!SecurityGuard.isAllowedStreamUri(treeUri.toString())) {
            throw SecurityException("Penyedia folder ini tidak didukung untuk pemutaran aman.")
        }
        val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?: return@withContext 0
        val batch = mutableListOf<TrackEntity>()
        val pendingDirs = ArrayDeque<DocumentFile>().apply { addLast(root) }
        val visitedDirUris = mutableSetOf<String>(root.uri.toString())
        var total = 0
        val now = System.currentTimeMillis()

        while (pendingDirs.isNotEmpty()) {
            val dir = pendingDirs.removeFirst()
            val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
            for (file in children) {
                val isDir = runCatching { file.isDirectory }.getOrDefault(false)
                if (isDir) {
                    val uriKey = file.uri.toString()
                    if (visitedDirUris.size < 500 && visitedDirUris.add(uriKey)) {
                        pendingDirs.addLast(file)
                    }
                } else if (runCatching { file.isFile }.getOrDefault(false) &&
                    SecurityGuard.isAllowedStreamUri(file.uri.toString()) &&
                    isSupportedAudio(file.name.orEmpty(), file.type.orEmpty())
                ) {
                    val meta = extractSafMetadata(file.uri, file.name.orEmpty(), file.type.orEmpty(), now)
                    if (meta != null) {
                        batch.add(meta)
                        total++
                        if (batch.size >= 50) {
                            dao.upsertTracksPreservingMeta(batch.toList())
                            batch.clear()
                        }
                    }
                }
            }
        }

        if (batch.isNotEmpty()) {
            dao.upsertTracksPreservingMeta(batch.toList())
        }
        total
    }

    private fun extractSafMetadata(
        uri: Uri,
        fileName: String,
        mime: String,
        nowMs: Long
    ): TrackEntity? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?: fileName.substringBeforeLast('.').ifBlank { "Unknown Title" }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?: "Unknown Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val probe = probeAudioFormat(uri, mime)
            val extId = sha256Short(uri.toString())
            TrackEntity(
                id = "local:$extId",
                sourceType = SourceType.LOCAL_SAF,
                externalId = extId,
                title = title,
                artist = artist,
                album = album,
                durationMs = durMs,
                codec = probe.codec,
                sampleRateHz = probe.sampleRateHz,
                bitDepth = probe.bitDepth,
                bitrateKbps = probe.bitrateKbps,
                isLossless = probe.isLossless,
                streamOrUri = uri.toString(),
                updatedAtMs = nowMs
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class AudioProbe(
        val codec: String,
        val sampleRateHz: Int,
        val bitDepth: Int,
        val bitrateKbps: Int,
        val isLossless: Boolean
    )

    private fun probeAudioFormat(uri: Uri, fallbackMime: String): AudioProbe {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else {
                        44_100
                    }
                    val bps = if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        (fmt.getInteger(MediaFormat.KEY_BIT_RATE) / 1000).coerceAtLeast(0)
                    } else {
                        0
                    }
                    val codec = mimeToCodec(mime)
                    val lossless = codec in setOf("FLAC", "WAV", "ALAC")
                    return AudioProbe(codec, sr, 16, bps, lossless)
                }
            }
            fallbackProbe(fallbackMime)
        } catch (_: Throwable) {
            fallbackProbe(fallbackMime)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun fallbackProbe(mime: String): AudioProbe {
        val codec = mimeToCodec(mime)
        val lossless = codec in setOf("FLAC", "WAV", "ALAC")
        return AudioProbe(codec, 44_100, 16, if (lossless) 900 else 320, lossless)
    }

    private fun mimeToCodec(mime: String): String = when {
        mime.contains("flac", ignoreCase = true) -> "FLAC"
        mime.contains("alac", ignoreCase = true) -> "ALAC"
        mime.contains("raw", ignoreCase = true) || mime.contains("wav", ignoreCase = true) -> "WAV"
        mime.contains("opus", ignoreCase = true) -> "OPUS"
        mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC"
        mime.contains("mpeg", ignoreCase = true) || mime.contains("mp3", ignoreCase = true) -> "MP3"
        mime.contains("vorbis", ignoreCase = true) -> "OGG"
        else -> "AUDIO"
    }

    private fun isSupportedAudio(name: String, mime: String): Boolean {
        if (mime.startsWith("audio/")) return true
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("mp3", "m4a", "aac", "opus", "ogg", "flac", "wav")
    }

    private fun sha256Short(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
}
