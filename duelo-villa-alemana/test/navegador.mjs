// Prueba en navegador real: node test/navegador.mjs <controles|combate|vistas> [carpeta de capturas]. Las tres partes son independientes.
import { createRequire } from 'node:module'; import { pathToFileURL } from 'node:url'; import assert from 'node:assert/strict';
const { chromium } = createRequire(import.meta.url)('playwright'), part = process.argv[2], out = process.argv[3];
assert.ok(['controles', 'combate', 'vistas'].includes(part), 'indica controles, combate o vistas'); const t0 = Date.now();
const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] }), p = await b.newPage({ viewport: part === 'vistas' ? { width: 1280, height: 720 } : { width: 640, height: 480 } });
const errs = []; p.on('pageerror', e => errs.push(e.message)); p.on('console', m => m.type() === 'error' && errs.push(m.text()));
const shot = n => out && p.screenshot({ path: `${out}/${n}.png` }), J = f => p.evaluate(f), wait = s => p.waitForTimeout(s);
// Tiempo simulado: el render por software va más lento que el reloj
const sim = async s => { const t = await J(() => __duelo.match.time); await p.waitForFunction(u => __duelo.match.time >= u, t + s, { timeout: 40000 }); };
if (part !== 'vistas') await p.addInitScript(() => localStorage.setItem('duelo-villa-alemana', '{"sombras":false}'));
await p.goto(pathToFileURL('duelo-villa-alemana.html').href); await p.waitForFunction(() => window.__duelo); await wait(1500); await shot('1-menu');
if (part !== 'vistas') {
await p.click('#train-btn'); await p.waitForFunction(() => __duelo.state === 'play'); await sim(1.7); assert.ok(Math.abs(await J(() => __duelo.look.pitch)) < 0.2, 'la cámara parte horizontal'); await shot('2-practica');
if (part === 'controles') {
const p0 = await J(() => [...__duelo.match.actors[0].pos]); await p.keyboard.down('KeyD'); await sim(0.7); await p.keyboard.up('KeyD'); const p1 = await J(() => [...__duelo.match.actors[0].pos]); assert.ok(Math.hypot(p1[0] - p0[0], p1[2] - p0[2]) > 1, 'WASD mueve');
await p.keyboard.press('Digit3'); await sim(0.5); const am = await J(() => __duelo.match.actors[0].ammo[2]); await p.mouse.down(); await sim(0.2); await p.mouse.up(); assert.ok(await J(() => __duelo.match.actors[0].ammo[2]) < am, 'dispara');
} else {
await p.keyboard.press('Digit1'); await sim(0.3); await J(() => { const a = __duelo.match.actors[0]; a.pos = [0, 0, 0]; __duelo.look.yaw = Math.atan2(-(4), 0); __duelo.match.actors[1].pos = [2.2, 0, 0]; });
await p.mouse.down(); await sim(0.1); await shot('3-corte'); await p.mouse.up(); await sim(0.3); assert.ok(await J(() => __duelo.match.actors[1].hp < 100), 'corte daña');
}
await p.keyboard.press('Escape'); await J(() => document.exitPointerLock()); await wait(500); assert.equal(await J(() => __duelo.state), 'pause'); await shot('4-pausa'); await p.click('#quit'); await wait(500);
}
await p.click('#play'); await p.waitForFunction(() => __duelo.state === 'play'); await wait(1500);
if (part === 'vistas') {
const view = async (n, pos, yaw, pitch = 0) => { await J(`(()=>{const a=__duelo.match.actors[0];a.pos=${JSON.stringify(pos)};a.vel=[0,0,0];a.hp=100;__duelo.look.yaw=${yaw};__duelo.look.pitch=${pitch}})()`); await wait(700); await shot(n); };
await view('5-teatro', [1, 0, 4], 0.1, 0.12); await view('6-estacion', [-16, 1, 25], -1.3); await view('7-plaza', [25.5, 0, -9], -0.9, 0.1); await view('8-techo', [-18, 8.1, -11], 2.7, -0.2);
await J(() => { const a = __duelo.match.actors[0]; a.pos = [-26.55, 1.5, -10]; a.vel = [0, 3, -9]; a.grounded = false; a.air = 1; __duelo.look.yaw = 0; __duelo.look.pitch = 0; __duelo.held.KeyW = __duelo.held.KeyA = true; }); await p.waitForFunction(() => __duelo.match.actors[0].wall, null, { timeout: 4000 }); await shot('9-muro'); await J(() => { __duelo.held.KeyW = __duelo.held.KeyA = false; });
console.log(await J(() => ({ calls: __duelo.renderer.info.render.calls, tris: __duelo.renderer.info.render.triangles })));
}
if (part === 'combate') {
await J(() => { __duelo.match.actors[0].kills = 14; __duelo.match.hurt(__duelo.match.actors[1], 999, __duelo.match.actors[0], 1, [0, 1, 0]); }); await wait(700); assert.equal(await J(() => __duelo.state), 'end'); await shot('10-fin'); await p.click('#again'); await wait(600); assert.equal(await J(() => __duelo.match.actors[0].kills), 0);
}
assert.deepEqual(errs, []); console.log('Navegador OK', part, (Date.now() - t0) / 1000, 's'); await b.close();
