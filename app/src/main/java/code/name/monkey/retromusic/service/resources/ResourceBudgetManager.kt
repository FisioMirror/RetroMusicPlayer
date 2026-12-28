package code.name.monkey.retromusic.service.resources

/**
 * ResourceBudgetManager — Presupuestos de recursos por modo de operación.
 *
 * Define qué operaciones están permitidas según el nivel de recursos disponibles
 * (ligero, normal, pesado). Permite al sistema degradar gracefully cuando hay
 * poca RAM, batería baja, o el dispositivo está en modo ahorro de energía.
 *
 * Modos:
 *  - LIGHT: solo operaciones esenciales, sin análisis pesado ni LLM
 *  - NORMAL: operaciones estándar, análisis bajo demanda
 *  - HEAVY: todas las operaciones, análisis completo, LLM local
 *
 * Lógica 100% puro: sin imports de Android.
 */
object ResourceBudgetManager {

    enum class ResourceMode { LIGHT, NORMAL, HEAVY }

    enum class Operation {
        PLAY_AUDIO,           // Reproduccion basica - siempre permitido
        CROSSFADE,            // Crossfade adaptativo
        ANALYZE_AUDIO_TAGS,   // Analizar tags de audio (BPM, energia, etc.)
        ANALYZE_FULL_DSP,     // Analisis DSP completo (silencios, loudness)
        RUN_LOCAL_LLM,        // Ejecutar LLM local
        DOWNLOAD_MODEL,       // Descargar modelo de IA
        SYNC_SCROBBLE,        // Sincronizar scrobbling
        FETCH_ONLINE_METADATA,// Obtener metadatos online
        FETCH_LYRICS,         // Obtener letras online
        GENERATE_ARTWORK,     // Generar portadas
        BACKUP_LIBRARY,       // Backup de biblioteca
        DEEP_SCAN_LIBRARY     // Escaneo profundo de biblioteca
    }

    /** Presupuesto de recursos para un modo. */
    data class ResourceBudget(
        val mode: ResourceMode,
        val maxConcurrentTasks: Int,
        val maxMemoryMb: Int,
        val allowNetwork: Boolean,
        val allowModelDownload: Boolean,
        val allowLocalLlm: Boolean,
        val allowDeepScan: Boolean,
        val analysisPriority: AnalysisPriority
    )

    enum class AnalysisPriority { LOW, NORMAL, HIGH }

    private val budgets = mapOf(
        ResourceMode.LIGHT to ResourceBudget(
            mode = ResourceMode.LIGHT,
            maxConcurrentTasks = 1,
            maxMemoryMb = 128,
            allowNetwork = false,
            allowModelDownload = false,
            allowLocalLlm = false,
            allowDeepScan = false,
            analysisPriority = AnalysisPriority.LOW
        ),
        ResourceMode.NORMAL to ResourceBudget(
            mode = ResourceMode.NORMAL,
            maxConcurrentTasks = 3,
            maxMemoryMb = 512,
            allowNetwork = true,
            allowModelDownload = true,
            allowLocalLlm = false,
            allowDeepScan = true,
            analysisPriority = AnalysisPriority.NORMAL
        ),
        ResourceMode.HEAVY to ResourceBudget(
            mode = ResourceMode.HEAVY,
            maxConcurrentTasks = 6,
            maxMemoryMb = 2048,
            allowNetwork = true,
            allowModelDownload = true,
            allowLocalLlm = true,
            allowDeepScan = true,
            analysisPriority = AnalysisPriority.HIGH
        )
    )

    /** Obtiene el presupuesto para un modo. */
    fun budgetFor(mode: ResourceMode): ResourceBudget = budgets[mode] ?: budgets[ResourceMode.NORMAL]!!

