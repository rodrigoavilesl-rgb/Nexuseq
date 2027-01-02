// Modelos 3D procedurales. Un solo material por objeto: color por vertice + atributo "g" (emision).
import * as THREE from 'three';
import { mergeGeometries } from 'three/examples/jsm/utils/BufferGeometryUtils.js';

const { Color, Matrix4, Euler, Vector3 } = THREE;
let sem = 7; export const azar = (a = 0, b = 1) => { sem = (sem * 16807) % 2147483647; return a + (sem / 2147483647) * (b - a); };
const h3 = (x, y, z) => { const s = Math.sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453; return s - Math.floor(s); };
export function ruido(x, y, z) {
  const i = Math.floor(x), j = Math.floor(y), k = Math.floor(z), f = t => t * t * (3 - 2 * t), u = f(x - i), v = f(y - j), w = f(z - k), m = (a, b, t) => a + (b - a) * t;
  return m(m(m(h3(i, j, k), h3(i + 1, j, k), u), m(h3(i, j + 1, k), h3(i + 1, j + 1, k), u), v), m(m(h3(i, j, k + 1), h3(i + 1, j, k + 1), u), m(h3(i, j + 1, k + 1), h3(i + 1, j + 1, k + 1), u), v), w);
}
export const fbm = (x, y, z, o = 4) => { let s = 0, a = .5; for (let i = 0; i < o; i++) { s += a * ruido(x, y, z); x *= 2.03; y *= 2.03; z *= 2.03; a *= .5; } return s; };

// Acumulador de piezas
export class Pieza {
  constructor() { this.g = []; }
  add(geo, color, [x = 0, y = 0, z = 0] = [], [rx = 0, ry = 0, rz = 0] = [], glow = 0, esc = [1, 1, 1]) {
    const q = geo.index ? geo.toNonIndexed() : geo.clone(), n = q.attributes.position.count, c = new Color(color), cs = new Float32Array(n * 3), gs = new Float32Array(n);
    q.applyMatrix4(new Matrix4().compose(new Vector3(x, y, z), new THREE.Quaternion().setFromEuler(new Euler(rx, ry, rz)), new Vector3(...esc)));
    for (let i = 0; i < n; i++) { cs[i * 3] = c.r; cs[i * 3 + 1] = c.g; cs[i * 3 + 2] = c.b; gs[i] = glow; }
    q.setAttribute('color', new THREE.BufferAttribute(cs, 3)); q.setAttribute('g', new THREE.BufferAttribute(gs, 1)); q.deleteAttribute('uv');
    this.g.push(q); return this;
  }
  caja(w, h, d, c, p, r, g) { return this.add(new THREE.BoxGeometry(w, h, d), c, p, r, g); }
  cil(a, b, h, c, p, r, g, s = 14) { return this.add(new THREE.CylinderGeometry(a, b, h, s), c, p, r, g); }
  esf(r, c, p, g, e, s = 16) { return this.add(new THREE.SphereGeometry(r, s, Math.ceil(s * .7)), c, p, [], g, e); }
  cono(r, h, c, p, ro, g, s = 14) { return this.add(new THREE.ConeGeometry(r, h, s), c, p, ro, g); }
  toro(R, r, c, p, ro, g, s = 24) { return this.add(new THREE.TorusGeometry(R, r, 8, s), c, p, ro, g); }
  techo(w, h, d, c, p, ry = 0) { // prisma a dos aguas, cumbrera en z
    const s = new THREE.Shape([new THREE.Vector2(-w / 2, 0), new THREE.Vector2(w / 2, 0), new THREE.Vector2(0, h)]);
    const g = new THREE.ExtrudeGeometry(s, { depth: d, bevelEnabled: false }); g.translate(0, 0, -d / 2); return this.add(g, c, p, [0, ry, 0]);
  }
  ventanas(nx, ny, w, h, [x, y, z], dx, dy, c = '#ffb45a', g = 2.2) {
    for (let i = 0; i < nx; i++) for (let j = 0; j < ny; j++) { const on = azar() > .22; this.caja(w, h, .12, on ? c : '#1b2530', [x + (i - (nx - 1) / 2) * dx, y + j * dy, z], [], on ? g * azar(.6, 1.15) : .1); } return this;
  }
  fin() { const m = mergeGeometries(this.g); m.computeBoundingSphere(); return m; }
}

