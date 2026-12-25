import { store, sendText, sendFile, me, authLost, newOnce, tooLarge, upgradeOffered, savedNotes, holdSeconds, FEEDBACK_URL } from './api.js';
import { t } from './i18n.js';
import { MENUS, NOTE_MAX, pageMeta, fromMeta, fileNameOf, isPdf, upgradeLink, nearLine, squash, clip } from './payload.js';
import { readPage, readSelection, fetchStart, fetchChunk, fetchDrop, showToast, holdNote, holdWrite } from './page.js';

const NAVY = '#1f4e9e';   // arrived
const RED = '#c8102e';    // failed, or not set up
const CHUNK = 4 << 20;    // bytes per message when bringing a file out of the page

/**
 * Keep this page awake while `fn` runs. The browser puts it to sleep after 30 quiet seconds, in the middle of a download or an upload too;
 * any call to the browser counts as activity.
 */
async function awake(fn) {
  const timer = setInterval(() => { chrome.runtime.getPlatformInfo().catch(() => {}); }, 20_000);
  try { return await fn(); } finally { clearInterval(timer); }
}

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.removeAll(() => {
    for (const { title, ...m } of MENUS) chrome.contextMenus.create({ ...m, title: t[title] });
  });
  // Removing the extension opens a page with one question. It is told the version and the language, nothing about this browser or account
  chrome.runtime.setUninstallURL(`${FEEDBACK_URL}?client=ext&left=1&v=${encodeURIComponent(chrome.runtime.getManifest().version)}&lang=${/^zh/i.test(chrome.i18n.getUILanguage()) ? 'zh' : 'en'}`);
  badge();
});
chrome.runtime.onStartup.addListener(badge);
chrome.storage.onChanged.addListener((changes) => { if ('token' in changes) badge(); });

chrome.contextMenus.onClicked.addListener((info, tab) => run(() => fromMenu(info, tab), tab));
chrome.commands.onCommand.addListener(async (command, tab) => {
  // Pressed again while a send is waiting on this page: the note, from the keyboard
  if (command === 'drop-now' && !(await inPage(tab, holdWrite))) run(() => dropNow(tab), tab);
});

chrome.runtime.onMessage.addListener((msg) => {
  // The popup sends on its own, then closes: the badge outlives it here
  if (msg?.type === 'flash') flash(msg.ok, msg.title);
  // The access window got permission for a site: fetch the file again, now as the extension
  if (msg?.type === 'retry-file') run(() => ({ go: () => fileFromHere(msg.job) }), msg.job.tabId ? { id: msg.job.tabId } : null);
});

/**
 * The moment before a send goes, on the page it was taken from: time to write a note beside it. Left alone it goes by
 * itself; a page that can't show it, or that is left meanwhile, sends at once.
 */
async function hold(tab, what) {
  const [seconds, before] = await Promise.all([holdSeconds(), savedNotes().catch(() => [])]);
  const end = await inPage(tab, holdNote, [what, seconds * 1000, before, {
    title: t.holdTitle, add: t.noteAdd, beside: t.noteBeside(what), kept: t.noteKept, hint: t.noteHint, send: t.html.stamp, tooLong: t.noteTooLong(Math.floor(NOTE_MAX / 3)), max: NOTE_MAX }]);
  if (end?.note) savedNotes(end.note).catch(() => {});
  return end;
}

// ── A send that was cut off ──
// The browser can stop this worker while a send waits or goes (a crash, an update, the browser closing). What is on its way is written
// down first and taken off when it ends; what a new worker finds is from one that was stopped. A text or link goes now, with the same
// `once`, so one that had already arrived is not sent twice. A file is not kept here: the person is told to send it again.
const HELD = 'held:';
async function keepHeld(p, tab) {
  const key = `${HELD}${crypto.randomUUID()}`;
  await chrome.storage.local.set({ [key]: { what: p.what, job: p.job ?? null, tabId: tab?.id ?? null, at: Date.now() } }).catch(() => {});
  return () => chrome.storage.local.remove(key).catch(() => {});
}
async function resumeHeld() {
  const left = Object.entries(await chrome.storage.local.get(null).catch(() => ({}))).filter(([k]) => k.startsWith(HELD));
  if (!left.length) return;
  await chrome.storage.local.remove(left.map(([k]) => k));
  for (const [, { what, job, tabId, at }] of left) {
    if (job && Date.now() - at < 86_400_000) run(() => ({ go: () => sendText(job) }), tabId ? { id: tabId } : null);
    else notify(t.failedTitle, t.cutOff(what));
  }
}
resumeHeld();

