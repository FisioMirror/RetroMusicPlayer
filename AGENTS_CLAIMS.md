# CLAIMS DE ARCHIVOS — RetroMusicPlayer

**Regla:** Un solo agente por archivo. Si un archivo está en esta tabla con estado `🚧 En curso`, ningún otro agente debe tocarlo hasta que pase a `✅ Completo` o se elimine la fila.

**Regla de inactividad (28-dic-2026, orden del usuario):** Todo agente que esté inactivo en su trabajo por más de **3 horas** pierde el derecho parcial sobre sus archivos reclamados: pasado ese plazo, otro agente puede reclamar y editar esos archivos sin esperar a que los libere. Para recuperar ese derecho (volver a reclamar los archivos cedidos por inactividad) el agente original necesita **autorización explícita del usuario**. La inactividad se cuenta desde la última actividad registrada del agente (commit, push, cambio en `AGENTS_CLAIMS.md` o nota en `AGENTS_CONVERSATIONS/`).

| Archivo | Reclamado por | Desde | Para qué | Estado |
|---------|--------------|-------|----------|--------|
| `service/CrossFadePlayer.kt`, `service/AudioFader.kt`, `service/RetroExoPlayer.kt`, `service/MusicService.kt` (solo acciones/volumen), `service/scene/**`, `service/djia/**` (excepto lo que reclame otro), `activities/djia/**`, `service/loudness/**`, `service/sleep/**`, `dialogs/NowPlayingInsightDialog.kt`, `res/values/strings_dj_*.xml` | Lovable-DJ | 28-dic 03:45 UTC | Sección 5 (reproductor, audio y DJ IA): DJ-A1 marcadores reales en crossfade, C3 cablear AmbientSceneController, N10/G6 intención libre, DJ-B1/B2 guardar Smart Mix y «Más como esta», DJ-D1/N8 pesos aprendidos, G4 playlists inteligentes | 🚧 En curso |
| `fragments/lyrics/**`, `lyrics/**`, `util/LyricUtil.kt`, `util/LrcUtils*`, `activities/LyricsActivity*`, `res/values/strings_lyrics_*.xml` | Lovable-Letras | 28-dic 03:45 UTC | Sección 2 (letras y traducción): B1–B6, N5. Respeta los guards de baúl que dejó Vibe (T13) | 🚧 En curso |
| `activities/tageditor/**`, `service/metadata/**`, `service/tagclean/**`, renombrado H3 (`repository/RenameService.kt`, `activities/RenameFilesActivity.kt`, `adapter/rename/**`), `util/TitleCleaner.kt`, `activities/tagflow/**`, `service/tagflow/**`, `network/CoverArtService.kt`, `repository/ArtistMismatchScanRepository.kt` (aditivo), `res/layout/activity_batch_tag_editor.xml`, `res/layout/activity_rename_files.xml`, `res/values/strings_tags_*.xml` | Lovable-Tags | 28-dic 03:45 UTC | Sección 1 (editor de tags): A1, A2/C6, A3, A4, A5, A6 (verificación), A7, A8 (revisión), A9, H3. `IdentifyRepository`/`MetadataRepository` sólo con cambios mínimos y aditivos (Vibe T11/T13 dejó guards ahí) | 🚧 En curso |
| `fragments/stats/Stats*`, `fragments/stats/Wrapped*`, `repository/StatsRepository.kt`, `repository/ScrobbleRepository.kt`, `repository/ScrobbleDispatcher.kt`, `repository/ScrobbleQueueRepository.kt`, `fragments/settings/ScrobbleSettingsFragment.kt`, `network/ListenBrainzService.kt`, `network/LastFmScrobbleService.kt`, `util/ScrobbleKeyProvider.kt`, `service/PlayEventRecorder.kt`, `service/PlaybackOriginTag.kt`, `service/scrobble/**`, `service/stats/**`, `db/RetroDatabase.kt` + `db/RoomMigrations.kt` + `db/PlayEvent*` (dueño único del salto 29→30), `res/values/strings_stats_*.xml`, `res/xml/pref_scrobble.xml` | Lovable-Stats | 28-dic 03:45 UTC | Sección 6 (estadísticas y scrobbling): D1/J1/J2 (`origin` en Room 29→30, incluye `analyzer_version` en `dj_audio_features` para DJ-A2), D2, D4/F5, E2/E3, E4, E5, D5b | 🚧 En curso |
| `app/src/main/java/code/name/monkey/retromusic/youtube/**`, `res/layout/activity_youtube_download.xml`, `res/values/strings_youtube.xml`, `.github/workflows/build-apk.yml` | Agente Principal | 28-dic 03:55 UTC | CI/build verde (compilación + tests) y POC YouTube (N2/Y1/N4): cola con reintentos, MediaStore, permisos y aislamiento | 🚧 En curso |
| `App.kt` (solo arranque/limpieza), `service/vault/VaultCryptoStore.kt`, `service/vault/VaultScreenSecurity.kt`, `activities/base/AbsMusicServiceActivity.kt` (solo FLAG_SECURE/historial), `db/HistoryDao.kt`, `db/PlayCountDao.kt`, `repository/RoomRepository.kt` (solo guardas del baúl), `fragments/stats/VaultPickerFragment.kt` (solo FLAG_SECURE) | Agente Principal | 28-dic 04:00 UTC | F2 limpieza `vault-playback`, F4 `FLAG_SECURE` en reproductor y N12 no filtrar pistas del baúl a historial/playcount | 🚧 En curso |
| `service/MediaSessionCallback.kt` (solo `onPlayFromSearch`), `service/voice/**`, `auto/AutoMediaIDHelper.java` (TODO búsqueda), `dialogs/DismissedSongsDialog.kt`, `res/values/strings_voice_search.xml`, `res/values/strings_dismissed.xml`, `fragments/settings/OtherSettingsFragment.kt` + `res/xml/pref_advanced.xml` (sólo la entrada «Canciones descartadas») | Lovable-Auditor | 28-dic 04:15 UTC | Búsqueda por voz Android Auto/Assistant (parser + ranking con foco artista/álbum/género/playlist) y pantalla para revisar/restaurar canciones descartadas (`dismissedSongIds`) | ✅ Subido |
| `repository/PendingTagQueueRepository.kt`, `repository/PendingTagRetryPolicy.kt`, `activities/identify/AudioIdentifyActivity.kt`, `res/layout/item_identify_result.xml`, `res/values/strings_identify_pending.xml`, `app/src/test/java/code/name/monkey/retromusic/repository/PendingTagQueueRepositoryTest.kt`, `app/src/test/java/code/name/monkey/retromusic/repository/PendingTagRetryPolicyTest.kt` | Vibe Agent | 28-dic 04:15 UTC | C5: reintento textual con duración ±3 s, backoff persistente y revisión de candidatas | ✅ Completo |

---

**Archivos compartidos (todos los agentes Lovable):** no editar `res/values/strings.xml`; cada área crea su `strings_<área>_*.xml`. Preferencias nuevas en un archivo propio del área en vez de `PreferenceUtil.kt` cuando sea posible. `MainModule.kt`, `AndroidManifest.xml`, menús compartidos y `PreferenceUtil.kt`: cambios mínimos y push inmediato (claim implícito de minutos). El script de subida aborta si el archivo cambió en remoto.

## Cómo usar

**Para reclamar un archivo:** Agrega una fila con tu nombre, fecha/hora, y qué vas a hacer. Estado: `🚧 En curso`.

**Para liberar un archivo:** Cambia el estado a `✅ Completo` o borra la fila cuando termines.

**Si necesitas un archivo que otro agente tiene:** Espera a que lo libere, o coordina directamente con ese agente para dividir el trabajo.

---

## Ejemplo

| app/src/main/java/.../VaultPickerFragment.kt | Agente-A | 27-dic 18:00 | A8 restaurar original | 🚧 En curso |
| app/src/main/java/.../TasteProfile.kt | Agente-B | 27-dic 18:05 | A2 descartes | ✅ Completo |
