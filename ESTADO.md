# NEXUS.EQ — estado del proyecto

**Versión vigente:** 5.0.0 (versionCode 14) · rama `claude/nexus-eq-v3-catedral` · app `cl.nexus.eq.v3`
**APK:** prelanzamiento `nexus-eq-v3` del repositorio. `full` ve y controla la canción (pide acceso a notificaciones); `lite` no lo pide.
**Compilar:** cada push a la rama corre `.github/workflows/nexus-eq.yml`: pruebas, APK, emulador Android 14 y capturas.

## Estructura
- `dsp/` filtros, sonoridad y `HiResCore` (DAC). `player/` reproductor y `HiResAudioSink`.
- `system/` enlace con Spotify: `BandMapper` (96 bandas), `SoundEngine` (ganancia, dinámica, sonoridad), `SystemEqService`, `SpectrumTap`.
- `system/Speakers.kt`, `SoundRepo.kt` perfiles por parlante. `calib/` calibración con micrófono.
- `presets/` 59 presets (8 son las curvas de la 2.5). `ui/` `Receiver` (vúmetros, dial, puertas), `Controls`, `EqScreen` (pestañas).

## Pendiente
- Verificar en el teléfono de Rodrigo: bandas aceptadas, estéreo por Bluetooth y afinación a oído.
- Probar la calibración con los Mifa, el Aiwa y el Blik grande reales.
- Dos parlantes con el mismo nombre Bluetooth comparten perfil.
