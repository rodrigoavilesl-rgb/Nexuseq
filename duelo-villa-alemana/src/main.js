import * as THREE from 'three';
import { Match, GOAL } from './match.js';
import { WEAPONS, noInput } from './actor.js';
import { LEVELS } from './bots.js';
import { rayBox, R } from './physics.js';
import { buildScene } from './scene.js';
import { Model } from './model.js';
import * as snd from './audio.js';
import { makeTouch } from './touch.js';

const $ = s => document.querySelector(s), KEY = 'duelo-villa-alemana', DT = 1 / 120;
let touch = matchMedia('(pointer: coarse)').matches;
const cfg = { level: 'normal', bots: 4, sens: 1, vol: 0.6, sombras: !touch, ayuda: true, best: {} };
try { Object.assign(cfg, JSON.parse(localStorage.getItem(KEY)) || {}); } catch { /* sin almacenamiento */ }
const save = () => { try { localStorage.setItem(KEY, JSON.stringify(cfg)); } catch { /* sin almacenamiento */ } };

let renderer; try { renderer = new THREE.WebGLRenderer({ canvas: $('#c'), antialias: true, powerPreference: 'high-performance' }); } catch { $('#nogl').hidden = false; throw new Error('WebGL no disponible'); }
renderer.setPixelRatio(Math.min(devicePixelRatio, 1.5)); renderer.toneMapping = THREE.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.0; renderer.shadowMap.enabled = true;
const cam = new THREE.PerspectiveCamera(72, 1, 0.08, 600);
let baseFov = 72; const resize = () => { renderer.setSize(innerWidth, innerHeight, false); cam.aspect = innerWidth / innerHeight; baseFov = cam.aspect < 1 ? 92 : 72; cam.updateProjectionMatrix(); }; addEventListener('resize', resize); resize();

await Promise.all(['600 20px "Barlow Condensed"', '800 20px "Barlow Condensed"'].map(f => document.fonts.load(f)));
let match = new Match({ mode: 'duelo', bots: 3, playerBot: true }), state = 'menu', models = [];
const world = buildScene(match.map), scene = world.scene;
const setShadows = () => { world.light.castShadow = cfg.sombras; }; setShadows();

