/*
 * Copyright (c) 2026 RetroMusicPlayer contributors.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 */
package code.name.monkey.retromusic.service.tasks

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** I3 — tests del centro de tareas en memoria (N13). */
class TaskCenterTest {

    private val handles = mutableListOf<TaskHandle>()

    @Before
    fun setUp() {
        handles.clear()
        TaskCenter.clearFinished()
    }

    @After
    fun tearDown() {
        handles.forEach { handle ->
            if (handle.isActive) handle.complete()
            TaskCenter.remove(handle.id)
        }
        handles.clear()
        TaskCenter.clearFinished()
    }

    private fun track(handle: TaskHandle): TaskHandle {
        handles.add(handle)
        return handle
    }

    private fun infoOf(id: String): TaskInfo? =
        TaskCenter.tasks.value.firstOrNull { it.id == id }

    @Test
    fun start_registraTareaRunning() {
        val handle = track(TaskCenter.start(TaskKind.ANALYSIS, "Analizar biblioteca"))
        val info = infoOf(handle.id)
        assertEquals(TaskState.RUNNING, info?.state)
        assertEquals(TaskKind.ANALYSIS, info?.kind)
        assertEquals("Analizar biblioteca", info?.title)
        assertEquals("", info?.detail)
        assertNull(info?.progress)
        assertTrue(info?.isActive == true)
        assertTrue(handle.isActive)
        assertFalse(handle.isPaused)
        assertFalse(handle.isCancelled)
    }

    @Test
    fun updateProgress_cambiaProgresoYDetalle() {
        val handle = track(TaskCenter.start(TaskKind.DOWNLOAD, "Descargar", canPause = true))
        handle.updateProgress(0.5f, "Mitad")
        var info = infoOf(handle.id)
        assertEquals(0.5f, info?.progress)
        assertEquals("Mitad", info?.detail)

        // progress=null conserva el anterior; detail=null también.
        handle.updateProgress(null, "Sigue")
        info = infoOf(handle.id)
        assertEquals(0.5f, info?.progress)
        assertEquals("Sigue", info?.detail)
    }

    @Test
    fun complete_marcaCompletadaConProgreso1() {
        val handle = track(TaskCenter.start(TaskKind.MODEL, "Modelo"))
        handle.updateProgress(0.3f, "Descargando")
        handle.complete("Listo")
        val info = infoOf(handle.id)
        assertEquals(TaskState.COMPLETED, info?.state)
        assertEquals(1f, info?.progress)
        assertEquals("Listo", info?.detail)
        assertFalse(info?.isActive == true)
        assertFalse(handle.isActive)
    }

    @Test
    fun fail_mantieneProgresoYEstadoFailed() {
        val handle = track(TaskCenter.start(TaskKind.ANALYSIS, "Analizar"))
        handle.updateProgress(0.25f, "Leyendo")
        handle.fail("Sin permiso")
        val info = infoOf(handle.id)
        assertEquals(TaskState.FAILED, info?.state)
        assertEquals(0.25f, info?.progress)
        assertEquals("Sin permiso", info?.detail)
        assertFalse(handle.isActive)
    }

    @Test
    fun togglePause_soloAfectaTareasPausables() {
        val pausable = track(TaskCenter.start(TaskKind.DOWNLOAD, "Descarga", canPause = true))
        val simple = track(TaskCenter.start(TaskKind.ANALYSIS, "Análisis", canPause = false))

        TaskCenter.togglePause(simple.id)
        assertEquals(TaskState.RUNNING, infoOf(simple.id)?.state)
        assertFalse(simple.isPaused)

        TaskCenter.togglePause(pausable.id)
        assertEquals(TaskState.PAUSED, infoOf(pausable.id)?.state)
        assertTrue(pausable.isPaused)

        TaskCenter.togglePause(pausable.id)
        assertEquals(TaskState.RUNNING, infoOf(pausable.id)?.state)
        assertFalse(pausable.isPaused)
    }

    @Test
    fun awaitActive_bloqueaMientrasPausadoYReanuda() = runBlocking {
        val handle = track(TaskCenter.start(TaskKind.DOWNLOAD, "Pausable", canPause = true))
        TaskCenter.togglePause(handle.id)
        var resumed = false
        val job = launch {
            handle.awaitActive()
            resumed = true
        }
        delay(250)
        assertFalse("No debe seguir mientras está en pausa", resumed)
        TaskCenter.togglePause(handle.id)
        withTimeout(2_000) { job.join() }
        assertTrue(resumed)
    }

