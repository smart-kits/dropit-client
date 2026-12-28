import { api, store, sendText, sendFile, newOnce, warm, me, authLost, forgetToken, serviceBase, tooLarge, readPlans, upgradeOffered, PRIVACY_URL, INSTALL_URL, photoMode, readyToSend, savedNotes, holdSeconds, HOLD_CHOICES } from './api.js';
import { applies } from './photo.js';
import { deviceKey } from './device.js';
import { withPow } from './pow.js';
import { t, lang } from './i18n.js';
import { deviceFullHelp, paymentsOff, pageMeta, intentOf, NOTE_MAX, groupsFor, leftOver, resumeGroups, pool, fileSize, fileNameOf, seqRange, FILES_MAX, safeLink, openableLink, upgradeLink, nearLine, goneWall, squash, clip } from './payload.js';
import { icon } from './icons.js';
import { recentList, pruneRecent, RECENT_KEY } from './recent.js';
import { refreshReceived, groupReceived, receivedList, pruneReceived, fileLinkFrom, ownIds, rememberOwn, RECEIVED_KEY, CURSOR_KEY, RECV_AT_KEY, OWN_IDS_KEY } from './receive.js';
import { readPage, readSelection } from './page.js';
import { scopeFromProbe, canAddDevices, canTurnOnReceiving, canReceive, receiveJoinBody, slotPlan, pairLink, codeIn, newcomer, pairTick, clock, ago, POLL_EVERY } from './pairing.js';
import { QR } from './qr.js';
import { DEFAULT_KEY, usable, candidates, reconcile, toValue, shortTarget, destLine, namesLine, sameSet, deviceIcon, activity, canChoose, withDeviceCount, accountTag, deviceSuffix } from './targets.js';

const $ = (id) => document.getElementById(id);
// Opened as a small window (setup from a right-click, or picking files where the popup can't stay open)
const inWindow = new URLSearchParams(location.search).has('window');
document.body.classList.toggle('window', inWindow);

document.documentElement.lang = lang === 'zh' ? 'zh-CN' : 'en';
for (const el of document.querySelectorAll('[data-i18n]')) el.textContent = t.html[el.dataset.i18n];
for (const el of document.querySelectorAll('[data-i18n-label]')) el.setAttribute('aria-label', el.title = t.html[el.dataset.i18nLabel]);
$('code').placeholder = t.html.codeExample;      // an example of what a code looks like; the label is for screen readers
$('code').setAttribute('aria-label', t.html.codePlaceholder);
for (const el of document.querySelectorAll('[data-icon]')) el.prepend(icon(el.dataset.icon));
// What joining sends, said before either button is pressed; the buttons read "Agree and …"
$('consent').append(`${t.consent} `, Object.assign(document.createElement('a'),
  { href: PRIVACY_URL, target: '_blank', rel: 'noopener', textContent: t.privacyLink }));
$('compose').placeholder = t.html.placeholder;
$('pair-close').setAttribute('aria-label', t.html.closePair);
Object.assign($('privacy'), { href: PRIVACY_URL, textContent: t.privacyLink });

// The feedback page: it is told this is the extension and which version — never anything from this account
const version = chrome.runtime.getManifest().version;
$('issue').href = `https://dropit.smart-kits.xyz/feedback?client=ext&v=${encodeURIComponent(version)}&lang=${document.documentElement.lang.startsWith('zh') ? 'zh' : 'en'}`;

// status: File → 'busy' | 'done' while a batch is going out
// pick: where the next send goes when chosen in the panel — undefined = the default, null = every device, else ids
const state = { text: '', files: [], fromSelection: false, page: {}, tab: null, busy: false, status: new Map(), pick: undefined, resume: null, once: new Map() };
const AT_ONCE = 3;                               // files on their way at the same time, as in the other clients
/** The number of the send of this thing (a file as itself, words as they are): tried again, it keeps the one it had */
const onceFor = (key) => state.once.get(key) ?? state.once.set(key, newOnce()).get(key);

// ── First run ───────────────────────────────────────────────────────────

function setupFailed(message, err) {
  const box = $('setup-returned');
  box.hidden = !message;
  box.querySelector('span').textContent = message ?? '';
  helpDeviceFull(message && err?.code === 'DEVICE_LIMIT_REACHED' ? err : null);
}

/** Joining refused because every slot is taken: say how to free one, and (free accounts, payments open) offer Paid with a link */
function helpDeviceFull(err) {
  const box = $('setup-help'), up = $('setup-up');
  box.hidden = !err;
  up.hidden = true;
  if (!err) return;
  const show = (paidDevices, offered = true) => {
    if ($('setup-help').hidden) return;               // cleared meanwhile
    const h = deviceFullHelp(offered ? err.data : { ...err.data, upgrade_url: undefined }, paidDevices, t);
    box.querySelector('span').textContent = h.text;
    up.hidden = !h.url;
    if (h.url) {
      up.textContent = h.link;
      up.onclick = (ev) => { ev.preventDefault(); chrome.tabs.create({ url: h.url }); };
    }
  };
  show(null);
  // The paid plan's device count is public; a failed read leaves the sentence without a number
  // Paying not on offer (the plans say so): only how to free a slot, no way to Paid
  if (upgradeLink(err.data)) readPlans().then((p) => show(p?.limits?.paid?.devices, !paymentsOff(p))).catch(() => {});
}

/**
 * Creating the account and joining with a code both give a full key (send, receive, add devices); the key stays in this
 * browser's own storage. A browser that joined earlier with the send-only key keeps it until receiving is turned on.
 * What the key may do is kept, so the popup knows without asking.
 */
async function adopt(res, scope, { receiving = false } = {}) {
  await store.set({ token: res.token, device_id: res.device_id, scope });
  await chrome.storage.local.remove('previous_token');
  await pairForget();
  await render();                // it ends by saying what Enter will send; the note goes after that
  // Turning receiving on joins this same browser again: the one thing to say is that it worked
  if (receiving) return say(`✓ ${t.rcvOn}`, true);
  // Joined in place of this browser's earlier join (reinstalled, signed out): say so, it was one step
  if (res.replaced && res.replaced.how !== 'issuer') say(t.replacedOld(res.replaced.name), true);
}

/** What lets the service tell this browser joining again from a new one (device.js) */
async function sameBrowser() {
  const { previous_token } = await store.get();
  return { device_key: await deviceKey('extension'), ...(previous_token ? { previous_token } : {}) };
}

const guardSetup = (fn) => async () => {
  setupFailed(null);
  try { await fn(); } catch (err) { setupFailed(err.message, err); }
};

// A new account has only this browser in it, and items sent here need somewhere to arrive:
// adding another device is the one next step, so its code is already showing
$('create').onclick = guardSetup(async () => {
  const button = $('create'), label = button.textContent;
  // On a busy network the service asks for a little work first: show that something is happening
  const preparing = () => { button.disabled = true; button.textContent = t.preparing; };
  try {
    const body = { device_name: t.deviceName(navigator.platform), ...await sameBrowser() };
    await adopt(await withPow((b) => api('POST', '/v1/accounts', b, { auth: false }), body, { onSolving: preparing }), 'full');
  } finally {
    button.disabled = false;
    button.textContent = label;
  }
  await showPairCode(null, true).catch((err) => pairFailed(err.message));
});
$('code').onkeydown = (ev) => { if (ev.key === 'Enter' && !ev.isComposing) $('claim').click(); };
$('code').oninput = () => setupFailed(null);
$('claim').onclick = guardSetup(async () => {
  const code = $('code').value = codeIn($('code').value);
  if (!code) return $('code').focus();
  await adopt(await api('POST', '/v1/pair/claim',
    { code, device_name: t.deviceName(navigator.platform), scope: 'full', ...await sameBrowser() }, { auth: false }), 'full');
});

// Signing out removes this browser from the account first, so it stops using a device slot. Offline or
// already removed: forget it here anyway — the kept key lets the next join take its place.
// Signing out asks first, on its own screen: it says what goes with it (the lists, the default, text not yet sent)
function signoutOpen() {
  closeMenuIfOpen();
  $('top').hidden = $('main').hidden = true;
  $('signout').hidden = false;
  $('so-cancel').focus();
}
function signoutClose(focusMenu = true) {
  $('signout').hidden = true;
  $('top').hidden = $('main').hidden = false;
  if (focusMenu) $('menu-btn').focus();
}
$('unpair').onclick = signoutOpen;
$('so-back').onclick = $('so-cancel').onclick = () => signoutClose();
document.addEventListener('keydown', (ev) => { if (ev.key === 'Escape' && !$('signout').hidden) { ev.preventDefault(); signoutClose(); } });
$('so-go').onclick = async () => {
  signoutClose(false);
  state.text = compose.value = '';                // text that was not sent is not kept: it goes with the sign-out
  state.fromSelection = false;
  grow();
  const { token, device_id } = await store.get();
  try {
    await api('DELETE', `/v1/devices/${encodeURIComponent(device_id)}`);
    await chrome.storage.local.remove(['token', 'device_id', 'me', 'scope', 'previous_token', RECENT_KEY, RECEIVED_KEY, CURSOR_KEY, RECV_AT_KEY, OWN_IDS_KEY, DEFAULT_KEY]);
    await chrome.storage.session?.remove('devices_cache').catch(() => {});
  } catch {
    await forgetToken(token);
  }
  await pairForget();
  render();
};

