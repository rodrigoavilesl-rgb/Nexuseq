import test from 'node:test';
import assert from 'node:assert/strict';
import { World } from '../src/physics.js';
import { makeActor, stepActor, noInput, K } from '../src/actor.js';
import { Match, GOAL } from '../src/match.js';
import { buildMap } from '../src/map.js';

const dt = 1 / 120;
const box = (x0, y0, z0, x1, y1, z1) => ({ min: [x0, y0, z0], max: [x1, y1, z1] });
function rig(boxes = [], pos = [0, 0, 0]) {
  const a = makeActor(0, 'T', '#000'), w = new World(boxes), ev = []; a.pos = [...pos]; let now = 0;
  const run = (s, inp = {}) => { const n = Math.round(s / dt); for (let i = 0; i < n; i++) { now += dt; const e = { ...noInput(), yaw: 0, ...inp }; if (i) e.jump = e.slash = e.launch = false, e.dash = null; stepActor(a, e, dt, w, now, x => ev.push(x)); } };
  run(0.05); return { a, run, ev };
}
const seeded = s => () => (s = (s * 1664525 + 1013904223) >>> 0) / 2 ** 32;

test('corre hacia adelante (-z) a velocidad tope', () => { const { a, run } = rig(); run(1, { f: 1 }); assert.ok(Math.abs(a.vel[2] + K.run) < 0.01); assert.ok(Math.abs(a.pos[0]) < 1e-6); });
test('altura de salto = v²/2g', () => { const { a, run } = rig(); run(dt, { jump: true }); let m = 0; for (let i = 0; i < 100; i++) { run(dt); m = Math.max(m, a.pos[1]); } assert.ok(Math.abs(m - K.jump ** 2 / 2 / K.grav) < 0.06, m); });
test('no atraviesa muros ni con dash', () => { const { a, run } = rig([box(-5, 0, -3, 5, 6, -2.5)]); run(0.5, { f: 1, dash: { f: 1, r: 0 } }); assert.ok(a.pos[2] > -2.5); });
test('sube escalones sin saltar', () => { const s = []; for (let i = 0; i < 6; i++) s.push(box(-1, 0, -2 - i * .55 - .55, 1, .4 * (i + 1), -2 - i * .55)); const { a, run } = rig(s); run(0.68, { f: 1 }); assert.ok(a.pos[1] > 2, a.pos); });
test('corre por el muro lateral y salta desde él', () => {
  const { a, run, ev } = rig([box(1, 0, -60, 2, 10, 5)], [0.5, 0, 0]);
  run(0.3, { f: 1 }); run(0.15, { f: 1, r: 0.3, jump: true }); run(0.6, { f: 1, r: 0.3 });
  assert.ok(a.wall && !a.wall.climb); assert.ok(a.pos[1] > 1); assert.ok(a.vel[2] < -8);
  run(0.05, { f: 1, r: 0.3, jump: true }); assert.ok(a.vel[0] < -4); assert.ok(ev.some(e => e.k === 'walljump'));
});
test('trepa un muro de 4,6 m de frente', () => { const { a, run } = rig([box(-5, 0, -8, 5, 4.6, -1)]); run(0.1, { f: 1 }); run(1.6, { f: 1, jump: true }); assert.ok(a.pos[1] >= 4.6 && a.grounded, a.pos); });
test('butterfly: salto, dash, corte, bloqueo', () => { const { a, run, ev } = rig(); run(0.1, { jump: true }); run(0.1, { dash: { f: 1, r: 0 } }); run(0.18, { slash: true }); run(0.05, { block: true }); assert.ok(a.blocking); assert.deepEqual(ev.filter(e => e.k === 'style').map(e => e.style), ['BUTTERFLY']); });
test('slash shot: el cambio de arma cancela el corte', () => { const { run, ev } = rig(); run(0.1, { jump: true }); run(0.1, { dash: { f: 1, r: 0 } }); run(0.18, { slash: true }); run(0.12, { weapon: 2, fire: true }); assert.deepEqual(ev.filter(e => e.k === 'style').map(e => e.style), ['SLASH SHOT']); });
test('con arma de fuego en el suelo el dash es voltereta', () => { const { a, run } = rig(); run(0.2, { weapon: 1 }); run(0.05, { dash: { f: 0, r: 1 } }); assert.ok(a.rollT > 0 && a.h < 1.2); });

