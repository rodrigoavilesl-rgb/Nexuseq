// Nucleo del juego: reglas puras, sin DOM ni render. Unidades: x en [-50,50], y desde el suelo (0) hacia arriba.
export const TORRES = [-44, 44];
export const EDIFICIOS = [
  { id: 'estacion',   x: -33.5, nombre: 'Estación',      perk: 'Misiles recargan +25%' },
  { id: 'parroquia',  x: -20,   nombre: 'Parroquia',     perk: 'Pulso Campana carga +50%' },
  { id: 'cerveceria', x: -6.7,  nombre: 'Ex Cervecería', perk: 'Cañón se enfría +30%' },
  { id: 'hospital',   x: 6.7,   nombre: 'Hospital',      perk: 'Repara 1 punto por oleada' },
  { id: 'tomates',    x: 20,    nombre: 'Invernaderos',  perk: 'Créditos +30%' },
  { id: 'energia',    x: 33.5,  nombre: 'Subestación',   perk: 'Láser y Tesla +30%' },
];
export const ARMAS = [
  { id: 'misil',   nombre: 'Misil',   ola: 1, max: 10,  regen: 1.7,  costo: 1,   cad: .26 },
  { id: 'canon',   nombre: 'Cañón',   ola: 1, max: 100, regen: 27,   costo: 2.7, cad: .066 },
  { id: 'racimo',  nombre: 'Racimo',  ola: 3, max: 3,   regen: .24,  costo: 1,   cad: .4 },
  { id: 'laser',   nombre: 'Láser',   ola: 4, max: 100, regen: 15,   costo: 34,  cad: 0 },
  { id: 'tesla',   nombre: 'Tesla',   ola: 6, max: 4,   regen: .34,  costo: 1,   cad: .28 },
  { id: 'agujero', nombre: 'Agujero', ola: 8, max: 1,   regen: .075, costo: 1,   cad: .5 },
];
export const MEJORAS = {
  ojiva:    { nombre: 'Ojiva',    desc: 'Explosiones 8% más grandes', base: 220, max: 6 },
  recarga:  { nombre: 'Recarga',  desc: 'Todas las armas recargan 12% más rápido', base: 240, max: 6 },
  potencia: { nombre: 'Potencia', desc: 'Daño +15% en todo el arsenal', base: 280, max: 6 },
  blindaje: { nombre: 'Blindaje', desc: '+1 resistencia máxima por edificio', base: 320, max: 3 },
};
// hp, radio, puntos, costo de presupuesto, oleada en que aparece, velocidad, dano al impactar
export const ENEMIGOS = {
  meteoro:   { hp: 2,   r: 3.2, pts: 50,   c: 1,   ola: 1, v: 15, d: 1, tam: .25 },
  cohete:    { hp: 1,   r: 2.4, pts: 60,   c: 1.2, ola: 1, v: 22, d: 1, tam: .2 },
  roca:      { hp: 6,   r: 6,   pts: 140,  c: 2.6, ola: 2, v: 11, d: 2, tam: .55 },
  dron:      { hp: 3,   r: 3.8,   pts: 130,  c: 2.2, ola: 3, v: 16, d: 1, tam: .3 },
  multiple:  { hp: 3,   r: 3.2, pts: 150,  c: 2.8, ola: 4, v: 14, d: 1, tam: .35 },
  bombardero:{ hp: 9,   r: 7.5,   pts: 320,  c: 4.5, ola: 5, v: 19, d: 0, tam: .7 },
  kamikaze:  { hp: 2,   r: 2.9, pts: 180,  c: 2.4, ola: 6, v: 24, d: 1, tam: .3 },
  cristal:   { hp: 3,   r: 4, pts: 210,  c: 3.2, ola: 7, v: 13, d: 2, tam: .4, esc: 5 },
  ovni:      { hp: 9,   r: 6,   pts: 420,  c: 5,   ola: 8, v: 12, d: 0, tam: .7, esc: 4 },
  bomba:     { hp: 1,   r: 1.9, pts: 25,   c: 0,   ola: 99, v: 20, d: 1, tam: .12 },
  plasma:    { hp: 1,   r: 2.1, pts: 30,   c: 0,   ola: 99, v: 15, d: 1, tam: .15 },
  nodriza:   { hp: 130, r: 9,   pts: 5000, c: 0,   ola: 99, v: 8,  d: 0, tam: 1, jefe: 'NODRIZA' },
  leviatan:  { hp: 150, r: 4.5, pts: 7000, c: 0,   ola: 99, v: 8,  d: 0, tam: 1, jefe: 'LEVIATÁN' },
  titan:     { hp: 190, r: 15,  pts: 9000, c: 0,   ola: 99, v: 2.6, d: 3, tam: 1, jefe: 'TITÁN' },
};
const JEFES = ['nodriza', 'leviatan', 'titan'];
const clamp = (v, a, b) => v < a ? a : v > b ? b : v;

