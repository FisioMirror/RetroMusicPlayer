package code.name.monkey.retromusic.service.loudness

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import code.name.monkey.retromusic.App
import code.name.monkey.retromusic.db.DjAudioFeaturesDao
import code.name.monkey.retromusic.helper.MusicPlayerRemote
import code.name.monkey.retromusic.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.java.KoinJavaComponent
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

/**
 * N6 — Puente entre preferencias, etiquetas, análisis DJ y los reproductores.
 *
 * Los reproductores ([code.name.monkey.retromusic.service.CrossFadePlayer] y
 * [code.name.monkey.retromusic.service.RetroExoPlayer]) piden [resolve] al cargar una pista y
 * multiplican el factor devuelto por su volumen. Si la pista no tiene tags pero el DJ-IA ya
 * midió su loudness por DSP, el valor se carga en segundo plano y se avisa a los listeners para
 * reajustar el volumen sin cortar el audio.
 */
object LoudnessPlayback {

    private const val TAG = "LoudnessPlayback"

    const val PREF_MODE = "replaygain_mode"
    const val PREF_PREAMP = "replaygain_preamp"
    const val PREF_UNTAGGED_PREAMP = "replaygain_untagged_preamp"
    const val PREF_PREVENT_CLIPPING = "replaygain_prevent_clipping"
    const val PREF_USE_MEASURED = "replaygain_use_measured"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val measuredLufs = ConcurrentHashMap<Long, Float>()
    private val missingMeasured = ConcurrentHashMap.newKeySet<Long>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile
    var lastDecision: Pair<Long, LoudnessNormalizer.Decision>? = null
        private set

    private val prefs: SharedPreferences
        get() = PreferenceManager.getDefaultSharedPreferences(App.getContext())

    val mode: LoudnessNormalizer.Mode
        get() = LoudnessNormalizer.Mode.from(prefs.getString(PREF_MODE, "off"))

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** Llamar cuando cambian las preferencias: todos los reproductores recalculan. */
    fun notifySettingsChanged() {
        ReplayGainTagReader.clearCache()
        listeners.forEach { runCatching { it() } }
    }

    /**
     * Calcula el factor 0..1 para [song]. [plainFile] permite pasar la copia descifrada de una
     * pista del baúl (los blobs cifrados no tienen tags legibles).
     */
    fun resolve(context: Context, song: Song?, plainFile: File? = null): LoudnessNormalizer.Decision {
        val current = mode
        if (song == null || song == Song.emptySong || current == LoudnessNormalizer.Mode.OFF) {
            return LoudnessNormalizer.Decision.UNITY
        }
        return try {
            val file = plainFile ?: song.data.takeIf { it.isNotBlank() }?.let(::File)
            var info = file?.let(ReplayGainTagReader::read) ?: LoudnessNormalizer.GainInfo.EMPTY
            if (prefs.getBoolean(PREF_USE_MEASURED, true)) {
                val lufs = measuredLufs[song.id]
                if (lufs != null) {
                    info = info.copy(measuredLufs = lufs)
                } else if (info.trackGainDb == null && info.r128TrackGainDb == null) {
                    prefetchMeasured(song.id)
                }
            }
            val decision = LoudnessNormalizer.decide(
                info = info,
                mode = current,
                useAlbum = isAlbumContext(song),
                preampDb = prefs.getString(PREF_PREAMP, "0")?.toFloatOrNull() ?: 0f,
                untaggedPreampDb = prefs.getString(PREF_UNTAGGED_PREAMP, "0")?.toFloatOrNull() ?: 0f,
                preventClipping = prefs.getBoolean(PREF_PREVENT_CLIPPING, true),
            )
            lastDecision = song.id to decision
            decision
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve loudness gain", e)
            LoudnessNormalizer.Decision.UNITY
        }
    }

    private fun isAlbumContext(song: Song): Boolean {
        val queue = runCatching { MusicPlayerRemote.playingQueue }.getOrNull().orEmpty()
        if (queue.isEmpty()) return false
        val position = runCatching { MusicPlayerRemote.position }.getOrDefault(-1)
        // Buscar la ocurrencia más cercana a la posición actual (la pista puede repetirse).
        val index = queue.indices
            .filter { queue[it].id == song.id }
            .minByOrNull { kotlin.math.abs(it - position) } ?: return false
        return LoudnessNormalizer.isAlbumContext(
            currentAlbumId = song.albumId,
            previousAlbumId = queue.getOrNull(index - 1)?.albumId,
            nextAlbumId = queue.getOrNull(index + 1)?.albumId,
        )
    }

    private fun prefetchMeasured(songId: Long) {
        if (missingMeasured.contains(songId)) return
        missingMeasured.add(songId)
        scope.launch {
            val lufs = runCatching {
                val dao = KoinJavaComponent.get<DjAudioFeaturesDao>(DjAudioFeaturesDao::class.java)
                dao.getForSong(songId)
                    ?.takeIf { it.source == "dsp" && it.loudness > -70f && it.loudness < 5f }
                    ?.loudness
            }.getOrNull()
            if (lufs != null) {
                measuredLufs[songId] = lufs
                missingMeasured.remove(songId)
                withContext(Dispatchers.Main) { listeners.forEach { runCatching { it() } } }
            }
        }
    }
}
