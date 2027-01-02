#!/usr/bin/env python3
"""INTERCEPTOR - banda sonora metal original, sintetizada desde cero (sin samples).

Guitarras: cuerda pulsada Karplus-Strong -> alta ganancia -> simulacion de gabinete, doble toma L/R.
Uso: python3 tools/musica.py   (requiere numpy, scipy, ffmpeg)
v1.1: cuatro tomas de guitarra, bateria con variaciones por golpe y dos pistas sincronizadas por tema:
X.ogg (base) y X_alta.ogg (solos y armonias), que el juego sube segun la intensidad del combate.
Salida: audio/*.ogg, en loop exacto (la cola de cada tema se suma al inicio).
"""
import subprocess, sys, wave
from functools import lru_cache
from pathlib import Path
import numpy as np
from scipy import signal as sg

SR = 44100
OUT = Path(__file__).resolve().parent.parent / 'audio'
hz = lambda m: 440 * 2 ** ((m - 69) / 12)

def filt(x, kind, fc, order=2):
    return sg.sosfilt(sg.butter(order, fc, kind, fs=SR, output='sos'), x)

@lru_cache(maxsize=None)
def cuerda(midi, n, mute, var):
    """Karplus-Strong con afinacion fraccional. var cambia pua y desafinacion de cada toma."""
    rng = np.random.default_rng(midi * 31 + var * 977 + mute)
    f = hz(midi) * 2 ** (rng.uniform(-4, 4) / 1200)
    per = SR / f - 0.5
    N = int(per); fr = per - N
    exc = np.zeros(n)
    L = min(N, n)
    burst = rng.uniform(-1, 1, L)
    burst = filt(burst, 'low', 2600 if mute else 6500, 1)
    exc[:L] = burst - burst.mean()
    pick = max(1, int(N * 0.13))                      # posicion de la pua
    exc[pick:] -= 0.7 * exc[:-pick].copy()
    t60 = 0.20 if mute else 4.5
    g = 10 ** (-3 / (t60 * f))
    loop = np.convolve([1 - fr, fr], [0.5, 0.5]) * min(g, 0.9995)
    a = np.zeros(N + 3); a[0] = 1; a[N:N + 3] = -loop
    y = sg.lfilter([1], a, exc)
    k = min(220, n); y[-k:] *= np.linspace(1, 0, k)
    return y

def parse(riff):
    """'0m 3p:2 -' -> eventos en semicorcheas. m=palm mute, p=quinta, o=octava, n=nota suelta."""
    out, pos = [], 0
    for tok in riff.split():
        if tok == '|': continue
        body, _, d = tok.partition(':'); d = float(d or 1)
        if body != '-': out.append((pos, d, int(body[:-1]), body[-1]))
        pos += d
    return out, pos

