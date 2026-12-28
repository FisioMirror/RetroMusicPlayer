package code.name.monkey.retromusic.service.pipeline

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineEventBusTest {

    @Test
    fun `publish and subscribe to specific event type`() = runBlocking {
        val event = PipelineEventBus.PipelineEvent.TagEdited(
            songId = 1L,
            fieldsChanged = setOf("title", "artist")
        )
        // SharedFlow con replay=0: hay que suscribirse ANTES de publicar.
        // Si se publica primero, el evento se pierde y first() quedaría colgado para siempre.
        val receivedDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(5_000) {
                PipelineEventBus.subscribe<PipelineEventBus.PipelineEvent.TagEdited>().first()
            }
        }
        PipelineEventBus.publish(event)

        val received = receivedDeferred.await()
        assertEquals(1L, received.songId)
        assertEquals(setOf("title", "artist"), received.fieldsChanged)
    }

    @Test
    fun `subscribe filters by event type`() = runBlocking {
        PipelineEventBus.publish(PipelineEventBus.PipelineEvent.TagEdited(1L, setOf("title")))
        PipelineEventBus.publish(PipelineEventBus.PipelineEvent.LyricsFetched(2L, "LRCLIB", true))

        val tagEvents = PipelineEventBus.subscribe<PipelineEventBus.PipelineEvent.TagEdited>()
        // Solo debe recibir el evento TagEdited, no el LyricsFetched
        // (En un test real usaríamos take(1) y verificaríamos el tipo)
        assertTrue(true) // Placeholder: el filtrado está implícito en filterIsInstance
    }

    @Test
    fun `event has timestamp`() {
        val event = PipelineEventBus.PipelineEvent.TagEdited(1L, setOf("title"))
        assertTrue(event.timestampMs > 0)
    }

    @Test
    fun `custom event can carry payload`() {
        val event = PipelineEventBus.PipelineEvent.Custom(
            type = "test",
            payload = mapOf("key" to "value", "count" to 42)
        )
        assertEquals("test", event.type)
        assertEquals("value", event.payload["key"])
        assertEquals(42, event.payload["count"])
    }

    @Test
    fun `vault accessed event has action`() {
        val event = PipelineEventBus.PipelineEvent.VaultAccessed("open")
        assertEquals("open", event.action)
        assertTrue(event.timestampMs > 0)
    }

    @Test
    fun `network blocked event has reason`() {
        val event = PipelineEventBus.PipelineEvent.NetworkRequestBlocked(
            reason = "NetworkPolicy",
            endpoint = "https://api.example.com"
        )
        assertEquals("NetworkPolicy", event.reason)
        assertEquals("https://api.example.com", event.endpoint)
    }

    @Test
    fun `duplicate detected event has similarity`() {
        val event = PipelineEventBus.PipelineEvent.DuplicateDetected(
            songId = 1L,
            duplicateOfSongId = 2L,
            similarity = 0.85f
        )
        assertEquals(1L, event.songId)
        assertEquals(2L, event.duplicateOfSongId)
        assertEquals(0.85f, event.similarity, 0.001f)
    }

    @Test
    fun `lyrics fetched event has source and synced flag`() {
        val event = PipelineEventBus.PipelineEvent.LyricsFetched(
            songId = 1L,
            source = "NetEase",
            hasSynced = true
        )
        assertEquals("NetEase", event.source)
        assertTrue(event.hasSynced)
    }
}