    /**
     * Determina si una operacion esta permitida en el modo actual.
     *
     * @param mode Modo de recursos actual.
     * @param operation Operacion a verificar.
     * @return true si la operacion esta permitida.
     */
    fun isOperationAllowed(mode: ResourceMode, operation: Operation): Boolean {
        val budget = budgetFor(mode)
        return when (operation) {
            Operation.PLAY_AUDIO -> true // Siempre permitido
            Operation.CROSSFADE -> mode != ResourceMode.LIGHT
            Operation.ANALYZE_AUDIO_TAGS -> mode != ResourceMode.LIGHT
            Operation.ANALYZE_FULL_DSP -> mode == ResourceMode.HEAVY ||
                (mode == ResourceMode.NORMAL && budget.analysisPriority == AnalysisPriority.HIGH)
            Operation.RUN_LOCAL_LLM -> budget.allowLocalLlm
            Operation.DOWNLOAD_MODEL -> budget.allowModelDownload
            Operation.SYNC_SCROBBLE -> budget.allowNetwork
            Operation.FETCH_ONLINE_METADATA -> budget.allowNetwork
            Operation.FETCH_LYRICS -> budget.allowNetwork
            Operation.GENERATE_ARTWORK -> mode != ResourceMode.LIGHT
            Operation.BACKUP_LIBRARY -> mode != ResourceMode.LIGHT
            Operation.DEEP_SCAN_LIBRARY -> budget.allowDeepScan
        }
    }

    /**
     * Determina el modo de recursos adecuado segun el estado del dispositivo.
     *
     * @param availableMemoryMb Memoria disponible en MB.
     * @param isBatteryLow Si la bateria esta baja.
     * @param isPowerSaver Si el modo ahorro de energia esta activo.
     * @param userPreference Preferencia explicita del usuario (null = auto).
     * @return Modo recomendado.
     */
    fun recommendMode(
        availableMemoryMb: Int,
        isBatteryLow: Boolean = false,
        isPowerSaver: Boolean = false,
        userPreference: ResourceMode? = null
    ): ResourceMode {
        // Si el usuario tiene una preference explicita, respetarla
        userPreference?.let { return it }

        // Degradar segun recursos disponibles
        return when {
            isPowerSaver || availableMemoryMb < 256 || isBatteryLow -> ResourceMode.LIGHT
            availableMemoryMb < 512 -> ResourceMode.NORMAL
            else -> ResourceMode.HEAVY
        }
    }

    /**
     * Lista de operaciones permitidas en un modo.
     *
     * @param mode Modo de recursos.
     * @return Lista de operaciones permitidas.
     */
    fun allowedOperations(mode: ResourceMode): List<Operation> =
        Operation.entries.filter { isOperationAllowed(mode, it) }

    /**
     * Lista de operaciones bloqueadas en un modo.
     *
     * @param mode Modo de recursos.
     * @return Lista de operaciones bloqueadas.
     */
    fun blockedOperations(mode: ResourceMode): List<Operation> =
        Operation.entries.filter { !isOperationAllowed(mode, it) }

    /**
     * Estima el uso de memoria de una operacion en MB.
     *
     * @param operation Operacion a estimar.
     * @return Estimacion de memoria en MB (0 si no aplica).
     */
    fun estimateMemoryMb(operation: Operation): Int = when (operation) {
        Operation.PLAY_AUDIO -> 32
        Operation.CROSSFADE -> 64
        Operation.ANALYZE_AUDIO_TAGS -> 128
        Operation.ANALYZE_FULL_DSP -> 256
        Operation.RUN_LOCAL_LLM -> 1024
        Operation.DOWNLOAD_MODEL -> 512
        Operation.SYNC_SCROBBLE -> 16
        Operation.FETCH_ONLINE_METADATA -> 32
        Operation.FETCH_LYRICS -> 32
        Operation.GENERATE_ARTWORK -> 64
        Operation.BACKUP_LIBRARY -> 128
        Operation.DEEP_SCAN_LIBRARY -> 256
    }

    /**
     * Verifica si una operacion cabe en el presupuesto de memoria.
     *
     * @param mode Modo de recursos actual.
     * @param operation Operacion a verificar.
     * @param currentUsageMb Uso de memoria actual en MB.
     * @return true si la operacion cabe en el presupuesto.
     */
    fun fitsInBudget(mode: ResourceMode, operation: Operation, currentUsageMb: Int): Boolean {
        val budget = budgetFor(mode)
        val needed = estimateMemoryMb(operation)
        return (currentUsageMb + needed) <= budget.maxMemoryMb
    }
}
