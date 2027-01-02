// Balance con bot de reaccion humana. Un proceso por perfil.
import { fork } from 'node:child_process';
import { Sim, bot } from '../src/sim.js';
const P = { novato: { reaccion: 1.4, error: 7 }, medio: { reaccion: .9, error: 5 }, experto: { reaccion: .5, error: 3 } };
const op = P[process.argv[2]], N = 16;
if (!op) for (const k in P) fork(process.argv[1], [k]);
else {
  const r = [];
  for (let k = 1; k <= N; k++) {
    const s = new Sim({ seed: k * 77 }), st = {}; s.siguienteOla();
    while (s.estado !== 'fin' && s.ola < 41) {
      bot(s, st, 1 / 60, op); s.step(1 / 60); s.ev.length = 0;
      if (s.estado === 'taller') { for (const u of ['reparar', 'potencia', 'recarga', 'ojiva', 'blindaje']) s.comprar(u); s.siguienteOla(); }
    }
    r.push([s.ola, s.t / 60]);
  }
  r.sort((a, b) => a[0] - b[0]);
  console.log(`${process.argv[2]}: ola min ${r[0][0]} | mediana ${r[N / 2][0]} | max ${r[N - 1][0]} | mediana ${r[N / 2][1].toFixed(1)} min`);
}
