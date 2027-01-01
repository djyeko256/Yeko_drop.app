package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.AudioFilterSettings
import de.sciss.jump3r.Main as LameMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class ExportedMp3Result(
    val internalFile: File,
    val publicUri: Uri?,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val bitrateKbps: Int,
)

/**
 * Renders the final DJ drop mix through DspEffectChain (including natural reverb/echo tails),
 * encodes a genuine MP3 file via jump3r (pure-Java LAME port), saves to app storage and
 * MediaStore Music/DropForge (zero broad storage permissions on Android 10+).
 */
object Mp3Exporter {

    suspend fun exportMp3(
        context: Context,
        dryMix: FloatArray,
        filterSettings: AudioFilterSettings,
        title: String,
        bitrateKbps: Int = 192,
        sampleRate: Int = AudioConstants.SAMPLE_RATE,
        saveToPublicMusic: Boolean = true,
    ): Result<ExportedMp3Result> = withContext(Dispatchers.IO) {
        if (dryMix.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Generate or record a drop before exporting."))
        }

        val safeName = title
            .trim()
            .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .take(40)
            .ifBlank { "YEKO_DROP_${System.currentTimeMillis() / 1000}" }

        val tempWav = File(context.cacheDir, "${safeName}_${System.nanoTime()}.wav")
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val finalMp3 = File(exportsDir, "${safeName}_${System.currentTimeMillis() % 100000}.mp3")

        try {
            // 1. Offline DSP render with full echo & reverb tail
            val processed = DspEffectChain(sampleRate).processOffline(dryMix, filterSettings)
            val durationMs = (processed.size.toLong() * 1000L) / sampleRate

            // 2. Write temporary PCM WAV
            WavCodec.writeMonoWav(tempWav, processed, sampleRate)

            // 3. Encode genuine MP3 via pure-Java LAME (jump3r)
            val lameArgs = arrayOf(
                "-b", bitrateKbps.toString(),
                "--silent",
                "-q", "2",
                tempWav.absolutePath,
                finalMp3.absolutePath,
            )
            LameMain().run(lameArgs)

            if (!finalMp3.exists() || finalMp3.length() < 128L) {
                return@withContext Result.failure(
                    IllegalStateException("MP3 encoder produced an empty file.")
                )
            }

            // 4. Optional publish into public Music/DropForge folder via MediaStore
            val publicUri = if (saveToPublicMusic) {
                saveToMediaStore(context, finalMp3, "${safeName}.mp3", title.trim().ifBlank { safeName }, durationMs)
            } else null

            Result.success(
                ExportedMp3Result(
                    internalFile = finalMp3,
                    publicUri = publicUri,
                    durationMs = durationMs,
                    fileSizeBytes = finalMp3.length(),
                    bitrateKbps = bitrateKbps,
                )
            )
        } catch (e: Exception) {
            runCatching { finalMp3.delete() }
            Result.failure(e)
        } finally {
            runCatching { tempWav.delete() }
        }
    }

    suspend fun copyFileToUri(context: Context, source: File, destination: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destination)?.use { out ->
                    FileInputStream(source).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: error("Could not open destination file.")
            }
        }

    private fun saveToMediaStore(
        context: Context,
        mp3File: File,
        fileName: String,
        displayTitle: String,
        durationMs: Long,
    ): Uri? {
        return runCatching {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.TITLE, displayTitle)
                    put(MediaStore.Audio.Media.ARTIST, "YEKO DROP")
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.DURATION, durationMs)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/YEKO DROP")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(mp3File).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "YEKO DROP"
                ).apply { mkdirs() }
                val dest = File(dir, fileName)
                FileInputStream(mp3File).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                Uri.fromFile(dest)
            }
        }.getOrNull()
    }
}