export class Sim {
  constructor({ seed = 1, top = 240, guardado = null } = {}) {
    this.s = seed >>> 0 || 1; this.top = top; this.t = 0; this.ev = []; this.id = 1;
    this.estado = 'listo'; this.ola = 0; this.pts = 0; this.cred = 0; this.bajas = 0; this.maxCombo = 0;
    this.mej = { ojiva: 0, recarga: 0, potencia: 0, blindaje: 0 };
    this.edif = EDIFICIOS.map(e => ({ ...e, hp: 3, max: 3 }));
    this.torres = TORRES.map(x => ({ x, stun: 0, ang: Math.PI / 2 }));
    this.armas = ARMAS.map(a => ({ n: a.max, cd: 0, vacio: false }));
    this.arma = 0; this.pulso = 30; this.alt = 0;
    this.limpiar();
    if (guardado) {
      for (const k of ['ola', 'pts', 'cred', 'bajas', 'maxCombo', 'pulso']) this[k] = +guardado[k] || 0;
      Object.assign(this.mej, guardado.mej);
      guardado.hp.forEach((h, i) => { this.edif[i].max = 3 + this.mej.blindaje; this.edif[i].hp = h; });
    }
  }
  limpiar() {
    this.en = []; this.mis = []; this.bal = []; this.bl = []; this.cap = []; this.sing = []; this.cola = [];
    this.onda = null; this.combo = 0; this.comboT = 0; this.escudoT = 0; this.lentoT = 0; this.sobreT = 0;
    this.apunta = { on: false, x: 0, y: 60 }; this.rayo = null; this.jefe = null; this.finT = 0;
  }
  guardar() { return { ola: this.ola, pts: this.pts, cred: this.cred, bajas: this.bajas, maxCombo: this.maxCombo, pulso: this.pulso, mej: { ...this.mej }, hp: this.edif.map(e => e.hp) }; }
  rnd(a = 1, b) { this.s = (this.s + 0x6D2B79F5) >>> 0; let t = this.s; t = Math.imul(t ^ t >>> 15, t | 1); t ^= t + Math.imul(t ^ t >>> 7, t | 61); const r = ((t ^ t >>> 14) >>> 0) / 4294967296; return b === undefined ? r * a : a + r * (b - a); }
  emit(k, o = {}) { this.ev.push({ k, ...o }); }
  vivo(id) { return this.edif.some(e => e.id === id && e.hp > 0); }
  get esc() { return this.top / 150; } // el ritmo no depende del alto de pantalla
  get vel() { return this.esc * Math.min(3.4, 1.15 + (this.ola - 1) * .085); }
  get dano() { return 1 + this.mej.potencia * .15; }
  get radio() { return 1 + this.mej.ojiva * .08; }
  armaLista(i) { return this.ola >= ARMAS[i].ola; }

  // ---------------------------------------------------------------- oleadas
  siguienteOla() {
    this.limpiar(); this.ola++; this.estado = 'juego'; this.t0 = this.t;
    this.armas.forEach((a, i) => { a.n = ARMAS[i].max; a.vacio = false; a.cd = 0; });
    this.torres.forEach(t => t.stun = 0);
    const esJefe = this.ola % 5 === 0;
    let pres = (9 + this.ola * 4.5 + this.ola ** 2 * .55) * (esJefe ? .5 : 1), t = 1.6;
    const tipos = Object.entries(ENEMIGOS).filter(([, e]) => e.ola <= this.ola);
    const dur = 17 + Math.min(13, this.ola * .8), paso = dur / Math.max(6, pres / 2.1);
    const nuevo = tipos.find(([, e]) => e.ola === this.ola && this.ola > 1);
    if (nuevo) { this.cola.push({ t: 2.4, tipo: nuevo[0] }); pres -= nuevo[1].c; }
    while (pres > 0) {
      let peso = tipos.map(([, e]) => 1 / Math.sqrt(e.c)), s = this.rnd(peso.reduce((a, b) => a + b)), i = 0;
      while ((s -= peso[i]) > 0 && i < tipos.length - 1) i++;
      const [tipo, e] = tipos[i], lluvia = e.c < 1.5 && this.rnd() < .18 + this.ola * .012 ? 3 : 1;
      for (let k = 0; k < lluvia; k++) this.cola.push({ t: t + k * .22, tipo });
      pres -= e.c * lluvia; t += paso * this.rnd(.55, 1.45) * lluvia;
    }
    if (esJefe) this.cola.push({ t: 2.2, tipo: JEFES[(this.ola / 5 - 1) % 3] });
    this.cola.sort((a, b) => a.t - b.t);
    const arma = ARMAS.findIndex(a => a.ola === this.ola && this.ola > 1);
    this.emit('ola', { n: this.ola, jefe: esJefe, arma });
  }
  objetivo() {
    const v = this.edif.filter(e => e.hp > 0);
    if (!v.length || this.rnd() < .13) return TORRES[this.rnd() < .5 ? 0 : 1];
    return v[Math.floor(this.rnd(v.length))].x + this.rnd(-2.5, 2.5);
  }
  nace(tipo, o = {}) {
    const d = ENEMIGOS[tipo], esc = d.jefe ? 1 + Math.max(0, Math.floor((this.ola - 1) / 5)) * .38 : 1 + Math.max(0, this.ola - 4) * .1;
    const e = { id: this.id++, tipo, x: this.rnd(-46, 46), y: this.top + 6, vx: 0, vy: 0, r: d.r, hp: d.hp * esc, esc: (d.esc || 0) * esc, t: 0, t2: 0, aturd: 0, dor: 0, sem: this.rnd(), ...o };
    e.max = e.hp; e.escMax = e.esc;
    const v = d.v * this.vel * this.rnd(.88, 1.14);
    if (o.vx === undefined) {
      if (tipo === 'bombardero') { const l = this.rnd() < .5 ? -1 : 1; e.x = l * 72; e.y = this.top * this.rnd(.5, .78); e.vx = -l * v; e.t2 = .8; }
      else if (tipo === 'dron' || tipo === 'ovni') { e.ty = this.top * this.rnd(.5, .78); e.tx = e.x; e.vy = -v; e.t2 = this.rnd(1.5, 3); e.v = v; }
      else if (tipo === 'nodriza') { e.x = 0; e.y = this.top + 26; e.t2 = 3.5; e.t3 = 9; e.carga = 0; this.jefe = e; }
      else if (tipo === 'leviatan') { e.x = -60; e.y = this.top * .8; e.segs = []; e.hist = []; e.t2 = 3; this.jefe = e; }
      else if (tipo === 'titan') { e.x = 0; e.y = this.top + 18; e.vy = -d.v * this.esc; e.t2 = 3; this.jefe = e; }
      else {
        const tx = this.objetivo(), ang = Math.hypot(tx - e.x, e.y); e.vx = (tx - e.x) / ang * v; e.vy = -e.y / ang * v; e.v = v; e.tx = tx;
        if (tipo === 'multiple') e.corte = this.top * this.rnd(.45, .62);
      }
    }
    this.en.push(e);
    if (d.jefe) this.emit('jefe', { nombre: d.jefe, e });
    return e;
  }
  circulos(e) {
    if (e.tipo === 'nodriza') return [[e.x, e.y, 9], [e.x - 13, e.y, 6], [e.x + 13, e.y, 6], [e.x - 23, e.y + 1, 4], [e.x + 23, e.y + 1, 4]];
    if (e.tipo === 'leviatan') return [[e.x, e.y, 5.4], ...e.segs.map((s, i) => [s[0], s[1], 4.4 - i * .16])];
    return [[e.x, e.y, e.r]];
  }
  dist(e, x, y) { let m = 1e9; for (const c of this.circulos(e)) m = Math.min(m, Math.hypot(c[0] - x, c[1] - y) - c[2]); return m; }

