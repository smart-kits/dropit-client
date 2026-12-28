/**
 * Receiving in `dropit watch`: the line that says what is coming, the pull that tells the service it arrived,
 * files tried again after a failure, and the percent on a terminal. A stand-in fetch, no network.
 *
 *   node test/cli-receive.test.mjs
 */
import { createRequire } from 'node:module';
import fs from 'node:fs';
import { spawn, spawnSync } from 'node:child_process';
import http from 'node:http';
import { tmpdir } from 'node:os';
import path from 'node:path';

const require = createRequire(import.meta.url);
const HOME = fs.mkdtempSync(path.join(tmpdir(), 'dropit-cli-receive-'));
process.env.HOME = HOME;
process.env.USERPROFILE = HOME;
process.env.DROPIT_LANG = 'en';
const C = require('../cli/dropit');
const { DROPIT_MCP: M } = require('../plugin/server.cjs');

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

// ── A pull that fails is made again by itself: the connection that brought the push is still open, so nothing else would (1.4.0 waited for the next push) ──
{
  const waits = [...C.SYNC_RETRY_MS], sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  C.SYNC_RETRY_MS.splice(0, 4, 20, 40, 60, 80);
  const agentsFile = path.join(HOME, '.config', 'dropit', 'agents.json'), offline = path.join(path.dirname(agentsFile), 'agent', 'offline.json');
  await running([text(1, 'late')], good, async (asked, said) => {
    const answer = globalThis.fetch, dir = dirOf(), state = { ...stateOf(), ctx: { agentsFile } };
    let down = 3;
    globalThis.fetch = async (u) => { if (down-- > 0) { asked.push('failed'); throw Object.assign(new TypeError('fetch failed'), { cause: { code: 'UND_ERR_CONNECT_TIMEOUT' } }); } return answer(u); };
    await C.pullInto(dir, state);
    const note = JSON.parse(fs.readFileSync(offline, 'utf8'));
    ok('no network when the push comes: the page of an AI app can say since when', note.me === 'd_me' && note.pid === process.pid && Date.now() - note.since < 5000 && M.offlineHere() === note.since, JSON.stringify(note));
    for (let i = 0; i < 100 && !fs.readdirSync(dir).length; i++) await sleep(20);
    ok('…and it is fetched without another push, once the network is back', fs.readdirSync(dir).join() === '2026-12-16-1.md' && asked.filter((x) => x === 'failed').length === 3, `${fs.readdirSync(dir)} ${asked}`);
    await sleep(200);
    ok('…a long outage is one line, and nothing is left behind', said.filter((l) => /^Pull failed/.test(l)).length === 1 && !fs.existsSync(offline) && M.offlineHere() === null && !state.pullTimer && state.pullFails === 0, said.join('|'));
    const n = asked.length; await sleep(300);
    ok('…then no more pulls', asked.length === n, asked.join());
  });
  await running([], good, async (asked) => {
    globalThis.fetch = async () => { asked.push('busy'); return new Response(JSON.stringify({ error: 'SERVICE_BUSY', retry_after: 1 }), { status: 503, headers: { 'content-type': 'application/json' } }); };
    const state = { ...stateOf(), ctx: { agentsFile } };
    await C.pullInto(dirOf(), state); await sleep(500);
    ok('never sooner than the service asked for', asked.length === 1 && state.pullTimer, asked.join());
    clearTimeout(state.pullTimer); fs.rmSync(offline, { force: true });
  });
  C.SYNC_RETRY_MS.splice(0, 4, ...waits);
  ok('the waits: 2 s, 15 s, a minute, then every five', waits.join() === '2000,15000,60000,300000', waits.join());
}

await running([text(1), file(2)], good, async (asked, said) => {
  const dir = dirOf(), state = stateOf();
  await C.pullInto(dir, state);
  ok('before the files: how many items, how many files, how big', said[0] === '2 items, downloading 1 file (4 B)…', said.join('|'));
  ok('both are written', fs.readdirSync(dir).sort().join() === '2026-12-16-1.md,2026-12-16-2-p2.png', fs.readdirSync(dir).join());
  ok('then one more pull from the new place says they arrived', pulls(asked).length === 2 && /after=2&.*why=ack/.test(pulls(asked)[1]), pulls(asked).join());
  await C.pullInto(dir, state);
  ok('nothing new: one pull, nothing said', pulls(asked).length === 3 && said.length === 3, said.join('|'));
});

// What was written beside a file is kept: in a small file next to it
await running([{ ...file(2), meta: { filename: 'p2.png', note: 'for the *report*' } }], good, async (asked, said) => {
  const dir = dirOf();
  await C.pullInto(dir, stateOf());
  const beside = path.join(dir, '2026-12-16-2.md');
  ok('a note beside a file: written next to it, and said', fs.existsSync(beside) && /dropit_seq: 2\n[\s\S]*\n\*\*for the \\\*report\\\*\*\*\n$/.test(fs.readFileSync(beside, 'utf8')) && said.some((x) => x.includes('for the *report*')),
    fs.existsSync(beside) ? fs.readFileSync(beside, 'utf8') : said.join('|'));
});

