// Dibuja la arena: edificios con fachadas generadas, estación, tren, molinos y cielo de atardecer.
import * as THREE from 'three';
import { TRACK, LIM } from './map.js';
import { TRAIN } from './match.js';

const tex = (w, h, draw, rep) => {
  const c = document.createElement('canvas'); c.width = w; c.height = h; draw(c.getContext('2d'), w, h);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4;
  if (rep) { t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(...rep); } return t;
};
const shade = (hex, k) => '#' + new THREE.Color(hex).multiplyScalar(k).getHexString();
const noise = (g, w, h, n, a) => { for (let i = 0; i < n; i++) { g.fillStyle = `rgba(${Math.random() < 0.5 ? '0,0,0' : '255,240,220'},${Math.random() * a})`; const s = 1 + Math.random() * 3; g.fillRect(Math.random() * w, Math.random() * h, s, s); } };
const FONT = '"Barlow Condensed", sans-serif';

function facade(b, w, h, front) {
  const S = 40, W = Math.min(1024, Math.round(w * S)), H = Math.round(h * S * W / (w * S)), u = W / w;
  return tex(W, H, g => {
    g.fillStyle = b.c; g.fillRect(0, 0, W, H);
    const gr = g.createLinearGradient(0, 0, 0, H); gr.addColorStop(0, 'rgba(255,235,200,.10)'); gr.addColorStop(1, 'rgba(30,15,10,.32)'); g.fillStyle = gr; g.fillRect(0, 0, W, H);
    noise(g, W, H, W * H / 700, 0.09);
    g.fillStyle = shade(b.c, 0.62); g.fillRect(0, H - 0.6 * u, W, 0.6 * u); g.fillStyle = shade(b.c, 0.78); g.fillRect(0, 0, W, 0.35 * u);
    const win = (x, y, ww, hh) => {
      g.fillStyle = shade(b.c, 0.55); g.fillRect((x - 0.1) * u, H - (y + hh + 0.1) * u, (ww + 0.2) * u, (hh + 0.2) * u);
      const lit = Math.random() < 0.4; g.fillStyle = lit ? '#f2c477' : '#34444c'; g.fillRect(x * u, H - (y + hh) * u, ww * u, hh * u);
      g.fillStyle = shade(b.c, 0.5); g.fillRect((x + ww / 2 - 0.03) * u, H - (y + hh) * u, 0.06 * u, hh * u);
    };
    const n = Math.max(1, Math.floor(w / 2.6)), gap = w / n;
    const first = front ? 4.6 : 1.4;
    for (let y = first; y + 1.7 < h; y += 2.9) for (let i = 0; i < n; i++) win(gap * (i + 0.5) - 0.55, y, 1.1, 1.4);
    if (front) {
      if (b.teatro) { // pilastras y puertas
        g.fillStyle = shade(b.c, 1.12); for (let i = 0; i <= 6; i++) g.fillRect((i * (w - 0.7) / 6) * u, 0, 0.7 * u, H);
        g.fillStyle = '#4b1f1b'; for (let i = 0; i < 3; i++) g.fillRect((w / 2 - 4 + i * 2.9) * u, H - 3 * u, 2.2 * u, 3 * u);
      } else { // vitrinas y puerta
        for (let i = 0; i < n; i++) { const x = gap * i + 0.25; g.fillStyle = i === n >> 1 ? '#3b2a22' : '#e0b36b'; g.fillRect(x * u, H - 2.7 * u, (gap - 0.5) * u, (i === n >> 1 ? 2.7 : 2.1) * u); g.fillStyle = 'rgba(40,25,15,.35)'; if (i !== n >> 1) for (let k = 0; k < 4; k++) g.fillRect((x + 0.15 + k * (gap - 0.8) / 4) * u, H - (1.2 + Math.random() * 0.5) * u, 0.3 * u, 0.7 * u); }
      }
      const sy = b.teatro ? 6.2 : 3.75; // alto del letrero
      g.fillStyle = b.teatro ? '#7d2f28' : '#20282c'; g.fillRect(0.4 * u, H - (sy + 0.45) * u, W - 0.8 * u, 0.95 * u);
      let fs = 0.82 * u; g.font = `800 ${fs}px ${FONT}`; const mw = W - 1.2 * u, tw = g.measureText(b.sign).width; if (tw > mw) { fs *= mw / tw; g.font = `800 ${fs}px ${FONT}`; }
      g.fillStyle = '#f7e6c1'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(b.sign, W / 2, H - sy * u + fs * 0.04);
    }
  });
}