  // ---------------------------------------------------------------- armas
  torre(x) {
    const ok = this.torres.filter(t => t.stun <= 0); if (!ok.length) return null;
    if (ok.length === 1) return ok[0];
    if (Math.abs(x) < 14) return ok[this.alt ^= 1];
    return x < 0 ? ok[0] : ok[1];
  }
  elegir(i) { if (!this.armaLista(i)) return false; this.arma = i; this.rayo = null; return true; }
  gastar(i) {
    const a = this.armas[i], d = ARMAS[i];
    if (a.cd > 0) return false;
    if (a.vacio || a.n < d.costo) { if (!this.sobreT) { a.cd = .25; if (d.max === 100) a.vacio = true; this.emit('vacio', { arma: i }); return false; } }
    if (!this.sobreT) a.n -= d.costo;
    a.cd = d.cad; return true;
  }
  // Toque inicial. Devuelve true si recogio una capsula.
  tocar(x, y) {
    if (this.estado !== 'juego') return false;
    const c = this.cap.find(c => Math.hypot(c.x - x, c.y - y) < 8);
    if (c) { this.recoger(c); return true; }
    this.apunta = { on: true, x, y: Math.max(7, y) }; this.disparar(true); return false;
  }
  mover(x, y) { this.apunta.x = x; this.apunta.y = Math.max(7, y); }
  soltar() { this.apunta.on = false; if (this.rayo) { this.rayo = null; this.emit('laserOff'); } }
  disparar(nuevo) {
    const i = this.arma, w = ARMAS[i].id, { x, y } = this.apunta;
    if (w === 'laser') return;
    if (!nuevo && (w === 'racimo' || w === 'agujero' || w === 'tesla')) return;
    if (w === 'misil' && !nuevo && this.armas[i].cd > 0) return;
    const t = this.torre(x); if (!t) { if (nuevo) this.emit('vacio', { arma: i }); return; }
    if (w === 'tesla' && !this.cerca(x, y, 34)) { if (nuevo) this.emit('vacio', { arma: i }); return; }
    if (nuevo && this.armas[i].cd > 0 && w !== 'canon') this.armas[i].cd = Math.min(this.armas[i].cd, 0);
    if (!this.gastar(i)) return;
    const ox = t.x, oy = 7.5, dx = x - ox, dy = y - oy, L = Math.hypot(dx, dy) || 1; t.ang = Math.atan2(dy, dx);
    if (w === 'canon') {
      for (const q of this.torres) {
        if (q.stun > 0) continue;
        const a = Math.atan2(y - oy, x - q.x) + this.rnd(-.018, .018); q.ang = a;
        this.bal.push({ x: q.x + Math.cos(a) * 5, y: oy + Math.sin(a) * 5, vx: Math.cos(a) * 340, vy: Math.sin(a) * 340, a, t: 0 });
        this.emit('canon', { x: q.x + Math.cos(a) * 6, y: oy + Math.sin(a) * 6, a });
      }
    } else if (w === 'tesla') this.tesla(t, x, y);
    else {
      const v = (w === 'misil' ? 165 : 120) * this.esc;
      this.mis.push({ id: this.id++, w, x: ox + dx / L * 4, y: oy + dy / L * 4, vx: dx / L * v, vy: dy / L * v, tx: x, ty: y, t: 0 });
      this.emit('misil', { w, x: ox, y: oy, a: t.ang });
    }
  }
  cerca(x, y, R, excl) {
    let m = R, r = null;
    for (const e of this.en) { if (excl?.has(e) || e.y > this.top + 4) continue; const d = this.dist(e, x, y); if (d < m) { m = d; r = e; } }
    return r;
  }
  tesla(t, x, y) {
    const pts = [[t.x, 7.5]], ya = new Set(); let px = x, py = y, R = 34;
    for (let k = 0; k < 6; k++) {
      const e = this.cerca(px, py, R, ya); if (!e) break;
      ya.add(e); px = e.x; py = e.y; R = 32; pts.push([px, py]); e.aturd = Math.max(e.aturd, ENEMIGOS[e.tipo].jefe ? .15 : .9);
    }
    this.emit('tesla', { pts }); for (const e of ya) this.herir(e, 4 * this.dano, 'tesla');
  }
  usarPulso() {
    if (this.estado !== 'juego' || this.pulso < 100) return false;
    this.pulso = 0; this.onda = { x: 0, y: 8, r: 0, hit: new Set() }; this.emit('pulso', {}); return true;
  }
  explotar(x, y, r, dmg, o = {}) {
    this.bl.push({ x, y, max: r, r: 0, t: 0, dur: o.dur || .55, dmg, hit: new Set(), cad: o.cad || 0 });
    this.emit('exp', { x, y, r, tam: o.tam ?? .4, tinte: o.tinte || 'fuego', propio: !!o.propio });
  }
  recoger(c) {
    this.cap.splice(this.cap.indexOf(c), 1);
    if (c.tipo === 'escudo') this.escudoT = 10; else if (c.tipo === 'tiempo') this.lentoT = 6;
    else if (c.tipo === 'arsenal') { this.sobreT = 6; this.armas.forEach((a, i) => { a.n = ARMAS[i].max; a.vacio = false; }); }
    else this.cred += 120;
    this.emit('bono', { tipo: c.tipo, x: c.x, y: c.y });
  }

