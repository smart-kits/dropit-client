/**
 * Pure decisions, no browser APIs — so they can be tested in node (test/extension.test.mjs).
 *
 * What gets sent, with which metadata, under which menu item, and what an error means.
 */

// The service rejects metadata over 2 KB; stay a little under it.
export const META_BUDGET = 2000;
export const NOTE_MAX = 1000;           // bytes, as the service counts
const NOTES_KEPT = 5;
/** The notes to offer again: `add` first, each once, five of them */
export const keepNotes = (kept, add) => [...new Set([add, ...(Array.isArray(kept) ? kept : [])]
  .map((n) => (typeof n === 'string' ? n.trim() : '')).filter(Boolean))].slice(0, NOTES_KEPT);
export const TITLE_MAX = 200;           // characters
export const DESCRIPTION_MAX = 300;     // characters
export const FROM_URL_MAX = 1024;       // bytes; a longer source address is left out, not cut
export const FILES_MAX = 10;            // files sent together, the same in every client (text can go with them)
const GROUP_MAX = 16;                   // the most one batch can hold

const bytes = (s) => new TextEncoder().encode(s).length;
const metaBytes = (meta) => bytes(JSON.stringify(meta));
const isHttp = (url) => {
  try { return ['http:', 'https:'].includes(new URL(url).protocol); } catch { return false; }
};

/**
 * The service addresses to try, in order: the ones that worked before, then the built-in ones. A stored address counts only while it
 * is still built in (or is this machine, for development): one the product has left may one day belong to someone else, and every
 * request carries this browser's key.
 */
export function endpointList(stored, defaults) {
  const known = (e) => typeof e === 'string' && (defaults.includes(e) || /^http:\/\/(localhost|127\.0\.0\.1|\[::1\])(:\d+)?\/?$/.test(e));
  return [...new Set([...(Array.isArray(stored) ? stored.filter(known) : []), ...defaults])];
}

/** The longest a file may take to go out: a minute, and the time its bytes need on a very slow line (16 KB a second). Past that it is stuck */
export const fileTimeout = (size) => 60_000 + Math.ceil(size / 16);

/**
 * Run `tasks` (functions giving promises), at most `n` at a time, started in order. After one fails no new one starts; those on their
 * way finish, so what the service already took is known.
 * @returns {Promise<({ value: any } | { error: any } | undefined)[]>} by place; undefined: never started
 */
export async function pool(tasks, n) {
  const out = new Array(tasks.length).fill(undefined);
  let next = 0, stopped = false;
  const lane = async () => {
    while (!stopped && next < tasks.length) {
      const k = next++;
      try { out[k] = { value: await tasks[k]() }; } catch (error) { out[k] = { error }; stopped = true; }
    }
  };
  await Promise.all(Array.from({ length: Math.min(n, tasks.length) }, lane));
  return out;
}

/** Control characters and runs of whitespace (newlines included) become one space — as the service does */
export const squash = (s) => String(s ?? '').replace(/[\u0000-\u001f\u007f\s]+/g, ' ').trim();

/** Cut to `n` characters without splitting a surrogate pair; mark the cut with … */
export function clip(s, n) {
  const chars = Array.from(String(s ?? ''));
  if (chars.length <= n) return chars.join('');
  return n <= 0 ? '' : chars.slice(0, n - 1).join('').trimEnd() + '…';
}

/** "This page": its title and the description its author wrote */
export function pageMeta({ title, description } = {}) {
  const meta = {};
  const t = clip(squash(title), TITLE_MAX);
  const d = clip(squash(description), DESCRIPTION_MAX);
  if (t) meta.title = t;
  if (d) meta.description = d;
  return meta;
}

/** Where a selection or a file came from: the page's address and title, nothing else */
export function fromMeta(url, title) {
  if (!isHttp(url) || bytes(url) > FROM_URL_MAX) return null;
  const t = clip(squash(title), TITLE_MAX);
  return t ? { url, title: t } : { url };
}

/**
 * Make metadata fit the budget. Metadata never makes a send fail: the description gives way first,
 * then the titles, then the source; whatever is left is still valid. What the person wrote (`note`, at most NOTE_MAX) always stays.
 * @returns {object|null}
 */
