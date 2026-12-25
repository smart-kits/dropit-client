/**
 * Functions run inside the page with chrome.scripting.executeScript. Each one is serialized on its own,
 * so it must not use anything outside its own body.
 *
 * Reading bytes from inside the page is the first choice for images and files: the request goes out
 * as the page (its origin, its referrer, its cache), which most image hosts accept. The extension asks
 * for access to a site only when that fails.
 */

/** This page's title and the description its author wrote */
export function readPage() {
  const meta = (sel) => document.querySelector(sel)?.getAttribute('content')?.trim() || '';
  return {
    url: location.href,
    contentType: document.contentType,     // application/pdf in Chrome's PDF viewer
    title: document.title.trim() || meta('meta[property="og:title"]'),
    description: meta('meta[name="description"]') || meta('meta[property="og:description"]')
      || meta('meta[name="twitter:description"]'),
  };
}

/** The selected text with its line breaks (a text field keeps its own selection) */
export function readSelection() {
  const el = document.activeElement;
  const field = el && (el.tagName === 'TEXTAREA'
    || (el.tagName === 'INPUT' && /^(text|search|url|email|tel)$/i.test(el.type)));
  if (field && el.selectionEnd > el.selectionStart) return el.value.slice(el.selectionStart, el.selectionEnd);
  return String(globalThis.getSelection?.() ?? '');
}

/**
 * Download `url` as the page and keep it here until fetchChunk has read it.
 * Stops as soon as it is larger than `limit` bytes, so an oversized video is never fully downloaded.
 * @returns {{id, size, type, disposition} | {error: 'http'|'large'|'network', status?, size?, message?}}
 */
export async function fetchStart(url, limit) {
  try {
    // A connection dropped on the way (a flaky proxy) is tried twice more, the last time past the cache,
    // before giving up — giving up here means asking the user for access to the site
    let res;
    for (const [wait, cache] of [[0, 'default'], [400, 'default'], [1200, 'reload']]) {
      if (wait) await new Promise((r) => setTimeout(r, wait));
      try { res = await fetch(url, { cache }); break; } catch (err) { if (cache === 'reload') throw err; }
    }
    if (!res.ok) return { error: 'http', status: res.status };
    const declared = Number(res.headers.get('content-length') || 0);
    if (limit && declared > limit) {
      res.body?.cancel();
      return { error: 'large', size: declared };
    }
    const reader = res.body.getReader();
    const parts = [];
    let size = 0;
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      size += value.length;
      if (limit && size > limit) {
        reader.cancel();
        return { error: 'large', size };
      }
      parts.push(value);
    }
    const type = (res.headers.get('content-type') || '').split(';')[0].trim();
    const id = crypto.randomUUID();
    (globalThis.__dropitFiles ??= new Map()).set(id, new Blob(parts, { type }));
    return { id, size, type, disposition: res.headers.get('content-disposition') };
  } catch (err) {
    return { error: 'network', message: String(err?.message ?? err) };
  }
}

/** Bytes [start, end) of a downloaded file, as base64 (messages to the extension carry text only) */
export async function fetchChunk(id, start, end) {
  const blob = globalThis.__dropitFiles?.get(id);
  if (!blob) return null;
  const bytes = new Uint8Array(await blob.slice(start, end).arrayBuffer());
  let s = '';
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
}

export function fetchDrop(id) {
  globalThis.__dropitFiles?.delete(id);
}

/**
 * Say how a right-click or shortcut send went, on the page itself: the toolbar badge is easy to miss,
 * and invisible when the icon isn't pinned. A shadow root keeps the page's styles out of it.
 * @param {string} text
 * @param {boolean} failed red, stays longer
 * @param {{text: string, url: string}|null} link a way on from the message (the way past a limit the paid plan lifts): clickable, stays longer still
 */