  // ---------------------------------------------------------------- dano
  herir(e, d, causa = '') {
    if (e.muerto) return;
    if (e.tipo === 'nodriza' && e.carga > 0) { e.danoCarga += d; if (e.danoCarga > 14 * this.dano) { e.carga = 0; e.t3 = 8; this.emit('interrumpe', { x: e.x, y: e.y - 7 }); } }
    if (e.esc > 0) { e.esc -= d; e.dor = 1; this.emit('escudo', { x: e.x, y: e.y, roto: e.esc <= 0 }); if (e.esc <= 0) { e.hp += e.esc; e.esc = 0; } }
    else { e.hp -= d; e.dor = 1; if (causa === 'canon') this.emit('chispa', { x: e.x, y: e.y }); }
    if (e.hp <= 0) this.matar(e, causa);
  }
  matar(e, causa) {
    if (e.muerto) return; e.muerto = true; const d = ENEMIGOS[e.tipo];
    this.combo++; this.comboT = 1.5; this.maxCombo = Math.max(this.maxCombo, this.combo); this.bajas++;
    const mult = 1 + Math.min(7, Math.floor(this.combo / 4)), p = Math.round(d.pts * mult);
    this.pts += p; this.cred += Math.round(d.pts * .15 / (1 + this.ola * .09) * (this.vivo('tomates') ? 1.3 : 1));
    if (causa !== 'pulso') this.pulso = Math.min(100, this.pulso + (d.jefe ? 30 : (1.1 + d.c * .8) / (1 + this.ola * .14)) * (this.vivo('parroquia') ? 1.5 : 1));
    this.emit('baja', { tipo: e.tipo, x: e.x, y: e.y, vx: e.vx, vy: e.vy, p, mult, r: e.r, jefe: !!d.jefe, segs: e.segs });
    const tinte = { ovni: 'plasma', kamikaze: 'plasma', cristal: 'hielo', plasma: 'plasma', leviatan: 'plasma', dron: 'fuego' }[e.tipo] || 'fuego';
    if (d.jefe) { this.jefe = null; for (const o of this.en) if (o !== e && !o.muerto) this.herir(o, 99, 'jefe'); this.explotar(e.x, e.y, 34, 20, { tam: 1, tinte, dur: 1 }); }
    else this.explotar(e.x, e.y, (e.r * 1.15 + 1.6) * (1 + (this.radio - 1) * .5), .9, { tam: d.tam, tinte, cad: 1 });
    if (e.tipo === 'roca') for (let k = 0; k < 3; k++) { const a = this.rnd(-2.5, -.64), v = 17 * this.vel; this.nace('meteoro', { x: e.x, y: e.y, vx: Math.cos(a) * v * .5, vy: Math.sin(a) * v, r: 2.4 }); }
    if (d.c >= 2 && !d.jefe && this.cap.length < 2 && this.rnd() < .13) this.cap.push({ x: clamp(e.x, -44, 44), y: e.y, t: 0, tipo: ['escudo', 'arsenal', 'tiempo', 'credito'][Math.floor(this.rnd(4))] });
  }
  impactar(e, x, y) {
    const d = ENEMIGOS[e.tipo]; e.muerto = true;
    if (this.escudoT > 0) { this.emit('domo', { x, y }); this.explotar(x, y, 4, 0, { tam: d.tam * .6, tinte: 'hielo' }); return; }
    this.emit('impacto', { x, y, tam: d.tam });
    if (e.tipo === 'titan') { this.jefe = null; this.edif.forEach(b => this.golpear(b, 3)); this.explotar(x, 6, 40, 0, { tam: 1, dur: 1 }); return; }
    this.explotar(x, Math.max(2, y), e.r * 1.6 + 3, 0, { tam: Math.max(.35, d.tam * 1.3), tinte: e.tipo === 'plasma' || e.tipo === 'kamikaze' ? 'plasma' : 'fuego' });
    const b = this.edif.find(b => Math.abs(b.x - x) < 6.8); if (b) this.golpear(b, d.d);
    const t = this.torres.find(t => Math.abs(t.x - x) < 5); if (t) { t.stun = 5; this.emit('torreOff', { x: t.x }); }
  }
  golpear(b, d) {
    if (b.hp <= 0) return; b.hp = Math.max(0, b.hp - d); this.combo = 0;
    this.emit(b.hp ? 'dano' : 'cae', { id: b.id, x: b.x, nombre: b.nombre, perk: b.perk });
  }

