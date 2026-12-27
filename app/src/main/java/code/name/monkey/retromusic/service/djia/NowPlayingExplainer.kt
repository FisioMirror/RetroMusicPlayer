package code.name.monkey.retromusic.service.djia

import code.name.monkey.retromusic.repository.PlayEventRow
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * N11 — "¿Por qué suena esta canción?": explicación local, determinista y sin red.
 *
 * Junta en un solo lugar señales que hoy viven separadas (historial de reproducción, perfil de
 * gustos, análisis DSP del DJ-IA, similitud con la pista anterior y normalización N6) y las
 * convierte en frases cortas agrupadas por sección. La UI solo pinta [Insight].
 *
 * Las frases salen como [Line] con un [Kind] y argumentos numéricos; el texto final lo arma la
 * capa Android con recursos de strings, para no meter texto de UI en lógica pura.
 */
object NowPlayingExplainer {

    enum class Section { HISTORY, TASTE, TRANSITION, SOUND }

    enum class Kind {
        // Historial
        FIRST_TIME,
        PLAY_COUNT,
        COMPLETION_RATE,
        OFTEN_SKIPPED,
        LAST_PLAYED_DAYS,
        ON_REPEAT_TODAY,
        // Gusto
        TOP_ARTIST,
        TOP_GENRE,
        DAY_PART_HABIT,
        DISMISSED,
        // Transición
        SAME_ARTIST_AS_PREVIOUS,
        SAME_ALBUM_AS_PREVIOUS,
        BPM_CLOSE,
        BPM_JUMP,
        ENERGY_UP,
        ENERGY_DOWN,
        ENERGY_SAME,
        SAME_MOOD,
        SIMILARITY,
        // Sonido
        BPM,
        KEY,
        ENERGY,
        MOOD,
        GENRE,
        NOT_ANALYZED,
    }

    data class Line(
        val section: Section,
        val kind: Kind,
        val number: Float = 0f,
        val text: String = "",
    )

    data class Track(
        val songId: Long,
        val artistName: String,
        val albumId: Long,
        val genre: String,
        val features: Features?,
    )

    data class Features(
        val bpm: Int,
        val key: String,
        val energy: Float,
        val mood: String,
        val genre: String,
    )

    data class Insight(
        val lines: List<Line>,
        /** Resumen de una línea: el motivo más fuerte, para el título del diálogo. */
        val headline: Line?,
    ) {
        fun section(section: Section) = lines.filter { it.section == section }
    }

    private const val DAY_MS = 86_400_000L
    private const val BPM_CLOSE_WINDOW = 6
    private const val BPM_JUMP_WINDOW = 20
    private const val ENERGY_STEP = 0.12f

