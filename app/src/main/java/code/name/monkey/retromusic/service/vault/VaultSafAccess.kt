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
 */
package code.name.monkey.retromusic.service.vault

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Resultado de permisos SAF persistibles para un documento o árbol. */
data class SafAccess(val read: Boolean, val write: Boolean)

/**
 * A8 — permisos SAF persistibles del baúl.
 *
 * Guarda el último árbol elegido para poder detectar si Android revocó el permiso (reinicio,
 * limpieza del proveedor o revocación manual) y avisar al usuario en la pantalla del baúl.
 * También consulta qué permisos persistidos cubren un documento concreto antes de intentar
 * escribir una copia restaurada en su ubicación original.
 */
object VaultSafAccess {

    private const val PREFS = "vault_saf"
    private const val KEY_LAST_TREE_URI = "last_tree_uri"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE
    )

    fun saveTreeUri(context: Context, uri: Uri) {
        prefs(context).edit().putString(KEY_LAST_TREE_URI, uri.toString()).apply()
    }

    fun lastTreeUri(context: Context): Uri? =
        prefs(context).getString(KEY_LAST_TREE_URI, null)
            ?.takeIf { it.isNotBlank() }
            ?.let(Uri::parse)

    fun clearTreeUri(context: Context) {
        prefs(context).edit().remove(KEY_LAST_TREE_URI).apply()
    }

    /**
     * Pide permiso persistible de lectura+escritura sobre el URI recién elegido por el usuario.
     * Si el proveedor solo concede lectura, cae a lectura para no perder el acceso.
     */
    fun requestPersistableAccess(context: Context, uri: Uri): SafAccess {
        val resolver = context.applicationContext.contentResolver
        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // El proveedor no concede permisos persistibles: el grant transitorio sigue
                // vigente durante esta ejecución.
            }
        }
        return persistedAccess(context, uri)
    }

    /** Permisos persistidos que cubren [uri] (coincidencia exacta o prefijo de árbol SAF). */
    fun persistedAccess(context: Context, uri: Uri): SafAccess {
        var read = false
        var write = false
        val target = uri.toString()
        val permissions = try {
            context.applicationContext.contentResolver.persistedUriPermissions
        } catch (_: SecurityException) {
            emptyList()
        }
        permissions.forEach { permission ->
            val granted = permission.uri.toString()
            val matches = target == granted || target.startsWith("$granted/")
            if (matches) {
                if (permission.isReadPermission) read = true
                if (permission.isWritePermission) write = true
            }
        }
        return SafAccess(read, write)
    }

    /** true si había un árbol guardado y ya no tenemos permiso de lectura sobre él. */
    fun hasLostSavedTreePermission(context: Context): Boolean {
        val uri = lastTreeUri(context) ?: return false
        return !persistedAccess(context, uri).read
    }
}
