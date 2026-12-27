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

import android.content.Context
import android.net.Uri
import code.name.monkey.retromusic.db.VaultItemDao
import code.name.monkey.retromusic.util.TitleCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * N3 / K1-K3 — Orquestador de importación asistida de audio.
 *
 * Recibe una lista de URIs (archivos sueltos, carpeta SAF, etc.) y produce una lista de
 * [StagingAssetDraft] listos para que el usuario revise en una hoja de importación con
 * pasos saltables (título limpio, portada, letra, duplicados, destino).
 *
 * No modifica ningún archivo ni base de datos: solo lee, calcula hashes y devuelve borradores.
 * La confirmación real (guardar en vault o biblioteca) es responsabilidad del llamante.
 */
class ImportAssistant(
    private val context: Context,
    private val vaultItemDao: VaultItemDao
) {

    private val cleaner = TitleCleaner

    /**
     * Procesa una lista de URIs y devuelve borradores de ingesta listos para revisión.
     *
     * Para cada URI:
     * 1. Calcula SHA-256 del contenido (para dedup por contenido).
     * 2. Detecta si ya existe una canción con ese SHA-256 en el vault (duplicado).
     * 3. Limpia el título con [TitleCleaner].
     * 4. Crea un [StagingAssetDraft] en estado [StagingDraftState.PENDING].
     *
     * Las operaciones de IO se esperan a que el llamante las ejecute en un dispatcher
     * apropiado (Dispatchers.IO). Este método es suspendible.
     */
    suspend fun prepareUris(uris: List<Uri>): List<StagingAssetDraft> =
        withContext(Dispatchers.IO) {
            uris.map { uri ->
                prepareUri(uri)
            }
        }

    private suspend fun prepareUri(uri: Uri): StagingAssetDraft {
        val sourceUri = uri.toString()
        val sourceType = when (uri.scheme) {
            "content" -> "saf"
            "file" -> "file"
            else -> "file"
        }

        // Leer contenido para calcular SHA-256 y tamaño
        val input = context.contentResolver.openInputStream(uri) ?: return StagingAssetDraft.fromUri(
            uri = sourceUri,
            sha256 = "",
            sizeBytes = 0,
            rawTitle = uri.lastPathSegment ?: sourceUri,
            durationMs = 0
        )

        val bytes = input.use { it.readBytes() }
        val sha = bytes.sha256Hex()
        val sizeBytes = bytes.size.toLong()

        // Obtener metadatos básicos (título, duración, MIME)
        val rawTitle = uri.lastPathSegment ?: "Audio"
        val mimeType = context.contentResolver.getType(uri)
        val durationMs = 0L // TODO: leer con MediaMetadataRetriever si está disponible

        // Detectar duplicado en el vault
        val existing = vaultItemDao.findBySha256(sha)

        // Limpiar título
        val cleanedTitle = cleaner.clean(rawTitle)

        return StagingAssetDraft(
            sourceUri = sourceUri,
            sourceType = sourceType,
            sha256 = sha,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            mimeType = mimeType,
            rawTitle = rawTitle,
            rawArtist = null,
            rawAlbum = null,
            cleanedTitle = cleanedTitle.takeIf { it.isNotBlank() },
            cleanedArtist = null,
            cleanedAlbum = null,
            state = if (existing != null) StagingDraftState.DUPLICATE else StagingDraftState.PENDING,
            duplicateOf = existing?.id,
            createdAt = System.currentTimeMillis(),
            expiresAt = System.currentTimeMillis() + StagingAssetDraft.EXPIRY_MS
        )
    }

    /** Confirma un borrador: lo marca como [StagingDraftState.SAVED]. */
    fun confirm(draft: StagingAssetDraft): StagingAssetDraft =
        draft.asSaved()

    /** Descarta un borrador: lo marca como [StagingDraftState.DISCARDED]. */
    fun discard(draft: StagingAssetDraft): StagingAssetDraft =
        draft.asDiscarded()

    /** Devuelve solo los borradores en estado PENDING (listos para confirmar). */
    fun pending(drafts: List<StagingAssetDraft>): List<StagingAssetDraft> =
        drafts.filter { it.state == StagingDraftState.PENDING }

    /** Devuelve solo los borradores marcados como duplicados. */
    fun duplicates(drafts: List<StagingAssetDraft>): List<StagingAssetDraft> =
        drafts.filter { it.state == StagingDraftState.DUPLICATE }
}

/** Extensión para calcular SHA-256 de un array de bytes. */
private fun ByteArray.sha256Hex(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest(this).joinToString("") { "%02x".format(it) }
}