// --- Entrada ---
const held = {}, look = { yaw: 0, pitch: 0 }, tap = {}; let edge = {}, mouse = [false, false, false], shake = 0, zoom = 0;
const DIRS = { KeyW: [1, 0], KeyS: [-1, 0], KeyA: [0, -1], KeyD: [0, 1], ArrowUp: [1, 0], ArrowDown: [-1, 0], ArrowLeft: [0, -1], ArrowRight: [0, 1] };
const axes = () => { if (touch && pad.stick.on) return { f: pad.stick.f, r: pad.stick.r }; let f = 0, r = 0; for (const k in DIRS) if (held[k]) { f += DIRS[k][0]; r += DIRS[k][1]; } return { f: Math.sign(f), r: Math.sign(r) }; };
addEventListener('keydown', e => {
  if (state !== 'play') return; if (e.code === 'Tab' || e.code === 'Space' || e.code.startsWith('Arrow')) e.preventDefault();
  if (e.repeat) return; held[e.code] = true;
  if (DIRS[e.code]) { const t = performance.now(); if (t - (tap[e.code] || 0) < 240) { edge.dash = { f: DIRS[e.code][0], r: DIRS[e.code][1] }; tap[e.code] = 0; } else tap[e.code] = t; }
  if (e.code === 'Space') edge.jump = true; if (e.code === 'KeyE') edge.launch = true; if (e.code === 'KeyR') edge.reload = true;
  if (e.code.startsWith('Shift')) dashNow();
  const n = { Digit1: 0, Digit2: 1, Digit3: 2 }[e.code]; if (n !== undefined) edge.weapon = n; if (e.code === 'KeyQ') edge.weapon = match.actors[0].last;
  if (e.code === 'Tab') board(true);
});
addEventListener('keyup', e => { held[e.code] = false; if (e.code === 'Tab') board(false); });
const canvas = $('#c'), dashNow = () => { const a = axes(); edge.dash = a.f || a.r ? a : { f: 1, r: 0 }; };
let assist = 0;
const pad = makeTouch($('#touch'), {
  onLook(dx, dy) { if (state !== 'play') return; const s = 0.0055 * cfg.sens * (1 - zoom * 0.45); look.yaw -= dx * s; look.pitch = Math.max(-1.45, Math.min(1.45, look.pitch - dy * s)); },
  onPress(b) {
    if (state !== 'play') return; const gun = match.actors[0].weapon > 0;
    if (b === 'atk') { mouse[0] = true; edge.slash = true; assist = 0.3; } else if (b === 'block') mouse[2] = true; else if (b === 'jump') edge.jump = true; else if (b === 'dash') dashNow();
    else if (b === 'alt') edge[gun ? 'reload' : 'launch'] = true; else if (b === 'pause') pause(); else if (b === 'board') board($('#board').hidden); else edge.weapon = +b;
  },
  onRelease(b) { if (b === 'atk') mouse[0] = false; if (b === 'block') mouse[2] = false; },
});
const setTouch = v => { touch = v; document.body.classList.toggle('touch', v); }; setTouch(touch);
// El modo sigue al último dispositivo con que se tocó un botón del menú
addEventListener('click', e => { if (e.pointerType === 'touch' || e.pointerType === 'mouse') setTouch(e.pointerType === 'touch'); }, true);
// Ayuda de puntería táctil: acerca la mira al rival visible más próximo a ella mientras atacas
function aimAssist(dt) {
  assist = mouse[0] ? 0.3 : Math.max(0, assist - dt); const a = match.actors[0]; if (!touch || !cfg.ayuda || !assist || a.dead) return;
  const eye = [a.pos[0], a.pos[1] + 1.5, a.pos[2]]; let best = null, bd = 1e9;
  for (const o of match.actors) {
    if (o === a || o.dead) continue; const p = [o.pos[0], o.pos[1] + 1.1, o.pos[2]], dx = p[0] - cam.position.x, dz = p[2] - cam.position.z, near = Math.hypot(o.pos[0] - a.pos[0], o.pos[2] - a.pos[2]), y = Math.atan2(-dx, -dz) - look.yaw;
    const yaw = Math.atan2(Math.sin(y), Math.cos(y)), pit = Math.atan2(p[1] - cam.position.y, Math.hypot(dx, dz)) - look.pitch, d = Math.hypot(yaw, a.weapon ? pit : 0), cone = a.weapon ? 0.2 : near < 4.5 ? 1 : 0;
    if (d < cone && d < bd && match.world.sees(eye, p)) { bd = d; best = [yaw, a.weapon ? pit : 0]; }
  }
  if (best) { const k = 1 - Math.exp(-dt * (a.weapon ? 7 : 14)); look.yaw += best[0] * k; look.pitch += best[1] * k; }
}
 let locked = false, noLock = false, lockAt = 0;
document.addEventListener('mousemove', e => { if (touch || state !== 'play' || !(locked || noLock)) return;
  // Al capturar el mouse, el navegador puede informar un salto falso: se descarta
  if (performance.now() - lockAt < 120 || Math.abs(e.movementX) > 400 || Math.abs(e.movementY) > 400) return;
  const s = 0.0022 * cfg.sens * (1 - zoom * 0.45); look.yaw -= e.movementX * s; look.pitch = Math.max(-1.45, Math.min(1.45, look.pitch - e.movementY * s)); });
canvas.addEventListener('mousedown', e => { if (state !== 'play') return; mouse[e.button] = true; if (e.button === 0) edge.slash = true; });
addEventListener('mouseup', e => { mouse[e.button] = false; }); addEventListener('contextmenu', e => e.preventDefault());
addEventListener('wheel', e => { if (state === 'play') edge.weapon = (match.actors[0].weapon + (e.deltaY > 0 ? 1 : 2)) % 3; }, { passive: true });
const clearInput = () => { for (const k in held) held[k] = false; mouse = [false, false, false]; edge = {}; pad.reset(); };
addEventListener('blur', () => { if (state === 'play' && !touch) pause(); }); document.addEventListener('visibilitychange', () => { if (document.hidden && state === 'play') pause(); });
document.addEventListener('pointerlockchange', () => { locked = document.pointerLockElement === canvas; lockAt = performance.now(); if (!locked && state === 'play' && !noLock && !touch) pause(); });
async function lock() { try { await canvas.requestPointerLock(); return true; } catch (e) { return e; } }

