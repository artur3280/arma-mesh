package mesh.tactical.android

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

data class RecordedRadio(
    val bytes: ByteArray,
    val durationMs: Long,
) {
    override fun equals(other: Any?): Boolean =
        other is RecordedRadio && bytes.contentEquals(other.bytes) && durationMs == other.durationMs

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + durationMs.hashCode()
}

class RadioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAtEpochMs: Long = 0L

    fun start(): Boolean = runCatching {
        stop()
        val out = File.createTempFile("radio-", ".ogg", context.cacheDir)
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
        mediaRecorder.setAudioEncodingBitRate(16_000)
        mediaRecorder.setAudioSamplingRate(16_000)
        mediaRecorder.setOutputFile(out.absolutePath)
        mediaRecorder.prepare()
        mediaRecorder.start()
        recorder = mediaRecorder
        file = out
        startedAtEpochMs = System.currentTimeMillis()
        true
    }.getOrDefault(false)

    fun stop(): RecordedRadio? {
        val active = recorder ?: return null
        val out = file
        recorder = null
        file = null
        val duration = System.currentTimeMillis() - startedAtEpochMs
        runCatching { active.stop() }
        active.release()
        if (out == null || !out.isFile || out.length() <= 0L) {
            out?.delete()
            return null
        }
        val bytes = out.readBytes()
        out.delete()
        return RecordedRadio(bytes, duration)
    }
}
