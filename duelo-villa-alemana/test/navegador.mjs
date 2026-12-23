// Prueba en navegador real: node test/navegador.mjs <controles|combate|vistas|tactil> [carpeta de capturas]. Las partes son independientes.
import { createRequire } from 'node:module'; import { pathToFileURL } from 'node:url'; import assert from 'node:assert/strict';
const { chromium } = createRequire(import.meta.url)('playwright'), part = process.argv[2], out = process.argv[3];
assert.ok(['controles', 'combate', 'vistas', 'tactil'].includes(part), 'indica controles, combate, vistas o tactil'); const t0 = Date.now();
const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] }), p = await b.newPage({ hasTouch: part === 'tactil', isMobile: part === 'tactil', viewport: part === 'tactil' ? { width: 780, height: 360 } : part === 'vistas' ? { width: 1280, height: 720 } : { width: 640, height: 480 } });
const errs = []; p.on('pageerror', e => errs.push(e.message)); p.on('console', m => m.type() === 'error' && errs.push(m.text()));
const shot = n => out && p.screenshot({ path: `${out}/${n}.png` }), J = f => p.evaluate(f), wait = s => p.waitForTimeout(s);
// Tiempo simulado: el render por software va más lento que el reloj
const sim = async s => { const t = await J(() => __duelo.match.time); await p.waitForFunction(u => __duelo.match.time >= u, t + s, { timeout: 40000 }); };
if (part !== 'vistas') await p.addInitScript(() => localStorage.setItem('duelo-villa-alemana', '{"sombras":false}'));
await p.goto(pathToFileURL('duelo-villa-alemana.html').href); await p.waitForFunction(() => window.__duelo); await wait(1500); await shot('1-menu');
if (part === 'controles' || part === 'combate') {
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
if (part !== 'tactil') { await p.click('#play'); await p.waitForFunction(() => __duelo.state === 'play'); await wait(1500); }
if (part === 'vistas') {
const view = async (n, pos, yaw, pitch = 0) => { await J(`(()=>{const a=__duelo.match.actors[0];a.pos=${JSON.stringify(pos)};a.vel=[0,0,0];a.hp=100;__duelo.look.yaw=${yaw};__duelo.look.pitch=${pitch}})()`); await wait(700); await shot(n); };
await view('5-teatro', [1, 0, 4], 0.1, 0.12); await view('6-estacion', [-16, 1, 25], -1.3); await view('7-plaza', [25.5, 0, -9], -0.9, 0.1); await view('8-techo', [-18, 8.1, -11], 2.7, -0.2);
await J(() => { const a = __duelo.match.actors[0]; a.pos = [-26.55, 1.5, -10]; a.vel = [0, 3, -9]; a.grounded = false; a.air = 1; __duelo.look.yaw = 0; __duelo.look.pitch = 0; __duelo.held.KeyW = __duelo.held.KeyA = true; }); await p.waitForFunction(() => __duelo.match.actors[0].wall, null, { timeout: 4000 }); await shot('9-muro'); await J(() => { __duelo.held.KeyW = __duelo.held.KeyA = false; });
console.log(await J(() => ({ calls: __duelo.renderer.info.render.calls, tris: __duelo.renderer.info.render.triangles })));
}
if (part === 'combate') {
await J(() => { __duelo.match.actors[0].kills = 14; __duelo.match.hurt(__duelo.match.actors[1], 999, __duelo.match.actors[0], 1, [0, 1, 0]); }); await wait(700); assert.equal(await J(() => __duelo.state), 'end'); await shot('10-fin'); await p.click('#again'); await wait(600); assert.equal(await J(() => __duelo.match.actors[0].kills), 0);
}
if (part === 'tactil') {
  const cdp = await p.context().newCDPSession(p), pts = new Map(), send = type => cdp.send('Input.dispatchTouchEvent', { type, touchPoints: [...pts].map(([id, [x, y]]) => ({ id, x, y })) });
  const mid = s => p.locator(s).boundingBox().then(b => [b.x + b.width / 2, b.y + b.height / 2]), me = f => p.evaluate(`(a=>${f})(__duelo.match.actors[0])`);
  const down = async (id, q) => { pts.set(id, q); await send('touchStart'); }, drag = async (id, q) => { pts.set(id, q); await send('touchMove'); }, up = async id => { pts.delete(id); await send('touchEnd'); };
  await shot('t1-menu'); await p.tap('#train-btn'); await p.waitForFunction(() => __duelo.state === 'play'); await sim(1.7);
  // Joystick y mirar al mismo tiempo
  const z0 = await me('a.pos[2]'), y0 = await J(() => __duelo.look.yaw); await down(1, [120, 260]); await drag(1, [120, 215]); await down(2, [480, 150]); await drag(2, [440, 150]); await sim(0.4); await shot('t2-juego');
  assert.ok(await me('a.pos[2]') < z0 - 0.8, 'joystick avanza'); assert.ok(await J(() => __duelo.look.yaw) > y0 + 0.1, 'arrastrar mira'); await up(2);
  await down(3, await mid('[data-b=dash]')); await p.waitForFunction(() => __duelo.match.actors[0].dashCd > 0, null, { timeout: 8000 }); await up(3); await up(1); await sim(0.1); assert.ok(await me('Math.hypot(a.vel[0],a.vel[2])') < 14);
  await down(4, await mid('[data-b=block]')); await sim(0.2); assert.ok(await me('a.blocking'), 'bloquea'); await up(4); await sim(0.1); assert.ok(!await me('a.blocking'), 'suelta el bloqueo');
  await down(5, await mid('[data-b="1"]')); await up(5); await sim(0.3); assert.equal(await me('a.weapon'), 1); await down(6, await mid('[data-b=atk]')); await sim(0.4); await up(6); assert.ok(await me('a.ammo[1]') < 30, 'dispara'); assert.equal(await p.textContent('#talt'), 'Recargar');
  // Ayuda de puntería: con la katana gira hacia el rival cercano y el corte acierta
  await down(7, await mid('[data-b="0"]')); await up(7); await sim(0.4); await J(() => { const [a, o] = __duelo.match.actors; a.pos = [0, 0, 0]; a.vel = [0, 0, 0]; o.pos = [1, 0, -1.8]; o.hp = 100; o.guard = 0; __duelo.look.yaw = 0; __duelo.look.pitch = 0; });
  await down(8, await mid('[data-b=atk]')); await sim(0.3); await up(8); assert.ok(await J(() => __duelo.match.actors[1].hp < 100), 'corte táctil daña'); assert.ok(await J(() => __duelo.look.yaw) < -0.1, 'la ayuda gira la mira');
  // Ningún botón se tapa con otro ni queda fuera de pantalla
  const layout = async n => { const bs = await p.$$eval('#touch [data-b]', e => e.map(x => { const r = x.getBoundingClientRect(); return [x.dataset.b, r.left, r.top, r.right, r.bottom, x.classList.contains('top') || x.classList.contains('tarm')]; })), vw = await J(() => [innerWidth, innerHeight]);
    for (const a of bs) { assert.ok(a[1] >= 0 && a[2] >= 0 && a[3] <= vw[0] && a[4] <= vw[1], `${n}: ${a[0]} fuera`); for (const c of bs) if (a[0] < c[0]) { const rect = a[1] < c[3] && c[1] < a[3] && a[2] < c[4] && c[2] < a[4], round = !a[5] && !c[5] && Math.hypot((a[1] + a[3] - c[1] - c[3]) / 2, (a[2] + a[4] - c[2] - c[4]) / 2) >= (a[3] - a[1] + c[3] - c[1]) / 2; assert.ok(!rect || round, `${n}: ${a[0]} choca con ${c[0]}`); } } };
  await layout('horizontal'); await J(() => document.fullscreenElement && document.exitFullscreen()); await wait(500); await p.setViewportSize({ width: 640, height: 340 }); await layout('horizontal chico'); await p.setViewportSize({ width: 375, height: 667 }); await wait(500); await layout('vertical'); await shot('t3-vertical');
  await p.tap('[data-b=pause]'); assert.equal(await J(() => __duelo.state), 'pause'); await p.tap('#resume'); assert.equal(await J(() => __duelo.state), 'play');
}
assert.deepEqual(errs, []); console.log('Navegador OK', part, (Date.now() - t0) / 1000, 's'); await b.close();
