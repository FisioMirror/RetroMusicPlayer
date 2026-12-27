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
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * A8/I3 — costura de cifrado del baúl para poder probar [code.name.monkey.retromusic.fragments.stats.VaultRepository]
 * en JVM con un cifrador falso. Producción usa [VaultCryptoStore] (Android Keystore).
 */
interface VaultCipher {
    fun migrateLegacyFiles(context: Context)

    fun encrypt(
        input: InputStream,
        destination: File,
        context: Context
    ): VaultCryptoStore.DigestResult

    fun copyDecrypted(
        context: Context,
        encryptedFile: File,
        output: OutputStream,
        digest: MessageDigest? = null
    ): VaultCryptoStore.DigestResult

    fun createPlaybackCopy(context: Context, encryptedFile: File): File
}
