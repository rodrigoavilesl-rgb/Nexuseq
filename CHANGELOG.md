# Changelog

## v5.1.0 — 2026-12-26 · Prototipo Blik (versionCode 15)
- **Perfiles para el catálogo Blik:** BassGo, Live y Live Pro, Powerbass, Moonlight, Powerboost, Rockwood, Revo, Lightup, Screamer, Voice, Bookshelf y Fidelity arrancan con su sonido y su nivel de limpieza. Los pisos de grave son provisionales: se ajustan con la medición de los BassGo.
- **Diagnóstico en Parlantes:** una línea que dice cómo está saliendo el sonido (teléfono, cable, USB o Bluetooth, conocido o nuevo) y qué revisar si no suena.
- **Sin marca:** nombres y colores propios; no usa logo ni marca Blik. La app de Blik (Blik EQ) no se usa ni se conecta.
- **Limitación conocida:** NEXUS.EQ corrige el sonido del sistema; no lee la batería ni habla con el protocolo del parlante. Emparejar sigue siendo tarea del teléfono.

## v5.0.0 — 2026-12-26 · Fusión 2.5 + 3.1 (versionCode 14)
**Causa de la saturación.** El refuerzo grave usaba el `BassBoost` de Android, que suma nivel sin que el margen automático lo descuente; en simulación llegaba a +6 dB sobre el tope y recortaba 25 % de las muestras. Ese refuerzo y el amplificador sobreviven al cambio de preset y el Puente no lo mostraba. Los presets solos no recortan (v2.5, v3 y v4: 0 %).
- **Refuerzo grave propio**, dentro de las 96 bandas y con margen descontado. El `BassBoost` de Android queda siempre apagado.
- **Limpieza por parlante (0 a 4):** control dinámico bajo 120 Hz que fija el mismo tope de grave de salida para cualquier preset, y 1 dB menos por paso. Tecla «¿Satura? Limpiar» en el Puente. Los Blik parten en 1.
- Amplificador hasta +6 dB (antes +12) con limitador a −13 dB; 1 dB de margen extra en todo preset.
- Prioridad sobre versiones viejas instaladas, y aviso para desinstalarlas.
- De la 2.5: **Modo fiesta** (ahora sin recorte) y sus ocho curvas en **Clásicos 2.5**. De la 3.1: perfil por parlante, protección y calibración.
- **Spotify:** canción, pausa y siguiente en el frente; sonido fijo por artista; notificación con encender, otro sonido y limpiar. Usa los avisos «Estado de transmisión del dispositivo» y teclas multimedia, sin acceso a notificaciones.
- **Frente nuevo:** mueble de nogal, aluminio champaña, vúmetros de luz cálida, dial de sintonía y perilla de fuerza. Luz piloto «Refuerzo».

## v4.0.0 — 2026-12-26 · Receptor estelar (versionCode 13)
- **Diseño nuevo:** frente de receptor hi-fi de los 80 (aluminio cepillado, nogal, display fluorescente, agujas VU con inercia) sobre casco de nave, con núcleo de cristal que late con los graves. Diseño propio, sin marcas.
- **Sonidos de encendido** sintetizados (`fx/ShipSynth`): carga, relé, servo, cristal, reactor y apagado. Se desactivan en Taller.
- Mismo encendido en cuatro pasos, ahora con 1,25 s por paso.
- Forja pasa a llamarse **Amplificador** y Órgano, **Ecualizador**. La lógica de audio y los datos guardados no cambian.
- El diseño Catedral queda en el historial (v3.2.0).

## v3.2.0 — 2026-12-25 · Puente (versionCode 12)
- **Puente:** pantalla única con cuatro sistemas en orden (enlace, parlante, sonido, fuerza) y un solo botón que indica el paso siguiente.
- **Encendido por etapas** (`SoundRepo.stage`): original → correcciones del parlante → preset a media fuerza → completo. Encendido y apagado se recuerdan. Apagada suena el original, igualado en volumen.
- Barra inferior de 5 a 3 pestañas. Forja, Órgano y Parlantes pasan al **Taller**.
- **Sonidos** abre en ocho rápidos; los 51 siguen por categoría.
- Incluye lo de v3.1.1, que no se distribuyó.