// ── Sending ─────────────────────────────────────────────────────────────

const compose = $('compose');

function returned(message, err = null) {
  const box = $('failed');
  box.hidden = !message;
  if (!message) return;
  // The card says what is coming back: the text, else the file names, else the page
  const text = squash(state.text), files = state.files;
  const title = text ? clip(text, 120)
    : files.length === 1 ? files[0].name
    : files.length ? t.failedFiles(files.length)
    : state.page.title || state.page.url || '';
  const kind = text ? intentOf(state).kind === 'url' ? 'link' : 'text'
    : files.length ? (files.every((f) => f.type.startsWith('image/')) ? 'image' : 'file') : 'link';
  $('failed-tile').replaceChildren(icon(kind));
  $('failed-title').textContent = title;
  $('failed-meta').textContent = clockNow();
  $('failed-why').textContent = message;
  $('retry').textContent = t.retry;
  $('retry').hidden = !err || err.code === 'PAYLOAD_TOO_LARGE';        // too long or too large: sending the same again changes nothing
  $('retry').setAttribute('aria-label', t.retryLabel(title));
  $('retry').hidden = err?.final === true;               // too many files, or one too large: the same again can't go; take some out and send
  // "Send to all this time" only where the cause is the chosen devices being gone from the account
  $('send-all').hidden = err?.code !== 'TARGET_UNAVAILABLE';
  $('send-all').textContent = t.sendAllOnce;
  // A limit the paid plan lifts: the service gives a link (to free accounts only) and says which limit it was
  const up = $('returned-up');
  const url = upgradeLink(err?.data);
  up.hidden = true;
  if (url) {
    up.textContent = t.upgradeFor(err.data.why);
    up.onclick = (ev) => { ev.preventDefault(); chrome.tabs.create({ url }); };
    // Shown once the plans say paying is on offer (read now, only because a limit card is up)
    upgradeOffered().then((open) => { if (open && up.onclick) up.hidden = false; });
  }
}
$('retry').onclick = () => $('send-form').requestSubmit();
$('send-all').onclick = () => { state.pick = null; $('send-form').requestSubmit(); };      // null = every device, for this one send

/** The line under the box: what Enter will send, how sending is going, or what was just sent */
function say(text, done = false) {
  $('will').textContent = text;
  $('will').classList.toggle('done', done);
}

/** Say what Enter will send; there is never a choice to make */
function explain() {
  if (went) { went = null; if (!state.busy) sendFace(''); }              // the next thing: what was said about the last one goes
  drawTargets();
  const intent = intentOf(state);
  const host = (() => { try { return new URL(state.page.url).hostname; } catch { return ''; } })();
  say(intent.type === 'batch' ? t.willBatch(state.files.length, !!intent.text)
    : intent.type === 'text' ? (intent.from ? t.willTextFrom(host) : t.willText)
    : intent.type === 'local' ? t.willLocal
    : intent.type === 'pdf' ? t.willPdf(fileNameOf(state.page.url) ?? host)
    : state.page.url ? t.willPage(state.page.title || host || state.page.url) : '');
  drawNote();
}

/** A note goes beside what is not the person's own typing: this page, its PDF, a selection */
const takesNote = (intent) => (intent.type === 'page' && !!state.page.url) || intent.type === 'pdf' || (intent.type === 'text' && !!intent.from);
const noteNow = (intent) => (takesNote(intent) && !$('note').hidden && $('note').value.trim()) || null;
function drawNote(open = !$('note').hidden) {
  const may = takesNote(intentOf(state));
  $('note').hidden = !(may && open);
  $('note-open').hidden = !may || open;
  $('note-open').setAttribute('aria-expanded', String(open));
}
$('note-open').onclick = () => { drawNote(true); $('note').focus(); };
$('note').placeholder = t.noteHint;
$('note').setAttribute('aria-label', t.noteHint);
$('note').oninput = () => returned(null);
$('note').onkeydown = (ev) => {
  if (ev.key === 'Enter' && !ev.shiftKey && !ev.isComposing && ev.keyCode !== 229) { ev.preventDefault(); $('send-form').requestSubmit(); }
  if (ev.key === 'Escape') { ev.preventDefault(); $('note').value = ''; drawNote(false); compose.focus(); }
};

function grow() {
  compose.style.height = 'auto';
  compose.style.height = `${compose.scrollHeight + 3}px`;
}

compose.oninput = () => {
  state.text = compose.value;
  if (!compose.value.trim()) state.fromSelection = false;   // cleared: whatever comes next isn't the selection
  returned(null);
  grow();
  explain();
};
compose.onkeydown = (ev) => {
  // Enter sends, Shift+Enter breaks the line, an Enter that commits an IME composition does neither
  if (ev.key === 'Enter' && !ev.shiftKey && !ev.isComposing && ev.keyCode !== 229) {
    ev.preventDefault();
    $('send-form').requestSubmit();
  }
};

// A pasted screenshot or file joins the send; pasting needs no clipboard permission
compose.addEventListener('paste', (ev) => {
  const files = [...(ev.clipboardData?.files ?? [])];
  if (!files.length) return;
  ev.preventDefault();          // copying a file also puts its name on the clipboard as text
  attach(files);
});
for (const target of [document.body]) {
  target.addEventListener('dragover', (ev) => { if (ev.dataTransfer?.types.includes('Files')) ev.preventDefault(); });
  target.addEventListener('drop', (ev) => {
    if (!ev.dataTransfer?.files.length) return;
    ev.preventDefault();
    attach([...ev.dataTransfer.files]);
  });
}
$('choose').onclick = () => $('files').click();
$('files').onchange = () => {
  attach([...$('files').files]);
  $('files').value = '';
};

function attach(files) {
  state.files.push(...files);
  returned(null);
  drawFiles();
  explain();
  compose.focus();
}

function drawFiles() {
  const list = $('attached');
  list.hidden = !state.files.length;
  list.replaceChildren(...state.files.map((f, k) => {
    const li = document.createElement('li');
    const status = state.status.get(f) ?? '';
    li.dataset.state = status;
    const mark = Object.assign(document.createElement('span'), { className: 'st', textContent: status === 'done' ? '✓' : status === 'busy' ? '↑' : '' });
    const name = Object.assign(document.createElement('span'), { className: 'fn', textContent: f.name, title: f.name });
    const size = Object.assign(document.createElement('span'), { className: 'sz', textContent: fileSize(f.size) });
    const x = Object.assign(document.createElement('button'), { type: 'button', className: 'x', textContent: '×', hidden: state.busy });
    x.setAttribute('aria-label', t.removeFile(f.name));
    x.onclick = () => { state.files.splice(k, 1); drawFiles(); explain(); compose.focus(); };
    li.append(mark, name, size, x);
    return li;
  }));
  photoNote();
}

// Big photos are made smaller before they go, unless this browser was told to send them as they are (api.js photoMode). Said, with the
// way to change it, only while there is such a photo to send
async function photoNote() {
  const note = $('photo-note');
  const none = () => !state.files.some((f) => applies(f.type, f.name, f.size));
  if (none()) { note.hidden = true; return; }
  const originals = await photoMode() === 'original';
  if (none()) return;                        // sent or taken out meanwhile
  note.querySelector('span').textContent = originals ? t.photoOriginal : t.photoShrink;
  const change = note.querySelector('button');
  change.textContent = originals ? t.photoToShrink : t.photoToOriginal;
  change.onclick = async () => { await photoMode(originals ? 'shrink' : 'original'); photoNote(); };
  change.hidden = state.busy;
  note.hidden = false;
}

// Pasted screenshots are all called image.png: let the service name them by time instead
const nameOf = (f) => (/^image\.(png|jpe?g|gif|webp)$/i.test(f.name) ? undefined : f.name);
const clockNow = () => new Date().toLocaleTimeString(lang === 'zh' ? 'zh-CN' : 'en-GB', { hour: '2-digit', minute: '2-digit', hour12: false });

// The popup stays open after sending: it says how it went in place and clears what went out,
// so the next thing can be sent straight away (the toolbar badge shows ✓ too)
$('send-form').onsubmit = async (ev) => {
  ev.preventDefault();
  if (state.busy) return;
  const intent = intentOf(state);
  if (intent.type === 'local' || (intent.type === 'page' && !state.page.url)) return compose.focus();
  const note = noteNow(intent);
  if (note && new TextEncoder().encode(note).length > NOTE_MAX) return returned(t.noteTooLong(Math.floor(NOTE_MAX / 3)));
  busy(true);
  returned(null);
  noteTarget('');
  say(t.sendingNow);
  const to = currentTo();
  try {
    const out = await send(intent, to, note);
    if (out.pending) {                     // asking for a site in the small window, which sends from there
      busy(false);
      return say(t.grantOpened(out.host));
    }
    const { seqs, deduped } = out;
    const near = nearLine(out.near, t);
    chrome.runtime.sendMessage({ type: 'flash', ok: true, title: deduped ? t.alreadySent(seqs[0]) : t.sent(seqs.at(-1)) }).catch(() => {});
    Object.assign(state, { text: '', files: [], fromSelection: false });
    chrome.storage.session?.remove('draft').catch(() => {});
    if (note) savedNotes(note).catch(() => {});
    $('note').value = '';
    drawNote(false);
    state.once.clear();
    state.status.clear();
    compose.value = '';
    busy(false);
    drawFiles();
    grow();
    state.pick = undefined;               // a choice made in the panel is for one send
    // Something that had gone before may have gone elsewhere then: nothing is said about where
    went = !deduped && to !== undefined && mayChoose() ? { to, fresh: true } : null;
    drawTargets();
    drawRecent();
    sendFace('sent', deduped ? t.alreadySent(seqs[0]) : t.sent(seqs.at(-1)));
    say((deduped ? `✓ ${t.alreadySent(seqs[0])}`
      : went ? t.sentTo(namesLine(to, targets.names, t), clockNow())
      : t.sentLine(seqRange(seqs), clockNow())) + (near ? `\n${near}` : ''), true);
    compose.focus();
  } catch (err) {
    busy(false);
    if (authLost(err)) return render(err.message);
    // The popup closes as soon as something else is clicked: what did not go is there when it is opened again (this browser session only)
    if (compose.value.trim()) chrome.storage.session?.set({ draft: compose.value }).catch(() => {});
    if (err.code === 'TARGET_UNAVAILABLE') {         // those devices are gone: the choice and the default are void
      state.pick = undefined;
      targets.def = usable((await store.get())[DEFAULT_KEY]);       // already put back to every device if it was the default
      refreshTargets();
    }
    drawFiles();
    explain();
    returned(err.done ? t.partlySent(err.done, err.total, err.message) : err.message, err);
  }
};

