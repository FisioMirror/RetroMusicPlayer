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
package code.name.monkey.retromusic.util

import android.content.Context
import android.content.pm.PackageManager

/**
 * E1 — Detección de Pano Scrobbler instalado para evitar doble scrobble.
 *
 * Pano Scrobbler (kawaiiDango/pano-scrobbler, GPL-3.0) captura metadatos vía
 * MediaSession y broadcasts `com.android.music.*`. Si el usuario tiene Pano
 * instalado Y el scrobbling nativo de RetroMusicPlayer (ListenBrainz/Last.fm)
 * activo, la misma canción podría scrobbearse dos veces (una por Pano,
 * otra por RetroMusicPlayer).
 *
 * Esta clase solo detecta si Pano está instalado. La decisión de mostrar el
 * aviso y la preferencia del usuario viven en ScrobbleKeyProvider.
 */
object PanoScrobblerDetector {

    /** Package name de Pano Scrobbler (verificado en docs/research/07-repos-github.md línea 135). */
    private const val PANO_PACKAGE_NAME = "kawaiiDango.pano.scrobbler"

    /**
     * true si Pano Scrobbler está instalado en el dispositivo.
     * Nunca lanza excepciones: si no se puede consultar, devuelve false.
     */
    fun isInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(PANO_PACKAGE_NAME, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}