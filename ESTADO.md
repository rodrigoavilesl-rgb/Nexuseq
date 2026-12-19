# NEXUS.EQ — estado del proyecto

**Versión vigente:** 2.5.0 (versionCode 8) · rama `claude/vigilant-fermat-xetsot`
**Variantes:** `lite` (sin acceso a notificaciones; la que se instala sin bloqueo de Play Protect) y `full` (muestra y controla el tema de Spotify).
**Compilar:** `export ANDROID_HOME=$HOME/android-sdk; gradle --no-daemon --max-workers=2 :app:testFullDebugUnitTest :app:assembleLiteDebug :app:assembleFullDebug` (106 tests). Si Maven devuelve 429, reintentar con `--max-workers=1`.
**APK:** salen en `app/build/outputs/apk/{lite,full}/debug/`; se copian a `dist/` (ignorada por git).

## Estructura
- `dsp/` biquads, limitador, procesador de audio. `presets/` 30 presets. `autoeq/` importador.
- `system/` enlace con Spotify: `SystemEqService` (DynamicsProcessing + Virtualizer + BassBoost), `SessionReceiver`, `SystemEqBridge`.
- `nowplaying/` tema y transporte. `player/` reproductor de archivos hi-res.
- `ui/` `EqScreen` (4 pestañas AHORA·PRESETS·MEZCLA·BANDAS), `MetalKit` (tema metal/fuego), `Theme`, `EqViewModel`.

## Historial resumido
2.1 presets+amplificador+31 bandas · 2.2 lite/full y enlace Spotify · 2.3 Graves/Medios/Agudos · 2.4 rediseño metal/fuego · 2.5 Modo Fiesta (estéreo, bass boost). Detalle en `CHANGELOG.md`.

## Pendiente / ideas
- Ancho estéreo por software (M/S) en el reproductor de archivos: Spotify no lo permite si el equipo no ofrece Virtualizer por Bluetooth.
- Guardar preset/amp/tono al reiniciar el proceso (hoy vuelve a Plano).
- Medidor de pico solo mide el reproductor de archivos, no Spotify.
- Curvas Harman/BBC/ISO 226 son aproximaciones de 1–3 filtros.
- Sin verificar en dispositivo: afinación del compresor/limitador de sistema, Virtualizer por Bluetooth y el aspecto visual del tema.