async function send(intent, to, note) {
  if (intent.type === 'page') {
    const res = await sendText({ kind: 'url', raw: state.page.url, meta: pageMeta(state.page), to, once: onceFor(`${state.page.url}\n${note ?? ''}`), taken: true, note });
    return { seqs: [res.seq], deduped: res.deduped, near: res.near };
  }
  if (intent.type === 'pdf') return sendPdf(state.page.url, to, note);
  if (intent.type === 'text') {
    const raw = intent.kind === 'url' ? state.text.trim() : state.text;
    const res = await sendText({ kind: intent.kind, raw, meta: intent.from ? { from: intent.from } : null, to, once: onceFor(`${state.text}\n${note ?? ''}`), taken: !!intent.from, note });
    return { seqs: [res.seq], deduped: res.deduped, near: res.near };
  }
  // Text and files as one batch, a few at a time, with progress. Check everything before sending anything.
  const limit = (await me().catch(() => null))?.item_bytes_limit;
  let big = null;
  // A photo over the limit may fit once it is made smaller: so that is done before saying no (and is not done again when it goes)
  for (const f of state.files) if (limit && f.size > limit && (await readyToSend(f, f.name)).size > limit) { big = f; break; }
  if (big) {
    const err = await tooLarge(limit, big.size);        // a free account that Paid would suit gets the way to upgrade with it
    err.message = `${big.name}: ${err.message}`; err.final = true;
    throw err;
  }
  const items = [...(intent.text ? [{ text: intent.text }] : []), ...state.files.map((file) => ({ file }))];
  if (state.files.length > FILES_MAX) throw Object.assign(new Error(t.batchTooLarge(FILES_MAX)), { final: true });
  // Sent again after a failure part way, what is left stays in the batch it was in (the same id, the place each had)
  const keys = items.map((it) => it.file ?? it.text);
  const groups = resumeGroups(state.resume, keys) ?? groupsFor(items.length);
  state.resume = null;
  let went = 0;
  say(t.sendingOf(1, items.length));
  const results = await pool(items.map((it, k) => async () => {
    const once = onceFor(keys[k]);
    let res;
    if (it.text) {
      const kind = intentOf({ text: it.text }).kind;
      res = await sendText({ kind, raw: kind === 'url' ? it.text.trim() : it.text,
        meta: { ...(intent.from ? { from: intent.from } : {}), ...(groups[k] ? { group: groups[k] } : {}) }, to, once, taken: !!intent.from });
    } else {
      state.status.set(it.file, 'busy');
      drawFiles();
      res = await sendFile(it.file, { name: nameOf(it.file), mime: it.file.type, group: groups[k], to, once });
      state.status.set(it.file, 'done');
      drawFiles();
    }
    went++;
    say(t.sendingOf(Math.min(went + 1, items.length), items.length));
    return res;
  }), AT_ONCE);
  const rest = results.flatMap((r, k) => (r && 'value' in r ? [] : [k]));
  if (rest.length) {
    // What went through stays sent: take it out, so trying again doesn't send it twice
    if (intent.text && !rest.includes(0)) { state.text = compose.value = ''; state.fromSelection = false; }
    state.files = state.files.filter((f) => state.status.get(f) !== 'done');
    state.status.clear();
    state.resume = leftOver(groups, keys, rest);
    throw Object.assign(results.find((r) => r?.error).error, { done: went, total: items.length });
  }
  const nears = results.map((r) => r.value.near).filter(Boolean).sort((a, b) => a.items_today - b.items_today);      // they come back in any order
  return { seqs: results.map((r) => r.value.seq), near: nears.at(-1) };
}

/**
 * The PDF this tab shows, as a file. Opening the popup lent this tab's site to the extension, which is
 * usually enough; a site that still refuses gets the one-site question in the small window.
 */
async function sendPdf(url, to, note) {
  const limit = (await me().catch(() => null))?.item_bytes_limit;
  let res;
  try {
    res = await fetch(url, { credentials: 'include' });
  } catch {
    const job = { url, from: null, tabId: state.tab?.id, note };
    await chrome.windows.create({ url: `grant.html?job=${encodeURIComponent(JSON.stringify(job))}`, type: 'popup', width: 420, height: 260, focused: true });
    return { pending: true, host: new URL(url).host };
  }
  if (!res.ok) throw new Error(t.httpFailed(res.status));
  if (limit && Number(res.headers.get('content-length') || 0) > limit) { res.body?.cancel(); throw await tooLarge(limit, Number(res.headers.get('content-length'))); }
  const blob = await res.blob();
  if (limit && blob.size > limit) throw await tooLarge(limit, blob.size);
  const out = await sendFile(blob, { name: fileNameOf(url, res.headers.get('content-disposition')), mime: blob.type || 'application/pdf', to, taken: true, note });
  return { seqs: [out.seq], deduped: out.deduped, near: out.near };
}

/**
 * The top of the Send block: '' (plane + Send) · 'sending' (a ring and "Sending…") · 'sent' (✓ Sent #N, green; `label` is the words)
 * Sending and sent are the same block coming back to '' by itself.
 */
let sentTimer = 0;
function sendFace(face, label = '') {
  const btn = $('send');
  clearTimeout(sentTimer);
  btn.classList.toggle('col', face !== '');
  $('split').classList.toggle('sent', face === 'sent');
  const lead = face === 'sending' ? Object.assign(document.createElement('span'), { className: 'spin' }) : icon(face === 'sent' ? 'check' : 'plane');
  $('send-lead').replaceChildren(lead);
  $('stamp-word').textContent = face === 'sending' ? t.sendingNow : face === 'sent' ? label : t.html.stamp;
  if (face === 'sent') sentTimer = setTimeout(() => { if (went) went.fresh = false; sendFace(''); drawTargets(); }, 1500);
}

/** Sending: the stamp is pressed, the envelope's stripes run, nothing can be changed until it's done */
function busy(on) {
  state.busy = on;
  $('send').setAttribute('aria-busy', String(on));
  $('send').disabled = on;
  sendFace(on ? 'sending' : '');
  $('send-form').classList.toggle('sending', on);
  compose.readOnly = on;
  $('choose').disabled = on;
  $('targets-btn').disabled = on;
  if (on) panelClose();
}

// ── What was sent lately ─────────────────────────────────────────────────

/** "14:15" today, "10-19 14:15" before */
function when(at) {
  const d = new Date(at), loc = lang === 'zh' ? 'zh-CN' : 'en-GB';
  const time = d.toLocaleTimeString(loc, { hour: '2-digit', minute: '2-digit', hour12: false });
  return d.toDateString() === new Date().toDateString() ? time : `${d.toLocaleDateString(loc, { month: '2-digit', day: '2-digit' })} ${time}`;
}

async function copyOut(btn, text) {
  try {
    await navigator.clipboard.writeText(text);
  } catch { return; }
  btn.replaceChildren(icon('check'));
  btn.title = t.copied;
  setTimeout(() => { btn.replaceChildren(icon('copy')); btn.title = t.copy; }, 1400);
}

/** One row per thing that went through: what it was, when, and the one next step the data allows (copy) */
async function drawRecent() {
  const list = await recentList();
  $('recent').hidden = !list.length;
  $('empty').hidden = !!list.length;
  $('recent-list').replaceChildren(...list.map((e) => {
    const li = document.createElement('li');
    const tile = Object.assign(document.createElement('span'), { className: 'tile' });
    tile.append(icon(e.kind === 'url' ? 'link' : e.kind === 'file' ? (e.mime?.startsWith('image/') ? 'image' : 'file') : 'text'));
    const body = Object.assign(document.createElement('div'), { className: 'body' });
    const href = e.kind === 'url' ? safeLink(e.text) : null;
    const title = href
      ? Object.assign(document.createElement('a'), { className: 'tt', href, target: '_blank', rel: 'noopener' })
      : Object.assign(document.createElement('p'), { className: 'tt' });
    title.textContent = e.label;
    title.title = e.label;
    // Who it went to, short; an entry made before this was kept (or by a key that can't choose) shows its number instead
    const where = e.to === undefined ? '' : `→ ${shortTarget(e.to, targets.names, t)}`;
    body.append(title, Object.assign(document.createElement('p'), { className: 'mt', textContent: where ? `${where} · ${when(e.at)}` : `${when(e.at)} · #${e.seq}`, title: `#${e.seq}` }));
    noted(body, e.note);
    li.append(tile, body);
    if (e.text) {
      const copy = Object.assign(document.createElement('button'), { type: 'button', className: 'act', title: t.copy });
      copy.setAttribute('aria-label', t.copyLabel(e.label));
      copy.append(icon('copy'));
      copy.onclick = () => copyOut(copy, e.text);
      li.append(copy);
    }
    return li;
  }));
}
// A send made elsewhere (right-click, shortcut) while the popup is open
chrome.storage.onChanged.addListener((changes, area) => { if (area === 'local' && RECENT_KEY in changes) drawRecent(); });