export function fitMeta(input, limit = META_BUDGET) {
  if (!input) return null;
  const meta = structuredClone(input);
  for (const k of ['title', 'description']) if (!meta[k]) delete meta[k];
  if (meta.from && (!isHttp(meta.from.url) || bytes(meta.from.url) > FROM_URL_MAX)) delete meta.from;
  if (meta.from && !meta.from.title) delete meta.from.title;

  const fits = () => metaBytes(meta) <= limit;
  // Longest prefix of obj[key] that fits, by binary search over characters; gone if none does
  const shrink = (obj, key) => {
    const full = Array.from(obj[key]);
    let lo = 0, hi = full.length - 1;
    while (lo < hi) {
      const mid = Math.ceil((lo + hi) / 2);
      obj[key] = clip(full.join(''), mid);
      if (fits()) lo = mid; else hi = mid - 1;
    }
    if (lo > 0) obj[key] = clip(full.join(''), lo); else delete obj[key];
  };
  if (!fits() && meta.description) shrink(meta, 'description');
  if (!fits() && meta.title) shrink(meta, 'title');
  if (!fits() && meta.from?.title) shrink(meta.from, 'title');
  if (!fits()) delete meta.from;
  if (!fits()) for (const k of Object.keys(meta)) if (!['group', 'note', 'ask'].includes(k)) delete meta[k];
  return Object.keys(meta).length ? meta : null;
}

/** A lone http(s) address is a link; anything else is text */
export function kindOf(text) {
  return /^https?:\/\/\S+$/i.test(String(text ?? '').trim()) ? 'url' : 'text';
}

/**
 * A file name worth keeping, or null to let the service name it by time and type.
 * Content-Disposition wins; then the last path segment, if it has an extension.
 */
export function fileNameOf(url, disposition) {
  const header = String(disposition ?? '');
  const star = /filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)/.exec(header);
  const plain = /filename\s*=\s*"?([^";]+)"?/.exec(header);
  const decode = (s) => { try { return decodeURIComponent(s); } catch { return s; } };
  const clean = (s) => s.replace(/[\\/\0-\x1f]/g, '').trim();
  if (star) return clean(decode(star[1].trim())) || null;
  if (plain) return clean(plain[1]) || null;
  let path;
  try { path = new URL(url).pathname; } catch { return null; }
  const last = clean(decode(path.split('/').pop() ?? ''));
  return /\.[A-Za-z0-9]{1,8}$/.test(last) && last.length <= 200 ? last : null;
}

const HTTP = ['http://*/*', 'https://*/*'];
// A link worth sending as a file is one whose address ends in a file extension (query string allowed).
// Links to ordinary pages don't get the item, so nobody sends themselves an HTML file by accident.
export const FILE_EXT = ['pdf', 'zip', 'rar', '7z', 'gz', 'tgz', 'tar', 'dmg', 'pkg', 'exe', 'msi', 'apk', 'ipa',
  'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'key', 'pages', 'numbers', 'csv', 'txt', 'md', 'json', 'epub',
  'png', 'jpg', 'jpeg', 'gif', 'webp', 'avif', 'heic', 'svg',
  'mp4', 'mov', 'webm', 'mkv', 'm4v', 'mp3', 'm4a', 'wav', 'flac', 'ogg'];
const FILE_LINKS = FILE_EXT.flatMap((e) => [`*://*/*.${e}`, `*://*/*.${e}?*`]);

// Every context the page menu can show for; "Send this page" is offered in all of them
const PAGE_CONTEXTS = ['page', 'frame', 'selection', 'link', 'editable', 'image', 'video', 'audio'];

/**
 * Context menu items: one "dropit" entry, opening onto what fits where the user right-clicked —
 * the specific things first, "Send this page" always last. `title` is a key into the interface strings.
 * (Chrome's own PDF viewer shows no extension items at all; there the icon and the shortcut send the PDF.)
 */
