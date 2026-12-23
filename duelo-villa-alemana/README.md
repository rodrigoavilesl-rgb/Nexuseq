# Duelo Villa Alemana v1.1

Juego de acción en tercera persona contra bots, con movimiento de estilo K-Style. Archivo vigente: `duelo-villa-alemana.html`. Funciona sin internet, en PC (Chrome o Edge) y en celular.

**v1.1:** controles táctiles, ayuda de puntería táctil, HUD para pantallas chicas y resolución adaptable en celular. Las reglas del combate no cambian.

## Controles
| Tecla | Acción |
|---|---|
| WASD | Moverse |
| Doble toque o Shift | Dash (voltereta con arma de fuego en el suelo) |
| Espacio | Saltar; manteniendo la dirección contra un muro, corre por él o lo trepa |
| Clic izquierdo / derecho | Cortar o disparar / bloquear o acercar |
| E | Elevación, rompe bloqueos |
| 1, 2, 3, Q, rueda | Cambiar arma |
| R, Tab, Esc | Recargar, tabla, pausa |

**Butterfly:** salto, dash, corte, bloqueo. **Slash shot:** salto, dash, corte, escopeta y disparo.

## Controles táctiles
Joystick a la izquierda. A la derecha se arrastra para mirar, incluso sobre los botones Atacar, Saltar, Dash, Bloquear (Mira) y Elevar (Recargar). El código está en `src/touch.js`.

## Desarrollo
1. `npm install`
2. `npm test`: reglas, mapa y partidas completas entre bots.
3. `npm run build`: genera el HTML.
4. `node test/navegador.mjs controles`, `combate`, `vistas` y `tactil`: prueba en navegador (requiere Playwright).

Los valores de movimiento están en `K`, en `src/actor.js`; la dificultad, en `LEVELS`, en `src/bots.js`; la arena, en `src/map.js`.
