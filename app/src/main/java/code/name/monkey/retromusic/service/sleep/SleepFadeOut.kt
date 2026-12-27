package code.name.monkey.retromusic.service.sleep

import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.core.animation.doOnEnd

/**
 * N7 — Fundido de salida del temporizador. Curva desacelerada: el volumen baja rápido al
 * principio y muy suave al final, que es como se percibe natural al quedarse dormido.
 */
class SleepFadeOut(
    private val setVolume: (Float) -> Unit,
    private val onFinished: () -> Unit,
) {
    private var animator: ValueAnimator? = null
    private var cancelled = false

    val isRunning: Boolean get() = animator?.isRunning == true

    fun start(durationMs: Long) {
        cancel(restoreVolume = false)
        cancelled = false
        if (durationMs <= 0) {
            onFinished()
            return
        }
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { setVolume(it.animatedValue as Float) }
            doOnEnd {
                if (!cancelled) {
                    onFinished()
                    setVolume(1f)
                }
            }
            start()
        }
    }

    fun cancel(restoreVolume: Boolean = true) {
        val wasRunning = animator != null
        cancelled = true
        animator?.cancel()
        animator = null
        if (restoreVolume && wasRunning) setVolume(1f)
    }
}
