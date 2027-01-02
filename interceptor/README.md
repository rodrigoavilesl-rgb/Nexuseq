# INTERCEPTOR v1.0.0

Juego 3D de defensa antiaérea sobre Limache para Android. Funciona sin internet. Código, modelos, música y efectos son originales y se generan desde este repositorio.

| Archivo vigente | Uso |
|---|---|
| `dist/INTERCEPTOR-v1.0.0.apk` | Instalar en el teléfono (Android 8 o superior) |
| `dist/interceptor.html` | La misma versión en un solo archivo, para navegador |

## Estructura
- `src/sim.js`: reglas, oleadas, armas, enemigos y economía. Sin dependencias de pantalla. **El balance se ajusta aquí** (`ARMAS`, `ENEMIGOS`, `MEJORAS`).
- `src/modelos.js`: modelos 3D procedurales (edificios, enemigos, jefes).
- `src/escena.js`, `src/efectos.js`: valle, cámara, fuego, partículas, escombros y postproceso (Three.js).
- `src/sonido.js`: mezcla, paneo, eco del valle y atenuación de la música en explosiones grandes.
- `src/main.js`, `src/index.html`, `src/estilo.css`: interfaz táctil, menús y guardado.
- `tools/musica.py`, `tools/efectos.py`: síntesis de la banda sonora y los efectos.
- `android/`: contenedor nativo (WebView a pantalla completa).

## Compilar
```
npm install
npm run build                                   # dist/interceptor.html y assets de Android
cd android && gradle assembleRelease            # JDK 17+, ANDROID_HOME con platform 35
npm run audio                                   # solo si cambias música o efectos (numpy, scipy, ffmpeg)
```

## Pruebas
- `node tests/sim.test.mjs`: reglas del juego.
- `node tests/navegador.mjs`: toques reales, audio, pausa, guardado y memoria en Chromium.
- `node tests/balance.mjs`: partidas de un bot con tres niveles de habilidad.
- `node tests/captura.mjs <carpeta>`: capturas de cada estado.

## Firma
`android/instalacion-directa.keystore` es una clave de desarrollo con contraseña pública. Sirve para instalar y actualizar directo en el teléfono. Para Play Store hay que crear una clave privada y no subirla al repositorio.

Licencias de terceros: Three.js (MIT), tipografía Saira Extra Condensed (SIL OFL 1.1).