  // ---------------------------------------------------------------- paso de simulacion
  step(dt) {
    this.t += dt; if (this.estado !== 'juego') return;
    const de = dt * (this.lentoT > 0 ? .38 : 1);
    for (const k of ['escudoT', 'lentoT', 'sobreT']) this[k] = Math.max(0, this[k] - dt);
    if (this.comboT > 0 && (this.comboT -= dt) <= 0) this.combo = 0;
    for (const t of this.torres) if (t.stun > 0 && (t.stun -= dt) <= 0) { t.stun = 0; this.emit('torreOn', { x: t.x }); }
    const rec = 1 + this.mej.recarga * .12, perk = [this.vivo('estacion') ? 1.25 : 1, this.vivo('cerveceria') ? 1.3 : 1, 1, this.vivo('energia') ? 1.3 : 1, this.vivo('energia') ? 1.3 : 1, 1];
    this.armas.forEach((a, i) => {
      const d = ARMAS[i]; a.cd -= dt; const usa = this.apunta.on && this.arma === i && d.max === 100 && !a.vacio;
      a.n = Math.min(d.max, a.n + d.regen * rec * perk[i] * dt * (usa ? .35 : 1)); if (a.vacio && a.n > 30) a.vacio = false;
    });
    while (this.cola.length && this.cola[0].t <= this.t - this.t0) this.nace(this.cola.shift().tipo);
    if (this.apunta.on) this.disparar(false);
    this.laser(dt);
    this.moverEnemigos(de); this.proyectiles(dt); this.explosiones(dt);
    for (let i = this.cap.length; i--;) { const c = this.cap[i]; c.t += dt; c.y -= 8.5 * this.esc * dt; c.x += Math.sin(c.t * 1.7) * 4 * dt; if (c.y < 3) this.cap.splice(i, 1); }
    this.en = this.en.filter(e => !e.muerto && !e.fuera);
    if (!this.edif.some(e => e.hp > 0)) { this.estado = 'fin'; this.soltar(); this.emit('fin'); return; }
    if (!this.cola.length && !this.en.length) { if ((this.finT += dt) > 1.7) this.terminarOla(); } else this.finT = 0;
  }
  terminarOla() {
    this.estado = 'taller'; this.soltar();
    const vivos = this.edif.filter(e => e.hp > 0), bono = vivos.length * 100 * Math.min(6, 1 + Math.floor(this.ola / 3));
    const cred = Math.round((60 + vivos.length * 22 + this.ola * 8) * (this.vivo('tomates') ? 1.3 : 1));
    this.pts += bono; this.cred += cred; let cura = null;
    if (this.vivo('hospital')) { const b = vivos.filter(e => e.hp < e.max).sort((a, b) => a.hp - b.hp)[0]; if (b) { b.hp++; cura = b.nombre; } }
    this.emit('olaFin', { n: this.ola, bono, cred, vivos: vivos.length, cura });
  }
  costo(k) {
    if (k === 'reparar') return this.edif.reduce((s, e) => s + (e.max - e.hp) * (e.hp > 0 ? 45 : 75), 0);
    const m = MEJORAS[k]; return this.mej[k] >= m.max ? Infinity : Math.round(m.base * (1 + this.mej[k] * .75));
  }
  comprar(k) {
    const c = this.costo(k); if (!(c > 0) || c > this.cred) return false; this.cred -= c;
    if (k === 'reparar') this.edif.forEach(e => e.hp = e.max);
    else { this.mej[k]++; if (k === 'blindaje') this.edif.forEach(e => { e.max++; if (e.hp > 0) e.hp++; }); }
    this.emit('compra', { k }); return true;
  }
  laser(dt) {
    const i = 3, a = this.armas[i], on = this.apunta.on && this.arma === i && !a.vacio && (a.n > 1 || this.sobreT > 0), { x, y } = this.apunta, t = on ? this.torre(x) : null;
    if (!on || !t) { if (this.rayo) { this.rayo = null; if (a.n <= 1) a.vacio = true; this.emit('laserOff'); } return; }
    if (!this.rayo) { this.emit('laserOn'); this.rayoT = t; }
    const q = this.rayoT.stun > 0 ? t : this.rayoT; if (!this.sobreT) a.n -= ARMAS[i].costo * dt;
    const an = Math.atan2(y - 7.5, x - q.x), c = Math.cos(an), s = Math.sin(an); q.ang = an; const puntos = [];
    for (const e of this.en) {
      if (e.muerto) continue; let toca = false;
      for (const [cx, cy, r] of this.circulos(e)) { const px = cx - q.x, py = cy - 7.5, al = px * c + py * s, d = Math.abs(px * s - py * c); if (al > 0 && d < r + 1.6) { toca = [cx, cy]; break; } }
      if (toca) { puntos.push(toca); this.herir(e, 15 * this.dano * dt, 'laser'); }
    }
    this.rayo = { x: q.x, y: 7.5, a: an, puntos };
  }
  moverEnemigos(dt) {
    for (const e of this.en) {
      if (e.muerto) continue;
      e.dor = Math.max(0, e.dor - dt * 6); if (e.aturd > 0) { e.aturd -= dt; if (!ENEMIGOS[e.tipo].jefe) continue; }
      e.t += dt; const T = e.tipo;
      if (T === 'dron') {
        if (Math.abs(e.x - e.tx) < 2 && Math.abs(e.y - e.ty) < 2) { e.tx = this.rnd(-42, 42); e.ty = clamp(e.ty - this.rnd(2, 10), 38, this.top * .8); }
        const dx = e.tx - e.x, dy = e.ty - e.y, L = Math.hypot(dx, dy) || 1; e.vx += (dx / L * e.v * 1.1 - e.vx) * 3 * dt; e.vy += (dy / L * e.v * 1.1 - e.vy) * 3 * dt;
        if ((e.t2 -= dt) < 0 && e.y < this.top * .9) { e.t2 = this.rnd(2.6, 4); this.tiro('bomba', e.x, e.y - 2, this.objetivo()); }
      } else if (T === 'ovni') {
        e.vx = Math.sin(e.t * 1.3 + e.sem * 6) * 9; e.vy = (e.ty - e.y) * 1.2;
        if ((e.t2 -= dt) < 0) { e.t2 = this.rnd(2.2, 3.2); this.tiro('plasma', e.x, e.y - 4, this.objetivo()); if (this.rnd() < .6) { const ox = e.x, oy = e.y; e.x = this.rnd(-38, 38); e.ty = this.top * this.rnd(.45, .78); e.y = e.ty; this.emit('salto', { x: ox, y: oy, x2: e.x, y2: e.y }); } }
      } else if (T === 'bombardero') {
        if ((e.t2 -= dt) < 0 && Math.abs(e.x) < 42) { e.t2 = Math.max(.5, .95 - this.ola * .012); this.tiro('bomba', e.x, e.y - 3, e.x + this.rnd(-9, 9) + e.vx * .4); }
        if (Math.abs(e.x) > 80) e.fuera = true;
      } else if (T === 'multiple') {
        if (e.y < e.corte) { e.muerto = true; this.emit('separa', { x: e.x, y: e.y }); const n = 3 + (this.ola > 9); for (let k = 0; k < n; k++) this.tiro('cohete', e.x + (k - (n - 1) / 2) * 3, e.y, this.objetivo()); continue; }
      } else if (T === 'kamikaze') {
        let ax = 0; for (const b of this.bl) { const dx = e.x - b.x, dy = e.y - b.y, d = Math.hypot(dx, dy); if (d < b.max + 10) ax += Math.sign(dx || 1) * 60; }
        for (const m of this.mis) if (Math.hypot(e.x - m.tx, e.y - m.ty) < 13) ax += Math.sign(e.x - m.tx || 1) * 34;
        const dx = e.tx - e.x, L = Math.hypot(dx, e.y) || 1; e.vx += ((dx / L * e.v) - e.vx) * 1.8 * dt + ax * dt; e.vy += (-e.v * Math.max(.5, e.y / L) - e.vy) * 2 * dt; e.vx = clamp(e.vx, -30, 30);
      } else if (T === 'nodriza') this.nodriza(e, dt);
      else if (T === 'leviatan') this.leviatan(e, dt);
      else if (T === 'titan') { e.vx = Math.sin(e.t * .4) * 3; if ((e.t2 -= dt) < 0) { e.t2 = this.rnd(1.3, 2.1); this.tiro('meteoro', e.x + this.rnd(-12, 12), e.y - 12, this.objetivo()); } if (e.t < 4) e.y -= 11 * dt; }
      e.x += e.vx * dt; e.y += e.vy * dt;
      if (Math.abs(e.x) > 58 && !['bombardero', 'leviatan'].includes(T)) e.x = Math.sign(e.x) * 58;
      if (this.escudoT > 0 && e.y < 20 - (e.x / 50) ** 2 * 11) { this.impactar(e, e.x, e.y); continue; }
      const suelo = T === 'titan' ? 16 : this.edif.some(b => b.hp > 0 && Math.abs(b.x - e.x) < 6) ? 7.5 : this.torres.some(t => Math.abs(t.x - e.x) < 4.5) ? 6 : 1.2;
      if (e.y < suelo && T !== 'leviatan') this.impactar(e, e.x, e.y);
    }
  }
  tiro(tipo, x, y, tx) { const v = ENEMIGOS[tipo].v * this.vel, L = Math.hypot(tx - x, y) || 1; return this.nace(tipo, { x, y, vx: (tx - x) / L * v, vy: -y / L * v, tx, v }); }
  nodriza(e, dt) {
    const ty = this.top * .6; e.vy = (ty - e.y) * .9; e.vx = e.carga > 0 ? 0 : Math.cos(e.t * .5) * 11;
    if (e.t < 2.5) return;
    if (e.carga > 0) {
      if ((e.carga -= dt) <= 0) {
        e.t3 = 9; const b = e.blanco; this.emit('rayoJefe', { x: e.x, y: e.y - 7, x2: b.x });
        if (this.escudoT > 0) this.emit('domo', { x: b.x, y: 16 }); else { this.golpear(b, 2); this.explotar(b.x, 5, 10, 0, { tam: .9, tinte: 'plasma' }); }
      }
      return;
    }
    if ((e.t3 -= dt) < 0) { const v = this.edif.filter(b => b.hp > 0); if (v.length) { e.carga = 2.6; e.danoCarga = 0; e.blanco = v[Math.floor(this.rnd(v.length))]; this.emit('cargaJefe', { nombre: e.blanco.nombre }); } }
    if ((e.t2 -= dt) < 0) {
      e.t2 = this.rnd(2, 3); const r = this.rnd();
      if (r < .6) for (const o of [-22, -8, 8, 22]) this.tiro('cohete', e.x + o, e.y - 5, this.objetivo());
      else if (this.en.filter(q => q.tipo === 'dron').length < 4) for (const o of [-14, 14]) this.nace('dron', { x: e.x + o, y: e.y - 5, vx: 0, vy: 0, tx: clamp(e.x + o * 2, -42, 42), ty: this.top * .6, v: 16 * this.vel, t2: 2 });
    }
  }
  leviatan(e, dt) {
    const a = e.t * .55, x = Math.sin(a) * 40, y = this.top * (.56 + .13 * Math.sin(a * 2.3)) - Math.min(16, e.t * .35);
    const k = Math.min(1, e.t / 2.5), nx = -60 + (x + 60) * k; e.vx = (nx - e.x) / dt * .999 || 0; e.vy = (y - e.y) * 2;
    e.hist.unshift([e.x, e.y]); if (e.hist.length > 400) e.hist.length = 400;
    const n = Math.max(2, Math.ceil(12 * e.hp / e.max)); if (e.segs.length > n && e.t > 3) { const s = e.segs[e.segs.length - 1]; this.explotar(s[0], s[1], 7, 0, { tam: .6, tinte: 'plasma' }); }
    e.segs = []; let acc = 0; // segmentos equiespaciados sobre la estela de la cabeza
    for (let i = 1; i < e.hist.length && e.segs.length < n; i++) { acc += Math.hypot(e.hist[i][0] - e.hist[i - 1][0], e.hist[i][1] - e.hist[i - 1][1]); if (acc > 6.2) { acc -= 6.2; e.segs.push(e.hist[i]); } }
    if ((e.t2 -= dt) < 0 && e.segs.length) { e.t2 = this.rnd(.7, 1.3); const s = e.segs[Math.floor(this.rnd(e.segs.length))]; if (Math.abs(s[0]) < 50) this.tiro('plasma', s[0], s[1] - 4, this.objetivo()); }
  }
  proyectiles(dt) {
    for (const m of this.mis) {
      m.t += dt; const L = Math.hypot(m.tx - m.x, m.ty - m.y), paso = Math.hypot(m.vx, m.vy) * dt;
      let fin = L <= paso; if (!fin) { m.x += m.vx * dt; m.y += m.vy * dt; if (this.en.some(e => !e.muerto && this.dist(e, m.x, m.y) < .6)) fin = true; } else { m.x = m.tx; m.y = m.ty; }
      if (!fin) continue; m.fin = true;
      if (m.w === 'misil') this.explotar(m.x, m.y, 9 * this.radio, 3 * this.dano, { tam: .5, propio: true });
      else if (m.w === 'racimo') { this.explotar(m.x, m.y, 9 * this.radio, 3 * this.dano, { tam: .6, propio: true }); for (let k = 0; k < 9; k++) { const a = k / 9 * 6.283 + this.rnd(.3), R = this.rnd(11, 19) * this.radio; (this.pend ||= []).push({ t: .1 + k * .045, x: m.x + Math.cos(a) * R, y: Math.max(8, m.y + Math.sin(a) * R) }); } }
      else if (m.w === 'agujero') { this.sing.push({ x: m.x, y: m.y, t: 0 }); this.emit('agujero', { x: m.x, y: m.y }); }
    }
    this.mis = this.mis.filter(m => !m.fin);
    if (this.pend?.length) { for (const p of this.pend) if ((p.t -= dt) <= 0) { this.explotar(p.x, p.y, 7.5 * this.radio, 2.5 * this.dano, { tam: .32, propio: true }); p.fin = true; } this.pend = this.pend.filter(p => !p.fin); }
    for (const b of this.bal) {
      b.t += dt; for (let k = 0; k < 3 && !b.fin; k++) {
        b.x += b.vx * dt / 3; b.y += b.vy * dt / 3;
        for (const e of this.en) if (!e.muerto && this.dist(e, b.x, b.y) < 1.3) { b.fin = true; this.emit('bala', { x: b.x, y: b.y }); this.herir(e, .55 * this.dano, 'canon'); break; }
      }
      if (b.y > this.top + 8 || Math.abs(b.x) > 85 || b.t > 1.5) b.fin = true;
    }
    this.bal = this.bal.filter(b => !b.fin);
    for (const s of this.sing) {
      s.t += dt;
      for (const e of this.en) { const dx = s.x - e.x, dy = s.y - e.y, d = Math.hypot(dx, dy); if (d < 46 && !ENEMIGOS[e.tipo].jefe) { const f = Math.min(1, 3.2 * dt * (1.3 - d / 46)); e.x += dx * f; e.y += dy * f; } }
      if (s.t > 2.2) { s.fin = true; this.explotar(s.x, s.y, 25 * this.radio, 16 * this.dano, { tam: 1, tinte: 'plasma', propio: true, dur: .8 }); }
    }
    this.sing = this.sing.filter(s => !s.fin);
  }
  explosiones(dt) {
    for (const b of this.bl) {
      b.t += dt; const u = b.t / b.dur; b.r = b.max * (u < .35 ? Math.sqrt(u / .35) : u < .75 ? 1 : 1 - (u - .75) * 2);
      if (b.dmg > 0) for (const e of this.en) if (!e.muerto && !b.hit.has(e) && this.dist(e, b.x, b.y) < b.r) { b.hit.add(e); this.herir(e, b.dmg, b.cad ? 'cadena' : 'misil'); }
      if (b.dmg > 0) for (const c of [...this.cap]) if (!b.cad && Math.hypot(c.x - b.x, c.y - b.y) < b.r + 2) this.recoger(c);
    }
    this.bl = this.bl.filter(b => b.t < b.dur);
    const o = this.onda; if (o) { o.r += 190 * dt; for (const e of this.en) if (!e.muerto && !o.hit.has(e) && Math.hypot(e.x - o.x, e.y - o.y) < o.r) { o.hit.add(e); this.herir(e, ENEMIGOS[e.tipo].jefe ? 26 * this.dano : 60, 'pulso'); } if (o.r > this.top + 50) this.onda = null; }
  }
}