    @Test
    fun awaitActive_lanzaTaskCancelledExceptionAlCancelar() = runBlocking {
        val handle = track(TaskCenter.start(TaskKind.DOWNLOAD, "Cancelable", canPause = true))
        TaskCenter.togglePause(handle.id)
        var cancelled = false
        val job = launch {
            try {
                handle.awaitActive()
            } catch (_: TaskCancelledException) {
                cancelled = true
            }
        }
        delay(150)
        TaskCenter.cancel(handle.id)
        withTimeout(2_000) { job.join() }
        assertTrue(cancelled)
    }

    @Test
    fun cancel_marcaCanceladaEjecutaOnCancelUnaVezYNoPropagaErrores() {
        var onCancelCalls = 0
        val handle = track(
            TaskCenter.start(TaskKind.DOWNLOAD, "Descarga", onCancel = {
                onCancelCalls++
                throw IllegalStateException("fallo del callback")
            })
        )
        TaskCenter.cancel(handle.id)
        TaskCenter.cancel(handle.id)
        assertEquals(1, onCancelCalls)
        assertTrue(handle.isCancelled)
        assertFalse(handle.isActive)
        val info = infoOf(handle.id)
        assertEquals(TaskState.CANCELLED, info?.state)
        assertEquals("Cancelada", info?.detail)

        // Un complete/fail posterior no debe pisar el estado cancelado.
        handle.complete("tarde")
        assertEquals(TaskState.CANCELLED, infoOf(handle.id)?.state)
    }

    @Test
    fun awaitActive_noContinúaAlCompletarMientrasPausado() = runBlocking {
        val handle = track(TaskCenter.start(TaskKind.DOWNLOAD, "Pausable", canPause = true))
        TaskCenter.togglePause(handle.id)
        var continued = false
        val job = launch {
            try {
                handle.awaitActive()
                continued = true
            } catch (_: CancellationException) {
            }
        }
        delay(150)
        handle.complete()
        withTimeout(2_000) { job.join() }
        assertFalse(continued)
        assertFalse(handle.isActive)
        assertFalse(handle.isPaused)
    }

    @Test
    fun awaitActive_noContinúaAlFallarMientrasPausado() = runBlocking {
        val handle = track(TaskCenter.start(TaskKind.ANALYSIS, "Pausable", canPause = true))
        TaskCenter.togglePause(handle.id)
        var continued = false
        val job = launch {
            try {
                handle.awaitActive()
                continued = true
            } catch (_: CancellationException) {
            }
        }
        delay(150)
        handle.fail("error")
        withTimeout(2_000) { job.join() }
        assertFalse(continued)
        assertFalse(handle.isActive)
        assertFalse(handle.isPaused)
    }

    @Test
    fun clearFinished_eliminaSoloTerminadas() {
        val active = track(TaskCenter.start(TaskKind.ANALYSIS, "Activa"))
        val done = track(TaskCenter.start(TaskKind.ANALYSIS, "Terminada"))
        done.complete()
        TaskCenter.clearFinished()
        assertEquals(active.id, infoOf(active.id)?.id)
        assertNull(infoOf(done.id))
    }

    @Test
    fun remove_ignoraActivasYEliminaTerminadas() {
        val handle = track(TaskCenter.start(TaskKind.MODEL, "Modelo"))
        TaskCenter.remove(handle.id)
        assertTrue(infoOf(handle.id) != null)
        handle.fail("error")
        TaskCenter.remove(handle.id)
        assertNull(infoOf(handle.id))
    }

    @Test
    fun trimFinished_respetaTopeDe30() {
        repeat(35) { index ->
            val handle = track(TaskCenter.start(TaskKind.ANALYSIS, "Tarea $index"))
            handle.complete()
        }
        val tasks = TaskCenter.tasks.value
        assertEquals(30, tasks.size)
        assertNull(infoOf(handles.first().id))
        assertTrue(infoOf(handles.last().id) != null)
        assertTrue(tasks.all { it.state == TaskState.COMPLETED })
    }
}
