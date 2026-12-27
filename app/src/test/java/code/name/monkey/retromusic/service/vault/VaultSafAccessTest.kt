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
package code.name.monkey.retromusic.service.vault

import android.app.Application
import android.content.Context
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** I3/A8 — persistencia del último árbol SAF y detección de permiso perdido. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class VaultSafAccessTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        VaultSafAccess.clearTreeUri(context)
    }

    @Test
    fun lastTreeUri_guardaYRecuperaElUltimoArbol() {
        assertNull(VaultSafAccess.lastTreeUri(context))

        val first = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        VaultSafAccess.saveTreeUri(context, first)
        assertEquals(first, VaultSafAccess.lastTreeUri(context))

        val second = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AMusic")
        VaultSafAccess.saveTreeUri(context, second)
        assertEquals(second, VaultSafAccess.lastTreeUri(context))
    }

    @Test
    fun clearTreeUri_olvidaElArbol() {
        VaultSafAccess.saveTreeUri(
            context,
            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        )
        VaultSafAccess.clearTreeUri(context)
        assertNull(VaultSafAccess.lastTreeUri(context))
    }

    @Test
    fun requestPersistableAccess_guardaPermisosYCubreDocumentosDelArbol() {
        val tree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        val access = VaultSafAccess.requestPersistableAccess(context, tree)
        assertEquals(SafAccess(read = true, write = true), access)

        VaultSafAccess.saveTreeUri(context, tree)
        assertFalse(VaultSafAccess.hasLostSavedTreePermission(context))

        val child = Uri.parse(
            "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fa.mp3"
        )
        assertEquals(SafAccess(read = true, write = true), VaultSafAccess.persistedAccess(context, child))

        val other = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AMusic")
        assertEquals(SafAccess(read = false, write = false), VaultSafAccess.persistedAccess(context, other))
    }

    @Test
    fun hasLostSavedTreePermission_soloSiHayArbolGuardadoSinPermisoVigente() {
        // Sin árbol guardado nunca se muestra el aviso.
        assertFalse(VaultSafAccess.hasLostSavedTreePermission(context))

        VaultSafAccess.saveTreeUri(
            context,
            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        )
        // En un Context de test sin grants persistidos, el permiso guardado está perdido.
        assertTrue(VaultSafAccess.hasLostSavedTreePermission(context))

        val access = VaultSafAccess.persistedAccess(
            context,
            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fa.mp3")
        )
        assertEquals(SafAccess(read = false, write = false), access)
    }
}
