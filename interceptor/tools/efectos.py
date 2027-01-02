#!/usr/bin/env python3
"""INTERCEPTOR - efectos de sonido sintetizados por capas (sin samples externos).
Explosion = estallido (crack) + cuerpo (ruido con filtro que se cierra) + subgrave + escombros + cola."""
import subprocess, sys, wave
from pathlib import Path
import numpy as np
from scipy import signal as sg
SR = 44100
OUT = Path(__file__).resolve().parent.parent / 'audio' / 'sfx'
T = lambda s: np.arange(int(SR * s)) / SR
def f_(x, k, fc, o=2): return sg.sosfilt(sg.butter(o, fc, k, fs=SR, output='sos'), x)
def rms1(x): return x / (np.abs(x).max() + 1e-9)
def barrido(x, f0, f1, tau, tipo='low', q=.8):
    """Filtro de estado variable con corte exponencial f0->f1."""
    fc = f1 + (f0 - f1) * np.exp(-np.arange(len(x)) / SR / tau)
    g = np.tan(np.pi * np.minimum(fc, SR * .45) / SR); k = 1 / q
    y = np.empty_like(x); a = b = 0.0
    for i in range(len(x)):
        gi = g[i]; h = 1 / (1 + gi * (gi + k)); v3 = x[i] - b
        v1 = h * a + gi * h * v3; v2 = b + gi * v1
        a = 2 * v1 - a; b = 2 * v2 - b
        y[i] = v2 if tipo == 'low' else v1 if tipo == 'band' else x[i] - k * v1 - v2
    return y
def tono(f, fase=0): return np.sin(2 * np.pi * np.cumsum(f) / SR + fase)
def marron(r, n): return rms1(f_(r.normal(size=n), 'low', 120, 1))
def sala(x, dur, dec, band, mix, seed=1):
    t = T(dur); r = np.random.default_rng(seed)
    ir = f_(r.normal(size=len(t)), 'band', band) * np.exp(-t * dec); ir[0] = 0; ir /= np.sqrt((ir ** 2).sum())
    return np.concatenate([x, np.zeros(len(t) - 1)]) + mix * sg.fftconvolve(x, ir)

def explosion(seed, tam):
    """tam 0..1: de estallido aereo a detonacion gigante."""
    r = np.random.default_rng(seed); dur = .9 + 2.6 * tam; t = T(dur); n = len(t)
    crack = f_(r.normal(size=n), 'high', 1500) * np.exp(-t * (95 - 45 * tam))
    dos = np.roll(crack, int(SR * r.uniform(.012, .03))) * .6
    cuerpo = barrido(r.normal(size=n), 7500 - 2000 * tam, 190 - 90 * tam, .07 + .16 * tam) * np.exp(-t * (5.5 - 3.7 * tam))
    cuerpo = np.tanh(rms1(cuerpo) * (4 + 4 * tam))
    f0 = r.uniform(.94, 1.06); sub = np.tanh(2.6 * tono(f0 * (33 + 95 * np.exp(-t * (16 - 7 * tam))))) * np.exp(-t * (6.5 - 4.6 * tam))
    medio = np.tanh(3 * tono(f0 * (70 + 260 * np.exp(-t * 30)))) * np.exp(-t * 20)
    rug = marron(r, n) * (1 + .7 * np.sin(2 * np.pi * (6 + 3 * r.random()) * t)) * np.exp(-t * (3.5 - 2.3 * tam)) * np.minimum(1, t / .05)
    esc = np.zeros(n)
    for _ in range(int(14 + 90 * tam)):                       # escombros y chispas que caen
        i = int((.08 + r.beta(1.4, 3) * (dur - .25)) * SR); m = int(SR * r.uniform(.008, .05)); tt = np.arange(m) / SR
        g = r.uniform(.1, .6) * np.exp(-i / SR * 1.1)
        fr = r.uniform(600, 5200); p = (r.normal(size=m) * .7 + np.sin(2 * np.pi * fr * tt)) * np.exp(-tt * r.uniform(90, 300))
        esc[i:i + m] += g * p[:max(0, n - i)]
    x = .85 * rms1(crack + dos) + (.75 + .25 * tam) * cuerpo + (.6 + .7 * tam) * sub + .55 * medio + .8 * tam * rug + .30 * rms1(esc)
    x = np.tanh(x * 1.5); x = sala(x, .5 + 1.9 * tam, 7 - 4.4 * tam, [120, 3200], .22 + .2 * tam, seed)
    return x * np.minimum(1, np.linspace(len(x) / (SR * .25), 0, len(x)))

