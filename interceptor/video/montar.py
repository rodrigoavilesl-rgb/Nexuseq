"""Montaje del trailer: envejece las tomas en b/n, mezcla el audio y codifica. Uso: python3 video/montar.py <carpeta de tomas>"""
import json, os, subprocess, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image
from scipy.signal import butter, sosfilt, fftconvolve, lfilter
D = sys.argv[1]; R = os.path.dirname(os.path.abspath(__file__)) + '/..'; F, SR, W, H = 30, 44100, 1080, 1920; COMPAS = 240 / 172
TOMAS = json.loads(subprocess.run(['node', '--input-type=module', '-e', f"import {{TOMAS}} from '{R}/video/tomas.mjs'; console.log(JSON.stringify(TOMAS.map(t=>({{id:t[0],viejo:t[3],n:t.cuadros}}))))"], capture_output=True, text=True, check=True).stdout)
a = 0
for t in TOMAS: t['a'] = a; a += t['n']
TOTAL = a; CORTE = next(t['a'] for t in TOMAS if not t['viejo'])
yy, xx = np.mgrid[0:H, 0:W]; VIN = (1 - .62 * np.clip(((xx / W - .5) ** 2 * 2.1 + (yy / H - .5) ** 2 * 2.1), 0, 1) ** 1.1 * 1.5).clip(.12, 1).astype('f4')

