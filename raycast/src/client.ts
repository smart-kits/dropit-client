/**
 * Talking to dropit: joining, sending, fetching. No Raycast in here, so test/client.test.mjs runs it against a local server.
 */
import { execFileSync } from "node:child_process";
import { createHash, randomBytes, randomUUID } from "node:crypto";
import { createWriteStream, openAsBlob } from "node:fs";
import { mkdir, rm, stat } from "node:fs/promises";
import os from "node:os";
import { basename, extname, join } from "node:path";
import { Readable } from "node:stream";
import { pipeline } from "node:stream/promises";
import {
  errorText,
  groupOf,
  kindOf,
  merge,
  numbered,
  safeName,
  serviceLink,
  upgradeLink,
  type Entry,
  type Group,
  type Near,
  type RawItem,
} from "./logic";

export const SERVICE = "https://dropit.smart-kits.xyz";
const SOURCE = "raycast";
const JSON_MS = 30_000;
const DOWNLOAD_MS = 30 * 60_000;
const RETRY_MS = [400, 1_200];
const PAGE = 200;
const PAGES = 3;
const AT_ONCE = 3;

export type Session = { token: string; deviceId: string; bases: string[] };
export type Device = { device_id: string; name: string; scope: string; last_seen_at: number | null };
export type Sent = { seq?: number; near?: Near; deduped?: boolean };
export type Box = { list: Entry[]; cursor: number };

/** The service said no, or could not be reached (`code` OFFLINE). `upgrade`: the page of the plan that lifts this limit */
export class DropitError extends Error {
  code: string;
  upgrade: string | null;
  data: Record<string, unknown>;
  constructor(message: string, code: string, data: Record<string, unknown> = {}) {
    super(message);
    this.code = code;
    this.data = data;
    this.upgrade = upgradeLink(data);
  }
  get signedOut() {
    return this.code === "INVALID_TOKEN" || this.code === "DEVICE_REVOKED";
  }
}

type Call = {
  method?: string;
  json?: unknown;
  blob?: Blob;
  type?: string;
  sum?: string;
  token?: string;
  again?: boolean;
};

/** One request, on each address in turn. `again`: safe to send twice (reads, and sends, which carry a number of their own) */
async function call<T>(
  bases: string[],
  path: string,
  { method = "GET", json, blob, type, sum, token, again }: Call,
): Promise<T> {
  for (const base of bases) {
    for (let k = 0; k <= (again ? RETRY_MS.length : 0); k++) {
      if (k) await new Promise((r) => setTimeout(r, RETRY_MS[k - 1]));
      let res: Response;
      let data: Record<string, unknown> | null;
      try {
        res = await fetch(base.replace(/\/+$/, "") + path, {
          method,
          headers: {
            ...(token ? { authorization: `Bearer ${token}` } : {}),
            ...(blob
              ? { "content-type": type ?? "application/octet-stream", ...(sum ? { "x-dropit-sum": sum } : {}) }
              : json
                ? { "content-type": "application/json" }
                : {}),
          },
          body: blob ?? (json ? JSON.stringify(json) : undefined),
          // A file has as long as a slow connection needs for its size
          signal: AbortSignal.timeout(blob ? 60_000 + Math.ceil(blob.size / 16) : JSON_MS),
        });
        data = (await res.json().catch(() => null)) as Record<string, unknown> | null;
      } catch {
        continue;
      }
      // A yes that is not from dropit (a network's sign-in page) is no answer: a send must never be reported on it
      if (res.ok && (data === null || typeof data !== "object")) break;
      if (res.ok) return data as T;
      const code = typeof data?.error === "string" ? data.error : `HTTP_${res.status}`;
      throw new DropitError(errorText(code, data ?? {}, res.status), code, data ?? {});
    }
  }
  throw new DropitError("Can't reach dropit. Check the network and try again", "OFFLINE");
}

const authed = <T>(s: Session, path: string, opts: Call = {}) => call<T>(s.bases, path, { ...opts, token: s.token });

// ── Joining ──

/**
 * The fingerprint of this computer, word for word the one the dropit command-line tool and `dropit mcp` send: a computer is one device
 * whichever of them joined it. So joining again after Raycast's data was cleared takes the earlier place instead of a second one, and when
 * the command-line tool joins later it takes over and this extension goes on with its key. Only the hash is sent, never the facts.
 */
export function computerKey(): string {
  let user = "";
  try {
    user = os.userInfo().username;
  } catch {
    // left out
  }
  const facts = [os.hostname(), user, os.platform(), os.arch(), os.cpus()[0]?.model ?? "", os.totalmem(), machineId()];
  const file = join(os.homedir(), ".config", "dropit", "config.json");
  return createHash("sha256")
    .update(JSON.stringify(["cli", ...facts, file]))
    .digest("hex");
}

