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

def golpe_medio(t, f, k, d):
    """Golpe que SI se oye en un parlante de celular: fundamental 150-400 Hz mas armonicos por saturacion."""
    return np.tanh(3.5 * tono(f * (1 + 2.4 * np.exp(-t * k)))) * np.exp(-t * d)

def explosion(seed, tam):
    """v1.1. tam 0..1. Capas: transiente, golpe en medios, cuerpo, subgrave, llamarada, escombros, cola y eco de cerros."""
    r = np.random.default_rng(seed); dur = 1.1 + 3.0 * tam; t = T(dur); n = len(t); tr = r.uniform(.9, 1.12)
    crack = f_(r.normal(size=n), 'high', 1100) * np.exp(-t * (80 - 42 * tam))
    for _ in range(1 + int(3 * tam)):                                       # detonaciones multiples
        d = int(SR * r.uniform(.014, .07 + .07 * tam)); crack[d:] += r.uniform(.4, .8) * crack[:n - d].copy()
    golpe = golpe_medio(t, tr * (215 - 75 * tam), 34 - 12 * tam, 15 - 8 * tam) + .7 * golpe_medio(t, tr * (338 - 120 * tam), 45, 24 - 10 * tam)
    am = np.exp(-t * (5.2 - 3.5 * tam)) * (1 + .35 * f_(r.normal(size=n), 'low', 14, 1) / .02 * .05)
    cuerpo = np.tanh(rms1(barrido(r.normal(size=n), 6800 - 1800 * tam, 330 - 110 * tam, .09 + .2 * tam)) * (5 + 5 * tam)) * am
    medios = np.tanh(3 * rms1(f_(r.normal(size=n), 'band', [170, 620]))) * np.exp(-t * (7 - 4.6 * tam))
    sub = np.tanh(2.6 * tono(tr * (34 + 90 * np.exp(-t * (16 - 7 * tam))))) * np.exp(-t * (7 - 4.6 * tam))
    llama = rms1(barrido(r.normal(size=n), 400, 2100, .18 + .2 * tam, 'band', 1.2)) * np.minimum(1, t / (.05 + .1 * tam)) * np.exp(-t * (4 - 2 * tam))
    esc = np.zeros(n)
    for _ in range(int(18 + 130 * tam)):
        i = int((.1 + r.beta(1.5, 2.6) * (dur - .3)) * SR); m = int(SR * r.uniform(.01, .07)); tt = np.arange(m) / SR
        fr = r.uniform(350, 3800); q = (r.normal(size=m) * .6 + np.sin(2 * np.pi * fr * tt)) * np.exp(-tt * r.uniform(60, 260))
        esc[i:i + m] += r.uniform(.1, .7) * np.exp(-i / SR * .9) * q[:max(0, n - i)]
    x = .8 * rms1(crack) + 1.15 * golpe + .85 * cuerpo + (.6 + .3 * tam) * medios + (.30 + .32 * tam) * sub + .45 * llama + .34 * rms1(esc)
    x = np.tanh(x * 1.7)
    eco = np.zeros(n + int(SR * 1.5)); eco[:n] = x
    for d, g in ((.21, .20), (.43, .13), (.78, .08)):                       # rebote en los cerros, cada vez mas opaco
        k = int(SR * d * r.uniform(.9, 1.1)); y = f_(x, 'band', [140, 1500 - 900 * d]); eco[k:k + n] += (g * tam * 1.6 * y)[:len(eco) - k]
    x = sala(eco, .5 + 2.0 * tam, 7 - 4.6 * tam, [180, 3600], .2 + .2 * tam, seed)
    fin = int(SR * (dur + .4 + 1.3 * tam)); x = x[:fin]
    return x * np.minimum(1, np.linspace(len(x) / (SR * .4), 0, len(x)))

# Voz propia de cada material: se suma a la explosion
def mat_roca(seed):
    r = np.random.default_rng(seed); t = T(1.3); x = np.zeros(len(t))
    for k in range(26):
        i = int((0 if k < 4 else r.beta(1.2, 2.6) * 1.05) * SR); m = int(SR * r.uniform(.04, .16)); tt = np.arange(m) / SR; f = r.uniform(130, 620)
        q = (tono(f * (1 + .6 * np.exp(-tt * 60))) + f_(r.normal(size=m), 'band', [f, f * 4]) * 1.6) * np.exp(-tt * r.uniform(22, 60)); m = min(m, len(x) - i); x[i:i + m] += r.uniform(.3, 1) * q[:m]
    return np.tanh(1.6 * x)