export const MENUS = [
  { id: 'dropit', title: 'menuParent', contexts: PAGE_CONTEXTS },
  { id: 'selection', parentId: 'dropit', title: 'menuSelection', contexts: ['selection'] },
  // Image bytes: any source (http, data:, blob:) — the protocol is sorted out after the click
  { id: 'image', parentId: 'dropit', title: 'menuImage', contexts: ['image'] },
  { id: 'image-link', parentId: 'dropit', title: 'menuImageLink', contexts: ['image'], targetUrlPatterns: HTTP },
  // Streaming players use blob: sources with nothing to download: only a real file gets the file item
  { id: 'video', parentId: 'dropit', title: 'menuVideo', contexts: ['video'], targetUrlPatterns: HTTP },
  { id: 'audio', parentId: 'dropit', title: 'menuAudio', contexts: ['audio'], targetUrlPatterns: HTTP },
  { id: 'link', parentId: 'dropit', title: 'menuLink', contexts: ['link'] },
  { id: 'link-file', parentId: 'dropit', title: 'menuLinkFile', contexts: ['link'], targetUrlPatterns: FILE_LINKS },
  { id: 'page', parentId: 'dropit', title: 'menuPage', contexts: PAGE_CONTEXTS },
  // Right-clicking the toolbar icon: one item, no submenu
  { id: 'action-page', title: 'menuPageTop', contexts: ['action'] },
];

/** A PDF open in Chrome's viewer: sending "this page" sends the file */
export function isPdf(url, contentType) {
  if (contentType === 'application/pdf') return true;
  try { return /\.pdf$/i.test(new URL(url).pathname); } catch { return false; }
}

/** Batch markers for n things sent together, or null for one */
export function groupsFor(n, id = randomId()) {
  if (n > GROUP_MAX) throw Object.assign(new Error('batch too large'), { code: 'BATCH_TOO_LARGE' });
  if (n < 2) return Array.from({ length: n }, () => null);
  return Array.from({ length: n }, (_, k) => ({ id, i: k + 1, n }));
}

/**
 * A send that stopped part way leaves what did not go; sent again, those belong to the batch they were in: the same id, each in
 * the place it had, the count of the whole. `leftOver(groups, keys, rest)` is what to remember when the things at the places `rest` did
 * not go (several go at once, so they need not be the last ones); `keys` says which things are left (a file as itself, a text as its words), so a retry of something else is a new batch.
 * `resumeGroups(left, keys)` → the markers for those things, or null when what is there now is not what was left.
 */
export function leftOver(groups, keys, rest) {
  if (!groups[0] || !rest.length || rest.length >= groups.length) return null;
  return { id: groups[0].id, n: groups[0].n, places: rest.map((k) => groups[k].i), keys: rest.map((k) => keys[k]) };
}
export function resumeGroups(left, keys) {
  if (!left || left.keys.length !== keys.length || !keys.every((x, k) => x === left.keys[k])) return null;
  return keys.map((_, k) => ({ id: left.id, i: left.places[k], n: left.n }));
}

function randomId() {
  const a = new Uint8Array(12);
  crypto.getRandomValues(a);
  return Array.from(a, (b) => 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_'[b & 63]).join('');
}

/**
 * What Enter in the popup sends.
 * @param {{text: string, files: File[], fromSelection: boolean, page: {url, title, description}}} s
 */
export function intentOf({ text = '', files = [], fromSelection = false, page = {} }) {
  const body = text.trim() ? text : '';
  if (files.length) return { type: 'batch', text: body, files, from: body && fromSelection ? fromMeta(page.url, page.title) : null };
  if (body) return { type: 'text', kind: kindOf(body), from: fromSelection ? fromMeta(page.url, page.title) : null };
  if (/^file:/i.test(page.url ?? '')) return { type: 'local' };       // its address means nothing on another device, and a page can't be read from here
  return { type: page.url && isPdf(page.url, page.contentType) ? 'pdf' : 'page' };
}

/** "#71" or "#71–#73" */
export function seqRange(seqs) {
  const s = seqs.filter((n) => Number.isInteger(n));
  if (!s.length) return '';
  const lo = Math.min(...s), hi = Math.max(...s);
  return lo === hi ? `#${lo}` : `#${lo}–#${hi}`;
}

/** "5 MB", "1.5 MB" */
export const mb = (n) => {
  const v = n / 1048576;
  return `${Number.isInteger(v) ? v : v.toFixed(1)} MB`;
};

/** A file's size for people: "820 B", "14 KB", "2.3 MB" */
export function fileSize(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1048576) return `${Math.round(n / 1024)} KB`;
  return `${(n / 1048576).toFixed(1)} MB`;
}

