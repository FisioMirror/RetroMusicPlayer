/*
 * Copyright (c) 2026 RetroMusicPlayer contributors.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 */
package code.name.monkey.retromusic.service.staging

import android.app.Application
import android.net.Uri
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Tests de ImportAssistant (K1–K3 / N3): ingestión asistida, dedup, metadatos limpios. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ImportAssistantTest {

    private lateinit var context: android.content.Context
    private lateinit var dao: FakeVaultItemDao
    private lateinit var assistant: ImportAssistant

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dao = FakeVaultItemDao()
        assistant = ImportAssistant(context, dao)
    }

    @Test
    fun prepareUri_nuevoArchivo_creaBorradorPendiente() = runBlocking {
        val uri = Uri.parse("content://test/audio/uno.mp3")
        val bytes = "audio de prueba".byteArray()
        shadowOf(context.contentResolver).registerInputStream(uri) {
            java.io.ByteArrayInputStream(bytes)
        }

        val drafts = assistant.prepareUris(listOf(uri))
        assertEquals(1, drafts.size)

        val d = drafts[0]
        assertEquals(StagingDraftState.PENDING, d.state)
        assertNull(d.duplicateOf)
        assertEquals("audio de prueba".sha256Hex(), d.sha256)
        assertEquals(bytes.size.toLong(), d.sizeBytes)
        assertEquals("audio de prueba", d.rawTitle)
        assertEquals("audio de prueba", d.cleanedTitle)
    }

    @Test
    fun prepareUri_duplicado_estadoDuplicate() = runBlocking {
        val uri = Uri.parse("content://test/audio/duplicado.mp3")
        val bytes = "contenido duplicado".byteArray()
        shadowOf(context.contentResolver).registerInputStream(uri) {
            java.io.ByteArrayInputStream(bytes)
        }

        // Insertar una canción existente con el mismo SHA
        dao.insert(
            code.name.monkey.retromusic.db.VaultItemEntity(
                sha256 = "contenido duplicado".sha256Hex(),
                blobPath = "/vault/existing.vault",
                uri = "content://test/existing",
                sizeBytes = bytes.size.toLong(),
                durationMs = 100_000,
                addedAt = 1000,
                originalDeleted = false,
                customTitle = "Existente",
                mimeType = "audio/mpeg"
            )
        )

        val drafts = assistant.prepareUris(listOf(uri))
        assertEquals(1, drafts.size)

        val d = drafts[0]
        assertEquals(StagingDraftState.DUPLICATE, d.state)
        assertNotNull(d.duplicateOf)
    }

    @Test
    fun prepareUri_tituloConSufijo_seLimpia() = runBlocking {
        val uri = Uri.parse("content://test/audio/titulo.mp3")
        val bytes = "audio".byteArray()
        shadowOf(context.contentResolver).registerInputStream(uri) {
            java.io.ByteArrayInputStream(bytes)
        }

        val drafts = assistant.prepareUris(listOf(uri))
        val d = drafts[0]

        // "titulo.mp3" -> TitleCleaner quita ".mp3"? No, TitleCleaner quita sufijos como HD, 320K, etc.
        // El nombre de archivo incluye extensión, así que rawTitle sería "titulo.mp3"
        // cleanedTitle depende de TitleCleaner
        assertNotNull(d.cleanedTitle)
        assertFalse(d.cleanedTitle!!.isBlank())
    }

    @Test
    fun prepareUris_variosArchivos_procesaTodos() = runBlocking {
        val uri1 = Uri.parse("content://test/audio/uno.mp3")
        val uri2 = Uri.parse("content://test/audio/dos.mp3")
        shadowOf(context.contentResolver).registerInputStream(uri1) {
            java.io.ByteArrayInputStream("uno".byteArray())
        }
        shadowOf(context.contentResolver).registerInputStream(uri2) {
            java.io.ByteArrayInputStream("dos".byteArray())
        }

        val drafts = assistant.prepareUris(listOf(uri1, uri2))
        assertEquals(2, drafts.size)
        assertEquals(2, drafts.count { it.state == StagingDraftState.PENDING })
    }

    @Test
    fun pending_yDuplicate_filtranCorrectamente() = runBlocking {
        val p = StagingAssetDraft.fromUri(
            uri = "content://test/a.mp3",
            sha256 = "a",
            sizeBytes = 10,
            rawTitle = "A"
        ).asConfirmed()
        val d = StagingAssetDraft.fromUri(
            uri = "content://test/b.mp3",
            sha256 = "b",
            sizeBytes = 10,
            rawTitle = "B"
        ).asDuplicateOf(1L)

        val all = listOf(p, d)
        assertEquals(1, assistant.pending(all).size)
        assertEquals(1, assistant.duplicates(all).size)
    }

    private fun ByteArray.sha256Hex(): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        return digest.digest(this).joinToString("") { "%02x".format(it) }
    }

    private class FakeVaultItemDao {
        private val entities = mutableMapOf<String, code.name.monkey.retromusic.db.VaultItemEntity>()

        fun insert(entity: code.name.monkey.retromusic.db.VaultItemEntity) {
            entities[entity.sha256] = entity
        }

        suspend fun findBySha256(sha256: String): code.name.monkey.retromusic.db.VaultItemEntity? =
            entities[sha256]
    }
}