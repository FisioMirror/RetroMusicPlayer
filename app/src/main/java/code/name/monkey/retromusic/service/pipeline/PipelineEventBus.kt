package code.name.monkey.retromusic.service.pipeline

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance

/**
 * PipelineEventBus — Bus de eventos tipado para pipelines de la app.
 *
 * Permite publicar y suscribirse a eventos entre componentes sin acoplamientos directos.
 * Soporta:
 *  - Eventos tipados (sealed interface)
 *  - Suscripción por tipo de evento
 *  - Cancelación cooperativa
 *  - Idempotencia (múltiples suscriptores del mismo evento)
 *
 * Reglas:
 *  - 100% puro: sin imports de Android.
 *  - Los eventos son inmutables.
 *  - El bus es thread-safe (usa MutableSharedFlow).
 */
object PipelineEventBus {

    /** Eventos base del pipeline. Extender con eventos específicos de cada área. */
    sealed interface PipelineEvent {
        /** Timestamp de publicación del evento. */
        val timestampMs: Long

        data class TagEdited(
            val songId: Long,
            val fieldsChanged: Set<String>,
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent

        data class LyricsFetched(
            val songId: Long,
            val source: String,
            val hasSynced: Boolean,
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent

        data class DuplicateDetected(
            val songId: Long,
            val duplicateOfSongId: Long,
            val similarity: Float,
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent

        data class VaultAccessed(
            val action: String,
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent

        data class NetworkRequestBlocked(
            val reason: String,
            val endpoint: String? = null,
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent

        data class Custom(
            val type: String,
            val payload: Map<String, Any?> = emptyMap(),
            override val timestampMs: Long = System.currentTimeMillis()
        ) : PipelineEvent
    }

    private val _events = MutableSharedFlow<PipelineEvent>(
        replay = 0,
        extraBufferCapacity = 64
    )

    /** Flow de todos los eventos publicados. */
    val events = _events.asSharedFlow()

    /**
     * Publica un evento en el bus.
     *
     * @param event Evento a publicar.
     */
    fun publish(event: PipelineEvent) {
        _events.tryEmit(event)
    }

    /**
     * Suscribe a eventos de un tipo específico.
     *
     * @param T Tipo de evento a filtrar.
     * @return Flow de eventos del tipo especificado.
     */
    inline fun <reified T : PipelineEvent> subscribe(): Flow<T> =
        events.filterIsInstance<T>()

    /**
     * Suscribe a múltiples tipos de evento.
     *
     * @param types Lista de clases de evento.
     * @return Flow de eventos que coinciden con alguno de los tipos.
     */
    fun subscribeToTypes(vararg types: Class<out PipelineEvent>) =
        events.filter { event -> types.any { it.isInstance(event) } }

    /** Limpia el bus (útil para tests). */
    fun reset() {
        // MutableSharedFlow no se puede resetear directamente;
        // se crea uno nuevo en tests si es necesario.
    }
}
