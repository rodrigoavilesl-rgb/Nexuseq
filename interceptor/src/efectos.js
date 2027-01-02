// Particulas, bolas de fuego volumetricas, haces y escombros. Mezcla premultiplicada: un solo lote para humo y luz.
import * as THREE from 'three';
const BL = { transparent: true, depthWrite: false, blending: THREE.CustomBlending, blendSrc: THREE.OneFactor, blendDst: THREE.OneMinusSrcAlphaFactor, blendEquation: THREE.AddEquation };
const R = (a = 0, b = 1) => a + Math.random() * (b - a);

function atlas() {
  const S = 256, c = document.createElement('canvas'); c.width = c.height = S * 2; const x = c.getContext('2d');
  let g = x.createRadialGradient(128, 128, 0, 128, 128, 126); g.addColorStop(0, 'rgba(255,255,255,1)'); g.addColorStop(.12, 'rgba(255,255,255,.72)'); g.addColorStop(.4, 'rgba(255,255,255,.17)'); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.fillRect(0, 0, S, S);
  x.save(); x.beginPath(); x.rect(S, 0, S, S); x.clip(); for (let i = 0; i < 70; i++) { const a = R(0, 6.28), d = R(0, 62) * Math.sqrt(R()), r = R(18, 52), px = S + 128 + Math.cos(a) * d, py = 128 + Math.sin(a) * d, v = Math.round(R(110, 255)); g = x.createRadialGradient(px, py, 0, px, py, r); g.addColorStop(0, `rgba(${v},${v},${v},.24)`); g.addColorStop(1, `rgba(${v},${v},${v},0)`); x.fillStyle = g; x.fillRect(S, 0, S, S); } x.restore();
  g = x.createRadialGradient(128, 384, 70, 128, 384, 126); g.addColorStop(0, 'rgba(255,255,255,0)'); g.addColorStop(.72, 'rgba(255,255,255,.28)'); g.addColorStop(.86, 'rgba(255,255,255,1)'); g.addColorStop(.93, 'rgba(255,255,255,.3)'); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.fillRect(0, S, S, S);
  x.save(); x.translate(384, 384); x.globalCompositeOperation = 'lighter'; for (let k = 0; k < 14; k++) { x.rotate(6.283 / 14 + R(-.1, .1)); const L = R(50, 124); g = x.createLinearGradient(0, 0, L, 0); g.addColorStop(0, 'rgba(255,255,255,.55)'); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.beginPath(); x.moveTo(0, -5); x.lineTo(L, 0); x.lineTo(0, 5); x.fill(); } x.restore();
  const t = new THREE.CanvasTexture(c); t.generateMipmaps = true; t.minFilter = THREE.LinearMipmapLinearFilter; return t;
}
export const LUZ = 0, HUMO = 1, ANILLO = 2, ESTRELLA = 3;