// ── Which devices a send goes to ─────────────────────────────────────────
// Only a key that can read the device list can choose (the browser that created the account). The list is kept in
// memory (and, for a moment, in session storage so reopening is instant) and fetched again whenever the panel opens.

const targets = {
  scope: null, self: null, ready: false, loading: null,
  list: [],              // devices a send can go to (full access, not this browser), most recently active first
  names: new Map(),      // id → name, for writing "→ Mac" in the receipt and the recent list
  def: null,             // this browser's saved default: ids, or null = every device
};
const CACHE_KEY = 'devices_cache', CACHE_MS = 30_000;
const mayChoose = () => canChoose(targets.scope, targets.list);

/** Where the next send goes: the panel's pick, else the default. undefined until the saved default has been read. */
function currentTo() {
  if (targets.scope !== 'full' || !targets.ready) return state.pick;      // the sender then uses the saved default itself
  return state.pick !== undefined ? state.pick : targets.def;
}

/**
 * Under the line about what is sent. Before: the devices by name when it goes to several (the button only has room for how many). After: when
 * it went somewhere else than the default, where the next one goes, and one press that keeps this choice.
 */
let went = null;                                  // the last send: { to: ids or null (every device), fresh: the button still says so, kept: it was made the default }
function drawWent() {
  const line = $('went'), to = currentTo();
  line.textContent = '';
  if (!mayChoose()) return;
  if (!went) {
    if (to?.length >= 2 && intentOf(state).type !== 'local') line.textContent = t.willGo(namesLine(to, targets.names, t));
  } else if (went.kept) line.textContent = t.nowDefault;
  else if (!sameSet(went.to, targets.def)) {
    const keep = Object.assign(document.createElement('button'), { type: 'button', className: 'link', textContent: t.makeDefault, onclick: keepChoice });
    line.append(`${t.nextGoes(namesLine(targets.def, targets.names, t))} `, keep);
  }
}
/** What was just sent to becomes the default: the devices that are still there, in this browser only, as a tick in the menu's list would */
async function keepChoice() {
  const have = targets.list.map((d) => d.device_id), ids = went?.to ? went.to.filter((id) => have.includes(id)) : have;
  if (!went) return;
  if (!ids.length) return void refreshTargets();
  went.kept = true;
  await saveDefault(toValue(new Set(ids), targets.list));
  compose.focus();
}
async function saveDefault(to) {
  targets.def = to;
  await (to ? store.set({ [DEFAULT_KEY]: to }) : chrome.storage.local.remove(DEFAULT_KEY));
  drawTargets();
}

function setList(list) {
  targets.list = list;
  targets.names = new Map(list.map((d) => [d.device_id, d.name]));
}

/**
 * A device list just arrived, from wherever it was asked for: the choice, the menu ("Send to by default" shows once there is
 * another device to choose) and the header's device count all follow it now, not at the next open
 */
let lastDevices = null;                           // the newest device list this popup has seen: { at, devices }
async function applyDevices(devices) {
  lastDevices = { at: Date.now(), devices };
  const cfg = await store.get();
  setList(candidates(devices, targets.self ?? cfg.device_id));
  if (cfg.me?.data) {
    const next = withDeviceCount(cfg.me.data, devices);
    if (next !== cfg.me.data) await store.set({ me: { data: next, at: cfg.me.at } });
    drawPlan(next);
  }
  drawTargets();
  drawReceived();
}

async function initTargets() {
  if (targets.scope !== 'full') { targets.ready = false; return drawTargets(); }
  const cfg = await store.get();
  targets.self = cfg.device_id;
  targets.def = usable(cfg[DEFAULT_KEY]);
  targets.ready = true;
  const { [CACHE_KEY]: cache } = await chrome.storage.session?.get(CACHE_KEY).catch(() => ({})) ?? {};
  const cached = cache?.self === targets.self;
  if (cached) setList(cache.list);
  drawTargets();
  drawRecent();
  drawReceived();
  if (!cached || Date.now() - cache.at > CACHE_MS) refreshTargets().then((message) => { if (message && $('tpanel').hidden) noteTarget(message); });
}

/** Fetch the device list again and check the saved default against it. Resolves to a message about the default, if any. */
function refreshTargets() {
  if (targets.scope !== 'full') return Promise.resolve('');
  targets.loading ??= (async () => {
    let message = '';
    try {
      const { devices } = await api('GET', '/v1/devices');
      await applyDevices(devices);
      chrome.storage.session?.set({ [CACHE_KEY]: { self: targets.self, at: Date.now(),
        list: targets.list.map((d) => ({ device_id: d.device_id, name: d.name, scope: d.scope, last_seen_at: d.last_seen_at ?? null })) } }).catch(() => {});
      const r = reconcile(targets.def, targets.list);
      if (r.changed) {
        targets.def = r.to;
        await (r.to ? store.set({ [DEFAULT_KEY]: r.to }) : chrome.storage.local.remove(DEFAULT_KEY));
        if (r.reset || r.trimmed) message = r.reset ? t.targetsReset(r.gone) : t.targetsTrimmed(r.gone);   // said only when a device in it was really removed
      }
    } catch (err) {
      if (authLost(err)) render(err.message);
    } finally {
      targets.loading = null;
      drawTargets();
      drawRecent();
    }
    return message;
  })();
  return targets.loading;
}

/** Does this line fit the room at the bottom of the Send block? (the block's width less its padding, the devices icon, the chevron and the gaps) */
let measure;
function destFits(text) {
  measure ??= document.createElement('canvas').getContext('2d');
  const cs = getComputedStyle($('dest'));
  measure.font = `${cs.fontWeight} ${cs.fontSize} ${cs.fontFamily}`;
  return measure.measureText(text).width <= ($('split').offsetWidth || 92) - 8 - 14 - 10 - 6 - 1;       // less the padding, the icon, the chevron and the gaps
}

/** What the right part and the menu show */
function drawTargets() {
  const may = mayChoose();
  $('split').classList.toggle('two', may);
  $('targets-btn').hidden = !may;
  if (!may && !$('tpanel').hidden) panelClose();
  $('defaults-open').hidden = !may;
  $('defaults-val').textContent = t.defaultValue(shortTarget(targets.def, targets.names, t));
  // The bottom of the block says where Send goes, in the short form: "→ All" · "→ Mac, Pixel" · "→ 3 devices"
  const to = panel.sel ? toValue(panel.sel, targets.list) : went?.fresh ? went.to : currentTo();
  const where = to ? shortTarget(to, targets.names, t) : t.targetAll;
  const line = may ? destLine(to, targets.names, t, destFits) : '';      // no arrow: the devices icon beside it says it is where the send goes
  $('dest').textContent = line;
  $('targets-btn').setAttribute('aria-label', may ? `${t.html.targetsBtn}: ${where}` : t.html.targetsBtn);
  $('targets-btn').title = line;
  $('tp-default').textContent = t.tpDefault(shortTarget(targets.def, targets.names, t));
  drawWent();
}

/** A line under the box about the default (a device in it was removed); empty clears it */
function noteTarget(text) {
  $('tnote').textContent = text;
}

/** One device: its small drawing, name, when it was last active, and a tick box. `onToggle(id, box)`. With `onOnly`, one press leaves just this one ticked */
function deviceRow(d, checked, onToggle, onOnly) {
  const li = document.createElement('li');
  const label = Object.assign(document.createElement('label'), { className: 'dev' });
  const tile = Object.assign(document.createElement('span'), { className: 'tile' });
  tile.append(icon(deviceIcon(d.name)));
  const body = Object.assign(document.createElement('div'), { className: 'body' });
  body.append(
    Object.assign(document.createElement('p'), { className: 'tt', title: d.name, textContent: d.name }),
    // second line: the short id first, then when it was last active, so two devices with the same name can be told apart
    Object.assign(document.createElement('p'), { className: 'mt', textContent: `${deviceSuffix(d.device_id)} · ${activity(d, Date.now(), t, lang === 'zh' ? 'zh-CN' : 'en', ago)}` }));
  const box = Object.assign(document.createElement('input'), { type: 'checkbox', className: 'tick', checked });
  box.setAttribute('aria-label', d.name);
  box.onchange = () => onToggle(d.device_id, box);
  label.append(tile, body, box);
  li.append(label);
  if (onOnly) {
    const only = Object.assign(document.createElement('button'), { type: 'button', className: 'only', textContent: t.html.tpOnly });
    only.setAttribute('aria-label', t.tpOnlyOf(d.name));
    only.onclick = () => { onOnly(d.device_id); box.focus(); };
    li.append(only);
  }
  return li;
}

