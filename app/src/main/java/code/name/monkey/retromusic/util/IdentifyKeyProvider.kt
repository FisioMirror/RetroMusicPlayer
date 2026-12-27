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
package code.name.monkey.retromusic.util

import android.content.Context

/**
 * C1 — Guarda el proveedor y las credenciales del usuario en SharedPreferences privadas.
 * AudD requiere token y consentimiento explícito antes de enviar audio; AcoustID queda
 * disponible únicamente como proveedor legado seleccionado manualmente.
 */
class IdentifyKeyProvider(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    var provider: IdentifyProvider
        get() = IdentifyProvider.fromValue(prefs.getString(KEY_PROVIDER, IdentifyProvider.AUDD.value))
        set(value) = prefs.edit().putString(KEY_PROVIDER, value.value).apply()

    var auddToken: String
        get() = prefs.getString(KEY_AUDD_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_AUDD_TOKEN, value.trim()).apply()

    var auddAudioConsent: Boolean
        get() = prefs.getBoolean(KEY_AUDD_AUDIO_CONSENT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUDD_AUDIO_CONSENT, value).apply()

    /** Credenciales legadas; solo se usan si el usuario elige expresamente AcoustID. */
    var appKey: String
        get() = prefs.getString(KEY_APP, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_APP, value.trim()).apply()

    var userKey: String
        get() = prefs.getString(KEY_USER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_USER, value.trim()).apply()

    fun hasAppKey(): Boolean = appKey.isNotBlank()

    fun hasAuddToken(): Boolean = auddToken.isNotBlank()

    fun canIdentifyWithAudd(): Boolean =
        provider == IdentifyProvider.AUDD && hasAuddToken() && auddAudioConsent

    fun canIdentifyWithAcoustid(): Boolean =
        provider == IdentifyProvider.ACOUSTID && hasAppKey()

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val PREFS_NAME = "retro_dj_identify_keys"
        const val KEY_PROVIDER = "identify_provider"
        const val KEY_AUDD_TOKEN = "audd_token"
        const val KEY_AUDD_AUDIO_CONSENT = "audd_audio_consent"
        const val KEY_APP = "acoustid_app_key"
        const val KEY_USER = "acoustid_user_key"
    }
}

enum class IdentifyProvider(val value: String) {
    AUDD("audd"),
    ACOUSTID("acoustid");

    companion object {
        fun fromValue(value: String?): IdentifyProvider =
            entries.firstOrNull { it.value == value } ?: AUDD
    }
}
