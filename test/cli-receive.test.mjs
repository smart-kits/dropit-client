/**
 * Receiving in `dropit watch`: the line that says what is coming, the pull that tells the service it arrived,
 * files tried again after a failure, and the percent on a terminal. A stand-in fetch, no network.
 *
 *   node test/cli-receive.test.mjs
 */
import { createRequire } from 'node:module';
import fs from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';

const require = createRequire(import.meta.url);
const HOME = fs.mkdtempSync(path.join(tmpdir(), 'dropit-cli-receive-'));
process.env.HOME = HOME;
process.env.USERPROFILE = HOME;
process.env.DROPIT_LANG = 'en';
const C = require('../cli/dropit');

let pass = 0, fail = 0;
const out = process.stdout.write.bind(process.stdout);
const ok = (name, cond, detail = '') => { cond ? pass++ : fail++; out(`${cond ? '  ok  ' : 'FAIL  '}${name}${cond ? '' : ' → ' + detail}\n`); };

fs.mkdirSync(path.dirname(C.CONFIG), { recursive: true });
fs.writeFileSync(C.CONFIG, JSON.stringify({ token: 'dk_test', device_id: 'd_me', endpoints: ['https://dropit.test'], cursor: 0 }));
const AT = Date.parse('2026-12-16T08:00:00Z');
const text = (seq, raw = 'hi') => ({ seq, kind: 'text', source: 'web', raw, created_at: AT, bytes: raw.length, meta: null });
const file = (seq, bytes = 4) => ({ seq, kind: 'image', source: 'web', raw: '', url: `https://files.test/${seq}`, created_at: AT, bytes, meta: { filename: `p${seq}.png` } });
const stateOf = () => ({ token: 'dk_test', cursor: 0, since: 0, syncing: false, again: false, noHandlers: true, recent: 0, batches: new Map(), failed: new Map(), fileTimer: null });
const dirOf = () => fs.mkdtempSync(path.join(HOME, 'in-'));

/** A service holding `items`; `files[seq]` answers a download. Returns what was asked and printed. */
async function running(items, files, fn) {
  const asked = [], said = [];
  const real = [globalThis.fetch, console.log, console.error];
  globalThis.fetch = async (url) => {
    const u = new URL(String(url));
    asked.push(u.pathname + u.search);
    if (u.host === 'files.test') return files(Number(u.pathname.slice(1)));
    const after = Number(u.searchParams.get('after')), limit = Number(u.searchParams.get('limit'));
    const page = items.filter((x) => x.seq > after).slice(0, limit);
    return new Response(JSON.stringify({ items: page, has_more: false, next_after: page.at(-1)?.seq ?? after }), { headers: { 'content-type': 'application/json' } });
  };
  console.log = console.error = (...a) => said.push(a.join(' '));
  try { await fn(asked, said); } finally { [globalThis.fetch, console.log, console.error] = real; }
}
const pulls = (asked) => asked.filter((p) => p.startsWith('/v1/pull'));
const good = () => new Response(new Uint8Array(4));

await running([text(1), file(2)], good, async (asked, said) => {
  const dir = dirOf(), state = stateOf();
  await C.pullInto(dir, state);
  ok('before the files: how many items, how many files, how big', said[0] === '2 items, downloading 1 file (4 B)…', said.join('|'));
  ok('both are written', fs.readdirSync(dir).sort().join() === '2026-12-16-1.md,2026-12-16-2-p2.png', fs.readdirSync(dir).join());
  ok('then one more pull from the new place says they arrived', pulls(asked).length === 2 && /after=2&.*why=ack/.test(pulls(asked)[1]), pulls(asked).join());
  await C.pullInto(dir, state);
  ok('nothing new: one pull, nothing said', pulls(asked).length === 3 && said.length === 3, said.join('|'));
});

await running([text(1)], good, async (asked, said) => {
  const inner = globalThis.fetch;
  globalThis.fetch = async (url) => { if (/why=ack/.test(String(url))) { asked.push('ack'); throw new Error('offline'); } return inner(url); };
  const state = stateOf();
  await C.pullInto(dirOf(), state);
  ok('words alone are not announced', !said.some((l) => /downloading/.test(l)), said.join('|'));
  ok('the confirming pull fails: nothing is reported, the place is kept', asked.includes('ack') && !said.some((l) => /failed/i.test(l)) && state.cursor === 1, said.join('|'));
});