class Tema:
    def __init__(self, bpm, compases, raiz=40):
        self.step = 60 / bpm / 4; self.bars = compases; self.raiz = raiz
        self.n = int(round(compases * 16 * self.step * SR)); self.N = self.n + SR * 3
        z = lambda: np.zeros(self.N)
        self.g = [z() for _ in range(4)]; self.ld, self.ld2, self.bx, self.cl, self.pad = (z() for _ in range(5))
        self.dr = np.zeros((2, self.N)); self.rng = np.random.default_rng(7)

    def at(self, buf, t, x, g=1.0):
        i = int(t * SR)
        if i < 0: x = x[-i:]; i = 0
        m = min(len(x), self.N - i)
        if m > 0: buf[i:i + m] += g * x[:m]

    def riff(self, bar, txt, veces=1, bajo=True):
        ev, largo = parse(txt)
        assert abs(largo % 16) < 1e-6, f'riff mal medido: {largo} en {txt}'
        for v in range(veces):
            for pos, d, nota, tipo in ev:
                t = (bar * 16 + v * largo + pos) * self.step
                n = int(d * self.step * SR * (0.92 if tipo == 'm' else 0.99))
                r = self.raiz + nota
                voces = {'m': [0, 7], 'p': [0, 7, 12], 'o': [0, 12], 'n': [0]}[tipo]
                acento = 1.0 if tipo != 'm' else (.95 if pos % 4 == 0 else self.rng.uniform(.68, .85))
                for k, buf in enumerate(self.g):
                    j = self.rng.normal(0, 0.0030)
                    for c in voces:
                        self.at(buf, t + j + 0.0015 * (c > 0), cuerda(r + c, n, tipo == 'm', k + 1), acento * (1.0 if c == 0 else 0.72))
                if bajo: self.at(self.bx, t, cuerda(r - 12, n, False, 9))
        return bar + int(veces * largo / 16)

    def lead(self, bar, txt, base=64, arm=None):
        ev, _ = parse(txt)
        for pos, d, nota, _t in ev:
            t = (bar * 16 + pos) * self.step
            for buf, tr in ((self.ld, 0), (self.ld2, arm)):
                if tr is None: continue
                m = base + nota + (tr if not callable(tr) else tr(nota))
                n = int(d * self.step * SR); tt = np.arange(n) / SR
                vib = 0.35 * np.clip((tt - 0.16) / 0.2, 0, 1) * np.sin(2 * np.pi * 5.8 * tt)
                bend = -0.9 * np.exp(-tt * 55)
                ph = np.cumsum(hz(m + vib + bend)) / SR
                x = sum(np.sin(2 * np.pi * k * ph) / k for k in range(1, 9))
                env = np.minimum(1, tt / 0.004) * np.exp(-tt * 0.9) * np.minimum(1, (tt[-1] - tt) / 0.012 + 1e-4)
                self.at(buf, t, x * env)

    def limpia(self, bar, txt, base=52):
        for pos, d, nota, _ in parse(txt)[0]:
            self.at(self.cl, (bar * 16 + pos) * self.step, cuerda(base + nota, int(SR * 1.8), False, 5))

    def coro(self, bar, largo, notas):
        n = int(largo * 16 * self.step * SR); tt = np.arange(n) / SR
        env = np.minimum(1, tt / 0.5) * np.minimum(1, (tt[-1] - tt) / 0.5)
        for m in notas:
            for det in (-7, 0, 8):
                s = sg.sawtooth(2 * np.pi * hz(m + det / 100) * tt + det)
                self.at(self.pad, bar * 16 * self.step, s * env * 0.2)

    # ---- bateria
    @lru_cache(maxsize=None)
    def golpe(self, k, v=0):
        """v = variante: ningun golpe repetido suena identico."""
        r = np.random.default_rng(ord(k) + 101 * v); T = lambda s: np.arange(int(SR * s)) / SR; q = r.uniform(.975, 1.025)
        if k == 'K':
            t = T(.3); f = q * (54 + 210 * np.exp(-t * 58))
            x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 14)
            parche = np.sin(2 * np.pi * 185 * q * t) * np.exp(-t * 42)
            c = filt(r.normal(size=len(t)), 'band', [2200, 7500]) * np.exp(-t * 260)
            return np.tanh(2.4 * x) * .58 + parche * .6 + c * .7
        if k == 'S':
            t = T(.42)
            x = (np.sin(2 * np.pi * 196 * q * t * (1 + .05 * np.exp(-t * 60))) + .55 * np.sin(2 * np.pi * 337 * q * t) + .3 * np.sin(2 * np.pi * 512 * q * t)) * np.exp(-t * 20)
            w = filt(r.normal(size=len(t)), 'band', [900, 9000]) * (np.exp(-t * 19) + .3 * np.exp(-t * 8))
            aro = np.sin(2 * np.pi * 1120 * q * t) * np.exp(-t * 55)
            return np.tanh(1.9 * (x * .95 + w * .95 + aro * .25)) * .95
        if k in 'tTF':
            t = T(.45); b = {'t': 165, 'T': 118, 'F': 82}[k]; f = b * (1 + .7 * np.exp(-t * 28))
            return np.tanh(1.8 * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 9) + .3 * r.normal(size=len(t)) * np.exp(-t * 90)) * .85
        dur, dec, lo = {'H': (.07, 65, 7500), 'O': (.5, 9, 6000), 'R': (.7, 7, 5200), 'C': (2.2, 2.3, 3600), 'X': (1.0, 5, 2600)}[k]
        t = T(dur)
        metal = sum(sg.square(2 * np.pi * q * t) for q in r.uniform(2100, 9200, 9)) / 9
        x = filt(.55 * metal + r.normal(size=len(t)) * .6, 'high', lo) * np.exp(-t * dec)
        if k == 'R': x += .25 * np.sin(2 * np.pi * 3340 * t) * np.exp(-t * 20)
        return x * .6

    def bat(self, bar, pats, veces=1):
        """pats: lista de compases; cada compas es dict golpe->16 pasos ('x' fuerte, 'o' suave)."""
        pan = {'K': 0, 'S': 0, 'H': -.35, 'O': -.35, 'R': .45, 'C': .5, 'X': -.55, 't': -.45, 'T': 0, 'F': .45}
        vol = {'K': 1.0, 'S': .95, 'H': .28, 'O': .30, 'R': .30, 'C': .55, 'X': .5, 't': .8, 'T': .85, 'F': .9}
        for v in range(veces):
            for b, pat in enumerate(pats):
                for k, pasos in pat.items():
                    for i, c in enumerate(pasos):
                        if c == '.': continue
                        t = ((bar + v * len(pats) + b) * 16 + i) * self.step + self.rng.normal(0, .0012)
                        g = vol[k] * (1 if c == 'x' else .45) * self.rng.uniform(.92, 1.04)
                        x = self.golpe(k, int(self.rng.integers(4))); p = (pan[k] + 1) / 2
                        self.at(self.dr[0], t, x, g * np.sqrt(1 - p) * 1.41); self.at(self.dr[1], t, x, g * np.sqrt(p) * 1.41)
        return bar + veces * len(pats)

    # ---- mezcla
    @staticmethod
    def gabinete():
        f = [0, 60, 95, 130, 420, 800, 1700, 2700, 3800, 4900, 6500, 9000, SR / 2]
        d = [-60, -26, -5, -1, 0, 2, 4, 4, 1, -9, -28, -55, -80]
        return sg.minimum_phase(sg.firwin2(1023, f, 10 ** (np.array(d) / 20 * 2), fs=SR))  # minimum_phase toma la raiz

    def ampli(self, x, gan, corte=520):
        x = filt(filt(x, 'high', 90), 'high', corte, 1); x = x / (np.sqrt(np.mean(x ** 2)) + 1e-9) * .12
        u = sg.resample_poly(x, 4, 1)
        u = np.tanh(u * gan + .12) - np.tanh(.12)
        u = np.tanh(u * 3.2)
        return sg.fftconvolve(sg.resample_poly(u, 1, 4), self.gabinete())[:self.N]

    def mezcla(self, nombre, capas=True):
        rms = lambda x: np.sqrt(np.mean(x ** 2)) + 1e-9; norm = lambda x, q: x * (q / rms(x)) if np.abs(x).max() > 1e-6 else x
        act = lambda x: np.abs(x) > 1e-5; base = np.zeros((2, self.N)); alta = np.zeros((2, self.N))
        def eco(x, f=1):
            y = x.copy(); d = int(3 * self.step * SR)
            for k, g in ((1, .30), (2, .16), (3, .08)): y[d * k:] += f * g * filt(x, 'low', 3200, 1)[:-d * k]
            return y
        # cuatro tomas: dos abiertas a cada lado con ganancias y cortes distintos
        for x, gan, co, pl, pr, q in zip(self.g, (15, 13, 7, 8), (520, 600, 320, 360), (1, .06, .62, .2), (.06, 1, .2, .62), (.135, .135, .085, .085)):
            y = norm(self.ampli(x, gan, co), q); base[0] += pl * y; base[1] += pr * y
        b0 = filt(self.bx, 'low', 1400); grave = filt(norm(np.tanh(norm(b0, .3) * 1.6), .060), 'low', 260); pua = norm(filt(np.tanh(filt(norm(b0, .3), 'high', 180) * 7), 'band', [300, 2600]), .045)
        b = filt(grave + pua, 'high', 42); base += b
        for buf, (pl, pr) in ((self.ld, (.85, .5)), (self.ld2, (.42, .88))):
            if act(buf).any():
                y = self.ampli(buf, 4.5, 380); y *= .13 / np.sqrt(np.mean(y[act(buf)] ** 2)); y = eco(y); alta[0] += pl * y; alta[1] += pr * y
        if act(self.cl).any():
            c = norm(filt(self.cl, 'high', 150), .05); d = int(.017 * SR); c = eco(c); base[0] += c; base[1][d:] += c[:-d]
        if act(self.pad).any():
            q = norm(filt(filt(self.pad, 'low', 1900), 'high', 180), .035); d = int(.023 * SR); alta[0] += q; alta[1][d:] += q[:-d]
        ir_t = np.arange(int(SR * .9)) / SR; r = np.random.default_rng(3)
        for c in (0, 1):
            ir = filt(r.normal(size=len(ir_t)), 'band', [260, 6500]) * np.exp(-ir_t * 7.5); ir /= np.sqrt((ir ** 2).sum()); d = self.dr[c] * .46
            base[c] += d + .17 * sg.fftconvolve(filt(d, 'high', 190), ir)[:self.N]; alta[c] += .10 * sg.fftconvolve(alta[c], ir)[:self.N]
        def cerrar(m): # loop exacto: la cola vuelve al comienzo
            l = m[:, :self.n].copy(); cola = m[:, self.n:]; l[:, :cola.shape[1]] += cola; return l
        base, alta = cerrar(base), cerrar(alta)
        if not capas: base = base + alta
        def pegar(l):
            e = np.sqrt(sg.sosfiltfilt(sg.butter(1, 7, 'low', fs=SR, output='sos'), np.mean(l ** 2, 0)).clip(1e-9)); return np.tanh(l * (.16 / np.maximum(e, .16)) ** .35 * 1.25)
        base = pegar(base); k = .86 / np.abs(base).max(); self.grabar(nombre, base * k)
        if capas: self.grabar(nombre + '_alta', np.tanh(alta * 1.25 * k).mean(0, keepdims=True) * 1.35)

    def grabar(self, nombre, x):
        OUT.mkdir(exist_ok=True); w = OUT / f'{nombre}.wav'
        with wave.open(str(w), 'wb') as f:
            f.setnchannels(x.shape[0]); f.setsampwidth(2); f.setframerate(SR); f.writeframes((x.T.clip(-1, 1) * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '3.5', w.with_suffix('.ogg')], check=True)
        if '--wav' not in sys.argv: w.unlink()
        print(f'{nombre}: {x.shape[1] / SR:.1f}s  RMS {20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-9):.1f} dBFS  {w.with_suffix(".ogg").stat().st_size // 1024} KB')