def derrumbe():
    x = explosion(91, .95); r = np.random.default_rng(5); n = len(x)
    for _ in range(70):
        i = int((.15 + 2.1 * r.beta(1.5, 2.2)) * SR); m = int(SR * r.uniform(.05, .22)); tt = np.arange(m) / SR
        p = f_(r.normal(size=m), 'band', [r.uniform(90, 400), r.uniform(900, 2800)]) * np.exp(-tt * 26); m = min(m, n - i)
        if m > 0: x[i:i + m] += .9 * r.uniform(.3, 1) * p[:m]
    return np.tanh(x * 1.2)

def misil(seed):
    r = np.random.default_rng(seed); t = T(.95); n = len(t)
    golpe = tono(55 + 150 * np.exp(-t * 40)) * np.exp(-t * 22)
    clic = f_(r.normal(size=n), 'high', 2500) * np.exp(-t * 160)
    jet = barrido(r.normal(size=n), 900, 5200, .22, 'band', 1.1) * np.minimum(1, t / .025) * np.exp(-t * 4.2)
    rugido = np.tanh(3 * f_(r.normal(size=n), 'band', [90, 480])) * np.exp(-t * 5)
    return np.tanh(1.3 * (1.1 * golpe + .7 * clic + .95 * rms1(jet) + .55 * rugido)) * np.minimum(1, (t[-1] - t) / .1)

def canon(seed):
    r = np.random.default_rng(seed); t = T(.24); n = len(t)
    x = .9 * f_(r.normal(size=n), 'high', 900) * np.exp(-t * 85) + 1.2 * tono(62 + 240 * np.exp(-t * 70)) * np.exp(-t * 30)
    x += .7 * f_(r.normal(size=n), 'band', [250, 1700]) * np.exp(-t * 38)
    tt = np.maximum(0, t - .055); x += .12 * np.sin(2 * np.pi * r.uniform(2800, 3500) * tt) * np.exp(-tt * 70) * (t > .055)
    return np.tanh(2.2 * x)

def racimo():
    x = misil(40); r = np.random.default_rng(2); t = T(.5)
    return x + .8 * np.pad(np.tanh(2 * tono(38 + 90 * np.exp(-t * 18))) * np.exp(-t * 8), (0, len(x) - len(t)))

def laser():  # loop exacto de 1 s
    t = T(1.0); x = sum(np.sin(2 * np.pi * f * t + 1.8 * np.sin(2 * np.pi * m * t)) * g for f, m, g in ((110, 7, .8), (220, 11, .7), (331, 13, .5), (880, 23, .35), (1763, 29, .2)))
    r = np.random.default_rng(1); q = np.fft.rfft(r.normal(size=len(t))); fr = np.fft.rfftfreq(len(t), 1 / SR); q[(fr < 2500) | (fr > 8000)] = 0
    return np.tanh(1.8 * x) * .7 + rms1(np.fft.irfft(q, len(t))) * .3 * (1 + .6 * np.sin(2 * np.pi * 40 * t))

def laser_on():
    t = T(.35); return np.tanh(3 * tono(140 + 2400 * np.exp(-t * 16))) * np.exp(-t * 9)

def tesla(seed):
    r = np.random.default_rng(seed); t = T(.75); n = len(t); g = np.zeros(n); i = 0
    while i < n:
        m = int(SR * r.uniform(.002, .018)); g[i:i + m] = r.choice([0, .25, .6, 1]); i += m
    x = f_(r.normal(size=n), 'high', 1800) * g * np.exp(-t * 6) + .7 * sg.square(2 * np.pi * 100 * t) * g * np.exp(-t * 7)
    x += 1.2 * f_(r.normal(size=n), 'high', 500) * np.exp(-t * 70) + .9 * tono(45 + 130 * np.exp(-t * 25)) * np.exp(-t * 9)
    return sala(np.tanh(1.7 * x), .6, 7, [400, 6000], .25)

def agujero():
    t = T(2.6); r = np.random.default_rng(3); e = np.minimum(1, t / .5) * np.exp(-np.maximum(0, t - 1.5) * 2.5)
    x = tono(38 + 14 * np.sin(2 * np.pi * 3 * t)) + .5 * tono(300 * np.exp(-t * 1.1) + 40) + .5 * barrido(r.normal(size=len(t)), 4000, 150, .6, 'band', 3)
    return np.tanh(2 * x) * e

def pulso():
    t = T(1.1); r = np.random.default_rng(8)
    sube = (tono(60 * 2 ** (t * 3.6)) * .6 + f_(r.normal(size=len(t)), 'high', 1500) * .35) * (t / t[-1]) ** 2
    camp = T(3.5); bell = sum(g * np.sin(2 * np.pi * 146.8 * k * camp) * np.exp(-camp * d) for k, g, d in ((1, 1, .9), (2, .7, 1.3), (2.4, .55, 1.6), (3, .4, 2), (4.1, .3, 3), (5.4, .25, 4)))
    e = explosion(77, 1.0); out = np.zeros(len(t) + max(len(camp), len(e)))
    out[:len(t)] += sube; out[len(t):len(t) + len(camp)] += .5 * bell; out[len(t):len(t) + len(e)] += e
    return np.tanh(out * 1.1)

