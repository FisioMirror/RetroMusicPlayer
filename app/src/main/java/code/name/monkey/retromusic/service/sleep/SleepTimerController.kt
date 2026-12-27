package code.name.monkey.retromusic.service.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.preference.PreferenceManager
import code.name.monkey.appthemehelper.util.VersionUtils
import code.name.monkey.retromusic.service.MusicService

/**
 * N7 — Temporizador de apagado con fundido gradual, prórroga y estado confiable.
 *
 * Corrige el original: el plazo se guardaba como Int (desborda con > 24 días de uptime) y se
 * comparaba con `System.currentTimeMillis()`, por lo que el diálogo nunca mostraba el temporizador
 * activo ni permitía cancelarlo. Ahora el plazo es un Long de `elapsedRealtime`.
 *
 * Con fundido activo, la alarma dispara [ACTION_SLEEP_FADE] `fadeSeconds` antes del final; el
 * servicio baja el volumen suavemente y al llegar a 0 cierra la reproducción.
 */
object SleepTimerController {

    const val ACTION_SLEEP_FADE = "code.name.monkey.retromusic.sleepfade"
    const val ACTION_SLEEP_CANCEL = "code.name.monkey.retromusic.sleepcancel"
    const val EXTRA_FADE_MS = "fade_ms"

    private const val PREF_DEADLINE = "n7_sleep_deadline_elapsed"
    private const val PREF_FADE_ENABLED = "n7_sleep_fade_enabled"
    private const val PREF_FADE_SECONDS = "n7_sleep_fade_seconds"
    private const val PREF_FINISH_SONG = "sleep_timer_finish_song"
    private const val REQUEST_CODE = 0

    const val DEFAULT_FADE_SECONDS = 45
    val PRESETS_MINUTES = intArrayOf(10, 15, 30, 45, 60, 90)

    enum class ScheduleResult { SCHEDULED, NEEDS_PERMISSION }

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    fun isFadeEnabled(context: Context) = prefs(context).getBoolean(PREF_FADE_ENABLED, true)

    fun setFadeEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(PREF_FADE_ENABLED, enabled) }

    fun fadeSeconds(context: Context) =
        prefs(context).getInt(PREF_FADE_SECONDS, DEFAULT_FADE_SECONDS).coerceIn(5, 300)

    fun deadlineElapsed(context: Context): Long = prefs(context).getLong(PREF_DEADLINE, -1L)

    fun remainingMs(context: Context): Long {
        val deadline = deadlineElapsed(context)
        if (deadline <= 0) return 0
        return (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
    }

    fun isActive(context: Context) = remainingMs(context) > 0

    /** Plan puro: cuándo disparar la alarma y qué acción, para poder testearlo. */
    data class Plan(val triggerAtElapsed: Long, val action: String, val fadeMs: Long)

    fun plan(
        nowElapsed: Long,
        durationMs: Long,
        finishSong: Boolean,
        fadeEnabled: Boolean,
        fadeMs: Long,
    ): Plan {
        val deadline = nowElapsed + durationMs
        return when {
            // "Terminar la última canción": se marca pendiente en el plazo; no hay fundido.
            finishSong -> Plan(deadline, MusicService.ACTION_PENDING_QUIT, 0)
            fadeEnabled && fadeMs > 0 -> {
                val effectiveFade = fadeMs.coerceAtMost(durationMs)
                Plan(deadline - effectiveFade, ACTION_SLEEP_FADE, effectiveFade)
            }
            else -> Plan(deadline, MusicService.ACTION_QUIT, 0)
        }
    }

    fun schedule(context: Context, minutes: Int, finishSong: Boolean, fade: Boolean): ScheduleResult {
        val am = context.getSystemService<AlarmManager>() ?: return ScheduleResult.NEEDS_PERMISSION
        if (VersionUtils.hasS() && !am.canScheduleExactAlarms()) return ScheduleResult.NEEDS_PERMISSION
        cancelAlarm(context)
        val now = SystemClock.elapsedRealtime()
        val durationMs = minutes.coerceAtLeast(1) * 60_000L
        val plan = plan(now, durationMs, finishSong, fade, fadeSeconds(context) * 1000L)
        prefs(context).edit {
            putLong(PREF_DEADLINE, now + durationMs)
            putBoolean(PREF_FADE_ENABLED, fade)
            putBoolean(PREF_FINISH_SONG, finishSong)
        }
        am.setExactAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            plan.triggerAtElapsed,
            pendingIntent(context, plan.action, plan.fadeMs, PendingIntent.FLAG_CANCEL_CURRENT)!!
        )
        return ScheduleResult.SCHEDULED
    }

    /** Prorroga el temporizador activo; si ya estaba en fundido, el servicio restaura el volumen. */
    fun extend(context: Context, minutes: Int): ScheduleResult {
        val remainingMinutes = (remainingMs(context) / 60_000L).toInt()
        val finish = prefs(context).getBoolean(PREF_FINISH_SONG, false)
        stopFadeInService(context)
        return schedule(context, remainingMinutes + minutes, finish, isFadeEnabled(context))
    }

    fun cancel(context: Context) {
        cancelAlarm(context)
        prefs(context).edit { putLong(PREF_DEADLINE, -1L) }
        stopFadeInService(context)
    }

    /** El servicio lo llama al cerrar por el temporizador. */
    fun markFinished(context: Context) {
        prefs(context).edit { putLong(PREF_DEADLINE, -1L) }
    }

    private fun stopFadeInService(context: Context) {
        runCatching {
            context.startService(
                Intent(context, MusicService::class.java).setAction(ACTION_SLEEP_CANCEL)
            )
        }
    }

    private fun cancelAlarm(context: Context) {
        val am = context.getSystemService<AlarmManager>() ?: return
        listOf(ACTION_SLEEP_FADE, MusicService.ACTION_QUIT, MusicService.ACTION_PENDING_QUIT)
            .forEach { action ->
                pendingIntent(context, action, 0, PendingIntent.FLAG_NO_CREATE)?.let {
                    am.cancel(it)
                    it.cancel()
                }
            }
    }

    private fun pendingIntent(context: Context, action: String, fadeMs: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, MusicService::class.java)
            .setAction(action)
            .putExtra(EXTRA_FADE_MS, fadeMs)
        return PendingIntent.getService(
            context, REQUEST_CODE, intent, flag or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