T_ = {'K': 'x.x.x.x.x.x.x.x.', 'S': '....x.......x...', 'H': 'x.x.x.x.x.x.x.x.'}
THRASH = {'K': 'x..xx..xx..xx..x', 'S': '..x...x...x...x.', 'R': 'x.x.x.x.x.x.x.x.'}
DOBLE = {'K': 'xxxxxxxxxxxxxxxx', 'S': '....x.......x...', 'R': 'x...x...x...x...'}
GALOPE = {'K': 'x.xxx.xxx.xxx.xx', 'S': '....x.......x...', 'H': 'x...x...x...x...'}
MEDIO = {'K': 'x.....x.x.x.....', 'S': '........x.......', 'O': 'x...x...x...x...'}
REDOBLE = {'K': 'x...x...x...x...', 'S': 'xxxx............', 't': '....xxxx........', 'T': '........xxxx....', 'F': '............xxxx'}
CORTE = {'K': 'x..x..x...x.x...', 'S': 'x..x..x...x.xxxx', 'X': 'x..x..x.........'}
def C(p, k='C'): return {**p, k: 'x...............'}

def batalla1():  # "Urmeneta en llamas" - thrash en mi, 172 bpm
    t = Tema(172, 60)
    A = '0m 0m 0m 6p:2 0m 0m 5p:2 0m 0m 0m 3p:2 1p:2 | 0m 0m 0m 6p:2 0m 0m 8p:2 0m 7p:2 5p:2 3p:2'
    B = '0m 0m 1p 0m 0m 3p 0m 0m 1p 0m 0m 6p 0m 5p 3p 1p | 0m 0m 1p 0m 0m 3p 0m 0m 8p:4 7p:4'
    Cc = '0p:6 0m 0m 8p:6 0m 0m | 3p:6 3m 3m 7p:4 6p:4 | 0p:6 0m 0m 8p:6 0m 0m | 5p:6 5m 5m 1p:4 3p:4'
    D = '0m 0m 0m 0m 1m 1m 1m 1m 3m 3m 3m 3m 6m 6m 5m 5m'
    b = t.riff(0, A, 4); b = t.riff(b, B, 4); b = t.riff(b, Cc, 2); b = t.riff(b, A, 2); b = t.riff(b, D, 4); b = t.riff(b, Cc, 2)
    Q = '0p:3 - 0p:2 - - 1p:3 - 0p:2 - - | 0p:3 - 0p:2 - - 6p:4 5p:4'
    b = t.riff(b, Q, 4); b = t.riff(b, B, 4); b = t.riff(b, A, 2); assert b == 60, b
    d = t.bat(0, [C(T_), T_, T_, T_]); d = t.bat(d, [C(THRASH), THRASH, THRASH, REDOBLE]); d = t.bat(d, [C(THRASH), THRASH, THRASH, CORTE], 2)
    d = t.bat(d, [C(DOBLE), DOBLE, C(DOBLE, 'X'), DOBLE, C(DOBLE), DOBLE, C(DOBLE, 'X'), REDOBLE]); d = t.bat(d, [C(T_), T_, T_, CORTE])
    d = t.bat(d, [C(GALOPE), GALOPE, GALOPE, REDOBLE]); d = t.bat(d, [C(DOBLE), DOBLE, C(DOBLE, 'X'), DOBLE, C(DOBLE), DOBLE, C(DOBLE, 'X'), REDOBLE])
    d = t.bat(d, [C(MEDIO), MEDIO, C(MEDIO, 'X'), MEDIO, C(MEDIO), MEDIO, C(MEDIO, 'X'), CORTE]); d = t.bat(d, [C(DOBLE), DOBLE, C(THRASH), THRASH, C(DOBLE), DOBLE, C(THRASH), REDOBLE]); d = t.bat(d, [C(T_), T_, T_, CORTE]); assert d == 60, d
    M = '12n:3 15n:3 14n:2 12n:4 8n:4 | 7n:3 10n:3 8n:2 7n:4 3n:4 | 12n:3 15n:3 19n:2 18n:4 15n:4 | 17n:3 15n:3 13n:2 12n:8'
    t.lead(16, M, arm=-5); t.lead(20, M.replace('12n:8', '24n:8'), arm=-5)
    S = '12n 15n 19n 15n 12n 15n 19n 15n 13n 17n 20n 17n 13n 17n 20n 17n | 15n 19n 24n 19n 15n 19n 24n 19n 18n 15n 12n 15n 17n 13n 10n 13n'
    t.lead(28, S); t.lead(30, S, arm=7); t.lead(32, M, arm=-5); t.lead(36, M, arm=7)
    t.coro(40, 8, [52, 59, 64, 67]); t.lead(44, '12n:12 10n:4 | 8n:12 7n:4 | 15n:12 13n:4 | 12n:16', arm=-12)
    V = '24n 23n 24n 19n 15n 19n 24n 27n 29n 27n 24n 22n 19n 22n 24n:2 | 20n 24n 27n 24n 20n 17n 15n 17n 20n 22n 24n 27n 29n:4 | 31n 27n 24n 19n 31n 27n 24n 19n 30n 27n 24n 18n 30n 27n 24n 18n | 29n 24n 20n 17n 27n 24n 20n 15n 25n:4 24n:4'
    t.lead(48, V); t.lead(52, V, arm=-5); t.lead(56, '12n:8 15n:8 | 18n:8 17n:8 | 24n:8 22n:4 19n:4 | 18n:4 17n:4 15n:4 13n:4', arm=7)
    t.mezcla('batalla1')