/** A local "HH:MM" `seconds` from now */
const clock = (seconds, now) => {
  const d = new Date(now + seconds * 1000);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
};

/** A link the service gave, only if it is one to open: https, or http on this machine (a local service while developing). Anything else — javascript:, data:, file:, an app's own scheme — is dropped */
export const safeLink = (u) => {
  try {
    const x = new URL(String(u));
    return x.protocol === 'https:' || (x.protocol === 'http:' && /^(localhost|127\.0\.0\.1|\[::1\])$/.test(x.hostname)) ? x.href : null;
  } catch { return null; }
};

/**
 * A web address worth opening for something another of this person's devices sent: http or https, any host. Looser than
 * `safeLink` on purpose (that one is for addresses the service gives, which are https); what a device sent is only ever
 * a page to open, so `javascript:`, `data:`, `file:`, `chrome:`, an app's own scheme and anything that isn't an address are dropped.
 */
export const openableLink = (u) => {
  try {
    const x = new URL(String(u).trim());
    return x.protocol === 'https:' || x.protocol === 'http:' ? x.href : null;
  } catch { return null; }
};

/** The host of a web address, without "www." — what is shown instead of a long link; '' when it is not an address */
export const hostOf = (u) => {
  try { return new URL(String(u)).hostname.replace(/^www\./, ''); } catch { return ''; }
};

/** The public plans answer says paying is not on offer right now: no way to Paid is shown. Unknown (no answer) is not "off". */
export const paymentsOff = (plans) => plans?.payments?.open === false;

/**
 * The upgrade link of a limit error, ready to open (the plans page): a safe link, tagged with where it was opened (`src=ext`).
 * Null when there is none to open — no link was given, or the limit is the hourly one (waiting is the way past it).
 */
export const upgradeLink = (data) => {
  if (data?.window === 'hour') return null;
  const url = safeLink(data?.upgrade_url);
  if (!url) return null;
  const h = url.indexOf('#');                     // src goes before a #fragment: after it, it would be part of the fragment
  let base = h < 0 ? url : url.slice(0, h);
  // Always the plans page, never straight to a checkout: a `buy=` the link carried is taken off
  base = base.replace(/&buy=[^&]*/, '').replace(/\?buy=[^&]*&?/, '?').replace(/\?$/, '');
  return `${base}${base.includes('?') ? '&' : '?'}src=ext${h < 0 ? '' : url.slice(h)}`;
};

/**
 * What to say under "device limit reached" on the join screen: how a slot comes back (always), and the paid way
 * (only when the service gave an upgrade link, so never for a paid account or while payments are off).
 * `paidDevices`: the paid plan's device count when known; no number is written without it.
 * @returns {{ text: string, url: string|null, link: string|null }}
 */
export function deviceFullHelp(data, paidDevices, t) {
  const url = upgradeLink(data);
  const n = Number.isInteger(paidDevices) && paidDevices > 0 ? paidDevices : null;
  return { text: url ? `${t.deviceFullRemove} ${t.deviceFullOr(n)}` : t.deviceFullRemove, url, link: url ? t.upgradeFor('devices') : null };
}