export function showToast(text, failed, link = null, ms = 1800) {
  const ID = 'dropit-toast-host';
  document.getElementById(ID)?.remove();
  const host = document.createElement('div');
  host.id = ID;
  const root = host.attachShadow({ mode: 'closed' });
  const dark = matchMedia('(prefers-color-scheme: dark)').matches;
  const ink = dark ? '#e9eaec' : '#15171c';
  const paper = dark ? '#1b1e24' : '#ffffff';
  const red = dark ? '#ff6b78' : '#c8102e';
  // At the top, where the eye already is after right-clicking; a full-width row centres it (a box at left: 50%
  // would only get half the width and wrap early)
  const row = document.createElement('div');
  Object.assign(row.style, {
    position: 'fixed', left: '0', right: '0', top: `${(globalThis.__dropitHold?.bottom() ?? 4) + 12}px`, zIndex: '2147483647',
    display: 'flex', justifyContent: 'center', padding: '0 16px', pointerEvents: 'none',
  });
  const box = document.createElement('div');
  box.setAttribute('role', failed ? 'alert' : 'status');
  box.textContent = text;
  if (link?.url) {
    const a = document.createElement('a');
    a.textContent = link.text;
    a.href = link.url;
    a.target = '_blank';
    a.rel = 'noopener';
    Object.assign(a.style, { display: 'block', marginTop: '4px', color: 'inherit', font: 'inherit', fontWeight: '600', textDecoration: 'underline' });
    box.append(a);
  }
  Object.assign(box.style, {
    maxWidth: '480px', pointerEvents: link?.url ? 'auto' : 'none', transform: 'translateY(-8px)', opacity: '0', transition: 'opacity .2s, transform .3s',
    padding: '10px 16px', borderRadius: '6px', font: `${failed ? 600 : 400} 14px/1.45 -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif`,
    background: failed ? paper : ink, color: failed ? red : paper, border: failed ? `2px solid ${red}` : '0',
    boxShadow: '0 1px 2px rgba(21, 23, 28, .06), 0 4px 14px rgba(21, 23, 28, .12)', overflowWrap: 'anywhere',
  });
  row.append(box);
  root.append(row);
  (document.body ?? document.documentElement).append(host);
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (still) box.style.transition = 'none';
  requestAnimationFrame(() => { box.style.opacity = '1'; box.style.transform = 'none'; });
  setTimeout(() => {
    box.style.opacity = '0';
    setTimeout(() => host.remove(), still ? 0 : 300);
  }, link?.url ? 9000 : failed ? 5000 : ms);
  return true;
}

/**
 * The moment between the click and the send, over the page: what is about to go, and a mark to write a note beside it. Nothing on the
 * page stops for it, it takes no focus, and it always ends in the send, by itself. Writing (in the same place) stops the clock.
 * The promise is over when it is: executeScript hands its value to the extension, so what is written never passes through the page.
 * @param {string} what what is about to go, in a few words
 * @param {number} ms how long it stays when it is left alone
 * @param {string[]} before notes written before, newest first
 * @param {object} s the words on it, and `max`: the longest note, in bytes
 * @returns {Promise<{note: string|null}>}
 */
