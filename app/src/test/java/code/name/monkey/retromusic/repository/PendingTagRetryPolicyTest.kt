package code.name.monkey.retromusic.repository

import code.name.monkey.retromusic.network.OnlineTrackCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingTagRetryPolicyTest {

    @Test
    fun durationToleraTresSegundosYRechazaDiferenciasMayores() {
        assertTrue(PendingTagRetryPolicy.durationMatches(180, 183))
        assertTrue(PendingTagRetryPolicy.durationMatches(180, 177))
        assertFalse(PendingTagRetryPolicy.durationMatches(180, 184))
        assertFalse(PendingTagRetryPolicy.durationMatches(180, 176))
    }

    @Test
    fun durationDesconocidaNoDescartaCandidatas() {
        assertTrue(PendingTagRetryPolicy.durationMatches(null, 180))
        assertFalse(PendingTagRetryPolicy.durationMatches(180, null))
        assertFalse(PendingTagRetryPolicy.durationMatches(-1, 0))
    }

    @Test
    fun backoffCreceYSeLimita() {
        assertEquals(60_000L, PendingTagRetryPolicy.backoffDelayMs(1))
        assertEquals(120_000L, PendingTagRetryPolicy.backoffDelayMs(2))
        assertEquals(240_000L, PendingTagRetryPolicy.backoffDelayMs(3))
        assertEquals(PendingTagRetryPolicy.MAX_BACKOFF_MS, PendingTagRetryPolicy.backoffDelayMs(100))
        assertEquals(60_000L, PendingTagRetryPolicy.backoffDelayMs(0))
    }

    @Test
    fun rankingFiltraDuracionIncompatibleYOrdenaPorScore() {
        val compatible = candidate(
            title = "Canción",
            artist = "Artista",
            duration = 182,
            providerId = "compatible"
        )
        val incompatible = candidate(
            title = "Canción",
            artist = "Artista",
            duration = 240,
            providerId = "incompatible"
        )
        val other = candidate(
            title = "Otra canción",
            artist = "Otro artista",
            duration = 180,
            providerId = "other"
        )

        val result = PendingTagRetryPolicy.rank(
            title = "Canción",
            artist = "Artista",
            localDurationSeconds = 180,
            candidates = listOf(other, incompatible, compatible)
        )

        assertEquals(listOf("compatible"), result.map { it.candidate.providerId })
        assertTrue(result.first().score > 0f)
    }

    @Test
    fun rankingLimitaCandidatasYEliminaDuplicados() {
        val candidates = (1..8).map { index ->
            candidate(
                title = "Canción $index",
                artist = "Artista",
                duration = 180,
                providerId = "$index"
            )
        } + candidate(
            title = "Canción 1",
            artist = "Artista",
            duration = 180,
            providerId = "duplicate"
        )

        val result = PendingTagRetryPolicy.rank(
            title = "Canción",
            artist = "Artista",
            localDurationSeconds = 180,
            candidates = candidates
        )

        assertEquals(5, result.size)
        assertEquals(5, result.map { it.candidate.providerId }.distinct().size)
    }

    private fun candidate(
        title: String,
        artist: String,
        duration: Int,
        providerId: String
    ) = OnlineTrackCandidate(
        title = title,
        artist = artist,
        album = "Álbum $providerId",
        year = 2024,
        genre = null,
        durationSeconds = duration,
        coverUrl = null,
        source = "Deezer",
        providerId = providerId
    )
}