export class Particulas {
  constructor(max) {
    this.max = max; this.n = 0; this.p = []; this.libre = [];
    const g = this.geo = new THREE.InstancedBufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array([-1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0]), 3)); g.setIndex([0, 1, 2, 0, 2, 3]);
    const at = (n, s) => { const a = new THREE.InstancedBufferAttribute(new Float32Array(max * s), s); a.setUsage(THREE.DynamicDrawUsage); g.setAttribute(n, a); return a; };
    this.a = at('iA', 4); this.b = at('iB', 4); this.c = at('iC', 4); this.d = at('iD', 3);
    this.mesh = new THREE.Mesh(g, new THREE.ShaderMaterial({ ...BL, uniforms: { t: { value: atlas() } },
      vertexShader: `attribute vec4 iA,iB,iC; attribute vec3 iD; varying vec2 vU; varying vec4 vC; varying float vAdd;
        void main(){ vec4 c=viewMatrix*vec4(iA.xyz,1.); vec2 q=position.xy; vec3 v=(viewMatrix*vec4(iD,0.)).xyz; float L=length(v.xy);
          if(iB.w>0.&&L>.001){ vec2 d=v.xy/L, n=vec2(-d.y,d.x); c.xy+=d*q.x*(iA.w+L*iB.w)+n*q.y*iA.w; }
          else { float s=sin(iB.x),k=cos(iB.x); c.xy+=mat2(k,s,-s,k)*q*iA.w; }
          vU=(position.xy*.5+.5)*.5+vec2(mod(iB.y,2.),1.-floor(iB.y/2.))*.5; vC=iC; vAdd=iB.z; gl_Position=projectionMatrix*c; }`,
      fragmentShader: `uniform sampler2D t; varying vec2 vU; varying vec4 vC; varying float vAdd; void main(){ vec4 s=texture2D(t,vU); float a=s.a*vC.a; gl_FragColor=vec4(vC.rgb*s.rgb*a,a*(1.-vAdd)); }` }));
    this.mesh.frustumCulled = false; this.mesh.renderOrder = 5;
  }
  // o: x,y,z vx,vy,vz vida tam tam2 rgb alfa tipo add est(iramiento) g(ravedad) roce rot vrot
  add(o) {
    if (this.p.length >= this.max) return; const q = this.libre.pop() || {};
    q.x = o.x; q.y = o.y; q.z = o.z; q.vx = o.vx || 0; q.vy = o.vy || 0; q.vz = o.vz || 0; q.v = q.v0 = o.vida; q.s = o.tam; q.s2 = o.tam2 ?? o.tam; q.c = o.c; q.c2 = o.c2 || o.c; q.a = o.a ?? 1; q.k = o.tipo || 0; q.ad = o.add ?? 1; q.e = o.est || 0; q.g = o.g || 0; q.f = o.roce || 0; q.r = o.rot ?? R(0, 6.28); q.vr = o.vrot || 0; q.in = o.entra || 0; q.reb = o.reb || 0; this.p.push(q);
  }
  paso(dt) {
    const P = this.p, A = this.a.array, B = this.b.array, C = this.c.array, D = this.d.array; let n = 0;
    for (let i = 0; i < P.length; i++) {
      const q = P[i]; q.v -= dt; if (q.v <= 0) { this.libre.push(q); continue; }
      const f = Math.exp(-q.f * dt); q.vx *= f; q.vy = q.vy * f - q.g * dt; q.vz *= f; q.x += q.vx * dt; q.y += q.vy * dt; q.z += q.vz * dt; q.r += q.vr * dt;
      if (q.reb && q.y < .3 && q.vy < 0) { q.y = .3; q.vy *= -q.reb; q.vx *= .6; }
      P[n] = q; const u = 1 - q.v / q.v0, j = n * 4, m = n * 3; n++; const al = q.a * (u < q.in ? u / q.in : 1 - (u - q.in) / (1 - q.in));
      A[j] = q.x; A[j + 1] = q.y; A[j + 2] = q.z; A[j + 3] = q.s + (q.s2 - q.s) * (1 - (1 - u) * (1 - u)); B[j] = q.r; B[j + 1] = q.k; B[j + 2] = q.ad; B[j + 3] = q.e; for (let k = 0; k < 3; k++) C[j + k] = q.c[k] + (q.c2[k] - q.c[k]) * u; C[j + 3] = al; D[m] = q.vx; D[m + 1] = q.vy; D[m + 2] = q.vz;
    }
    P.length = n; this.geo.instanceCount = n; for (const [a, s] of [[this.a, 4], [this.b, 4], [this.c, 4], [this.d, 3]]) { a.clearUpdateRanges(); a.addUpdateRange(0, n * s); a.needsUpdate = true; }
  }
}

