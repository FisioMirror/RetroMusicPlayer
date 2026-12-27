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
package code.name.monkey.retromusic.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** I3 — firma y parser tolerante de Last.fm (sin Android, JVM puro). */
class ScrobbleProtocolTest {

    @Test
    fun firma_esIndependienteDelOrdenIgnoraFormatoYUsaElSecreto() {
        val params = linkedMapOf(
            "method" to "track.scrobble",
            "api_key" to "abc",
            "sk" to "session",
            "track[0]" to "Tema",
            "artist[0]" to "Artista"
        )
        val reversed = LinkedHashMap<String, String>().apply {
            params.entries.reversed().forEach { put(it.key, it.value) }
        }

        val sig = LastFmSigner.sign(params, "secreto")
        assertEquals("La firma no debe depender del orden de inserción", sig, LastFmSigner.sign(reversed, "secreto"))
        assertTrue("MD5 en hex minúsculas de 32 caracteres", Regex("^[0-9a-f]{32}$").matches(sig))
        assertNotEquals(LastFmSigner.sign(params, "otro-secreto"), sig)

        val withFormat = LinkedHashMap(params).apply {
            put("format", "json")
            put("callback", "cb")
            put("api_sig", "ignorar")
        }
        assertEquals("format/callback/api_sig se excluyen de la firma", sig, LastFmSigner.sign(withFormat, "secreto"))

        // Orden alfabético de claves: api_key, artist[0], method, sk, track[0].
        val canonical = "api_keyabc" + "artist[0]Artista" + "methodtrack.scrobble" +
            "sksession" + "track[0]Tema" + "secreto"
        val expected = java.security.MessageDigest.getInstance("MD5")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals("Vector de firma verificable a mano", expected, sig)
    }

    @Test
    fun parser_leeExitoConContadoresNumericosYString() {
        assertEquals(
            LastFmResult.Success(accepted = 2, ignored = 0),
            LastFmResponseParser.parse("""{"scrobbles":{"accepted":2,"ignored":0}}""")
        )
        assertEquals(
            LastFmResult.Success(accepted = 1, ignored = 3),
            LastFmResponseParser.parse("""{"scrobbles":{"accepted":"1","ignored":"3"}}""")
        )
    }

    @Test
    fun parser_detectaErrorEstructurado() {
        assertEquals(
            LastFmResult.ApiError(code = 29, message = "Rate limit exceeded"),
            LastFmResponseParser.parse("""{"error":29,"message":"Rate limit exceeded"}""")
        )
        assertEquals(
            LastFmResult.ApiError(code = 9, message = ""),
            LastFmResponseParser.parse("""{"error":"9"}""")
        )
    }

    @Test
    fun parser_toleraTextoPlanoHtmlYVacio() {
        val plain = LastFmResponseParser.parse("FAILED Incorrect protocol version")
        assertTrue(plain is LastFmResult.Malformed)
        assertTrue((plain as LastFmResult.Malformed).rawPrefix.startsWith("FAILED"))

        assertTrue(LastFmResponseParser.parse("<html>502 Bad Gateway</html>") is LastFmResult.Malformed)
        assertTrue(LastFmResponseParser.parse("") is LastFmResult.Malformed)
        assertTrue(LastFmResponseParser.parse(null) is LastFmResult.Malformed)
    }
}