/** A text or link, taken from a page: what goes, and what is written down until it has */
function textPlan(what, item) {
  const job = { ...item, taken: true, once: newOnce() };
  return { what, job, go: (note) => sendText({ ...job, note }) };
}

/**
 * One send. `plan` says what it is: { what, ready?, go(note, got) }. `what`: a few words for the moment before it goes (none: no such
 * moment). `ready`: what can be fetched meanwhile, so that moment costs a file nothing.
 *
 * Say how it went where the user is looking: a short note on the page (the toolbar badge alone was missed,
 * and can't be seen when the icon isn't pinned). Pages that can't show one (chrome://, the store) get a
 * system notification instead — for a success only when the badge can't be seen either.
 * Never pretend a send worked while offline.
 */
async function run(plan, tab) {
  let slow, gone = null;
  try {
    const res = await awake(async () => {
      const p = await plan();
      if (!p) return null;                     // opened the join form
      const ready = Promise.resolve(p.ready?.());
      ready.catch(() => {});                   // said below, once the moment is over
      if (p.what) gone = await keepHeld(p, tab);
      const end = p.what ? await hold(tab, p.what) : null;
      // Taking a while (a big file, a slow network): say that it is on its way, rather than nothing until the end
      slow = setTimeout(() => {
        chrome.action.setBadgeText({ text: '…' });
        chrome.action.setBadgeBackgroundColor({ color: NAVY });
        inPage(tab, showToast, [t.toastSent(t.sendingNow), false]);
      }, 1500);
      return p.go(end?.note ?? null, await ready);
    });
    clearTimeout(slow);
    gone?.();
    if (res?.pending || !res) return badge();  // waiting in the access window, or opened the join form
    const near = nearLine(res.near, t);
    const title = (res.deduped ? t.alreadySent(res.seq) : t.sent(res.seq)) + (near ? ` · ${near}` : '');
    flash(true, title);
    // "Sent" is read at a glance; more than that is given the time to read it
    if (!(await inPage(tab, showToast, [t.toastSent(title), false, null, near || res.deduped ? 1800 : 1200])) && !(await onToolbar())) notify('dropit', title);
  } catch (err) {
    clearTimeout(slow);
    gone?.();
    console.warn('dropit:', err);
    if (authLost(err)) return notify(t.revokedTitle, t.revoked);
    flash(false, err.message);
    // A limit the paid plan lifts: the service gave a link (free accounts only) and said which limit it was
    const link0 = upgradeLink(err.data);
    const up = link0 && await upgradeOffered() ? { url: link0, why: err.data.why } : null;      // payments not on offer: no way to Paid
    const link = up ? { text: t.upgradeFor(up.why), url: up.url } : null;
    if (!(await inPage(tab, showToast, [t.toastFailed(err.message), true, link]))) notify(t.failedTitle, err.message, up);
  }
}

/** Is the icon on the toolbar, where the badge shows? (When unsure, assume it is.) */
async function onToolbar() {
  try { return (await chrome.action.getUserSettings()).isOnToolbar !== false; } catch { return true; }
}

/** What is about to go, in a few words */
const hostOf = (url) => { try { return new URL(url).host.replace(/^www\./, ''); } catch { return ''; } };
const words = (text) => clip(squash(text), 80);

async function fromMenu(info, tab) {
  if (!(await store.get()).token) return openSetup();
  const link = (url) => textPlan(`${t.whatLink} · ${hostOf(url) || words(url)}`, { kind: 'url', raw: url });
  switch (info.menuItemId) {
    case 'selection': {
      const text = (await inPage(tab, readSelection, [], info.frameId)) || info.selectionText;
      return sendSelection(text, tab);
    }
    case 'link': return link(info.linkUrl);
    case 'image-link': return link(info.srcUrl);
    case 'link-file': return fileFromPage(info.linkUrl, tab, info.frameId);
    case 'image':
    case 'video':
    case 'audio':
      if (/^blob:/i.test(info.srcUrl) && info.mediaType !== 'image') throw new Error(t.noFile);
      return fileFromPage(info.srcUrl, tab, info.frameId, info.menuItemId);
    default: return sendPage(tab);   // page, action-page
  }
}

/** The shortcut that sends without opening anything: the selection if there is one, else the page */
async function dropNow(tab) {
  if (!(await store.get()).token) return openSetup();
  const text = await selectionAnywhere(tab);
  return text.trim() ? sendSelection(text, tab) : sendPage(tab);
}

