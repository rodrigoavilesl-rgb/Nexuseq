import { Sim, bot, ARMAS, MEJORAS, EDIFICIOS } from './sim.js';
import { Escena } from './escena.js';
import { Sonido } from './sonido.js';
const $ = s => document.querySelector(s), D = document, app = $('#app'), cv = $('#c');
const leer = (k, d) => { try { return JSON.parse(localStorage.getItem('interceptor.' + k)) ?? d; } catch { return d; } }, poner = (k, v) => { try { localStorage.setItem('interceptor.' + k, JSON.stringify(v)); } catch { /* sin almacenamiento: se juega igual */ } };
const op = { mu: .8, fx: 1, vi: true, cal: 'auto', sal: 'par', ...leer('op', {}) }, son = new Sonido(op), num = n => Math.round(n).toLocaleString('es-CL');
const ICO = { misil: 'M17 27V12l3-7 3 7v15M17 21l-5 6h5M23 21l5 6h-5M20 31v5', canon: 'M20 5v7M20 28v7M5 20h7M28 20h7M20 20h.1M11 20a9 9 0 1 0 18 0 9 9 0 1 0-18 0', racimo: 'M20 35V23M20 23 8 13M20 23l12-10M20 23V7M8 13V7M8 13H3M32 13V7M32 13h5', laser: 'M6 34 32 8M32 8V2M32 8h6M27 5l10 8M6 34h10', tesla: 'M23 4 10 22h9l-3 14 14-19h-9z', agujero: 'M20 13a7 7 0 1 0 0 14 7 7 0 1 0 0-14M3 22c5 13 29 13 34-3M37 18C32 5 8 5 3 21' };
let sim, esc, modo = 'menu', pausa = false, stBot = {}, lento = 1, puls = null, prevA = -1, ui = {};
const vibra = p => { if (op.vi && navigator.vibrate) try { navigator.vibrate(p); } catch { /* no disponible */ } };

const pan = id => { for (const p of D.querySelectorAll('.pan')) p.hidden = p.id !== id; };
function aviso(t, s, rojo) { const a = $('#aviso'); a.className = ''; a.innerHTML = ''; const b = D.createElement('b'), q = D.createElement('span'); b.textContent = t; q.textContent = s || ''; a.append(b, q); void a.offsetWidth; a.className = 'ver' + (rojo ? ' rojo' : ''); }
const pops = []; function pop(x, y, t, c, g = 1) { const p = esc.proy(x, y); let o = pops.find(o => o.t <= 0); if (!o) { if (pops.length > 22) return; o = { el: D.createElement('b') }; $('#pops').append(o.el); pops.push(o); } o.t = .9; o.x = Math.max(26, Math.min(esc.w - 50, p.x)); o.y = p.y; o.g = g; o.el.textContent = t; o.el.style.color = c; }