def batalla2():  # "La Campana" - heavy con galope en re, 148 bpm
    t = Tema(148, 52, 38)
    A = '0m:2 0m 0m 0m:2 0m 0m 8p:2 7p:2 5p:4 | 0m:2 0m 0m 0m:2 0m 0m 10p:2 8p:2 7p:4'
    V = '0m:2 0m 0m 3m:2 3m 3m 5m:2 5m 5m 3m:2 3m 3m | 0m:2 0m 0m 3m:2 3m 3m 8p:4 7p:4'
    E = '8p:8 10p:8 | 0p:10 0m 0m 0m 0m 0m 0m | 8p:8 10p:8 | 12p:8 7p:8'
    b = t.riff(0, A, 4); b = t.riff(b, V, 4); b = t.riff(b, E, 2); b = t.riff(b, A, 2); b = t.riff(b, E, 2)
    P = '0p:4 - - 0m 0m 3p:4 - - 3m 3m | 5p:4 - - 5m 5m 8p:4 7p:4'
    b = t.riff(b, P, 4); b = t.riff(b, V, 4); assert b == 52, b
    d = t.bat(0, [C(GALOPE), GALOPE, GALOPE, REDOBLE], 2); d = t.bat(d, [C(T_), T_, T_, T_, C(GALOPE), GALOPE, GALOPE, REDOBLE])
    d = t.bat(d, [C(DOBLE), C(DOBLE, 'X'), C(DOBLE), REDOBLE], 2); d = t.bat(d, [C(GALOPE), GALOPE, GALOPE, CORTE]); d = t.bat(d, [C(DOBLE), C(DOBLE, 'X'), C(DOBLE), REDOBLE], 2)
    d = t.bat(d, [C(MEDIO), MEDIO, C(MEDIO, 'X'), REDOBLE], 2); d = t.bat(d, [C(GALOPE), GALOPE, C(GALOPE, 'X'), GALOPE, C(DOBLE), DOBLE, C(DOBLE, 'X'), CORTE]); assert d == 52, d
    M = '15n:2 14n:2 12n:4 17n:2 15n:2 14n:4 | 12n:6 7n:2 11n:4 12n:4 | 20n:2 19n:2 17n:4 22n:2 20n:2 19n:4 | 24n:8 23n:4 19n:4'
    arm = lambda n: -4 if n % 12 in (3, 8, 7, 11) else -5
    t.lead(16, M, 62, arm); t.lead(20, M, 62, arm); t.lead(28, M, 62, arm)
    t.lead(32, '12n:1 14n 15n 19n 15n 14n 12n 7n 14n 15n 17n 22n 17n 15n 14n 10n | 12n 15n 19n 24n 19n 15n 12n 7n 11n 14n 17n 23n 17n 14n 11n 7n | 20n 17n 15n 12n 15n 17n 20n 24n 22n 19n 17n 14n 17n 19n 22n 26n | 24n:8 23n:4 26n:4', 62)
    t.lead(6, '- - - - - - - - 24n:2 22n:2 20n:4 | - - - - - - - - 26n:2 24n:2 23n:4', 50, 12)
    t.coro(36, 8, [50, 57, 62, 65]); t.lead(36, '12n:6 14n:2 15n:8 | 17n:4 15n:4 14n:4 11n:4 | 12n:6 14n:2 19n:8 | 20n:4 19n:4 17n:4 14n:4', 62, arm); t.lead(40, '24n:6 22n:2 20n:4 19n:4 | 17n:6 19n:2 20n:4 17n:4 | 19n:12 15n:4 | 14n:8 11n:8', 62, arm)
    G = '12n 12n 15n 12n 19n 12n 15n 12n 20n 12n 15n 12n 19n 12n 15n 12n | 12n 12n 15n 12n 22n 12n 20n 12n 20n 19n 17n 15n 14n 11n 14n 17n'
    t.lead(44, G, 62); t.lead(46, G, 62, arm); t.lead(48, '24n:4 26n:4 27n:4 26n:4 | 24n:4 22n:4 20n:4 19n:4 | 20n:4 22n:4 24n:8 | 23n:16', 62, arm)
    t.mezcla('batalla2')

