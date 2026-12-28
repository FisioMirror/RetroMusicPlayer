# COORDINACIÓN DE AGENTES — RetroMusicPlayer + TagFlow

**Fecha:** 27-dic-2026  
**Propósito:** Tablero compartido para que múltiples agentes/subagentes trabajen en paralelo sin pisarse entre sí.  
**Regla de oro:** Cada agente declara qué está haciendo, qué necesita y qué terminó. Antes de tocar un archivo, verificar que ningún otro agente lo esté editando.

---

## 1. ESTADO DE TAREAS (Fase 2 — Victorias rápidas)

| ID | Tarea | Estado | Quién | Bloqueado por | Notas |
|----|-------|--------|-------|---------------|-------|
| T1 | StagingAssetDraft (borrador temporal) | ✅ Completo | Agente principal | — | Archivo + tests creados |
| T5 | PanoScrobblerDetector + aviso doble scrobble | ✅ Completo | Agente principal | — | PanoScrobblerDetector.kt, ScrobbleKeyProvider, ScrobbleSettingsFragment |
| 7 | PreferenceUtil.dismissedSongIds + TasteProfile filtra descartados | ✅ Completo | Agente principal | — | PreferenceUtil.kt, TasteProfile.kt |
| 8 | CrossFadePlayer.crossFade() con markers + CrossFadeMarkerSource | ✅ Completo | Agente principal | — | CrossFadePlayer.kt |
| 9 | CrossFadePlayer.ambientVolumeFactor en setVolume() | ✅ Completo | Agente principal | — | CrossFadePlayer.kt |
| 1(extra) | ImportAssistant + tests | ✅ Completo | Agente principal | — | service/staging/ImportAssistant.kt + test |
| 2(extra) | ImportAssistantDialogFragment + layouts + strings | ✅ Completo | Agente principal | — | fragments/stats/, res/layout/, res/values/strings.xml |
| T2 | Hoja de importación UI completa | 🚧 En curso | Vibe Agent | CI/dispositivo | Diálogo reconnectado con VaultPicker, selección, progreso y resultados implementados; `ImportAssistant` valida pista de audio con `MediaExtractor` y marca entradas ilegibles; falta build/tests y validación en dispositivo |
| T3 | Detección de duplicados previo en hoja de importación | 🚧 En curso | Vibe Agent | CI/dispositivo | SHA-256 por streaming, duplicados del baúl, del lote y de MediaStore implementados; la validación de cabecera impide importar archivos ilegibles; falta validación en dispositivo |
| T4 | Elección de destino (vault vs biblioteca) | 🚧 En curso | Vibe Agent | CI/dispositivo | Radio baúl/biblioteca, copia MediaStore/fallback y recarga de biblioteca implementados; los originales se conservan |
| T10 | Validar en dispositivo (Poco X4 Pro) | ⏳ Pendiente | — | CI verde | ADB documentado en 39689; `CONTEXTO.md` menciona 37333. No hay dispositivo verificado en esta sesión |
| T11 | Recomendaciones online, identificación y planner de transferencia | 🚧 En curso | Vibe Agent | CI/dispositivo; token AudD; proveedor y OAuth para streaming/cuentas | AudD opt-in con consentimiento, fallback textual y AcoustID legado explícito; N17 actualiza/reinicia autorización. Se agregaron exclusión del baúl en recommendations/identificación, respeto de `network_metadata_enabled` y revisión de coincidencias ambiguas. Sin build/tests locales. Detalle: `AGENTS_CONVERSATIONS/SESION_20261227_VIBE_ONLINE.md` |
| T12 | Parser, draft, diff, UI y matching de playlists desde texto/CSV/JSON | 🚧 En curso | Vibe Agent | CI/dispositivo; OAuth para escritura remota | UI offline, adaptador con exclusión de baúl/IDs sintéticos, selección manual, exclusión, diff y guardado confirmado; matcher marca ambigüedades como `NEEDS_REVIEW`. `PlaylistDraftImportPolicy` rechaza filas pendientes, IDs ausentes y canciones privadas antes de escribir; la UI usa errores genéricos y propaga cancelación. Tests puros/agregados, sin build/JUnit/CI/dispositivo locales. |
| T13 | Fallback online local y privacidad de baúl en superficies externas | 🚧 En curso | Vibe Agent | Caché/logs de terceros y tests de fuga en dispositivo | Presentación genérica y bloqueos previos; filtros canónicos en recommendations/identificación/automatización, rechazo/purga de cola, exclusión de bases/cachés de backup y guards fail-closed en `IdentifyRepository`/`MetadataRepository`, y guards canónicos en `LyricsFragment`/`LyricsOrchestrator`, `PlayerAlbumCoverFragment` y `CoverLyricsFragment` mediante `Song.isVaultContent(context)`, incluidos diálogos, recomendaciones, importación y DJ. N12 sigue parcial por terceros y pruebas en dispositivo. Detalle: `docs/research/13-privacidad-superficies.md` |
| T14 | Verificación masiva de cambios de Vibe | 🚧 En curso | Vibe Agent | Java/Android SDK y CI | Chequeos estáticos locales (XML, referencias de recursos, delimitadores léxicos y `git diff --check`) pasaron; se agregaron regresiones para TaskCenter, IdentifyRepository, MetadataRepository, LyricsOrchestrator, DjAssistantPolicy, VaultSongPresentationTest y consumers canónicos. N14 agregá `NetworkPolicyTest` y aplicó la política a los clientes HTTP de la app fuera de YouTube. Build/JUnit/CI/dispositivo pendientes. No reintentar el dispatch Actions rechazado con 403 |
| T15 | Deduplicar playlists y abrir artista desde el reproductor | 🚧 En curso | Vibe Agent | CI/dispositivo | Compartidos el mapeo, la projection y la consulta de cursor entre `PlaylistSongsLoader` y `PlaylistRepository`; los cursores se cierran con `use` y hay pruebas `MatrixCursor`. Agregada navegación por nombre de artista de pista con destino propio, preservando album artist y navegación por ID. Helpers DJ redundantes quedaron documentados como no automáticos. Sin build/JUnit/CI/dispositivo todavía |
| T16 | Calidad y referencia de grupos de duplicados | 🚧 En curso | Vibe Agent | CI/dispositivo | `DuplicateScanRepository` lee bitrate en IO y permite elegir una referencia persistida con confirmación; no borra ni mueve archivos. Tests puros agregadas; build/JUnit/CI/dispositivo pendientes |
| T17 | Reintentos de la cola de etiquetas pendientes | ✅ Implementado; verificación pendiente | Vibe Agent | CI/dispositivo | `PendingTagQueueRepository` persiste duración, intentos y backoff exponencial (60 s→30 min), conserva el estado al reencolar y expone elementos vencidos. `AudioIdentifyActivity` permite reintentar búsqueda textual, filtra por ±3 s cuando la duración local es conocida y abre el editor con la candidata para revisión manual; no escribe tags automáticamente. Tests de ranking, deduplicación, límite y duración corregidos; build/JUnit/CI/dispositivo pendientes |

