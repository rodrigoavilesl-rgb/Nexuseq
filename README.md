# NEXUS.EQ v2.2.0 — Ecualizador y amplificador para Android

App nativa en Kotlin y Jetpack Compose. Dos rutas de audio:

1. **Sistema (Spotify, Deezer, Apple Music):** se engancha a la sesión de audio que publica la app y aplica `DynamicsProcessing` (EQ de 31 bandas + compresor suave + limitador).
2. **Archivos locales:** reproductor propio (Media3/ExoPlayer, salida PCM float) con biquads propios, preamp y limitador de picos.

## Cadena DSP
`Preamp + Amplificador (tope +12 dB)` → `Presets/AutoEQ + 10 bandas (RBJ biquads)` → `Limitador −1 dBFS`

- **Presets:** 30 de fábrica (Base, Graves, Géneros, Voz, Situación, Estudio, Hi-Fi / Hi-Res) y presets propios. Tabla de auditoría en `CHANGELOG.md`.
- **Preamp automático:** resta el pico de la respuesta para no saturar. Con AutoEQ importado se usa el preamp del archivo.
- **Amplificador:** 0 a +12 dB. El medidor de pico avisa cuando el limitador actúa.
- **Hi-Res:** coeficientes exactos a 44,1/48/96/192 kHz; formato del archivo visible en la UI.

## Compilar
Requiere JDK 17+, Android SDK 34 y Gradle 8.7+ (o Android Studio).

```
gradle :app:testFullDebugUnitTest   # 61+ tests JVM: matemática, presets, limitador, mapeo, persistencia
gradle :app:assembleFullDebug :app:assembleLiteDebug   # app/build/outputs/apk/{full,lite}/debug/
```
Requisito en el teléfono: Android 9 (API 28) o superior.

## Uso con Spotify
1. Abre NEXUS.EQ una vez y concede el permiso de notificaciones.
2. Reproduce algo en Spotify.
3. En Spotify: **Configuración › Calidad del audio › Ecualizador** y elige NEXUS.EQ.
4. Elige un preset y mueve el amplificador. Los cambios se aplican en vivo.
5. Para ver la canción y controlarla desde NEXUS.EQ: toca «Dar acceso…» y activa **Acceso a notificaciones** para NEXUS.EQ.

## Notas de campo
- En Samsung desactiva Dolby Atmos y Adapt Sound para no apilar ecualizadores.
- Excluye la app del ahorro de batería: si el sistema mata el servicio se pierde el enganche.
- El ajuste vive en memoria: si Android reinicia el proceso, vuelve a plano hasta que abras la app (limitación conocida, ver changelog).

## Estructura
```
app/src/main/java/cl/nexus/eq/
  dsp/       FilterType, FilterSpec, Biquad, EqMath, PeakLimiter, EqAudioProcessor
  autoeq/    AutoEqParser
  presets/   Presets (30), CustomPresetStore
  player/    PlayerEngine (ExoPlayer + salida float)
  nowplaying/ NowPlayingController, NexusNotificationListener, lógica de transporte
  system/    BandMapper, SystemEqBridge, SystemEqService, SessionReceiver
  ui/        EqViewModel, EqState, EqScreen, Theme
docs/superpowers/  diseño y plan de esta versión
```