export function buildScene(map) {
  const scene = new THREE.Scene(); scene.fog = new THREE.Fog('#d99a72', 70, 230);
  const mats = {}, M = (c, r = 0.9) => mats[c + r] ||= new THREE.MeshStandardMaterial({ color: c, roughness: r });
  const G = new THREE.BoxGeometry(1, 1, 1);
  const mesh = (geo, mat, x, y, z, parent = scene) => { const m = new THREE.Mesh(geo, mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; parent.add(m); return m; };
  const box = (x, y, z, w, h, d, mat, parent) => { const m = mesh(G, mat, x, y, z, parent); m.scale.set(w, h, d); return m; };
  const cyl = (x, y, z, r0, r1, h, mat, parent, seg = 12) => mesh(new THREE.CylinderGeometry(r0, r1, h, seg), mat, x, y, z, parent);

  // Cielo
  const sun = new THREE.Vector3(-0.72, 0.42, 0.42).normalize();
  scene.add(new THREE.Mesh(new THREE.SphereGeometry(400, 32, 16), new THREE.ShaderMaterial({
    side: THREE.BackSide, depthWrite: false, fog: false, uniforms: { s: { value: sun } },
    vertexShader: 'varying vec3 p; void main(){ p=position; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); }',
    fragmentShader: `varying vec3 p; uniform vec3 s; void main(){ vec3 d=normalize(p); float h=max(d.y,0.);
      vec3 c=mix(vec3(.93,.52,.28),vec3(.62,.38,.42),smoothstep(0.,.25,h)); c=mix(c,vec3(.16,.22,.36),smoothstep(.15,.75,h));
      float k=max(dot(d,s),0.); c+=vec3(1.,.62,.3)*(pow(k,6.)*.28+pow(k,420.)*2.);
      float b=sin(d.x*9.+d.y*40.)*sin(d.z*7.-d.y*55.); c+=vec3(.35,.17,.1)*smoothstep(.35,1.,b)*smoothstep(.02,.12,h)*(1.-smoothstep(.3,.5,h));
      gl_FragColor=vec4(pow(c,vec3(1.6)),1.); 
      #include <colorspace_fragment>
    }` })));
  scene.add(new THREE.HemisphereLight('#b9c4dc', '#7a5a45', 2.1));
  const L = new THREE.DirectionalLight('#ffc58c', 3.1); L.position.copy(sun).multiplyScalar(90); L.castShadow = true;
  Object.assign(L.shadow.camera, { left: -60, right: 60, top: 55, bottom: -50, near: 10, far: 190 }); L.shadow.mapSize.set(2048, 2048); L.shadow.bias = -0.0004; L.shadow.normalBias = 0.06; scene.add(L);

  // Cerros
  for (const [n, c, r, hh] of [[26, '#6e5650', 210, 34], [22, '#8c6655', 170, 20]]) for (let i = 0; i < n; i++) {
    const a = i / n * Math.PI * 2, m = new THREE.Mesh(new THREE.ConeGeometry(38, hh * (0.7 + 0.5 * Math.abs(Math.sin(i * 2.3))), 7), M(c, 1)); m.position.set(Math.cos(a) * r, 4, Math.sin(a) * r); m.rotation.y = i; scene.add(m);
  }

  // Suelos
  const ground = (x0, z0, x1, z1, y, t) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(x1 - x0, z1 - z0), new THREE.MeshStandardMaterial({ map: t, roughness: 1 })); m.rotation.x = -Math.PI / 2; m.position.set((x0 + x1) / 2, y, (z0 + z1) / 2); m.receiveShadow = true; scene.add(m); };
  const pave = tex(256, 256, (g, w) => { g.fillStyle = '#a08c7a'; g.fillRect(0, 0, w, w); for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) { g.fillStyle = `rgba(${(i + j) % 2 ? '60,45,38' : '255,235,210'},.10)`; g.fillRect(i * 64 + 1, j * 64 + 1, 62, 62); } noise(g, w, w, 900, 0.12); }, [21, 16.5]);
  ground(LIM.x0, LIM.z0, LIM.x1, LIM.z1, 0, pave);
  ground(LIM.x0, -6, LIM.x1, 6, 0.012, tex(1024, 256, (g, w, h) => { g.fillStyle = '#4a4848'; g.fillRect(0, 0, w, h); noise(g, w, h, 5000, 0.12); g.fillStyle = '#d9b25a'; for (let i = 0; i < 14; i++) g.fillRect(i * 74, h / 2 - 3, 44, 6); g.fillStyle = '#cfc6b8'; g.fillRect(0, 5, w, 4); g.fillRect(0, h - 9, w, 4); for (const cx of [330, 860]) for (let k = 0; k < 7; k++) g.fillRect(cx, 18 + k * 33, 46, 18); }));
  ground(LIM.x0, 26, LIM.x1, 32, 0.012, tex(1024, 128, (g, w, h) => { g.fillStyle = '#6b5d53'; g.fillRect(0, 0, w, h); noise(g, w, h, 9000, 0.3); }));
  ground(24, -30, 42, -7, 0.012, tex(512, 512, (g, w) => { g.fillStyle = '#7f7a4d'; g.fillRect(0, 0, w, w); noise(g, w, w, 7000, 0.16); g.fillStyle = '#b79c7c'; g.fillRect(200, 0, 100, w); g.fillRect(0, 205, w, 90); g.beginPath(); g.arc(262, 278, 125, 0, 7); g.fill(); }));
  const zr = (TRACK.z0 + TRACK.z1) / 2, tie = new THREE.InstancedMesh(G, M('#54402f'), 84), m4 = new THREE.Matrix4();
  for (let i = 0; i < 84; i++) tie.setMatrixAt(i, m4.makeScale(0.28, 0.1, 2.7).setPosition(LIM.x0 + i + 0.5, 0.04, zr)); tie.receiveShadow = true; scene.add(tie);
  for (const o of [-0.84, 0.84]) box(0, 0.13, zr + o, 84, 0.12, 0.09, M('#9aa0a3', 0.35));
  for (const x of [-42, 42]) box(x, 2.4, zr, 0.1, 4.8, 4.6, M('#15110f')); // portales del túnel

  const spin = [];
  for (const b of map.boxes) {
    if (b.bound) continue;
    const [x0, y0, z0] = b.min, [x1, y1, z1] = b.max, w = x1 - x0, h = y1 - y0, d = z1 - z0, x = (x0 + x1) / 2, y = (y0 + y1) / 2, z = (z0 + z1) / 2;
    switch (b.kind) {
      case 'edificio': case 'estacion': {
        const T = (ww, f) => new THREE.MeshStandardMaterial({ map: facade(b, ww, h, f), roughness: 0.95 }), top = M(shade(b.c, 0.5));
        box(x, y, z, w, h, d, [T(d), T(d), top, top, T(w, b.side === 's'), T(w, b.side === 'n')]);
        for (const [cx, cz, cw, cd] of [[x, z0, w, 0.24], [x, z1, w, 0.24], [x0, z, 0.24, d], [x1, z, 0.24, d]]) box(cx, y1 - 0.09, cz, cw + 0.2, 0.2, cd, M(shade(b.c, 0.72)));
        break;
      }
      case 'borde': {
        const long = Math.max(w, d), t = facade({ c: b.c }, 14, h), t2 = t.clone(); t2.wrapS = THREE.RepeatWrapping; t2.repeat.set(long / 14, 1);
        const s = b.muro ? M(b.c) : new THREE.MeshStandardMaterial({ map: t2, roughness: 1 }), c = M(shade(b.c, 0.6)); box(x, y, z, w, h, d, w > d ? [c, c, c, c, s, s] : [s, s, c, c, c, c]); break;
      }
      case 'micro': {
        const c = b.c || '#d2922a', g = M('#26333a', 0.25); box(x, 1.7, z, w, 2.6, d, M(c, 0.5)); box(x, 2.15, z, w - 0.8, 0.95, d + 0.03, g); box(x, 2.1, z, w + 0.03, 1.2, d - 0.4, g); box(x, 0.8, z, w + 0.02, 0.28, d + 0.04, M('#e8dfca', 0.5));
        for (const wx of [x0 + 1.8, x1 - 1.8]) for (const wz of [z0 + 0.1, z1 - 0.1]) cyl(wx, 0.48, wz, 0.48, 0.48, 0.3, M('#1a1a1a')).rotation.x = Math.PI / 2; break;
      }
      case 'colectivo': {
        const c = M('#17191b', 0.35), g = M('#50626a', 0.2); box(x, 0.62, z, w, 0.62, d, c); box(x - 0.1, 1.12, z, w * 0.52, 0.46, d - 0.24, g); box(x - 0.1, 1.33, z, w * 0.46, 0.06, d - 0.3, c); box(x - 0.1, 1.45, z, 0.3, 0.2, 0.9, M('#f2c23a'));
        for (const wx of [x0 + 0.8, x1 - 0.8]) for (const wz of [z0 + 0.05, z1 - 0.05]) cyl(wx, 0.33, wz, 0.33, 0.33, 0.2, M('#0e0e0e')).rotation.x = Math.PI / 2; break;
      }
      case 'kiosco': box(x, y, z, w, h, d, M('#2f6b62')); box(x, h - 0.2, z, w + 0.7, 0.14, d + 0.7, M('#e0c184')); box(x, 1.5, z, w + 0.03, 0.9, d + 0.03, M('#d8a75c')); break;
      case 'puesto': box(x, y, z, w, h, d, M('#6f4e35')); for (let i = 0; i < 9; i++) box(x0 + 0.25 + i * 0.31, 1.07, z + Math.sin(i * 5) * 0.4, 0.26, 0.16, 0.3, M(['#c8452f', '#e59b2f', '#6f9440'][i % 3])); break;
      case 'toldo': box(x, y, z, w, h, d, M('#c4573a')); for (const px of [x0 + 0.2, x1 - 0.2]) box(px, 1.3, z, 0.07, 2.6, 0.07, M('#888')); break;
      case 'pileta': cyl(x, 0.35, z, 2.6, 2.7, 0.7, M('#b8a790'), scene, 28); cyl(x, 0.68, z, 2.3, 2.3, 0.08, M('#4f8b95', 0.1), scene, 28); break;
      case 'pileta2': cyl(x, y, z, 0.25, 0.4, h, M('#b8a790')); cyl(x, y1, z, 0.85, 0.3, 0.3, M('#b8a790')); break;
      case 'arbol': cyl(x, 1.8, z, 0.16, 0.25, 3.6, M('#5a4230')); for (const [a, bb, c, r] of [[0, 4.4, 0, 1.7], [0.9, 3.8, 0.4, 1.2], [-0.8, 4, -0.5, 1.25]]) mesh(new THREE.IcosahedronGeometry(r, 1), M('#5f7040', 1), x + a, bb, z + c); break;
      case 'molino': { // molino de viento metálico
        const s = M('#8b8f8e', 0.5); for (const [a, c] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) { const p = box(x + a * 0.42, y, z + c * 0.42, 0.11, h, 0.11, s); p.rotation.set(-c * 0.035, 0, a * 0.035); }
        for (let i = 0; i < h; i += 1.4) { box(x, y0 + i + 0.4, z, 1.2, 0.07, 0.07, s); box(x, y0 + i + 0.9, z, 0.07, 0.07, 1.2, s); }
        const hub = new THREE.Group(); hub.position.set(x, y1 + 0.6, z + 0.9); scene.add(hub); cyl(0, 0, 0, 0.25, 0.25, 0.5, s, hub).rotation.x = Math.PI / 2;
        for (let i = 0; i < 16; i++) { const p = new THREE.Group(); p.rotation.z = i * Math.PI / 8; hub.add(p); const bl = box(0, 1.25, 0, 0.36, 1.7, 0.04, M(i % 2 ? '#c9c4b6' : '#b5483a'), p); bl.rotation.y = 0.5; }
        box(x, y1 + 0.6, z - 1.2, 0.05, 0.9, 1.6, M('#b5483a')); spin.push(hub); break;
      }
      case 'cajon': box(x, y, z, w, h, d, M('#9a7146')); for (const k of [0.08, h - 0.08]) box(x, k, z, w + 0.05, 0.13, d + 0.05, M('#6d4d2e')); break;
      default: box(x, y, z, w, h, d, M({ escalon: '#8f8478', cornisa: b.c, marquesina: b.c, techo: b.c, pasarela: '#80603f', anden: '#a59a8b', pilar: '#4d5a5e', banca: '#7a5535' }[b.kind] || '#999'));
    }
  }
  box(-2, 1.012, 25.35, 48, 0.02, 0.25, M('#e8b62e')); // franja del andén
  for (const f of map.deco) { cyl(f.x, 2.4, f.z, 0.05, 0.08, 4.8, M('#2b3234')); const l = mesh(new THREE.SphereGeometry(0.22, 12, 8), new THREE.MeshBasicMaterial({ color: '#ffdf9e' }), f.x, 4.9, f.z); l.castShadow = false; }
  // Guirnaldas sobre la avenida
  const bulbs = []; for (const gx of [-30, -9, 11.5, 27]) for (let i = 0; i <= 16; i++) { const k = i / 16; bulbs.push([gx + Math.sin(k * 3) * 0.3, 5.4 - Math.sin(k * Math.PI) * 1, -9 + 18 * k]); }
  const im = new THREE.InstancedMesh(new THREE.SphereGeometry(0.08, 6, 5), new THREE.MeshBasicMaterial({ color: '#ffd487' }), bulbs.length); bulbs.forEach((p, i) => im.setMatrixAt(i, m4.makeTranslation(...p))); scene.add(im);

  // Tren
  const train = new THREE.Group(); train.visible = false; scene.add(train);
  for (let i = 0; i < 2; i++) { const cx = 11 + i * 22; box(cx, 1.95, 0, 21.4, 2.9, 2.9, M('#dcdcd6', 0.4), train); box(cx, 2.4, 0, 20, 1, 2.94, M('#22303a', 0.2), train); box(cx, 0.95, 0, 21.42, 0.5, 2.95, M('#2b6aa0', 0.4), train); box(cx, 0.35, 0, 18, 0.4, 2, M('#1c1c1c'), train); }
  box(43.3, 2.3, 0, 0.9, 1.3, 2.5, M('#1c262c', 0.2), train); for (const s of [-1, 1]) box(43.75, 1.1, s, 0.1, 0.25, 0.4, new THREE.MeshBasicMaterial({ color: '#fff3cf' }), train);

  // Ítems: empanada (vida) y mote con huesillo (armadura)
  const items = map.items.map(it => {
    const g = new THREE.Group(); g.position.set(it.pos[0], it.pos[1] + 0.9, it.pos[2]); scene.add(g);
    if (it.kind === 'hp') { const m = mesh(new THREE.SphereGeometry(0.42, 16, 10, 0, Math.PI), M('#d99a45', 0.6), 0, 0, 0, g); m.scale.set(1, 1, 0.45); mesh(new THREE.TorusGeometry(0.41, 0.05, 6, 20), M('#a8692a'), 0, 0, 0, g); }
    else { cyl(0, 0, 0, 0.24, 0.18, 0.7, new THREE.MeshStandardMaterial({ color: '#d9822b', transparent: true, opacity: 0.85, roughness: 0.1 }), g); mesh(new THREE.SphereGeometry(0.13, 10, 8), M('#8a4a1f'), 0.03, 0.18, 0, g); cyl(0.1, 0.45, 0, 0.02, 0.02, 0.5, M('#f3ead6'), g); }
    const ring = mesh(new THREE.RingGeometry(0.55, 0.68, 28), new THREE.MeshBasicMaterial({ color: it.kind === 'hp' ? '#7fce7a' : '#6bb8e0', side: THREE.DoubleSide }), 0, -0.86, 0, g); ring.rotation.x = -Math.PI / 2; ring.castShadow = false; return g;
  });
  return { scene, light: L, update(match, t, dt) {
    for (const s of spin) s.rotation.z += dt * 1.1;
    items.forEach((g, i) => { g.visible = match.items[i].wait <= 0; g.rotation.y = t * 1.6; });
    train.visible = match.train.x !== null; if (train.visible) train.position.set(match.train.x, 0, zr);
  } };
}
