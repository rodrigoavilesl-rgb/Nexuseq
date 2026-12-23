// Reglas de movimiento y combate de un combatiente. Jugador y bots comparten este código.
import { move, wall } from './physics.js';

export const K = {
  run: 7.6, jump: 8.6, grav: 22, dashV: 16, dashT: 0.2, dashCd: 0.55, rollV: 11.5, rollT: 0.42,
  wallV: 9.2, wallT: 1.4, climbV: 7.2, climbT: 0.58,
};
export const WEAPONS = [
  { id: 'katana', name: 'KATANA' },
  { id: 'pistolas', name: 'DOS PISTOLAS', cd: 0.11, dmg: 9, pellets: 1, spread: 0.012, mag: 30, reload: 1.3, far: 45, head: 1.5 },
  { id: 'escopeta', name: 'ESCOPETA', cd: 0.95, dmg: 7, pellets: 10, spread: 0.06, mag: 6, reload: 1.7, far: 16, head: 1 },
];
const COMBO = [18, 18, 22, 30];
export const noInput = () => ({ f: 0, r: 0, yaw: null, pitch: 0, jump: false, dash: null, slash: false, launch: false, block: false, fire: false, reload: false, weapon: null, aim: null });
export const fwd = yaw => [-Math.sin(yaw), -Math.cos(yaw)];
export const local = (yaw, f, r) => {
  const s = Math.sin(yaw), c = Math.cos(yaw), x = -s * f + c * r, z = -c * f - s * r, l = Math.hypot(x, z);
  return l > 1e-6 ? [x / l, z / l] : [0, 0];
};

export function makeActor(id, name, look) {
  return { id, name, look, pos: [0, 0, 0], prev: [0, 0, 0], vel: [0, 0, 0], yaw: 0, pitch: 0, h: 1.8, kills: 0, deaths: 0, dmgMul: 1, styles: 0, ...life() };
}
export const life = () => ({
  hp: 100, ap: 50, dead: false, grounded: false, air: 0, stun: 0, guard: 1.5, deadT: 0,
  weapon: 0, last: 1, want: null, switchT: 0, ammo: WEAPONS.map(w => w.mag || 0), cd: [0, 0, 0], reloadT: 0,
  jumpBuf: 0, dashT: 0, dashDir: [0, 0], dashCd: 0, airDash: 1, rollT: 0,
  wall: null, climbs: 1, lastWall: null, wallLock: 0,
  act: null, actT: 0, combo: 0, comboT: 0, slashBuf: 0, launchBuf: 0, hits: null, blocking: false, blockAge: 0,
  seq: [], attacker: null, attackerT: 0,
});

const cancelable = a => !a.act || a.act === 'clash' ? a.act !== 'clash' : a.actT >= (a.act === 'launch' ? 0.22 : 0.16);

function mark(a, k, now, emit) {
  a.seq.push({ k, t: now }); if (a.seq.length > 6) a.seq.shift();
  const s = a.seq.slice(-4); if (s.length < 4 || now - s[0].t > 1.4) return;
  const is = (...ks) => ks.every((x, i) => s[i].k === x);
  const style = is('jump', 'dash', 'slash', 'block') ? 'BUTTERFLY' : is('jump', 'dash', 'slash', 'shot') ? 'SLASH SHOT' : null;
  if (style) { a.styles++; a.dashCd = 0; emit({ k: 'style', a, style }); }
}