**Estado del CI:** Run 52157096063 (commit d7054de) — `in_progress`  
**Último commit verde:** bed28eb (Fase 1 completa: A8, F6, F3, F4, N13, I3)

---

## 2. REGLAS DE COORDINACIÓN

| Regla | Descripción |
|-------|-------------|
| **Un dueño por archivo** | Un solo agente debe editar un archivo a la vez. Si necesitas editar un archivo que otro agente está usando, coordina primero. |
| **Inactividad > 3 horas** | (Orden del usuario, 28-dic-2026) Todo agente inactivo en su trabajo por más de 3 horas pierde el derecho parcial sobre sus archivos reclamados: otro agente puede tomarlos. Recuperar ese derecho requiere autorización explícita del usuario. La inactividad se cuenta desde la última actividad registrada del agente (commit, push, cambio en `AGENTS_CLAIMS.md` o nota en `AGENTS_CONVERSATIONS/`). |
| **No sobrescribir** | Nunca hacer `git push --force` sobre la rama de otro agente sin avisar. |
| **Commits atómicos** | Cada agente commitea sus propios cambios con mensaje descriptivo. |
| **CI antes de fusionar** | Esperar a que el CI pase antes de declarar una tarea como "completa". |
| **Comunicar bloqueos** | Si estás esperando algo (CI, dispositivo, otro agente), escríbelo en la columna "Bloqueado por". |

---

## 3. QUÉ NECESITA CADA TAREA PENDIENTE

### T2 — Hoja de importación UI
- **Implementado:** `ImportAssistantDialogFragment` infla su binding en `onCreateDialog`, muestra borradores, selección, progreso y resultados; `VaultPickerFragment` abre el diálogo y recarga el baúl/biblioteca al confirmar.
- **Pendiente:** build, tests y prueba en dispositivo; no se declara completo sin esa evidencia.
- **Bloqueado por:** CI/dispositivo.

### T3 — Detección de duplicados previo
- **Implementado:** SHA-256 por streaming, duplicados del baúl, del propio lote y de entradas de MediaStore con el mismo tamaño; los duplicados no son seleccionables.
- **Pendiente:** validar con archivos reales y permisos de MediaStore en dispositivo.
- **Bloqueado por:** CI/dispositivo.

### T4 — Elección de destino (vault vs biblioteca)
- **Implementado:** radio baúl/biblioteca; baúl usa `VaultRepository.addToVault(deleteOriginal = false)` y biblioteca usa `LibraryImportRepository` (MediaStore Q+ o copia + MediaScanner pre-Q). No se borra el original.
- **Pendiente:** build, tests y validación de ambos destinos en dispositivo.
- **Bloqueado por:** CI/dispositivo.