// --- Efectos ---
const fx = []; const lineMat = c => new THREE.LineBasicMaterial({ color: c, transparent: true });
const V = p => new THREE.Vector3(...p);
function tracer(a, b, c) { const l = new THREE.Line(new THREE.BufferGeometry().setFromPoints([a, b]), lineMat(c)); scene.add(l); fx.push({ o: l, t: 0, d: 0.07, own: true, f: k => l.material.opacity = 0.8 * (1 - k) }); }
const pGeo = new THREE.BoxGeometry(0.05, 0.05, 0.05);
function sparks(p, c, n, v = 4, d = 0.35, size = 1) { const mat = new THREE.MeshBasicMaterial({ color: c }); for (let i = 0; i < n; i++) { const m = new THREE.Mesh(pGeo, mat), s = [0, 0, 0].map(() => (Math.random() - 0.5) * 2 * v); s[1] += v * 0.5; m.position.set(...p); scene.add(m); fx.push({ o: m, t: 0, d: d * (0.6 + Math.random() * 0.6), f: (k, dt) => { s[1] -= 14 * dt; m.position.x += s[0] * dt; m.position.y += s[1] * dt; m.position.z += s[2] * dt; m.scale.setScalar(size * (1 - k)); } }); } }
const flash = p => { const m = new THREE.Mesh(new THREE.IcosahedronGeometry(0.16, 0), new THREE.MeshBasicMaterial({ color: '#ffe2a0' })); m.position.copy(p); m.rotation.set(Math.random() * 6, Math.random() * 6, 0); scene.add(m); fx.push({ o: m, t: 0, d: 0.05, own: true, f: k => m.scale.setScalar(1 + k) }); };
function runFx(dt) { for (let i = fx.length - 1; i >= 0; i--) { const e = fx[i]; e.t += dt; if (e.t >= e.d) { scene.remove(e.o); if (e.own) { e.o.geometry.dispose(); e.o.material.dispose(); } fx.splice(i, 1); } else e.f(e.t / e.d, dt); } }

