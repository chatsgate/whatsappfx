// more.js <classes of java.desktop, as jimage lists them>: what the recorder cannot see on a hidden desktop: Java's tray toolkit called from its native side, and the shapes of Windows calls
const fs = require('fs'), out = { reflection: [], foreign: { downcalls: [] } };
for (const l of fs.readFileSync(process.argv[2], 'utf8').split('\n')) {
  const c = l.trim();
  if (c.endsWith('.class') && c.includes('/') && !c.includes('-info')) out.reflection.push({ type: c.slice(0, -6).replaceAll('/', '.'), jniAccessible: true, allDeclaredMethods: true, allDeclaredConstructors: true, allDeclaredFields: true });
}
const kinds = ['void*', 'jint', 'jlong'];
const lists = n => n === 0 ? [[]] : lists(n - 1).flatMap(l => kinds.map(k => [...l, k]));
for (const r of ['void', ...kinds]) for (let n = 0; n <= 5; n++) for (const p of lists(n)) out.foreign.downcalls.push({ returnType: r, parameterTypes: p });
fs.mkdirSync('ci/native/metadata/more', { recursive: true });
fs.writeFileSync('ci/native/metadata/more/reachability-metadata.json', JSON.stringify(out).replaceAll('},{', '},\n{'));
console.log(out.reflection.length, 'classes,', out.foreign.downcalls.length, 'shapes');
