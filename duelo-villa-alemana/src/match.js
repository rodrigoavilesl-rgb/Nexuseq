// Partida: reaparición, daño, ítems, tren y victoria. Emite eventos para la capa visual.
import { World, rayBox, slide, R } from './physics.js';
import { buildMap, TRACK } from './map.js';
import { Nav } from './nav.js';
import { makeActor, life, stepActor, WEAPONS, fwd, strikeDamage } from './actor.js';
import { Bot, Dummy, LEVELS } from './bots.js';

const ROSTER = [['Don Lucho', '#b5483a'], ['La Molinera', '#3f7f86'], ['El Feriante', '#c08a2e'], ['Peñablanca', '#d6d0c2'], ['El Boletero', '#4c6a9c'], ['Huaso Veloz', '#6d8248']];
export const GOAL = 15, TRAIN = { len: 44, v: 30, every: 38, warn: 3.5 };
let shared = null;

export class Match {
  constructor({ mode = 'duelo', level = 'normal', bots = 4, rnd = Math.random, playerBot = false } = {}) {
    if (!shared) { const map = buildMap(), world = new World(map.boxes); shared = { map, world, nav: new Nav(world) }; }
    Object.assign(this, shared, { mode, rnd, time: 0, events: [], over: null, train: { t: 12, x: null, hit: new Set() } });
    this.emit = e => this.events.push(e);
    this.actors = [makeActor(0, 'Tú', '#46586a')];
    this.brains = [playerBot ? new Bot(this.actors[0], LEVELS[level], rnd) : null];
    const n = mode === 'practica' ? 3 : bots;
    for (let i = 0; i < n; i++) {
      const a = makeActor(i + 1, mode === 'practica' ? ['Blanco', 'Bloqueador', 'Tirador'][i] : ROSTER[i][0], ROSTER[i][1]);
      this.actors.push(a); this.brains.push(mode === 'practica' ? new Dummy(a, i) : new Bot(a, LEVELS[level], rnd));
    }
    this.items = this.map.items.map(it => ({ ...it, wait: 0 }));
    for (const a of this.actors) { a.dead = true; }
    for (const a of this.actors) this.spawn(a);
  }
  spawn(a) {
    let p;
    if (this.mode === 'practica') p = [[-5, 2], [-5, -2.5], [-1, -2.5], [-9.5, -4]][a.id].slice();
    else {
      let bs = -1; p = this.map.spawns[0];
      for (const s of this.map.spawns) {
        let d = 60; for (const o of this.actors) if (o !== a && !o.dead) d = Math.min(d, Math.hypot(o.pos[0] - s[0], o.pos[2] - s[1]));
        d += this.rnd() * 8; if (d > bs) { bs = d; p = s; }
      }
    }
    // Apoyar sobre la primera superficie libre
    let y = 0; while (!this.world.free(p[0], y + 0.01, p[1]) && y < 14) y += 0.25;
    Object.assign(a, life()); a.pos = [p[0], y + 0.02, p[1]]; a.prev = [...a.pos]; a.vel = [0, 0, 0]; a.yaw = Math.atan2(p[0], p[1]);
    this.brains[a.id]?.reset(); this.emit({ k: 'spawn', a });
  }
  step(dt, input) {
    if (this.over) return;
    this.time += dt;
    for (const a of this.actors) {
      a.prev[0] = a.pos[0]; a.prev[1] = a.pos[1]; a.prev[2] = a.pos[2];
      if (a.dead) { a.deadT += dt; if (a.deadT > 2.6) this.spawn(a); continue; }
      const from = this.events.length;
      stepActor(a, this.brains[a.id] ? this.brains[a.id].input(this, dt) : input, dt, this.world, this.time, this.emit);
      for (let i = from; i < this.events.length; i++) if (this.events[i].k === 'shot') this.shoot(this.events[i]);
      this.strike(a);
    }
    this.separate(); this.pickups(dt); this.runTrain(dt);
  }
  blocks(o, from) { // ¿o está bloqueando hacia el origen del ataque?
    if (!o.blocking) return false;
    const f = fwd(o.yaw), dx = from[0] - o.pos[0], dz = from[2] - o.pos[2];
    return (f[0] * dx + f[1] * dz) / (Math.hypot(dx, dz) || 1) > 0.35;
  }
  strike(a) {
    if (a.dead || !a.hits || !['slash', 'launch'].includes(a.act)) return;
    const [t0, t1] = a.act === 'launch' ? [0.08, 0.22] : [0.04, 0.16];
    if (a.actT < t0 || a.actT > t1) return;
    const f = fwd(a.yaw), eye = [a.pos[0], a.pos[1] + 1.2, a.pos[2]];
    for (const o of this.actors) {
      if (o === a || o.dead || a.hits.has(o)) continue;
      const dx = o.pos[0] - a.pos[0], dz = o.pos[2] - a.pos[2], d = Math.hypot(dx, dz), dy = o.pos[1] - a.pos[1];
      if (d > 2.7 || Math.abs(dy) > 1.9 || (d > 0.6 && (f[0] * dx + f[1] * dz) / d < 0.4)) continue;
      const mid = [o.pos[0], o.pos[1] + o.h * 0.6, o.pos[2]];
      if (!this.world.sees(eye, mid)) continue;
      a.hits.add(o); a.guard = 0;
      const launch = a.act === 'launch', u = d > 0.01 ? [dx / d, dz / d] : f;
      if (!launch && this.blocks(o, a.pos)) {
        a.act = 'clash'; a.actT = 0; a.vel[0] = -u[0] * 6; a.vel[2] = -u[1] * 6; a.dashT = 0;
        this.emit({ k: 'clash', a, o, p: mid }); return;
      }
      if (o.guard > 0) continue;
      if (launch && this.blocks(o, a.pos)) this.emit({ k: 'break', a, o });
      const last = a.combo === 3 && !a.airSlash, k = launch ? 1.5 : last ? 10 : 3.5;
      o.vel[0] = u[0] * k; o.vel[2] = u[1] * k; if (launch) o.vel[1] = 10; else if (last) o.vel[1] = 4.5;
      o.stun = launch ? 0.65 : last ? 0.45 : 0.2; o.dashT = o.rollT = 0; o.wall = null; o.act = null; o.blocking = false; o.grounded = o.grounded && !launch && !last;
      this.hurt(o, strikeDamage(a) * a.dmgMul, a, 0, mid);
    }
  }
  shoot(ev) {
    const a = ev.a, W = WEAPONS[ev.w], o = [a.pos[0], a.pos[1] + (a.h > 1.5 ? 1.5 : 0.9), a.pos[2]];
    let d = ev.aim; if (!d) { const f = fwd(a.yaw), c = Math.cos(a.pitch); d = [f[0] * c, Math.sin(a.pitch), f[1] * c]; }
    ev.o = o; ev.rays = []; const sum = new Map();
    for (let i = 0; i < W.pellets; i++) {
      const s = () => (this.rnd() + this.rnd() - 1) * W.spread, q = [d[0] + s(), d[1] + s(), d[2] + s()], l = Math.hypot(...q), dir = q.map(v => v / l);
      const w = this.world.ray(o, dir, 90); let best = w.t, who = null;
      for (const t of this.actors) {
        if (t === a || t.dead) continue;
        const r = rayBox(o, dir, [t.pos[0] - R, t.pos[1], t.pos[2] - R], [t.pos[0] + R, t.pos[1] + t.h, t.pos[2] + R], best);
        if (r) { best = r.t; who = t; }
      }
      const p = [0, 1, 2].map(k => o[k] + dir[k] * best); let what = who ? 'body' : w.n ? 'wall' : 'air';
      if (who && this.blocks(who, a.pos)) { what = 'block'; const b = sum.get(who) || { dmg: 0, blk: 0 }; b.blk++; b.p = p; sum.set(who, b); }
      else if (who) {
        const head = p[1] > who.pos[1] + 1.5 && who.h > 1.5, fall = Math.max(0.25, 1 - Math.max(0, best - W.far * 0.35) / W.far), b = sum.get(who) || { dmg: 0, blk: 0 };
        b.dmg += W.dmg * (head ? W.head : 1) * fall; b.head = b.head || (head && W.head > 1); b.p = p; sum.set(who, b);
      }
      ev.rays.push({ p, what, n: w.n });
    }
    for (const [t, b] of sum) {
      if (b.blk) this.emit({ k: 'deflect', a: t, from: a, p: b.p });
      if (b.dmg > 0 && t.guard <= 0) {
        if (ev.w === 2) { t.vel[0] += d[0] * 4; t.vel[2] += d[2] * 4; }
        this.hurt(t, b.dmg * a.dmgMul, a, ev.w, b.p, b.head);
      }
    }
  }
  hurt(o, dmg, by, w, p, head = false) {
    if (o.dead || this.over) return;
    if (by) { o.attacker = by; o.attackerT = 5; }
    const ab = Math.min(o.ap, dmg * 0.6); o.ap -= ab; o.hp -= dmg - ab;
    this.emit({ k: 'hurt', o, by, dmg, p, w, head });
    if (o.hp > 0.001) return;
    o.hp = 0; o.dead = true; o.deadT = 0; o.deaths++; o.blocking = false; o.wall = null; o.act = null;
    const killer = by || (o.attackerT > 0 ? o.attacker : null);
    if (killer && killer !== o) killer.kills++;
    this.emit({ k: 'kill', o, by: killer, w, head });
    if (this.mode === 'duelo' && killer && killer.kills >= GOAL) { this.over = killer; this.emit({ k: 'over', a: killer }); }
  }
  separate() {
    const A = this.actors;
    for (let i = 0; i < A.length; i++) for (let j = i + 1; j < A.length; j++) {
      const a = A[i], b = A[j]; if (a.dead || b.dead || Math.abs(a.pos[1] - b.pos[1]) > 1.6) continue;
      let dx = b.pos[0] - a.pos[0], dz = b.pos[2] - a.pos[2], d = Math.hypot(dx, dz); if (d >= 0.75) continue;
      if (d < 0.01) { dx = 1; dz = 0; d = 1; }
      const m = Math.min(0.03, (0.75 - Math.min(d, 0.75)) / 2 + 0.001);
      slide(a, 0, -dx / d * m, this.world); slide(a, 2, -dz / d * m, this.world); slide(b, 0, dx / d * m, this.world); slide(b, 2, dz / d * m, this.world);
    }
  }
  pickups(dt) {
    for (const it of this.items) {
      if (it.wait > 0) { it.wait -= dt; continue; }
      for (const a of this.actors) {
        if (a.dead || Math.hypot(a.pos[0] - it.pos[0], a.pos[1] - it.pos[1], a.pos[2] - it.pos[2]) > 1.3) continue;
        if (it.kind === 'hp' ? a.hp >= 100 : a.ap >= 50) continue;
        if (it.kind === 'hp') a.hp = Math.min(100, a.hp + 40); else a.ap = Math.min(50, a.ap + 35);
        it.wait = 18; this.emit({ k: 'item', a, item: it }); break;
      }
    }
  }
  runTrain(dt) {
    const T = this.train; if (this.mode === 'practica') return;
    if (T.x === null) {
      const b = T.t; T.t -= dt; if (b > TRAIN.warn && T.t <= TRAIN.warn) this.emit({ k: 'horn' });
      if (T.t <= 0) { T.x = -46 - TRAIN.len; T.hit.clear(); this.emit({ k: 'train' }); }
      return;
    }
    T.x += TRAIN.v * dt; if (T.x > 48) { T.x = null; T.t = TRAIN.every; return; }
    for (const a of this.actors) {
      if (a.dead || a.pos[1] > 3.4 || a.pos[0] + R < T.x || a.pos[0] - R > T.x + TRAIN.len || a.pos[2] + R < TRACK.z0 || a.pos[2] - R > TRACK.z1) continue;
      const s = a.pos[2] < (TRACK.z0 + TRACK.z1) / 2 ? -1 : 1;
      a.pos[2] = s < 0 ? TRACK.z0 - R - 0.02 : TRACK.z1 + R + 0.02; a.vel = [8, 6, s * 7]; a.wall = null;
      if (!T.hit.has(a)) { T.hit.add(a); a.stun = 0.5; this.hurt(a, 70, null, 'tren', [...a.pos]); }
    }
  }
}
