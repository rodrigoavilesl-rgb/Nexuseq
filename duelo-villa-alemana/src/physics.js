// Colisiones: todo el mundo sólido son cajas alineadas a los ejes (AABB).
export const R = 0.4, EPS = 0.001, STEP = 0.5;

export class World {
  constructor(boxes) { this.boxes = boxes; }
  // ¿Está libre un cuerpo de radio r y alto h con los pies en (x,y,z)?
  free(x, y, z, h = 1.8, r = R) {
    for (const b of this.boxes)
      if (x + r > b.min[0] && x - r < b.max[0] && z + r > b.min[2] && z - r < b.max[2] && y + h > b.min[1] && y < b.max[1]) return false;
    return y >= -EPS;
  }
  // Rayo contra el mundo: distancia y normal del primer impacto.
  ray(o, d, max = 200) {
    let best = max, n = null;
    for (const b of this.boxes) {
      if (b.bound) continue;
      const r = rayBox(o, d, b.min, b.max, best);
      if (r) { best = r.t; n = r.n; }
    }
    if (d[1] < -1e-6) { const t = -o[1] / d[1]; if (t >= 0 && t < best) { best = t; n = [0, 1, 0]; } }
    return { t: best, n };
  }
  sees(a, b) {
    const d = [b[0] - a[0], b[1] - a[1], b[2] - a[2]], l = Math.hypot(...d);
    return l < 1e-4 || this.ray(a, d.map(v => v / l), l).t >= l - 0.01;
  }
}

export function rayBox(o, d, min, max, far) {
  let t0 = 0, t1 = far, ax = -1;
  for (let i = 0; i < 3; i++) {
    if (Math.abs(d[i]) < 1e-9) { if (o[i] < min[i] || o[i] > max[i]) return null; continue; }
    let a = (min[i] - o[i]) / d[i], b = (max[i] - o[i]) / d[i];
    if (a > b) [a, b] = [b, a];
    if (a > t0) { t0 = a; ax = i; }
    if (b < t1) t1 = b;
    if (t0 > t1) return null;
  }
  if (t0 >= far) return null;
  const n = [0, 0, 0]; if (ax >= 0) n[ax] = -Math.sign(d[ax]);
  return { t: t0, n };
}

const over = (p, h, b) =>
  p[0] + R > b.min[0] && p[0] - R < b.max[0] && p[2] + R > b.min[2] && p[2] - R < b.max[2] && p[1] + h > b.min[1] && p[1] < b.max[1];

export function slide(a, axis, d, world) {
  if (!d) return;
  const p = a.pos;
  p[axis] += d;
  for (const b of world.boxes) {
    if (!over(p, a.h, b)) continue;
    if (axis === 1) {
      if (d < 0) { p[1] = b.max[1] + EPS; a.grounded = true; } else p[1] = b.min[1] - a.h - EPS;
      a.vel[1] = 0;
    } else {
      const up = b.max[1] - p[1];
      if (a.grounded && up <= STEP && world.free(p[0], b.max[1] + EPS, p[2], a.h)) { p[1] = b.max[1] + EPS; continue; }
      p[axis] = d > 0 ? b.min[axis] - R - EPS : b.max[axis] + R + EPS;
      a.vel[axis] = 0;
    }
  }
}

// Mueve al actor con su velocidad actual; actualiza a.grounded.
export function move(a, dt, world) {
  slide(a, 0, a.vel[0] * dt, world);
  slide(a, 2, a.vel[2] * dt, world);
  a.grounded = false;
  slide(a, 1, a.vel[1] * dt, world);
  if (a.pos[1] <= 0) { a.pos[1] = 0; if (a.vel[1] < 0) a.vel[1] = 0; a.grounded = true; }
}

// Muro más alineado con la dirección dada, a menos de 0,2 m.
export function wall(a, dir, world) {
  const p = a.pos, g = 0.2; let best = null, bd = -0.3;
  for (const b of world.boxes) {
    if (b.bound || b.max[1] < p[1] + 1 || b.min[1] > p[1] + 0.9) continue;
    const inX = p[0] + R * 0.5 > b.min[0] && p[0] - R * 0.5 < b.max[0], inZ = p[2] + R * 0.5 > b.min[2] && p[2] - R * 0.5 < b.max[2];
    const c = [];
    if (inZ) { c.push([p[0] - R - b.max[0], 1, 0], [b.min[0] - p[0] - R, -1, 0]); }
    if (inX) { c.push([p[2] - R - b.max[2], 0, 1], [b.min[2] - p[2] - R, 0, -1]); }
    for (const [gap, nx, nz] of c) {
      if (gap < -0.05 || gap > g) continue;
      const into = -(dir[0] * nx + dir[1] * nz);
      if (into > bd) { bd = into; best = { n: [nx, nz], into }; }
    }
  }
  return best;
}
