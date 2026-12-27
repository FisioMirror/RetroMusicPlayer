package code.name.monkey.retromusic.service.djia

import code.name.monkey.retromusic.repository.PlayEventRow
import code.name.monkey.retromusic.service.djia.NowPlayingExplainer.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class NowPlayingExplainerTest {

    private val now = 1_800_000_000_000L
    private val utc = TimeZone.getTimeZone("UTC")

    private fun ev(id: Long, ago: Long, completed: Boolean = true, skipped: Boolean = false, artist: String = "A") =
        PlayEventRow(id, "t", artist, "al", "", now - ago, 1000, completed, skipped, false, "local")

    private fun track(id: Long, bpm: Int = 120, energy: Float = 0.5f, mood: String = "happy", album: Long = 1) =
        NowPlayingExplainer.Track(id, "A", album, "", NowPlayingExplainer.Features(bpm, "8A", energy, mood, "rock"))

    private val emptyTaste = TasteProfile.fromEvents(emptyList(), now, utc, dismissedIds = emptySet())

    @Test
    fun firstTimeWhenNoHistory() {
        val i = NowPlayingExplainer.explain(track(1), null, emptyList(), emptyTaste, false, now, utc)
        assertTrue(i.lines.any { it.kind == Kind.FIRST_TIME })
    }

    @Test
    fun countsSkipsAndRepeat() {
        val events = (1..4).map { ev(1, it * 3_600_000L, completed = false, skipped = true) }
        val i = NowPlayingExplainer.explain(track(1), null, events, emptyTaste, false, now, utc)
        assertEquals(4f, i.lines.first { it.kind == Kind.PLAY_COUNT }.number)
        assertTrue(i.lines.any { it.kind == Kind.OFTEN_SKIPPED })
        assertTrue(i.lines.any { it.kind == Kind.ON_REPEAT_TODAY })
        assertEquals(Kind.ON_REPEAT_TODAY, i.headline?.kind)
    }

    @Test
    fun transitionSignals() {
        val i = NowPlayingExplainer.explain(
            track(2, bpm = 124, energy = 0.8f), track(1, bpm = 120, energy = 0.5f), emptyList(), emptyTaste, false, now, utc
        )
        val kinds = i.lines.map { it.kind }
        assertTrue(Kind.SAME_ALBUM_AS_PREVIOUS in kinds)
        assertTrue(Kind.BPM_CLOSE in kinds)
        assertTrue(Kind.ENERGY_UP in kinds)
        assertTrue(Kind.SAME_MOOD in kinds)
    }

    @Test
    fun notAnalyzedWithoutFeatures() {
        val t = NowPlayingExplainer.Track(3, "B", 2, "", null)
        val i = NowPlayingExplainer.explain(t, null, emptyList(), emptyTaste, true, now, utc)
        assertTrue(i.lines.any { it.kind == Kind.NOT_ANALYZED })
        assertTrue(i.lines.any { it.kind == Kind.DISMISSED })
    }
}
