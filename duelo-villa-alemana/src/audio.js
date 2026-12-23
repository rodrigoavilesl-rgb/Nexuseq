// Sonidos sintetizados con WebAudio: sin archivos externos.
let cx, out, nz; export let volume = 0.6;
export function setVolume(v) { volume = v; if (out) out.gain.value = v; }
export function start() {
  if (cx) { cx.resume(); return; }
  try { cx = new AudioContext(); } catch { return; }
  const c = cx.createDynamicsCompressor(); out = cx.createGain(); out.gain.value = volume; out.connect(c); c.connect(cx.destination);
  nz = cx.createBuffer(1, cx.sampleRate, cx.sampleRate); const d = nz.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
}
const env = (g, v, t, d) => { g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(0.0008, t + d); };
function noise(v, d, f0, f1, type = 'bandpass', q = 1, pan = 0) {
  const t = cx.currentTime, s = cx.createBufferSource(), f = cx.createBiquadFilter(), g = cx.createGain(), p = cx.createStereoPanner(); s.buffer = nz; f.type = type; f.Q.value = q; p.pan.value = pan;
  f.frequency.setValueAtTime(f0, t); f.frequency.exponentialRampToValueAtTime(f1, t + d); env(g, v, t, d); s.connect(f).connect(g).connect(p).connect(out); s.start(t, Math.random() * 0.5, d + 0.05);
}
function tone(v, d, f0, f1, type = 'sine', pan = 0) {
  const t = cx.currentTime, o = cx.createOscillator(), g = cx.createGain(), p = cx.createStereoPanner(); o.type = type; p.pan.value = pan; o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(f1, t + d); env(g, v, t, d); o.connect(g).connect(p).connect(out); o.start(t); o.stop(t + d + 0.02);
}
const S = {
  slash: (v, p) => noise(v * 0.6, 0.16, 900, 3800, 'bandpass', 1.4, p),
  pistolas: (v, p) => { noise(v * 0.6, 0.1, 4200, 500, 'lowpass', 1, p); tone(v * 0.4, 0.08, 260, 70, 'square', p); },
  escopeta: (v, p) => { noise(v * 1.2, 0.32, 3200, 160, 'lowpass', 1, p); tone(v * 0.8, 0.22, 150, 38, 'sine', p); },
  metal: (v, p) => { tone(v * 0.35, 0.35, 2350, 2250, 'triangle', p); tone(v * 0.25, 0.28, 3710, 3600, 'triangle', p); noise(v * 0.4, 0.06, 5000, 3000, 'highpass', 1, p); },
  hit: (v, p) => { noise(v * 0.7, 0.1, 1300, 250, 'lowpass', 1, p); tone(v * 0.5, 0.1, 170, 60, 'sine', p); },
  dash: (v, p) => noise(v * 0.4, 0.2, 500, 1500, 'bandpass', 0.8, p), jump: (v, p) => noise(v * 0.2, 0.09, 600, 900, 'bandpass', 1, p),
  land: (v, p) => tone(v * 0.35, 0.1, 110, 45, 'sine', p), step: (v, p) => noise(v * 0.16, 0.05, 420, 180, 'lowpass', 1, p),
  reload: (v, p) => { noise(v * 0.3, 0.04, 2500, 2000, 'bandpass', 3, p); setTimeout(() => noise(v * 0.35, 0.05, 1800, 1500, 'bandpass', 3, p), 170); }, switch: (v, p) => noise(v * 0.22, 0.05, 2800, 3600, 'bandpass', 3, p),
  mark: v => tone(v * 0.25, 0.05, 1500, 1300, 'square'), kill: v => { tone(v * 0.4, 0.16, 520, 520, 'triangle'); setTimeout(() => tone(v * 0.4, 0.25, 780, 780, 'triangle'), 80); }, style: v => { tone(v * 0.3, 0.12, 880, 1320, 'triangle'); }, item: v => tone(v * 0.35, 0.2, 520, 1040, 'triangle'),
  horn: v => { for (const f of [311, 370, 466]) tone(v * 0.22, 1.5, f, f * 0.99, 'sawtooth'); }, train: v => noise(v * 0.8, 3.4, 240, 120, 'lowpass', 1),
};
export function play(name, vol = 1, pan = 0) { if (cx && vol > 0.02 && S[name]) S[name](Math.min(1, vol), Math.max(-1, Math.min(1, pan))); }
