/**
 * Who this Mac is. Raycast keeps the key in its own encrypted storage. A Mac where the dropit command-line tool is already joined
 * uses that key as it is: one computer is one device, with nothing to pair and no second slot used up.
 */
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import { homedir, hostname } from "node:os";
import { join } from "node:path";
import { LocalStorage } from "@raycast/api";
import { DropitError, join_, leave, SERVICE, type Box, type Session } from "./client";
import { codeIn, serviceLink } from "./logic";

const KEY = "session";
const PREVIOUS = "previous_token";
const REFUSED = "refused_cli_key";
const TEXT_KEPT = 20_000;

const hash = (s: string) => createHash("sha256").update(s).digest("hex");

export type Joined = Session & { shared: boolean };

export async function session(): Promise<Joined | null> {
  const own = await LocalStorage.getItem<string>(KEY);
  if (own) return { ...(JSON.parse(own) as Session), shared: false };
  return cliSession();
}

async function cliSession(): Promise<Joined | null> {
  try {
    const cfg = JSON.parse(await readFile(join(homedir(), ".config", "dropit", "config.json"), "utf8"));
    if (typeof cfg.token !== "string" || typeof cfg.device_id !== "string") return null;
    // A key the service refused is not tried again; a new one (the tool joined again) is
    if ((await LocalStorage.getItem<string>(REFUSED)) === hash(cfg.token)) return null;
    const bases = (Array.isArray(cfg.endpoints) ? cfg.endpoints : []).filter((e: unknown) => serviceLink(e) !== null);
    return { token: cfg.token, deviceId: cfg.device_id, bases: bases.length ? bases : [SERVICE], shared: true };
  } catch {
    return null;
  }
}

export async function joinWith(typed: string): Promise<Joined> {
  const name = `Raycast · ${hostname()
    .replace(/\.local$/i, "")
    .slice(0, 36)}`;
  const s = await join_(codeIn(typed), name, await LocalStorage.getItem<string>(PREVIOUS));
  await LocalStorage.setItem(KEY, JSON.stringify(s));
  await LocalStorage.removeItem(PREVIOUS);
  return { ...s, shared: false };
}

/** Forget the key and everything received with it. The key that stopped working goes along with the next join (see join_) */
async function forget(s: Joined, keepPrevious: boolean) {
  await LocalStorage.removeItem(`box:${s.deviceId}`);
  if (s.shared) return LocalStorage.setItem(REFUSED, hash(s.token));
  await LocalStorage.removeItem(KEY);
  if (keepPrevious) await LocalStorage.setItem(PREVIOUS, s.token);
}

/** Give the device slot back, then forget. Without a connection it stays joined: a slot nobody uses would be left behind */
export async function leaveAccount(s: Joined) {
  await leave(s).catch((e) => {
    if (!(e instanceof DropitError && e.signedOut)) throw e;
  });
  await forget(s, false);
}

/** Run something with this Mac's key; a key the service no longer takes is forgotten, so the next open asks to join */
export async function withSession<T>(s: Joined, run: () => Promise<T>): Promise<T> {
  try {
    return await run();
  } catch (e) {
    if (e instanceof DropitError && e.signedOut) await forget(s, true);
    throw e;
  }
}

// ── What was received, kept in Raycast's encrypted storage for a week ──

export async function loadBox(s: Session): Promise<Box> {
  try {
    const box = JSON.parse((await LocalStorage.getItem<string>(`box:${s.deviceId}`)) ?? "") as Box;
    if (Array.isArray(box.list) && Number.isInteger(box.cursor)) return box;
  } catch {
    /* nothing kept yet */
  }
  return { list: [], cursor: 0 };
}

/** A very long text is not kept: it is fetched again when it is copied */
export const saveBox = (s: Session, box: Box) =>
  LocalStorage.setItem(
    `box:${s.deviceId}`,
    JSON.stringify({
      ...box,
      list: box.list.map((e) =>
        e.kind === "text" && (e.text?.length ?? 0) > TEXT_KEPT ? { ...e, text: undefined } : e,
      ),
    }),
  );
