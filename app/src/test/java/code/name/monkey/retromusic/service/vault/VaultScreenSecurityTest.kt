/*
 * Copyright (c) 2026 RetroMusicPlayer contributors.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 */
package code.name.monkey.retromusic.service.vault

import android.app.Activity
import android.app.Application
import android.view.WindowManager
import code.name.monkey.retromusic.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F4/N12 — FLAG_SECURE automático para pistas del baúl (decisión y aplicación a la ventana). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class VaultScreenSecurityTest {

    private fun song(id: Long, title: String = "Tema") = Song(
        id = id,
        title = title,
        trackNumber = 0,
        year = 0,
        duration = 1_000L,
        data = "/music/$id.mp3",
        dateModified = 0L,
        albumId = 0L,
        albumName = "Álbum",
        artistId = 0L,
        artistName = "Artista",
        composer = null,
        albumArtist = null
    )

    private fun vaultSong() = VaultSong(
        vaultItemId = 7L,
        id = VaultSong.syntheticIdFor(7L),
        title = "Privado",
        blobPath = "/data/vault/7.vault",
        duration = 1_000L,
        dateModified = 0L,
        albumName = "Álbum",
        artistName = "Artista"
    )

    @Test
    fun shouldSecureOnlyForVaultTracks() {
        assertFalse(VaultScreenSecurity.shouldSecure(null))
        assertFalse(VaultScreenSecurity.shouldSecure(Song.emptySong))
        assertFalse(VaultScreenSecurity.shouldSecure(song(42L)))
        assertTrue(VaultScreenSecurity.shouldSecure(vaultSong()))
        // Un Song cualquiera con id sintético del baúl también queda protegido.
        assertTrue(VaultScreenSecurity.shouldSecure(song(VaultSong.syntheticIdFor(2L))))
    }

    @Test
    fun applySetsAndClearsFlagSecure() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val mask = WindowManager.LayoutParams.FLAG_SECURE

        VaultScreenSecurity.apply(activity, true)
        assertEquals(mask, activity.window.attributes.flags and mask)

        VaultScreenSecurity.apply(activity, false)
        assertEquals(0, activity.window.attributes.flags and mask)
    }

    @Test
    fun applyAcceptsNullActivity() {
        VaultScreenSecurity.apply(null, true)
    }
}