{
  let up = false;
  await running([file(5)], () => (up ? good() : new Response('', { status: 500 })), async (asked, said) => {
    const dir = dirOf(), state = stateOf();
    await C.pullInto(dir, state);
    const f = state.failed.get(5);
    ok('a failed file is planned to be tried again in 30 s, and nothing is confirmed yet', f?.tries === 1 && f.next - Date.now() > 25_000 && !asked.some((p) => /why=ack/.test(p)) && said.some((l) => /again in 30 s/.test(l)), JSON.stringify([f, said]));
    const n = said.length;
    await C.pullInto(dir, state);
    ok('another pull meanwhile does not say it again', said.length === n, said.slice(n).join('|'));
    f.next = Date.now();
    up = true;
    await C.retryFiles(dir, state);
    ok('tried again with a fresh address: the file is there, its note is gone', asked.some((p) => /after=4&limit=1&why=retry/.test(p)) && fs.readdirSync(dir).join() === '2026-12-16-5-p5.png' && state.failed.size === 0, fs.readdirSync(dir).join());
    ok('…and now the service hears how far this machine got', /after=5/.test(pulls(asked).at(-1)), pulls(asked).at(-1));
    clearTimeout(state.fileTimer);
  });
}

for (const status of [404, 410, 429]) {
  await running([file(6)], () => new Response('', { status }), async (asked) => {
    const state = stateOf();
    await C.pullInto(dirOf(), state);
    ok(`HTTP ${status}: not tried again by itself, and the arrival is confirmed`, state.failed.size === 0 && asked.some((p) => /why=ack/.test(p)), JSON.stringify([...state.failed]));
  });
}

await running([file(7)], () => new Response('', { status: 500 }), async () => {
  const dir = dirOf(), state = stateOf();
  await C.pullInto(dir, state);
  let tries = 1;
  while (state.failed.size && tries < 9) { for (const f of state.failed.values()) f.next = Date.now(); await C.retryFiles(dir, state); tries++; }
  ok(`${C.FILE_RETRY_MS.length} tries after the first, then only by hand`, tries === C.FILE_RETRY_MS.length + 1, String(tries));
  clearTimeout(state.fileTimer);
});

{
  const big = 3 * 1024 * 1024;
  const slow = () => new Response(new ReadableStream({ async start(c) { for (let i = 0; i < 3; i++) { c.enqueue(new Uint8Array(1024 * 1024)); await new Promise((r) => setTimeout(r, 250)); } c.close(); } }));
  const was = [process.stdout.isTTY, process.stdout.write];
  const shown = async (tty) => {
    const drawn = [];
    await running([file(8, big)], slow, async () => {
      process.stdout.isTTY = tty;
      process.stdout.write = (s) => { drawn.push(String(s)); return true; };
      try { await C.pullInto(dirOf(), stateOf()); } finally { [process.stdout.isTTY, process.stdout.write] = was; }
    });
    return drawn;
  };
  const d = await shown(true);
  ok('on a terminal a big file shows its percent, and the line is cleared at the end', d.some((s) => /p8\.png \d+%/.test(s)) && d.at(-1) === '\x1b[2K\r', JSON.stringify(d));
  ok('not on a terminal: nothing is drawn', (await shown(false)).length === 0);
}

ok('a long name keeps its extension', C.cut('a'.repeat(60) + '.png', 20).endsWith('.png') && C.cut('a'.repeat(60) + '.png', 20).length <= 20, C.cut('a'.repeat(60) + '.png', 20));
ok('the help sends problems to the feedback page, with the version', ['en', 'zh'].every((l) => C.T[l].usage.includes(`https://dropit.smart-kits.xyz/feedback?client=cli&v=${C.VERSION}`)));

fs.rmSync(HOME, { recursive: true, force: true });
out(`\n${fail === 0 ? '✅' : '🛑'}  ${pass} passed, ${fail} failed\n`);
process.exit(fail ? 1 : 0);