// --- HUD ---
const goals = [['muro', 'Corre por un muro lateral'], ['walljump', 'Salta desde el muro'], ['bala', 'Bloquea una bala con la katana'], ['guardia', 'Rompe un bloqueo con Elevar (E)'], ['BUTTERFLY', 'Butterfly: salto, dash, corte, bloqueo'], ['SLASH SHOT', 'Slash shot: salto, dash, corte, escopeta']]; let doneG = {};
const drawGoals = () => { $('#goals').hidden = match.mode !== 'practica' || state === 'menu'; $('#goals').innerHTML = '<b>PRÁCTICA</b>' + goals.map(([k, t]) => `<p class="${doneG[k] ? 'ok' : ''}">${t}</p>`).join(''); };
const goal = k => { if (match.mode === 'practica' && !doneG[k] && goals.some(g => g[0] === k)) { doneG[k] = true; drawGoals(); snd.play('item'); } };
const rank = () => [...match.actors].sort((a, b) => b.kills - a.kills || a.deaths - b.deaths);
const boardHTML = () => `<table><tr><th>Jugador<th>Bajas<th>Muertes<th>Combos</tr>${rank().map(a => `<tr class="${a.id ? '' : 'me'}"><td>${a.name}<td>${a.kills}<td>${a.deaths}<td>${a.styles}</tr>`).join('')}</table>`;
const board = v => { $('#board').hidden = !v; if (v) $('#board').innerHTML = boardHTML(); };
const WN = { 0: 'katana', 1: 'pistolas', 2: 'escopeta', tren: 'tren' };
function feed(e) { const d = document.createElement('div'); d.className = e.by?.id === 0 || e.o.id === 0 ? 'me' : ''; d.innerHTML = `${e.by ? `<b>${e.by.name}</b>` : ''} <i>${WN[e.w]}${e.head ? ' a la cabeza' : ''}</i> <b>${e.o.name}</b>`; $('#feed').prepend(d); while ($('#feed').children.length > 5) $('#feed').lastChild.remove(); setTimeout(() => d.remove(), 5000); }
const anim = (el, cls) => { el.classList.remove(cls); void el.offsetWidth; el.classList.add(cls); };
const say = (t, s = '') => { $('#say').innerHTML = `${t}<small>${s}</small>`; anim($('#say'), 'on'); };
const txt = (s, v) => { const e = $(s); if (e.textContent !== String(v)) e.textContent = v; };
function hud() {
  const a = match.actors[0], w = WEAPONS[a.weapon];
  $('#hp i').style.width = a.hp + '%'; $('#ap i').style.width = a.ap * 2 + '%'; txt('#hp b', Math.ceil(a.hp)); txt('#ap b', Math.ceil(a.ap));
  document.querySelectorAll('#arms span').forEach((e, i) => e.classList.toggle('on', i === a.weapon));
  document.querySelectorAll('.tarm').forEach((e, i) => e.classList.toggle('on', i === a.weapon)); txt('#tblock', a.weapon ? 'Mira' : 'Bloquear'); txt('#talt', a.weapon ? 'Recargar' : 'Elevar'); txt('#ammo b', a.weapon ? a.ammo[a.weapon] : ''); txt('#ammo small', a.reloadT > 0 ? 'Recargando' : w.name);
  if (match.mode === 'duelo') { const o = rank().find(x => x.id); txt('#me b', a.kills); txt('#them b', o.kills); txt('#them small', o.name); }
  $('#dead').hidden = !a.dead || state !== 'play'; if (a.dead) txt('#dead b', Math.max(0, 2.6 - a.deadT).toFixed(1));
  $('#dash i').style.width = (1 - Math.min(1, a.dashCd / 0.55)) * 100 + '%'; $('#train').hidden = !(match.mode === 'duelo' && (match.train.x !== null || match.train.t < 3.5));
}

