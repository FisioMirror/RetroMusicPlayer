package code.name.monkey.retromusic.service.djia

import code.name.monkey.retromusic.model.Song

/**
 * DjSessionState — Estado compartido de sesión DJ entre actividades y servicio.
 *
 * Centraliza el estado de la sesión DJ actual para que `DjSessionActivity`,
 * `MusicService` y `CrossFadePlayer` compartan el mismo estado sin duplicación.
 *
 * Lógica 100% puro: sin imports de Android.
 */
data class DjSessionState(
    val isActive: Boolean = false,
    val currentRules: DjIaEngine.MixRules = DjIaEngine.MixRules(),
    val currentMix: DjIaEngine.MixResult? = null,
    val currentBlockIndex: Int = 0,
    val totalBlocks: Int = 0,
    val startedAtMs: Long = 0L,
    val currentSong: Song? = null,
    val nextSong: Song? = null,
    val sessionTitle: String = "",
    val totalMinutes: Int = 0,
    val playedMinutes: Int = 0,
    val dayPart: DayPart? = null
) {
    /** Progreso de la sesión en porcentaje (0..100). */
    val progressPercent: Int get() =
        if (totalMinutes <= 0) 0 else (playedMinutes * 100 / totalMinutes).coerceIn(0, 100)

    /** ¿Hay siguiente bloque? */
    val hasNextBlock: Boolean get() = currentBlockIndex < totalBlocks - 1

    /** ¿Hay bloque anterior? */
    val hasPreviousBlock: Boolean get() = currentBlockIndex > 0

    /** Título legible de la sesión actual. */
    val displayTitle: String get() = sessionTitle.ifBlank { "Sesión DJ" }

    companion object {
        val EMPTY = DjSessionState()

        fun active(
            rules: DjIaEngine.MixRules,
            mix: DjIaEngine.MixResult,
            dayPart: DayPart? = null
        ): DjSessionState = DjSessionState(
            isActive = true,
            currentRules = rules,
            currentMix = mix,
            currentBlockIndex = 0,
            totalBlocks = mix.blocks.size,
            startedAtMs = System.currentTimeMillis(),
            sessionTitle = mix.title,
            totalMinutes = mix.totalMinutes,
            dayPart = dayPart
        )
    }

    /** Avanza al siguiente bloque. */
    fun nextBlock(): DjSessionState = copy(
        currentBlockIndex = (currentBlockIndex + 1).coerceAtMost(totalBlocks - 1)
    )

    /** Retrocede al bloque anterior. */
    fun previousBlock(): DjSessionState = copy(
        currentBlockIndex = (currentBlockIndex - 1).coerceAtLeast(0)
    )

    /** Actualiza la canción actual. */
    fun withCurrentSong(song: Song): DjSessionState = copy(currentSong = song)

    /** Actualiza la canción siguiente. */
    fun withNextSong(song: Song): DjSessionState = copy(nextSong = song)

    /** Actualiza minutos reproducir. */
    fun withPlayedMinutes(minutes: Int): DjSessionState = copy(
        playedMinutes = minutes.coerceIn(0, totalMinutes)
    )

    /** Detiene la sesión. */
    fun stop(): DjSessionState = copy(isActive = false)

    /** Reinicia la sesión. */
    fun reset(): DjSessionState = EMPTY
}
