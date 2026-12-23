# Duelo Villa Alemana v1.0: diseño aprobado

**Objetivo:** revivir el duelo rápido estilo K-Style (muros, espada, pistolas, cancelaciones) en una arena inspirada en Villa Alemana, contra bots.

**No objetivos v1:** multijugador, control táctil (agregado en v1.1), réplica exacta de la ciudad, material de MAIET.

**Enfoques evaluados**
1. Un HTML con Three.js contra bots (**elegido**): sin servidor, permite afinar primero el movimiento.
2. Online desde el inicio: exige servidor autoritativo y compensación de lag. Queda para después.

**Arquitectura:** `actor.js`, `match.js`, `bots.js`, `nav.js`, `map.js` y `physics.js` son simulación pura a 120 Hz, sin DOM ni Three.js. Jugador y bots usan las mismas reglas: ambos solo entregan un `input`. `scene.js`, `model.js`, `audio.js` y `main.js` dibujan y leen eventos.

**Reglas clave**
- El corte se cancela desde 0,16 s con bloqueo, dash, salto o cambio de arma. Cortar libera el dash.
- Butterfly: salto, dash, corte, bloqueo. Slash shot: salto, dash, corte, escopetazo.
- El bloqueo frena balas y cortes frontales; la elevación (E) lo rompe.
- Gana el primero en llegar a 15 bajas.
