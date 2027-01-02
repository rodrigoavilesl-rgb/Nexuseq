// Empaqueta todo (JS, CSS, fuente y audio) en un unico HTML sin conexion.
import { build } from 'esbuild'; import { readFileSync as R, writeFileSync as W, readdirSync, mkdirSync, copyFileSync } from 'node:fs'; import { fileURLToPath } from 'node:url'; import { dirname, join } from 'node:path';
const raiz = join(dirname(fileURLToPath(import.meta.url)), '..'), P = (...a) => join(raiz, ...a);
const og = [...readdirSync(P('audio')).filter(f => f.endsWith('.ogg')).map(f => ['../audio/' + f, f]), ...readdirSync(P('audio/sfx')).map(f => ['../audio/sfx/' + f, f])];
W(P('src/audio.gen.js'), og.map(([p], i) => `import a${i} from '${p}';`).join('\n') + `\nexport default {${og.map(([, f], i) => `${f.slice(0, -4)}:a${i}`).join(',')}};\n`);
const js = (await build({ entryPoints: [P('src/main.js')], bundle: true, minify: true, write: false, format: 'iife', target: 'chrome80', loader: { '.ogg': 'binary' }, legalComments: 'none' })).outputFiles[0].text.replace(/<\/script/gi, '<\\/script');
const fu = [600, 800, 900].map(w => `@font-face{font-family:Saira;font-weight:${w};src:url(data:font/woff2;base64,${R(P(`node_modules/@fontsource/saira-extra-condensed/files/saira-extra-condensed-latin-${w}-normal.woff2`)).toString('base64')}) format("woff2")}`).join('');
const html = R(P('src/index.html'), 'utf8').replace('/*CSS*/', () => fu + R(P('src/estilo.css'), 'utf8')).replace('/*JS*/', () => js);
mkdirSync(P('dist'), { recursive: true }); W(P('dist/interceptor.html'), html); mkdirSync(P('android/app/src/main/assets'), { recursive: true }); copyFileSync(P('dist/interceptor.html'), P('android/app/src/main/assets/index.html')); console.log('dist/interceptor.html', (html.length / 1048576).toFixed(2), 'MB');
