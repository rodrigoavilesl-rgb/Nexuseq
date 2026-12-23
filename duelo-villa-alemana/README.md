# Duelo Villa Alemana v1.0

Juego de acción en tercera persona contra bots, con movimiento de estilo K-Style. Archivo vigente: `duelo-villa-alemana.html`. Se abre con doble clic en Chrome o Edge de PC y funciona sin internet.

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

## Desarrollo
1. `npm install`
2. `npm test`: reglas, mapa y partidas completas entre bots.
3. `npm run build`: genera el HTML.
4. `node test/navegador.mjs controles`, `combate` y `vistas`: prueba en navegador (requiere Playwright).

Los valores de movimiento están en `K`, en `src/actor.js`; la dificultad, en `LEVELS`, en `src/bots.js`; la arena, en `src/map.js`.
