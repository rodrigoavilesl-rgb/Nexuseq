import assert from 'node:assert/strict';
import { Sim, bot, ARMAS, ENEMIGOS, EDIFICIOS } from '../src/sim.js';
const correr = (s, seg, f) => { for (let i = 0; i < seg * 60; i++) { f?.(s); s.step(1 / 60); } };
const vacio = o => { const s = new Sim(o); s.siguienteOla(); s.cola = [{ t: 1e9, tipo: 'meteoro' }]; return s; };
const T = {
  'misil destruye un meteoro y suma puntos'() { const s = vacio(); s.nace('meteoro', { x: 0, y: 80, vx: 0, vy: 0 }); s.tocar(0, 80); s.soltar(); correr(s, 1.5); assert.equal(s.en.length, 0); assert.equal(s.pts, 50); },
  'impacto quita resistencia al edificio correcto'() { const s = vacio(); s.nace('meteoro', { x: EDIFICIOS[2].x, y: 10, vx: 0, vy: -20 }); correr(s, 1); assert.deepEqual(s.edif.map(e => e.hp), [3, 3, 2, 3, 3, 3]); },
  'escudo evita el dano'() { const s = vacio(); s.escudoT = 5; s.nace('roca', { x: 0, y: 30, vx: 0, vy: -20 }); correr(s, 2); assert.ok(s.edif.every(e => e.hp === 3)); },
  'torreta impactada se recupera'() { const s = vacio(); s.nace('cohete', { x: 44, y: 9, vx: 0, vy: -20 }); correr(s, 1); assert.ok(s.torres[1].stun > 0); correr(s, 5); assert.equal(s.torres[1].stun, 0); },
  'sin edificios termina la partida'() { const s = vacio(); s.edif.forEach(e => e.hp = 1); s.edif.forEach(e => s.golpear(e, 1)); s.step(1 / 60); assert.equal(s.estado, 'fin'); },
  'cada arma dana a un jefe'() { ARMAS.forEach((a, i) => { const s = vacio(); s.ola = 20; const e = s.nace('titan', { x: 0, y: 90, vx: 0, vy: 0, t2: 1e9, t: 9 }); s.elegir(i); s.tocar(0, 90); correr(s, 4); assert.ok(e.hp < e.max, a.id); }); },
  'pulso exige carga completa'() { const s = vacio(); s.pulso = 99; assert.equal(s.usarPulso(), false); s.pulso = 100; for (let i = 0; i < 8; i++) s.nace('dron', { x: i * 9 - 30, y: 90, vx: 0, vy: 0, tx: 0, ty: 90, v: 1, t2: 99 }); assert.equal(s.usarPulso(), true); correr(s, 2); assert.equal(s.en.length, 0); },
  'guardar y continuar conserva la partida'() { const s = vacio(); s.pts = 999; s.cred = 5000; s.comprar('blindaje'); s.edif[1].hp = 0; const r = new Sim({ guardado: JSON.parse(JSON.stringify(s.guardar())) }); assert.deepEqual(r.guardar(), s.guardar()); assert.equal(r.edif[0].max, 4); },
  'no se compra sin creditos'() { const s = new Sim(); s.cred = 10; assert.equal(s.comprar('ojiva'), false); assert.equal(s.cred, 10); assert.equal(s.comprar('reparar'), false); },
  'los 3 jefes son derrotables y la ola termina'() { for (const o of [4, 9, 14]) { const s = new Sim({ seed: 5 }); s.ola = o; s.siguienteOla(); const st = {}; s.edif.forEach(e => e.hp = e.max = 99); correr(s, 240, q => bot(q, st, 1 / 60)); assert.notEqual(s.estado, 'juego', 'ola ' + (o + 1)); } },
  'armas y enemigos nuevos aparecen hasta la ola 8'() { for (let o = 1; o <= 8; o++) assert.ok(o === 1 || ARMAS.some(a => a.ola === o) || Object.values(ENEMIGOS).some(e => e.ola === o) || o === 5, 'ola ' + o); },
};
for (const [n, f] of Object.entries(T)) { f(); console.log('ok  ' + n); }
