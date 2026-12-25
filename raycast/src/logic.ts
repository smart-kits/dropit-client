/**
 * Everything that can be decided without Raycast, the network or the disk, so it is tested with plain Node (test/logic.test.mjs).
 */

export type Kind = "text" | "url" | "file";
export type Group = { id: string; i: number; n: number };
export type Entry = {
  seq: number;
  kind: Kind;
  label: string;
  /** A file's whole name, where the label had to be cut */
  name?: string;
  /** The whole text, or the link's address; a file has none */
  text?: string;
  host?: string;
  mime?: string;
  bytes?: number;
  /** The device it came from (an id), and when that device sent it */
  from: string | null;
  sent: number;
  group?: Group;
};
export type RawItem = {
  seq?: unknown;
  kind?: unknown;
  raw?: unknown;
  device_id?: unknown;
  created_at?: unknown;
  bytes?: unknown;
  url?: unknown;
  meta?: {
    title?: unknown;
    filename?: unknown;
    mime?: unknown;
    group?: { id?: unknown; i?: unknown; n?: unknown };
  } | null;
};
export type Near = { items_today?: number; items_per_day?: number; retry_after?: number };
type Details = Record<string, unknown>;

export const FILES_MAX = 10;
export const RECEIVED_MAX = 100;
export const RECEIVED_DAYS = 7;
const DAY_MS = 86_400_000;

// ── What is sent ──

/** A lone http(s) address is a link; anything else is text */
export const kindOf = (text: string): "url" | "text" => (/^https?:\/\/\S+$/i.test(text.trim()) ? "url" : "text");