export function stepActor(a, inp, dt, world, now, emit) {
  if (a.stun > 0) inp = { ...noInput(), yaw: inp.yaw, pitch: inp.pitch };
  for (const t of ['stun', 'guard', 'switchT', 'jumpBuf', 'dashCd', 'comboT', 'slashBuf', 'launchBuf', 'wallLock', 'attackerT']) a[t] = Math.max(0, a[t] - dt);
  for (let i = 0; i < 3; i++) a.cd[i] = Math.max(0, a.cd[i] - dt);
  if (inp.yaw !== null) a.yaw = inp.yaw;
  a.pitch = inp.pitch;
  const wish = local(a.yaw, inp.f, inp.r), moving = !!(inp.f || inp.r);
  const v = a.vel;

  // --- Arma: el cambio espera el punto de cancelación y luego corta la recuperación ---
  if (inp.weapon !== null && inp.weapon !== a.weapon) a.want = inp.weapon;
  if (a.want !== null && cancelable(a)) {
    if (a.want !== a.weapon) { a.last = a.weapon; a.weapon = a.want; a.switchT = 0.08; a.reloadT = 0; a.act = null; emit({ k: 'switch', a }); }
    a.want = null;
  }
  const W = WEAPONS[a.weapon], sword = a.weapon === 0;

  // --- Espada ---
  if (inp.slash && sword) a.slashBuf = 0.16;
  if (inp.launch && sword) a.launchBuf = 0.16;
  if (a.act) {
    a.actT += dt;
    const end = { slash: 0.44, launch: 0.6, clash: 0.45 }[a.act];
    if (a.actT >= end) a.act = null;
  }
  const canStrike = sword && a.stun <= 0 && a.switchT <= 0 && a.rollT <= 0 && (!a.act || (a.act === 'slash' && a.actT >= 0.26));
  if (canStrike && a.launchBuf > 0) {
    a.act = 'launch'; a.actT = 0; a.hits = new Set(); a.launchBuf = 0; a.blocking = false; emit({ k: 'slash', a, launch: true });
  } else if (canStrike && a.slashBuf > 0) {
    a.combo = a.comboT > 0 ? (a.combo + 1) % 4 : 0;
    a.act = 'slash'; a.actT = 0; a.comboT = 0.75; a.hits = new Set(); a.slashBuf = 0; a.blocking = false;
    a.airSlash = !a.grounded; a.dashCd = Math.min(a.dashCd, 0.1);
    if (a.grounded && a.dashT <= 0) { const f = fwd(a.yaw); v[0] += f[0] * 4; v[2] += f[1] * 4; }
    mark(a, 'slash', now, emit); emit({ k: 'slash', a });
  }
  const block = inp.block && sword && a.stun <= 0 && a.rollT <= 0 && cancelable(a) && a.switchT <= 0;
  if (block && !a.blocking) { a.act = null; a.blockAge = 0; mark(a, 'block', now, emit); emit({ k: 'guard', a }); }
  a.blocking = block; if (block) a.blockAge += dt;

  // --- Salto, dash y voltereta ---
  if (inp.jump) a.jumpBuf = 0.13;
  a.air = a.grounded ? 0 : a.air + dt;
  if (a.grounded) { a.airDash = 1; a.climbs = 1; a.lastWall = null; }
  const free = a.stun <= 0 && cancelable(a);
  if (a.jumpBuf > 0 && free) {
    if (a.wall) {
      const n = a.wall.n, t = a.wall.climb ? [0, 0] : a.wall.dir;
      v[0] = n[0] * 6.5 + t[0] * 7; v[2] = n[1] * 6.5 + t[1] * 7; v[1] = K.jump;
      a.lastWall = n; a.wallLock = 0.3; a.wall = null; a.airDash = 1; a.jumpBuf = 0; a.act = null; a.air = 1;
      mark(a, 'jump', now, emit); emit({ k: 'walljump', a });
    } else if (a.air < 0.1 && a.rollT <= 0) {
      v[1] = K.jump; a.grounded = false; a.air = 1; a.jumpBuf = 0; a.act = null;
      mark(a, 'jump', now, emit); emit({ k: 'jump', a });
    }
  }
  if (inp.dash && free && a.dashCd <= 0 && a.rollT <= 0 && (a.grounded || a.airDash > 0)) {
    a.dashDir = local(a.yaw, inp.dash.f, inp.dash.r); a.wall = null; a.act = null;
    a.dashKind = [inp.dash.f, inp.dash.r];
    if (!sword && a.grounded) { a.rollT = K.rollT; a.dashCd = 0.75; emit({ k: 'roll', a }); }
    else {
      if (!a.grounded) a.airDash--;
      a.dashT = K.dashT; a.dashCd = K.dashCd; v[1] = a.grounded ? 0 : Math.max(v[1], 1.5);
      mark(a, 'dash', now, emit); emit({ k: 'dash', a });
    }
  }
  a.h = a.rollT > 0 ? 1.1 : 1.8;

  // --- Muros ---
  if (a.wall) {
    const c = wall(a, [-a.wall.n[0], -a.wall.n[1]], world);
    a.wall.t += dt;
    if (!c || !(inp.f || inp.r) || a.stun > 0 || a.blocking || a.grounded || a.wall.t > (a.wall.climb ? K.climbT : K.wallT)) {
      a.lastWall = a.wall.n; a.wallLock = 0.25; if (a.wall.climb) v[1] = c ? Math.min(v[1], 5) : 7.8; a.wall = null; // sin muro delante = llegó al borde: impulso para subir
    }
  } else if (!a.grounded && a.air > 0.06 && moving && inp.f >= 0 && a.dashT <= 0 && a.wallLock <= 0 && a.stun <= 0 && !a.blocking && v[1] > -9) {
    const c = wall(a, wish, world);
    if (c) {
      const same = a.lastWall && a.lastWall[0] === c.n[0] && a.lastWall[1] === c.n[1];
      if (c.into > 0.8 && a.climbs > 0) { a.climbs--; a.wall = { n: c.n, t: 0, climb: true }; emit({ k: 'wall', a }); }
      else if (c.into <= 0.8 && c.into > 0.05 && !same) {
        const tx = -c.n[1], tz = c.n[0], s = Math.sign(wish[0] * tx + wish[1] * tz) || 1;
        a.wall = { n: c.n, t: 0, climb: false, dir: [tx * s, tz * s] }; v[1] = Math.max(v[1] * 0.5, 3.2); a.airDash = 1; emit({ k: 'wall', a });
      }
    }
  }

  // --- Velocidad ---
  let g = K.grav;
  if (a.rollT > 0) { a.rollT -= dt; v[0] = a.dashDir[0] * K.rollV; v[2] = a.dashDir[1] * K.rollV; }
  else if (a.dashT > 0) {
    a.dashT -= dt; v[0] = a.dashDir[0] * K.dashV; v[2] = a.dashDir[1] * K.dashV; g = 7;
    if (a.dashT <= 0) { v[0] *= 0.6; v[2] *= 0.6; }
  } else if (a.wall) {
    const { n, dir, climb } = a.wall;
    if (climb) { v[0] = -n[0]; v[2] = -n[1]; v[1] = K.climbV; g = 0; }
    else { v[0] = dir[0] * K.wallV - n[0]; v[2] = dir[1] * K.wallV - n[1]; g = 4.6; }
  } else {
    const max = K.run * (a.blocking && a.grounded ? 0.45 : 1) * (a.act === 'slash' && a.grounded ? 0.5 : 1);
    const acc = (a.grounded ? 75 : 24) * dt;
    if (moving || a.grounded) {
      const tx = wish[0] * max, tz = wish[1] * max, dx = tx - v[0], dz = tz - v[2], l = Math.hypot(dx, dz);
      const k = a.stun > 0 ? 0.25 : 1;
      if (l > 0) { const m = Math.min(1, acc * k / l); v[0] += dx * m; v[2] += dz * m; }
    }
  }
  v[1] = Math.max(-30, v[1] - g * dt);
  const fell = v[1], was = a.grounded;
  move(a, dt, world);
  if (a.grounded && !was && fell < -5) emit({ k: 'land', a });

  // --- Armas de fuego ---
  if (!sword) {
    if (a.reloadT > 0) { a.reloadT -= dt; if (a.reloadT <= 0) { a.ammo[a.weapon] = W.mag; emit({ k: 'reloaded', a }); } }
    else if ((inp.reload && a.ammo[a.weapon] < W.mag) || a.ammo[a.weapon] <= 0) { a.reloadT = W.reload; emit({ k: 'reload', a }); }
    else if (inp.fire && a.cd[a.weapon] <= 0 && a.switchT <= 0 && a.stun <= 0 && a.rollT <= 0) {
      a.cd[a.weapon] = W.cd; a.ammo[a.weapon]--; a.guard = 0; a.hand = !a.hand;
      if (a.weapon === 2) mark(a, 'shot', now, emit);
      emit({ k: 'shot', a, w: a.weapon, aim: inp.aim });
    }
  }
}
export const strikeDamage = a => a.act === 'launch' ? 14 : a.airSlash ? 25 : COMBO[a.combo];
