package rs.musicworld.android.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dedicated high-priority low-latency Android `AudioTrack` pump that pulls
 * interleaved stereo 16-bit PCM at 44.1 kHz from `NativeEngine.nativeRenderAudio`.
 */
class AudioThread(private val handle: Long) {
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val sampleRate = 44_100
            val channelMask = AudioFormat.CHANNEL_OUT_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding)
            val bufferBytes = maxOf(minBuf, 4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .setEncoding(encoding)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(bufferBytes)
                .build()

            val chunkShorts = ShortArray(1024 * 2) // 1024 stereo frames (~23 ms)
            try {
                track.play()
                while (running.get()) {
                    val frames = NativeEngine.nativeRenderAudio(handle, chunkShorts)
                    if (frames > 0) {
                        track.write(chunkShorts, 0, frames * 2)
                    } else {
                        Thread.sleep(4)
                    }
                }
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.stop()
                } catch (_: IllegalStateException) {
                }
                track.release()
            }
        }, "mw-audio").apply { start() }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        try {
            thread?.join(500)
        } catch (_: InterruptedException) {
        }
        thread = null
    }
}
