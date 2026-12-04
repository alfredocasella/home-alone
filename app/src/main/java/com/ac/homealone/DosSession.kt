package com.ac.homealone

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.locks.LockSupport

/** Only this worker accesses the process-wide Libretro core or AudioTrack. */
internal class DosSession(
    private val screen: DosScreen,
    private val archive: File,
    private val directory: File,
    private val legacyArchive: File?,
    private val onFinished: (DosSession, String?) -> Unit,
) {
    private val inputLock = Any()
    private val keys = DosInput()
    private var release = false
    @Volatile private var running = true
    @Volatile private var paused = false
    private val worker = Thread(::run, "DOS emulator")

    fun start() = worker.start()

    fun setPaused(value: Boolean) {
        synchronized(inputLock) {
            if (value) {
                keys.clear()
                release = true
            }
            paused = value
        }
        LockSupport.unpark(worker)
    }

    fun key(id: Int, down: Boolean, character: Int = 0) {
        synchronized(inputLock) {
            if (!running || paused) return
            if (keys.size >= 256) {
                keys.clear()
                release = true
            }
            keys.enqueue(id, down, character)
        }
    }

    fun stop() {
        running = false
        LockSupport.unpark(worker)
    }

    private fun run() {
        var failure: String? = null
        synchronized(coreLock) {
            if (!running) return
            var opened = false
            try {
                val previous = legacyArchive?.let { File(directory, contentId(it)) }
                val saves = previous?.takeIf { it.isDirectory } ?: File(directory, contentId(archive))
                if (!running) return
                if (!saves.isDirectory && !saves.mkdirs()) throw IOException("Could not create save directory")
                opened = DosNative.open(archive.absolutePath, saves.absolutePath)
                if (opened) runFrames() else failure = "DOSBox Pure could not open the imported game."
            } catch (error: LinkageError) {
                failure = "The embedded emulator requires an ARM64 Android device."
            } catch (error: Exception) {
                android.util.Log.e("HomeAloneDos", "Emulator session failed", error)
                failure = "The emulator session ended unexpectedly."
            } finally {
                if (opened) DosNative.close()
            }
        }
        if (running) onFinished(this, failure)
    }

    private fun contentId(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32768)
            while (running) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    private fun runFrames() {
        var pixels = IntArray(0)
        val audio = ShortArray(8192)
        var track: AudioTrack? = null
        var sampleRate = 0
        var deadline = System.nanoTime()
        try {
            while (running) {
                if (paused) {
                    if (track?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                    LockSupport.park()
                    deadline = System.nanoTime()
                    continue
                }
                synchronized(inputLock) {
                    if (release) {
                        DosNative.releaseKeys()
                        release = false
                    }
                    keys.advance(DosNative::key)
                }
                if (!DosNative.step()) break
                val size = DosNative.frameSize()
                if (size != 0) {
                    val width = size ushr 16
                    val height = size and 0xffff
                    if (pixels.size != width * height) pixels = IntArray(width * height)
                    DosNative.copyFrame(pixels)
                    screen.publish(pixels, width, height, DosNative.aspect())
                }

                val rate = DosNative.sampleRate()
                if (rate != sampleRate) {
                    track?.release()
                    track = null
                    track = createTrack(rate)
                    sampleRate = rate
                }
                val count = DosNative.copyAudio(audio)
                if (track != null && count > 0) {
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                    val written = track.write(audio, 0, count, AudioTrack.WRITE_NON_BLOCKING)
                    if (written == AudioTrack.ERROR_DEAD_OBJECT) sampleRate = 0
                }
                val period = (1_000_000_000 / DosNative.fps()).toLong()
                val now = System.nanoTime()
                deadline = maxOf(now - period, deadline + period)
                if (deadline > now) LockSupport.parkNanos(deadline - now)
            }
        } finally {
            track?.release()
        }
    }

    private fun createTrack(rate: Int): AudioTrack? {
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val channels = AudioFormat.CHANNEL_OUT_STEREO
        val minimum = AudioTrack.getMinBufferSize(rate, channels, encoding)
        if (minimum <= 0) return null
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(encoding)
                .setChannelMask(channels).build())
            .setBufferSizeInBytes(maxOf(minimum, rate / 5))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (track.state == AudioTrack.STATE_INITIALIZED) return track
        track.release()
        return null
    }

    private companion object {
        val coreLock = Any()
    }
}
