package mesh.tactical.android

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAtEpochMs: Long = 0L
    private var previousAudioMode: Int? = null
    private var bluetoothScoStarted = false

    fun start(preferredDevice: AudioDeviceInfo? = null): Boolean {
        stop()
        var out: File? = null
        var mediaRecorder: MediaRecorder? = null
        return runCatching {
            val output = File.createTempFile("radio-", ".ogg", context.cacheDir)
            out = output
            val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder = created
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.OGG)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            created.setAudioEncodingBitRate(16_000)
            created.setAudioSamplingRate(16_000)
            created.setOutputFile(output.absolutePath)
            configureAudioRoute(preferredDevice)
            preferredDevice?.let { created.setPreferredDevice(it) }
            created.prepare()
            created.start()
            recorder = created
            file = output
            startedAtEpochMs = System.currentTimeMillis()
            true
        }.getOrElse {
            runCatching { mediaRecorder?.release() }
            out?.delete()
            releaseAudioRoute()
            false
        }
    }

    fun stop(): RecordedRadio? {
        val active = recorder ?: return null
        val out = file
        recorder = null
        file = null
        val duration = System.currentTimeMillis() - startedAtEpochMs
        runCatching { active.stop() }
        runCatching { active.release() }
        releaseAudioRoute()
        if (out == null || !out.isFile || out.length() <= 0L) {
            out?.delete()
            return null
        }
        val bytes = out.readBytes()
        out.delete()
        return RecordedRadio(bytes, duration)
    }

    private fun configureAudioRoute(device: AudioDeviceInfo?) {
        if (device == null || radioAudioRouteKind(device.type) != RadioAudioRouteKind.BLUETOOTH_HEADSET) return
        previousAudioMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.setCommunicationDevice(device) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
                bluetoothScoStarted = true
            }
        }
    }

    private fun releaseAudioRoute() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        if (bluetoothScoStarted) {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
            bluetoothScoStarted = false
        }
        previousAudioMode?.let { mode ->
            runCatching { audioManager.mode = mode }
        }
        previousAudioMode = null
    }
}
