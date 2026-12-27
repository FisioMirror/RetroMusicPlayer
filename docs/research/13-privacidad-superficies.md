# Privacidad del baúl en superficies externas

**Estado:** auditoría parcial y primera corrección; no equivale a cerrar N12.

## Política aplicada

`VaultPresentationPolicy` centraliza la regla ya documentada por las preferencias: una canción pública puede exponer metadatos; una `VaultSong` sólo expone metadatos reales cuando el usuario habilitó explícitamente `vaultPanoScrobbleOptIn`. Sin ese permiso, la superficie debe usar texto genérico y no cargar artwork real.

Este permiso no se confunde con los modos visuales `DISCREET`, `BALANCED` y `COMPLETE` de la notificación. El opt-in de Pano también advierte que otras apps con acceso a MediaSession pueden ver los metadatos.

## Correcciones realizadas

- `MusicService.updateMediaSessionMetaData` usa la política central y ejecuta `onCompletion` también al limpiar metadata de una canción vacía.
- `AutoMusicProvider` ya no publica título, artista ni icono real de `VaultSong` en la cola de Android Auto cuando no hay permiso. Las entradas reproducibles usan la misma política.
- Se agregaron tests puros para la matriz de permiso.

## Superficies que siguen pendientes

La revisión encontró llamado directo a metadatos y artwork de `VaultSong` en:

- `LockScreenActivity` y `DriveModeActivity`.
- `AppWidgetSmall`, `AppWidgetMD3`, `AppWidgetClassic`, `AppWidgetBig`, `AppWidgetCard` y `AppWidgetCircle`.
- Posibles caché/compartición en `PersistentStorage` y `ShareInstagramStory`, que requieren auditoría antes de exportar.

Estas superficies todavía deben aplicar una política explícita o usar presentación genérica. No se debe marcar N12 como completo hasta probar notificaciones, lockscreen, Android Auto, widgets, recents y logs con una pista del baúl.

## Próximo orden recomendado

1. Aplicar la política a widgets y activities externas, con fallback visual genérico.
2. Bloquear compartición/exportación de `VaultSong` y revisar caché de artwork.
3. Agregar tests de fuga y validación en dispositivo.
4. Después de esto, continuar con N18 UI y las integraciones online que requieren OAuth.