def cuadro(q):
    k, src, viejo, i, n = q; im = Image.open(src).convert('RGB'); dst = f'{D}/montaje/{k:05d}.jpg'
    if im.size != (W, H): im = im.resize((W, H), Image.LANCZOS)
    r = np.random.default_rng(k)
    if viejo:
        g = np.asarray(im.convert('L'), 'f4') / 255; g = np.clip(g * 1.28, 0, 1) ** .78; g = g * g * (3 - 2 * g) * .55 + g * .45
        dx, dy = int(r.normal(0, 1.6)), int(r.normal(0, 2.6)) + (26 if r.random() < .018 else 0); g = np.roll(g, (dy, dx), (0, 1))
        gr = np.kron(r.normal(0, 1, (H // 2, W // 2)).astype('f4'), np.ones((2, 2), 'f4')); g = (g * .9 + .05 + gr * .052) * VIN * (1 + r.normal(0, .035))
        for _ in range(r.integers(0, 3)): # rayas
            x = int(r.integers(20, W - 20)); g[:, x:x + int(r.integers(1, 3))] += r.choice([.3, -.25]) * r.random()
        if (k // 9) % 4 == 1: x = (k // 9 * 331) % (W - 40) + 20; g[:, x:x + 2] += .17
        for _ in range(r.integers(0, 7)): # polvo
            x, y, s = int(r.integers(0, W - 30)), int(r.integers(0, H - 30)), int(r.integers(3, 15)); m = (xx[:s, :s] - s / 2) ** 2 + (yy[:s, :s] - s / 2) ** 2 < (s / 2) ** 2 * r.random(); g[y:y + s, x:x + s][m] = r.choice([.95, .03])
        g = g.clip(0, 1)[..., None]; o = g * np.array([1, .955, .86], 'f4') + np.array([.03, .02, .01], 'f4')
    else:
        o = np.asarray(im, 'f4') / 255
        if i < 5 and k < CORTE + 5: o = o + (1 - o) * (1 - i / 5) ** 1.3 # la pelicula se quema y entra el color
        if k > TOTAL - 10: o = o * ((TOTAL - k) / 10)
    Image.fromarray((o.clip(0, 1) * 255 + .5).astype('u1')).save(dst, quality=94)

def leer(p):
    return np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', p, '-ac', '2', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout, 'f4').reshape(-1, 2).copy()
def filtro(x, tipo, f, o=2): return sosfilt(butter(o, f, tipo, fs=SR, output='sos'), x, axis=0)
N = int((TOTAL / F + .05) * SR); rng = np.random.default_rng(7)
def pon(b, t, x, v=1, p=0):
    i = int(t * SR); x = np.column_stack([x, x]) if x.ndim == 1 else x
    if i >= len(b) or i < 0: return
    x = x[:len(b) - i]; b[i:i + len(x)] += x * v * np.array([min(1, 1 - p), min(1, 1 + p)])

def marcha(b, t0, comp, neg=.25): # noticiero: caja y bronces, tema propio en la menor
    def bronce(f, d, v):
        t = np.arange(int((d + .12) * SR)) / SR; e = np.minimum(t / .035, 1) * np.clip((d + .1 - t) / .1, 0, 1) * (.75 + .25 * np.exp(-t * 6)); s = sum(np.sin(2 * np.pi * f * n * t + .012 * n * np.sin(2 * np.pi * 5.4 * t)) / n ** (1.05 + .5 * np.exp(-t * 9)) for n in range(1, 12)); return s * e * v
    def caja(v): t = np.arange(int(.16 * SR)) / SR; return (filtro(rng.normal(0, 1, len(t)), 'highpass', 1400) * np.exp(-t * 32) + np.sin(2 * np.pi * 196 * t) * np.exp(-t * 45)) * v
    def bombo(v): t = np.arange(int(.4 * SR)) / SR; return np.sin(2 * np.pi * (62 * t + 5 * (1 - np.exp(-t * 30)))) * np.exp(-t * 10) * v
    for q in np.arange(0, comp * 4, .25):
        t = t0 + q * neg; pon(b, t, caja(.20 if q % 1 == 0 else .07 if q % .5 else .11))
        if q % 2 == 0: pon(b, t, bombo(.75))
    hz = lambda n: 440 * 2 ** ((n - 69) / 12)
    for q, d, ns in [(0, .7, (45, 57, 64, 69)), (.75, .2, (45, 57, 64, 69)), (1, .9, (45, 60, 64, 72)), (2, .7, (41, 57, 65, 72)), (2.75, .2, (41, 57, 65, 74)), (3, .9, (41, 60, 65, 76)), (4, .7, (40, 56, 64, 71)), (4.75, .2, (40, 56, 64, 74)), (5, .9, (40, 59, 64, 76)), (6, 3, (45, 57, 64, 69, 76, 81))]:
        for n in ns: pon(b, t0 + q * neg * 1.5, bronce(hz(n), d * neg * 1.5, .1), 1, (n % 5 - 2) * .1)

def audio():
    fx = {f[:-4]: leer(f'{R}/audio/sfx/{f}') for f in os.listdir(f'{R}/audio/sfx')}; seco, mus, eco = (np.zeros((N, 2)) for _ in range(3)); duck = np.ones(N); T = {t['id']: t['a'] / F for t in TOMAS}; C0 = CORTE / F; falta = set()
    def son(t, k, v=1, r=1, x=0, eco_=0, lp=0, tope=None):
        if k not in fx: falta.add(k); return
        y = fx[k]
        if abs(r - 1) > .005: q = np.arange(0, len(y) - 1, r); y = np.column_stack([np.interp(q, np.arange(len(y)), y[:, c]) for c in (0, 1)])
        if lp: y = filtro(y, 'lowpass', min(lp, 18000)) if lp > 100 else y
        if tope: y = y[:int(tope * SR)].copy(); y[-min(len(y), 4000):] *= np.linspace(1, 0, min(len(y), 4000))[:, None]
        pon(seco, t, y, v, float(np.clip(x / 75, -.8, .8))); pon(eco, t, y, v * eco_)
    for t in TOMAS:
        p = f"{D}/{t['id']}.json"
        if not os.path.exists(p): continue
        L = json.load(open(p)); dur = t['n'] / F; apaga = [e['t'] for e in L if e.get('k') == 'laser']
        for e in L:
            if 'duck' in e: i = int((T[t['id']] + e['t']) * SR); m = int((.15 + e['d'] * .7) * SR); q = duck[i:i + m]; np.minimum(q, 1 - e['duck'] * .8 * np.linspace(1, 0, m)[:len(q)] ** 1.5, out=q); continue
            s = T[t['id']] + e['t'] + e.get('en', 0); resto = dur - e['t'] + (0 if e['k'].startswith(('laser', 'motor', 'sirena')) else 2.4); son(s, e['k'], e.get('v', 1), e.get('r', 1), e.get('x', 0), e.get('eco', 0), e.get('lp', 0), resto)
    # Guion de sonido de la parte antigua
    for i in range(3): t = np.arange(int(.09 * SR)) / SR; pon(seco, i * .7, np.sin(2 * np.pi * 1000 * t) * np.hanning(len(t)) ** .3, .3)
    marcha(mus, T['a2'], 1, .29)
    viento = filtro(filtro(rng.normal(0, 1, (N, 2)), 'lowpass', 500), 'highpass', 150); L = np.arange(N) / SR; viento *= (.05 * (1 + .5 * np.sin(L * 1.3)) * ((L > T['b']) & (L < T['d'])))[:, None]; seco[:] += viento
    for n, t0 in ((33, T['c']), (39, T['d'])): # acorde grave que sube la tension
        m = int((C0 - t0) * SR); q = np.arange(m) / SR; s = sum(np.sin(2 * np.pi * 440 * 2 ** ((n + k - 69) / 12) * j * q + j) / j ** 1.4 for k in (0, 12, 13) for j in (1, 2, 3, 4, 5)); pon(mus, t0, s * np.minimum(q / 2.5, 1), .075)
    son(T['b'] + 2.2, 'sirena', .28, 1, -20, .5, 0, C0 - T['b'] - 2.4); son(T['d'] + .35, 'bocina', 1, .9, 0, .8); son(T['c'] + .1, 'silbido', .5, .8, 20, .4); son(T['c'] + .8, 'silbido', .45, .95, -20, .4); son(T['c'] + 1.5, 'silbido', .5, .7, 10, .4)
    # Metal: compases enteros del tema batalla1, cortados en el golpe
    base, alta = leer(f'{R}/audio/batalla1.ogg'), leer(f'{R}/audio/batalla1_alta.ogg'); c = lambda n: int(round(n * COMPAS * SR)); z = lambda A, B: (base[c(A):c(B)] + alta[c(A):c(B)] * .9).copy()
    met = np.concatenate([z(28, 40), z(48, 60), z(0, 3) * np.exp(-np.maximum(0, np.arange(c(3)) / SR - .3) * 1.25)[:, None]]); pon(mus, C0, met, .74); son(C0, 'exp_l1', .9, 1, 0, .6)
    for k in 'hjl': son(T[k], 'exp_m1', .55, .8, 0, .5); son(T[k] + .03, 'metal1', .35, .6, 0, .5)
    son(T['n'], 'exp_l2', .7, .9, 0, .8); son(C0 + 24 * COMPAS, 'exp_l0', 1.25, .85, 0, .9)
    t = np.arange(int(1.9 * SR)) / SR; ir = rng.normal(0, 1, (len(t), 2)) * np.exp(-t * 3.4)[:, None]; ir = filtro(ir, 'lowpass', 4200) * .02; rev = np.column_stack([fftconvolve(eco[:, i], ir[:, i])[:N] for i in (0, 1)])
    x = seco * .62 + rev * .62 + mus * (1 - (1 - duck) * .75)[:, None]
    k = int(C0 * SR); v = x[:k].mean(1); v = filtro(filtro(v, 'highpass', 260, 3), 'lowpass', 4300, 3); v = np.tanh(v * 2.3) * .62; cr = (rng.random(k) < 9 / SR) * rng.normal(0, .8, k); v += filtro(cr, 'bandpass', [700, 5000], 1) + filtro(rng.normal(0, 1, k), 'bandpass', [900, 4500], 1) * .006
    tac = np.zeros(k); tac[::SR // 24] = .1; v += lfilter([1], [1, -.9], tac * rng.uniform(.5, 1, k)) * .25; v[-int(.11 * SR):] *= np.linspace(1, 0, int(.11 * SR)) ** 3; x[:k] = v[:, None]
    # limitador con anticipacion y salida sin recorte
    from scipy.ndimage import minimum_filter1d, uniform_filter1d
    x *= .72; g = np.minimum(1, .9 / np.maximum(np.abs(x).max(1), 1e-6)); g = uniform_filter1d(minimum_filter1d(g, 1323), 1323); x = x * g[:, None]; x[-4410:] *= np.linspace(1, 0, 4410)[:, None]; print('pico', round(float(np.abs(x).max()), 3), 'sin archivo:', falta or 'ninguno')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '2', '-i', '-', f'{D}/mezcla.wav'], input=x.astype('f4').tobytes(), check=True)

if __name__ == '__main__':
    audio()
    if 'audio' not in sys.argv:
        os.makedirs(f'{D}/montaje', exist_ok=True); cola = [(t['a'] + i, f"{D}/{t['id']}/{i:04d}.jpg", t['viejo'], i, t['n']) for t in TOMAS for i in range(t['n'])]
        with ProcessPoolExecutor(4) as ex: list(ex.map(cuadro, cola, chunksize=12))
    com = ['ffmpeg', '-v', 'error', '-y', '-framerate', str(F), '-i', f'{D}/montaje/%05d.jpg', '-i', f'{D}/mezcla.wav', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-preset', 'medium', '-profile:v', 'high', '-color_range', 'tv', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', '-shortest']
    a = subprocess.Popen(com + ['-vf', 'scale=out_range=tv', '-crf', '22', '-maxrate', '8M', '-bufsize', '12M', f'{R}/video/INTERCEPTOR-trailer.mp4'])
    b = subprocess.Popen(com + ['-vf', 'scale=720:1280:flags=lanczos:out_range=tv', '-b:v', '1900k', '-maxrate', '3200k', '-bufsize', '5M', f'{R}/video/INTERCEPTOR-trailer-whatsapp.mp4'])
    sys.exit(a.wait() or b.wait())
