// Navegación de bots: una grilla de 1 m con todas las superficies pisables y A*.
import { LIM, TRACK } from './map.js';
const UP_JUMP = 1.4, UP_CLIMB = 4.6;

export class Nav {
  constructor(world) {
    this.w = LIM.x1 - LIM.x0; this.d = LIM.z1 - LIM.z0; this.nodes = []; this.cells = [];
    for (let j = 0; j < this.d; j++) for (let i = 0; i < this.w; i++) {
      const x = LIM.x0 + i + 0.5, z = LIM.z0 + j + 0.5, hs = new Set([0]), list = [];
      for (const b of world.boxes) if (!b.bound && x > b.min[0] && x < b.max[0] && z > b.min[2] && z < b.max[2]) hs.add(b.max[1]);
      for (const h of hs) if (world.free(x, h + 0.01, z)) { const n = { id: this.nodes.length, i, j, x, y: h, z, e: [] }; this.nodes.push(n); list.push(n); }
      this.cells.push(list);
    }
    for (const a of this.nodes) for (let dj = -1; dj <= 1; dj++) for (let di = -1; di <= 1; di++) {
      if (!di && !dj) continue;
      const diag = di && dj;
      for (const b of this.at(a.i + di, a.j + dj)) {
        const up = b.y - a.y, top = Math.max(a.y, b.y) + 0.01;
        if (up > UP_CLIMB || (up > UP_JUMP && diag) || up < -11) continue;
        const mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2;
        if (!world.free(mx, top, mz) || (up > 0 ? !world.free(a.x, top, a.z) : !world.free(b.x, top, b.z))) continue;
        if (diag && Math.abs(up) < 0.6 && !(world.free(a.x, top, b.z) && world.free(b.x, top, a.z))) continue;
        let c = diag ? 1.414 : 1;
        if (up > UP_JUMP) c += 6; else if (up > 0.5) c += 1.5;
        if (b.y < 1 && b.z > TRACK.z0 - 0.5 && b.z < TRACK.z1 + 0.5) c += 5;
        a.e.push([b.id, c]);
      }
    }
    const n = this.nodes.length; this.g = new Float32Array(n); this.from = new Int32Array(n); this.seen = new Int32Array(n); this.done = new Int32Array(n); this.tick = 0;
  }
  at(i, j) { return i < 0 || j < 0 || i >= this.w || j >= this.d ? [] : this.cells[j * this.w + i]; }
  near(p) {
    const ci = Math.floor(p[0] - LIM.x0), cj = Math.floor(p[2] - LIM.z0); let best = null, bd = 1e9;
    for (let r = 0; r <= 3 && !best; r++) for (let dj = -r; dj <= r; dj++) for (let di = -r; di <= r; di++)
      for (const n of this.at(ci + di, cj + dj)) {
        const dy = p[1] - n.y, d = Math.hypot(n.x - p[0], n.z - p[2]) + (dy < -0.6 ? 8 - dy : dy * 0.5);
        if (d < bd) { bd = d; best = n; }
      }
    return best;
  }
  // Devuelve la lista de nodos; si no hay ruta, lleva al punto alcanzable más cercano.
  path(p, q) {
    const s = this.near(p), t = this.near(q); if (!s || !t) return [];
    const T = ++this.tick, { g, from, seen, done, nodes } = this, heap = [];
    const H = n => Math.hypot(n.x - t.x, n.z - t.z) + Math.abs(n.y - t.y) * 0.5;
    const push = (f, id) => { let i = heap.length; heap.push([f, id]); while (i) { const u = (i - 1) >> 1; if (heap[u][0] <= heap[i][0]) break; [heap[u], heap[i]] = [heap[i], heap[u]]; i = u; } };
    const pop = () => {
      const r = heap[0], l = heap.pop(); if (heap.length) {
        heap[0] = l; let i = 0;
        for (;;) { let m = i, a = 2 * i + 1; if (a < heap.length && heap[a][0] < heap[m][0]) m = a; if (a + 1 < heap.length && heap[a + 1][0] < heap[m][0]) m = a + 1; if (m === i) break; [heap[m], heap[i]] = [heap[i], heap[m]]; i = m; }
      } return r;
    };
    g[s.id] = 0; seen[s.id] = T; from[s.id] = -1; push(H(s), s.id);
    let best = s, bh = H(s);
    while (heap.length) {
      const id = pop()[1]; if (done[id] === T) continue; done[id] = T;
      const n = nodes[id], h = H(n); if (h < bh) { bh = h; best = n; }
      if (n === t) break;
      for (const [m, c] of n.e) { const ng = g[id] + c; if (seen[m] !== T || ng < g[m]) { seen[m] = T; g[m] = ng; from[m] = id; push(ng + H(nodes[m]), m); } }
    }
    const out = []; for (let i = best.id; i >= 0; i = from[i]) out.push(nodes[i]);
    return out.reverse();
  }
}
