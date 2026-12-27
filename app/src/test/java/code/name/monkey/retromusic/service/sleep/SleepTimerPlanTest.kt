package code.name.monkey.retromusic.service.sleep

import code.name.monkey.retromusic.service.MusicService
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerPlanTest {

    @Test
    fun fadeStartsBeforeDeadline() {
        val plan = SleepTimerController.plan(1_000L, 30 * 60_000L, false, true, 45_000L)
        assertEquals(1_000L + 30 * 60_000L - 45_000L, plan.triggerAtElapsed)
        assertEquals(SleepTimerController.ACTION_SLEEP_FADE, plan.action)
        assertEquals(45_000L, plan.fadeMs)
    }

    @Test
    fun fadeNeverLongerThanTimer() {
        val plan = SleepTimerController.plan(0L, 20_000L, false, true, 45_000L)
        assertEquals(0L, plan.triggerAtElapsed)
        assertEquals(20_000L, plan.fadeMs)
    }

    @Test
    fun finishSongIgnoresFade() {
        val plan = SleepTimerController.plan(0L, 60_000L, true, true, 45_000L)
        assertEquals(60_000L, plan.triggerAtElapsed)
        assertEquals(MusicService.ACTION_PENDING_QUIT, plan.action)
    }

    @Test
    fun noFadeQuitsAtDeadline() {
        val plan = SleepTimerController.plan(0L, 60_000L, false, false, 45_000L)
        assertEquals(MusicService.ACTION_QUIT, plan.action)
        assertEquals(60_000L, plan.triggerAtElapsed)
    }
}
