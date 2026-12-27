# CLAIMS DE ARCHIVOS — RetroMusicPlayer

**Regla:** Un solo agente por archivo. Si un archivo está en esta tabla con estado `🚧 En curso`, ningún otro agente debe tocarlo hasta que pase a `✅ Completo` o se elimine la fila.

| Archivo | Reclamado por | Desde | Para qué | Estado |
|---------|--------------|-------|----------|--------|
| | | | | |

---

## Cómo usar

**Para reclamar un archivo:** Agrega una fila con tu nombre, fecha/hora, y qué vas a hacer. Estado: `🚧 En curso`.

**Para liberar un archivo:** Cambia el estado a `✅ Completo` o borra la fila cuando termines.

**Si necesitas un archivo que otro agente tiene:** Espera a que lo libere, o coordina directamente con ese agente para dividir el trabajo.

---

## Ejemplo

| app/src/main/java/.../VaultPickerFragment.kt | Agente-A | 27-dic 18:00 | A8 restaurar original | 🚧 En curso |
| app/src/main/java/.../TasteProfile.kt | Agente-B | 27-dic 18:05 | A2 descartes | ✅ Completo |
