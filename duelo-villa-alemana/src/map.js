// Arena inspirada en el centro de Villa Alemana. Versión estilizada, no a escala.
// x: oeste(-) a este(+). z: norte(-) a sur(+). Unidad: metro.
export const LIM = { x0: -42, x1: 42, z0: -30, z1: 36 };
export const TRACK = { z0: 27.2, z1: 30.4 };

export function buildMap() {
  const boxes = [], deco = [];
  const add = (kind, x0, z0, x1, z1, y0, y1, o = {}) => { const b = { kind, min: [x0, y0, z0], max: [x1, y1, z1], ...o }; boxes.push(b); return b; };
  const bld = (x0, z0, x1, z1, h, o) => add('edificio', x0, z0, x1, z1, 0, h, o);
  const stairs = (x0, z0, axis, dir, width, h) => {
    const n = Math.ceil(h / 0.4), rise = h / n, run = 0.55;
    for (let i = 0; i < n; i++) {
      const s = i * run, e = s + run, a = dir > 0 ? [s, e] : [-e, -s];
      axis === 'x' ? add('escalon', x0 + a[0], z0, x0 + a[1], z0 + width, 0, rise * (i + 1)) : add('escalon', x0, z0 + a[0], x0 + width, z0 + a[1], 0, rise * (i + 1));
    }
  };
  // Borde visible e invisible
  const rim = (x0, z0, x1, z1, h, o) => { add('borde', x0, z0, x1, z1, 0, h, o); add('limite', x0, z0, x1, z1, h, 60, { bound: true }); };
  rim(-46, -34, 46, -30, 9, { c: '#8d6f5a' }); rim(-46, 36, 46, 40, 3.5, { c: '#7c7266', muro: true });
  rim(-46, -30, -42, 36, 9, { c: '#927d68' }); rim(42, -30, 46, 36, 8, { c: '#7f6f68' });

  // Vereda norte de la avenida, con pasajes entre edificios para correr por los muros
  bld(-38, -26, -27, -9, 6, { c: '#c98d5a', sign: 'PANADERÍA LA VILLA', side: 's' });
  bld(-23, -26, -12, -9, 8, { c: '#8fa39a', sign: 'FUENTE DE SODA', side: 's' });
  bld(-8.5, -26, 9.5, -9, 10, { c: '#d9c7a3', teatro: true, sign: 'TEATRO POMPEYA', side: 's' });
  add('cornisa', -4.5, -10, 5.5, -9, 10, 12, { c: '#d9c7a3' });
  add('marquesina', -5, -9, 6, -6.6, 3.7, 4.1, { c: '#7d2f28' });
  bld(13.5, -26, 24, -9, 5.5, { c: '#b5674c', sign: 'FERRETERÍA EL MOLINO', side: 's' });
  // Vereda sur
  bld(-38, 9, -28, 18, 4.5, { c: '#a9b08a', sign: 'BOTILLERÍA', side: 'n' });
  bld(-24, 9, -13, 18, 6.5, { c: '#c2a071', sign: 'PELUQUERÍA', side: 'n' });
  bld(-9, 9, 2, 18, 5, { c: '#9c6b5e', sign: 'EMPANADAS', side: 'n' });
  bld(6, 9, 16, 18, 7, { c: '#7f97a3', sign: 'LIBRERÍA', side: 'n' });
  bld(20, 9, 31, 18, 4.5, { c: '#cbb58d', sign: 'EMPORIO', side: 'n' });
  // Escaleras a techos
  stairs(-23.5, -28, 'x', 1, 2, 8); stairs(-24, 18, 'x', 1, 2, 6.5); stairs(24, -25, 'z', 1, 2, 5.5);
  // Pasarelas entre techos
  add('pasarela', -13, 12, -9, 14.4, 4.75, 5); add('pasarela', 2, 12, 6, 14.4, 4.75, 5); add('pasarela', 16, 12, 20, 14.4, 4.25, 4.5);

  // Estación y andén
  add('anden', -26, 22, 22, 25.6, 0, 1);
  stairs(-26.9 + 0.9 - 1.65, 22, 'x', 1, 3.6, 1); stairs(23.65, 22, 'x', -1, 3.6, 1);
  add('estacion', -6, 22, 6, 23.8, 1, 5, { c: '#b9553a', sign: 'VILLA ALEMANA', side: 's' });
  for (const [x0, x1] of [[-20, -8], [8, 20]]) {
    add('techo', x0, 22, x1, 25.4, 4.3, 4.55, { c: '#5b6a6e' });
    for (const x of [x0 + 1, (x0 + x1) / 2, x1 - 1]) add('pilar', x - 0.12, 22.4, x + 0.12, 22.64, 1, 4.3, { bound: false });
  }
  // Avenida: micro, colectivos, kioscos
  add('micro', -21, -4.2, -11, -1.6, 0, 3);
  add('micro', 25, 2, 35, 4.6, 0, 3, { c: '#d8d3c4' });
  for (const [x, z] of [[-2, 3.2], [8.5, -3.6], [-33, 3.4], [17, 2.8]]) add('colectivo', x, z, x + 4.3, z + 1.8, 0, 1.35);
  for (const [x, z] of [[-26.6, 5.6], [3.4, 5.8], [17.4, -7.4]]) add('kiosco', x, z, x + 2.2, z + 1.8, 0, 2.7);
  // Plaza con pileta, molino y árboles
  add('pileta', 31, -20, 36, -15, 0, 0.7); add('pileta2', 32.9, -18.1, 34.1, -16.9, 0.7, 2.2);
  add('molino', 37.6, -26.6, 39, -25.2, 0, 11); add('molino', -36, 13, -34.6, 14.4, 4.5, 12);
  for (const [x, z] of [[29, -12], [38, -12], [29, -26], [38.5, -19], [-34, 21.5], [34, 21], [36, 10]]) add('arbol', x - 0.25, z - 0.25, x + 0.25, z + 0.25, 0, 3.6);
  for (const [x, z] of [[30, -23], [34.5, -10.5]]) add('banca', x, z, x + 2.4, z + 0.7, 0, 0.5);
  // Feria al poniente
  for (const [x, z] of [[-40, 21], [-36, 24], [-40.5, -4]]) {
    add('puesto', x, z, x + 3, z + 1.4, 0, 1); add('toldo', x - 0.3, z - 0.4, x + 3.3, z + 1.8, 2.6, 2.75);
  }
  // Cajones para subir y cubrirse
  for (const [x, z, s] of [[10, -14, 1.3], [-25.8, -20, 1.3], [-11, -18, 1.2], [3.2, 19.4, 1.2], [18, 20, 1.3], [32.5, 15, 1.2], [-30, -28.8, 1.3], [10.4, -28.5, 1.3]]) add('cajon', x, z, x + s, z + s, 0, s);
  for (const x of [-30, -8, 11, 30]) { deco.push({ kind: 'farol', x, z: -7.3 }); deco.push({ kind: 'farol', x: x + 5, z: 7.3 }); }

  const spawns = [[-36, 0], [-25, -12], [0, 0], [11.5, -20], [28, -5], [33, -13], [38, 6], [18, 6], [4, 15.5], [-11, 15], [-26, 14], [-38, 28], [-10, 20], [28, 24], [0, -28], [36, 32]];
  const items = [
    { kind: 'hp', pos: [0.5, 0, -7.8] }, { kind: 'hp', pos: [-14, 1, 24] }, { kind: 'hp', pos: [33, 0, -8] },
    { kind: 'ap', pos: [0, 10, -18] }, { kind: 'ap', pos: [-18, 6.5, 12] }, { kind: 'ap', pos: [-40, 0, -20] }, { kind: 'ap', pos: [18, 5.5, -18] },
  ];
  return { boxes, deco, spawns, items };
}