function machineId(): string {
  const run = (cmd: string, args: string[]) =>
    execFileSync(cmd, args, { encoding: "utf8", timeout: 2000, stdio: ["ignore", "pipe", "ignore"] });
  try {
    if (process.platform === "darwin")
      return (
        run("/usr/sbin/ioreg", ["-rd1", "-c", "IOPlatformExpertDevice"]).match(/"IOPlatformUUID" = "([^"]+)"/)?.[1] ??
        ""
      );
    if (process.platform === "win32")
      return (
        run("reg", ["query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid"]).match(
          /MachineGuid\s+REG_SZ\s+(\S+)/,
        )?.[1] ?? ""
      );
  } catch {
    // not available: the other facts still tell computers apart
  }
  return "";
}

/** Join the account that showed `code`. `previous`: the key this Mac had, so the new one takes its place instead of another slot */
export async function join_(code: string, deviceName: string, previous?: string, bases = [SERVICE]): Promise<Session> {
  const res = await call<{ token?: string; device_id?: string }>(bases, "/v1/pair/claim", {
    method: "POST",
    json: {
      code,
      device_name: deviceName,
      scope: "full",
      device_key: computerKey(),
      ...(previous ? { previous_token: previous } : {}),
    },
  });
  if (!res.token || !res.device_id) throw new DropitError("The service gave no key. Try again", "INTERNAL");
  return { token: res.token, deviceId: res.device_id, bases };
}

export const leave = (s: Session) => authed(s, `/v1/devices/${encodeURIComponent(s.deviceId)}`, { method: "DELETE" });

/** The devices a send can be addressed to (this one and send-only ones left out), and every device's name by its id */
export async function devicesOf(s: Session): Promise<{ targets: Device[]; names: Record<string, string> }> {
  const all = (await authed<{ devices?: Device[] }>(s, "/v1/devices", { again: true })).devices ?? [];
  return {
    targets: all
      .filter((d) => d.scope === "full" && d.device_id !== s.deviceId)
      .sort((a, b) => (b.last_seen_at ?? 0) - (a.last_seen_at ?? 0)),
    names: Object.fromEntries(all.map((d) => [d.device_id, d.name])),
  };
}

// ── Sending ──

/** The same thing sent a moment ago counts as sent */
async function settle(p: Promise<Sent>): Promise<Sent> {
  try {
    return await p;
  } catch (e) {
    if (e instanceof DropitError && e.code === "DEDUPED") return { ...(e.data as Sent), deduped: true };
    throw e;
  }
}

const sendText = (s: Session, raw: string, to: string[], group: Group | null, once: string) =>
  settle(
    authed<Sent>(s, "/v1/ingest", {
      method: "POST",
      again: true,
      json: {
        kind: kindOf(raw),
        raw: kindOf(raw) === "url" ? raw.trim() : raw,
        source: SOURCE,
        client_ts: Date.now(),
        once,
        ...(group ? { meta: { group } } : {}),
        ...(to.length ? { to } : {}),
      },
    }),
  );

const TYPES: Record<string, string> = {
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".gif": "image/gif",
  ".webp": "image/webp",
  ".heic": "image/heic",
  ".tiff": "image/tiff",
  ".svg": "image/svg+xml",
  ".pdf": "application/pdf",
  ".md": "text/markdown",
  ".txt": "text/plain",
  ".csv": "text/csv",
  ".json": "application/json",
  ".zip": "application/zip",
  ".mp4": "video/mp4",
  ".mov": "video/quicktime",
  ".mp3": "audio/mpeg",
  ".m4a": "audio/mp4",
};
const typeOf = (path: string) => TYPES[extname(path).toLowerCase()] ?? "application/octet-stream";

/**
 * The sum of a file's bytes, so that two files with one name and one size are still told apart: SHA-256 of every 4 MiB, then of those
 * together, the first 16 bytes. The same in every client.
 */
export async function contentSum(blob: Blob): Promise<string> {
  const piece = 4 * 1024 * 1024;
  const all = createHash("sha256");
  for (let at = 0; at < blob.size; at += piece) {
    const bytes = Buffer.from(await blob.slice(at, at + piece).arrayBuffer());
    all.update(createHash("sha256").update(bytes).digest());
  }
  return all.digest().subarray(0, 16).toString("base64url");
}

async function sendFile(s: Session, path: string, to: string[], group: Group | null, once: string): Promise<Sent> {
  const type = typeOf(path);
  const q = new URLSearchParams({ source: SOURCE, once, name: basename(path) });
  if (group) {
    q.set("group", group.id);
    q.set("i", String(group.i));
    q.set("n", String(group.n));
  }
  if (to.length) q.set("to", to.join(","));
  const blob = await openAsBlob(path, { type }); // read from the disk as it goes, not held in memory
  const sum = await contentSum(blob);
  return settle(authed<Sent>(s, `/v1/ingest/file?${q}`, { method: "POST", again: true, blob, type, sum }));
}

/** Why these can't be sent, or null. Said before anything goes, so a batch never goes half */
export async function fileProblem(paths: string[], max: number): Promise<string | null> {
  if (paths.length > max) return `Up to ${max} files at a time`;
  for (const p of paths) {
    const st = await stat(p).catch(() => null);
    if (!st) return `Can't read ${basename(p)}`;
    if (st.isDirectory()) return `${basename(p)} is a folder. Compress it first, then send the archive`;
    if (!st.size) return `${basename(p)} is empty`;
  }
  return null;
}