function sendSelection(text, tab) {
  return textPlan(words(text), { kind: 'text', raw: text, meta: { from: fromMeta(tab?.url, tab?.title) } });
}

/** The page: address, title, and the description its author wrote. A PDF open in the viewer is sent as the file. */
async function sendPage(tab) {
  if (!tab?.url) throw new Error(t.noPageUrl);
  if (/^file:/i.test(tab.url)) throw new Error(t.localFile);
  const page = (await inPage(tab, readPage)) ?? { title: tab.title };
  if (isPdf(tab.url, page.contentType)) return sendPdf(tab);
  return textPlan(words(page.title || hostOf(tab.url) || tab.url), { kind: 'url', raw: tab.url, meta: pageMeta(page) });
}

/** The click (or shortcut) lent this tab's site to the extension, so it can fetch the PDF itself */
function sendPdf(tab) {
  const job = { url: tab.url, from: null, tabId: tab.id, referrer: tab.url };
  return {
    what: words(fileNameOf(tab.url) || tab.title || hostOf(tab.url)),
    ready: () => fetchHere(job).catch((err) => { if (err.code === 'FETCH_BLOCKED' && /^https?:/i.test(tab.url)) return null; throw err; }),
    go: (note, got) => (got ? upload(got, { ...job, note }) : withAccess({ ...job, note })),
  };
}

/**
 * A file the page shows or links to. First as the page (no permission needed); if the site won't
 * let the page read it, ask for access to that one site and fetch it as the extension.
 */
function fileFromPage(url, tab, frameId, kind = 'file') {
  const job = { url, from: fromMeta(tab?.url, tab?.title), tabId: tab?.id, referrer: tab?.url };
  const what = [t.whatFile[kind], /^(data|blob):/i.test(url) ? '' : words(fileNameOf(url) || hostOf(url))].filter(Boolean).join(' · ');
  if (/^data:/i.test(url)) return { what, ready: () => fetchHere(job), go: (note, got) => upload(got, { ...job, note }) };
  const drop = (got) => { if (got?.id) inPage(tab, fetchDrop, [got.id], frameId); };
  return {
    what,
    ready: async () => {
      const limit = (await me().catch(() => null))?.item_bytes_limit;
      const got = await inPage(tab, fetchStart, [url, limit], frameId);
      if (got?.error === 'large') throw await tooLarge(limit);
      if (got?.error === 'http') throw new Error(t.hotlinked);
      return got;
    },
    go: async (note, got) => {
      if (got?.id) {
        try { return await upload({ ...got, blob: await bringOut(tab, frameId, got) }, { ...job, note }); } finally { drop(got); }
      }
      // Blocked for other sites (or the page can't run scripts): ask for this one site
      if (!/^https?:/i.test(url)) throw new Error(t.fetchFailed);
      return withAccess({ ...job, note });
    },
  };
}

const fileFromHere = async (job) => upload(await fetchHere(job), job);

/** Fetch as the extension: data: addresses, and sites the user gave access to */
async function fetchHere(job) {
  const limit = (await me().catch(() => null))?.item_bytes_limit;
  let res;
  try {
    res = await asFromPage(job, () => fetch(job.url, { credentials: 'include' }));
  } catch {
    throw Object.assign(new Error(t.fetchFailed), { code: 'FETCH_BLOCKED' });
  }
  if (!res.ok) throw new Error(t.hotlinked);
  if (limit && Number(res.headers.get('content-length') || 0) > limit) {
    res.body?.cancel();
    throw await tooLarge(limit, Number(res.headers.get('content-length')));
  }
  const blob = await res.blob();
  if (limit && blob.size > limit) throw await tooLarge(limit, blob.size);
  const type = (res.headers.get('content-type') || '').split(';')[0].trim();
  return { blob, type, disposition: res.headers.get('content-disposition') };
}

function upload({ blob, type, disposition }, { url, from, note }) {
  return sendFile(blob, { name: fileNameOf(url, disposition), mime: type || blob.type || 'application/octet-stream', from, taken: true, note });
}

/**
 * Fetch as the extension but with the page as the referrer, the way the page itself would have asked:
 * image hosts that only serve their own pages (Douban answers 418 without one) then hand the file over.
 * A session rule for this one address and this one request, removed right after.
 */
