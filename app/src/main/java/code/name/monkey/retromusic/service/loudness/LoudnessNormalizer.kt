package code.name.monkey.retromusic.service.loudness

import kotlin.math.pow

/**
 * N6 — Normalización de volumen (ReplayGain / R128 / LUFS) aplicada al reproducir.
 *
 * Lógica pura (sin Android) para poder testearla en JVM. Convierte las etiquetas de
 * ganancia de una pista en un factor lineal de volumen 0..1 que el reproductor multiplica
 * por su volumen actual. Nunca modifica el archivo.
 *
 * Referencia: ReplayGain 2.0 usa -18 LUFS como nivel de referencia; Opus R128 usa -23 LUFS
 * en Q7.8, por eso se le suman +5 dB para alinearlo con ReplayGain.
 */
object LoudnessNormalizer {

    /** Nivel objetivo (ReplayGain 2.0) para el fallback por LUFS medido. */
    const val REFERENCE_LUFS = -18f

    /** Atenuación mínima permitida, para no dejar una pista prácticamente muda por un tag roto. */
    const val MIN_FACTOR = 0.05f

    enum class Mode(val prefValue: String) {
        OFF("off"),
        TRACK("track"),
        ALBUM("album"),

        /** Álbum cuando la cola reproduce el álbum seguido; pista en mezclas y aleatorio. */
        SMART("smart");

        companion object {
            fun from(value: String?): Mode = entries.firstOrNull { it.prefValue == value } ?: OFF
        }
    }

    /** Fuente de la ganancia que terminó aplicándose (se muestra en "Info de la pista"). */
    enum class Source { NONE, TRACK_TAG, ALBUM_TAG, R128_TRACK, R128_ALBUM, MEASURED_LUFS }

    data class GainInfo(
        val trackGainDb: Float? = null,
        val trackPeak: Float? = null,
        val albumGainDb: Float? = null,
        val albumPeak: Float? = null,
        val r128TrackGainDb: Float? = null,
        val r128AlbumGainDb: Float? = null,
        val measuredLufs: Float? = null,
    ) {
        val isEmpty: Boolean
            get() = trackGainDb == null && albumGainDb == null && r128TrackGainDb == null &&
                r128AlbumGainDb == null && measuredLufs == null

        companion object {
            val EMPTY = GainInfo()
        }
    }

    data class Decision(
        val factor: Float,
        val appliedGainDb: Float,
        val source: Source,
        val clippingLimited: Boolean,
    ) {
        companion object {
            val UNITY = Decision(1f, 0f, Source.NONE, false)
        }
    }

    /** "-6.54 dB", "+1,2 dB", "-6.54" → dB. Devuelve null si no es un número razonable. */
    fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(',', '.')
            .replace(Regex("(?i)\\s*db\\s*$"), "")
            .trim()
        val value = cleaned.toFloatOrNull() ?: return null
        if (value.isNaN() || value < -60f || value > 60f) return null
        return value
    }

    /** "0.988" → 0.988. Los picos válidos son > 0; algunos taggers escriben hasta ~1.5 en pistas clipeadas. */
    fun parsePeak(raw: String?): Float? {
        val value = raw?.trim()?.replace(',', '.')?.toFloatOrNull() ?: return null
        if (value.isNaN() || value <= 0f || value > 10f) return null
        return value
    }

    /** R128_*_GAIN (Opus): entero Q7.8 relativo a -23 LUFS → dB relativos a ReplayGain (-18 LUFS). */
    fun parseR128(raw: String?): Float? {
        val q78 = raw?.trim()?.toIntOrNull() ?: return null
        if (q78 < Short.MIN_VALUE || q78 > Short.MAX_VALUE) return null
        return q78 / 256f + 5f
    }

    fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    /**
     * Decide el factor a aplicar.
     *
     * @param useAlbum true si se debe preferir la ganancia de álbum (modo ALBUM o SMART dentro de un álbum).
     * @param preampDb ajuste global del usuario (p. ej. -3 dB para dejar margen).
     * @param untaggedPreampDb ajuste para pistas sin ningún dato (normalmente 0).
     * @param preventClipping limita el factor con el pico para no saturar.
     */
    fun decide(
        info: GainInfo,
        mode: Mode,
        useAlbum: Boolean,
        preampDb: Float,
        untaggedPreampDb: Float = 0f,
        preventClipping: Boolean = true,
    ): Decision {
        if (mode == Mode.OFF) return Decision.UNITY

        val preferAlbum = mode == Mode.ALBUM || (mode == Mode.SMART && useAlbum)
        val candidates = buildList {
            if (preferAlbum) {
                info.albumGainDb?.let { add(Triple(it, info.albumPeak, Source.ALBUM_TAG)) }
                info.r128AlbumGainDb?.let { add(Triple(it, null, Source.R128_ALBUM)) }
            }
            info.trackGainDb?.let { add(Triple(it, info.trackPeak, Source.TRACK_TAG)) }
            info.r128TrackGainDb?.let { add(Triple(it, null, Source.R128_TRACK)) }
            if (!preferAlbum) {
                info.albumGainDb?.let { add(Triple(it, info.albumPeak, Source.ALBUM_TAG)) }
                info.r128AlbumGainDb?.let { add(Triple(it, null, Source.R128_ALBUM)) }
            }
            info.measuredLufs?.takeIf { it > -70f && it < 5f }?.let {
                add(Triple(REFERENCE_LUFS - it, null, Source.MEASURED_LUFS))
            }
        }

        val chosen = candidates.firstOrNull()
        if (chosen == null) {
            if (untaggedPreampDb == 0f) return Decision.UNITY
            val f = dbToLinear(untaggedPreampDb).coerceIn(MIN_FACTOR, 1f)
            return Decision(f, untaggedPreampDb, Source.NONE, false)
        }

        val (gainDb, peak, source) = chosen
        val totalDb = gainDb + preampDb
        var factor = dbToLinear(totalDb)
        var limited = false
        if (preventClipping && peak != null && peak > 0f && factor * peak > 1f) {
            factor = 1f / peak
            limited = true
        }
        // MediaPlayer/ExoPlayer no amplifican por encima de 1.0 con setVolume: las pistas muy
        // bajas quedan a volumen original (no se sube ni se satura).
        if (factor > 1f) {
            factor = 1f
            limited = true
        }
        factor = factor.coerceIn(MIN_FACTOR, 1f)
        return Decision(factor, totalDb, source, limited)
    }

    /**
     * Modo SMART: usa la ganancia de álbum si la pista vecina en la cola es del mismo álbum
     * (escucha de álbum completo), y la de pista en mezclas, aleatorio y DJ.
     */
    fun isAlbumContext(currentAlbumId: Long, previousAlbumId: Long?, nextAlbumId: Long?): Boolean {
        if (currentAlbumId <= 0) return false
        return previousAlbumId == currentAlbumId || nextAlbumId == currentAlbumId
    }
}