// --- Eventos de la simulación ---
function events() {
  const me = match.actors[0], ear = state === 'menu' ? cam.position : V(me.pos), rx = Math.cos(look.yaw), rz = -Math.sin(look.yaw);
  for (const e of match.events) {
    const at = e.o?.pos || e.a?.pos, mine = e.a === me; let vol = 1, pan = 0;
    if (at) { const dx = at[0] - ear.x, dz = at[2] - ear.z, d = Math.hypot(dx, dz, at[1] - ear.y); vol = 1 / (1 + (d / 9) ** 2); pan = d > 1 ? (dx * rx + dz * rz) / d * 0.8 : 0; }
    if (state === 'menu') vol = 0; const pl = (n, k = 1) => snd.play(n, vol * k, pan);
    switch (e.k) {
      case 'slash': pl('slash'); break; case 'dash': pl('dash'); sparks([e.a.pos[0], e.a.pos[1] + 0.1, e.a.pos[2]], '#d8c0a0', 5, 1.5, 0.3, 1.6); break; case 'roll': pl('dash', 0.7); break;
      case 'jump': pl('jump'); break; case 'land': pl('land'); break; case 'switch': pl('switch'); break; case 'reload': pl('reload'); break;
      case 'walljump': pl('dash', 0.7); if (mine) goal('walljump'); break; case 'wall': if (mine && e.a.wall && !e.a.wall.climb) goal('muro'); break;
      case 'shot': {
        pl(WEAPONS[e.w].id); const mz = models[e.a.id].muzzle(e.w === 2 || e.a.hand); flash(mz); if (mine) shake = Math.max(shake, e.w === 2 ? 0.5 : 0.1);
        for (const r of e.rays) { const p = V(r.p); if (e.w === 1 || Math.random() < 0.6) tracer(mz, p, '#ffd98a'); if (r.what === 'wall') sparks(r.p, '#cdb79c', 2, 2, 0.3); else if (r.what === 'block') sparks(r.p, '#fff0b8', 3, 4, 0.25); }
        break;
      }
      case 'clash': pl('metal'); sparks(e.p, '#ffe9a8', 16, 6, 0.4); if (mine || e.o === me) shake = 0.45; break;
      case 'break': pl('metal', 0.8); if (mine) { say('GUARDIA ROTA'); goal('guardia'); } break;
      case 'deflect': pl('metal', 0.7); if (mine) goal('bala'); break;
      case 'hurt':
        pl('hit'); sparks(e.p, '#b3261e', e.w === 0 ? 12 : 5, 3.5, 0.45, 1.3);
        if (e.by === me) { anim($('#hit'), 'on'); snd.play('mark', 0.8); if (e.w === 0) shake = Math.max(shake, 0.25); }
        if (e.o === me && state !== 'menu') { anim($('#hurt'), 'on'); shake = Math.max(shake, 0.35); if (e.by) { const b = Math.atan2(e.by.pos[0] - me.pos[0], -(e.by.pos[2] - me.pos[2])) + look.yaw; $('#from').style.transform = `rotate(${b}rad)`; anim($('#from'), 'on'); } }
        break;
      case 'kill': if (state !== 'menu') feed(e); if (e.by === me && state !== 'menu') { snd.play('kill'); say('BAJA', e.o.name); } break;
      case 'style': if (mine && state !== 'menu') { say(e.style, 'x' + e.a.styles); snd.play('style'); goal(e.style); } break;
      case 'spawn': if (e.a === me && state === 'play') look.yaw = me.yaw; break;
      case 'item': pl('item'); if (mine) say(e.item.kind === 'hp' ? 'EMPANADA' : 'MOTE CON HUESILLO', e.item.kind === 'hp' ? '+40 vida' : '+35 armadura'); break;
      case 'horn': if (state !== 'menu') snd.play('horn', 0.7); break; case 'train': if (state !== 'menu') snd.play('train', Math.max(0.15, 1 - Math.abs(me.pos[2] - 29) / 45)); break;
      case 'over': if (state === 'play') finish(e.a); break;
    }
  }
  match.events.length = 0;
}

// --- Estados ---
const show = id => { for (const p of ['menu', 'pause', 'end']) $('#' + p).hidden = p !== id; $('#hud').hidden = id === 'menu'; $('#touch').hidden = id !== null; };
function newMatch(o) { models.forEach(m => scene.remove(m.root)); match = new Match(o); models = match.actors.map(a => new Model(a, scene)); $('#feed').innerHTML = ''; clearInput(); }
let mode = 'duelo';
async function begin(m = mode) { mode = m; state = 'load'; snd.start(); snd.setVolume(cfg.vol); newMatch({ mode, level: cfg.level, bots: cfg.bots }); match.events.length = 0; doneG = {}; look.yaw = match.actors[0].yaw; look.pitch = 0; $('#score').hidden = mode !== 'duelo'; await enter(); drawGoals(); }
async function enter() {
  if (touch) { // sin captura de mouse; pantalla completa y horizontal donde el navegador lo permita
    noLock = true; state = 'play'; show(null);
    try { if (!document.fullscreenElement) await document.documentElement.requestFullscreen({ navigationUI: 'hide' }); await screen.orientation.lock('landscape'); } catch { /* iPhone y páginas incrustadas no lo admiten */ }
    return;
  }
  const r = await lock(); if (r !== true && state === 'pause') { txt('#pmsg', 'El navegador aún no libera el mouse. Espera un segundo y vuelve a intentar.'); return; } noLock = r !== true; txt('#pmsg', ''); state = 'play'; show(null); }