/** The sentence for an error answer from the service. Numbers come from the answer, never from here. */
export function errorText(code, data = {}, status, t, now = Date.now()) {
  if (code === 'PAYLOAD_TOO_LARGE' && data.field === 'size' && data.limit) return t.tooLarge(mb(data.limit));
  if (code === 'PAYLOAD_TOO_LARGE' && data.field === 'raw' && data.limit) return t.tooLargeText(mb(data.limit));
  if (code === 'RATE_LIMITED' && data.window === 'day') {
    // Today's uploads or downloads (their own daily limits) say so; today's sends have no field
    const back = clock(data.retry_after ?? 0, now);
    return data.field === 'uploads' ? t.rateDayUploads(back) : data.field === 'downloads' ? t.rateDayDownloads(back)
      : data.field === 'pairings' ? t.rateDayPairings(back) : t.rateDay(back);
  }
  if (code === 'RATE_LIMITED' && data.window === 'hour') return t.rateHour;
  if (code === 'SIGNUP_LIMITED' && Number.isFinite(data.retry_after) && Number.isFinite(data.limit)) return t.signupLimitedAt(clock(data.retry_after, now), data.limit);
  // When the service says when the oldest item expires, so does this: waiting has an end
  const frees = Number.isFinite(data.frees_in) ? t.span(data.frees_in) : null;
  if (code === 'QUOTA_EXCEEDED' && data.field === 'items') return frees ? t.quotaItemsIn(frees) : t.quotaItems;
  if (code === 'QUOTA_EXCEEDED' && data.field === 'bytes') return frees ? t.quotaBytesIn(frees) : t.quotaBytes;
  if (code === 'GLOBAL_CIRCUIT_OPEN' && data.scope === 'free') return t.freeFull;      // only what Free shares is used up
  if (code === 'DEVICE_REVOKED' && data.reason === 'replaced') return t.revokedReplaced;
  return t.errors[code] ?? t.httpFailed(status);
}

/**
 * One line after a send, when a free account is close to its daily limit: how many are left, or that this was the last one, and when the
 * count starts over. The service gives the numbers (`near`) only then; null the rest of the time.
 */
export function nearLine(near, tt, now = Date.now()) {
  const { items_today: today, items_per_day: per, retry_after: wait } = near ?? {};
  if (!Number.isFinite(today) || !(per > 0) || !Number.isFinite(wait)) return null;
  const left = Math.max(0, per - today), time = clock(wait, now);
  return left ? tt.nearLeft(left, time) : tt.nearNone(per, time);
}

/** A link the service gave, tagged with the limit it stands for (`why`): the one already in it is replaced */
const withWhy = (url, why) => (/[?&]why=/.test(url) ? url.replace(/([?&]why=)[^&#]*/, `$1${why}`) : `${url}${url.includes('?') ? '&' : '?'}why=${why}`);

/**
 * What to say when a received file can't be fetched any more (it expired, or was removed), and the way past it.
 * A free account that the service gave an upgrade link (so Paid is on offer) hears how long each plan keeps items, with
 * the link tagged as a retention limit exactly as a limit answer from the service would carry it; any other account, and
 * any account when a number is not known, gets the plain sentence and no link. Nothing is written that was not given.
 * `account`: the account line (`upgrade_url`); `freeDays` / `paidDays`: each plan's retention in days, null when not known.
 * @returns {{ message: string, data: { upgrade_url: string, why: 'kept' } | null }}
 */
export function goneWall(account, freeDays, paidDays, t) {
  const plain = { message: t.recvGone, data: null };
  const given = safeLink(account?.upgrade_url);
  if (!given || !(freeDays > 0) || !(paidDays > freeDays)) return plain;
  const link = withWhy(given, 'kept');
  if (!upgradeLink({ upgrade_url: link })) return plain;
  return { message: t.recvGoneKept(freeDays, paidDays), data: { upgrade_url: link, why: 'kept' } };
}

/**
 * A file over this account's one-file limit, found before sending anything. When the Paid plan's limit would take it
 * (and the service gave this account an upgrade link — free accounts only), the sentence says so and the error carries
 * that link tagged as a file-size limit, exactly as the service's own answer would. Otherwise it is the plain sentence:
 * no link, no number the service did not give.
 * `account`: the account line (`upgrade_url`); `paidMB`: the Paid plan's one-file limit in MB, null when not known.
 * @returns {{ message: string, data: { upgrade_url: string, why: 'file_size' } | null }}
 */
export function fileSizeWall(account, size, paidMB, limit, t) {
  const plain = { message: t.tooLarge(mb(limit)), data: null };
  const given = safeLink(account?.upgrade_url);
  if (!given || !Number.isFinite(size) || !(paidMB > 0) || size > paidMB * 1048576) return plain;
  const link = withWhy(given, 'file_size');
  if (!upgradeLink({ upgrade_url: link })) return plain;
  return { message: t.tooLargeFree(mb(limit), `${paidMB} MB`), data: { upgrade_url: link, why: 'file_size' } };
}