## v3.1.1 — 2026-12-25 (versionCode 11)
- **Prueba de oído:** alterna tu sonido con uno de radio. Se descartó medir la salida con `Visualizer(0)`: dejaba sin respuesta al emulador.
- **Fuerza del preset** 50–200 %.
- El aviso «Es nuevo» desaparece al primer cambio y ya no nombra un preset equivocado.

## v3.1.0 — 2026-12-25 · Parlantes (versionCode 10)
Se instala encima de la v3.0.0 y conserva sus ajustes (quedan en «Este teléfono»).
- **Perfil por parlante:** `SpeakerBook` guarda preset, tono, bandas y correcciones por salida (nombre Bluetooth, USB, cable, teléfono). `SoundRepo` es el dueño único del ajuste, compartido por pantalla y servicio: el cambio ocurre también con la app cerrada.
- **Reconocimiento:** Mifa, Aiwa, Blik y Zealot parten con preset y piso sugeridos. Los pisos vienen de fichas publicadas y se pueden editar.
- **Protección de graves:** Butterworth de 24 dB/oct a 0,8 × piso (−0,7 dB en el piso).
- **Calibración con micrófono:** barrido de 6 s, tres posiciones, corrección de 200 Hz a 10 kHz al 60 %, realce máximo de 3 dB. Rechaza tomas con ruido, saturadas o muy distintas entre sí.
- Pestaña nueva **Parlantes**.

## v3.0.0 — 2026-12-25 · Catedral (versionCode 9, `cl.nexus.eq.v3`)

### Corregido (causa raíz)
- **Graves imprecisos en Spotify.** `DynamicsProcessing` se creaba con el bloque por defecto (10 ms → 512 muestras a 48 kHz: 94 Hz por bin). Las bandas graves compartían bin. Simulado sobre el algoritmo de AOSP (`DPFrequency.cpp`), el error máximo bajo 200 Hz en Bass Boost era 2,8 dB. Ahora se piden 80 ms (4096 muestras, 11,7 Hz por bin) y 96 bandas alineadas a bins: error < 0,3 dB (`BandMapperTest`).
- **Los archivos de 24/32 bit sonaban sin ecualizar.** Con salida float, `DefaultAudioSink` omite los `AudioProcessor` propios. `HiResAudioSink` procesa antes.
- **El ajuste se perdía al reiniciar.** Se guarda completo y el servicio lo recupera aunque la app no se abra.
- **Amplificador saturado.** El limitador de Android mide RMS, no picos: con ganancia extra el umbral baja de −1 a −9 dB.

### Nuevo
- 51 presets rehechos con reglas verificadas por prueba; cubren los 22 nombres de Spotify.
- Comparar con el original al mismo volumen percibido (ponderación K, BS.1770).
- Sonoridad adaptativa según el volumen del teléfono (inspirada en ISO 226, compensación parcial).
- Dinámica Pura / Densa / Nocturna.
- DAC Hi-Res para archivos: 2×/4×, tres filtros de reconstrucción, válvula, escena de sala, ancho, limitador con anticipación sobremuestreado.
- Interfaz Catedral con espectro real (permiso de micrófono opcional; no graba).
- También se enlaza con YouTube Music, Tidal, Amazon Music, Qobuz y SoundCloud, si esas apps publican su sesión.

### Migración
- App nueva (`cl.nexus.eq.v3`) con firma fija en el repo. Hay que desinstalar la v2.x para no ecualizar dos veces. Los presets propios de la v2.x no se traspasan.

### Límites
- Spotify no entrega su audio: ahí no hay sobremuestreo, válvula ni escena de sala.
- Las medidas del motor son sobre AOSP; un fabricante puede traer otra implementación.
- El motor nuevo agrega cerca de 85 ms de retardo: no se nota en música, sí podría notarse en video.

### Auditoría de presets (`PresetReportTest`, 48 kHz)