// The panel: "Send to which devices". The ticks start from the default and change only this one send.
const panel = { sel: null, opener: null };

function panelDraw() {
  if (!panel.sel) return;
  $('tp-list').replaceChildren(...targets.list.map((d) => deviceRow(d, panel.sel.has(d.device_id), (id, box) => {
    if (!box.checked && panel.sel.size === 1) {          // never none: the last one stays ticked
      box.checked = true;
      $('tp-keep-text').textContent = t.keepOne;
      $('tp-keep').hidden = false;
      return;
    }
    $('tp-keep').hidden = true;
    box.checked ? panel.sel.add(id) : panel.sel.delete(id);
    panelCount();
  }, (id) => {
    $('tp-keep').hidden = true;
    panel.sel = new Set([id]);
    for (const [k, box] of [...$('tp-list').querySelectorAll('.tick')].entries()) box.checked = targets.list[k].device_id === id;
    panelCount();
  })));
  panelCount();
}

function panelCount() {
  $('tp-send').textContent = t.tpSend(panel.sel.size);
  // On the row that is the only one ticked there is nothing left to do
  for (const [k, li] of [...$('tp-list').children].entries()) li.classList.toggle('sole', panel.sel.size === 1 && panel.sel.has(targets.list[k].device_id));
  drawTargets();
}

function panelPlace() {
  // The popup is as tall as its page: make room for the panel hanging below the box
  document.body.style.minHeight = '';
  const need = Math.ceil($('tpanel').getBoundingClientRect().bottom + window.scrollY + 12);
  if (need > document.body.offsetHeight) document.body.style.minHeight = `${need}px`;
}

async function panelOpen() {
  if (!mayChoose() || state.busy) return;
  closeMenuIfOpen();
  const start = state.pick !== undefined ? state.pick : targets.def;
  panel.sel = new Set(start ?? targets.list.map((d) => d.device_id));
  $('tp-sub').textContent = t.html.tpSub;
  $('tp-keep').hidden = true;
  $('tpanel').hidden = false;
  $('targets-btn').setAttribute('aria-expanded', 'true');
  panelDraw();
  panelPlace();
  $('tp-list').querySelector('input')?.focus();
  const message = await refreshTargets();
  if (!panel.sel) return;                                // closed meanwhile
  // Devices that are gone can't stay ticked; none left means every device
  const have = new Set(targets.list.map((d) => d.device_id));
  const kept = [...panel.sel].filter((id) => have.has(id));
  panel.sel = new Set(kept.length ? kept : targets.list.map((d) => d.device_id));
  if (!mayChoose()) return;
  if (message) $('tp-sub').textContent = message;
  panelDraw();
  panelPlace();
}

function panelClose(focusButton = false) {
  panel.sel = null;
  $('tpanel').hidden = true;
  document.body.style.minHeight = '';
  $('targets-btn').setAttribute('aria-expanded', 'false');
  drawTargets();
  if (focusButton) $('targets-btn').focus();
}

$('targets-btn').onclick = () => ($('tpanel').hidden ? panelOpen() : panelClose());
$('tp-all').onclick = $('tp-keep-all').onclick = () => {
  panel.sel = new Set(targets.list.map((d) => d.device_id));
  $('tp-keep').hidden = true;
  panelDraw();
};
// The bottom button is what sends: this once, to exactly the ticked devices
$('tp-send').onclick = () => {
  const to = toValue(panel.sel, targets.list);
  panelClose();
  state.pick = to;
  drawTargets();
  $('send-form').requestSubmit();
};
$('tp-default').onclick = () => { panelClose(); defaultsOpen(); };
document.addEventListener('click', (ev) => {
  if (!$('tpanel').hidden && !ev.target.closest('#tpanel, #targets-btn')) panelClose();
});
document.addEventListener('keydown', (ev) => {
  if (ev.key === 'Escape' && !$('tpanel').hidden) { ev.preventDefault(); panelClose(true); }
  else if (ev.key === 'Escape' && !$('defaults').hidden) { ev.preventDefault(); defaultsClose(); }
});

// The default devices, from the menu: ticking saves at once, and at least one stays ticked
const dflt = { sel: null };

async function defaultsOpen() {
  closeMenuIfOpen();
  dflt.sel = new Set(targets.def ?? targets.list.map((d) => d.device_id));
  $('top').hidden = $('main').hidden = true;
  $('defaults').hidden = false;
  $('df-saved').textContent = '';
  defaultsDraw();
  $('df-back').focus();
  const message = await refreshTargets();
  if ($('defaults').hidden) return;
  dflt.sel = new Set(targets.def ?? targets.list.map((d) => d.device_id));
  if (message) $('df-saved').textContent = message;
  defaultsDraw();
}

function defaultsDraw() {
  const all = !targets.def;
  $('df-list').replaceChildren(...targets.list.map((d) => deviceRow(d, dflt.sel.has(d.device_id), (id, box) => {
    if (!box.checked && dflt.sel.size === 1) {
      box.checked = true;
      $('df-saved').textContent = `${t.keepOne}${t.html.tpAll}`;
      return;
    }
    box.checked ? dflt.sel.add(id) : dflt.sel.delete(id);
    defaultsSave();
  })));
  $('df-note').textContent = all ? t.dfNoteAll : t.dfNotePart;
}

async function defaultsSave() {
  const to = toValue(dflt.sel, targets.list);
  await saveDefault(to);
  $('df-saved').textContent = `✓ ${t.html.dfSaved}`;
  $('df-note').textContent = to ? t.dfNotePart : t.dfNoteAll;
}

$('df-all').onclick = () => { dflt.sel = new Set(targets.list.map((d) => d.device_id)); defaultsDraw(); defaultsSave(); };
$('df-back').onclick = () => defaultsClose();
$('defaults-open').onclick = () => defaultsOpen();
function defaultsClose() {
  $('defaults').hidden = true;
  $('top').hidden = $('main').hidden = false;
  $('menu-btn').focus();
}

// ── What other devices sent ───────────────────────────────────────────────
// Only a browser that can read (a full key) has this. It is fetched when the popup opens and when Refresh is pressed,
// never in the background. Text: copy. A link: it opens (http and https only), shown by its host. A file or image: its
// download link lasts minutes, so a fresh one is asked for at the moment it is opened.

const received = { busy: false };
$('recv-refresh').title = t.recvRefresh;
$('recv-refresh').setAttribute('aria-label', t.recvRefresh);
const pull = (path) => api('GET', path);
/** The note under the Received heading; `data` (a limit answer) adds the way past the limit when the service gave one */
const recvNote = (text, data) => {
  $('recv-note').textContent = text;
  const up = $('recv-up');
  const url = text ? upgradeLink(data) : null;
  up.hidden = true;
  up.onclick = url ? (ev) => { ev.preventDefault(); chrome.tabs.create({ url }); } : null;
  if (url) {
    up.textContent = t.upgradeFor(data.why);
    upgradeOffered().then((open) => { if (open && $('recv-note').textContent === text) up.hidden = false; });
  }
};

/** The file is not there any more: say so, and for a free account say what Paid keeps and offer it (the plans are public) */
async function goneNote() {
  recvNote(t.recvGone);
  const account = await me().catch(() => null);
  if (!safeLink(account?.upgrade_url)) return;
  const plans = await readPlans();
  const days = paymentsOff(plans) ? null : plans?.limits;                           // payments off: the plain sentence
  const w = goneWall(account, days?.free?.days, days?.paid?.days, t);
  if ($('recv-note').textContent === t.recvGone) recvNote(w.message, w.data);     // not if something else was said meanwhile
}

async function drawReceived() {
  const on = canReceive(targets.scope);
  $('received').hidden = !on;
  if (!on) return;
  const list = await receivedList(chrome.storage.local);
  $('recv-empty').hidden = !!list.length;
  $('received-list').replaceChildren(...groupReceived(list).map((u) => (u.members ? receivedLetter(u) : receivedRow(u.one))));
}

/** What was written beside an item, under its line: the same in both lists */
const noted = (body, note) => { if (note) body.append(Object.assign(document.createElement('p'), { className: 'noted', textContent: note, title: note })); };