def jefe():  # "Nodriza" - blast y tritonos en do#, 196 bpm
    t = Tema(196, 56, 37)
    BL = {'K': 'x.x.x.x.x.x.x.x.', 'S': '.x.x.x.x.x.x.x.x', 'R': 'x...x...x...x...'}
    A = '0m 0m 0m 0m 0m 0m 6p:2 0m 0m 0m 0m 7p:2 6p:2 | 0m 0m 0m 0m 0m 0m 1p:2 0m 0m 0m 0m 4p:2 1p:2'
    G = '0p:3 0m 0m 6p:3 0m 0m 1p:3 0m 7p:2 | 0p:3 0m 0m 6p:3 0m 0m 13p:3 0m 12p:2'
    F = '0p:4 1p:4 4p:4 3p:4 | 6p:4 7p:4 6p:4 1p:4'
    H = '0p:12 0m 0m 0m 0m | 6p:12 6m 6m 6m 6m | 1p:12 1m 1m 1m 1m | 7p:8 6p:8'
    b = t.riff(0, A, 4); b = t.riff(b, G, 4); b = t.riff(b, F, 4); b = t.riff(b, H, 2); b = t.riff(b, A, 2); b = t.riff(b, F, 2)
    Z = '0m 0m - 0m 0m - 0p:2 0m 0m - 0m 6p:2 1p:2 | 0m 0m - 0m 0m - 0p:2 0m 0m - 0m 13p:2 12p:2'
    b = t.riff(b, Z, 4); b = t.riff(b, H, 1); b = t.riff(b, A, 2); assert b == 56, b
    d = t.bat(0, [C(DOBLE), DOBLE, DOBLE, REDOBLE], 2); d = t.bat(d, [C(MEDIO), MEDIO, C(MEDIO, 'X'), REDOBLE], 2)
    d = t.bat(d, [C(BL), BL, C(BL, 'X'), BL], 2); d = t.bat(d, [C(DOBLE), C(DOBLE, 'X'), C(DOBLE), REDOBLE], 2); d = t.bat(d, [C(THRASH), THRASH, THRASH, CORTE]); d = t.bat(d, [C(BL), BL, C(BL, 'X'), REDOBLE])
    ZB = {'K': 'xx.xx.x.xx.xx.x.', 'S': '........x.......', 'O': 'x...x...x...x...'}
    d = t.bat(d, [C(ZB), ZB, C(ZB, 'X'), ZB, C(ZB), ZB, C(ZB, 'X'), REDOBLE]); d = t.bat(d, [C(MEDIO), C(MEDIO, 'X'), C(MEDIO), REDOBLE]); d = t.bat(d, [C(DOBLE), DOBLE, C(BL, 'X'), REDOBLE]); assert d == 56, d
    t.coro(16, 8, [49, 56, 61, 64]); t.coro(24, 8, [49, 55, 61, 67])
    t.lead(24, '12n:6 13n:2 16n:4 13n:4 | 18n:6 19n:2 18n:8 | 13n:6 16n:2 13n:4 12n:4 | 19n:8 18n:8', 61, 7)
    t.lead(28, '24n:6 25n:2 24n:4 19n:4 | 18n:6 19n:2 24n:8 | 25n 24n 19n 18n 25n 24n 19n 18n 16n 13n 12n 13n 16n 18n 19n 24n | 25n:8 24n:8', 61, -5)
    t.coro(40, 12, [49, 55, 61, 64]); t.lead(44, '24n:3 23n:3 24n:2 18n:8 | 19n:3 18n:3 16n:2 13n:8 | 24n:3 25n:3 24n:2 30n:8 | 28n:4 25n:4 24n:4 19n:4', 61, 7); t.lead(52, '12n 18n 24n 18n 13n 19n 25n 19n 12n 18n 24n 18n 16n 22n 28n 22n | 25n 24n 19n 18n 16n 13n 12n 13n 16n 18n 19n 24n 25n 28n 30n 31n | 30n:8 28n:8 | 25n:8 24n:8', 61, -5)
    t.mezcla('jefe')