def mat_metal(seed):
    r = np.random.default_rng(seed); t = T(1.5); b = r.uniform(170, 260)
    x = sum(g * np.sin(2 * np.pi * b * k * t + 2.2 * np.sin(2 * np.pi * b * .37 * t) * np.exp(-t * 7)) * np.exp(-t * d) for k, g, d in ((1, 1, 5), (1.58, .8, 6), (2.24, .7, 7), (2.92, .5, 9), (4.17, .45, 12), (5.43, .3, 15)))
    for _ in range(7): i = int(r.uniform(.12, 1) * SR); m = int(.2 * SR); x[i:i + m] += .5 * metal(int(r.integers(1, 999)))[:min(m, len(x) - i)]
    return sala(np.tanh(1.3 * x + f_(r.normal(size=len(t)), 'high', 1500) * np.exp(-t * 60)), .7, 6, [300, 5000], .25)
def mat_cristal(seed):
    r = np.random.default_rng(seed); t = T(1.5); x = .8 * f_(r.normal(size=len(t)), 'high', 3000) * np.exp(-t * 26)
    for k in range(48):
        i = int(r.beta(1, 3.2) * 1.2 * SR); m = min(int(SR * .25), len(x) - i); tt = np.arange(m) / SR; x[i:i + m] += r.uniform(.1, .5) * np.sin(2 * np.pi * r.uniform(1500, 6800) * tt) * np.exp(-tt * r.uniform(14, 55))
    return sala(x, .8, 5, [1000, 9000], .3)
def mat_plasma(seed):
    r = np.random.default_rng(seed); t = T(1.1); f = 260 + 1900 * np.exp(-t * r.uniform(7, 10)); mo = np.sin(2 * np.pi * 47 * t)
    return sala(np.tanh(2.4 * tono(f * (1 + .22 * mo)) + .9 * f_(r.normal(size=len(t)), 'band', [700, 4200]) * (mo > -.2)) * np.exp(-t * 4.6), .7, 6, [300, 6000], .3)

def derrumbe():
    x = explosion(91, .95); r = np.random.default_rng(5); n = len(x)
    for _ in range(70):
        i = int((.15 + 2.1 * r.beta(1.5, 2.2)) * SR); m = int(SR * r.uniform(.05, .22)); tt = np.arange(m) / SR
        p = f_(r.normal(size=m), 'band', [r.uniform(90, 400), r.uniform(900, 2800)]) * np.exp(-tt * 26); m = min(m, n - i)
        if m > 0: x[i:i + m] += .9 * r.uniform(.3, 1) * p[:m]
    return np.tanh(x * 1.2)

def misil(seed):
    """Encendido (golpe + chasquido) y motor que se aleja."""
    r = np.random.default_rng(seed); t = T(1.25); n = len(t); tr = r.uniform(.92, 1.1)
    golpe = golpe_medio(t, 175 * tr, 38, 19); clic = f_(r.normal(size=n), 'high', 1800) * np.exp(-t * 120)
    ig = np.minimum(1, np.maximum(0, t - .035) / .03)
    jet = rms1(barrido(r.normal(size=n), 700, 4200 * tr, .2, 'band', 1.0)) * ig * np.exp(-t * 3.6)
    rug = np.tanh(4 * f_(r.normal(size=n), 'band', [150, 720])) * ig * np.exp(-t * 3.9) * (1 + .3 * np.sin(2 * np.pi * 31 * t))
    doppler = np.tanh(2 * tono(tr * (330 - 190 * np.minimum(1, t / .9)))) * ig * np.exp(-t * 4) * .28
    return np.tanh(1.5 * (1.05 * golpe + .6 * clic + .8 * jet + .85 * rug + doppler)) * np.minimum(1, (t[-1] - t) / .2)

