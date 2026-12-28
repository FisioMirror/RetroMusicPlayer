# PENDIENTES PARA EL 100 % — lista verificada contra el código

**Rama verificada:** `vibe/dj-features-0cc467` @ `22db603` (28-dic-2026 03:3x UTC)
**Autor:** Agente Lovable (auditoría; no cambia código)
**Método:** cada punto se contrastó con `grep`/lectura del código en `app/src/main`, no sólo con la documentación. Donde la doc y el código discrepan, **manda el código**.

Leyenda: ✅ hecho en código (falta sólo validar) · 🟡 parcial · ❌ no existe en código · 📱 sólo verificable en dispositivo · 🔒 bloqueado por algo externo (key, OAuth, binarios)

> Nada de esto está compilado ni probado en dispositivo todavía. "✅" significa "el código existe", no "funciona".

---

## 0. Contradicciones documentales — resueltas leyendo el código

| Tema | Doc decía | Código dice | Veredicto |
|---|---|---|---|
| A2 «Descartar» persistente | sí / no | `PreferenceUtil.dismissedSongIds` (L991) persistido; lo usan `TasteProfile` y `NowPlayingInsightDialog` | ✅ persiste. Falta: UI para ver/deshacer descartes |
| AmbientSceneController (C3) | "completo" (COORD #9) | `CrossFadePlayer.ambientVolumeFactor` existe, pero **nadie lo asigna** y `AmbientSceneController(` **no se instancia en ningún lado** | ❌ **no cableado**. El tablero T9 está mal |
| DJ-A1 marcadores de silencio | "completo" (COORD #8) | `crossFade()` lee `CrossFadeMarkerSource.markers`, pero **`setMarkers()` no se llama en ningún sitio** → siempre `null` | 🟡 el plan adaptativo corre **sin marcadores reales**. El tablero T8 está mal |
| A4 ReplayGain/key/copyright en lote | implementado / pendiente | `BatchTagEditorActivity` L345-358 escribe KEY, COPYRIGHT, REPLAYGAIN_*; `TagWriter` maneja TXXX | ✅ en código; falta validar MP4/WAV 📱 |
| A6 Fanart/TheAudioDB | verificado / falta UI | `ArtistImageLoader` usa ambos para la **foto** de artista; los modelos traen `artistbackground`/`hdmusiclogo` pero **ninguna pantalla los usa** | 🟡 thumbnail sí; fondos y logos ❌ |
| C5 bandeja persistente | sí / no | `PendingTagQueueRepository` persiste (JSON, tope, excluye baúl) | ✅ persiste; **sin reintento/backoff** |
| N6/N7 | aplicado / no | `loudnessGain()` en `CrossFadePlayer` (L167, 323, 490); `SleepTimerController` con fundido | ✅ en código; 📱 validar oído |
| F4 PIN/`FLAG_SECURE` | verificado / pendiente | `VaultLock.kt` + `FLAG_SECURE` sólo en `VaultPickerFragment` | 🟡 sólo la pantalla del baúl; reproductor/letras con pista del baúl **no** tienen `FLAG_SECURE` |
| StagingAssetDraft | existe / no existe | `service/staging/StagingAssetDraft.kt` existe | ✅ existe; actualizar la matriz 09 |
| N14 corte global | no hay / hay | `NetworkPolicy` usado por 19 clientes HTTP | ✅ (ya reconciliado por Vibe en 11-online) |
| CI | run `in_progress` / no checks | `.github/workflows/android.yml` sólo corre en **push/PR a `dev`**; ni `copilot-integracion` ni PR #1 lo disparan. `AGENTS.md` cita `build-apk.yml`, que **no existe** | explica el "no checks reported" |

---

## 1. Editor de tags y metadatos

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| A1 limpieza configurable | ❌ | `TitleCleaner` tiene 3 regex fijas; no hay Nightcore/8D/Slowed+Reverb/Remastered ni reglas por usuario ni excepciones |
| A2/C6 score multi-señal | ❌ | no hay score combinado ni umbral ajustable visible |
| A2 descartes | ✅ | ver §0. Falta lista "descartados" con deshacer |
| A3 release/edición | 🟡 | `IdentifyRepository`/`AcoustidService` tocan release groups; no hay selector de edición ni año original vs reedición ni fallback Deezer/iTunes de año |
| A4 editor avanzado | ✅/📱 | campos en individual y lote; validar MP4/WAV |
| A4 fork jaudiotagger | ❌ | evaluación pendiente (licencia LGPL) |
| A5 portada | 🟡 | `CoverArtService` tiene `front-1200`; `AudioFileCoverUtils` lee `folder.jpg`; **sin** resolución mínima configurable ni elección manual entre candidatas |
| A6 | 🟡 | ver §0 |
| A7 export/import tags | 🟡 | sólo hay entrada en `OtherSettingsFragment`; falta formato, import y migración |
| A8 SAF | ✅/📱 | validar Android 10-15 |
| A9 previews antes de escribir | ❌ | |
| H3 renombrado | 🟡 | `RenameService` existe; sin patrones favoritos, sin undo, **no mueve el `.lrc`** |

## 2. Letras y traducción

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| B1 | 🟡 | sin aviso de letra corta o basura |
| B2 word-level/TTML | 🟡 | sólo referencias en `LrclibService`/`MetadataRepository`; sin render palabra a palabra, sin guardar `.lrc` junto al audio |
| B3 LRCLIB | 🟡 | `Lrclib-App-Id` y `/api/v2` presentes; **sin** comparador manual de candidatas, filtro por duración visible, fuente mostrada ni "forzar refresco" |
| B4 tap para sincronizar | ❌ | no existe editor LRC ni desfase global |
| B5 pestaña traducción | ❌ | |
| B6 `LyricsTranslator` | ❌ | la clase no existe (el modelo Qwen sí está) |
| N5 romanización/compartir verso | ❌ | |

## 3. Identificación y duplicados

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| C1 AudD/AcoustID | 🟡🔒 | user key soportada; **sin manejo del error 21**, sin caché Room de huellas/MBID (sólo en `DuplicateScanRepository`), sin cola con backoff |
| C1 diagnóstico ABI `fpcalc` | ❌📱 | |
| C2 YAMNet | 🟡 | integrado; falta confianza visible, etiqueta voz/instrumental, fallback CPU, reintento de descarga |
| C3 reconocer entorno | 🟡 | `AmbientSceneDetector` con `RECORD_AUDIO`; **controller no cableado** (§0); sin `AudioPlaybackCapture`; sin acciones "buscar en biblioteca / lista de deseos" |
| C4 duplicados | 🟡 | Hamming + clusters existen; falta comparar bitrate/calidad y acciones de grupo |
| C5 bandeja | 🟡 | persiste; sin reintento ±3 s ni backoff |
| C6 heurísticas sin match | ❌ | |
| DJ-META-AI NVIDIA | 🟡🔒 | `NvidiaAiKeyProvider` y asistente existen; falta key y prueba |

## 4. Baúl, privacidad y red

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| F1/J7 mover al baúl | 🟡 | `MoveToVaultDialog` + `deleteOriginal` existen; verificar que borre **sólo** tras SHA-256 📱 |
| F2 limpieza `vault-playback` | ❌ **riesgo real** | `VaultCryptoStore.clearPlaybackCache()` existe pero **no se llama desde ningún lado**: los descifrados quedan en `cacheDir` |
| F2 crypto-erase/rotación | ❌ | |
| F3/F4 | 🟡 | ver §0; falta `FLAG_SECURE` en reproductor/letras con pista del baúl y autobloqueo 📱 |
| F6 | ✅/📱 | `VaultBackupRepository` existe; doc de riesgo de desinstalación pendiente |
| N12 fugas | 🟡📱 | 29 archivos usan `isVaultContent`; falta caché binaria de Glide y prueba real |
| N14 pantalla "qué sale del teléfono" | ❌ | sólo el switch; no hay registro de salidas |
| I5 caché binaria con TTL | 🟡 | `MetadataDiskCache` sí; portadas no |

## 5. Reproductor, audio y DJ IA

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| G2 notificación custom | ❌ | `layout_notification_collapsed/expanded.xml` **no se referencian desde ningún código** (código muerto) |
| G4 playlists por reglas | ❌ | sólo las smart fijas (historial, últimas, más tocadas) |
| G6 «Pon algo tranquilo» ↔ N10 | ❌ | depende de N10 |
| G7/G8 backup ampliado | ❌ | |
| DJ-A1 | 🟡 | §0: falta alimentar `CrossFadeMarkerSource.setMarkers()` desde `dj_audio_features`/`SilenceDetector` |
| AmbientSceneController | ❌ | §0 |
| DJ-A2 | 🟡 | falta `analyzer_version` (no existe en código) |
| DJ-PACK | 🟡 | SHA-256 sí; **sin reanudar descarga (Range), sin sólo-Wi-Fi, sin rollback** |
| DJ-LLM `LlmEngine` | ❌ | la interfaz no existe |
| DJ-B1/B2 | 🟡 | "Más como esta" sólo en `NowPlayingInsightDialog`; **no se puede guardar Smart Mix como playlist** |
| DJ-B3/B4 embeddings | ❌ | sin embeddings; `EnergyBpmAntiFatigue`/`SmartMixGenerator`/`DjBlockCurator` son helpers puros sin usar (decisión documentada por Vibe) |
| DJ-B5/B6 | 📱 | |
| DJ-D1/N8 pesos aprendidos | ❌ | no hay persistencia de pesos |
| DJ-D2/N1 `healthFlags` | ❌ | |
| DJ-D4 cápsula | 🟡 | `playlists` se exporta con nota "vacía en esta versión"; `beforeAfter` igual |
| DJ-V-A stingers | ❌ | |
| DJ-V-B TTS neuronal | ❌🔒 | |
| DJ-V-STT offline | ❌ | |
| N10 pedidos libres | ❌ | no hay parser en esta rama (mi trabajo previo se perdió sin subir) |
| N11 | ✅/📱 | `NowPlayingInsightDialog` abierto desde `AbsPlayerFragment` |
| UX1 bandeja de actividad | 🟡 | |
| Accesibilidad | ❌ | ~183 de 187 layouts sin ningún `contentDescription`; sin auditoría 48 dp ni reducción de movimiento global |

## 6. Estadísticas y scrobbling

| ID | Estado | Evidencia / qué falta |
|---|---|---|
| D1/J1/J2 `origin` | ❌ | Room sigue en **v29**; no hay columna `origin` |
| D2 período anterior / compartir | ❌ | |
| D3 mood con confianza | ❌ | |
| D4/F5 público/privado | 🟡 | exclusión del baúl en `PlayEventDao` y exportador; falta auditar todas las consultas |
| D6 dedup reimport | ❌🔒 | sólo si hay lectura Pro |
| E1 | ✅/📱 | `MediaSessionManager` (scrobble de otras apps) ❌ |
| E2 now playing | ❌ | |
| E3 favoritos remotos | ❌ | |
| E4 motivo de fallo / reintento forzado | ❌ | |
| E5/J6 tests de salidas del baúl | 🟡 | |
| D5b acciones desde el radar de salud | ❌ | |

## 7. Online, playlists y YouTube

Todo lo de esta sección es **del Vibe Agent (T11/T12)** o está 🔒 por OAuth/proveedor. YouTube excluido. N3/K1-K3: implementado por Vibe con el diálogo (T2-T4); falta validar cabecera con `MediaExtractor`, y build/dispositivo.

## 8. Arquitectura

Ninguno existe en código: `DjSessionState`, `PipelineEventBus`, `healthFlags`, `TrackAssetId`/`CanonicalWorkId`, `origin` (Room 29→30), `analyzer_version`, `LlmEngine`, presupuestos de recursos, graduación de confianza unificada. Todos ❌.

---

## 9. NUEVOS — puntos que no estaban en la lista

1. **`clearPlaybackCache()` nunca se llama** (F2): fuga de audio descifrado del baúl en `cacheDir`. Prioridad alta de privacidad.
2. **`AmbientSceneController` no se instancia** y el tablero lo da por completo.
3. **`CrossFadeMarkerSource.setMarkers()` no tiene llamadores**: DJ-A1 funciona "a ciegas".
4. **Layouts de notificación custom sin uso** (código muerto) — G2.
5. **CI no corre en las ramas de trabajo**: `android.yml` sólo escucha `dev`; además **no ejecuta tests JVM** (`testNormalDebugUnitTest`), sólo `lint` y `assemble`. Los 70 tests JVM nunca corren en CI.
6. **`AGENTS.md` documenta `build-apk.yml` y el workflow id 463330553**, que no están en el repo.
7. **Room `exportSchema = false`**: sin esquemas exportados no se pueden escribir tests de migración para 29→30.
8. **`FLAG_SECURE` sólo en la lista del baúl**: reproductor, letras y "¿Por qué suena?" con pista del baúl quedan capturables y aparecen en "recientes".
9. **Accesibilidad casi nula** en layouts (≈98 % sin `contentDescription`).
10. **No hay UI para revisar/deshacer "descartados"** (A2), aunque persistan.
11. **Smart Mix no se puede guardar como playlist** ni compartir.
12. **`AutoMediaIDHelper.MEDIA_ID_MUSICS_BY_SEARCH` con TODO**: búsqueda por voz en Android Auto sin terminar.
13. **Mi trabajo previo (N10 parser + ImportAssistantActivity) se perdió sin subir**; N3 ya lo cubrió Vibe con el diálogo, así que sólo hay que rehacer N10.

---

## 10. Propuesta de reparto (para no chocar)

**Vibe Agent (ya es dueño):** T2-T4/N3, T11, T12, T13/N12, T14, T15 — privacidad, online, playlists, importación, navegación del reproductor.

**Agente Lovable (propuesto), en este orden (Regla 13: una función a la vez):**
1. F2 limpieza `vault-playback` + `FLAG_SECURE` en superficies con pista del baúl (coordinar con Vibe por T13: son archivos distintos de los suyos).
2. C3 cablear `AmbientSceneController` (opt-in, por defecto 1.0, sin cambiar el comportamiento).
3. DJ-A1 alimentar `CrossFadeMarkerSource` desde `dj_audio_features`.
4. N10 + G6 parser de pedidos libres (toca `DjSessionActivity`: reclamar antes, Vibe lo editó por última vez en `79830a42`).
5. DJ-B1 guardar Smart Mix como playlist.
6. B4 tap-para-sincronizar + B6 `LyricsTranslator`.
7. A1 reglas de limpieza configurables.
8. E2/E3/E4 scrobbling.
9. D1 Room 29→30 (`origin`) con `exportSchema = true`.
10. Accesibilidad.

CI (punto 5 de §9) queda para el final, como pidió el usuario.
