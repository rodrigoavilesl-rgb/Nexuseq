# NEXUS.EQ v3.2.0 — Ecualizador y amplificador para Android

App nativa en Kotlin y Jetpack Compose. Dos rutas de audio:

1. **Sistema (Spotify y otras):** `DynamicsProcessing` con 96 bandas y bloque de 4096 muestras.
2. **Archivos propios:** Media3 con `HiResCore`: EQ en doble precisión, sobremuestreo, válvula y limitador.

Estado, estructura y pendientes en `ESTADO.md`; cambios en `CHANGELOG.md`.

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
- Quita la restricción de batería si el enlace se corta.

Tipografías Grenze Gotisch, Cinzel y Alegreya Sans, licencia SIL OFL 1.1.
