package code.name.monkey.retromusic.service.loudness

import android.util.LruCache
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.id3.AbstractID3v2Frame
import org.jaudiotagger.tag.id3.framebody.FrameBodyTXXX
import java.io.File

/**
 * N6 — Lee las etiquetas de ganancia (solo lectura, Regla 9) con caché en memoria.
 *
 * Soporta ID3v2 (frames TXXX), Vorbis/FLAC/Opus (comentarios) y MP4 (átomos `----:com.apple.iTunes:`).
 */
object ReplayGainTagReader {

    private data class Key(val path: String, val lastModified: Long, val length: Long)

    private val cache = LruCache<Key, LoudnessNormalizer.GainInfo>(512)

    fun read(file: File): LoudnessNormalizer.GainInfo {
        if (!file.isFile || !file.canRead()) return LoudnessNormalizer.GainInfo.EMPTY
        val key = Key(file.absolutePath, file.lastModified(), file.length())
        cache.get(key)?.let { return it }
        val info = runCatching { parse(AudioFileIO.read(file).tag) }
            .getOrDefault(LoudnessNormalizer.GainInfo.EMPTY)
        cache.put(key, info)
        return info
    }

    fun clearCache() = cache.evictAll()

    private fun parse(tag: Tag?): LoudnessNormalizer.GainInfo {
        if (tag == null) return LoudnessNormalizer.GainInfo.EMPTY
        return LoudnessNormalizer.GainInfo(
            trackGainDb = LoudnessNormalizer.parseGainDb(value(tag, "REPLAYGAIN_TRACK_GAIN")),
            trackPeak = LoudnessNormalizer.parsePeak(value(tag, "REPLAYGAIN_TRACK_PEAK")),
            albumGainDb = LoudnessNormalizer.parseGainDb(value(tag, "REPLAYGAIN_ALBUM_GAIN")),
            albumPeak = LoudnessNormalizer.parsePeak(value(tag, "REPLAYGAIN_ALBUM_PEAK")),
            r128TrackGainDb = LoudnessNormalizer.parseR128(value(tag, "R128_TRACK_GAIN")),
            r128AlbumGainDb = LoudnessNormalizer.parseR128(value(tag, "R128_ALBUM_GAIN")),
        )
    }

    private fun value(tag: Tag, name: String): String? {
        val candidates = listOf(name, name.lowercase(), "----:com.apple.iTunes:${name.lowercase()}")
        for (candidate in candidates) {
            val direct = runCatching { tag.getFirst(candidate) }.getOrNull()
            if (!direct.isNullOrBlank()) return direct
        }
        val txxx = runCatching { tag.getFields("TXXX") }.getOrNull() ?: return null
        for (field in txxx) {
            val body = (field as? AbstractID3v2Frame)?.body as? FrameBodyTXXX ?: continue
            if (body.description.equals(name, ignoreCase = true)) {
                body.text?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }
}