def metal(seed):
    r = np.random.default_rng(seed); t = T(.3)
    x = sum(np.sin(2 * np.pi * f * t) * np.exp(-t * r.uniform(18, 40)) for f in r.uniform(420, 4200, 7)) / 3
    return np.tanh(1.5 * (x + f_(r.normal(size=len(t)), 'high', 2000) * np.exp(-t * 130)))

def escudo():
    t = T(.5); return (tono(900 + 700 * np.exp(-t * 12)) + .6 * tono(1357 + 900 * np.exp(-t * 9))) * np.exp(-t * 9)
def alarma():
    t = T(1.5); f = 420 + 260 * sg.sawtooth(2 * np.pi * (1 / .75) * t, .8); return np.tanh(2.5 * f_(sg.square(2 * np.pi * np.cumsum(f) / SR), 'low', 2600)) * .6 * np.minimum(1, (t[-1] - t) / .1)
def bocina():
    t = T(3.0); e = np.minimum(1, t / .25) * np.minimum(1, (t[-1] - t) / .9); b = 41.2 * (1 - .03 * np.exp(-t * 2))
    x = sum(sg.sawtooth(2 * np.pi * np.cumsum(b * k * np.ones(len(t))) / SR) for k in (1, 1.006, 1.5, 2.0, 2.83))
    return sala(np.tanh(1.4 * f_(x, 'low', 1100)) * e, 1.5, 3, [80, 1500], .35)
def silbido():
    t = T(1.3); r = np.random.default_rng(4); f = 1900 * 2 ** (-t * 1.3)
    return (tono(f) * .5 + barrido(r.normal(size=len(t)), 3800, 700, .6, 'band', 2) * .6) * np.minimum(1, t / .3) * np.minimum(1, (t[-1] - t) / .15)
def arpa(ns, paso=.07, dur=.35):
    out = np.zeros(int(SR * (paso * len(ns) + dur)))
    for i, m in enumerate(ns):
        t = T(dur); f = 440 * 2 ** ((m - 69) / 12); x = (np.sin(2 * np.pi * f * t) + .35 * sg.square(2 * np.pi * f * t) + .3 * np.sin(4 * np.pi * f * t)) * np.exp(-t * 10)
        k = int(i * paso * SR); out[k:k + len(x)] += x
    return out
def clic():
    t = T(.07); return tono(1300 * np.exp(-t * 20) + 300) * np.exp(-t * 60)
def vacio():
    t = T(.09); return sg.square(2 * np.pi * 130 * t) * np.exp(-t * 40)
def apagon():
    t = T(1.0); return np.tanh(3 * tono(420 * np.exp(-t * 3.2) + 30)) * np.exp(-t * 2.5)

S = {**{f'exp_s{i}': (lambda i=i: explosion(10 + i, .10 + .06 * i)) for i in range(4)},
     **{f'exp_m{i}': (lambda i=i: explosion(20 + i, .42 + .07 * i)) for i in range(3)},
     **{f'exp_l{i}': (lambda i=i: explosion(30 + i, .84 + .08 * i)) for i in range(2)},
     'derrumbe': derrumbe, **{f'misil{i}': (lambda i=i: misil(i)) for i in range(3)}, **{f'canon{i}': (lambda i=i: canon(i)) for i in range(4)},
     'racimo': racimo, 'laser': laser, 'laser_on': laser_on, 'tesla0': lambda: tesla(1), 'tesla1': lambda: tesla(6), 'agujero': agujero, 'pulso': pulso,
     'metal0': lambda: metal(1), 'metal1': lambda: metal(2), 'metal2': lambda: metal(3), 'escudo': escudo, 'alarma': alarma, 'bocina': bocina, 'silbido': silbido,
     'bono': lambda: arpa([64, 69, 73, 76]), 'desbloqueo': lambda: arpa([52, 59, 64, 68, 71, 76], .09, .6), 'compra': lambda: arpa([71, 78], .06), 'clic': clic, 'vacio': vacio, 'apagon': apagon}

if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True); tot = 0
    for k, fn in S.items():
        x = np.asarray(fn(), float); assert np.isfinite(x).all(), k
        if k != 'laser': x[-60:] *= np.linspace(1, 0, 60)
        x = x / np.abs(x).max() * .94; w = OUT / (k + '.wav')
        with wave.open(str(w), 'wb') as f: f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes((x * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '4', w.with_suffix('.ogg')], check=True); w.unlink()
        tot += w.with_suffix('.ogg').stat().st_size
    print(len(S), 'efectos', tot // 1024, 'KB')