/** Several things sent together: one card, the text first (copy it here), each file below it with its own download */
function receivedLetter(u) {
  const texts = u.members.filter((m) => m.kind !== 'file');
  const files = u.members.filter((m) => m.kind === 'file');
  const first = texts[0];
  const li = document.createElement('li');
  li.className = 'letter';
  const tile = Object.assign(document.createElement('span'), { className: 'tile' });
  tile.append(icon(first ? (first.kind === 'url' ? 'link' : 'text') : 'file'), Object.assign(document.createElement('b'), { className: 'cnt', textContent: String(u.members.length) }));
  const body = Object.assign(document.createElement('div'), { className: 'body' });
  const label = first ? (first.label || '') : t.recvBatch(0, files.length);
  const title = Object.assign(document.createElement('p'), { className: 'tt', textContent: label, title: label });
  const newest = u.members.reduce((a, m) => ((m.sent ?? m.at) > (a.sent ?? a.at) ? m : a), u.members[0]);
  const who = targets.names.get(newest.from);
  const meta = [u.members.some((m) => m.ai) ? 'AI' : '', t.recvBatch(texts.length, files.length), who ? t.recvFrom(who) : '', when(newest.sent ?? newest.at)].filter(Boolean).join(' · ');
  body.append(title, Object.assign(document.createElement('p'), { className: 'mt', textContent: meta }));
  noted(body, u.members.find((m) => m.note)?.note);
  li.append(tile, body);
  if (first?.text) {
    const copy = Object.assign(document.createElement('button'), { type: 'button', className: 'act', title: t.copy });
    copy.setAttribute('aria-label', t.copyLabel(label));
    copy.append(icon('copy'));
    copy.onclick = () => copyOut(copy, first.text);
    li.append(copy);
  }
  if (files.length) {
    const sub = Object.assign(document.createElement('ul'), { className: 'files' });
    for (const f of files) {
      const row = document.createElement('li');
      const name = f.label || (f.mime?.startsWith('image/') ? t.recentImage : t.recentFile);
      row.append(icon('file'), Object.assign(document.createElement('span'), { className: 'fn', textContent: name, title: name }),
        Object.assign(document.createElement('span'), { className: 'sz', textContent: Number.isFinite(f.bytes) ? fileSize(f.bytes) : '' }));
      const get = Object.assign(document.createElement('button'), { type: 'button', className: 'act sm', title: t.recvDownload });
      get.setAttribute('aria-label', t.recvDownloadLabel(name));
      get.append(icon('download'));
      get.onclick = () => openReceivedFile(f, get);
      row.append(get);
      sub.append(row);
    }
    li.append(sub);
  }
  return li;
}

function receivedRow(e) {
  const li = document.createElement('li');
  const label = e.label || (e.mime?.startsWith('image/') ? t.recentImage : t.recentFile);
  const tile = Object.assign(document.createElement('span'), { className: 'tile' });
  tile.append(icon(e.kind === 'url' ? 'link' : e.kind === 'file' ? (e.mime?.startsWith('image/') ? 'image' : 'file') : 'text'));
  const body = Object.assign(document.createElement('div'), { className: 'body' });
  const href = e.kind === 'url' ? openableLink(e.text) : null;
  const title = href
    ? Object.assign(document.createElement('a'), { className: 'tt', href, target: '_blank', rel: 'noopener' })
    : Object.assign(document.createElement('p'), { className: 'tt' });
  title.textContent = label;
  title.title = label;
  const who = targets.names.get(e.from);
  const meta = [e.ai ? 'AI' : '', e.kind === 'url' ? e.host : '', e.kind === 'file' && Number.isFinite(e.bytes) ? fileSize(e.bytes) : '', who ? t.recvFrom(who) : '', when(e.sent ?? e.at)].filter(Boolean).join(' · ');
  body.append(title, Object.assign(document.createElement('p'), { className: 'mt', textContent: meta, title: `#${e.seq}` }));
  noted(body, e.note);
  li.append(tile, body);
  if (e.kind === 'file') {
    const get = Object.assign(document.createElement('button'), { type: 'button', className: 'act', title: t.recvDownload });
    get.setAttribute('aria-label', t.recvDownloadLabel(label));
    get.append(icon('download'));
    get.onclick = () => openReceivedFile(e, get);
    li.append(get);
  } else if (e.text) {
    const copy = Object.assign(document.createElement('button'), { type: 'button', className: 'act', title: t.copy });
    copy.setAttribute('aria-label', t.copyLabel(label));
    copy.append(icon('copy'));
    copy.onclick = () => copyOut(copy, e.text);
    li.append(copy);
  }
  return li;
}

/** Ask for a new download link for this one file now (the old one has expired), and open it */
async function openReceivedFile(e, btn) {
  if (btn.disabled) return;
  btn.disabled = true;
  recvNote('');
  try {
    const url = await fileLinkFrom(e.seq, pull);
    if (url) await chrome.tabs.create({ url }); else await goneNote();
  } catch (err) {
    if (authLost(err)) return render(err.message);
    recvNote(err.message, err.data);
  } finally {
    btn.disabled = false;
  }
}

/** A quiet line under the heading: what is going on, or how many came. `keep` leaves it there (there is more to do), otherwise it goes after a moment */
let recvLineTimer = 0;
function recvLine(text, keep = false) {
  clearTimeout(recvLineTimer);
  $('recv-line').textContent = text;
  if (text && !keep) recvLineTimer = setTimeout(() => { $('recv-line').textContent = ''; }, 4_000);
}

/** Fetch what is new. `why`: 'open' (the popup was opened) or 'manual' (Refresh was pressed). One at a time. */
const OPEN_PULL_GAP_MS = 20_000;     // opening the popup again within this long shows the list as it is
const MANUAL_PULL_GAP_MS = 3_000;    // Refresh pressed again within this long does nothing
async function pullReceived(why) {
  if (received.busy || !canReceive(targets.scope)) return;
  if (why === 'manual') {
    if (Date.now() - (received.manualAt ?? 0) < MANUAL_PULL_GAP_MS) return;
    received.manualAt = Date.now();
  } else {
    const { [RECV_AT_KEY]: at } = await chrome.storage.local.get(RECV_AT_KEY);
    if (Number.isInteger(at) && Date.now() - at >= 0 && Date.now() - at < OPEN_PULL_GAP_MS) return;
    if (received.busy) return;
  }
  received.busy = true;
  const button = $('recv-refresh');
  button.setAttribute('aria-busy', 'true');
  button.disabled = true;
  recvNote('');
  const slow = setTimeout(() => recvLine(t.recvPulling(0), true), 400);      // most are over before anyone could read it
  let said = '';
  try {
    const { device_id, [OWN_IDS_KEY]: before } = await store.get();
    const r = await refreshReceived({ pull, selfId: ownIds(device_id, before), why, local: chrome.storage.local, onPage: (n) => { clearTimeout(slow); recvLine(t.recvPulling(n), true); } });
    said = r.more ? t.recvMore(r.added) : r.added ? t.recvGot(r.added) : why === 'manual' ? t.recvNothing : '';
    received.more = r.more;
    await chrome.storage.local.set({ [RECV_AT_KEY]: Date.now() });
  } catch (err) {
    if (authLost(err)) return render(err.message);
    if (err.code === 'SCOPE_INSUFFICIENT') {            // the key can't read after all: back to a send-only browser
      await store.set({ scope: 'ingest_only' });
      return offerAdding();
    }
    recvNote(err.message, err.data);
  } finally {
    clearTimeout(slow);
    recvLine(said, !!said && received.more === true);
    received.busy = false;
    button.setAttribute('aria-busy', 'false');
    button.disabled = false;
    drawReceived();
  }
}
$('recv-refresh').onclick = () => pullReceived('manual');
chrome.storage.onChanged.addListener((changes, area) => { if (area === 'local' && RECEIVED_KEY in changes) drawReceived(); });

// ── Turning receiving on in a browser that joined with the send-only key (before joining gave a full one) ──
// That browser's key can only send. Reading needs a full key, so it joins once more — with a code from a device that has
// full access, asking for full — and takes the place of its earlier join: one device slot, as before.

$('rcode').placeholder = t.html.codeExample;
$('rcode').setAttribute('aria-label', t.html.codePlaceholder);

function receiveOpen() {
  closeMenuIfOpen();
  $('top').hidden = $('main').hidden = true;
  $('receive').hidden = false;
  $('rcv-returned').hidden = true;
  $('rcode').value = '';
  $('rcode').focus();
}

function receiveClose(focusMenu = true) {
  $('receive').hidden = true;
  $('top').hidden = $('main').hidden = false;
  if (focusMenu) $('menu-btn').focus();
}

$('receive-open').onclick = receiveOpen;
$('rcv-back').onclick = () => receiveClose();
$('rcode').oninput = () => { $('rcv-returned').hidden = true; };
$('rcode').onkeydown = (ev) => { if (ev.key === 'Enter' && !ev.isComposing) $('rcv-go').click(); };
document.addEventListener('keydown', (ev) => { if (ev.key === 'Escape' && !$('receive').hidden) { ev.preventDefault(); receiveClose(); } });
$('rcv-go').onclick = async () => {
  const code = $('rcode').value = codeIn($('rcode').value);
  if (!code) return $('rcode').focus();
  const button = $('rcv-go'), label = button.textContent;
  button.disabled = true;
  button.textContent = t.rcvBusy;
  $('rcv-returned').hidden = true;
  try {
    const { token, device_id: oldId, [OWN_IDS_KEY]: before } = await store.get();
    // This browser's own key goes along as the one it is replacing; if the code is wrong, nothing changes and it keeps sending
    const res = await api('POST', '/v1/pair/claim',
      receiveJoinBody({ code, name: t.deviceName(navigator.platform), deviceKey: await deviceKey('extension'), token }), { auth: false });
    receiveClose(false);
    // Joining again gives this browser a new device id; what it sent under the old one is still its own, not something received
    await store.set({ [OWN_IDS_KEY]: rememberOwn(before, oldId) });
    await adopt(res, 'full', { receiving: true });
  } catch (err) {
    $('rcv-returned').hidden = false;
    $('rcv-returned').querySelector('span').textContent = err.message;
  } finally {
    button.disabled = false;
    button.textContent = label;
  }
};

// ── The menu at the top right ────────────────────────────────────────────