// Bot de prueba: juega con reaccion humana limitada. Sirve para medir balance y para demo.
export function bot(sim, st, dt, { reaccion = .42, error = 3.2, pulso = true } = {}) {
  st.t = (st.t ?? 0) - dt; if (sim.estado !== 'juego' || st.t > 0) return; st.t = reaccion; sim.soltar();
  if (sim.cap.length && sim.rnd() < .5) { sim.tocar(sim.cap[0].x, sim.cap[0].y); return; }
  const v = sim.en.filter(e => e.y < sim.top - 3 && Math.abs(e.x) < 50); if (!v.length) return;
  if (pulso && sim.pulso >= 100 && (v.length > 6 || sim.jefe)) { sim.usarPulso(); return; }
  const e = v.sort((a, b) => a.y - b.y)[Math.floor(sim.rnd(Math.min(3, v.length)))], A = sim.armas, ok = i => sim.armaLista(i) && !A[i].vacio && A[i].n >= (ARMAS[i].max === 100 ? 45 : 1);
  const grande = e.hp + e.esc > 4; let w = 0;
  if (ok(5) && v.length > 5) w = 5; else if (ok(2) && v.length > 4) w = 2; else if (ok(4) && v.length > 2) w = 4; else if (grande && ok(3)) w = 3; else if ((grande || A[0].n < 2) && ok(1)) w = 1;
  sim.elegir(w); const L = w === 0 || w === 2 ? Math.hypot(e.x - (e.x < 0 ? -45 : 45), e.y) / (165 * sim.esc) : .1;
  sim.tocar(e.x + e.vx * L + sim.rnd(-error, error), e.y + e.vy * L + sim.rnd(-error, error));
}
