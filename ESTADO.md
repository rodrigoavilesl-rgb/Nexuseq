# NEXUS.EQ — estado del proyecto

**Versión vigente:** 3.0.0 (versionCode 9) · rama `claude/nexus-eq-v3-catedral` · app `cl.nexus.eq.v3`
**APK:** prelanzamiento `nexus-eq-v3` del repositorio. `full` ve y controla la canción (pide acceso a notificaciones); `lite` no lo pide.
**Compilar:** cada push a la rama corre `.github/workflows/nexus-eq.yml`: pruebas, APK, emulador Android 14 y capturas.

## Estructura
- `dsp/` filtros, sonoridad y `HiResCore` (DAC). `player/` reproductor y `HiResAudioSink`.
- `system/` enlace con Spotify: `BandMapper` (96 bandas), `SoundEngine` (ganancia, dinámica, sonoridad), `SystemEqService`, `SpectrumTap`.
- `presets/` 51 presets. `ui/` `Cathedral` (vitral), `ForgeKit` (controles), `EqScreen` (pestañas).

## Pendiente
- Verificar en el teléfono de Rodrigo: bandas aceptadas, estéreo por Bluetooth y afinación a oído.
- Calibración por modelo exacto de audífono y perfiles por salida (cable, Bluetooth, auto).
