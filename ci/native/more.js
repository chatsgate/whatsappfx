// more.js <classes of java.desktop, as jimage lists them>: what the recorder cannot see on a hidden desktop: Java's tray toolkit called from its native side, and the shapes of Windows calls
const fs = require('fs'), out = { reflection: [], foreign: { downcalls: [] } };
let pkg = '';
for (const l of fs.readFileSync(process.argv[2], 'utf8').split(/\r?\n/)) {
  const p = /Package:\s*(\S+)/.exec(l); if (p) { pkg = p[1]; continue; }
  const c = /^\s+(\S+)\.class$/.exec(l); if (c && pkg && !/^(module|package)-info$/.test(c[1])) out.reflection.push({ type: pkg + '.' + c[1], jniAccessible: true, allDeclaredMethods: true, allDeclaredConstructors: true, allDeclaredFields: true });
}
const kinds = ['void*', 'jint', 'jlong'];
const lists = n => n === 0 ? [[]] : lists(n - 1).flatMap(l => kinds.map(k => [...l, k]));
for (const r of ['void', ...kinds]) for (let n = 0; n <= 5; n++) for (const p of lists(n)) out.foreign.downcalls.push({ returnType: r, parameterTypes: p });
fs.mkdirSync('ci/native/metadata/more', { recursive: true });
fs.writeFileSync('ci/native/metadata/more/reachability-metadata.json', JSON.stringify(out, null, 0).replace(/\},\{/g, '},\n{'));
console.log(out.reflection.length, 'classes,', out.foreign.downcalls.length, 'shapes');