### T10 — Validar en dispositivo
- **Necesita:** ADB en `127.0.0.1:39689` (Poco X4 Pro, Android 13)
  - Probar A8 (restaurar original), F3 (editar metadatos), F4 (PIN/bloqueo), F6 (backup/export)
  - Probar funciones de Fase 2 (E1 aviso doble scrobble, A2 descartes, N3 importación asistida, DJ-A1 crossfade, DJ-A4 silencios)
- **Bloqueado por:** CI verde + dispositivo disponible

---

## 4. ÁREAS DEL CÓDIGO Y QUÉ TOCAR

| Archivo | Para qué sirve | Quién lo toca |
|---------|---------------|---------------|
| `app/src/main/java/code/name/monkey/retromusic/fragments/stats/VaultPickerFragment.kt` | Baúl privado, importación SAF, menú de opciones | A8, F1, F3, F6 |
| `app/src/main/java/code/name/monkey/retromusic/fragments/stats/VaultRepository.kt` | addToVault, restoreToOriginal, deleteItem, markOriginalRestored | A8, F3, F6, T4 (destino vault) |
| `app/src/main/java/code/name/monkey/retromusic/service/staging/StagingAssetDraft.kt` | Borrador temporal de ingesta | T2, T3, T4 |
| `app/src/main/java/code/name/monkey/retromusic/service/staging/ImportAssistant.kt` | Orquestador de ingesta y deduplicación | T2, T3, T4 |
| `app/src/main/java/code/name/monkey/retromusic/repository/LibraryImportRepository.kt` | Copia a biblioteca y duplicados de MediaStore | T3, T4 |
| `app/src/main/java/code/name/monkey/retromusic/fragments/stats/ImportAssistantDialogFragment.kt` | UI de hoja de importación | T2, T3, T4 |
| `app/src/main/java/code/name/monkey/retromusic/repository/ScrobbleRepository.kt` | shouldScrobble (duración, baúl, opt-in) | E1, A2 |
| `app/src/main/java/code/name/monkey/retromusic/util/PanoScrobblerDetector.kt` | Detectar Pano instalado | E1 |
| `app/src/main/java/code/name/monkey/retromusic/util/ScrobbleKeyProvider.kt` | Preferencias de scrobbling (avoid_double_scrobble) | E1 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/DjAdaptiveCrossfade.kt` | Crossfade adaptativo | DJ-A1 |
| `app/src/main/java/code/name/monkey/retromusic/service/CrossFadePlayer.kt` | Reproductor con crossfade y volumen | DJ-A1, DJ-A4 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/SilenceDetector.kt` | Detección de silencios | DJ-A4 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/DayPartMixPlanner.kt` | Planificador por momento del día | DJ-B6 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/DjVoiceCommands.kt` | Parser de comandos de voz | DJ-B5 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/TrackSimilarity.kt` | Similitud offline | DJ-B2/B3 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/RecommendationEngine.kt` | Recomendaciones offline | DJ-B3 |
| `app/src/main/java/code/name/monkey/retromusic/service/djia/CapsuleModel.kt` / `CapsuleExportImport.kt` | Modo Cápsula DJ | DJ-D4 |
| `app/src/main/java/code/name/monkey/retromusic/repository/DuplicateScanRepository.kt` | Dedup por huella | C4 |
| `app/src/main/java/code/name/monkey/retromusic/service/tasks/TaskCenter.kt` | Centro de tareas | N13 |

---

## 5. CÓMO AGREGAR UNA NUEVA TAREA

1. Agrega una fila a la tabla de "Estado de tareas" con:
   - ID (T2, T3, T4, etc.)
   - Nombre de la tarea
   - Estado: `⏳ Pendiente` / `🚧 En curso` / `✅ Completo` / `⛔ Bloqueado`
   - Quién: tu nombre o "Sin asignar"
   - Bloqueado por: qué estás esperando
   - Notas: qué necesitas o qué hiciste

2. Si vas a trabajar en algo, cambia el estado a `🚧 En curso` y pon tu nombre.

3. Cuando termines, cambia a `✅ Completo` y describe qué hiciste en "Notas".

4. Si te bloqueas, cambia a `⛔ Bloqueado` y explica por qué en "Bloqueado por".

---

## 6. REGLA DE ORO

**Nunca trabajes en el mismo archivo que otro agente esté editando.** Si necesitas tocar un archivo que otro agente está usando, espera a que termine o coordina primero. Esto evita conflictos de merge y pérdida de trabajo.

---

**Última actualización:** 27-dic-2026  
**Último commit en rama:** 1aa3320 (CONTEXTO.md)  
**CI en progreso:** run 52157096063 (commit d7054de)