// Today's downloads used up: which limit, and when it is back
await running([file(3)], () => new Response(JSON.stringify({ error: 'RATE_LIMITED', window: 'day', field: 'downloads', retry_after: 3600 }), { status: 429 }), async (asked, said) => {
  const dir = dirOf();
  await C.pullInto(dir, stateOf());
  const line = said.find((x) => x.includes('#3')) ?? '';
  ok('downloads used up: the reason and the time, not a number', /Today's downloads are used up — back at \d\d:\d\d/.test(line) && !/429/.test(line), said.join('|'));
  ok('…and in the file in its place, with how to fetch it', /used up/.test(fs.readFileSync(path.join(dir, '2026-12-16-3.md'), 'utf8')) && /--from 3/.test(fs.readFileSync(path.join(dir, '2026-12-16-3.md'), 'utf8')));
});

// `dropit pair` in another terminal while watch is connected: the next heartbeat moves over by itself
await running([text(5)], good, async (asked, said) => {
  const dir = dirOf(), state = { ...stateOf(), token: 'dk_old', socket: { readyState: 1, close() {}, send() {} }, lastBeat: Date.now(), openedAt: Date.now() };
  const sync = () => C.pullInto(dir, state);
  C.heartbeat(state, async () => { await sync(); state.off = 'test'; });
  await new Promise((r) => setTimeout(r, 50));
  ok('joined another account meanwhile: said, and received from it without waiting for the old one', state.token === 'dk_test' && fs.readdirSync(dir).some((f) => f.includes('-5')) && state.socket === null, `${state.token} ${fs.readdirSync(dir)} ${said.join('|')}`);
});

await running([text(1), { ...text(2, 'mine'), device_id: 'd_me' }, { ...file(3), device_id: 'd_me' }, { ...text(4), device_id: 'd_other' }, { ...text(5, 'mine'), device_id: 'd_me' }], good, async (asked, said) => {
  const dir = dirOf(), state = stateOf();
  await C.pullInto(dir, state);
  ok('what this machine sent is not written back, not downloaded, and passed over', fs.readdirSync(dir).sort().join() === '2026-12-16-1.md,2026-12-16-4.md' && !asked.some((p) => p === '/3') && state.cursor === 5 && !said.some((l) => /downloading/.test(l)), JSON.stringify([fs.readdirSync(dir), asked, state.cursor]));
});

{
  const { createHash } = await import('node:crypto');
  const put = (name, bytes) => { const p = path.join(HOME, name); fs.writeFileSync(p, bytes); return p; };
  ok('the sum of a file: one piece, several pieces, exactly two pieces', await C.contentSum(put('h', 'hello')) === 'lZXJ35AHUUjrBoYDZd8zWA' && await C.contentSum(put('n', Buffer.alloc(9 << 20, 7))) === 'MZiDk_hMibeifl7105qqkw'
    && await C.contentSum(put('e', Buffer.alloc(8 << 20, 7))) === (() => { const one = createHash('sha256').update(Buffer.alloc(4 << 20, 7)).digest(); return createHash('sha256').update(Buffer.concat([one, one])).digest().subarray(0, 16).toString('base64url'); })());
  ok('…a file that is not there: none', await C.contentSum(path.join(HOME, 'no-such-file')) === null);
}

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
// Sends that got no answer: counted in the settings file, told once with the next request that carries the key
{
  const real = globalThis.fetch, urls = [], saved = () => JSON.parse(fs.readFileSync(C.CONFIG, 'utf8'));
  fs.mkdirSync(path.dirname(C.CONFIG), { recursive: true });
  fs.writeFileSync(C.CONFIG, JSON.stringify({ token: 'dk_test', device_id: 'd_me', endpoints: ['http://127.0.0.1:1'], cursor: 7 }));
  let down = new TypeError('fetch failed');
  globalThis.fetch = async (url) => { urls.push(String(url)); if (down) throw down; return new Response('{}'); };
  try {
    const cfg = saved();
    await C.api(cfg, 'POST', '/v1/ingest', { raw: 'x' }).catch(() => {});
    down = Object.assign(new Error('late'), { name: 'TimeoutError' });
    await C.api(cfg, 'POST', '/v1/ingest/file?name=a').catch(() => {});
    await C.api(cfg, 'GET', '/v1/me').catch(() => {});
    ok('no answer: sends counted by reason, reads not, the rest of the file as it was', saved().missed === 'network.text.1,timeout.file.1' && saved().cursor === 7 && saved().token === 'dk_test', JSON.stringify(saved()));
    down = null; urls.length = 0;
    await C.api(cfg, 'GET', '/v1/me'); await C.api(cfg, 'GET', '/v1/me');
    ok('told once, in the address of the next request; no request of its own', urls.length === 2 && urls[0].endsWith('/v1/me?missed=network.text.1,timeout.file.1') && urls[1].endsWith('/v1/me') && !('missed' in saved()), JSON.stringify(urls));
    fs.writeFileSync(C.CONFIG, JSON.stringify({ ...saved(), token: 'dk_other', missed: 'network.text.3' }));
    urls.length = 0; await C.api(cfg, 'GET', '/v1/me');
    ok('the file belongs to another sign-in by now: left alone', urls[0].endsWith('/v1/me') && saved().missed === 'network.text.3');
  } finally { globalThis.fetch = real; }
}

// An option nobody knows is a slip, not words for every device; after `--` it is words
{
  fs.writeFileSync(C.CONFIG, JSON.stringify({ token: 'dk_test', device_id: 'd_me', endpoints: ['http://127.0.0.1:1'], cursor: 0 }));
  const cli = (...args) => { const r = spawnSync(process.execPath, [require.resolve('../cli/dropit'), ...args], { env: { ...process.env, HOME, DROPIT_LANG: 'en' }, encoding: 'utf8', timeout: 20_000 }); return { code: r.status, text: r.stdout + r.stderr }; };
  const slip = cli('send', '--too', 'Pixel', 'hi'), words = cli('send', '--', '--too', 'hi'), plain = cli('send', 'fix', 'the', '--verbose', 'flag');
  ok('a mistyped option: named, nothing is sent', slip.code === 1 && /Unknown option: --too/.test(slip.text) && /Nothing was sent/.test(slip.text) && !/Network/.test(slip.text), slip.text);
  ok('after --, and inside a sentence, it is words: they go out (here: no network, said with its cause)', [words, plain].every((r) => r.code === 1 && /Network unavailable/.test(r.text) && !/Unknown option|fetch failed/.test(r.text)), words.text + plain.text);
}

// `dropit logout` in another terminal: a running watch ends within seconds, by itself and without asking the service
{
  const home = fs.mkdtempSync(path.join(tmpdir(), 'dropit-cli-signout-')), config = path.join(home, path.relative(HOME, C.CONFIG)), asked = [];
  const srv = http.createServer((req, res) => {
    asked.push(`${req.method} ${req.url}`);
    const [status, body] = req.url.startsWith('/v1/pull') ? [200, { items: [], has_more: false, next_after: 0 }] : req.method === 'DELETE' ? [200, {}] : [503, { error: 'X' }];
    res.writeHead(status, { 'content-type': 'application/json' }).end(JSON.stringify(body));
  });
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const whole = JSON.stringify({ token: 'dk_test', device_id: 'd_me', endpoints: [`http://127.0.0.1:${srv.address().port}`], cursor: 0 });
  fs.mkdirSync(path.dirname(config), { recursive: true });
  fs.writeFileSync(config, whole);
  const start = (...args) => {
    const p = spawn(process.execPath, [require.resolve('../cli/dropit'), ...args], { env: { ...process.env, HOME: home, USERPROFILE: home, DROPIT_LANG: 'en' } });
    const r = { p, text: '', code: null };
    p.stdout.on('data', (d) => { r.text += d; }); p.stderr.on('data', (d) => { r.text += d; });
    r.done = new Promise((end) => p.on('close', (code) => { r.code = code; end(); }));
    return r;
  };
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  // Turned on from the page of an AI app: the background program itself asks for what came since then
  fs.writeFileSync(config, JSON.stringify({ ...JSON.parse(whole), start_at: 1234567 }));
  const w = start('watch', path.join(home, 'in'));
  for (let k = 0; k < 100 && !asked.some((a) => a.includes('/v1/ws/ticket')); k++) await wait(100);
  await wait(1500);
  ok('turned on without the network: only what was sent since that moment is asked for', asked.find((a) => a.includes('/v1/pull'))?.includes('since=1234567'), asked.join());
  fs.writeFileSync(config, whole.slice(0, 20)); await wait(100); fs.writeFileSync(config, whole);
  await wait(2500);
  ok('a settings file caught half written is not a sign-out', w.code === null, w.text);
  const out1 = start('logout', '--yes');
  await out1.done;
  const from = Date.now(), before = asked.filter((a) => a.includes('/v1/pull')).length;
  await Promise.race([w.done, wait(8000)]);
  ok('signed out in another terminal: watch ends in under 4 s, says why, exit code 0', out1.code === 0 && w.code === 0 && Date.now() - from < 4000 && /signed out/.test(w.text) && !/Not paired/.test(w.text), `${out1.code} ${out1.text} | ${w.code} ${Date.now() - from} ${w.text}`);
  ok('…no pull was made to find out', asked.filter((a) => a.includes('/v1/pull')).length === before, asked.join());
  w.p.kill(); srv.close();
  fs.rmSync(home, { recursive: true, force: true });
}

out(`\n${fail === 0 ? '✅' : '🛑'}  ${pass} passed, ${fail} failed\n`);
process.exit(fail ? 1 : 0);