export function material({ rough = .62, metal = .25, flat = false, rim = 0, rimC = '#4cc7dd' } = {}) {
  const m = new THREE.MeshStandardMaterial({ vertexColors: true, roughness: rough, metalness: metal, flatShading: flat });
  m.u = { uHit: { value: 0 }, uGlow: { value: 1 }, uRim: { value: new Color(rimC).multiplyScalar(rim) }, uOsc: { value: 1 } };
  m.onBeforeCompile = s => {
    Object.assign(s.uniforms, m.u);
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nattribute float g; varying float vG;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvG=g;');
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nvarying float vG; uniform float uHit,uGlow,uOsc; uniform vec3 uRim;')
      .replace('#include <emissivemap_fragment>', `
        diffuseColor.rgb*=uOsc;
        float fr=pow(1.-abs(dot(normalize(vViewPosition),normal)),2.5);
        totalEmissiveRadiance+=vColor.rgb*vG*uGlow+uRim*fr+vec3(3.,2.1,1.5)*uHit*(.35+fr);`);
  };
  m.customProgramCacheKey = () => 'interceptor' + flat; return m;
}

// ------------------------------------------------------------------ Limache
const M = '#8f9aa3', O = '#2a333b';
export const edificios = {
  estacion() {
    const p = new Pieza(); p.caja(12.4, .7, 7, '#59616a', [0, .35, 0]); p.caja(11, 3.4, 4, '#b9a184', [0, 2.4, -.8]); p.techo(5, 1.9, 11.8, '#7d3527', [0, 4.1, -.8], Math.PI / 2);
    p.caja(12.2, .25, 2.6, '#3a4650', [0, 3.5, 2.2]); for (let i = -2; i <= 2; i++) p.cil(.13, .13, 2.9, '#2c363e', [i * 2.8, 2.1, 3.2]);
    p.caja(2.6, 7.2, 2.6, '#c9b28f', [0, 4, .2]); p.add(new THREE.ConeGeometry(2.3, 2, 4), '#7d3527', [0, 8.6, .2], [0, Math.PI / 4, 0]); p.cil(.85, .85, .15, '#fff2cf', [0, 6.2, 1.55], [Math.PI / 2, 0, 0], 2.4, 20);
    p.caja(.1, .6, .1, '#111', [0, 6.4, 1.68]); p.caja(.42, .1, .1, '#111', [.18, 6.2, 1.68]);
    p.ventanas(3, 1, 1, 1.5, [-3.5, 2.3, 1.25], 1.5, 1); p.ventanas(3, 1, 1, 1.5, [3.5, 2.3, 1.25], 1.5, 1); p.caja(11.6, .16, .1, '#0bb5c9', [0, 3.5, 3.52], [], 1.6); return p.fin();
  },
  parroquia() {
    const p = new Pieza(), c = '#d8cdb8', t = '#8a3b2a'; p.caja(7.4, 5, 8, c, [1.2, 2.5, -1.5]); p.techo(8.2, 3, 8.6, t, [1.2, 5, -1.5]); p.caja(3.8, 9.4, 3.8, '#e3d9c4', [-2.9, 4.7, 1]); p.caja(4.2, .4, 4.2, '#a89b84', [-2.9, 9.4, 1]); p.caja(3, 2.4, 3, '#e3d9c4', [-2.9, 10.7, 1]);
    p.caja(1.3, 1.7, 3.1, '#ffc46b', [-2.9, 10.7, 1], [], 1.3); p.add(new THREE.ConeGeometry(2.5, 4.2, 4), t, [-2.9, 14, 1], [0, Math.PI / 4, 0]); p.caja(.18, 1.6, .18, '#ffd98a', [-2.9, 16.7, 1], [], 1.2); p.caja(.8, .18, .18, '#ffd98a', [-2.9, 16.9, 1], [], 1.2);
    p.cil(1, 1, .15, '#ff9a4a', [1.2, 5.7, 2.6], [Math.PI / 2, 0, 0], 2.2, 20); p.caja(1.7, 2.6, .2, '#4a2a18', [1.2, 1.3, 2.55]); p.ventanas(2, 1, .7, 1.9, [1.2, 2.7, 2.58], 4.8, 1, '#ff8a3c'); p.ventanas(1, 2, .8, 1.6, [-2.9, 3, 2.95], 1, 3.2); p.caja(5, .3, 1.5, '#8d8577', [1.2, .15, 3.2]); return p.fin();
  },
  cerveceria() {
    const p = new Pieza(), l = '#8c4630'; p.caja(9, 5.4, 6, l, [-1, 2.7, -.8]); for (let i = 0; i < 3; i++) p.techo(3, 1.9, 6, '#5b3022', [-4 + i * 3, 5.4, -.8]);
    p.cil(.65, .95, 12.5, '#9a5038', [4.6, 6.2, -2]); p.toro(.72, .16, '#d9c7a0', [4.6, 11.6, -2], [Math.PI / 2, 0, 0]); p.cil(.45, .45, .2, '#ff5a1e', [4.6, 12.5, -2], [], 2);
    for (const x of [3.1, 5.3]) { p.cil(1, 1, 5, M, [x, 2.5, 1.6], [], 0, 18); p.esf(1, '#b7c1c9', [x, 5, 1.6], 0, [1, .6, 1]); p.toro(1.02, .07, '#f4aa00', [x, 3.6, 1.6], [Math.PI / 2, 0, 0], 1); }
    p.ventanas(5, 2, 1, 1.25, [-1.2, 1.5, 2.25], 1.65, 2.1); p.caja(8.8, .25, .2, '#d9c7a0', [-1, 2.55, 2.25]); return p.fin();
  },
  hospital() {
    const p = new Pieza(), b = '#dfe6ea'; p.caja(6.4, 10, 5.4, b, [-2, 5, -1]); p.caja(6, 5.4, 6, '#c6d0d6', [3.2, 2.7, -.4]); for (let i = 0; i < 4; i++) p.caja(5.6, 1, .15, '#a8e6ff', [-2, 1.9 + i * 2.1, 1.75], [], i % 3 ? 1.1 : .55); for (let i = 0; i < 2; i++) p.caja(5, 1, .15, '#a8e6ff', [3.2, 1.7 + i * 2, 2.65], [], .9);
    p.caja(6.8, .35, 5.8, '#4b5963', [-2, 10.1, -1]); p.cil(1.9, 1.9, .2, '#39464f', [3.2, 5.5, -.4], [], 0, 24); p.toro(1.6, .09, '#f4aa00', [3.2, 5.65, -.4], [Math.PI / 2, 0, 0], 1.5);
    p.caja(.8, 2.6, .3, '#16d6b0', [-2, 12, .6], [], 2.4); p.caja(2.6, .8, .3, '#16d6b0', [-2, 12, .6], [], 2.4); p.caja(2.6, .3, 2, '#16d6b0', [3.2, 2.8, 3.4], [], .5); return p.fin();
  },
  tomates() {
    const p = new Pieza(); for (let i = 0; i < 3; i++) { const x = -3.9 + i * 3.9; p.add(new THREE.CylinderGeometry(1.85, 1.85, 8, 16, 1, false, 0, Math.PI), '#b9ffd0', [x, .5, -1], [Math.PI / 2, 0, Math.PI / 2 * 0], .22, [1, 1, 1]); for (let k = 0; k < 4; k++) p.add(new THREE.TorusGeometry(1.9, .08, 6, 16, Math.PI), '#dfe9e4', [x, .5, -4.6 + k * 2.5]); p.caja(1.2, 1.3, .1, '#ffe2a0', [x, 1, 3.05], [], 1.6); p.caja(3.9, .5, 8.2, '#59616a', [x, .25, -1]); }
    p.cil(.35, .5, 4, '#6a747c', [0, 4, -2.5]); // monumento al tomate limachino
    for (let k = 0; k < 7; k++) { const a = k / 7 * 6.283; p.esf(1.25, '#e0301e', [Math.cos(a) * .95, 7.1, -2.5 + Math.sin(a) * .95], .35, [1, 1, 1], 14); } for (let k = 0; k < 5; k++) { const a = k / 5 * 6.283; p.cono(.3, 1.5, '#3aa23f', [Math.cos(a) * .7, 8.45, -2.5 + Math.sin(a) * .7], [Math.sin(a) * 1.25, 0, -Math.cos(a) * 1.25], .2, 6); } return p.fin();
  },
  energia() {
    const p = new Pieza(); p.caja(12, .5, 7, '#565f66', [0, .25, 0]); for (const x of [-3.9, 0, 3.9]) { p.caja(2.6, 2.6, 2.6, '#4f6a75', [x, 1.8, 1]); for (let k = -1; k <= 1; k++) p.caja(.14, 2.2, 2.9, '#3b515b', [x + k * .7, 1.8, 1]); for (const d of [-.7, .7]) { p.cil(.16, .26, 1.6, '#a5552f', [x + d, 3.8, 1]); p.esf(.3, '#52d9ff', [x + d, 4.8, 1], 3); } }
    for (const x of [-4.6, 4.6]) { for (const s of [-1, 1]) for (const z of [-1, 1]) p.cil(.1, .14, 11, '#8fa0a9', [x + s * .55, 5.7, -2 + z * .55], [z * -.07, 0, s * .07], 0, 6); for (let k = 0; k < 4; k++) p.caja(1.9 - k * .35, .1, 1.9 - k * .35, '#8fa0a9', [x, 2.5 + k * 2.4, -2]); p.caja(4.6, .2, .3, '#8fa0a9', [x, 9.6, -2]); for (const d of [-2, 2]) p.esf(.24, '#52d9ff', [x + d, 9.1, -2], 2.5); }
    for (const y of [9.1, 9.6]) p.cil(.05, .05, 5.5, '#1f2a30', [0, y - .2, -2], [0, 0, Math.PI / 2], 0, 5); p.caja(1.2, 1, .1, '#f4aa00', [0, 1.9, 2.5], [], 1); return p.fin();
  },
};
export function ruina() {
  const p = new Pieza(); for (let i = 0; i < 34; i++) { const x = azar(-5, 5), h = azar(.4, 1.7) * (1.4 - Math.abs(x) / 5); p.caja(azar(.6, 2.6), h, azar(.6, 2), ['#3a3633', '#4a3c34', '#2a2c2f', '#574b43'][i % 4], [x, h * .45 + azar(0, .9), azar(-3, 2)], [azar(-.5, .5), azar(0, 3), azar(-.6, .6)]); }
  for (let i = 0; i < 8; i++) p.caja(.14, azar(2, 5), .14, '#4f5960', [azar(-4, 4), 1.5, azar(-2, 1)], [azar(-.4, .4), 0, azar(-.6, .6)]); for (let i = 0; i < 9; i++) p.esf(azar(.2, .5), '#ff4a10', [azar(-4, 4), azar(.2, 1), azar(-1, 2.3)], 2.4, [1, .5, 1], 6); return p.fin();
}
export const torreBase = () => { const p = new Pieza(); p.cil(3.7, 4.6, 2.6, '#46525b', [0, 1.3, 0], [0, Math.PI / 8, 0], 0, 8); p.cil(2.7, 3.2, 1.6, '#5d6b75', [0, 3.3, 0], [0, Math.PI / 8, 0], 0, 8); p.toro(3.35, .14, '#12c4dc', [0, 2.65, 0], [Math.PI / 2, 0, 0], 2.2, 32); for (let k = 0; k < 8; k++) { const a = k / 8 * 6.283; p.caja(.5, 1.9, .5, '#2c363d', [Math.cos(a) * 3.9, 1, Math.sin(a) * 3.9], [0, -a, 0]); } p.cil(1.5, 2, 1.4, '#39454d', [0, 4.7, 0]); return p.fin(); };
export const torreCanon = () => { // apunta hacia +x
  const p = new Pieza(); p.esf(2.1, '#6b7a85', [0, 0, 0], 0, [1.1, .95, 1]); p.caja(3.2, 1.5, 2.6, '#55636d', [.9, 0, 0]); for (const z of [-.75, .75]) { p.cil(.36, .5, 6, '#38434b', [4, .25, z], [0, 0, -Math.PI / 2]); p.cil(.55, .55, .9, '#8f9ba4', [6.6, .25, z], [0, 0, -Math.PI / 2]); p.cil(.3, .3, .1, '#ff8a2a', [7.08, .25, z], [0, 0, -Math.PI / 2], 1.5); }
  p.caja(1.8, .9, 3.6, '#3c4850', [-.8, .7, 0]); for (const z of [-1.5, 1.5]) p.caja(2.6, .9, .7, '#7c3a1a', [.4, 1, z]); p.caja(1.6, .16, .16, '#12c4dc', [1, .85, 1.35], [], 2.5); p.esf(.3, '#ff3a1a', [1.9, .9, 0], 3); return p.fin();
};
export const casa = () => { const p = new Pieza(); p.caja(1, .8, 1, '#ffffff', [0, .4, 0]); p.techo(1.15, .45, 1.1, '#9a5a44', [0, .8, 0]); p.caja(.2, .25, .02, '#ffb55c', [-.22, .42, .51], [], 2.6); p.caja(.2, .25, .02, '#ffb55c', [.22, .42, .51], [], 1.4); return p.fin(); };
export const palma = () => { const p = new Pieza(); p.cil(.28, .5, 7, '#5f5446', [0, 3.5, 0], [0, 0, .03], 0, 7); for (let k = 0; k < 11; k++) { const a = k / 11 * 6.283, g = new THREE.ConeGeometry(.34, 3.6, 4); g.scale(1, 1, .22); g.translate(0, 1.8, 0); p.add(g, k % 2 ? '#2f5a34' : '#3d6e3a', [0, 7, 0], [Math.cos(a) * 1.75, 0, Math.sin(a) * 1.75]); } return p.fin(); };
export const arbol = () => { const p = new Pieza(); p.cil(.16, .22, 1.4, '#4b3b2c', [0, .7, 0], [], 0, 6); for (let k = 0; k < 4; k++) p.add(new THREE.IcosahedronGeometry(1, 1), k % 2 ? '#27452b' : '#31562f', [azar(-.5, .5), 2 + k * .4, azar(-.5, .5)], [k, k, 0], 0, [1.1 - k * .15, .9, 1.1 - k * .15]); return p.fin(); };
export const tren = () => { const p = new Pieza(); for (let c = 0; c < 3; c++) { const x = (c - 1) * 9.4; p.caja(9, 2.2, 2, '#e8edf0', [x, 1.5, 0]); p.caja(9.02, .5, 2.04, '#0098aa', [x, .75, 0]); for (let i = 0; i < 6; i++) p.caja(1, .8, .05, '#ffe0a0', [x - 3.6 + i * 1.44, 1.85, 1.02], [], 2.2); } p.caja(.1, .4, 1.4, '#fff4d0', [14.2, 1.1, 0], [], 5); return p.fin(); };