function pause() { state = 'pause'; clearInput(); board(false); document.exitPointerLock?.(); show('pause'); }
function finish(a) {
  state = 'end'; const me = match.actors[0], win = a === me, b = cfg.best[cfg.level] ||= { wins: 0, kd: 0 }; if (win) b.wins++; const kd = me.kills / Math.max(1, me.deaths); b.kd = Math.max(b.kd, kd); save();
  txt('#end h2', win ? 'Victoria' : `Ganó ${a.name}`); $('#endt').innerHTML = boardHTML() + `<p>Dificultad ${LEVELS[cfg.level].name}. Victorias: ${b.wins}. Mejor K/D: ${b.kd.toFixed(2)}</p>`; clearInput(); document.exitPointerLock?.(); show('end');
}
function toMenu() { state = 'menu'; newMatch({ mode: 'duelo', bots: 3, playerBot: true }); show('menu'); drawGoals(); if (document.fullscreenElement) document.exitFullscreen().catch(() => {}); }
for (const [id, f] of [['#play', () => begin('duelo')], ['#train-btn', () => begin('practica')], ['#resume', enter], ['#again', () => begin()], ['#quit', toMenu], ['#quit2', toMenu]]) $(id).onclick = f;
const pick = (sel, key) => { const r = () => document.querySelectorAll(sel + ' button').forEach(b => b.setAttribute('aria-pressed', String(cfg[key]) === b.value)); document.querySelectorAll(sel + ' button').forEach(b => b.onclick = () => { cfg[key] = key === 'bots' ? +b.value : b.value; save(); r(); }); r(); };
pick('#lv', 'level'); pick('#nb', 'bots');
document.querySelectorAll('[data-cfg]').forEach(e => { const k = e.dataset.cfg, sync = () => { if (e.type === 'checkbox') e.checked = cfg[k]; else e.value = cfg[k]; }; sync(); e.oninput = () => { cfg[k] = e.type === 'checkbox' ? e.checked : +e.value; save(); setShadows(); snd.setVolume(cfg.vol); }; });