    fun explain(
        current: Track,
        previous: Track?,
        events: List<PlayEventRow>,
        taste: TasteProfile,
        dismissed: Boolean,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Insight {
        val lines = mutableListOf<Line>()
        lines += history(current, events, nowMs)
        lines += taste(current, events, taste, dismissed, timeZone)
        if (previous != null) lines += transition(current, previous)
        lines += sound(current)
        return Insight(lines, headline(lines))
    }

    private fun history(current: Track, events: List<PlayEventRow>, nowMs: Long): List<Line> {
        val mine = events.filter { it.songId == current.songId }
        // El evento en curso puede estar registrado: si solo hay uno, igual es "primera vez".
        if (mine.size <= 1) return listOf(Line(Section.HISTORY, Kind.FIRST_TIME))
        val out = mutableListOf<Line>()
        out += Line(Section.HISTORY, Kind.PLAY_COUNT, mine.size.toFloat())
        val completed = mine.count { it.completed }
        val skipped = mine.count { it.skipped }
        val rate = completed.toFloat() / mine.size
        if (skipped * 2 > mine.size) {
            out += Line(Section.HISTORY, Kind.OFTEN_SKIPPED, skipped.toFloat())
        } else {
            out += Line(Section.HISTORY, Kind.COMPLETION_RATE, (rate * 100f).roundToInt().toFloat())
        }
        val today = mine.count { nowMs - it.startedAt in 0 until DAY_MS }
        if (today >= 3) out += Line(Section.HISTORY, Kind.ON_REPEAT_TODAY, today.toFloat())
        // "Última vez" excluyendo la reproducción actual (eventos de los últimos 10 min).
        val previousPlay = mine.filter { nowMs - it.startedAt > 10 * 60_000L }.maxOfOrNull { it.startedAt }
        if (previousPlay != null) {
            val days = ((nowMs - previousPlay) / DAY_MS).toInt()
            out += Line(Section.HISTORY, Kind.LAST_PLAYED_DAYS, days.toFloat())
        }
        return out
    }

    private fun taste(
        current: Track,
        events: List<PlayEventRow>,
        taste: TasteProfile,
        dismissed: Boolean,
        timeZone: TimeZone,
    ): List<Line> {
        val out = mutableListOf<Line>()
        if (dismissed) out += Line(Section.TASTE, Kind.DISMISSED)
        val artistRank = taste.topArtists.indexOfFirst { it.name.equals(current.artistName, true) }
        if (artistRank >= 0) out += Line(Section.TASTE, Kind.TOP_ARTIST, (artistRank + 1).toFloat(), current.artistName)
        val genre = current.features?.genre?.takeIf { it.isNotBlank() } ?: current.genre
        if (genre.isNotBlank()) {
            val genreRank = taste.topGenres.indexOfFirst { genreMatches(it.name, genre) }
            if (genreRank >= 0) out += Line(Section.TASTE, Kind.TOP_GENRE, (genreRank + 1).toFloat(), taste.topGenres[genreRank].name)
        }
        // Hábito horario del artista: franja donde más se lo escucha (si hay datos suficientes).
        val byArtist = events.filter { it.artist.equals(current.artistName, true) }
        if (byArtist.size >= 4) {
            val cal = Calendar.getInstance(timeZone)
            val part = byArtist.groupingBy {
                cal.timeInMillis = it.startedAt
                TasteProfile.dayPartOf(cal.get(Calendar.HOUR_OF_DAY))
            }.eachCount().maxByOrNull { it.value }
            if (part != null && part.value * 2 >= byArtist.size) {
                out += Line(Section.TASTE, Kind.DAY_PART_HABIT, part.value.toFloat(), part.key.name)
            }
        }
        return out
    }

    private fun transition(current: Track, previous: Track): List<Line> {
        val out = mutableListOf<Line>()
        if (previous.albumId > 0 && previous.albumId == current.albumId) {
            out += Line(Section.TRANSITION, Kind.SAME_ALBUM_AS_PREVIOUS)
        } else if (previous.artistName.isNotBlank() && previous.artistName.equals(current.artistName, true)) {
            out += Line(Section.TRANSITION, Kind.SAME_ARTIST_AS_PREVIOUS)
        }
        val a = previous.features
        val b = current.features
        if (a != null && b != null) {
            if (a.bpm > 0 && b.bpm > 0) {
                val delta = abs(a.bpm - b.bpm)
                when {
                    delta <= BPM_CLOSE_WINDOW -> out += Line(Section.TRANSITION, Kind.BPM_CLOSE, delta.toFloat(), "${a.bpm}→${b.bpm}")
                    delta >= BPM_JUMP_WINDOW -> out += Line(Section.TRANSITION, Kind.BPM_JUMP, delta.toFloat(), "${a.bpm}→${b.bpm}")
                }
            }
            if (a.energy >= 0f && b.energy >= 0f) {
                val d = b.energy - a.energy
                out += when {
                    d >= ENERGY_STEP -> Line(Section.TRANSITION, Kind.ENERGY_UP, d)
                    d <= -ENERGY_STEP -> Line(Section.TRANSITION, Kind.ENERGY_DOWN, -d)
                    else -> Line(Section.TRANSITION, Kind.ENERGY_SAME)
                }
            }
            if (a.mood.isNotBlank() && a.mood.equals(b.mood, true)) {
                out += Line(Section.TRANSITION, Kind.SAME_MOOD, text = b.mood)
            }
            val sim = TrackSimilarity.similarity(profile(previous), profile(current))
            if (sim.isFinite()) out += Line(Section.TRANSITION, Kind.SIMILARITY, (sim * 100f).roundToInt().toFloat())
        }
        return out
    }

    private fun sound(current: Track): List<Line> {
        val f = current.features ?: return listOf(Line(Section.SOUND, Kind.NOT_ANALYZED))
        val out = mutableListOf<Line>()
        if (f.bpm > 0) out += Line(Section.SOUND, Kind.BPM, f.bpm.toFloat())
        if (f.key.isNotBlank()) out += Line(Section.SOUND, Kind.KEY, text = f.key)
        if (f.energy >= 0f) out += Line(Section.SOUND, Kind.ENERGY, (f.energy * 100f).roundToInt().toFloat())
        if (f.mood.isNotBlank()) out += Line(Section.SOUND, Kind.MOOD, text = f.mood)
        if (f.genre.isNotBlank()) out += Line(Section.SOUND, Kind.GENRE, text = f.genre)
        if (out.isEmpty()) out += Line(Section.SOUND, Kind.NOT_ANALYZED)
        return out
    }

    /** Prioridad del motivo principal: gusto fuerte > transición > historial. */
    private fun headline(lines: List<Line>): Line? {
        val order = listOf(
            Kind.ON_REPEAT_TODAY, Kind.TOP_ARTIST, Kind.TOP_GENRE, Kind.SAME_ALBUM_AS_PREVIOUS,
            Kind.BPM_CLOSE, Kind.SAME_MOOD, Kind.DAY_PART_HABIT, Kind.FIRST_TIME, Kind.PLAY_COUNT,
        )
        return order.firstNotNullOfOrNull { k -> lines.firstOrNull { it.kind == k } }
    }

    private fun genreMatches(a: String, b: String): Boolean {
        val x = a.trim().lowercase()
        val y = b.trim().lowercase()
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || x.contains(y) || y.contains(x)
    }

    private fun profile(t: Track) = TrackSimilarity.Profile(
        bpm = t.features?.bpm ?: -1,
        energy = t.features?.energy ?: -1f,
        mood = t.features?.mood.orEmpty(),
        genre = t.features?.genre?.takeIf { it.isNotBlank() } ?: t.genre,
        artistId = -1L,
        albumId = t.albumId,
    )
}
