// Controles táctiles: joystick flotante a la izquierda, mirar a la derecha y botones multitáctiles.
export function makeTouch(layer, { onLook, onPress, onRelease }) {
  const live = new Map(), stick = { on: false, f: 0, r: 0 }, base = layer.querySelector('#stick'), nub = base.firstElementChild, MAX = 48, DEAD = 10;
  layer.addEventListener('pointerdown', e => {
    e.preventDefault();
    const b = e.target.closest('[data-b]'), left = e.clientX < innerWidth * 0.42;
    const t = { x: e.clientX, y: e.clientY, role: b ? (b.dataset.look === '0' ? 'tap' : 'look') : left && !stick.on ? 'stick' : 'look', b };
    live.set(e.pointerId, t); try { layer.setPointerCapture(e.pointerId); } catch { /* puntero ya soltado */ }
    if (b) { b.classList.add('down'); onPress(b.dataset.b); }
    if (t.role === 'stick') { stick.on = true; stick.f = stick.r = 0; base.style.left = t.x + 'px'; base.style.top = t.y + 'px'; base.classList.add('live'); nub.style.transform = ''; }
  });
  layer.addEventListener('pointermove', e => {
    const t = live.get(e.pointerId); if (!t) return;
    const dx = e.clientX - t.x, dy = e.clientY - t.y;
    if (t.role === 'look') { t.x = e.clientX; t.y = e.clientY; onLook(dx, dy); }
    else if (t.role === 'stick') {
      const l = Math.hypot(dx, dy), k = l > MAX ? MAX / l : 1; nub.style.transform = `translate(${dx * k}px,${dy * k}px)`;
      // Eje casi nulo a cero: facilita ir recto y pegarse de lado a los muros
      const snap = v => Math.abs(v) < 0.26 ? 0 : v; stick.f = l > DEAD ? snap(-dy / l) : 0; stick.r = l > DEAD ? snap(dx / l) : 0;
    }
  });
  const end = e => {
    const t = live.get(e.pointerId); if (!t) return; live.delete(e.pointerId);
    if (t.b && ![...live.values()].some(o => o.b === t.b)) { t.b.classList.remove('down'); onRelease(t.b.dataset.b); }
    if (t.role === 'stick') stop();
  };
  const stop = () => { stick.on = false; stick.f = stick.r = 0; base.classList.remove('live'); base.style.left = base.style.top = ''; nub.style.transform = ''; };
  for (const n of ['pointerup', 'pointercancel']) layer.addEventListener(n, end);
  return { stick, reset() { live.clear(); stop(); layer.querySelectorAll('.down').forEach(b => b.classList.remove('down')); } };
}
