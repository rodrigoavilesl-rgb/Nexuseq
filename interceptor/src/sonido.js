// Mezcla: musica con ducking, efectos con paneo/variacion y eco del valle.
import AUD from './audio.gen.js';
export class Sonido {
  constructor(op) { this.op = op; this.b = {}; this.ult = {}; this.voces = 0; this.pista = null; this.mudo = false; }
  async iniciar() {
    if (this.c) { if (this.c.state === 'suspended') this.c.resume(); return; }
    const c = this.c = new (window.AudioContext || window.webkitAudioContext)({ latencyHint: 'interactive' });
    const lim = c.createDynamicsCompressor(); lim.threshold.value = -9; lim.ratio.value = 7; lim.attack.value = .002; lim.release.value = .16; lim.connect(c.destination);
    this.fx = c.createGain(); this.mu = c.createGain(); this.duck = c.createGain(); this.fx.connect(lim); this.mu.connect(this.duck).connect(lim);
    const n = c.sampleRate * 2.6 | 0, ir = c.createBuffer(2, n, c.sampleRate); for (let k = 0; k < 2; k++) { const d = ir.getChannelData(k); let lp = 0; for (let i = 0; i < n; i++) { const t = i / c.sampleRate; lp += ((Math.random() * 2 - 1) - lp) * (.5 * Math.exp(-t * 1.6) + .05); d[i] = lp * Math.exp(-t * 2.1) * .5; } for (const [t, g] of [[.19, .5], [.37, .34], [.61, .24], [.95, .15]]) { const i = (t + k * .023) * c.sampleRate | 0; for (let j = 0; j < 500; j++) d[i + j] += (Math.random() * 2 - 1) * g * (1 - j / 500); } }
    const cv = c.createConvolver(); cv.buffer = ir; this.eco = c.createGain(); this.eco.gain.value = .55; this.eco.connect(cv).connect(this.fx); this.volumen();
    const dec = k => c.decodeAudioData(AUD[k].slice().buffer).then(b => { this.b[k] = b; if (k === this.quiere) this.tocar(k); }, e => console.warn('audio', k, e));
    await Promise.all(Object.keys(AUD).filter(k => !['batalla1', 'batalla2', 'jefe'].includes(k)).map(dec)); for (const k of ['batalla1', 'batalla2', 'jefe']) await dec(k); this.listo = true;
  }
  volumen() { if (!this.c) return; this.fx.gain.value = this.op.fx * 1.05; this.mu.gain.value = this.op.mu * .5; }
  tocar(k) {
    this.quiere = k; if (!this.c || !this.b[k] || this.pista?.k === k) return; const c = this.c, t = c.currentTime; if (this.pista) { const p = this.pista; p.g.gain.setTargetAtTime(0, t, .25); p.s.stop(t + 1.3); }
    const s = c.createBufferSource(), g = c.createGain(); s.buffer = this.b[k]; s.loop = true; g.gain.value = 0; g.gain.setTargetAtTime(1, t, k === 'menu' ? .6 : .08); s.connect(g).connect(this.mu); s.start(t); this.pista = { k, s, g };
  }
  ok(k, ms) { const t = performance.now(); if (t - (this.ult[k] || -1e9) < ms) return false; this.ult[k] = t; return true; }
  fxs(k, { v = 1, r = 1, x = 0, eco = 0, lp = 0, loop = false, en = 0 } = {}) {
    const c = this.c; if (!c || this.mudo || !this.b[k] || (this.voces > 26 && !loop)) return null; const s = c.createBufferSource(); s.buffer = this.b[k]; s.playbackRate.value = r; s.loop = loop; const g = c.createGain(); g.gain.value = v; let n = s.connect(g); if (lp) { const f = c.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = lp; n = n.connect(f); } if (c.createStereoPanner) { const p = c.createStereoPanner(); p.pan.value = Math.max(-.85, Math.min(.85, x / 58)); n = n.connect(p); } n.connect(this.fx); if (eco) { const e = c.createGain(); e.gain.value = eco; n.connect(e).connect(this.eco); } this.voces++; s.onended = () => this.voces--; s.start(c.currentTime + en); return { s, g };
  }
  bajarMusica(f, t) { if (!this.c) return; const g = this.duck.gain, n = this.c.currentTime; g.cancelScheduledValues(n); g.setTargetAtTime(1 - f, n, .012); g.setTargetAtTime(1, n + .09 + t * .25, .18 + t * .4); }
  explosion(tam, x, y, propio) {
    const R = (a, b) => a + Math.random() * (b - a), lej = Math.max(1800, 15000 - y * 62), n = k => Math.random() * k | 0;
    if (tam < .33) { if (this.ok('es', 38)) this.fxs('exp_s' + n(4), { v: .5 + tam, r: R(.88, 1.2), x, eco: .22, lp: lej }); }
    else if (tam < .75) { if (this.ok('em', 50)) { this.fxs('exp_m' + n(3), { v: .72 + tam * .3, r: R(.86, 1.14), x, eco: .42, lp: lej }); if (!propio || Math.random() < .5) this.fxs('exp_s' + n(4), { v: .3, r: R(.6, .8), x, en: .05 }); this.bajarMusica(.22, tam * .5); } }
    else if (this.ok('el', 110)) { this.fxs('exp_l' + n(2), { v: 1.15, r: R(.8, 1), x, eco: .8 }); this.fxs('exp_m' + n(3), { v: .6, r: R(.6, .75), x, en: .09, eco: .5 }); this.bajarMusica(.6, tam); }
  }
  evento(e) {
    if (!this.c) return; const R = (a, b) => a + Math.random() * (b - a), n = k => Math.random() * k | 0;
    switch (e.k) {
      case 'exp': this.explosion(e.tam, e.x, e.y, e.propio); break;
      case 'misil': if (e.w === 'misil') this.fxs('misil' + n(3), { v: .62, r: R(.92, 1.1), x: e.x, eco: .18 }); else this.fxs('racimo', { v: .85, r: e.w === 'agujero' ? .7 : 1, x: e.x, eco: .3 }); break;
      case 'canon': if (this.ok('ca', 30)) this.fxs('canon' + n(4), { v: .4, r: R(.93, 1.08), x: e.x, eco: .08 }); break;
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
      case 'baja': if (e.jefe) { for (let i = 0; i < 6; i++) this.fxs('exp_' + (i % 2 ? 'l' : 'm') + n(2), { v: 1, r: R(.65, 1), x: R(-40, 40), en: .1 + i * .19, eco: .8 }); } break;
      case 'trueno': this.fxs('exp_l1', { v: .35, r: .5, x: R(-50, 50), lp: 500, en: .5, eco: 1 }); break;
    }
  }
  pausa(si) { if (this.c) si ? this.c.suspend() : this.c.resume(); }
}
