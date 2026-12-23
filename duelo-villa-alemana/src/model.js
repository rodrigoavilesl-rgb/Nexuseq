// Personaje articulado con animación por código, según el estado del actor.
import * as THREE from 'three';
const G = new THREE.BoxGeometry(1, 1, 1), lerp = (a, b, k) => a + (b - a) * k;
const cache = {}, M = (c, r = 0.8, m = 0) => cache[c + r + m] ||= new THREE.MeshStandardMaterial({ color: c, roughness: r, metalness: m });

export class Model {
  constructor(a, scene) {
    this.root = new THREE.Group(); scene.add(this.root); this.run = 0; this.dead = 0; this.p = {};
    const part = (parent, x, y, z, w, h, d, mat, px = 0, py = 0, pz = 0) => { const g = new THREE.Group(); g.position.set(x, y, z); parent.add(g); const m = new THREE.Mesh(G, mat); m.scale.set(w, h, d); m.position.set(px, py, pz); m.castShadow = true; g.add(m); return g; };
    const coat = M(a.look), dark = M(new THREE.Color(a.look).multiplyScalar(0.55).getStyle()), skin = M('#c98f68'), pants = M('#2a2c30'), steel = M('#e8edf0', 0.2, 0.7), gun = M('#2b2e31', 0.35, 0.5);
    this.body = new THREE.Group(); this.root.add(this.body);
    this.hips = part(this.body, 0, 0.92, 0, 0.36, 0.2, 0.24, pants);
    this.chest = part(this.hips, 0, 0.08, 0, 0.46, 0.55, 0.27, coat, 0, 0.27, 0);
    part(this.chest, 0, 0.05, 0, 0.48, 0.08, 0.29, M('#8a5a2c'));
    this.head = part(this.chest, 0, 0.62, 0, 0.23, 0.25, 0.24, skin, 0, 0.12, 0); part(this.head, 0, 0.23, 0.02, 0.26, 0.1, 0.28, M('#1b1512')); part(this.head, 0, 0.12, 0.1, 0.25, 0.22, 0.09, M('#1b1512'));
    const band = part(this.head, 0, 0.18, 0, 0.255, 0.05, 0.265, M(a.id ? a.look : '#c13832')); this.tail = part(band, 0, 0, 0.13, 0.07, 0.04, 0.42, M(a.id ? a.look : '#c13832'), 0, 0, 0.2);
    this.tails = [-1, 1].map(s => part(this.hips, s * 0.12, 0.05, 0.12, 0.22, 0.62, 0.04, dark, 0, -0.31, 0));
    const limb = (parent, x, y, w, l, mat, mat2) => { const u = part(parent, x, y, 0, w, l, w, mat, 0, -l / 2, 0), d = part(u, 0, -l, 0, w * 0.86, l, w * 0.86, mat2, 0, -l / 2, 0); u.low = d; return u; };
    this.aR = limb(this.chest, 0.3, 0.5, 0.14, 0.3, coat, coat); this.aL = limb(this.chest, -0.3, 0.5, 0.14, 0.3, coat, coat);
    this.lR = limb(this.hips, 0.11, -0.04, 0.16, 0.43, pants, pants); this.lL = limb(this.hips, -0.11, -0.04, 0.16, 0.43, pants, pants);
    for (const l of [this.lR, this.lL]) part(l.low, 0, -0.4, -0.05, 0.16, 0.12, 0.28, M('#171310'));
    const hand = arm => { const h = new THREE.Group(); h.position.y = -0.32; arm.low.add(h); part(h, 0, 0, 0, 0.11, 0.11, 0.11, skin); return h; };
    const hR = hand(this.aR), hL = hand(this.aL);
    this.katana = new THREE.Group(); hR.add(this.katana); part(this.katana, 0, 0, -0.05, 0.045, 0.05, 0.3, M('#231c1c')); part(this.katana, 0, 0, -0.2, 0.14, 0.12, 0.03, M('#c9a24a', 0.3, 0.6)); part(this.katana, 0, 0, -0.2, 0.02, 0.055, 1.05, steel, 0, 0, -0.53);
    const pistol = h => { const g = new THREE.Group(); h.add(g); part(g, 0, 0.06, -0.12, 0.05, 0.08, 0.3, gun); part(g, 0, -0.02, 0, 0.045, 0.14, 0.07, gun); return g; };
    this.pR = pistol(hR); this.pL = pistol(hL);
    this.shot = new THREE.Group(); hR.add(this.shot); part(this.shot, 0, 0.05, -0.35, 0.06, 0.08, 0.85, gun); part(this.shot, 0, 0, 0.12, 0.05, 0.12, 0.3, M('#6b4526')); part(this.shot, 0, 0.01, -0.45, 0.07, 0.06, 0.24, M('#6b4526'));
    // Arco del corte
    this.arc = new THREE.Mesh(new THREE.RingGeometry(1.1, 2.3, 28, 1, 0, 2.3), new THREE.MeshBasicMaterial({ color: '#fff1d6', transparent: true, opacity: 0, side: THREE.DoubleSide, depthWrite: false })); this.root.add(this.arc); this.arc.position.y = 1.15;
  }
  // Interpola hacia la pose para que las cancelaciones se vean fluidas
  pose(o, axis, v, k) { o.rotation[axis] = lerp(o.rotation[axis], v, k); }
  update(a, pos, yaw, dt, isPlayer) {
    const P = this.pose, r = this.root, sp = Math.hypot(a.vel[0], a.vel[2]), k = 1 - Math.exp(-dt * 22);
    r.position.copy(pos); r.rotation.y = yaw; r.visible = !(a.dead && a.deadT > 2.3);
    this.dead = a.dead ? Math.min(1, this.dead + dt * 3.2) : 0;
    const s = Math.sin(yaw), c = Math.cos(yaw), vf = -s * a.vel[0] - c * a.vel[2], vr = c * a.vel[0] - s * a.vel[2];
    this.run += (a.wall ? 9 : sp) * dt * 1.65;
    const amp = Math.min(1, sp / 7), ph = Math.sin(this.run), W = a.weapon;
    this.katana.visible = W === 0; this.pR.visible = this.pL.visible = W === 1; this.shot.visible = W === 2;
    let lean = -vf * 0.02, roll = -vr * 0.02, y = 0, spin = 0, legR = ph * 0.95 * amp, legL = -ph * 0.95 * amp, kR = Math.max(0, -Math.cos(this.run)) * 1.3 * amp, kL = Math.max(0, Math.cos(this.run)) * 1.3 * amp;
    let hipY = Math.abs(vf) > 0.5 || Math.abs(vr) > 0.5 ? Math.atan2(-vr * Math.sign(vf || 1), Math.abs(vf) + 0.5) * 0.7 : 0;
    if (a.wall) { hipY = 0; if (a.wall.climb) lean = 0.25; else { const side = c * a.wall.n[0] - s * a.wall.n[1]; roll = -side * 0.5; } }
    else if (!a.grounded) { legR = 0.75; legL = -0.35; kR = 1.2; kL = 0.7; }
    if (a.dashT > 0) { lean = -(a.dashKind?.[0] || 0) * 0.6; roll = -(a.dashKind?.[1] || 0) * 0.55; legR = 0.9; legL = -0.7; }
    if (a.rollT > 0) { spin = (1 - a.rollT / 0.42) * Math.PI * 2; y = -0.35; legR = legL = 1.6; kR = kL = 2; }
    if (a.dead) { lean = lerp(0, 1.5, this.dead); y = -0.78 * this.dead; legR = 0.2; legL = -0.2; kR = kL = 0.2; }
    if (a.stun > 0.25) lean = 0.5;
    this.body.position.y = lerp(this.body.position.y, y, k); const kd = a.rollT > 0 ? this.body.rotation : null;
    if (kd) { const m = Math.abs(a.dashKind[0]) >= Math.abs(a.dashKind[1]); kd.x = m ? -spin * Math.sign(a.dashKind[0] || 1) : 0; kd.z = m ? 0 : -spin * Math.sign(a.dashKind[1]); this.rolling = true; }
    else { if (this.rolling) { this.body.rotation.set(0, 0, 0); this.rolling = false; } P(this.body, 'x', lean, k); P(this.body, 'z', roll, k); }
    P(this.hips, 'y', hipY, k); P(this.lR, 'x', legR, k); P(this.lL, 'x', legL, k); P(this.lR.low, 'x', -kR, k); P(this.lL.low, 'x', -kL, k);
    // Torso y brazos
    let R = [ph * -0.6 * amp - 0.1, 0, 0.15, 0.6], L = [ph * 0.6 * amp - 0.1, 0, -0.15, 0.6], tw = -hipY, kk = k;
    if (W === 1) { R = [1.5 + a.pitch, 0, 0, 0.05]; L = [1.5 + a.pitch, 0, 0, 0.05]; if (a.cd[1] > 0.05) (a.hand ? R : L)[0] += 0.22; }
    if (W === 2) { R = [1.25 + a.pitch, 0, 0, 0.25]; L = [1.35 + a.pitch, -0.5, 0.3, 0.3]; if (a.cd[2] > 0.75) R[0] += 0.5; tw += 0.2; }
    if (a.reloadT > 0) { R = [0.8, 0, 0, 1.2]; L = [0.9 + Math.sin(a.reloadT * 12) * 0.2, -0.6, 0.3, 1.1]; }
    if (W === 0 && !a.blocking) { R = [0.45 + ph * 0.2 * amp, 0, 0.35, 0.5]; }
    if (a.blocking) { R = [1.25, 0, -0.55, 0.9]; L = [1.2, 0, 0.55, 1]; }
    let arc = 0;
    if (a.act === 'slash') {
      const t = Math.min(1, a.actT / 0.16), d = a.airSlash ? 2 : a.combo; kk = 1 - Math.exp(-dt * 45);
      if (d === 2) { R = [2.9 - t * 2.9, 0, 0, 0.1]; tw = -hipY; } else { const q = d === 1 ? -1 : 1; R = [1.45, 0, q * (1.2 - t * 2.4), 0.1]; tw = -hipY - q * (0.8 - t * 1.6); }
      arc = a.actT < 0.24 ? 1 - a.actT / 0.24 : 0;
      if (d === 2) this.arc.rotation.set(0, -Math.PI / 2, 0); else this.arc.rotation.set(-Math.PI / 2 + (d === 3 ? 0.45 : 0.12), 0, 0);
      this.arc.rotation.z = d === 2 ? -0.95 - (1 - t) * -0.9 : (d === 1 ? 0.45 - (1 - t) : 0.45 + (1 - t));
    }
    if (a.act === 'launch') { const t = Math.min(1, a.actT / 0.2); R = [-0.4 + t * 3.2, 0, 0, 0.1]; arc = a.actT < 0.28 ? 1 - a.actT / 0.28 : 0; this.arc.rotation.set(0, -Math.PI / 2, 0); this.arc.rotation.z = -0.9; }
    if (a.act === 'clash') { R = [2.5, 0, 0.8, 0.3]; tw = 0.7; }
    if (a.dead) { R = [2.4, 0, 0.9, 0.2]; L = [2.2, 0, -0.9, 0.2]; }
    P(this.chest, 'y', tw, kk); P(this.chest, 'x', a.dead ? 0 : a.pitch * 0.3, k); P(this.head, 'x', a.dead ? 0 : a.pitch * 0.5, k);
    [[this.aR, R], [this.aL, L]].forEach(([o, v]) => { P(o, 'x', v[0], kk); P(o, 'y', v[1], kk); P(o, 'z', v[2], kk); P(o.low, 'x', v[3], kk); });
    const kr = this.katana.rotation; kr.x = lerp(kr.x, a.blocking ? 0.7 : a.act === 'slash' || a.act === 'launch' ? -1.45 : -0.6, kk); kr.y = lerp(kr.y, a.blocking ? 1.2 : 0, kk);
    this.arc.material.opacity = arc * 0.75; this.arc.visible = arc > 0.02;
    const fl = Math.min(1.3, Math.max(-0.3, vf * 0.11 - a.vel[1] * 0.05)); this.tails.forEach((t, i) => P(t, 'x', -fl + Math.sin(this.run * 2 + i) * 0.08 - 0.08, k)); P(this.tail, 'x', Math.sin(this.run * 2) * 0.25 - 0.3 + fl * 0.4, k);
    if (a.guard > 0 && !a.dead && !isPlayer) r.visible = Math.floor(a.guard * 12) % 2 === 0;
  }
  muzzle(right = true) { return (right ? this.pR : this.pL).getWorldPosition(new THREE.Vector3()); }
}
