/**
 * The Raycast extension's parts that need no Raycast: what is decided (logic.ts), and joining, sending and fetching (client.ts).
 *
 *   node test/raycast.test.mjs                                          the decisions only
 *   DROPIT_BASE=http://127.0.0.1:8799 node test/raycast.test.mjs        …and against a local service
 */
import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { mkdtemp, readFile, writeFile, rm, readdir } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { randomUUID } from 'node:crypto';

// The source imports "./logic", as Raycast's build expects; Node wants the file's own name
registerHooks({ resolve: (spec, ctx, next) => next(/^\.\/\w+$/.test(spec) && ctx.parentURL?.endsWith('.ts') ? `${spec}.ts` : spec, ctx) });
const L = await import('../raycast/src/logic.ts');
const C = await import('../raycast/src/client.ts');

let passed = 0;
const failed = [];
const test = async (name, run) => {
  try { await run(); passed++; } catch (e) { failed.push(name); console.log(`FAIL ${name}\n     ${e.message}`); }
};

await test('a copied file goes as the file; words that come with a picture of themselves go as words', () => {
  assert.deepEqual(L.clipOf({ text: 'a b.pdf', file: 'file:///Users/x/a%20b.pdf' }), { file: '/Users/x/a b.pdf' });
  assert.deepEqual(L.clipOf({ text: '/Users/x/a.pdf', file: '/Users/x/a.pdf' }), { file: '/Users/x/a.pdf' });
  assert.deepEqual(L.clipOf({ text: '', file: '/tmp/Image.png' }), { file: '/tmp/Image.png' });
  assert.deepEqual(L.clipOf({ text: '1\t2', file: '/tmp/table.png' }), { text: '1\t2' });
  assert.deepEqual(L.clipOf({ text: ' hi ' }), { text: ' hi ' });
  assert.equal(L.clipOf({ text: '  \n' }), null);
  assert.equal(L.clipOf({}), null);
});
await test('this computer has the same fingerprint as with the command-line tool', async () => {
  const { createRequire } = await import('node:module');
  const cli = await readFile(new URL('../cli/dropit', import.meta.url), 'utf8');
  const part = (from, to) => cli.slice(cli.indexOf(from), cli.indexOf(to, cli.indexOf(from)));
  const code = part('function deviceKey(kind, facts)', '/** Host name, user') + part('function machineFacts()', 'const JOIN_POLL_MS');
  const run = new Function('require', `const crypto = require('node:crypto'), os = require('node:os'), fs = require('node:fs'), path = require('node:path');
    const CONFIG = path.join(os.homedir(), '.config', 'dropit', 'config.json');\n${code}\nreturn deviceKey('cli', machineFacts());`);
  assert.equal(C.computerKey(), run(createRequire(import.meta.url)));
});
await test('the pairing code however it is typed, or the link that holds it', () => {
  assert.equal(L.codeIn(' k7m 2-qx '), 'K7M2QX');
  assert.equal(L.codeIn('https://dropit.example/?pair=k7m2qx&x=1'), 'K7M2QX');
  assert.equal(L.codeIn('%'), '%');
  assert.equal(L.codeIn('  '), '');
});
await test('only web addresses are opened, only https (or this computer) is trusted from the service', () => {
  for (const u of ['javascript:alert(1)', 'file:///etc/passwd', 'raycast://x', 'data:text/html,x', '', 'x']) assert.equal(L.webLink(u), null, u);
  assert.equal(L.webLink('http://a.com/'), 'http://a.com/');
  assert.equal(L.serviceLink('http://a.com/'), null);
  assert.equal(L.serviceLink('http://localhost.evil.com/'), null);
  assert.ok(L.serviceLink('http://127.0.0.1:8799/x'));
  assert.equal(L.entryOf({ seq: 1, kind: 'url', raw: 'javascript:alert(1)' }).kind, 'text');
});
await test('text from another device cannot get out of its code block', () => {
  const evil = 'a\n```\n![x](https://evil.example/p.png)\n`````\nb';
  const lines = L.asCode(evil).split('\n');
  const fence = lines.at(-1);
  assert.ok(/^`+$/.test(fence) && lines[0] === `${fence}text`);
  assert.ok(!lines.slice(1, -1).some((l) => l.trim().startsWith(fence)));
});
await test('a file name from another device stays inside the folder', () => {
  for (const n of ['../../.zshrc', '/etc/passwd', '..', '.ssh', 'a/../b', '\u0000x', '']) {
    const s = L.safeName(n);
    assert.ok(s && !s.includes('/') && !s.startsWith('.') && !s.includes('\u0000'), `${n} → ${s}`);
  }
  const long = L.safeName(`${'图'.repeat(300)}.pdf`);
  assert.ok(long.endsWith('.pdf') && Buffer.byteLength(long) <= 200);
  assert.equal(L.numbered('a.tar.gz', 1), 'a.tar.gz');
  assert.equal(L.numbered('a.pdf', 3), 'a 3.pdf');
});
await test('the list: own items left out, none twice, newest first, a week at most', () => {
  const now = Date.now(), at = now - 1000;
  const list = L.merge([], [{ seq: 1, kind: 'text', raw: 'a', device_id: 'd_x', created_at: at }, { seq: 2, kind: 'text', raw: 'mine', device_id: 'd_me', created_at: at },
    { seq: 3, kind: 'image', device_id: 'd_x', created_at: at, bytes: 9, meta: { filename: 'p.png', mime: 'image/png' } }], 'd_me', now);
  assert.deepEqual(list.map((e) => e.seq), [3, 1]);
  assert.equal(L.merge(list, [{ seq: 3, kind: 'text', raw: 'again', device_id: 'd_x' }], 'd_me', now).length, 2);
  assert.equal(L.merge(list, [], 'd_me', now + 8 * 864e5).length, 0);
});
await test('limits are said with the numbers of the answer', () => {
  assert.equal(L.errorText('PAYLOAD_TOO_LARGE', { limit: 104857600, field: 'size' }, 413), 'Over the 100 MB limit for one item');
  assert.match(L.errorText('RATE_LIMITED', { window: 'day', retry_after: 60 }, 429), /^Today's items are used up\. Back at \d\d:\d\d$/);
  assert.match(L.errorText('RATE_LIMITED', { window: 'day', field: 'downloads', retry_after: 60 }, 429), /downloads/);
  assert.match(L.errorText('GLOBAL_CIRCUIT_OPEN', { scope: 'free' }, 503), /Free is at capacity/);
  assert.match(L.errorText('QUOTA_EXCEEDED', { field: 'bytes', frees_in: 7200 }, 507), /in about 2 hours/);
  assert.equal(L.errorText('SOMETHING_NEW', {}, 418), 'The request failed (HTTP 418)');
  assert.equal(L.nearLine(undefined), null);
  assert.match(L.nearLine({ items_today: 6, items_per_day: 7, retry_after: 60 }), /^1 left today/);
  assert.match(L.nearLine({ items_today: 7, items_per_day: 7, retry_after: 60 }), /today's last/);
  assert.equal(L.upgradeLink({ upgrade_url: 'https://a.example/upgrade?t=1' }), 'https://a.example/upgrade?t=1&src=raycast');
  assert.equal(L.upgradeLink({ upgrade_url: 'javascript:1' }), null);
  assert.equal(L.upgradeLink({ upgrade_url: 'https://a.example/', window: 'hour' }), null);
});
await test('numbers of what was sent', () => {
  assert.equal(L.seqRange([3, 1, undefined, 2]), '#1–#3');
  assert.equal(L.seqRange([4]), '#4');
  assert.equal(L.groupOf('x', 0, 1), null);
  assert.deepEqual(L.groupOf('x', 1, 2), { id: 'x', i: 2, n: 2 });
});
await test('a network sign-in page is not taken for a send', async () => {
  const real = globalThis.fetch;
  globalThis.fetch = async () => new Response('<html>Sign in</html>', { status: 200 });
  try { await assert.rejects(C.send({ token: 't', deviceId: 'd', bases: ['https://a.example'] }, { text: 'x' }), { code: 'OFFLINE' }); } finally { globalThis.fetch = real; }
});

await test('the sum of a file: the same in every client', async () => {
  assert.equal(await C.contentSum(new Blob(['hello'])), 'lZXJ35AHUUjrBoYDZd8zWA');
  assert.equal(await C.contentSum(new Blob([Buffer.alloc(9 << 20, 7)])), 'MZiDk_hMibeifl7105qqkw');
});

const BASE = process.env.DROPIT_BASE;
if (BASE) {
  const post = async (path, body, token) => (await fetch(BASE + path, { method: 'POST', headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) }, body: JSON.stringify(body) })).json();
  const dir = await mkdtemp(join(tmpdir(), 'dropit-raycast-'));
  try {
    const phone = await post('/v1/accounts', { device_name: `raycast test ${randomUUID().slice(0, 6)}` });
    const { code } = await post('/v1/pair', {}, phone.token);
    let s;
    await test('joins with a code, as a device of its own', async () => {
      s = await C.join_(code, 'Raycast · Test', undefined, [BASE]);
      const { targets, names } = await C.devicesOf(s);
      assert.deepEqual(targets.map((d) => d.device_id), [phone.device_id]);
      assert.equal(names[s.deviceId], 'Raycast · Test');
    });
    await test('joining again without the old key takes the same place', async () => {
      const again = await C.join_((await post('/v1/pair', {}, phone.token)).code, 'Raycast · Test', undefined, [BASE]);
      assert.notEqual(again.deviceId, s.deviceId);
      const { devices } = await (await fetch(`${BASE}/v1/devices`, { headers: { authorization: `Bearer ${phone.token}` } })).json();
      assert.deepEqual(devices.filter((d) => d.name === 'Raycast · Test').map((d) => d.device_id), [again.deviceId]);
      s = again;
    });
    await test('a used code says so', () => assert.rejects(C.join_(code, 'x', undefined, [BASE]), { code: 'PAIRING_CODE_INVALID' }));
    await test('words and files go as one drop, in order', async () => {
      await writeFile(join(dir, 'a 图.txt'), 'file body');
      const sent = await C.send(s, { text: 'look', files: [join(dir, 'a 图.txt')], to: [phone.device_id] });
      assert.equal(sent.length, 2);
      const got = await (await fetch(`${BASE}/v1/pull?after=0`, { headers: { authorization: `Bearer ${phone.token}` } })).json();
      const [words, file] = [...got.items].sort((a, b) => a.meta.group.i - b.meta.group.i);
      assert.equal(words.raw, 'look');
      assert.equal(words.source, 'raycast');
      assert.equal(file.meta.filename, 'a 图.txt');
      assert.equal(words.meta.group.id, file.meta.group.id);
      assert.equal(await (await fetch(file.url)).text(), 'file body');
    });
    await test('a file made again under the same name and size is another file', async () => {
      const f = join(dir, 'same.txt');
      await writeFile(f, 'aaaa');
      // An account of its own: a free one takes only so many a day, and the tests below need theirs
      const own = await post('/v1/accounts', { device_name: 'raycast same name' });
      const mine = await C.join_((await post('/v1/pair', {}, own.token)).code, 'x', undefined, [BASE]);
      const [one] = await C.send(mine, { files: [f] });
      await writeFile(f, 'bbbb');
      const [two] = await C.send(mine, { files: [f] });
      assert.ok(two.seq > one.seq && !two.deduped);
    });
    await test('a drop that stopped halfway goes on: only the rest is sent, in the same batch', async () => {
      const two = join(dir, 'late.txt'), mine = C.attempt();
      await assert.rejects(C.send(s, { text: 'half', files: [two], to: [phone.device_id] }, mine));
      await writeFile(two, 'late');
      const sent = await C.send(s, { text: 'half', files: [two], to: [phone.device_id] }, mine);
      assert.equal(sent.length, 2);
      const got = await (await fetch(`${BASE}/v1/pull?after=0`, { headers: { authorization: `Bearer ${phone.token}` } })).json();
      const half = got.items.filter((i) => i.meta?.group?.id === mine.id);
      assert.deepEqual(half.map((i) => i.meta.group.i).sort(), [1, 2]);
    });
    await test('what the phone sent is listed, and saved without writing over anything', async () => {
      await post('/v1/ingest', { kind: 'text', raw: 'from the phone', source: 'test', client_ts: Date.now() }, phone.token);
      const up = await fetch(`${BASE}/v1/ingest/file?name=${encodeURIComponent('../p.txt')}`, { method: 'POST', headers: { authorization: `Bearer ${phone.token}`, 'content-type': 'text/plain' }, body: 'picture' });
      assert.ok(up.ok, `upload: ${up.status}`);
      let kept = null;
      const box = await C.refresh(s, { list: [], cursor: 0 }, 'open', async (b) => { kept = b; });
      assert.deepEqual(kept, box);
      assert.equal(box.list.length, 2, 'its own items are not listed');
      const [file, text] = box.list;
      assert.equal(await C.textOf(s, { ...text, text: undefined }), 'from the phone');
      const one = await C.download(s, file, join(dir, 'out')), two = await C.download(s, file, join(dir, 'out'));
      assert.notEqual(one, two);
      assert.equal(await readFile(two, 'utf8'), 'picture');
      assert.equal((await readdir(join(dir, 'out'))).length, 2);
      const again = await C.refresh(s, box, 'manual', async () => {});
      assert.deepEqual(again, box);
    });
    await test('folders and missing files are said before anything goes', async () => {
      assert.match(await C.fileProblem([dir], 10), /is a folder/);
      assert.match(await C.fileProblem([join(dir, 'nope')], 10), /Can't read/);
      assert.match(await C.fileProblem(Array(11).fill(dir), 10), /Up to 10/);
    });
    await test('leaving gives the slot back, and the key stops working', async () => {
      await C.leave(s);
      await assert.rejects(C.devicesOf(s), (e) => e.signedOut);
    });
  } finally { await rm(dir, { recursive: true, force: true }); }
}

console.log(`\n${failed.length ? '❌' : '✅'}  ${passed} passed, ${failed.length} failed${BASE ? '' : ' (no DROPIT_BASE: the service part was not run)'}`);
process.exit(failed.length ? 1 : 0);
