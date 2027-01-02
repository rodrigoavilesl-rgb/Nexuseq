// Mezcla: musica con ducking, efectos con paneo/variacion y eco del valle.
import AUD from './audio.gen.js';
const BATALLA = ['batalla1', 'batalla2', 'jefe'], esMusica = k => k === 'menu' || BATALLA.some(b => k.startsWith(b));
const curva = (k, n = 1024) => Float32Array.from({ length: n }, (_, i) => Math.tanh((i / (n - 1) * 2 - 1) * k));
export class Sonido {
  constructor(op) { this.op = op; this.b = {}; this.ult = {}; this.prev = {}; this.voces = 0; this.pista = null; this.mudo = false; this.int = 0; }
  async iniciar() {
    if (this.c) { if (this.c.state === 'suspended') this.c.resume(); return; }
    const c = this.c = new (window.AudioContext || window.webkitAudioContext)({ latencyHint: 'interactive' }), G = (v = 1) => { const g = c.createGain(); g.gain.value = v; return g; }, F = (t, f, g = 0, q = .7) => { const x = c.createBiquadFilter(); x.type = t; x.frequency.value = f; x.gain.value = g; x.Q.value = q; return x; }, W = k => { const w = c.createWaveShaper(); w.curve = curva(k); w.oversample = '2x'; return w; };
    const lim = c.createDynamicsCompressor(); lim.threshold.value = -3; lim.knee.value = 3; lim.ratio.value = 16; lim.attack.value = .002; lim.release.value = .09; const sal = G(.62), sua = W(1.45); lim.connect(sal).connect(sua).connect(c.destination); // saturador suave: nunca recorta
    // Dos salidas. Parlante: quita el subgrave que el telefono no puede mover y lo recrea como armonicos audibles. Audifonos: rango completo con graves reforzados.
    this.ent = G(); this.sPar = G(0); this.sAud = G(0); const arm = G(1.1);
    this.ent.connect(this.sPar); this.sPar.connect(F('highpass', 170)).connect(F('peaking', 320, 3.5, .8)).connect(F('peaking', 2800, 2, .8)).connect(lim); this.sPar.connect(F('lowpass', 150)).connect(W(5)).connect(F('bandpass', 360, 0, .6)).connect(arm).connect(lim);
    // connect() devuelve el destino, asi que las cadenas anteriores quedan enlazadas en orden
    this.ent.connect(this.sAud); this.sAud.connect(F('highpass', 28)).connect(F('lowshelf', 105, 6)).connect(F('highshelf', 6500, 1.5)).connect(lim);
    this.fx = G(); this.mu = G(); this.duck = G(); this.fx.connect(this.ent); this.mu.connect(this.duck).connect(this.ent);
    const n = c.sampleRate * 2.6 | 0, ir = c.createBuffer(2, n, c.sampleRate); for (let k = 0; k < 2; k++) { const d = ir.getChannelData(k); let lp = 0; for (let i = 0; i < n; i++) { const t = i / c.sampleRate; lp += ((Math.random() * 2 - 1) - lp) * (.5 * Math.exp(-t * 1.6) + .05); d[i] = lp * Math.exp(-t * 2.1) * .5; } for (const [t, g] of [[.19, .5], [.37, .34], [.61, .24], [.95, .15]]) { const i = (t + k * .023) * c.sampleRate | 0; for (let j = 0; j < 500; j++) d[i + j] += (Math.random() * 2 - 1) * g * (1 - j / 500); } }
    const cv = c.createConvolver(); cv.buffer = ir; this.eco = G(.5); this.eco.connect(cv).connect(this.fx); this.volumen();
    await Promise.all(Object.keys(AUD).filter(k => !esMusica(k)).map(k => this.cargar(k))); this.listo = true;
  }
  cargar(k) { return this.b[k] ? Promise.resolve(this.b[k]) : (this.pend ||= {})[k] ||= this.c.decodeAudioData(AUD[k].slice().buffer).then(b => { delete this.pend[k]; return this.b[k] = b; }, e => { delete this.pend[k]; console.warn('audio', k, e); }); }
  volumen() { if (!this.c) return; const t = this.c.currentTime, p = this.op.sal !== 'aud'; this.fx.gain.value = this.op.fx * .72; this.mu.gain.value = this.op.mu * .27; this.sPar.gain.setTargetAtTime(p ? 1.25 : 0, t, .03); this.sAud.gain.setTargetAtTime(p ? 0 : .9, t, .03); }
  // La musica se decodifica solo cuando toca y se libera al cambiar: temas largos sin llenar la memoria.
  async tocar(k) {
    this.quiere = k; if (!this.c || this.pista?.k === k) return; const al = AUD[k + '_alta'] ? k + '_alta' : null, [A, B] = await Promise.all([this.cargar(k), al && this.cargar(al)]); if (this.quiere !== k || this.pista?.k === k || !A) return;
    const c = this.c, t = c.currentTime + .03; if (this.pista) { const p = this.pista; for (const x of p.s) { x.g.gain.cancelScheduledValues(t); x.g.gain.setTargetAtTime(0, t, .25); x.s.stop(t + 1.3); } }
    const s = [A, B].filter(Boolean).map((b, i) => { const s = c.createBufferSource(), g = c.createGain(); s.buffer = b; s.loop = true; g.gain.value = 0; g.gain.setTargetAtTime(i ? .25 : 1, t, k === 'menu' ? .6 : .08); s.connect(g).connect(this.mu); s.start(t); return { s, g }; }); this.pista = { k, s }; this.int = 0;
    for (const q in this.b) if (esMusica(q) && q !== k && q !== al) delete this.b[q];
  }
  intensidad(v) { const p = this.pista; if (!p?.s[1] || Math.abs(v - this.int) < .06) return; this.int = v; p.s[1].g.gain.setTargetAtTime(.25 + .85 * v, this.c.currentTime, v > .5 ? .35 : 1.4); }
  // Elige una variante distinta a la ultima usada
  var(k, n) { let i = Math.random() * n | 0; if (i === this.prev[k]) i = (i + 1) % n; this.prev[k] = i; return k + i; }
  bucle(k, on, v, x = 0) { const q = (this.buc ||= {})[k]; if (on && !q) this.buc[k] = this.fxs(k, { v: 0, loop: true, x, eco: .15 }); const z = this.buc[k]; if (!z) return; z.g.gain.setTargetAtTime(on ? v : 0, this.c.currentTime, on ? .8 : .3); if (!on) { z.s.stop(this.c.currentTime + 1.6); this.buc[k] = null; } }
  ok(k, ms) { const t = performance.now(); if (t - (this.ult[k] || -1e9) < ms) return false; this.ult[k] = t; return true; }
  fxs(k, { v = 1, r = 1, x = 0, eco = 0, lp = 0, loop = false, en = 0 } = {}) {
    const c = this.c; if (!c || this.mudo || !this.b[k] || (this.voces > 26 && !loop)) return null; const s = c.createBufferSource(); s.buffer = this.b[k]; s.playbackRate.value = r; s.loop = loop; const g = c.createGain(); g.gain.value = v >= 1 || loop ? v : v / (1 + this.voces * .07); let n = s.connect(g), pp = null; if (lp) { const f = c.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = lp; n = n.connect(f); } if (c.createStereoPanner) { const p = pp = c.createStereoPanner(); p.pan.setValueAtTime(0, c.currentTime); p.pan.value = Math.max(-.85, Math.min(.85, x / 58)); n = n.connect(p); } n.connect(this.fx); if (eco) { const e = c.createGain(); e.gain.value = eco; n.connect(e).connect(this.eco); } this.voces++; s.onended = () => this.voces--; s.start(c.currentTime + en); return { s, g, p: pp };
  }
  bajarMusica(f, t) { if (!this.c) return; const g = this.duck.gain, n = this.c.currentTime; g.cancelScheduledValues(n); g.setTargetAtTime(1 - f, n, .012); g.setTargetAtTime(1, n + .09 + t * .25, .18 + t * .4); }
  explosion(tam, x, y, propio) {
    const R = (a, b) => a + Math.random() * (b - a), lej = Math.max(2600, 16000 - y * 46);
    if (tam < .33) { if (this.ok('es', 38)) { this.fxs(this.var('exp_s', 6), { v: .42 + tam * .8, r: R(.86, 1.16), x, eco: .22, lp: lej }); this.bajarMusica(.22, .1); } }
    else if (tam < .75) { if (this.ok('em', 50)) { this.fxs(this.var('exp_m', 5), { v: .9 + tam * .5, r: R(.86, 1.12), x, eco: .4, lp: lej }); if (!propio || Math.random() < .4) this.fxs(this.var('exp_s', 6), { v: .35, r: R(.6, .8), x, en: .06 }); this.bajarMusica(.55, tam * .5); } }
    else if (this.ok('el', 110)) { this.fxs(this.var('exp_l', 3), { v: 1.6, r: R(.84, 1.02), x, eco: .7 }); this.fxs(this.var('exp_m', 5), { v: .6, r: R(.62, .78), x, en: .1, eco: .5 }); this.bajarMusica(.82, tam); }
  }
  evento(e) {
    if (!this.c) return; const R = (a, b) => a + Math.random() * (b - a), n = k => Math.random() * k | 0;
    switch (e.k) {
      case 'exp': this.explosion(e.tam, e.x, e.y, e.propio); break;
      case 'misil': if (e.w === 'misil') this.fxs(this.var('misil', 4), { v: .46, r: R(.92, 1.1), x: e.x, eco: .18 }); else this.fxs('racimo', { v: .85, r: e.w === 'agujero' ? .7 : 1, x: e.x, eco: .3 }); break;
      case 'canon': if (this.ok('ca', 30)) this.fxs(this.var('canon', 6), { v: .26, r: R(.93, 1.08), x: e.x, eco: .08 }); break;
      case 'tesla': this.fxs('tesla' + n(2), { v: .85, r: R(.9, 1.12), x: e.pts.at(-1)[0], eco: .4 }); this.bajarMusica(.2, .2); break;
      case 'laserOn': this.fxs('laser_on', { v: .5 }); this.la?.s.stop(); this.la = this.fxs('laser', { v: .42, loop: true }); break;
      case 'laserOff': if (this.la) { this.la.g.gain.setTargetAtTime(0, this.c.currentTime, .04); this.la.s.stop(this.c.currentTime + .25); this.la = null; } break;
      case 'bala': if (this.ok('me', 45)) this.fxs('metal' + n(3), { v: .2, r: R(.85, 1.4), x: e.x }); break;
      case 'escudo': if (this.ok('sh', 70)) this.fxs('escudo', { v: e.roto ? .7 : .25, r: e.roto ? .6 : R(.95, 1.15), x: e.x, eco: .2 }); break;
      case 'domo': this.fxs('escudo', { v: .7, r: .8, x: e.x, eco: .4 }); break;
      case 'salto': this.fxs('laser_on', { v: .4, r: 1.7, x: e.x2, eco: .4 }); break;
      case 'separa': this.fxs('exp_s0', { v: .5, r: 1.5, x: e.x }); this.fxs('silbido', { v: .22, r: 1.2, x: e.x }); break;
      case 'agujero': this.fxs('agujero', { v: 1, x: e.x, eco: .5 }); this.bajarMusica(.5, 2); break;
      case 'pulso': this.fxs('pulso', { v: 1.1, eco: .7 }); this.bajarMusica(.7, 2.4); break;
      case 'cae': this.fxs('derrumbe', { v: 1.2, x: e.x, eco: .8 }); this.bajarMusica(.7, 1.6); break;
      case 'dano': if (this.ok('da', 100)) this.fxs('derrumbe', { v: .55, r: 1.35, x: e.x, eco: .3 }); break;
      case 'torreOff': this.fxs('apagon', { v: .7, x: e.x }); break;
      case 'torreOn': this.fxs('compra', { v: .4, r: .7, x: e.x }); break;
      case 'vacio': if (this.ok('va', 180)) this.fxs('vacio', { v: .35 }); break;
      case 'bono': this.fxs('bono', { v: .5, x: e.x }); break;
      case 'compra': this.fxs('compra', { v: .5 }); break;
      case 'ola': if (e.jefe) this.fxs('alarma', { v: .55, eco: .3 }); if (e.arma > 0) this.fxs('desbloqueo', { v: .5 }); break;
      case 'jefe': this.fxs('bocina', { v: 1, eco: .7 }); this.bajarMusica(.5, 2); break;
      case 'cargaJefe': this.fxs('alarma', { v: .5, r: 1.25 }); break;
      case 'rayoJefe': this.fxs('tesla0', { v: 1, r: .55, x: e.x2, eco: .8 }); this.fxs('exp_l0', { v: 1.1, x: e.x2, eco: .6 }); break;
      case 'interrumpe': this.fxs('apagon', { v: .8, r: .8, eco: .4 }); break;
      case 'baja': { const m = { meteoro: 'roca', roca: 'roca', titan: 'roca', cristal: 'cristal', plasma: 'plasma', ovni: 'plasma', kamikaze: 'plasma', leviatan: 'plasma', bomba: '' }[e.tipo] ?? 'metal'; if (m && (e.jefe || this.ok('mt' + m, 90))) this.fxs(this.var('mat_' + m, 2), { v: { roca: .32, metal: .34, cristal: .6, plasma: .34 }[m] * (e.r > 4.5 ? 1.35 : 1), r: R(.88, 1.15) * (e.r > 4.5 ? .78 : 1), x: e.x, en: .03, eco: .3 }); } if (e.jefe) { for (let i = 0; i < 6; i++) this.fxs(this.var(i % 2 ? 'exp_l' : 'exp_m', 3), { v: 1, r: R(.65, 1), x: R(-40, 40), en: .1 + i * .19, eco: .8 }); } break;
      case 'trueno': this.fxs(this.var('trueno', 2), { v: .75, r: R(.85, 1.1), x: R(-50, 50), en: R(.3, .9), eco: .5 }); break;
    }
  }
  // Ambiente segun lo que ocurre: sirena si Limache esta golpeada, motores de naves que cruzan y capa alta de la musica.
  ambiente(sim) {
    if (!this.c || this.mudo) return; const t = performance.now(); if (t - (this.ta || 0) < 180) return; this.ta = t; const jug = sim.estado === 'juego', hp = sim.edif.reduce((a, e) => a + e.hp / e.max, 0) / 6;
    this.bucle('sirena', jug && hp < .62, .13 + (.62 - hp) * .16); this.intensidad(!jug ? 0 : Math.min(1, (sim.jefe ? .55 : 0) + sim.combo / 16 + sim.en.length / 26 + (hp < .5 ? .3 : 0)));
    for (const e of sim.en) if (!e.son && (e.tipo === 'bombardero' || e.tipo === 'ovni')) { e.son = 1; const q = this.fxs(e.tipo === 'ovni' ? 'motor1' : 'motor0', { v: e.tipo === 'ovni' ? .3 : .45, r: .9 + Math.random() * .2, x: e.x, eco: .25 }); if (q?.p && e.tipo === 'bombardero') q.p.pan.linearRampToValueAtTime(e.x > 0 ? -.8 : .8, this.c.currentTime + 3.2); } else if (!e.son && e.tipo === 'roca' && e.y < sim.top * .6) { e.son = 1; if (this.ok('si', 900)) this.fxs('silbido', { v: .2, r: .8 + Math.random() * .3, x: e.x, eco: .2 }); }
  }
  callar() { if (this.c) { this.evento({ k: 'laserOff' }); this.bucle('sirena', false, 0); } }
  pausa(si) { if (this.c) si ? this.c.suspend() : this.c.resume(); }
}
