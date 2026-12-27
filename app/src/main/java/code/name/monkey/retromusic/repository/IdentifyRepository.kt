/*
 * Copyright (c) 2020 Hemanth Savarla.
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
 *
 */
package code.name.monkey.retromusic.repository

import android.util.LruCache
import code.name.monkey.retromusic.network.AcoustidService
import code.name.monkey.retromusic.network.CoverArtService
import code.name.monkey.retromusic.network.HttpRateLimiter
import code.name.monkey.retromusic.network.MusicBrainzService
import code.name.monkey.retromusic.service.identify.FingerprintService
import code.name.monkey.retromusic.util.IdentifyKeyProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Locale

/** Resultado de identificar un archivo. Nunca expone credenciales ni la huella cruda. */
data class IdentifyResult(
    val ok: Boolean,
    val track: IdentifiedTrack? = null,
    val error: String? = null,
    val fromCache: Boolean = false
)

data class IdentifyCandidatesResult(
    val candidates: List<IdentifiedTrack> = emptyList(),
    val error: String? = null
)

data class IdentifiedTrack(
    val acoustId: String?,
    val mbid: String?,
    val title: String?,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val year: Int?,
    val score: Float,
    val durationSeconds: Int,
    val coverUrl: String? = null,
    val source: String = "AcoustID"
)

internal fun hasHighConfidenceArtistMismatch(
    currentTitle: String,
    currentArtist: String,
    identified: IdentifiedTrack
): Boolean {
    val identifiedTitle = identified.title ?: return false
    val identifiedArtist = identified.artist ?: return false
    if (identified.score < MIN_ARTIST_MISMATCH_SCORE) return false

    val normalizedCurrentTitle = normalizeIdentity(currentTitle)
    if (normalizedCurrentTitle.isBlank() ||
        normalizedCurrentTitle != normalizeIdentity(identifiedTitle)
    ) {
        return false
    }

    val normalizedIdentifiedArtist = normalizeIdentity(identifiedArtist)
    if (normalizedIdentifiedArtist.isBlank()) return false

    val normalizedCurrentArtist = normalizeIdentity(currentArtist)
    if (normalizedCurrentArtist.isBlank() || normalizedCurrentArtist == normalizedIdentifiedArtist) {
        return false
    }
    val artistCredits = currentArtist.split(ARTIST_CREDIT_SEPARATOR)
        .map(::normalizeIdentity)
        .filter(String::isNotBlank)
    return normalizedIdentifiedArtist !in artistCredits
}