def menu():  # "Valle oscuro" - doom lento en mi, 84 bpm
    t = Tema(84, 16)
    P = '0n:2 7n:2 12n:2 15n:2 19n:2 15n:2 12n:2 7n:2 | -4n:2 3n:2 8n:2 12n:2 15n:2 12n:2 8n:2 3n:2 | -2n:2 5n:2 10n:2 14n:2 17n:2 14n:2 10n:2 5n:2 | -5n:2 2n:2 7n:2 11n:2 14n:2 11n:2 7n:2 2n:2'
    for b in (0, 4, 8, 12): t.limpia(b, P, 52)
    t.coro(0, 4, [52, 59, 64]); t.coro(4, 4, [52, 60, 64]); t.coro(8, 8, [52, 59, 67])
    R = '0p:12 0m:2 0m:2 | 8p:12 8m:2 8m:2 | 10p:12 10m:2 10m:2 | 7p:8 11p:4 7p:4'
    t.riff(4, R, 3)
    t.bat(2, [{'F': '............x.x.'}, {'F': 'x...x...x.x.xxxx'}])
    t.bat(4, [C(MEDIO), MEDIO, C(MEDIO, 'X'), REDOBLE], 3)
    t.lead(8, '12n:8 15n:4 14n:4 | 15n:6 19n:2 20n:8 | 22n:8 20n:4 19n:4 | 18n:8 14n:8 | 24n:8 22n:4 19n:4 | 20n:6 19n:2 15n:8 | 17n:8 14n:4 10n:4 | 11n:16', 64, -12)
    t.mezcla('menu', capas=False)

if __name__ == '__main__':
    quiere = [a for a in sys.argv[1:] if not a.startswith('-')]
    for f in (menu, batalla1, batalla2, jefe):
        if not quiere or f.__name__ in quiere: f()