export function holdNote(what, ms, before, s) {
  globalThis.__dropitHold?.go();                    // another one still there: that one goes now
  const host = document.createElement('div');
  host.id = 'dropit-hold-host';
  const root = host.attachShadow({ mode: 'closed' });
  const dark = matchMedia('(prefers-color-scheme: dark)').matches;
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const c = dark ? { paper: '#1b1e24', ink: '#e9eaec', dim: '#a3a8b0', line: '#30353e', navy: '#7aa2f0', wash: '#262b35', red: '#ff6b78' }
    : { paper: '#ffffff', ink: '#15171c', dim: '#595e67', line: '#d3d8df', navy: '#1f4e9e', wash: '#eaf0fb', red: '#c8102e' };
  const el = (tag, style, props = {}) => { const e = Object.assign(document.createElement(tag), props); Object.assign(e.style, style); return e; };
  const font = (w = 400, px = 14) => `${w} ${px}px/1.45 -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif`;
  // A click the page made up is not the person's
  const pressed = (f) => (e) => { if (e.isTrusted) f(); };
  const button = (label, f, more = {}) => el('button', {
    all: 'unset', boxSizing: 'border-box', minHeight: '36px', padding: '7px 12px', borderRadius: '8px', color: c.navy, font: font(600), cursor: 'pointer', whiteSpace: 'nowrap', ...more,
  }, { type: 'button', textContent: label, onclick: pressed(f) });
  const NOTE = 'M5.5 4h13A2.5 2.5 0 0 1 21 6.5v8a2.5 2.5 0 0 1-2.5 2.5H12l-4.5 3.6V17h-2A2.5 2.5 0 0 1 3 14.5v-8A2.5 2.5 0 0 1 5.5 4zM12 7.4v6.2M8.9 10.5h6.2';
  const PLANE = 'M21.5 2.5 10.5 13.5M21.5 2.5l-6.5 19-4.5-8.5-8.5-4.5 19.5-6Z';
  const mark = (size, d = NOTE) => {
    const ns = 'http://www.w3.org/2000/svg', svg = document.createElementNS(ns, 'svg');
    for (const [k, v] of Object.entries({ viewBox: '0 0 24 24', width: size, height: size, fill: 'none', stroke: 'currentColor', 'stroke-width': 1.9, 'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true' })) svg.setAttribute(k, v);
    const path = document.createElementNS(ns, 'path');
    path.setAttribute('d', d);
    svg.append(path);
    svg.style.display = 'block';
    return svg;
  };
  // What there is to do here, the note and then its send, is a mark; its words are for a pointer that rests on it and for a screen reader
  const markButton = (d, says, f, more = {}) => {
    const b = button('', f, { padding: '7px 9px', ...more });
    b.append(mark(22, d));
    b.title = says;
    b.setAttribute('aria-label', says);
    return b;
  };
  const row = el('div', { position: 'fixed', left: '0', right: '0', top: '16px', zIndex: '2147483647', display: 'flex', justifyContent: 'center', padding: '0 16px', pointerEvents: 'none' });
  const box = el('div', {
    boxSizing: 'border-box', position: 'relative', overflow: 'hidden', width: '440px', maxWidth: '100%', pointerEvents: 'auto', padding: '8px 8px 10px 16px', borderRadius: '10px', background: c.paper, color: c.ink,
    font: font(), border: `1px solid ${c.line}`, boxShadow: '0 1px 2px rgba(21, 23, 28, .06), 0 6px 24px rgba(21, 23, 28, .18)', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '4px 6px',
  });
  const bar = el('i', { position: 'absolute', left: '0', right: '0', bottom: '0', height: '3px', background: c.navy, transformOrigin: 'left', display: 'block' });
  root.append(el('style', {}, { textContent: `button:hover { background: ${c.wash} !important; } button.go:hover { filter: brightness(${dark ? 1.25 : 0.95}); } :focus-visible { outline: 2px solid ${c.navy} !important; outline-offset: 2px; } textarea:focus-visible { outline-width: 1px !important; outline-offset: -1px; }` }), row);
  row.append(box);

  return new Promise((resolve) => {
    let until = 0, field = null, timer = 0, over = false, kept = '';
    const latest = performance.now() + 10_000;                                    // moving about on it gives more time, not for ever
    const end = (value) => {
      if (over) return;
      over = true;
      clearInterval(timer);
      for (const k of ['keydown', 'keyup', 'keypress']) removeEventListener(k, keys, true);
      host.remove();
      if (globalThis.__dropitHold === self) delete globalThis.__dropitHold;
      resolve(value);
    };
    const long = (words) => new TextEncoder().encode(words.trim()).length > s.max;
    const go = (note = field?.value ?? kept) => end({ note: long(note) ? null : note.trim() || null });
    const tick = () => {
      if (!host.isConnected) return go();                                         // the page took it out: the send is not lost with it
      const left = until - performance.now();
      if (!field) bar.style.transform = `scaleX(${Math.max(0, Math.min(1, left / ms))})`;
      if (left <= 0) go(field ? '' : kept);
    };
    // Keys pressed in it are not the page's shortcuts (a video page pauses on "k")
    const keys = (e) => {
      if (e.target !== host) return;
      e.stopPropagation();
      if (e.type !== 'keydown' || !e.isTrusted || !field) return;
      if (e.key === 'Escape') { e.preventDefault(); rest(); }
      if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && e.keyCode !== 229 && root.activeElement === field) { e.preventDefault(); send(field.value); }
    };
    const problem = el('span', { flex: '1 0 100%', color: c.red, font: font(400, 13) }, { role: 'alert' });
    const send = (words) => {
      if (long(words)) { problem.textContent = s.tooLong; box.append(problem); return; }
      go(words);
    };
    const label = (text, color = c.ink) => el('span', { overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', color }, { textContent: text });
    const rest = () => {
      kept = field?.value.trim() ?? '';                                            // put away with Esc: what was written goes along, and is seen to
      field = null;
      until = performance.now() + ms;
      const words = el('span', { flex: '1 1 0', minWidth: '0', display: 'flex', gap: '8px' }, { role: 'status' });
      words.append(el('b', { fontWeight: '600', whiteSpace: 'nowrap' }, { textContent: s.title }), label(kept ? (long(kept) ? s.tooLong : `${s.kept}${kept}`) : what, long(kept) ? c.red : c.dim));
      const add = markButton(NOTE, s.add, write);
      Object.assign(box.style, { padding: '8px 8px 10px 16px', gap: '4px 6px' });
      box.replaceChildren(words, add, ...(still ? [] : [bar]));
    };
    const write = () => {
      if (field) return field.focus();
      until = performance.now() + 600_000;
      field = el('textarea', { all: 'unset', boxSizing: 'border-box', flex: '1 0 100%', minHeight: '58px', maxHeight: '140px', padding: '7px 10px', border: `1px solid ${c.line}`, borderRadius: '8px', overflowY: 'auto',
        whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', color: c.ink, font: font(400, 15) }, { placeholder: s.hint, rows: 2, value: kept, oninput: () => problem.remove() });
      field.setAttribute('aria-label', `${s.hint} · ${s.beside}`);
      const head = el('span', { flex: '1 1 100%', minWidth: '0', display: 'flex', alignItems: 'center', gap: '8px', padding: '4px 0 2px', color: c.navy });
      head.append(mark(18), label(s.beside, c.dim));
      const foot = el('span', { flex: '1 0 100%', minWidth: '0', display: 'flex', alignItems: 'center', gap: '6px' });
      const f = field, sure = markButton(PLANE, s.send, () => send(f.value), { background: c.wash, flex: 'none', marginLeft: 'auto' });
      sure.className = 'go';
      const chips = before.slice(0, 2).map((w) => Object.assign(button(w, () => go(w), { flex: '0 1 auto', minWidth: '0', overflow: 'hidden', textOverflow: 'ellipsis', background: c.wash, font: font(400, 13), minHeight: '32px', padding: '6px 12px' }), { title: w }));
      Object.assign(box.style, { padding: '8px 12px 12px', gap: '8px' });
      foot.append(...chips, sure);
      box.replaceChildren(head, field, foot);
      field.focus();
    };
    const self = globalThis.__dropitHold = { go: () => go(), write, bottom: () => box.getBoundingClientRect().bottom };
    // On its way to a button: a little more time
    box.onpointermove = (e) => { if (!field && (e.movementX || e.movementY)) until = Math.min(latest, Math.max(until, performance.now() + 1500)); };
    for (const k of ['keydown', 'keyup', 'keypress']) addEventListener(k, keys, true);
    // Over something that fills the screen, as a player does: only what is inside that can be pressed (a bare <video> holds nothing: there it is only seen)
    const full = document.fullscreenElement;
    (full && !/^(video|iframe|img|canvas|object|embed)$/i.test(full.tagName) ? full : document.body ?? document.documentElement).append(host);
    try {
      host.popover = 'manual';
      Object.assign(host.style, { all: 'unset', display: 'block' });
      host.showPopover();
    } catch { /* shown as an ordinary part of the page */ }
    rest();
    timer = setInterval(tick, still ? 200 : 33);
  });
}

/** The shortcut pressed again while a send is waiting: the place to write opens. False when nothing is waiting */
export function holdWrite() {
  if (!globalThis.__dropitHold) return false;
  globalThis.__dropitHold.write();
  return true;
}