| Preset | Categoría | Filtros | Pico (dB) | Preamp auto (dB) | 50 Hz | 1 kHz | 10 kHz |
|---|---|---|---|---|---|---|---|
| `plano` | Base | 0 | +0.0 | +0.0 | +0.0 | +0.0 | +0.0 |
| `metal` | Metal | 5 | +3.2 | -3.2 | +2.8 | -0.9 | +1.6 |
| `thrash` | Metal | 7 | +2.6 | -2.6 | +1.3 | +0.5 | +0.7 |
| `death_metal` | Metal | 7 | +3.6 | -3.6 | +2.6 | +0.2 | +0.9 |
| `black_metal` | Metal | 5 | +4.0 | -4.0 | +3.8 | +0.1 | -1.0 |
| `doom` | Metal | 5 | +4.5 | -4.5 | +3.6 | +0.6 | -1.0 |
| `metalcore` | Metal | 6 | +3.0 | -3.0 | +2.2 | +0.2 | +1.4 |
| `rock` | Géneros | 4 | +3.2 | -3.2 | +2.8 | +0.0 | +1.4 |
| `soft_rock` | Géneros | 4 | +2.0 | -2.0 | +1.9 | +0.5 | +0.5 |
| `ska` | Géneros | 5 | +2.0 | -2.0 | +0.8 | +0.9 | +1.0 |
| `en_vivo` | Géneros | 6 | +2.0 | -2.0 | -0.1 | +0.7 | +1.1 |
| `pop` | Géneros | 4 | +2.0 | -2.0 | +1.8 | +0.2 | +1.0 |
| `electronica` | Géneros | 4 | +4.4 | -4.4 | +2.9 | -0.1 | +1.6 |
| `techno` | Géneros | 4 | +4.3 | -4.3 | +4.0 | -1.1 | +1.8 |
| `dance` | Géneros | 4 | +4.2 | -4.2 | +3.5 | +0.2 | +1.1 |
| `hiphop` | Géneros | 4 | +5.1 | -5.1 | +3.7 | +0.1 | +0.9 |
| `rnb` | Géneros | 5 | +4.0 | -4.0 | +3.7 | +0.2 | +0.5 |
| `reggae` | Géneros | 4 | +4.5 | -4.5 | +4.0 | -0.2 | +0.4 |
| `latina` | Géneros | 4 | +3.0 | -3.0 | +2.6 | +0.0 | +1.7 |
| `jazz` | Géneros | 4 | +1.8 | -1.8 | +1.7 | +0.1 | +0.9 |
| `clasica` | Géneros | 3 | +1.3 | -1.3 | +1.1 | -0.1 | +0.8 |
| `acustica` | Géneros | 5 | +1.8 | -1.8 | +1.4 | +0.2 | +1.2 |
| `folk` | Géneros | 4 | +1.2 | -1.2 | +1.1 | +0.6 | +0.5 |
| `piano` | Géneros | 5 | +1.7 | -1.7 | +1.1 | +0.3 | +0.8 |
| `lounge` | Géneros | 4 | +1.5 | -1.5 | -1.3 | +1.2 | +0.2 |
| `bass_boost` | Graves y agudos | 2 | +6.8 | -6.8 | +6.2 | -0.2 | -0.0 |
| `bass_extremo` | Graves y agudos | 3 | +8.7 | -8.7 | +8.5 | -0.4 | -0.0 |
| `deep` | Graves y agudos | 3 | +4.8 | -4.8 | +3.9 | -0.1 | -1.7 |
| `bass_reducer` | Graves y agudos | 1 | +0.0 | +0.0 | -5.8 | -0.0 | -0.0 |
| `agudos_mas` | Graves y agudos | 2 | +4.0 | -4.0 | +0.0 | +0.0 | +2.9 |
| `agudos_menos` | Graves y agudos | 2 | +0.0 | +0.0 | -0.0 | -0.2 | -3.8 |
| `voces` | Voz | 5 | +2.3 | -2.3 | -7.9 | +1.0 | -0.0 |
| `podcast` | Voz | 4 | +2.3 | -2.3 | -10.7 | +0.3 | -0.3 |
| `ruta` | Situación | 4 | +5.0 | -5.0 | +4.2 | +0.4 | +2.3 |
| `audifonos` | Situación | 3 | +2.8 | -2.8 | +2.5 | -0.2 | -1.0 |
| `parlante_pequeno` | Situación | 5 | +3.7 | -3.7 | -5.9 | +0.1 | +1.4 |
| `cine` | Situación | 4 | +4.2 | -4.2 | +3.3 | +0.3 | +1.3 |
| `nocturno` | Situación | 4 | +1.7 | -1.7 | -0.5 | +0.3 | -1.5 |
| `loudness` | Situación | 4 | +5.5 | -5.5 | +5.0 | -0.3 | +1.8 |
| `claridad` | Situación | 3 | +2.0 | -2.0 | -0.1 | -0.1 | +1.3 |
| `gran_salon` | Situación | 5 | +1.9 | -1.9 | -2.9 | +0.1 | +1.3 |
| `estudio_referencia` | Estudio | 1 | +0.0 | +0.0 | -0.2 | -0.0 | -0.0 |
| `bbc_dip` | Estudio | 1 | +0.0 | +0.0 | -0.0 | -0.8 | -0.2 |
| `harman_sala` | Estudio | 2 | +5.0 | -5.0 | +4.7 | -0.3 | -1.9 |
| `harman_over_ear` | Estudio | 2 | +6.0 | -6.0 | +5.7 | -0.0 | -1.4 |
| `harman_in_ear` | Estudio | 4 | +6.2 | -6.2 | +6.0 | -0.1 | -1.4 |
| `mezcla_translation` | Estudio | 2 | +0.7 | -0.7 | -36.1 | +0.5 | -10.5 |
| `master_aire` | Estudio | 3 | +2.4 | -2.4 | -0.3 | -0.1 | +0.8 |
| `hires_aire` | Hi-Fi / Hi-Res | 2 | +3.3 | -3.3 | +0.0 | +0.0 | +1.6 |
| `audiofilo_tilt` | Hi-Fi / Hi-Res | 2 | +1.5 | -1.5 | +1.3 | -0.0 | -1.3 |
| `iso226_bajo_volumen` | Hi-Fi / Hi-Res | 4 | +5.7 | -5.7 | +4.9 | -0.2 | +1.1 |


