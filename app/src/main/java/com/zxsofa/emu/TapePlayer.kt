package com.zxsofa.emu

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import java.io.RandomAccessFile

/**
 * Reproduce el audio de una cinta (WAV generado por [TapeTools]) para cargarla en un
 * Spectrum de verdad por la entrada EAR. Se para solo en las paradas de la cinta
 * (multicargas) y permite saltar de bloque en bloque.
 */
class TapePlayer(private val wav: File, val rate: Int, val totalSamples: Long, private val stops: List<Long>) {

    @Volatile var playing = false
        private set
    @Volatile var invert = false
    /** Se ha parado solo porque la cinta lo pide (multicarga). */
    @Volatile var stoppedByTape = false
        private set

    @Volatile private var writePos = 0L     // siguiente muestra que se enviará
    @Volatile private var startPos = 0L     // muestra en la que empezó la reproducción actual
    @Volatile private var track: AudioTrack? = null
    private var thread: Thread? = null

    /** Muestra que está sonando ahora mismo. */
    val position: Long
        get() {
            val t = track
            return if (playing && t != null) {
                (startPos + (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL)).coerceAtMost(totalSamples)
            } else writePos
        }

    fun play() {
        if (playing) return
        if (writePos >= totalSamples) writePos = 0
        stoppedByTape = false
        playing = true
        thread = Thread({ run() }, "ZXSofa-cinta").apply { start() }
    }

    fun pause() {
        android.util.Log.i("ZXSofa", "Cinta: pausa pedida (sonando=$playing)", Throwable())
        if (!playing) return
        val pos = position
        playing = false
        thread?.join(500)
        thread = null
        writePos = pos
    }

    fun seek(sample: Long) {
        val was = playing
        if (was) pause()
        writePos = sample.coerceIn(0, totalSamples)
        stoppedByTape = false
        if (was) play()
    }

    fun release() {
        pause()
    }

    private fun run() {
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, rate / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        startPos = writePos
        track = t
        t.play()
        android.util.Log.i("ZXSofa", "Cinta: reproduciendo desde ${writePos} de $totalSamples (estado ${t.state})")
        val bytes = ByteArray(4096 * 2)
        val samples = ShortArray(4096)
        var pos = writePos
        var hitStop = false
        try {
            RandomAccessFile(wav, "r").use { f ->
                while (playing && pos < totalSamples) {
                    // No pasar de la próxima parada de la cinta
                    val nextStop = stops.firstOrNull { it > pos }
                    var n = minOf(samples.size.toLong(), totalSamples - pos).toInt()
                    if (nextStop != null && nextStop < pos + n) { n = (nextStop - pos).toInt(); hitStop = true }
                    if (n > 0) {
                        f.seek(44 + pos * 2)
                        f.readFully(bytes, 0, n * 2)
                        val inv = invert
                        for (i in 0 until n) {
                            val v = ((bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
                            samples[i] = if (inv) (-v).toShort() else v
                        }
                        t.write(samples, 0, n)
                        pos += n
                        writePos = pos
                    }
                    if (hitStop) break
                }
            }
            // Dejar que suene lo que queda en el búfer
            if (playing) {
                val end = pos - startPos
                while (playing && (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL) < end) Thread.sleep(20)
            }
        } catch (e: Exception) {
            android.util.Log.w("ZXSofa", "Reproductor de cinta", e)
        } finally {
            val heard = startPos + (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL)
            android.util.Log.i("ZXSofa", "Cinta: fin del hilo pos=$pos oído=$heard sonando=$playing parada=$hitStop")
            try { t.pause(); t.flush(); t.release() } catch (_: Exception) {}
            track = null
            if (playing) {
                // Terminó por sí sola: final de la cinta o parada
                writePos = if (hitStop) pos else totalSamples
                stoppedByTape = hitStop
                playing = false
            } else {
                writePos = heard.coerceAtMost(totalSamples)
            }
        }
    }
}