def canon(seed):
    """Canon automatico pesado: boca, cerrojo y casquillo."""
    r = np.random.default_rng(seed); t = T(.34); n = len(t); tr = r.uniform(.93, 1.08)
    x = 1.0 * f_(r.normal(size=n), 'high', 1000) * np.exp(-t * 75) + 1.5 * golpe_medio(t, 148 * tr, 55, 27) + .5 * tono(58 + 130 * np.exp(-t * 60)) * np.exp(-t * 26)
    x += 1.1 * f_(r.normal(size=n), 'band', [230, 1500]) * np.exp(-t * 30)
    for d, f, g in ((.045, 1900, .16), (.07, 2700, .10)):
        tt = np.maximum(0, t - d); x += g * (np.sin(2 * np.pi * f * tr * tt) + np.sin(2 * np.pi * f * 1.47 * tt)) * np.exp(-tt * 75) * (t > d)
    return np.tanh(2.3 * x)

def racimo():
    x = misil(40); r = np.random.default_rng(2); t = T(.6)
    tubos = np.zeros(len(x))
    for k in range(3): i = int(k * .055 * SR); tubos[i:i + len(t)] += golpe_medio(t, 130 + 22 * k, 30, 13) + .5 * f_(r.normal(size=len(t)), 'band', [300, 2500]) * np.exp(-t * 30)
    return np.tanh(.8 * x + tubos)

def laser():  # loop exacto de 1 s: zumbido electrico con batido y chisporroteo
    t = T(1.0); x = sum(np.sin(2 * np.pi * f * t + d * np.sin(2 * np.pi * m * t)) * g for f, m, d, g in ((165, 6, 1.4, .8), (168, 9, 1.1, .7), (330, 55, .9, .7), (497, 11, 2, .5), (990, 165, 1.3, .35), (1984, 29, 2, .2)))
    r = np.random.default_rng(1); q = np.fft.rfft(r.normal(size=len(t))); fr = np.fft.rfftfreq(len(t), 1 / SR); q[(fr < 1800) | (fr > 7500)] = 0
    return np.tanh(2.1 * x) * .72 + rms1(np.fft.irfft(q, len(t))) * .34 * (1 + .8 * np.sin(2 * np.pi * 55 * t))

def laser_on():
    t = T(.5); r = np.random.default_rng(4); car = tono(180 + 1500 * np.minimum(1, t / .13) ** 2 - 1200 * np.clip((t - .13) / .2, 0, 1)); des = np.maximum(0, t - .13)
    return np.tanh(2.6 * car) * np.where(t < .13, (t / .13) ** 1.5, np.exp(-des * 9)) + .9 * f_(r.normal(size=len(t)), 'high', 1200) * np.exp(-des * 32) * (t > .13) + golpe_medio(des, 190, 30, 18) * (t > .13)

def tesla(seed):
    r = np.random.default_rng(seed); t = T(.75); n = len(t); g = np.zeros(n); i = 0
    while i < n:
        m = int(SR * r.uniform(.002, .018)); g[i:i + m] = r.choice([0, .25, .6, 1]); i += m
    x = f_(r.normal(size=n), 'high', 1800) * g * np.exp(-t * 6) + .7 * sg.square(2 * np.pi * 100 * t) * g * np.exp(-t * 7)
    x += 1.5 * f_(r.normal(size=n), 'high', 500) * np.exp(-t * 60) + 1.0 * golpe_medio(t, 190, 40, 16) + .8 * f_(r.normal(size=n), 'band', [300, 1800]) * g * np.exp(-t * 7) + .35 * tono(45 + 130 * np.exp(-t * 25)) * np.exp(-t * 9)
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
def trueno(seed):
    r = np.random.default_rng(seed); t = T(4.6); n = len(t); x = np.zeros(n)
    for k in range(9): i = int((0 if k == 0 else r.uniform(.05, 1.7)) * SR); u = t[:n - i]; x[i:] += r.uniform(.4, 1) * f_(r.normal(size=n - i), 'band', [110, r.uniform(500, 2400) if k < 3 else 520]) * np.exp(-u * r.uniform(1.4, 6))
    return sala(np.tanh(2.6 * x), 2.2, 2, [110, 1400], .35) 