function pair() { const m = new Match({ mode: 'practica', rnd: seeded(1) }); m.brains = [null, null, null, null]; const [a, b] = m.actors; m.actors.length = 2; a.pos = [0, 0, 0]; b.pos = [0, 0, -2]; a.yaw = 0; b.yaw = Math.PI; a.guard = b.guard = 0; return { m, a, b, go(s, ia = {}, ib = {}) { m.brains[1] = { reset() {}, input: () => ({ ...noInput(), yaw: b.yaw, ...ib }) }; for (let i = 0; i < Math.round(s / dt); i++) { const e = { ...noInput(), yaw: 0, ...ia }; if (i) e.slash = e.launch = false; m.step(dt, e); } } }; }
test('corte: daño exacto repartido 60% armadura', () => { const { b, go } = pair(); go(0.05); go(0.2, { slash: true }); assert.ok(Math.abs(b.ap - (50 - 10.8)) < 1e-9); assert.ok(Math.abs(b.hp - (100 - 7.2)) < 1e-9); });
test('bloqueo frena corte y aturde al atacante', () => { const { a, b, go } = pair(); go(0.1, {}, { block: true }); go(0.2, { slash: true }, { block: true }); assert.equal(b.hp, 100); assert.equal(a.act, 'clash'); });
test('elevación rompe el bloqueo', () => { const { b, go } = pair(); go(0.1, {}, { block: true }); go(0.2, { launch: true }, { block: true }); assert.ok(b.hp < 100 && b.pos[1] > 0.3); });
test('bloqueo desvía balas de frente, no por la espalda', () => { const { b, go } = pair(); go(0.3, { weapon: 1 }, { block: true }); go(0.3, { fire: true }, { block: true }); assert.equal(b.hp, 100); b.yaw = 0; go(0.3, { fire: true }, { block: true }); assert.ok(b.hp < 100); });

test('puntos de aparición e ítems no quedan dentro de sólidos', () => {
  const M = buildMap(), w = new World(M.boxes);
  for (const [x, z] of M.spawns) { let y = 0; while (!w.free(x, y + .01, z) && y < 14) y += .25; assert.ok(y < 8, `${x},${z}`); }
  for (const it of M.items) assert.ok(w.free(it.pos[0], it.pos[1] + .01, it.pos[2]), JSON.stringify(it));
});
test('todas las superficies grandes son alcanzables desde la avenida', () => {
  const m = new Match({ rnd: seeded(1) }), n = m.nav, s = n.near([0, 0, 0]), seen = new Set([s.id]), q = [s.id];
  while (q.length) for (const [e] of n.nodes[q.pop()].e) if (!seen.has(e)) { seen.add(e); q.push(e); }
  const lost = n.nodes.filter(x => !seen.has(x.id)), by = {}; for (const x of lost) by[x.y] = (by[x.y] || 0) + 1;
  console.log('nodos', n.nodes.length, 'sin ruta por altura', by);
  assert.ok(lost.length < n.nodes.length * 0.2);
});
for (const level of ['facil', 'normal', 'dificil']) test(`partida completa solo bots: ${level}`, () => {
  const m = new Match({ level, bots: 6, rnd: seeded(7), playerBot: true }), c = {}, idle = new Map(); const t0 = performance.now(); let worst = 0;
  while (!m.over && m.time < 900) {
    m.step(dt, null);
    for (const e of m.events) c[e.k] = (c[e.k] || 0) + 1; m.events.length = 0;
    for (const a of m.actors) {
      assert.ok(a.pos.every(Number.isFinite)); if (a.dead) { idle.delete(a); continue; }
      assert.ok(a.pos[0] > -42 && a.pos[0] < 42 && a.pos[2] > -30 && a.pos[2] < 36.1 && a.pos[1] >= 0, `${a.name} ${a.pos}`);
      const r = idle.get(a); if (!r || Math.hypot(a.pos[0] - r.p[0], a.pos[1] - r.p[1], a.pos[2] - r.p[2]) > 1.5) idle.set(a, { p: [...a.pos], t: m.time }); else worst = Math.max(worst, m.time - r.t);
    }
  }
  const ks = m.actors.reduce((s, a) => s + a.kills, 0), ds = m.actors.reduce((s, a) => s + a.deaths, 0);
  console.log(level, 'dur', m.time.toFixed(0), 's; cpu', ((performance.now() - t0) / m.time).toFixed(1), 'ms/s; quieto máx', worst.toFixed(1), JSON.stringify(c));
  assert.ok(m.over && m.over.kills === GOAL); assert.ok(ks <= ds); assert.equal(c.kill, ds); assert.ok(worst < 12);
});