const menu = $('menu');
const items = () => [...menu.querySelectorAll('[role=menuitem]')].filter((el) => !el.hidden);
function menuClose(focusButton = false) {
  menu.hidden = true;
  $('menu-btn').setAttribute('aria-expanded', 'false');
  if (focusButton) $('menu-btn').focus();
}
const closeMenuIfOpen = () => { if (!menu.hidden) menuClose(); };
$('menu-btn').onclick = () => {
  if (!menu.hidden) return menuClose();
  menu.hidden = false;
  $('menu-btn').setAttribute('aria-expanded', 'true');
  items()[0]?.focus();
};
document.addEventListener('click', (ev) => { if (!menu.hidden && !ev.target.closest('.menu-wrap')) menuClose(); });
document.addEventListener('keydown', (ev) => {
  if (menu.hidden) return;
  if (ev.key === 'Escape') { ev.preventDefault(); return menuClose(true); }
  if (ev.key === 'Tab') return menuClose();
  const move = { ArrowDown: 1, ArrowUp: -1 }[ev.key];
  if (!move) return;
  ev.preventDefault();
  const list = items(), at = list.indexOf(document.activeElement);
  list[(at + move + list.length) % list.length]?.focus();
});
menu.addEventListener('click', (ev) => { if (ev.target.closest('#theme, #hold') == null) menuClose(); });

// The moment before a right-click or shortcut send goes (background.js hold)
const drawHold = async (set) => { $('hold').textContent = t.holdLine(await holdSeconds(set)); $('hold').title = t.holdHint; };
drawHold().catch(() => {});
$('hold').onclick = async () => drawHold(HOLD_CHOICES[(HOLD_CHOICES.indexOf(await holdSeconds()) + 1) % HOLD_CHOICES.length]);

// Theme: follows the system until picked here; the pick is this browser's own
const THEMES = ['auto', 'light', 'dark'];
let theme = 'auto';
function applyTheme(mode) {
  theme = THEMES.includes(mode) ? mode : 'auto';
  if (theme === 'auto') document.documentElement.removeAttribute('data-theme');
  else document.documentElement.dataset.theme = theme;
  $('theme').textContent = t.themeLine(t.themes[theme]);
}
applyTheme('auto');
chrome.storage.local.get('theme').then(({ theme: saved }) => applyTheme(saved)).catch(() => {});
$('theme').onclick = () => {
  applyTheme(THEMES[(THEMES.indexOf(theme) + 1) % THEMES.length]);
  chrome.storage.local.set({ theme }).catch(() => {});
};

// ── Adding a device ─────────────────────────────────────────────────────
// Only a key that may add devices offers it: a full one (the browser that created the account or joined with a code).
// A browser that joined earlier with the send-only key never sees the entry, rather than finding out from an error.

/**
 * What this browser's key may do. Recorded when it joined; a key from before that was recorded is asked about
 * once (the device list answers only a full key) and the answer is kept. Offline: unknown, asked next time.
 */
async function myScope() {
  const { token, scope } = await store.get();
  if (!token) return null;
  if (scope) return scope;
  let err = null;
  try { await api('GET', '/v1/devices'); } catch (e) { err = e; }
  if (authLost(err)) throw err;
  const found = scopeFromProbe(err);
  if (found) await store.set({ scope: found });
  return found;
}

/** Show the entry to a key that may use it, and bring back a code that was showing when the popup closed */
async function offerAdding() {
  let scope = null;
  try { scope = await myScope(); } catch (err) { return render(err.message); }
  const may = canAddDevices(scope);
  $('add-device').hidden = !may || !$('pair').hidden;
  targets.scope = scope;
  $('receive-open').hidden = !canTurnOnReceiving(scope);
  $('about').textContent = t.aboutLine(chrome.runtime.getManifest().version, scope);
  initTargets();
  if (canReceive(scope)) {
    drawReceived();
    pruneReceived(chrome.storage.local).then(drawReceived);       // what is over a week old is removed from storage as the list is opened
    pullReceived('open');
  } else drawReceived();
  if (may) await pairResume();
}

$('add-device').onclick = () => showPairCode(null, false).catch((err) => pairFailed(err.message));
$('pair-again').onclick = () => showPairCode(null, pairing.first ?? false).catch((err) => pairFailed(err.message));
$('pair-close').onclick = pairClose;

async function pairClose() {
  pairStop();
  await pairForget();
  $('pair').hidden = true;
  $('add-device').hidden = false;
}

// No second question: whoever used the code can read everything until this is pressed, and pairing again undoes a slip.
// `revoke_codes`: a code made since is taken back too, so the device cannot come straight back in with one it saw.
$('pair-remove').onclick = async () => {
  const j = pairing.joined;
  if (!j) return;
  const btn = $('pair-remove');
  btn.disabled = true;
  $('pair-returned').hidden = true;
  try {
    await api('DELETE', `/v1/devices/${encodeURIComponent(j.device_id)}?revoke_codes=1`);
  } catch (err) {
    if (authLost(err)) return render(err.message);
    if (err.code !== 'NOT_FOUND') {                  // already removed from another device: that is what was asked for
      $('pair-returned').hidden = false;
      $('pair-returned').querySelector('span').textContent = err.message;
      return;
    }
  } finally {
    btn.disabled = false;
  }
  await pairClose();
  say(`✓ ${t.deviceRemoved(j.name)}`, true);
  $('add-device').focus();
  api('GET', '/v1/devices').then((r) => applyDevices(r.devices)).catch(() => {});
  showPlan(true);
};

// The code being shown, and the countdown that also checks for the new device. The popup closes whenever the
// browser loses focus (typing the code into Obsidian on this computer does that), so the code is also kept in
// session storage — memory only, gone with the browser — and shown again on the next open while it is valid.
const pairing = { timer: null, run: 0, checking: false, shown: null, first: false, joined: null };
const JOINED_KEEP_MS = 10 * 60_000;              // how long after a join the popup still says who it was, when opened again
const sessionStore = chrome.storage.session;

async function pairForget() {
  pairing.shown = null;
  await sessionStore?.remove('pairing').catch(() => {});
}

function pairStop() {
  clearInterval(pairing.timer);
  pairing.timer = null;
  pairing.run++;
}

function pairFailed(message) {
  pairStop();
  $('pair').hidden = false;
  $('add-device').hidden = false;               // trying again is one click
  $('pair-title').textContent = t.pairTitle;
  $('pair-body').hidden = $('pair-replace').hidden = $('pair-hint').hidden = $('pair-install').hidden = $('pair-joined').hidden = true;
  const box = $('pair-returned');
  box.hidden = false;
  box.querySelector('span').textContent = message;
}

/**
 * A fresh code. All slots in use: the new device takes the place of the one picked here (by default the one idle
 * longest); picking another makes a new code for it. `first`: right after creating the account.
 */
const KNOWN_FRESH_MS = 60_000;                    // a device list and account line this young are used as they are

let makingTimer = 0;
async function showPairCode(chosen, first) {
  pairStop();
  // The panel opens at once with a small spinner. On a slow connection the code takes a few round trips, and the menu
  // that was pressed has already closed: without this, nothing on screen moves and it looks like a dead click
  $('pair').hidden = false;
  $('add-device').hidden = true;
  $('pair-title').textContent = first ? t.pairTitleFirst : t.pairTitle;
  $('pair-body').hidden = $('pair-replace').hidden = $('pair-hint').hidden = $('pair-install').hidden = $('pair-returned').hidden = $('pair-joined').hidden = true;
  $('pair-making-text').textContent = t.pairMaking;
  $('pair-making').hidden = false;
  clearTimeout(makingTimer);
  makingTimer = setTimeout(() => { $('pair-making-text').textContent = t.pairSlow; }, 6000);
  try {
    await makePairCode(chosen, first);
  } finally {
    clearTimeout(makingTimer);
    $('pair-making').hidden = true;
  }
}

async function makePairCode(chosen, first) {
  // The list and the account line were read when the popup opened. Taking them as they are saves a whole round trip
  // before the code is asked for; they are read again right after, so a change still shows
  const cfg = await store.get();
  // The code on screen may have been used since the last look: say by whom, rather than draw a new one over it
  const last = pairing.shown;
  if (last) {
    const now = (await api('GET', '/v1/devices')).devices;
    applyDevices(now).catch(() => {});
    const hit = newcomer(last.before, now);
    if (hit) return pairJoined(hit, last);
  }
  const known = !chosen && lastDevices && cfg.me?.data && Date.now() - lastDevices.at < KNOWN_FRESH_MS && Date.now() - cfg.me.at < KNOWN_FRESH_MS;
  const [account, devices] = known
    ? [cfg.me.data, lastDevices.devices]
    : await Promise.all([me({ fresh: true }), api('GET', '/v1/devices')]).then(([a, d]) => [a, d.devices]);
  if (!known) applyDevices(devices).catch(() => {});
  const { device_id } = await store.get();
  const { others, pick } = slotPlan(account, devices, device_id, chosen);
  const res = await api('POST', '/v1/pair', pick ? { replace: pick.device_id } : undefined);
  const keep = (d) => ({ device_id: d.device_id, name: d.name, last_seen_at: d.last_seen_at ?? null });
  const p = {
    code: res.code, expires_at: res.expires_at, link: pairLink(await serviceBase(), res.code), first: !!first, device_id,
    before: devices.map(keep), others: pick ? others.map(keep) : [], pick: pick?.device_id ?? null, limit: account?.devices_limit ?? null,
  };
  await sessionStore?.set({ pairing: p }).catch(() => {});
  navigator.clipboard?.writeText(res.code).catch(() => {});    // so it can be pasted on this computer too
  if (!state.busy) explain();                                  // an earlier "joined" line is old news now
  drawPair(p);
  pairWatch(p, false);
  if (known) Promise.all([me({ fresh: true }), api('GET', '/v1/devices')]).then(([, d]) => applyDevices(d.devices)).catch(() => {});
}

