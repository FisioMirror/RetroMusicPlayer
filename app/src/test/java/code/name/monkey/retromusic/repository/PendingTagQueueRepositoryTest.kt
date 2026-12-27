package code.name.monkey.retromusic.repository

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PendingTagQueueRepositoryTest {

    private lateinit var repository: PendingTagQueueRepository

    @Before
    fun setUp() {
        repository = PendingTagQueueRepository(RuntimeEnvironment.getApplication())
        runBlocking { repository.clear() }
    }

    @After
    fun tearDown() = runBlocking {
        repository.clear()
    }

    @Test
    fun enqueueDeduplicaYPersiste() = runBlocking {
        val item = item(songId = 1L)

        assertTrue(repository.enqueue(item))
        assertFalse(repository.enqueue(item.copy(lastError = "sin coincidencia")))

        assertEquals(1, repository.count())
        assertEquals(
            listOf(item.copy(lastError = "sin coincidencia")),
            repository.snapshot()
        )

        val secondInstance = PendingTagQueueRepository(RuntimeEnvironment.getApplication())
        assertEquals(1, secondInstance.count())
    }

    @Test
    fun removeEliminaSoloLaCancionIndicada() = runBlocking {
        repository.enqueue(item(songId = 1L))
        repository.enqueue(item(songId = 2L))

        assertTrue(repository.remove(1L))
        assertFalse(repository.remove(1L))

        assertEquals(1, repository.count())
        assertEquals(listOf(2L), repository.snapshot().map { it.songId })
    }

    @Test
    fun clearVacíaLaCola() = runBlocking {
        repository.enqueue(item(songId = 1L))
        repository.enqueue(item(songId = 2L))

        repository.clear()

        assertEquals(0, repository.count())
        assertTrue(repository.snapshot().isEmpty())
    }

    private fun item(songId: Long) = PendingTagItem(
        songId = songId,
        path = "/music/$songId.mp3",
        title = "Canción $songId",
        artist = "Artista",
        album = "Álbum",
        queuedAt = 1_700_000_000_000L + songId
    )
}
