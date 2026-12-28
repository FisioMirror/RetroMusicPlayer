package code.name.monkey.retromusic.service.djia

import code.name.monkey.retromusic.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DjSessionStateTest {

    private fun makeSong(id: Long, title: String = "Song $id") = Song(
        id = id,
        title = title,
        artistName = "Artist",
        albumName = "Album",
        duration = 180_000L,
        data = "/music/song$id.mp3",
        trackNumber = 1,
        year = 2020,
        albumId = 1L,
        artistId = 1L,
        dateModified = System.currentTimeMillis(),
        composer = null,
        albumArtist = null
    )

    private fun makeMix(songCount: Int = 10, blockCount: Int = 3) = DjIaEngine.MixResult(
        songs = (1..songCount).map { makeSong(it.toLong()) },
        title = "Test Mix",
        totalMinutes = 45,
        skippedByRule = 0,
        blocks = (1..blockCount).map {
            DjIaEngine.MixBlock(
                phase = DjIaEngine.MixPhase.MAIN_SET,
                songs = (1..(songCount / blockCount)).map { makeSong(it.toLong()) }
            )
        }
    )

    @Test
    fun `empty state is not active`() {
        assertFalse(DjSessionState.EMPTY.isActive)
        assertEquals(0, DjSessionState.EMPTY.currentBlockIndex)
        assertEquals(0, DjSessionState.EMPTY.totalBlocks)
    }

    @Test
    fun `active creates active session`() {
        val mix = makeMix()
        val state = DjSessionState.active(
            rules = DjIaEngine.MixRules(),
            mix = mix,
            dayPart = DayPart.TARDE
        )
        assertTrue(state.isActive)
        assertEquals(0, state.currentBlockIndex)
        assertEquals(3, state.totalBlocks)
        assertEquals("Test Mix", state.sessionTitle)
        assertEquals(45, state.totalMinutes)
        assertEquals(DayPart.TARDE, state.dayPart)
    }

    @Test
    fun `progressPercent calculates correctly`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val updated = state.withPlayedMinutes(22)
        assertEquals(48, updated.progressPercent) // 22/45 * 100 ≈ 48
    }

    @Test
    fun `progressPercent clamps at 100`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val updated = state.withPlayedMinutes(50) // Más que total
        assertEquals(100, updated.progressPercent)
    }

    @Test
    fun `progressPercent is 0 when totalMinutes is 0`() {
        val state = DjSessionState(totalMinutes = 0)
        assertEquals(0, state.progressPercent)
    }

    @Test
    fun `hasNextBlock returns true when not at last block`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        assertTrue(state.hasNextBlock)
    }

    @Test
    fun `hasNextBlock returns false at last block`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix).copy(currentBlockIndex = 2)
        assertFalse(state.hasNextBlock)
    }

    @Test
    fun `hasPreviousBlock returns false at first block`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        assertFalse(state.hasPreviousBlock)
    }

    @Test
    fun `hasPreviousBlock returns true after first block`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix).copy(currentBlockIndex = 1)
        assertTrue(state.hasPreviousBlock)
    }

    @Test
    fun `nextBlock advances index`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val next = state.nextBlock()
        assertEquals(1, next.currentBlockIndex)
    }

    @Test
    fun `nextBlock does not exceed total blocks`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix).copy(currentBlockIndex = 2)
        val next = state.nextBlock()
        assertEquals(2, next.currentBlockIndex) // Se queda en el último
    }

    @Test
    fun `previousBlock goes back`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix).copy(currentBlockIndex = 2)
        val prev = state.previousBlock()
        assertEquals(1, prev.currentBlockIndex)
    }

    @Test
    fun `previousBlock does not go below 0`() {
        val mix = makeMix(blockCount = 3)
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val prev = state.previousBlock()
        assertEquals(0, prev.currentBlockIndex)
    }

    @Test
    fun `withCurrentSong updates song`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val song = makeSong(99L, "Current Song")
        val updated = state.withCurrentSong(song)
        assertEquals(song, updated.currentSong)
    }

    @Test
    fun `withNextSong updates next song`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val song = makeSong(100L, "Next Song")
        val updated = state.withNextSong(song)
        assertEquals(song, updated.nextSong)
    }

    @Test
    fun `stop deactivates session`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val stopped = state.stop()
        assertFalse(stopped.isActive)
    }

    @Test
    fun `reset returns empty state`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        val reset = state.reset()
        assertEquals(DjSessionState.EMPTY, reset)
    }

    @Test
    fun `displayTitle returns sessionTitle when present`() {
        val mix = makeMix()
        val state = DjSessionState.active(DjIaEngine.MixRules(), mix)
        assertEquals("Test Mix", state.displayTitle)
    }

    @Test
    fun `displayTitle returns default when sessionTitle blank`() {
        val state = DjSessionState(sessionTitle = "")
        assertEquals("Sesión DJ", state.displayTitle)
    }
}