// --- Bucle ---
const pos = new THREE.Vector3(), dir = new THREE.Vector3(), piv = new THREE.Vector3(); let acc = 0, last = performance.now(), T = 0, stepD = 0, tilt = 0;
const at = (a, k, o) => o.set(a.prev[0] + (a.pos[0] - a.prev[0]) * k, a.prev[1] + (a.pos[1] - a.prev[1]) * k, a.prev[2] + (a.pos[2] - a.prev[2]) * k);
function placeCam(k, dt) {
  const a = match.actors[0];
  if (state === 'menu') { const u = T * 0.07; cam.position.set(Math.cos(u) * 26 + 2, 13 + Math.sin(u * 2) * 2, 4 + Math.sin(u) * 14); cam.lookAt(0, 3, 2); return; }
  at(a, k, piv); piv.y += a.dead ? 0.9 : 1.55;
  zoom += ((mouse[2] && a.weapon && state === 'play' ? 1 : 0) - zoom) * Math.min(1, dt * 14); const f = baseFov + Math.min(8, Math.max(0, Math.hypot(a.vel[0], a.vel[2]) - 8)) * 0.9 - zoom * 24; if (Math.abs(cam.fov - f) > 0.05) { cam.fov += (f - cam.fov) * Math.min(1, dt * 10); cam.updateProjectionMatrix(); }
  const cp = Math.cos(look.pitch); dir.set(-Math.sin(look.yaw) * cp, Math.sin(look.pitch), -Math.cos(look.yaw) * cp);
  const right = [Math.cos(look.yaw), 0, -Math.sin(look.yaw)], o = piv.toArray(), sd = Math.max(0, Math.min(0.55, match.world.ray(o, right, 0.8).t - 0.25)), s = [o[0] + right[0] * sd, o[1] + 0.15, o[2] + right[2] * sd], back = [-dir.x, -dir.y, -dir.z], d = Math.max(0.3, Math.min(3.3 - zoom, match.world.ray(s, back, 3.6).t - 0.25));
  cam.position.set(s[0] + back[0] * d, Math.max(0.15, s[1] + back[1] * d), s[2] + back[2] * d);
  shake = Math.max(0, shake - dt * 2.2); const q = shake * shake * 0.06; cam.rotation.set(look.pitch + (Math.random() - 0.5) * q, look.yaw + (Math.random() - 0.5) * q, 0, 'YXZ');
  const side = a.wall && !a.wall.climb ? right[0] * a.wall.n[0] + right[2] * a.wall.n[1] : 0; tilt += (-side * 0.09 - tilt) * Math.min(1, dt * 8); cam.rotation.z = tilt;
  models[0].root.visible = models[0].root.visible && d > 0.9;
}
function aim() { // punto bajo la mira -> dirección desde el arma
  const a = match.actors[0], o = cam.position.toArray(), d = dir.toArray(), skip = Math.max(0, (a.pos[0] - o[0]) * d[0] + (a.pos[1] + 1.4 - o[1]) * d[1] + (a.pos[2] - o[2]) * d[2]), s = o.map((v, i) => v + d[i] * skip);
  let t = match.world.ray(s, d, 90).t, who = null; for (const b of match.actors) if (b !== a && !b.dead) { const r = rayBox(s, d, [b.pos[0] - R, b.pos[1], b.pos[2] - R], [b.pos[0] + R, b.pos[1] + b.h, b.pos[2] + R], t); if (r) { t = r.t; who = b; } }
  $('#cross').classList.toggle('foe', !!who); $('#tag').textContent = who ? who.name : '';
  const q = s.map((v, i) => v + d[i] * Math.max(t, 0.5) - (i === 1 ? a.pos[1] + 1.5 : a.pos[i])), l = Math.hypot(...q); return q.map(v => v / l);
}
// En celular baja la resolución si no se sostienen ~40 cuadros por segundo
let slow = 0, ratio = renderer.getPixelRatio();
function adapt(dt) { if (!touch || state !== 'play') return; slow = Math.max(0, slow + (dt > 0.025 ? dt : -dt)); if (slow > 1.5 && ratio > 0.75) { slow = 0; ratio = Math.max(0.75, ratio - 0.25); renderer.setPixelRatio(ratio); resize(); } }
function frame(now) {
  requestAnimationFrame(frame); const dt = Math.min(0.05, (now - last) / 1000); last = now; T += dt; adapt(dt);
  if (state === 'play' || state === 'menu') {
    acc += dt; const me = match.actors[0]; let inp = null;
    if (state === 'play') { placeCam(1, 0); aimAssist(dt);  const m = axes(); inp = { ...noInput(), ...m, yaw: look.yaw, pitch: look.pitch, block: mouse[2] && me.weapon === 0, fire: mouse[0], aim: aim() }; }
    while (acc >= DT) { if (inp) Object.assign(inp, { jump: false, slash: false, launch: false, reload: false, dash: null, weapon: null }, edge); edge = {}; match.step(DT, inp); acc -= DT; if (match.over) break; }
    if (match.over && state === 'menu') toMenu();
    events();
    if (state === 'play' && (me.grounded || me.wall) && (stepD += Math.hypot(me.vel[0], me.vel[2]) * dt) > 2.3) { stepD = 0; snd.play('step'); }
  }
  const k = state === 'end' ? 1 : acc / DT;
  match.actors.forEach((a, i) => { at(a, k, pos); const m = models[i]; let y = a.id || state === 'menu' || a.dead ? a.yaw : look.yaw; if (a.id || state === 'menu') { const d = Math.atan2(Math.sin(y - (m.yaw ?? y)), Math.cos(y - (m.yaw ?? y))); y = (m.yaw ?? y) + d * Math.min(1, dt * 18); } m.yaw = y; m.update(a, pos, y, state === 'pause' ? 0 : dt, a.id === 0); });
  placeCam(k, dt); runFx(dt); world.update(match, T, dt); if (state !== 'menu') hud(); renderer.render(scene, cam);
}
models = match.actors.map(a => new Model(a, scene)); show('menu'); $('#load').remove(); requestAnimationFrame(frame);
window.__duelo = { get match() { return match; }, get state() { return state; }, look, renderer, held, cam };
