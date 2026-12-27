# Privacidad del baúl en superficies externas

**Estado:** correcciones de código aplicadas en varias superficies; N12 sigue parcial hasta caché/logs y validación en dispositivo.

## Política aplicada

`VaultPresentationPolicy` centraliza la regla ya documentada por las preferencias: una canción pública puede exponer metadatos; una `VaultSong` sólo expone metadatos reales cuando el usuario habilitó explícitamente `vaultPanoScrobbleOptIn`. Sin ese permiso, la superficie debe usar texto genérico y no cargar artwork real.

Este permiso no se confunde con los modos visuales `DISCREET`, `BALANCED` y `COMPLETE` de la notificación. El opt-in de Pano también advierte que otras apps con acceso a MediaSession pueden ver los metadatos.

## Correcciones realizadas

- `MusicService.updateMediaSessionMetaData` usa la política central y ejecuta `onCompletion` también al limpiar metadata de una canción vacía.
- `AutoMusicProvider` ya no publica título, artista ni icono real de `VaultSong` en la cola de Android Auto cuando no hay permiso. Las entradas reproducibles usan la misma política.
- Se agregaron tests puros para la matriz de permiso.
- `Song.isVaultContent()` detecta tanto `VaultSong` como IDs sintéticos, incluso si el tipo se pierde al parcelar.
- `Song.forExternalPresentation()` produce una copia genérica sin ruta, albumId real ni metadatos para lockscreen, Drive Mode y los seis widgets.
- `PersistentStorage` guarda una entrada genérica no reproducible para el baúl sin permiso; `ShareInstagramStory`, los diálogos y los menús de compartir bloquean `VaultSong`.
- MediaService, Android Auto, notificaciones y broadcasts públicos también usan la detección por tipo o ID sintético.
- Se agregaron tests Robolectric para presentación de `VaultSong`, IDs sintéticos y canciones públicas.

## Superficies que siguen pendientes

Ya se aplicó presentación genérica o bloqueo de exportación en lockscreen, Drive Mode, widgets, recents y compartición. Quedan por auditar la caché de Glide/imágenes, historial local y logs, además de validar en dispositivo notificaciones, lockscreen, Android Auto, widgets y recents con una pista real del baúl. No se debe marcar N12 como completo hasta esas pruebas.

## Próximo orden recomendado

1. Auditar caché de artwork, historial local y logs sin imprimir metadatos privados.
2. Ejecutar tests de fuga y validación en dispositivo con una pista del baúl.
3. Mantener N12 parcial hasta evidencia de esas pruebas; N18 local ya está implementado, pero OAuth sigue separado.