private fun normalizeIdentity(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .filter(Char::isLetterOrDigit)

private const val MIN_ARTIST_MISMATCH_SCORE = 85f
private val ARTIST_CREDIT_SEPARATOR =
    Regex("""(?i)\s*(?:[,;]|&|\bfeat(?:uring)?\.?|\bft\.?|\bwith\b|\band\b)\s*""")

/**
 * C1 — Orquesta: huella Chromaprint local → AcoustID → (opcional) MusicBrainz.
 *
 * Decisiones de diseño:
 * - La huella se genera en el dispositivo; SOLO se envía la huella a AcoustID (nunca el audio).
 * - Credenciales inyectadas por [IdentifyKeyProvider]; jamás se loguean ni se tuestean en el APK.
 * - Si falla la librería nativa, se devuelve un error accionable (no crashea) para activar
 *   el Plan B/C documentado en `docs/PLAN_BC_FUNCIONES_DIFICILES.md`.
 * - Caché en memoria por ruta+lastModified. La caché persistente (Room) entra con el núcleo DJ IA.
 */
class IdentifyRepository(
    private val acoustid: AcoustidService,
    private val musicBrainz: MusicBrainzService,
    private val keys: IdentifyKeyProvider,
    private val covers: CoverArtService = CoverArtService()
) {
    private val cache = LruCache<String, IdentifyResult>(32)
    private val candidateCache = LruCache<String, IdentifyCandidatesResult>(32)

    suspend fun identify(file: File): IdentifyResult = withContext(Dispatchers.IO) {
        val cacheKey = "${file.absolutePath}:${file.lastModified()}"
        cache.get(cacheKey)?.let { return@withContext it.copy(fromCache = true) }

        if (!keys.hasAppKey()) {
            val r = IdentifyResult(
                ok = false,
                error = "Falta la key de AcoustID. Configurala en Preferencias → DJ IA."
            )
            cache.put(cacheKey, r)
            return@withContext r
        }

        val fingerprint = FingerprintService.generateFingerprint(file)
            ?: return@withContext IdentifyResult(
                ok = false,
                error = FingerprintService.lastError()
                    ?: "No se pudo generar la huella (librería nativa no disponible o archivo ilegible)."
            )
        val (duration, fp) = fingerprint

        val response = try {
            // I4: AcoustID recomienda no superar ~3 req/s. El limitador encadena las
            // llamadas y absorbe 429/503 con backoff; si se agotan los intentos devuelve null.
            HttpRateLimiter.withRetryOnRateLimit {
                HttpRateLimiter.acquire(
                    HttpRateLimiter.ACOUSTID,
                    HttpRateLimiter.ACOUSTID_INTERVAL_MS
                )
                acoustid.lookupPost(
                    client = keys.appKey,
                    fingerprint = fp,
                    duration = duration,
                    user = keys.userKey.ifBlank { null },
                    appKey = keys.appKey,
                    userKey = keys.userKey.ifBlank { null }
                )
            } ?: return@withContext IdentifyResult(
                ok = false,
                error = "AcoustID está limitando pedidos; probá de nuevo en unos segundos."
            )
        } catch (e: Exception) {
            // No logueamos la excepción: podría incluir la URL con la huella.
            return@withContext IdentifyResult(
                ok = false,
                error = "AcoustID no respondió (${e.javaClass.simpleName})."
            )
        }

        if (!response.status.equals("ok", ignoreCase = true)) {
            return@withContext IdentifyResult(
                ok = false,
                error = "AcoustID: ${response.error?.message ?: "error ${response.error?.code ?: "desconocido"}"}"
            )
        }

        val bestResult = response.results?.maxByOrNull { it.score ?: 0.0 }
        val bestRecording = bestResult?.recordings?.maxByOrNull { it.sources ?: 0 }
        if (bestRecording?.id.isNullOrBlank()) {
            return@withContext IdentifyResult(ok = false, error = "Sin coincidencias en AcoustID.")
        }

        val mbid = bestRecording!!.id!!
        val enriched = try {
            // I4: MusicBrainz exige ~1 req/s; comparte cupo con MetadataRepository.
            HttpRateLimiter.withRetryOnRateLimit {
                HttpRateLimiter.acquire(
                    HttpRateLimiter.MUSICBRAINZ,
                    HttpRateLimiter.MUSICBRAINZ_INTERVAL_MS
                )
                musicBrainz.getRecording(mbid)
            }
        } catch (e: Exception) {
            null // El enriquecimiento es best-effort; AcoustID ya nos dio título/artista/álbum.
        }

        val genre = enriched?.genres
            ?.filter { !it.name.isNullOrBlank() }
            ?.maxByOrNull { it.count ?: 0 }
            ?.name
        val year = enriched?.firstReleaseDate?.take(4)?.toIntOrNull()

        val track = IdentifiedTrack(
            acoustId = bestResult?.id,
            mbid = mbid,
            title = enriched?.title?.takeIf { it.isNotBlank() } ?: bestRecording.title,
            artist = enriched?.artistCredit?.firstOrNull()?.let {
                it.name ?: it.artist?.name
            }?.takeIf { it.isNotBlank() }
                ?: bestRecording.artists?.firstOrNull()?.name,
            album = bestRecording.releaseGroups?.firstOrNull()?.title
                ?: enriched?.releases?.firstOrNull()?.title,
            genre = genre,
            year = year,
            score = ((bestResult?.score ?: 0.0) * 100).toFloat(),
            durationSeconds = duration
        )
        val result = IdentifyResult(ok = true, track = track)
        cache.put(cacheKey, result)
        result
    }

    suspend fun identifyCandidates(file: File): IdentifyCandidatesResult = withContext(Dispatchers.IO) {
        val cacheKey = "${file.absolutePath}:${file.lastModified()}"
        candidateCache.get(cacheKey)?.let { return@withContext it }
        if (!keys.hasAppKey()) {
            return@withContext IdentifyCandidatesResult(
                error = "Falta la key de AcoustID. Configurala en Preferencias → DJ IA."
            )
        }
        val fingerprint = FingerprintService.generateFingerprint(file)
            ?: return@withContext IdentifyCandidatesResult(
                error = FingerprintService.lastError()
                    ?: "No se pudo generar la huella (librería nativa no disponible o archivo ilegible)."
            )
        val (duration, fp) = fingerprint
        val response = try {
            HttpRateLimiter.withRetryOnRateLimit {
                HttpRateLimiter.acquire(
                    HttpRateLimiter.ACOUSTID,
                    HttpRateLimiter.ACOUSTID_INTERVAL_MS
                )
                acoustid.lookupPost(
                    client = keys.appKey,
                    fingerprint = fp,
                    duration = duration,
                    user = keys.userKey.ifBlank { null },
                    appKey = keys.appKey,
                    userKey = keys.userKey.ifBlank { null }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext IdentifyCandidatesResult(
                error = "AcoustID no respondió (${e.javaClass.simpleName})."
            )
        } ?: return@withContext IdentifyCandidatesResult(
            error = "AcoustID está limitando pedidos; probá de nuevo en unos segundos."
        )
        if (!response.status.equals("ok", ignoreCase = true)) {
            return@withContext IdentifyCandidatesResult(
                error = "AcoustID: ${response.error?.message ?: "error ${response.error?.code ?: "desconocido"}"}"
            )
        }
        val candidates = response.results.orEmpty().flatMap { result ->
            val score = ((result.score ?: 0.0) * 100).toFloat()
            result.recordings.orEmpty().mapNotNull { recording ->
                if (recording.id.isNullOrBlank()) return@mapNotNull null
                IdentifiedTrack(
                    acoustId = result.id,
                    mbid = recording.id,
                    title = recording.title,
                    artist = recording.artists?.firstOrNull()?.name,
                    album = recording.releaseGroups?.firstOrNull()?.title,
                    genre = null,
                    year = null,
                    score = score,
                    durationSeconds = duration
                )
            }
        }.sortedWith(
            compareByDescending<IdentifiedTrack> { it.score }
                .thenBy { it.title.orEmpty() }
                .thenBy { it.artist.orEmpty() }
        ).distinctBy { it.mbid }.take(5)
        val result = if (candidates.isEmpty()) {
            IdentifyCandidatesResult(error = "Sin coincidencias en AcoustID.")
        } else {
            IdentifyCandidatesResult(candidates = candidates)
        }
        candidateCache.put(cacheKey, result)
        result
    }

    suspend fun enrichCandidate(track: IdentifiedTrack): IdentifiedTrack = withContext(Dispatchers.IO) {
        val mbid = track.mbid?.takeIf(String::isNotBlank) ?: return@withContext track
        val enriched = try {
            HttpRateLimiter.withRetryOnRateLimit {
                HttpRateLimiter.acquire(
                    HttpRateLimiter.MUSICBRAINZ,
                    HttpRateLimiter.MUSICBRAINZ_INTERVAL_MS
                )
                musicBrainz.getRecording(mbid)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val release = enriched?.releases?.firstOrNull()
        val title = enriched?.title?.takeIf(String::isNotBlank) ?: track.title
        val artist = enriched?.artistCredit?.firstOrNull()?.let {
            it.name ?: it.artist?.name
        }?.takeIf(String::isNotBlank) ?: track.artist
        val genre = enriched?.genres
            ?.filter { !it.name.isNullOrBlank() }
            ?.maxByOrNull { it.count ?: 0 }
            ?.name
            ?: track.genre
        val year = enriched?.firstReleaseDate?.take(4)?.toIntOrNull()
            ?: release?.date?.take(4)?.toIntOrNull()
            ?: track.year
        val coverUrl = try {
            HttpRateLimiter.withRetryOnRateLimit {
                HttpRateLimiter.acquire(
                    HttpRateLimiter.COVER_ART,
                    HttpRateLimiter.COVER_ART_INTERVAL_MS
                )
                covers.fetchBestCover(
                    mbid = release?.id ?: mbid,
                    title = title.orEmpty(),
                    artist = artist
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            track.coverUrl
        }
        track.copy(
            title = title,
            artist = artist,
            album = release?.title?.takeIf(String::isNotBlank) ?: track.album,
            genre = genre,
            year = year,
            coverUrl = coverUrl ?: track.coverUrl,
            source = track.source
        )
    }

    fun clearCache() {
        cache.evictAll()
        candidateCache.evictAll()
    }
}