// ------------------------------------------------------------------ enemigos (radio visual = unidades de juego)
export function rocaLava(r, det, semilla, grietas = 1) {
  const g = new THREE.IcosahedronGeometry(1, det), q = g.attributes.position, n = q.count, cs = new Float32Array(n * 3), gs = new Float32Array(n); g.deleteAttribute('uv'); const v = new Vector3(), a = new Color('#5a4a42'), b = new Color('#2a2422'), c = new Color();
  for (let i = 0; i < n; i++) {
    v.fromBufferAttribute(q, i); const f = fbm(v.x * 1.6 + semilla, v.y * 1.6, v.z * 1.6, 4), cr = Math.abs(fbm(v.x * 2.1 + semilla * 3, v.y * 2.1 + 9, v.z * 2.1, 3) - .44), gr = Math.max(0, 1 - cr / .035) * grietas;
    const crater = Math.max(0, .5 - ruido(v.x * 2.6 + 5, v.y * 2.6 + semilla, v.z * 2.6)) * .35; v.multiplyScalar(r * (.72 + f * .62 - crater - gr * .05)); q.setXYZ(i, v.x, v.y, v.z);
    c.copy(b).lerp(a, f * 1.3); if (gr > 0) c.lerp(new Color('#ff5a12'), gr); cs.set([c.r, c.g, c.b], i * 3); gs[i] = gr * 3.2;
  }
  g.setAttribute('color', new THREE.BufferAttribute(cs, 3)); g.setAttribute('g', new THREE.BufferAttribute(gs, 1)); g.computeVertexNormals(); return g;
}
const perfil = pts => new THREE.LatheGeometry(pts.map(p => new THREE.Vector2(...p)), 32);
export const enemigos = {
  meteoro: () => rocaLava(2.8, 7, 1), roca: () => rocaLava(5.4, 12, 8), titan: () => rocaLava(18, 24, 21),
  cohete() { const p = new Pieza(); p.cil(.62, .7, 3.6, '#b8bfc5', [0, 0, 0]); p.cono(.62, 1.6, '#d02a1c', [0, 2.6, 0], [], .25); p.cil(.72, .72, .4, '#d02a1c', [0, .9, 0], [], .3); for (let k = 0; k < 4; k++) p.caja(1.3, 1.3, .12, '#8e1f17', [Math.cos(k * 1.571) * .95, -1.5, Math.sin(k * 1.571) * .95], [0, -k * 1.571, 0]); p.cil(.5, .35, .5, '#ffb040', [0, -2, 0], [], 4); return p.fin(); },
  multiple() { const p = new Pieza(); p.cil(1.15, .8, 2.6, '#6d5a86', [0, -.6, 0]); for (let k = 0; k < 3; k++) { const a = k * 2.094, x = Math.cos(a) * .8, z = Math.sin(a) * .8; p.cil(.55, .55, 2, '#c9c2d6', [x, 1.5, z]); p.cono(.55, 1.3, '#ffb000', [x, 3.1, z], [], .8); } p.toro(1.2, .18, '#ffb000', [0, .4, 0], [Math.PI / 2, 0, 0], 2); for (let k = 0; k < 3; k++) p.caja(1.5, 1.4, .14, '#4a3c60', [Math.cos(k * 2.094) * 1.2, -1.5, Math.sin(k * 2.094) * 1.2], [0, -k * 2.094, 0]); p.cil(.6, .4, .5, '#ffb040', [0, -2.2, 0], [], 4); return p.fin(); },
  dron() { const p = new Pieza(); p.add(new THREE.OctahedronGeometry(1.5, 1), '#3c464e', [], [], 0, [1.1, .7, 1.1]); p.esf(.62, '#ff2a1a', [0, -.15, 1.15], 4); p.toro(.85, .12, '#8c969d', [0, -.15, 1.05], [], 0); for (let k = 0; k < 4; k++) { const a = k * 1.571 + .785, x = Math.cos(a) * 2.5, z = Math.sin(a) * 2.5; p.caja(2.6, .28, .4, '#56626b', [x * .55, .1, z * .55], [0, -a, 0]); p.toro(1.05, .15, '#2a3238', [x, .3, z], [Math.PI / 2, 0, 0]); p.cil(.95, .95, .05, '#ff7a3a', [x, .35, z], [], .55, 18); } for (const s of [-1, 1]) p.caja(.24, 1.4, .24, '#2a3238', [s * .8, -1, 0], [0, 0, s * .3]); return p.fin(); },
  bombardero() {
    const s = new THREE.Shape(); [[7, 0], [1, 2.2], [-4.5, 7], [-6, 6.6], [-3.6, 1.8], [-5.4, 0], [-3.6, -1.8], [-6, -6.6], [-4.5, -7], [1, -2.2]].forEach((q, i) => s[i ? 'lineTo' : 'moveTo'](...q)); // nariz hacia +x
    const g = new THREE.ExtrudeGeometry(s, { depth: .5, bevelEnabled: true, bevelThickness: .55, bevelSize: .5, bevelSegments: 1 }); g.rotateX(-Math.PI / 2); const p = new Pieza(); p.add(g, '#39434b', [0, -.3, 0]); p.esf(1.3, '#1d262c', [1.6, .7, 0], 0, [2, .7, .8]); p.caja(1.4, .14, .5, '#ff8a2a', [3.3, 1, 0], [], 2); for (const z of [-2.6, 2.6]) { p.cil(.75, .85, 3.4, '#4c5860', [-2.4, .5, z], [0, 0, Math.PI / 2]); p.cil(.6, .5, .3, '#ffa040', [-4.2, .5, z], [0, 0, Math.PI / 2], 4.5); } for (const z of [-6.6, 6.6]) p.esf(.3, '#ff2a1a', [-4.8, .2, z], 5); p.caja(2.4, .3, 1.5, '#ff5a1e', [-.4, -.9, 0], [], 1.4); return p.fin();
  },
  kamikaze() { const p = new Pieza(); p.cono(.9, 4.4, '#54306e', [0, 1, 0], [], .1, 6); p.cono(.9, 1.6, '#3a204e', [0, -2, 0], [Math.PI, 0, 0], 0, 6); for (let k = 0; k < 3; k++) { const a = k * 2.094, g = new THREE.ConeGeometry(.5, 3.6, 4); g.scale(1, 1, .3); p.add(g, '#8a46b8', [Math.cos(a) * 1.3, -1, Math.sin(a) * 1.3], [0, -a, .32], .25); } p.esf(.62, '#e04aff', [0, -.5, .5], 3.5); p.toro(1.2, .12, '#e04aff', [0, -.5, 0], [Math.PI / 2, 0, 0], 2.4); return p.fin(); },
  cristal() { const p = new Pieza(); p.add(new THREE.OctahedronGeometry(2, 0), '#7fe3ff', [], [], .5, [.8, 1.35, .8]); for (let k = 0; k < 5; k++) { const a = k * 1.257; p.add(new THREE.OctahedronGeometry(.8, 0), '#3fb4e0', [Math.cos(a) * 1.5, azar(-.8, .8), Math.sin(a) * 1.5], [0, a, .5], .5, [.5, 1.6, .5]); } return p.fin(); },
  ovni() { const p = new Pieza(); p.add(perfil([[0, -1.3], [1.6, -1.2], [2.6, -.6], [5.2, -.05], [5.3, .2], [2.8, .75], [1.9, 1.1], [0, 1.15]]), '#7f8c95'); p.esf(1.8, '#8dffb0', [0, .9, 0], .7, [1, .85, 1], 20); for (let k = 0; k < 12; k++) { const a = k / 12 * 6.283; p.esf(.28, k % 2 ? '#7dff9a' : '#f4ffb0', [Math.cos(a) * 4.5, .12, Math.sin(a) * 4.5], 3.5, [1, 1, 1], 8); } p.cil(1.3, .8, .4, '#8dffb0', [0, -1.4, 0], [], 3); p.toro(3.1, .12, '#333d44', [0, .62, 0], [Math.PI / 2, 0, 0]); return p.fin(); },
  bomba() { const p = new Pieza(); p.esf(.95, '#3b2420', [0, 0, 0], 0, [.85, 1.25, .85], 12); p.toro(.85, .12, '#ff5a1e', [0, .1, 0], [Math.PI / 2, 0, 0], 3, 14); for (let k = 0; k < 4; k++) p.caja(.9, .7, .1, '#6c3a2c', [Math.cos(k * 1.571) * .5, -1.3, Math.sin(k * 1.571) * .5], [0, -k * 1.571, 0]); return p.fin(); },
  plasma() { const p = new Pieza(); p.esf(.85, '#7dff9a', [0, 0, 0], 3.4); p.toro(1.35, .1, '#7dff9a', [0, 0, 0], [1, 0, 0], 2, 18); return p.fin(); },
  nodriza() {
    const p = new Pieza(), c1 = '#4a5560', c2 = '#2c353c'; p.add(perfil([[0, -5], [3, -4.6], [6.5, -2.5], [9.5, 0], [9, 1.2], [5, 3.2], [3, 5.5], [0, 6]]), c1, [], [], 0, [1, 1, .8]);
    for (const s of [-1, 1]) { p.caja(18, 2.6, 7, c1, [s * 14, .4, 0], [0, 0, s * .06]); p.caja(16, 1, 9, c2, [s * 14, 1.6, 0], [0, 0, s * .06]); p.add(new THREE.ConeGeometry(4, 9, 6), c2, [s * 26, 1, 0], [0, 0, -s * 1.571], 0, [1, 1, .9]); p.cil(2.6, 1.9, 4.5, c2, [s * 13, -2.6, 0], [], 0, 10); p.cil(1.7, 1.4, .5, '#ff5a1e', [s * 13, -5, 0], [], 4); p.cil(1.5, 1, 3, c2, [s * 21, -1.6, 0], [], 0, 8); p.cil(.9, .8, .4, '#ff5a1e', [s * 21, -3.2, 0], [], 4); for (let k = 0; k < 7; k++) p.caja(1, .45, .1, '#ffb45a', [s * (8 + k * 2), .5 + k * .12, 3.56], [], azar(.8, 3)); p.caja(.3, 7, .3, '#707d87', [s * 8, 6, -1], [0, 0, -s * .25]); p.esf(.4, '#ff2a1a', [s * 8.9, 9.5, -1], 5); for (let k = 0; k < 3; k++) p.caja(1.6, 1.8, 2.4, '#3b464f', [s * (10 + k * 5), 2.9, -.5]); p.caja(15, .18, .2, '#ff5a1e', [s * 14.5, -.75, 3.56], [0, 0, s * .06], 2.5); }
    p.toro(7.6, .35, '#ff7a2a', [0, -.9, 0], [Math.PI / 2, 0, 0], 1.6, 40); p.esf(2.6, '#ff3a14', [0, -4.4, .5], 3.2); p.toro(3.3, .5, '#1b2227', [0, -4, .4], [Math.PI / 2, 0, 0], 0); for (let k = 0; k < 10; k++) { const a = k / 10 * 3.1416; p.caja(.9, .5, .2, '#ffc070', [Math.cos(a) * 6, 2.2, Math.sin(a) * 4.9], [0, 1.571 - a, 0], 2.4); } p.cil(1.2, 2, 3, c2, [0, 7, 0], [], 0, 8); p.esf(.9, '#ffb000', [0, 8.9, 0], 2.5); return p.fin();
  },
  leviatan() { const p = new Pieza(); p.esf(4, '#2f5a52', [0, 0, 0], 0, [1.35, .9, 1]); for (const s of [-1, 1]) { p.add(new THREE.ConeGeometry(1.7, 8, 6), '#1f3d3a', [4.6, s * 1.5, 0], [0, 0, -1.571 + s * .16], 0, [1, 1, 1.5]); p.esf(.8, '#c6ff4a', [2.9, 1.5, s * 2.6], 5); for (let k = 0; k < 4; k++) p.cono(.28, 1.4, '#e8e2c8', [4 + k * 1.1, s * .5, 1.1 - (k % 2) * 2.2], [0, 0, s > 0 ? Math.PI : 0], .2, 5); p.cono(.8, 5, '#4f8a7c', [-3, 3, s * 1.8], [s * .3, 0, 1], .1, 5); } p.esf(1.6, '#7dff9a', [4, 0, 0], 2.4, [1.6, .4, 1]); return p.fin(); },
  segmento() { const p = new Pieza(); p.esf(3.5, '#2a504a', [0, 0, 0], 0, [1.05, 1, 1]); p.toro(3.3, .5, '#16302d', [0, 0, 0], [0, 1.571, 0], 0); p.toro(3.5, .2, '#7dff9a', [.9, 0, 0], [0, 1.571, 0], 2.6, 30); for (let k = 0; k < 5; k++) { const a = k / 5 * 6.283 + .3; p.cono(.6, 2.8, '#4f8a7c', [0, Math.cos(a) * 4, Math.sin(a) * 4], [a, 0, 0], .1, 5); } return p.fin(); },
};
export const capsula = () => { const p = new Pieza(); p.cil(1.3, 1.3, 1.6, '#e8edf0', [0, 0, 0], [0, 0, Math.PI / 2]); for (const s of [-1, 1]) p.esf(1.3, '#ffffff', [s * .8, 0, 0], 1.3); p.toro(1.35, .16, '#ffffff', [0, 0, 0], [0, 1.571, 0], 3); p.add(new THREE.SphereGeometry(3.2, 18, 8, 0, 6.283, 0, 1.2), '#f4aa00', [0, 3.8, 0], [], .35, [1, .8, 1]); for (const s of [-1, 1]) p.cil(.04, .04, 4.4, '#ddd', [s * 1.5, 3, 0], [0, 0, -s * .66], 0, 4); return p.fin(); };
export const misil = () => { const p = new Pieza(); p.cil(.42, .5, 2.8, '#dfe6ea', [0, 0, 0]); p.cono(.42, 1.1, '#f4aa00', [0, 1.95, 0], [], .7); for (let k = 0; k < 4; k++) p.caja(.9, .9, .1, '#0098aa', [Math.cos(k * 1.571) * .6, -1.1, Math.sin(k * 1.571) * .6], [0, -k * 1.571, 0], .6); p.cil(.35, .25, .4, '#a8f0ff', [0, -1.6, 0], [], 5); return p.fin(); };
