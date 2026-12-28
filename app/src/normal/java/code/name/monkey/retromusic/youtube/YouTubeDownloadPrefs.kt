package code.name.monkey.retromusic.youtube

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import code.name.monkey.retromusic.YOUTUBE_DOWNLOAD_ENABLED
import code.name.monkey.retromusic.util.PreferenceUtil

/**
 * Preferencias para la descarga de YouTube (PoC).
 *
 * Todas son opt-in y default OFF. Ninguna clave de API se hardcodea.
 */
object YouTubeDownloadPrefs {

    /** Si la función de descarga de YouTube está habilitada. */
    val youtubeDownloadEnabled: Boolean
        get() = PreferenceUtil.youtubeDownloadEnabled

    /** Calidad de audio por defecto para descargas. */
    val youtubeDownloadQuality: AudioQuality
        get() {
            val key = PreferenceUtil.youtubeDownloadQuality
            return AudioQuality.values().firstOrNull { it.name == key } ?: AudioQuality.MEDIUM
        }

    /** Carpeta de destino de descargas (null = directorio privado de la app). */
    val youtubeDownloadFolder: String?
        get() = PreferenceUtil.youtubeDownloadFolder

    /** N4: opt-in leído con un Context (misma default SharedPreferences que PreferenceUtil). */
    fun isEnabled(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(YOUTUBE_DOWNLOAD_ENABLED, false)

    /** Activa o desactiva el opt-in de descarga de YouTube. */
    fun setEnabled(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putBoolean(YOUTUBE_DOWNLOAD_ENABLED, enabled)
        }
    }
}