/** A code still valid from the last time the popup was open, for this same key */
async function pairResume() {
  if (pairing.timer || !sessionStore) return;
  const { pairing: p } = await sessionStore.get('pairing').catch(() => ({}));
  const { device_id } = await store.get();
  if (!p || p.device_id !== device_id || p.expires_at + JOINED_KEEP_MS <= Date.now()) return pairForget();
  if (p.joined) return drawJoined(p.joined, p.gone);
  if (p.expires_at <= Date.now()) {                // it ran out while the popup was closed: someone may have used it before that
    const now = (await api('GET', '/v1/devices').catch(() => null))?.devices;
    if (!now || pairing.timer || pairing.shown) return;        // offline: the next open looks again
    const hit = newcomer(p.before, now);
    return hit ? pairJoined(hit, p) : pairForget();
  }
  drawPair(p);
  pairWatch(p, true);
}

function drawPair(p) {
  pairing.shown = p;
  pairing.first = p.first;
  $('pair').hidden = false;
  $('add-device').hidden = true;
  $('pair-returned').hidden = $('pair-joined').hidden = true;
  $('pair-body').hidden = false;
  $('pair').classList.remove('expired');
  $('pair-title').textContent = p.first ? t.pairTitleFirst : t.pairTitle;
  $('pair-qr').replaceChildren();
  QR.draw($('pair-qr'), p.link, { scale: 4 });
  $('pair-code').textContent = p.code;          // exactly what to type: no dash to skip over
  $('pair-hint').textContent = t.pairHint;
  // Where the new device gets dropit, as a link that opens here (the QR code takes a phone there by itself)
  const [before, after] = t.pairInstall;
  const link = Object.assign(document.createElement('a'), { href: INSTALL_URL, textContent: 'dropit.smart-kits.xyz', target: '_blank', rel: 'noopener' });
  $('pair-install').replaceChildren(before, link, after);
  $('pair-install').hidden = false;
  $('pair-hint').hidden = $('pair-left').hidden = false;
  $('pair-expired').hidden = true;
  $('pair-replace').hidden = !p.pick;
  if (p.pick) {
    $('pair-replace').querySelector('label').textContent = t.pairFull(p.limit);
    $('pair-replace').querySelector('span').textContent = t.pairAi;
    const select = $('pair-pick');
    const locale = lang === 'zh' ? 'zh-CN' : 'en';
    select.replaceChildren(...p.others.map((d) => new Option(
      `${d.name} · ${d.last_seen_at ? t.lastSeen(ago(d.last_seen_at, Date.now(), t, locale)) : t.neverSeen}`, d.device_id, false, d.device_id === p.pick)));
    select.onchange = () => showPairCode(select.value, p.first).catch((err) => pairFailed(err.message));
  }
}

/**
 * Once a second: the countdown; every 4th second: the device list. A device it hasn't seen means the code was
 * used: the name of the device takes the code's place, with Remove beside it. Stops when the code expires
 * (at most 75 checks, and one more as it does) or the popup closes. `now`: check straight away (reopened: it may have joined meanwhile).
 */
function pairWatch(p, now) {
  pairStop();
  const run = pairing.run;
  let tick = now ? POLL_EVERY : 0;
  const step = async () => {
    if (run !== pairing.run) return;
    const { left, expired, poll } = pairTick(Date.now(), p.expires_at, tick++);
    if (expired) return pairEnd(p, run);
    $('pair-left').textContent = t.pairLeft(clock(left));
    if (!poll || pairing.checking) return;
    pairing.checking = true;
    let list = null;
    try {
      list = (await api('GET', '/v1/devices')).devices;
    } catch (err) {
      if (authLost(err) && run === pairing.run) { pairStop(); render(err.message); }
    } finally {
      pairing.checking = false;
    }
    if (list && run === pairing.run) applyDevices(list).catch(() => {});      // the menu and the header follow the list as it changes
    const hit = list && run === pairing.run && newcomer(p.before, list);
    if (hit) pairJoined(hit, p);
  };
  pairing.timer = setInterval(step, 1000);
  step();
}

/** The code ran out: one last look, for a device that joined in its final seconds */
async function pairEnd(p, run) {
  clearInterval(pairing.timer);
  const list = (await api('GET', '/v1/devices').catch(() => null))?.devices;
  if (run !== pairing.run) return;                  // closed, or a new code, meanwhile
  const hit = list && newcomer(p.before, list);
  if (hit) { applyDevices(list).catch(() => {}); return pairJoined(hit, p); }
  return pairExpired(!!list);
}

async function pairExpired(looked) {
  pairStop();
  if (looked) await pairForget();        // could not look: the next open, or the next code, does
  $('pair').classList.add('expired');
  $('pair-hint').hidden = $('pair-left').hidden = $('pair-replace').hidden = $('pair-install').hidden = true;
  $('pair-expired').hidden = false;
  $('pair-expired').querySelector('span').textContent = t.pairExpired;
}

/**
 * Someone used the code. Usually the person's own device; if it is not, this is where they find out, so the name stays
 * until it is closed (kept with the code's record: the popup closes whenever it loses focus).
 */
async function pairJoined({ joined, gone }, p) {
  pairStop();
  pairing.shown = null;
  const who = { device_id: joined.device_id, name: joined.name };
  await sessionStore?.set({ pairing: { device_id: p.device_id, expires_at: p.expires_at, joined: who, gone: gone ? { name: gone.name } : null } }).catch(() => {});
  drawJoined(who, gone);
  showPlan(true);
}

function drawJoined(joined, gone) {
  pairing.joined = joined;
  $('pair').hidden = false;
  $('add-device').hidden = false;                   // one more device is one click
  $('pair').classList.remove('expired');
  $('pair-body').hidden = $('pair-replace').hidden = $('pair-hint').hidden = $('pair-install').hidden = $('pair-returned').hidden = true;
  $('pair-title').textContent = `✓ ${gone ? t.deviceJoinedReplacing(joined.name, gone.name) : t.deviceJoined(joined.name)}`;
  $('pair-remove').setAttribute('aria-label', t.removeDevice(joined.name));
  $('pair-joined').hidden = false;
}

// ── Opening ─────────────────────────────────────────────────────────────

/** The tab the user was looking at (also from the small window, which is a window of its own) */
async function currentTab() {
  try {
    const win = await chrome.windows.getLastFocused({ windowTypes: ['normal'] });
    const [tab] = await chrome.tabs.query({ active: true, windowId: win.id });
    return tab ?? null;
  } catch {
    return null;
  }
}

/** Title, description and selection from the page; nothing when it can't run scripts (chrome://, the store…) */
async function readTab(tab) {
  if (!tab?.id) return { page: {}, selection: '' };
  const page = { url: tab.url, title: tab.title };
  let selection = '';
  try {
    const [r] = await chrome.scripting.executeScript({ target: { tabId: tab.id }, func: readPage });
    Object.assign(page, r?.result ?? {}, { url: tab.url ?? r?.result?.url });
    const all = await chrome.scripting.executeScript({ target: { tabId: tab.id, allFrames: true }, func: readSelection });
    selection = all.map((x) => x.result).find((s) => s?.trim()) ?? '';
  } catch { /* the address and title are enough */ }
  return { page, selection };
}

/** The header: plan and how many devices are in use */
function drawPlan(m) {
  $('plan').textContent = m ? t.planLine(t.plans[m.plan] ?? m.plan, m.devices_used, m.devices_limit) : '';
  const tag = accountTag(m);                      // from the same account line: nothing more is asked; an older service sends none
  $('account').textContent = tag ? t.accountLine(tag) : '';
  $('account').hidden = !tag;
}

async function showPlan(fresh = false) {
  const { me: cached } = await store.get();
  drawPlan(cached?.data);
  try { drawPlan(await me({ fresh })); } catch (err) { if (authLost(err)) render(err.message); }
}

async function render(message) {
  const { token } = await store.get();
  $('setup').hidden = !!token;
  $('top').hidden = !token;
  $('main').hidden = !token;
  $('unpair').hidden = !token;
  $('plan').textContent = '';
  if (!token) {
    // Removed from the account while something was typed: keep the words for when this browser joins again (this session only)
    if (message && compose.value.trim()) chrome.storage.session?.set({ draft: compose.value }).catch(() => {});
    pairStop();
    $('receive').hidden = true;
    $('pair').hidden = $('add-device').hidden = true;
    setupFailed(message ?? null);
    $('code').focus();
    return;
  }
  warm();                                        // the connection to send over is made while the person looks at the popup
  showPlan();
  offerAdding();
  pruneRecent().then(drawRecent);                // what is over a week old is removed from storage as the list is opened
  compose.focus();
  const { draft } = await chrome.storage.session?.get('draft').catch(() => ({})) ?? {};
  if (draft) {
    chrome.storage.session.remove('draft').catch(() => {});
    if (!compose.value) { compose.value = state.text = draft; grow(); }
  }
  const tab = await currentTab();
  const { page, selection } = await readTab(tab);
  Object.assign(state, { tab, page });
  if (selection.trim() && !compose.value) {
    compose.value = state.text = selection;
    state.fromSelection = true;
    compose.select();
  }
  grow();
  explain();
}

render();