/** One drop, kept by whoever sends it: trying again with the same one sends only what is left, under the same numbers */
export type Attempt = { id: string; once: string; done: Sent[] };
export const attempt = (): Attempt => ({ id: randomBytes(12).toString("base64url"), once: randomUUID(), done: [] });

/** Text and files as one drop, the text first; `to` empty: every device. Files go three at a time */
export async function send(
  s: Session,
  { text, files = [], to = [] }: { text?: string; files?: string[]; to?: string[] },
  { id, once, done }: Attempt = attempt(),
) {
  const words = text?.trim() ? text : null;
  const n = files.length + (words ? 1 : 0);
  const jobs: (() => Promise<Sent>)[] = [];
  if (words) jobs.push(() => sendText(s, words, to, groupOf(id, 0, n), `${once}-t`));
  files.forEach((path) => {
    const k = jobs.length;
    jobs.push(() => sendFile(s, path, to, groupOf(id, k, n), `${once}-${k}`));
  });
  let next = 0;
  let failed: unknown = null;
  await Promise.all(
    Array.from({ length: Math.min(AT_ONCE, jobs.length) }, async () => {
      while (next < jobs.length && !failed) {
        const k = next++;
        if (done[k]) continue;
        try {
          done[k] = await jobs[k]();
        } catch (e) {
          failed ??= e;
        }
      }
    }),
  );
  const sent = done.filter(Boolean);
  if (failed) {
    if (sent.length && failed instanceof DropitError)
      throw new DropitError(`${sent.length} of ${jobs.length} sent. ${failed.message}`, failed.code, failed.data);
    throw failed;
  }
  return sent;
}

// ── Receiving ──

type Page = { items?: RawItem[]; has_more?: boolean; next_after?: number };
const page = (s: Session, after: number, why: string, limit = PAGE) =>
  authed<Page>(s, `/v1/pull?after=${after}&limit=${limit}&why=${why}`, { again: true });

/**
 * What is new, into the list. `keep` writes list and position together after each page, so nothing is skipped when this stops halfway.
 * Once something came, one more request says how far this Mac got, so the sender sees that it arrived.
 */
export async function refresh(
  s: Session,
  box: Box,
  why: "open" | "manual",
  keep: (b: Box) => Promise<unknown>,
): Promise<Box> {
  let now = box;
  let came = false;
  for (let k = 0; k < PAGES; k++) {
    const res = await page(s, now.cursor, why);
    const list = merge(now.list, res.items ?? [], s.deviceId);
    const cursor = Number.isInteger(res.next_after) ? Math.max(now.cursor, res.next_after as number) : now.cursor;
    came ||= cursor > now.cursor;
    now = { list, cursor };
    await keep(now);
    if (!res.has_more) break;
  }
  if (came) await page(s, now.cursor, "ack", 1).catch(() => {});
  return now;
}

/** One item again: a long text is not kept in the list, and a download address lasts minutes */
async function item(s: Session, seq: number): Promise<RawItem> {
  const found = (await page(s, seq - 1, "open", 1)).items?.find((i) => i.seq === seq);
  if (!found) throw new DropitError("This is no longer available", "NOT_FOUND");
  return found;
}
export const textOf = async (s: Session, e: Entry): Promise<string> =>
  e.text ?? String((await item(s, e.seq)).raw ?? "");

/** Save a received file into `dir` under its own name (a number is added when that is taken: nothing is ever written over) → its path */
export async function download(s: Session, e: Entry, dir: string): Promise<string> {
  const url = serviceLink((await item(s, e.seq)).url);
  if (!url) throw new DropitError("This is no longer available", "NOT_FOUND");
  const res = await fetch(url, { signal: AbortSignal.timeout(DOWNLOAD_MS) }).catch(() => {
    throw new DropitError("Can't reach dropit. Check the network and try again", "OFFLINE");
  });
  if (!res.ok || !res.body) {
    const data = ((await res.json().catch(() => null)) ?? {}) as Record<string, unknown>;
    const code = typeof data.error === "string" ? data.error : `HTTP_${res.status}`;
    throw new DropitError(errorText(code, data, res.status), code, data);
  }
  await mkdir(dir, { recursive: true });
  const name = safeName(e.name ?? e.label);
  for (let k = 1; ; k++) {
    const path = join(dir, numbered(name, k));
    if (await stat(path).catch(() => null)) continue;
    try {
      await pipeline(
        Readable.fromWeb(res.body as Parameters<typeof Readable.fromWeb>[0]),
        createWriteStream(path, { flags: "wx" }),
      );
      return path;
    } catch (err) {
      if ((err as NodeJS.ErrnoException).code === "EEXIST") throw new DropitError("Try saving it again", "INTERNAL");
      await rm(path, { force: true }); // half a file is not kept
      throw new DropitError("The download stopped. Try again", "OFFLINE");
    }
  }
}