let ruleId = 0;
async function asFromPage({ url, referrer }, fn) {
  if (!/^https?:/i.test(referrer ?? '') || !chrome.declarativeNetRequest) return fn();
  const id = 1000 + (ruleId = (ruleId + 1) % 1000);
  await chrome.declarativeNetRequest.updateSessionRules({
    removeRuleIds: [id],
    addRules: [{
      id, priority: 1,
      action: { type: 'modifyHeaders', requestHeaders: [{ header: 'referer', operation: 'set', value: referrer }] },
      condition: { urlFilter: `|${url}|`, resourceTypes: ['xmlhttprequest', 'other'], tabIds: [chrome.tabs.TAB_ID_NONE] },
    }],
  });
  try {
    return await fn();
  } finally {
    await chrome.declarativeNetRequest.updateSessionRules({ removeRuleIds: [id] }).catch(() => {});
  }
}

/** Copy a file the page downloaded into this worker, a few MB per message */
async function bringOut(tab, frameId, { id, size, type }) {
  const parts = [];
  for (let start = 0; start < size; start += CHUNK) {
    const b64 = await inPage(tab, fetchChunk, [id, start, start + CHUNK], frameId);
    if (b64 == null) throw new Error(t.fetchFailed);
    parts.push(Uint8Array.from(atob(b64), (c) => c.charCodeAt(0)));
  }
  return new Blob(parts, { type });
}

/**
 * Ask for this one site in a small window of our own, with one button. Asking from here directly was
 * unreliable after a right-click (in a real browser nothing showed), and the window always works.
 */
async function withAccess(job) {
  const { protocol, host } = new URL(job.url);
  if (await chrome.permissions.contains({ origins: [`${protocol}//${host}/*`] })) return fileFromHere(job);
  await chrome.windows.create({
    url: `grant.html?job=${encodeURIComponent(JSON.stringify(job))}`,
    type: 'popup', width: 420, height: 260, focused: true,
  });
  return { pending: true };
}

/** Run one of page.js's functions in a frame; null when the page doesn't allow scripts (chrome://, the store…) */
async function inPage(tab, func, args = [], frameId = 0) {
  if (!tab?.id) return null;
  try {
    const [r] = await chrome.scripting.executeScript({ target: { tabId: tab.id, frameIds: [frameId ?? 0] }, func, args });
    return r?.result ?? null;
  } catch {
    return null;
  }
}

/** The first non-empty selection in any frame */
async function selectionAnywhere(tab) {
  if (!tab?.id) return '';
  try {
    const all = await chrome.scripting.executeScript({ target: { tabId: tab.id, allFrames: true }, func: readSelection });
    return all.map((r) => r.result).find((s) => s?.trim()) ?? '';
  } catch {
    return '';
  }
}

/** Not set up yet: open the popup on the join form (or the same page in a small window) */
async function openSetup() {
  try {
    await chrome.action.openPopup();
  } catch {
    await chrome.windows.create({ url: 'popup.html?window=1', type: 'popup', width: 400, height: 560, focused: true });
  }
  return null;
}

function notify(title, message, up = null) {
  // A limit the paid plan lifts: the notification says so, and a click opens the way past it (the link waits in session storage under the notification's id)
  const id = up?.url ? `up-${Date.now()}` : undefined;
  if (id) chrome.storage.session.set({ [`notice:${id}`]: up.url }).catch(() => {});
  chrome.notifications.create(id, { type: 'basic', iconUrl: 'icon.png', title, message: up?.url ? `${message} — ${t.upgradeFor(up.why)}` : message });
}
chrome.notifications.onClicked.addListener(async (id) => {
  const key = `notice:${id}`;
  const url = (await chrome.storage.session.get(key).catch(() => ({})))[key];
  if (!url) return;
  chrome.tabs.create({ url });
  chrome.storage.session.remove(key).catch(() => {});
  chrome.notifications.clear(id);
});

/** ✓ in navy or ✗ in red for 2.5 s, then back to the resting state */
function flash(ok, title) {
  chrome.action.setBadgeText({ text: ok ? '✓' : '✗' });
  chrome.action.setBadgeBackgroundColor({ color: ok ? NAVY : RED });
  chrome.action.setBadgeTextColor?.({ color: '#ffffff' });
  chrome.action.setTitle({ title: `dropit: ${title}` });
  setTimeout(badge, 2500);
}

/** Resting state: nothing when set up, a red ! when this browser isn't joined to an account */
async function badge() {
  const { token } = await store.get();
  chrome.action.setBadgeText({ text: token ? '' : '!' });
  chrome.action.setBadgeBackgroundColor({ color: RED });
  chrome.action.setBadgeTextColor?.({ color: '#ffffff' });
  chrome.action.setTitle({ title: token ? t.actionTitle : t.unpairedTitle });
}