## v2.5.0 — Fiesta: estéreo y bass boost de sistema
- Pestaña MEZCLA: panel FIESTA con botón MODO FIESTA (preset Bass Boost, tono +3/+2, amp +4, estéreo 100 %, bass boost 60 %), slider Estéreo y slider Bass boost.
- `SystemEqService` engancha además `Virtualizer` y `BassBoost` por sesión (opcionales; el evento de enlace informa estéreo=sí/no).
- Límite: el efecto depende del fabricante; muchos equipos no virtualizan por Bluetooth.
- 106 tests.

## v2.4.0 — Rediseño metal · fuego · tecnología
- Interfaz reorganizada en 4 pestañas inferiores: AHORA (reproducción, enlace Spotify, archivos/AutoEQ, batería), PRESETS, MEZCLA (Graves/Medios/Agudos + Amplificador) y BANDAS (10 bandas, avanzado).
- Cabecera fija: logo de llama, LED de enlace con Spotify, ganancia total y curva de respuesta siempre visible.
- Tema acero cepillado con remaches, trazos y botones con degradé de fuego (#C13832 → #E55302 → #F4AA00), LEDs con halo y fondo con cuadrícula técnica y brasas.
- Medidor de pico de 24 segmentos LED (calypso → amarillo → rojo; rojo = limitador actuando). Lógica en `MeterLogic.kt`, 7 tests nuevos (total 105).
- Sliders sin puntos de graduación; faders de banda con pulgar metálico.
- Sin cambios de DSP ni de enlace con Spotify.

## v2.3.0 — 2026-12-19 (versionCode 6; `NexusEQ-v2.3.0-lite-debug.apk` / `NexusEQ-v2.3.0-debug.apk`)

### Nuevo
- **Tono rápido:** tres controles (Graves, Medios, Agudos, ±12 dB en pasos de 0,5) para ajustar sin tocar las 10 bandas. Graves = shelf a 120 Hz, Medios = campana a 1,5 kHz, Agudos = shelf a 6 kHz. Se suman al preset y a las bandas (orden de la cadena: preset → tono → bandas, tope 20 filtros). «Guardar curva actual como preset» también incluye el tono.

## v2.2.1 — 2026-12-19 (versionCode 5; `NexusEQ-v2.2.1-lite-debug.apk` / `NexusEQ-v2.2.1-debug.apk`)

### Corregido
- **Spotify no se enganchaba.** Dos causas probables: (1) el broadcast de sesión inicia el servicio desde segundo plano y Android 12+ lo bloquea salvo que la app no tenga restricción de batería; el error se tragaba en silencio; (2) la pantalla que Spotify abre en «Ecualizador» traía la sesión de audio pero la app la ignoraba. Ahora esa pantalla **engancha la sesión directamente desde primer plano** (donde Android siempre lo permite) y el broadcast queda como camino secundario.
- **Faders de bandas movidos por accidente al hacer scroll** (dejaban, p. ej., una caída en 16 kHz). Ahora el fader solo se agarra cerca del punto blanco; el resto del área deja desplazar la pantalla.

### Nuevo
- Línea **«Último evento»** en la primera tarjeta: dice qué recibió o por qué falló el enlace (broadcast recibido/ignorado, servicio bloqueado, efecto no creado).
- Botón **«Quitar restricción de batería»**.

## v2.2.0 — 2026-12-19 (archivo vigente: `NexusEQ-v2.2.0-debug.apk`, versionCode 4)

### Variantes
- `NexusEQ-v2.2.0-debug.apk` (**full**): incluye «Ahora suena» y pide Acceso a notificaciones.
- `NexusEQ-v2.2.0-lite-debug.apk` (**lite**): idéntica pero **sin** el permiso de notificaciones (Play Protect suele bloquear instalaciones externas que lo piden). Sin control de pista de Spotify; conserva ecualizador, amplificador, presets, indicador de enlace y reproductor de archivos. Mismo paquete y firma: se puede pasar de una a otra como actualización.
- Compilar: `gradle :app:assembleFullDebug :app:assembleLiteDebug`; tests: `gradle :app:testFullDebugUnitTest`.

### Nuevo
- **Tarjeta «Ahora suena»:** muestra la canción de Spotify/Deezer/Apple Music (título, artista, barra de avance con tiempo) y permite **anterior, play/pausa, siguiente y adelantar/retroceder** desde NEXUS.EQ. Funciona con cualquier app de música con sesión de medios; si hay un archivo local sonando, manda el local.
- Requiere dar **Acceso a notificaciones** a NEXUS.EQ (botón en la tarjeta). Sin ese permiso Android no deja leer ni controlar la sesión de otra app.
- **Archivos locales:** «Abrir audios» acepta varios y arma una lista (anterior/siguiente entre ellos); la barra de avance también controla el archivo.
- **Indicador «ENLACE CON SPOTIFY»:** cuántas sesiones de audio tiene enganchadas el ecualizador (0 = en espera).

## v2.1.0 — 2026-12-19 (archivo vigente: `NexusEQ-v2.1.0-debug.apk`, versionCode 3)

### Corregido
- **Los presets no sonaban en Spotify/Deezer/Apple Music.** El modo sistema solo recibía los 10 sliders; los filtros del preset y de AutoEQ nunca llegaban a `DynamicsProcessing`. Ahora la cadena completa se evalúa con `EqMath.responseDb` y se mapea a 31 bandas (≈ 1/3 de octava).
- Mover un slider o cambiar de preset actualiza en vivo las sesiones ya enganchadas (antes solo contaba al enganchar).
- Las 10 bandas planas ya no consumen filtros: la cadena solo incluye bandas con ganancia ≠ 0 (antes un AutoEQ de 11+ filtros perdía bandas por el tope de 20).
- Ruta de archivos: el recorte duro a ±1.0 se reemplazó por un limitador de picos (techo −1 dBFS).

### Nuevo
- **30 presets** en 7 categorías: Base, Graves, Géneros, Voz, Situación, **Estudio** y **Hi-Fi / Hi-Res**.
- **Estudio:** referencia plana (corte subsónico 22 Hz), BBC Dip, objetivos tipo Harman (parlantes, over-ear, in-ear), translation tipo Auratone (400 Hz–6 kHz), aire de mastering.
- **Hi-Fi / Hi-Res:** aire 10–16 kHz, tilt cálido para escucha larga, compensación de bajo volumen tipo ISO 226.
- **Amplificador** 0 a +12 dB (pasos de 0,5): ganancia total = preamp + amp (tope +12 dB), compresor suave en modo sistema, limitador siempre activo, medidor de pico con aviso «limitador actuando».
- **Presets propios** con nombre (guardar / borrar). El id antiguo `graves` migra a `bass_boost`.
- **Hi-Res:** biquads verificados a 44,1 / 48 / 96 / 192 kHz; salida PCM float en archivos (24/32 bit sin truncar); la UI muestra frecuencia y formato en reproducción.

### Notas
- Las curvas Harman/BBC/ISO 226 son **aproximaciones paramétricas** de 1–3 filtros, no mediciones oficiales; los Harman asumen un audífono de respuesta plana.
- El código fuente de v2.0.0 no estaba en el repo: se recreó desde el APK decompilado (misma arquitectura y `applicationId cl.nexus.eq.v2`).
- La firma debug de este APK es distinta a la de v2.0.0: **desinstala la v2.0.0 antes de instalar** (no hay datos que perder).

### Auditoría de presets (generada por `PresetReportTest`, 48 kHz)
Pico = máxima respuesta antes del preamp; preamp auto = −pico (garantiza ≤ 0 dB tras compensar).

| Preset | Categoría | Filtros | Pico (dB) | Preamp auto (dB) | 50 Hz | 1 kHz | 10 kHz |
|---|---|---|---|---|---|---|---|
| `plano` | Base | 0 | +0.0 | +0.0 | +0.0 | +0.0 | +0.0 |
| `bass_boost` | Graves | 1 | +7.0 | -7.0 | +6.7 | +0.0 | +0.0 |
| `bass_extremo` | Graves | 3 | +10.2 | -10.2 | +10.2 | -0.2 | -0.0 |
| `bass_reducer` | Graves | 1 | +0.0 | +0.0 | -5.8 | -0.0 | -0.0 |
| `electronica` | Géneros | 3 | +4.4 | -4.4 | +2.9 | -0.1 | +1.6 |
| `rock` | Géneros | 4 | +3.0 | -3.0 | +2.6 | -0.1 | +1.2 |
| `metal` | Géneros | 4 | +3.0 | -3.0 | +2.5 | -0.3 | +2.5 |
| `pop` | Géneros | 3 | +1.5 | -1.5 | +0.6 | +0.1 | +0.8 |
| `hiphop` | Géneros | 4 | +5.4 | -5.4 | +4.2 | +0.1 | +0.9 |
| `jazz` | Géneros | 3 | +1.5 | -1.5 | +1.5 | +0.4 | +0.8 |
| `clasica` | Géneros | 2 | +1.5 | -1.5 | +1.0 | +0.0 | +1.1 |
| `voces` | Voz | 3 | +2.0 | -2.0 | -8.8 | +0.1 | +0.1 |
| `podcast` | Voz | 4 | +2.4 | -2.4 | -10.7 | +0.2 | -0.2 |
| `cine` | Situación | 3 | +4.0 | -4.0 | +3.4 | +0.3 | +1.7 |
| `ruta` | Situación | 4 | +5.0 | -5.0 | +4.2 | +0.4 | +2.4 |
| `nocturno` | Situación | 3 | +3.0 | -3.0 | +2.8 | -0.5 | -1.9 |
| `audifonos` | Situación | 3 | +2.5 | -2.5 | +2.3 | -0.2 | -0.8 |
| `parlante_pequeno` | Situación | 4 | +3.5 | -3.5 | -4.8 | +0.3 | +1.4 |
| `loudness` | Situación | 3 | +5.0 | -5.0 | +4.7 | -0.2 | +2.9 |
| `claridad` | Situación | 3 | +2.5 | -2.5 | -0.1 | -0.0 | +1.3 |
| `estudio_referencia` | Estudio | 1 | +0.0 | +0.0 | -0.2 | -0.0 | -0.0 |
| `bbc_dip` | Estudio | 1 | +0.0 | +0.0 | -0.0 | -0.8 | -0.2 |
| `harman_sala` | Estudio | 2 | +5.0 | -5.0 | +4.7 | -0.3 | -1.9 |
| `harman_over_ear` | Estudio | 3 | +5.0 | -5.0 | +4.7 | +0.2 | -0.9 |
| `harman_in_ear` | Estudio | 3 | +7.0 | -7.0 | +6.6 | +0.3 | -1.1 |
| `mezcla_translation` | Estudio | 2 | +0.7 | -0.7 | -36.1 | +0.5 | -10.5 |
| `master_aire` | Estudio | 3 | +2.4 | -2.4 | -0.3 | -0.1 | +0.8 |
| `hires_aire` | Hi-Fi / Hi-Res | 2 | +3.3 | -3.3 | +0.0 | +0.0 | +1.6 |
| `audiofilo_tilt` | Hi-Fi / Hi-Res | 2 | +1.5 | -1.5 | +1.3 | -0.0 | -1.3 |
| `iso226_bajo_volumen` | Hi-Fi / Hi-Res | 3 | +6.4 | -6.4 | +5.6 | -0.1 | +1.4 |