def sirena():  # loop exacto de 8 s: sirena mecanica de ciudad, sube y baja, lejana
    t = T(8.0); f = 290 + 255 * (.5 - .5 * np.cos(2 * np.pi * t / 8)) ** .7; ph = 2 * np.pi * np.cumsum(np.round(f.mean() * 8) / 8 / f.mean() * f) / SR
    x = np.tanh(2.2 * (np.sin(ph) + .45 * np.sin(2 * ph + .6) + .3 * np.sin(3 * ph))); ir = np.zeros(int(SR * 1.1)); ir[0] = 1
    for d, g in ((.17, .5), (.33, .4), (.62, .28), (1.0, .18)): ir[int(d * SR)] = g
    y = np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(ir, len(x)), len(x)); q = np.fft.rfft(y); fr = np.fft.rfftfreq(len(y), 1 / SR); q *= 1 / (1 + (fr / 1300) ** 4) ** .5; return np.fft.irfft(q, len(y))
def motor(tipo):  # paso de nave con doppler
    t = T(3.2); r = np.random.default_rng(9 + tipo); u = t - 1.5; dop = 1.16 - .32 / (1 + np.exp(-u * 4)); b = (92, 210)[tipo]; env = np.exp(-(u / (.75, .6)[tipo]) ** 2)
    if tipo == 0: x = sum(sg.sawtooth(2 * np.pi * np.cumsum(b * k * dop) / SR) for k in (1, 1.013, 2.005, 3.01)) * .4 + 1.3 * f_(r.normal(size=len(t)), 'band', [260, 1900])
    else: x = tono(b * dop * 2 + 30 * np.sin(2 * np.pi * 7 * t)) + .7 * tono(b * dop * 3.02 + 40 * np.sin(2 * np.pi * 5 * t)) + .4 * tono(b * 4.5 * dop)
    return np.tanh(1.7 * x) * env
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

S = {**{f'exp_s{i}': (lambda i=i: explosion(10 + i, .08 + .045 * i)) for i in range(6)},
     **{f'exp_m{i}': (lambda i=i: explosion(20 + i, .40 + .055 * i)) for i in range(5)},
     **{f'exp_l{i}': (lambda i=i: explosion(30 + i, .82 + .08 * i)) for i in range(3)},
     **{f'mat_{k}{i}': (lambda f=f, i=i: f(50 + i)) for k, f in (('roca', mat_roca), ('metal', mat_metal), ('cristal', mat_cristal), ('plasma', mat_plasma)) for i in range(2)},
     'trueno0': lambda: trueno(3), 'trueno1': lambda: trueno(8), 'sirena': sirena, 'motor0': lambda: motor(0), 'motor1': lambda: motor(1),
     'derrumbe': derrumbe, **{f'misil{i}': (lambda i=i: misil(i)) for i in range(4)}, **{f'canon{i}': (lambda i=i: canon(i)) for i in range(6)},
     'racimo': racimo, 'laser': laser, 'laser_on': laser_on, 'tesla0': lambda: tesla(1), 'tesla1': lambda: tesla(6), 'agujero': agujero, 'pulso': pulso,
     'metal0': lambda: metal(1), 'metal1': lambda: metal(2), 'metal2': lambda: metal(3), 'escudo': escudo, 'alarma': alarma, 'bocina': bocina, 'silbido': silbido,
     'bono': lambda: arpa([64, 69, 73, 76]), 'desbloqueo': lambda: arpa([52, 59, 64, 68, 71, 76], .09, .6), 'compra': lambda: arpa([71, 78], .06), 'clic': clic, 'vacio': vacio, 'apagon': apagon}

if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True); tot = 0
    for k, fn in S.items():
        x = np.asarray(fn(), float); assert np.isfinite(x).all(), k
        if k not in ('laser', 'sirena'): x[-60:] *= np.linspace(1, 0, 60)
        x = np.tanh(1.25 * x / np.abs(x).max()) if k[:3] in ('exp', 'der', 'pul', 'can', 'mis') else x; x = x / np.abs(x).max() * .94; w = OUT / (k + '.wav')
        with wave.open(str(w), 'wb') as f: f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes((x * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '4', w.with_suffix('.ogg')], check=True); w.unlink()
        tot += w.with_suffix('.ogg').stat().st_size
    print(len(S), 'efectos', tot // 1024, 'KB')
