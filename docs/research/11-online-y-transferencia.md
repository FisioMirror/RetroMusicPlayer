# Online, identificación y transferencia de playlists

**Estado:** investigación y avance parcial, pendiente de build y pruebas en CI/dispositivo.

## Identificación con AcoustID

La ruta principal sigue siendo Chromaprint/fpcalc local → AcoustID → MusicBrainz. No hay evidencia en este cambio de que AcoustID esté caído; la mejora evita depender de una sola respuesta.

Cuando AcoustID no tiene clave, falla, está limitado o no devuelve candidatos, `IdentifyRepository` lee título/artista locales (con nombre de archivo como último recurso) y consulta los candidatos ya disponibles de Deezer/iTunes mediante `CoverArtService.searchTrackCandidates`. Las candidatas se ordenan por similitud de artista, título y duración y conservan su origen. La aplicación no escribe etiquetas sin la confirmación correspondiente y el baúl sigue excluido de los escaneos automatizados.

Esta alternativa no equivale a identificación por huella: es una recuperación por metadatos y debe presentarse como tal. Para reconocimiento Shazam-like cuando faltan metadatos hace falta evaluar un proveedor de fingerprint con credenciales y términos de uso; no se implementó un cambio ciego de proveedor.

## Recomendaciones online y previews

`RecommendationsActivity` agrega una acción para tomar la canción actual como semilla, buscar candidatos Deezer/iTunes, ordenarlos con `OnlineRecommendationPlanner` y reproducir previews de 30 segundos con `PreviewPlayer`.

- La semilla se excluye de sus propias recomendaciones.
- Las candidatas sin preview válida se filtran antes de mostrarlas.
- El preview no es reproducción streaming completa ni descarga persistente.
- Si la búsqueda online falla o no hay previews válidos, la pantalla vuelve a las recomendaciones locales con un aviso.
- La reproducción completa requiere un proveedor con playback autorizado y, según el servicio, SDK/OAuth.

## Transferencia entre servicios

`PlaylistTransferPlanner` es un componente puro de planificación. Recibe pistas origen y candidatos con `providerId`, calcula artista/título/duración y devuelve `MATCHED`, `NEEDS_REVIEW` o `UNMATCHED`.

No implementa OAuth ni creación de playlists en Spotify, Deezer, YouTube Music o Tidal. `ImportPlaylistDialog` actual sigue refiriéndose a playlists locales de MediaStore, no a cuentas de streaming. Antes de integrar escritura en cuentas hay que:

1. Elegir el proveedor y revisar su documentación oficial de APIs, scopes y límites.
2. Implementar OAuth con consentimiento explícito y tokens/storage privados.
3. Mostrar un preview de la playlist y pedir confirmación antes de cualquier escritura.
4. Mantener los identificadores de proveedor y registrar errores sin exponer credenciales.
5. Probar cancelación, reintentos y revisión de coincidencias dudosas.

## Límites de este avance

No se modificó el POC de YouTube ni se agregaron descargas de audio. No se agregaron credenciales, endpoints privados ni integraciones de cuentas. Los cambios de código y tests de este archivo de trabajo todavía no se afirman como compilados o verdes; la verificación local disponible debe complementarse con CI cuando el acceso lo permita.
