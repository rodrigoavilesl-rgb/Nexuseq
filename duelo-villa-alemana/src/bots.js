// Cerebro de los bots: decide y entrega un `input` igual al del teclado y mouse.
import { noInput, fwd } from './actor.js';

export const LEVELS = {
  facil:   { name: 'Fácil',   react: 0.65, err: 0.115, turn: 4.5, block: 0.12, style: 0.05, dash: 0.25, dmg: 0.55 },
  normal:  { name: 'Normal',  react: 0.36, err: 0.06,  turn: 8,   block: 0.4,  style: 0.35, dash: 0.55, dmg: 0.8 },
  dificil: { name: 'Difícil', react: 0.18, err: 0.028, turn: 14,  block: 0.75, style: 0.8,  dash: 0.9,  dmg: 1 },
};
const wrap = a => Math.atan2(Math.sin(a), Math.cos(a));

export class Bot {
  constructor(me, level, rnd) { this.me = me; this.L = level; this.rnd = rnd; me.dmgMul = level.dmg; this.reset(); }
  reset() {
    Object.assign(this, { target: null, think: 0, path: [], pi: 0, repath: 0, saw: 0, strafe: 1, strafeT: 0, blockT: 0, macro: null, macroT: 0, next: 1, stuckT: 0, stuckPos: [...this.me.pos], evade: 0, ex: 0, ey: 0, errT: 0, swingT: 0 });
  }
  threat(o) { // el objetivo me está atacando ahora
    const m = this.me, f = fwd(o.yaw), dx = m.pos[0] - o.pos[0], dz = m.pos[2] - o.pos[2], d = Math.hypot(dx, dz) || 1;
    if ((f[0] * dx + f[1] * dz) / d < 0.8) return false;
    return (o.act === 'slash' && d < 4) || (o.weapon > 0 && o.cd[o.weapon] > 0 && d < 25);
  }
  input(match, dt) {
    const i = noInput(), m = this.me, L = this.L, rnd = this.rnd; i.yaw = m.yaw; i.pitch = m.pitch;
    if (m.dead) return i;
    const eye = [m.pos[0], m.pos[1] + 1.5, m.pos[2]];
    // Elegir objetivo
    if ((this.think -= dt) <= 0 || !this.target || this.target.dead) {
      this.think = 0.4 + rnd() * 0.3; let bs = 1e9; this.target = null;
      for (const o of match.actors) if (o !== m && !o.dead) {
        let s = Math.hypot(o.pos[0] - m.pos[0], (o.pos[1] - m.pos[1]) * 2, o.pos[2] - m.pos[2]);
        if (!match.world.sees(eye, [o.pos[0], o.pos[1] + 1.2, o.pos[2]])) s += 25;
        if (o === m.attacker && m.attackerT > 0) s -= 12;
        if (s < bs) { bs = s; this.target = o; }
      }
    }
    const t = this.target; if (!t) return i;
    const dx = t.pos[0] - m.pos[0], dz = t.pos[2] - m.pos[2], dy = t.pos[1] - m.pos[1], dist = Math.hypot(dx, dz);
    if ((this.look = (this.look || 0) - dt) <= 0) { this.look = 0.1; this.vis = match.world.sees(eye, [t.pos[0], t.pos[1] + 1.2, t.pos[2]]); }
    this.saw = this.vis ? this.saw + dt : 0;

    // Apuntar, con error y velocidad de giro limitada
    if ((this.errT -= dt) <= 0) { this.errT = 0.25 + rnd() * 0.3; this.ex = (rnd() - 0.5) * 2 * L.err; this.ey = (rnd() - 0.5) * 2 * L.err; }
    let gy = this.vis ? Math.atan2(-dx, -dz) + this.ex : m.yaw, gp = this.vis ? Math.atan2(dy - 0.4, Math.max(dist, 0.5)) + this.ey : 0;

    // Ruta
    let move = null;
    const close = this.vis && Math.abs(dy) < 1.5 && dist < 14;
    const inWall = m.wall && m.wall.climb;
    if (!close) {
      if (((this.repath -= dt) <= 0 || this.pi >= this.path.length) && m.grounded) { this.repath = 0.9 + rnd() * 0.5; this.path = match.nav.path(m.pos, t.pos); this.pi = 1; }
      let n = this.path[this.pi];
      while (n && Math.hypot(n.x - m.pos[0], n.z - m.pos[2]) < 0.45 && Math.abs(n.y - m.pos[1]) < 0.8) n = this.path[++this.pi];
      if (n) {
        move = [n.x - m.pos[0], n.z - m.pos[2]];
        const up = n.y - m.pos[1];
        if (up > 0.5 && m.grounded && Math.hypot(...move) < 1.5) i.jump = true;
        if (up > 1.4 || inWall) gy = Math.atan2(-move[0], -move[1]); // mirar al muro para trepar
        else if (!this.vis) gy = Math.atan2(-move[0], -move[1]);
      }
    } else {
      this.path = [];
      if ((this.strafeT -= dt) <= 0) { this.strafeT = 0.5 + rnd() * 0.9; this.strafe = rnd() < 0.5 ? -1 : 1; if (rnd() < 0.25 * L.dash) i.jump = true; }
      const want = m.weapon === 0 ? 1.6 : m.weapon === 2 ? 5 : 10, u = [dx / (dist || 1), dz / (dist || 1)], k = dist > want + 0.6 ? 1 : dist < want - 1 ? -1 : 0, s = this.strafe * (m.weapon === 0 && dist > 3 ? 0.35 : 0.9);
      move = [u[0] * k - u[1] * s, u[1] * k + u[0] * s];
    }
    const dyaw = wrap(gy - m.yaw), lim = L.turn * dt * Math.min(1.5, 0.4 + Math.abs(dyaw) * 1.5);
    i.yaw = m.yaw + Math.max(-lim, Math.min(lim, dyaw)); i.pitch = m.pitch + (gp - m.pitch) * Math.min(1, L.turn * dt);
    if (move) { // mundo -> ejes locales
      const s = Math.sin(i.yaw), c = Math.cos(i.yaw), l = Math.hypot(...move) || 1;
      i.f = (-s * move[0] - c * move[1]) / l; i.r = (c * move[0] - s * move[1]) / l;
      if (inWall) { i.f = 1; i.r = 0; }
    }
    // Atascado: saltar y replanificar
    if ((this.stuckT += dt) > 1.2) {
      if (move && Math.hypot(m.pos[0] - this.stuckPos[0], m.pos[1] - this.stuckPos[1], m.pos[2] - this.stuckPos[2]) < 0.6 && !(close && dist < 3)) { this.evade = 0.35; this.path = []; this.repath = 0; }
      this.stuckT = 0; this.stuckPos = [...m.pos];
    }
    if (this.evade > 0) { this.evade -= dt; i.jump = m.grounded; i.r = this.strafe; }

    // Secuencia butterfly: salto, dash, corte, bloqueo
    if (this.macro) {
      this.macroT += dt; const T = this.macroT; i.weapon = 0;
      if (this.macro === 1) { i.jump = true; this.macro = 2; this.macroT = 0; }
      else if (this.macro === 2 && T > 0.1) { i.dash = { f: 1, r: 0 }; this.macro = 3; this.macroT = 0; }
      else if (this.macro === 3 && T > 0.12) { i.slash = true; this.macro = 4; this.macroT = 0; }
      else if (this.macro === 4 && T > 0.2) { i.block = true; if (T > 0.4) this.macro = null; }
      return i;
    }
    if (this.saw < L.react) return i;

    // Defensa
    if (this.blockT > 0) { this.blockT -= dt; i.block = m.weapon === 0; return i; }
    if (this.threat(t)) {
      if (!this.threatened) {
        this.threatened = true; const r = rnd();
        if (m.weapon === 0 && r < L.block) this.blockT = 0.3 + rnd() * 0.4;
        else if (r > 1 - L.dash * 0.4) i.dash = { f: 0, r: this.strafe };
      }
    } else this.threatened = false;

    // Arma según distancia y ataque
    if ((this.next -= dt) <= 0) { this.next = 0.8 + rnd() * 0.8; i.weapon = dist < 4.5 && Math.abs(dy) < 1.6 ? (rnd() < 0.7 ? 0 : 2) : dist < 9 ? (rnd() < 0.35 ? 0 : 2) : 1; }
    if (Math.abs(dyaw) < 0.25) {
      if (m.weapon === 0) {
        if (dist < 2.5 && Math.abs(dy) < 1.8) { if ((this.swingT -= dt) <= 0) { this.swingT = 0.27 + L.react * 0.5; t.blocking && rnd() < L.block ? i.launch = true : i.slash = true; } }
        else if (dist < 7 && dist > 3 && Math.abs(dy) < 1.5 && m.dashCd <= 0 && m.grounded && rnd() < dt * 3) { if (rnd() < L.style) this.macro = 1; else if (rnd() < L.dash) i.dash = { f: 1, r: 0 }; }
      } else if (dist < (m.weapon === 2 ? 12 : 40)) i.fire = true;
    }
    return i;
  }
}

// Blancos del modo práctica: quieto, bloqueador y tirador lento.
export class Dummy {
  constructor(me, kind) { this.me = me; this.kind = kind; this.t = 0; me.dmgMul = 0.3; }
  reset() {}
  input(match, dt) {
    const i = noInput(), m = this.me, p = match.actors[0]; this.t += dt;
    if (p.dead) return i;
    i.yaw = Math.atan2(-(p.pos[0] - m.pos[0]), -(p.pos[2] - m.pos[2]));
    i.pitch = Math.atan2(p.pos[1] - m.pos[1], Math.hypot(p.pos[0] - m.pos[0], p.pos[2] - m.pos[2]));
    if (this.kind === 1) i.block = this.t % 4 < 2.4;
    if (this.kind === 2) { i.weapon = 1; i.fire = this.t % 1.2 < 0.05; }
    return i;
  }
}