function armarUI() {
  ARMAS.forEach((a, i) => { const b = D.createElement('button'); b.innerHTML = `<svg viewBox="0 0 40 40"><path d="${ICO[a.id]}"/></svg><span>${a.nombre}</span><em></em><i></i>`; b.addEventListener('pointerdown', e => { e.stopPropagation(); if (sim.elegir(i)) { son.fxs('clic', { v: .5 }); vibra(8); } else aviso('', `${a.nombre} se desbloquea en la oleada ${a.ola}`); }); $('#armas').append(b); a.el = b; a.bar = b.querySelector('i'); a.em = b.querySelector('em'); });
  EDIFICIOS.forEach(e => { const s = D.createElement('span'); $('#pips').append(s); e.pip = s; const b = D.createElement('b'), q = D.createElement('span'); b.textContent = e.nombre; q.textContent = e.perk; $('#perks').append(b, q); });
  const on = (s, f) => $(s).addEventListener('click', () => { son.iniciar(); son.fxs('clic', { v: .5 }); f(); });
  on('#bJugar', () => jugar()); on('#bCont', () => jugar(leer('partida'))); on('#bOtra', () => jugar()); on('#bMenu', menu); on('#bSalir', menu);
  let vuelve = 'pMenu'; const abre = (p, v) => { vuelve = v; pan(p); }; on('#bComo', () => abre('pComo', 'pMenu')); on('#bAj', () => abre('pAj', 'pMenu')); on('#bAj2', () => abre('pAj', 'pPausa')); D.querySelectorAll('[data-cerrar]').forEach(b => b.addEventListener('click', () => { son.fxs('clic'); pan(vuelve); }));
  on('#bPausa', () => pausar(true)); on('#bSeguir', () => pausar(false)); on('#bSig', () => { pan(''); sim.siguienteOla(); });
  $('#pulso').addEventListener('pointerdown', e => { e.stopPropagation(); if (sim.usarPulso()) vibra([40, 60, 300]); else aviso('', 'El Pulso se carga derribando enemigos'); });
  const gOp = () => { poner('op', op); son.volumen(); }; $('#rMu').value = op.mu * 100; $('#rFx').value = op.fx * 100; $('#cVi').checked = op.vi; $('#rMu').oninput = e => { op.mu = e.target.value / 100; gOp(); }; $('#rFx').oninput = e => { op.fx = e.target.value / 100; gOp(); if (son.ok('pr', 220)) son.fxs('exp_m0', { v: .8 }); }; $('#cVi').onchange = e => { op.vi = e.target.checked; gOp(); vibra(40); };
  const sal = () => D.querySelectorAll('#sSal button').forEach(b => b.classList.toggle('on', b.dataset.v === op.sal)); sal(); D.querySelectorAll('#sSal button').forEach(b => b.onclick = () => { op.sal = b.dataset.v; gOp(); sal(); son.iniciar(); son.fxs('exp_l0', { v: 1 }); });
  const cal = () => D.querySelectorAll('#sCal button').forEach(b => b.classList.toggle('on', b.dataset.v === op.cal)); cal(); D.querySelectorAll('#sCal button').forEach(b => b.onclick = () => { op.cal = b.dataset.v; gOp(); cal(); esc.cal = op.cal; esc.q = { auto: .85, alta: 1, baja: .6 }[op.cal]; tamano(); });
  // toque: un dedo apunta; el segundo toma el control
  const pos = e => { const r = cv.getBoundingClientRect(); return esc.apuntar(e.clientX - r.left, e.clientY - r.top); };
  cv.addEventListener('pointerdown', e => { son.iniciar(); if (modo !== 'juego' || pausa) return; puls = e.pointerId; const p = pos(e); sim.tocar(p.x, p.y); e.preventDefault(); });
  cv.addEventListener('pointermove', e => { if (e.pointerId === puls && modo === 'juego') { const p = pos(e); sim.mover(p.x, p.y); } });
  const fin = e => { if (e.pointerId === puls) { puls = null; sim.soltar(); } }; addEventListener('pointerup', fin); addEventListener('pointercancel', fin); addEventListener('contextmenu', e => e.preventDefault());
  addEventListener('keydown', e => { if (e.key === 'Escape') atras(); else if (modo === 'juego' && e.key >= '1' && e.key <= '6') sim.elegir(+e.key - 1); else if (modo === 'juego' && e.key === ' ') sim.usarPulso(); });
  D.addEventListener('visibilitychange', () => { if (D.hidden) { if (modo === 'juego') pausar(true); son.pausa(true); } else son.pausa(false); }); addEventListener('resize', tamano);
}
function atras() { if (modo === 'juego' && sim.estado === 'juego') { pausar(!pausa); return true; } if (!$('#pComo').hidden || !$('#pAj').hidden) { D.querySelector(`#${$('#pAj').hidden ? 'pComo' : 'pAj'} [data-cerrar]`).click(); return true; } if (modo !== 'menu') { menu(); return true; } return false; }
window.interceptorAtras = atras;
function tamano() { const r = app.getBoundingClientRect(); esc.tamano(r.width, r.height, 104); if (sim) sim.top = esc.top; EDIFICIOS.forEach(e => { const p = esc.proy(e.x, 0, 7); e.pip.style.left = p.x + 'px'; e.pip.style.top = p.y + 3 + 'px'; }); }
function menu() { modo = 'menu'; pausa = false; son.callar(); son.mudo = true; esc.limpiar(); sim = new Sim({ seed: Date.now(), top: esc.top }); sim.ola = 7; sim.siguienteOla(); sim.edif.forEach(e => e.hp = e.max = 60); stBot = {}; esc.paleta(Math.random() < .5 ? 1 : 0); $('#hud').hidden = true; $('#aviso').className = ''; pan('pMenu'); son.tocar('menu'); const g = leer('partida'), r = leer('record', 0); $('#bCont').hidden = !g; if (g) $('#bCont').textContent = `Continuar en oleada ${g.ola + 1}`; $('#rec').textContent = r ? `Récord: ${num(r)}` : ''; sim.ev.length = 0; }
function jugar(g) { modo = 'juego'; pausa = false; son.mudo = false; esc.limpiar(); sim = new Sim({ seed: Date.now(), top: esc.top, guardado: g }); ui = {}; prevA = -1; $('#hud').hidden = false; if (!g) poner('partida', null); if (g) taller(null); else { pan(''); sim.siguienteOla(); } }
function pausar(si) { if (modo !== 'juego' || sim.estado !== 'juego') return; pausa = si; sim.soltar(); puls = null; if (si) son.callar(); pan(si ? 'pPausa' : ''); if (son.c) son.mu.gain.setTargetAtTime(op.mu * (si ? .1 : .27), son.c.currentTime, .1); }
function taller(e) {
  poner('partida', sim.guardar()); sim.estado = 'taller'; pan('pTaller'); $('#tTit').textContent = `Oleada ${sim.ola} superada`; $('#tRes').textContent = e ? `${e.vivos} de 6 edificios en pie. +${num(e.bono)} puntos y +${num(e.cred)} créditos.${e.cura ? ` El Hospital reparó ${e.cura}.` : ''}` : 'Partida recuperada.'; $('#bSig').textContent = (sim.ola + 1) % 5 ? `Ir a la oleada ${sim.ola + 1}` : `Enfrentar al jefe (oleada ${sim.ola + 1})`; tienda();
}
function tienda() {
  const t = $('#tienda'); t.innerHTML = ''; const it = [['reparar', 'Reparar Limache', 'Restaura todos los edificios, también los caídos'], ...Object.entries(MEJORAS).map(([k, m]) => [k, m.nombre, m.desc])];
  for (const [k, n, d] of it) { const c = sim.costo(k), b = D.createElement('button'), nv = k === 'reparar' ? '' : `<span class="nv">Nivel ${sim.mej[k]}/${MEJORAS[k].max}</span>`; b.innerHTML = `<span>${n}${nv}</span><small>${d}</small><em>${c === Infinity ? 'Máx.' : c ? num(c) : 'Al día'}</em>`; b.disabled = !c || c > sim.cred; b.onclick = () => { if (sim.comprar(k)) { son.evento({ k: 'compra' }); vibra(20); poner('partida', sim.guardar()); hud(); tienda(); } }; t.append(b); }
}
const BONO = { escudo: 'Escudo sobre Limache', arsenal: 'Arsenal infinito', tiempo: 'Tiempo lento', credito: '+120 créditos' };
const NUEVO = { 2: 'Cuidado con las rocas: se parten', 3: 'Drones a la vista', 4: 'Ojivas múltiples: derríbalas arriba', 6: 'Kamikazes que esquivan', 7: 'Cristales con escudo', 8: 'OVNIS que se teletransportan' };
function eventos() {
  for (const e of sim.ev) {
    esc.evento(e, sim); if (modo === 'menu') continue; son.evento(e);
    switch (e.k) {
      case 'ola': { const a = e.arma > 0 ? ARMAS[e.arma] : null; aviso(e.jefe ? 'Alerta' : `Oleada ${e.n}`, a ? `Arma nueva: ${a.nombre}` : e.jefe ? 'Nave mayor en aproximación' : e.n === 1 ? 'Toca el cielo para disparar' : NUEVO[e.n], e.jefe); esc.paleta(e.jefe ? 4 : [0, 1, 2, 3][Math.floor(e.n / 2) % 4]); son.tocar(e.jefe ? 'jefe' : Math.floor((e.n - 1) / 2) % 2 ? 'batalla2' : 'batalla1'); break; }
      case 'olaFin': setTimeout(() => modo === 'juego' && sim.estado === 'taller' && taller(e), 350); break;
      case 'baja': pop(e.x, e.y, (e.mult > 1 ? e.mult + '× ' : '') + '+' + num(e.p), e.mult > 3 ? '#ffcf5a' : '#fff', e.jefe ? 2 : e.mult > 1 ? 1.15 : .9); if (e.jefe) { lento = .22; aviso('Derribado', `+${num(e.p)} puntos`); vibra([80, 50, 80, 50, 400]); } break;
      case 'exp': if (e.tam > .65) vibra(Math.round(e.tam * 60)); break;
      case 'dano': vibra(90); break;
      case 'cae': aviso('', `Cayó ${e.nombre}. Pierdes: ${e.perk.toLowerCase()}`, true); vibra([150, 60, 250]); break;
      case 'torreOff': pop(e.x * .8, 16, 'Torreta fuera 5 s', '#ff9a8a'); break;
      case 'bono': aviso('', BONO[e.tipo]); vibra(30); break;
      case 'cargaJefe': aviso('', `Rayo apuntando a ${e.nombre}. ¡Dispárale al núcleo!`, true); break;
      case 'interrumpe': pop(e.x, e.y, 'Rayo interrumpido', '#7fe8ff', 1.5); break;
      case 'fin': { const r = leer('record', 0), n = sim.pts > r; if (n) poner('record', sim.pts); poner('partida', null); lento = .3; setTimeout(() => { if (sim.estado !== 'fin' || modo !== 'juego') return; $('#finDat').innerHTML = (n ? '<span class="rec">Nuevo récord</span>' : '') + [['Puntaje', num(sim.pts)], ['Oleada', sim.ola], ['Derribos', num(sim.bajas)], ['Mejor combo', sim.maxCombo], ['Récord', num(Math.max(r, sim.pts))]].map(([a, b]) => `<span>${a}</span><b>${b}</b>`).join(''); pan('pFin'); son.tocar('menu'); }, 2600); break; }
    }
  }
  sim.ev.length = 0; if (esc.trueno) { esc.trueno = false; if (modo === 'juego') son.evento({ k: 'trueno' }); }
}
const txt = (k, el, v) => { if (ui[k] !== v) { ui[k] = v; el.textContent = v; } };
function hud() {
  txt('p', $('#pts'), num(sim.pts)); txt('o', $('#ola'), sim.ola); txt('c', $('#cred'), num(sim.cred));
  ARMAS.forEach((a, i) => { const s = sim.armas[i], l = sim.armaLista(i), k = (i === sim.arma ? 'on ' : '') + (l ? '' : 'blo ') + (s.vacio || s.n < 1 ? 'vac' : ''); if (a.k !== k) a.el.className = a.k = k; const f = l ? Math.round(s.n / a.max * 50) / 50 : 0; if (a.f !== f) a.bar.style.transform = `scaleX(${a.f = f})`; const t = l && a.max < 100 ? Math.floor(s.n) : ''; if (a.l !== l) { a.l = l; a.el.querySelector('span').textContent = l ? a.nombre : 'Ola ' + a.ola; } if (a.t !== t) a.em.textContent = a.t = t; });
  const p = Math.floor(sim.pulso); if (ui.pu !== p) { ui.pu = p; $('#pulso').className = p >= 100 ? 'ok' : ''; $('#pulso i').style.transform = `scaleX(${p / 100})`; }
  const mult = 1 + Math.min(7, Math.floor(sim.combo / 4)), cb = sim.combo > 3 ? sim.combo + '|' + mult : ''; if (ui.cb !== cb) { ui.cb = cb; $('#combo').style.opacity = cb ? 1 : 0; if (cb) $('#combo').innerHTML = `${mult}×<small>${sim.combo} seguidos</small>`; }
  const es = [['Escudo', sim.escudoT], ['Arsenal infinito', sim.sobreT], ['Tiempo lento', sim.lentoT]].filter(q => q[1] > 0).map(q => `<span>${q[0]} <b>${Math.ceil(q[1])} s</b></span>`).join(''); if (ui.es !== es) $('#estados').innerHTML = ui.es = es;
  const j = sim.jefe; if (!!j !== ui.j) { ui.j = !!j; $('#jefe').hidden = !j; if (j) $('#jefe span').textContent = { nodriza: 'Nodriza', leviatan: 'Leviatán', titan: 'Titán' }[j.tipo]; } if (j) $('#jefe i').style.transform = `scaleX(${Math.max(0, j.hp / j.max)})`;
  EDIFICIOS.forEach((e, i) => { const b = sim.edif[i], k = b.hp + '/' + b.max; if (e.k === k) return; e.k = k; e.pip.innerHTML = Array.from({ length: b.max }, (_, q) => `<i class="${q < b.hp ? '' : 'no'}"></i>`).join(''); e.pip.className = b.hp <= 0 ? 'cae' : b.hp === 1 ? 'cri' : b.hp < b.max ? 'mal' : ''; });
}
let ant = 0, acu = 0; function cuadro(ms) {
  requestAnimationFrame(cuadro); const real = ms - ant; ant = ms; if (D.hidden) return; const dt = Math.min(.05, real / 1000 || .016); if (pausa) return; if (esc.ritmo(real)) tamano(); avanzar(dt); esc.cuadro(dt * (.35 + .65 * lento), sim, modo === 'menu');
}
function avanzar(dt) {
  lento = Math.min(1, lento + dt * .75); acu += dt * (modo === 'menu' ? 1 : lento); while (acu >= 1 / 60) { acu -= 1 / 60; if (modo === 'menu') { bot(sim, stBot, 1 / 60, { reaccion: .5 }); if (sim.estado !== 'juego') { sim.ola = 7; sim.siguienteOla(); } } sim.step(1 / 60); } eventos(); if (modo === 'juego') { hud(); son.ambiente(sim); }
  for (const o of pops) if (o.t > 0) { o.t -= dt; o.el.style.opacity = Math.max(0, Math.min(1, o.t * 2.4)); o.el.style.transform = `translate(${o.x}px,${o.y - (1 - o.t / .9) * 46}px) translate(-50%,-50%) scale(${o.g * (1 + Math.max(0, o.t - .78) * 4)})`; }
}
function arrancar() {
  armarUI(); try { esc = new Escena(cv, op.cal); } catch (e) { console.error(e); pan('pErr'); return; } tamano(); esc.calentar(); menu(); son.iniciar().then(() => son.tocar(son.quiere)).catch(e => console.warn(e));
  window.__ix = { get sim() { return sim; }, esc, son, jugar, avanzar, bot, menu, taller, pausar, hud }; if (!window.__manual) requestAnimationFrame(t => { ant = t; cuadro(t); });
}
D.fonts.load('900 20px Saira').finally(() => setTimeout(arrancar, 30));
