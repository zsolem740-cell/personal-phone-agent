package hu.szemes.tars

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.exp
import kotlin.math.sin

/**
 * A dalbank dallamainak lejátszója: egyszerű AudioTrack-szintetizátor, lágy,
 * zenedoboz-jellegű hanggal (szinusz alaphang halvány felhangokkal, gyors
 * felfutású, lecsengő burkológörbe). A [play] blokkol, háttérszálon hívandó;
 * a [stop] azonnal leállítja — új parancs vagy beszéd esetén a MainActivity
 * hívja. Lejátszási hiba sosem akaszthatja meg a beszélgetést.
 */
class SongPlayer {
    @Volatile
    private var playing = false

    @Volatile
    private var track: AudioTrack? = null

    val isPlaying: Boolean get() = playing

    fun stop() {
        playing = false
        try {
            track?.pause()
            track?.flush()
        } catch (_: Exception) {
        }
    }

    /** A hangok lejátszása egymás után, rövid tagolással. Blokkoló hívás. */
    fun play(tones: List<TaleWorld.Tone>) {
        if (tones.isEmpty()) return
        stop()
        val sampleRate = 22050
        val at = try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, sampleRate))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return
        }
        track = at
        playing = true
        try {
            at.play()
            for (tone in tones) {
                if (!playing) break
                writeTone(at, tone, sampleRate)
                if (!playing) break
                writeSilence(at, 40, sampleRate)
            }
        } catch (_: Exception) {
            // A lejátszás hibája nem akaszthatja meg a beszélgetést.
        } finally {
            playing = false
            try {
                at.stop()
            } catch (_: Exception) {
            }
            at.release()
            if (track === at) track = null
        }
    }

    private fun writeTone(at: AudioTrack, tone: TaleWorld.Tone, sampleRate: Int) {
        val total = (tone.durationMs * sampleRate / 1000).toInt().coerceAtLeast(1)
        val buf = ShortArray(minOf(total, sampleRate / 4))
        val durationSec = maxOf(tone.durationMs / 1000.0, 0.05)
        var written = 0
        while (written < total && playing) {
            val n = minOf(buf.size, total - written)
            for (i in 0 until n) {
                val t = (written + i).toDouble() / sampleRate
                // Burkológörbe: gyors felfutás, lágy lecsengés (zenedoboz-jelleg).
                val attack = (t / 0.008).coerceAtMost(1.0)
                val decay = 0.35 + 0.65 * exp(-2.0 * t / durationSec)
                val phase = 2.0 * Math.PI * tone.freqHz * t
                val v = (sin(phase) + 0.30 * sin(2 * phase) + 0.10 * sin(3 * phase)) / 1.4
                buf[i] = (v * attack * decay * 0.45 * Short.MAX_VALUE).toInt().toShort()
            }
            if (!writeAll(at, buf, n)) return
            written += n
        }
    }

    private fun writeSilence(at: AudioTrack, ms: Int, sampleRate: Int) {
        val total = ms * sampleRate / 1000
        if (total <= 0) return
        writeAll(at, ShortArray(total), total)
    }

    /** Igaz, ha minden mintát sikerült kiírni; leállításnál vagy hibánál hamis. */
    private fun writeAll(at: AudioTrack, buf: ShortArray, count: Int): Boolean {
        var off = 0
        while (off < count && playing) {
            val w = try {
                at.write(buf, off, count - off)
            } catch (_: Exception) {
                return false
            }
            if (w <= 0) return false
            off += w
        }
        return playing
    }
}
