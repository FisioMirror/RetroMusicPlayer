/*
 * Copyright (c) 2020 Hemanth Savarla.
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
package code.name.monkey.retromusic.service

import android.app.Application
import code.name.monkey.retromusic.db.GenreAggRow
import code.name.monkey.retromusic.db.PlayEventDao
import code.name.monkey.retromusic.db.PlayEventEntity
import code.name.monkey.retromusic.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** D1/J2 — la pausa no corta el evento, los saltos registran lo escuchado y se guarda el origen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PlayEventRecorderTest {

    private var now = 1_000_000L
    private val dao = MemoryDao()

    private fun recorder(origin: PlaybackOrigin = DefaultPlaybackOrigin) =
        PlayEventRecorder(dao, origin, null) { now }

    private fun song(id: Long, duration: Long = 200_000L, data: String = "") = Song(
        id, "T$id", 1, 2020, duration, data, 0L, 1L, "Álbum", 1L, "Artista", null, null
    )

    @After
    fun tearDown() = PlaybackOriginTag.reset()

    @Test
    fun pausaYReanudacionSonUnSoloEvento() = runBlocking {
        val r = recorder()
        r.trackStarted(song(1))
        now += 40_000L
        r.trackPaused(40_000L)
        assertEquals("checkpoint al pausar", 1, dao.rows.size)
        assertEquals(0L, dao.rows.values.first().endedAt)
        now += 300_000L // tiempo en pausa: no cuenta
        r.trackResumed()
        now += 150_000L
        r.trackCompleted(190_000L)
        assertEquals(1, dao.rows.size)
        val e = dao.rows.values.first()
        assertEquals(190_000L, e.msPlayed)
        assertEquals(1, e.pauseCount)
        assertTrue(e.completed)
        assertTrue(e.endedAt > 0L)
    }

    @Test
    fun saltoRegistraLoEscuchadoYNoElOrigenDeLaSiguiente() = runBlocking {
        PlaybackOriginTag.mark(PlayEventEntity.ORIGIN_PLAYLIST, now)
        PlaybackOriginTag.onQueueOpened(now)
        val r = recorder()
        r.trackStarted(song(1))
        now += 25_000L
        r.currentOrigin = VaultPlaybackOrigin()
        r.trackStarted(song(2))
        val first = dao.rows.values.first { it.songId == 1L }
        assertTrue(first.skipped)
        assertEquals(25_000L, first.msPlayed)
        assertEquals(PlayEventEntity.ORIGIN_PLAYLIST, first.origin)
        assertEquals(PlayEventEntity.SOURCE_QUEUE, first.source)
        assertFalse(first.inVault)
    }

    @Test
    fun pausarDosVecesNoDuplicaPausas() = runBlocking {
        val r = recorder()
        r.trackStarted(song(1))
        now += 10_000L
        r.trackPaused(10_000L)
        r.trackPaused(10_000L)
        assertEquals(1, dao.rows.values.first().pauseCount)
    }

    @Test
    fun archivoComunSinMarcaQuedaManual() = runBlocking {
        val r = recorder()
        r.trackStarted(song(3, data = ""))
        now += 1_000L
        r.trackCompleted(1_000L)
        assertEquals(PlayEventEntity.ORIGIN_MANUAL, dao.rows.values.first().origin)
    }

    private class MemoryDao : PlayEventDao {
        val rows = linkedMapOf<Long, PlayEventEntity>()
        private var next = 1L
        override suspend fun insert(event: PlayEventEntity): Long {
            val id = next++
            rows[id] = event.copy(id = id)
            return id
        }
        override suspend fun update(event: PlayEventEntity) { rows[event.id] = event }
        override suspend fun getEvents(from: Long, to: Long, includeVault: Boolean) = rows.values.toList()
        override fun observeEvents(from: Long, to: Long, includeVault: Boolean): Flow<List<PlayEventEntity>> =
            flowOf(rows.values.toList())
        override suspend fun countEvents(from: Long, to: Long, includeVault: Boolean) = rows.size
        override suspend fun genreAggregate(from: Long, to: Long, includeVault: Boolean) = emptyList<GenreAggRow>()
        override suspend fun firstEventAt(): Long? = null
        override suspend fun clearAll() = rows.clear()
    }
}