/** The code in what was typed or pasted: the code itself, however it is spaced or cased, or the link that holds it */
export function codeIn(typed: string): string {
  const s = typed.trim();
  let code = /[?&]pair=([^&#\s]+)/i.exec(s)?.[1] ?? s;
  try {
    code = decodeURIComponent(code);
  } catch {
    /* as it is */
  }
  return code
    .replace(/[\s-]+/g, "")
    .toUpperCase()
    .slice(0, 32);
}

/** Things sent together carry the same number and their place in it; one thing alone carries none */
export const groupOf = (id: string, i: number, n: number): Group | null => (n > 1 ? { id, i: i + 1, n } : null);

/** A file's path from what the system gives: a plain path, or a file:// address */
export function pathOf(given: string): string {
  if (!/^file:\/\//i.test(given)) return given;
  try {
    return decodeURIComponent(new URL(given).pathname);
  } catch {
    return given;
  }
}

/**
 * What a copy means: a copied file or picture, or its text. Copying a file also puts its name on the clipboard as text, so the
 * file wins when the text says nothing more than that; a copied table comes with a picture of itself, and there the words win.
 */
export function clipOf(clip: { text?: string; file?: string }): { file: string } | { text: string } | null {
  const text = clip.text?.trim() ? clip.text : null;
  const file = clip.file ? pathOf(clip.file) : null;
  const name = file?.split("/").pop();
  if (file && (!text || pathOf(text.trim()) === file || text.trim() === name)) return { file };
  return text ? { text } : null;
}

/** "#71" or "#71–#73" */
export function seqRange(seqs: (number | undefined)[]): string {
  const s = seqs.filter((n): n is number => Number.isInteger(n));
  if (!s.length) return "";
  const lo = Math.min(...s);
  const hi = Math.max(...s);
  return lo === hi ? `#${lo}` : `#${lo}–#${hi}`;
}

// ── What was received ──

const squash = (s: unknown) =>
  String(s ?? "")
    // eslint-disable-next-line no-control-regex
    .replace(/[\u0000-\u001f\u007f\s]+/g, " ")
    .trim();
const clip = (s: string, n: number) => {
  const c = Array.from(s);
  return c.length > n ? `${c.slice(0, n).join("")}…` : s;
};

/** An address worth opening for something another device sent: http or https only, never an app's own scheme or a script */
export function webLink(u: unknown): string | null {
  try {
    const x = new URL(String(u).trim());
    return x.protocol === "https:" || x.protocol === "http:" ? x.href : null;
  } catch {
    return null;
  }
}

/** A link the service gave: https, or this computer (a local service while developing) */
export function serviceLink(u: unknown): string | null {
  try {
    const x = new URL(String(u));
    const local = /^(localhost|127\.0\.0\.1|\[::1\])$/.test(x.hostname);
    return x.protocol === "https:" || (x.protocol === "http:" && local) ? x.href : null;
  } catch {
    return null;
  }
}

const hostOf = (u: string) => new URL(u).hostname.replace(/^www\./, "");

export function entryOf(item: RawItem, now = Date.now()): Entry {
  const raw = typeof item.raw === "string" ? item.raw : "";
  const g = item.meta?.group;
  const group =
    typeof g?.id === "string" && g.id && g.id.length <= 64 && Number.isInteger(g.i) && Number.isInteger(g.n)
      ? { id: g.id, i: g.i as number, n: g.n as number }
      : undefined;
  const base = {
    seq: item.seq as number,
    from: typeof item.device_id === "string" ? item.device_id : null,
    sent: Number.isFinite(item.created_at) ? (item.created_at as number) : now,
    ...(group ? { group } : {}),
  };
  if (item.kind === "image" || item.kind === "video" || item.kind === "file") {
    const whole = squash(item.meta?.filename);
    const named = clip(whole, 160);
    return {
      ...base,
      kind: "file",
      label: named || (item.kind === "image" ? "Image" : item.kind === "video" ? "Video" : "File"),
      ...(named !== whole ? { name: whole.slice(0, 1024) } : {}),
      mime: typeof item.meta?.mime === "string" ? item.meta.mime.slice(0, 128) : item.kind === "image" ? "image/*" : "",
      ...(Number.isFinite(item.bytes) ? { bytes: item.bytes as number } : {}),
    };
  }
  const link = item.kind === "url" ? webLink(raw) : null;
  if (link) {
    const host = hostOf(link);
    return { ...base, kind: "url", label: clip(squash(item.meta?.title) || link, 160), host, text: link };
  }
  return { ...base, kind: "text", label: clip(squash(raw), 160) || "(empty)", text: raw };
}

/** The list after taking in a page: only other devices' items, none twice, newest first, nothing past a week or a hundred */
export function merge(list: Entry[], items: RawItem[], selfId: string, now = Date.now()): Entry[] {
  const kept = list.filter((e) => now - e.sent < RECEIVED_DAYS * DAY_MS);
  const have = new Set(kept.map((e) => e.seq));
  const add = items
    .filter((i) => Number.isInteger(i?.seq) && i.device_id !== selfId && !have.has(i.seq as number))
    .map((i) => entryOf(i, now));
  return [...add, ...kept].sort((a, b) => b.seq - a.seq).slice(0, RECEIVED_MAX);
}

/** Text from another device inside a code block no text can close, so none of it is drawn as Markdown (a picture there would be fetched) */
export function asCode(text: string): string {
  const longest = Math.max(2, ...(text.match(/`+/g) ?? []).map((run) => run.length));
  const fence = "`".repeat(longest + 1);
  return `${fence}text\n${text}\n${fence}`;
}

/** A received file's name, safe to write: no path, no control characters, no leading dot, not too long, the extension kept */
export function safeName(name: string): string {
  const clean = Array.from(name)
    .map((c) => (c < " " || c === "\u007f" || "/\\:".includes(c) ? "_" : c))
    .join("")
    .replace(/^\.+/, "_")
    .trim();
  if (!clean) return "file";
  const ext = /\.[A-Za-z0-9]{1,8}$/.exec(clean)?.[0] ?? "";
  const stem = Array.from(clean.slice(0, clean.length - ext.length));
  while (
    stem.length > 1 &&
    (stem.length + ext.length > 120 || new TextEncoder().encode(stem.join("") + ext).length > 200)
  )
    stem.pop();
  return stem.join("") + ext;
}

/** "name.pdf", then "name 2.pdf", "name 3.pdf" … */
export function numbered(name: string, k: number): string {
  if (k < 2) return name;
  const ext = /\.[A-Za-z0-9]{1,8}$/.exec(name)?.[0] ?? "";
  return `${name.slice(0, name.length - ext.length)} ${k}${ext}`;
}

export function fileSize(n: number): string {
  if (n < 1024) return `${n} B`;
  if (n < 1_048_576) return `${Math.round(n / 1024)} KB`;
  return `${(n / 1_048_576).toFixed(1)} MB`;
}

// ── What is said ──

const mb = (n: number) => {
  const v = n / 1_048_576;
  return `${Number.isInteger(v) ? v : v.toFixed(1)} MB`;
};
const clock = (seconds: number, now: number) => {
  const d = new Date(now + seconds * 1000);
  return `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
};
const span = (sec: number) => {
  const hours = Math.ceil(sec / 3600);
  if (hours <= 1) return "within the hour";
  return hours < 48 ? `in about ${hours} hours` : `in about ${Math.ceil(sec / 86_400)} days`;
};

const ERRORS: Record<string, string> = {
  INVALID_TOKEN: "This Mac is no longer joined. Join again with a pairing code",
  DEVICE_REVOKED: "This Mac was removed from the account. Join again with a pairing code",
  SCOPE_INSUFFICIENT: "This Mac can only send",
  DEVICE_LIMIT_REACHED: "Every device slot is in use. Remove a device you no longer use, then join again",
  PAIRING_CODE_INVALID: "This pairing code is wrong or already used. Make a new one on the other device",
  PAIRING_CODE_EXPIRED: "This pairing code expired. Make a new one on the other device",
  PAIRING_LIMITED: "Too many wrong codes from this network today. Try again tomorrow",
  RATE_LIMITED: "Sending too fast. Try again in a moment",
  QUOTA_EXCEEDED: "Your space is full. It frees up as old items expire",
  PAYLOAD_TOO_LARGE: "Too large to send",
  GLOBAL_CIRCUIT_OPEN: "Dropit is not taking new items right now. Try again later",
  BLOB_UNAVAILABLE: "Files can't be sent right now. Try again later",
  TARGET_UNAVAILABLE: "The chosen devices are no longer available",
  ITEM_EXPIRED: "This has expired and is no longer available",
  NOT_FOUND: "This is no longer available",
  SCHEMA_OUTDATED: "Dropit is being updated. Try again in a few minutes",
  INTERNAL: "Dropit had a problem. Try again in a moment",
};

/** The sentence for an answer that said no. Its numbers come from the answer, never from here */
export function errorText(code: string | undefined, data: Details, status: number, now = Date.now()): string {
  const num = (k: string) => (Number.isFinite(data[k]) ? (data[k] as number) : null);
  const limit = num("limit");
  if (code === "PAYLOAD_TOO_LARGE" && limit) return `Over the ${mb(limit)} limit for one item`;
  if (code === "RATE_LIMITED" && data.window === "day") {
    const back = clock(num("retry_after") ?? 0, now);
    if (data.field === "uploads") return `Today's file uploads are used up. Back at ${back}`;
    if (data.field === "downloads") return `Today's downloads are used up. Back at ${back}`;
    if (data.field === "pairings") return `This account has added as many devices as it can today. Try again after ${back}`;
    return `Today's items are used up. Back at ${back}`;
  }
  if (code === "RATE_LIMITED" && data.window === "hour") return "Sending too fast. Try again within the hour";
  if (code === "QUOTA_EXCEEDED") {
    const full = data.field === "items" ? "Too many items are waiting" : "Your space is full";
    const frees = num("frees_in");
    return frees === null ? `${full}. Room frees up as old items expire` : `${full}. The oldest expires ${span(frees)}`;
  }
  if (code === "GLOBAL_CIRCUIT_OPEN" && data.scope === "free")
    return "Free is at capacity right now. Try again later; Paid isn't affected";
  return ERRORS[code ?? ""] ?? `The request failed (HTTP ${status})`;
}

/** Close to a free account's daily limit: how many are left. The service sends the numbers only then */
export function nearLine(near: Near | undefined, now = Date.now()): string | null {
  const { items_today: today, items_per_day: per, retry_after: wait } = near ?? {};
  if (!Number.isFinite(today) || !per || !Number.isFinite(wait)) return null;
  const left = Math.max(0, per - (today as number));
  const at = clock(wait as number, now);
  return left ? `${left} left today, resets at ${at}` : `That was today's last, resets at ${at}`;
}

/** The service's own page for a limit that a paid plan lifts, or null when it gave none */
export function upgradeLink(data: Details): string | null {
  if (data.window === "hour") return null;
  const url = serviceLink(data.upgrade_url);
  return url ? `${url}${url.includes("?") ? "&" : "?"}src=raycast` : null;
}
