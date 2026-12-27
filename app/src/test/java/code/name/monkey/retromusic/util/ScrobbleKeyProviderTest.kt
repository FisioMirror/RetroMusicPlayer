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
package code.name.monkey.retromusic.util

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** I3 — credenciales y preferencias de scrobbling (E2/E3/E4). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ScrobbleKeyProviderTest {

    private lateinit var context: Context
    private lateinit var keys: ScrobbleKeyProvider

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        keys = ScrobbleKeyProvider(context)
        keys.clear()
    }

    @Test
    fun listenBrainz_requiereActivadoYTokenNoVacio() {
        assertFalse(keys.hasListenBrainz())
        keys.listenBrainzToken = "  token-lb  "
        assertEquals("token-lb", keys.listenBrainzToken)
        assertFalse("Solo token sin interruptor no alcanza", keys.hasListenBrainz())

        keys.listenBrainzEnabled = true
        assertTrue(keys.hasListenBrainz())

        keys.listenBrainzToken = "   "
        assertFalse(keys.hasListenBrainz())
        assertFalse(keys.hasAnyDestination())
    }

    @Test
    fun listenBrainzUsername_seGuardaRecortadoYAunqueNoHayaToken() {
        assertFalse(keys.hasListenBrainzUsername())
        keys.listenBrainzUsername = "  listener  "
        assertEquals("listener", keys.listenBrainzUsername)
        assertTrue(keys.hasListenBrainzUsername())
        assertFalse(keys.hasListenBrainz())
    }

    @Test
    fun lastFm_requiereKeySecretSessionYActivado() {
        keys.lastFmApiKey = " api "
        keys.lastFmApiSecret = " secret "
        keys.lastFmSessionKey = " sk "
        assertFalse(keys.hasLastFm())

        keys.lastFmEnabled = true
        assertTrue(keys.hasLastFm())
        assertEquals("api", keys.lastFmApiKey)
        assertEquals("secret", keys.lastFmApiSecret)
        assertEquals("sk", keys.lastFmSessionKey)
        assertTrue(keys.hasAnyDestination())

        keys.lastFmSessionKey = ""
        assertFalse(keys.hasLastFm())
        assertFalse(keys.hasAnyDestination())
    }

    @Test
    fun vaultOptIn_porServicioYCompatibilidadConInterruptorGlobal() {
        assertFalse(keys.vaultScrobbleOptIn)
        assertFalse(keys.vaultListenBrainzScrobbleOptIn)
        assertFalse(keys.vaultLastFmScrobbleOptIn)

        keys.vaultListenBrainzScrobbleOptIn = true
        assertTrue(keys.vaultListenBrainzScrobbleOptIn)
        assertFalse(keys.vaultLastFmScrobbleOptIn)
        assertTrue("El getter global es la unión de ambos", keys.vaultScrobbleOptIn)

        // Compatibilidad legacy: el interruptor global viejo (clave vault_scrobble_opt_in)
        // sigue sirviendo de valor por defecto para ambos destinos si nunca se tocaron.
        keys.clear()
        context.getSharedPreferences("retro_scrobble_keys", Context.MODE_PRIVATE)
            .edit().putBoolean("vault_scrobble_opt_in", true).commit()
        assertTrue(keys.vaultListenBrainzScrobbleOptIn)
        assertTrue(keys.vaultLastFmScrobbleOptIn)

        keys.vaultScrobbleOptIn = false
        assertFalse(keys.vaultListenBrainzScrobbleOptIn)
        assertFalse(keys.vaultLastFmScrobbleOptIn)
        assertFalse(keys.vaultScrobbleOptIn)
    }

    @Test
    fun vaultPanoEsIndependienteDelOptInDeScrobble() {
        assertFalse(keys.vaultPanoScrobbleOptIn)
        keys.vaultListenBrainzScrobbleOptIn = true
        keys.vaultLastFmScrobbleOptIn = true
        assertFalse(keys.vaultPanoScrobbleOptIn)
        keys.vaultPanoScrobbleOptIn = true
        assertTrue(keys.vaultPanoScrobbleOptIn)
    }

    @Test
    fun vaultNotificationMode_defaultDiscretoYPersiste() {
        assertEquals(VaultNotificationMode.DISCREET, keys.vaultNotificationMode)
        keys.vaultNotificationMode = VaultNotificationMode.COMPLETE
        assertEquals(VaultNotificationMode.COMPLETE, keys.vaultNotificationMode)

        val reloaded = ScrobbleKeyProvider(context)
        assertEquals(VaultNotificationMode.COMPLETE, reloaded.vaultNotificationMode)
        assertEquals(VaultNotificationMode.DISCREET, VaultNotificationMode.from("desconocido"))
        assertEquals(VaultNotificationMode.BALANCED, VaultNotificationMode.from("balanced"))
        assertEquals(VaultNotificationMode.COMPLETE, VaultNotificationMode.from("complete"))
    }

    @Test
    fun clear_borraCredencialesYPreferencias() {
        keys.listenBrainzEnabled = true
        keys.listenBrainzToken = "token"
        keys.lastFmEnabled = true
        keys.lastFmApiKey = "key"
        keys.lastFmApiSecret = "secret"
        keys.lastFmSessionKey = "session"
        keys.vaultListenBrainzScrobbleOptIn = true
        keys.vaultNotificationMode = VaultNotificationMode.BALANCED

        keys.clear()

        assertFalse(keys.hasAnyDestination())
        assertEquals("", keys.listenBrainzToken)
        assertEquals("", keys.lastFmSessionKey)
        assertFalse(keys.vaultListenBrainzScrobbleOptIn)
        assertEquals(VaultNotificationMode.DISCREET, keys.vaultNotificationMode)
    }

}
