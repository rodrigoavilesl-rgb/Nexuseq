// Empaqueta todo en un único HTML que funciona sin conexión.
import { build } from 'esbuild';
import { readFileSync, writeFileSync } from 'node:fs';
const r = await build({ entryPoints: ['src/main.js'], bundle: true, minify: true, format: 'esm', target: 'es2022', write: false, legalComments: 'inline' });
const font = w => `@font-face{font-family:"Barlow Condensed";font-weight:${w};src:url(data:font/woff2;base64,${readFileSync(`node_modules/@fontsource/barlow-condensed/files/barlow-condensed-latin-${w}-normal.woff2`, 'base64')})}`;
const js = r.outputFiles[0].text.replace(/<\/script/g, '<\\/script');
const html = readFileSync('src/index.html', 'utf8').replace('/*FONTS*/', () => font(600) + font(800)).replace('/*JS*/', () => js);
writeFileSync('duelo-villa-alemana.html', html); console.log('duelo-villa-alemana.html', (html.length / 1024).toFixed(0), 'KB');