const RUIDO = `float h(vec3 p){p=fract(p*.3183099+.1);p*=17.;return fract(p.x*p.y*p.z*(p.x+p.y+p.z));}
float n3(vec3 x){vec3 i=floor(x),f=fract(x);f=f*f*(3.-2.*f);return mix(mix(mix(h(i),h(i+vec3(1,0,0)),f.x),mix(h(i+vec3(0,1,0)),h(i+vec3(1,1,0)),f.x),f.y),mix(mix(h(i+vec3(0,0,1)),h(i+vec3(1,0,1)),f.x),mix(h(i+vec3(0,1,1)),h(i+vec3(1,1,1)),f.x),f.y),f.z);}`;
// Esferas 3D deformadas por ruido, con rampa de temperatura y disolucion a humo.
export class Fuego {
  constructor(max = 40) {
    this.max = max; this.l = []; const b = new THREE.IcosahedronGeometry(1, 9), g = this.geo = new THREE.InstancedBufferGeometry(); g.setAttribute('position', b.attributes.position);
    this.a = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4); this.b = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4); this.c = new THREE.InstancedBufferAttribute(new Float32Array(max), 1); g.setAttribute('iA', this.a); g.setAttribute('iB', this.b); g.setAttribute('iC', this.c);
    this.mesh = new THREE.Mesh(g, new THREE.ShaderMaterial({ ...BL, vertexShader: `attribute vec4 iA,iB; attribute float iC; varying vec3 vN,vT; varying float vE,vS,vF; ${RUIDO}
      void main(){ vec3 n=normalize(position); float e=iB.w; float d=n3(n*1.9+iC*17.+vec3(0,-e*1.2,0))*.75+n3(n*4.3+iC*9.-e)*.3; vec3 p=iA.xyz+n*iA.w*(.12+d*1.75); vec4 m=viewMatrix*vec4(p,1.); vF=abs(dot(normalize(-m.xyz),normalize((viewMatrix*vec4(n,0.)).xyz))); vN=n; vT=iB.rgb; vE=e; vS=iC; gl_Position=projectionMatrix*m; }`,
      fragmentShader: `varying vec3 vN,vT; varying float vE,vS,vF; ${RUIDO}
      void main(){ vec3 q=vN*2.6+vS*31.+vec3(0,-vE*1.6,0); float n=n3(q)*.58+n3(q*2.3+4.)*.28+n3(q*5.1)*.14; float heat=1.02-vE*1.55+(n-.52)*2.6; float dis=smoothstep(vE*1.15-.36,vE*1.15-.14,n); float ed=smoothstep(.02,.55,vF);
        float a=ed*dis*(1.-smoothstep(.72,1.,vE)); float hc=max(heat,0.); vec3 col=vT*pow(hc,1.5)*.95+mix(vT,vec3(1.,.85,.55),.5)*pow(min(hc,1.5),4.)*.75; vec3 smk=vec3(.05,.045,.045)*(.5+n)+vT*.05*(1.-vE);
        gl_FragColor=vec4((col+smk)*a,a*mix(.9,.97,clamp(heat,0.,1.))); }` })); this.mesh.frustumCulled = false; this.mesh.renderOrder = 4;
  }
  add(x, y, z, r, vida, c) { if (this.l.length >= this.max) this.l.shift(); this.l.push({ x, y, z, r, t: 0, vida, c, s: Math.random() }); }
  paso(dt) {
    let n = 0; for (const f of this.l) { f.t += dt; if (f.t >= f.vida) continue; const u = f.t / f.vida, j = n * 4; this.a.array.set([f.x, f.y + u * u * f.r * .5, f.z, f.r * (.25 + .85 * (1 - Math.pow(1 - u, 4)))], j); this.b.array.set([...f.c, u], j); this.c.array[n] = f.s; this.l[n++] = f; }
    this.l.length = n; this.geo.instanceCount = n; this.a.needsUpdate = this.b.needsUpdate = this.c.needsUpdate = true;
  }
}
// Segmentos luminosos de cara a la camara: trazadoras, laser, rayos.
export class Haces {
  constructor(max = 420) {
    this.max = max; this.n = 0; const g = this.geo = new THREE.InstancedBufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array([0, -1, 0, 1, -1, 0, 1, 1, 0, 0, 1, 0]), 3)); g.setIndex([0, 1, 2, 0, 2, 3]);
    this.a = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4); this.b = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4); this.c = new THREE.InstancedBufferAttribute(new Float32Array(max * 3), 3); g.setAttribute('iA', this.a); g.setAttribute('iB', this.b); g.setAttribute('iC', this.c);
    this.mesh = new THREE.Mesh(g, new THREE.ShaderMaterial({ ...BL, side: THREE.DoubleSide, vertexShader: `attribute vec4 iA,iB; attribute vec3 iC; varying vec3 vC; varying vec2 vQ; void main(){ vec3 a=(viewMatrix*vec4(iA.xyz,1.)).xyz,b=(viewMatrix*vec4(iB.xyz,1.)).xyz; vec3 d=normalize(b-a+1e-5),n=normalize(cross(d,-a)); float e=iA.w; vec3 p=mix(a-d*e*.5,b+d*e*.5,position.x)+n*position.y*e; vC=iC; vQ=vec2(mix(iB.w,1.,position.x),position.y); gl_Position=projectionMatrix*vec4(p,1.); }`,
      fragmentShader: `varying vec3 vC; varying vec2 vQ; void main(){ float d=abs(vQ.y); float g=pow(1.-d,2.5)*.6+smoothstep(.28,.05,d)*1.6; gl_FragColor=vec4((vC+vec3(.6)*smoothstep(.2,0.,d)*length(vC))*g*vQ.x,0.); }` })); this.mesh.frustumCulled = false; this.mesh.renderOrder = 6;
  }
  reset() { this.n = 0; }
  add(x1, y1, z1, x2, y2, z2, w, r, g, b, cola = 1) { if (this.n >= this.max) return; const j = this.n++ * 4; this.a.array.set([x1, y1, z1, w], j); this.b.array.set([x2, y2, z2, cola], j); this.c.array.set([r, g, b], j / 4 * 3); }
  fin() { this.geo.instanceCount = this.n; this.a.needsUpdate = this.b.needsUpdate = this.c.needsUpdate = true; }
}
// Trozos 3D con gravedad y rebote.
export class Escombros {
  constructor(max, mat) {
    const g = new THREE.TetrahedronGeometry(1, 1), n = g.attributes.position.count; g.deleteAttribute('uv'); g.setAttribute('color', new THREE.BufferAttribute(new Float32Array(n * 3).fill(1), 3)); g.setAttribute('g', new THREE.BufferAttribute(new Float32Array(n).fill(.9), 1));
    this.mesh = new THREE.InstancedMesh(g, mat, max); this.mesh.frustumCulled = false; this.mesh.count = 0; this.mesh.setColorAt(0, new THREE.Color()); this.max = max; this.l = []; this.o = new THREE.Object3D(); this.k = new THREE.Color();
  }
  add(x, y, z, vx, vy, vz, s, c, humo) { if (this.l.length < this.max) this.l.push({ x, y, z, vx, vy, vz, s, c, humo, t: 0, vida: R(1.1, 2.6), rx: R(0, 6), ry: R(0, 6), w: R(-9, 9) }); }
  paso(dt, part) {
    let n = 0; for (const d of this.l) {
      d.t += dt; if (d.t > d.vida) continue; d.vy -= 34 * dt; d.x += d.vx * dt; d.y += d.vy * dt; d.z += d.vz * dt; d.rx += d.w * dt; d.ry += d.w * .7 * dt; if (d.y < .4 && d.vy < 0) { d.y = .4; d.vy *= -.35; d.vx *= .55; d.vz *= .55; d.w *= .5; }
      const e = Math.max(0, 1 - d.t / d.vida * 1.3); this.o.position.set(d.x, d.y, d.z); this.o.rotation.set(d.rx, d.ry, 0); this.o.scale.setScalar(d.s * Math.min(1, (d.vida - d.t) * 4)); this.o.updateMatrix(); this.mesh.setMatrixAt(n, this.o.matrix); this.mesh.setColorAt(n, this.k.setRGB(.05 + d.c[0] * e, .05 + d.c[1] * e * e, .05 + d.c[2] * e * e));
      if (d.humo && Math.random() < dt * 34) part.add({ x: d.x, y: d.y, z: d.z, vida: R(.4, .8), tam: d.s * 1.1, tam2: d.s * 3.2, c: [d.c[0] * .9 * e + .05, d.c[1] * .6 * e + .05, d.c[2] * .5 * e + .05], c2: [.03, .03, .035], a: .5, tipo: HUMO, add: .35 * e });
      this.l[n++] = d;
    }
    this.l.length = n; this.mesh.count = n; this.mesh.instanceMatrix.needsUpdate = true; this.mesh.instanceColor.needsUpdate = true;
  }
}
