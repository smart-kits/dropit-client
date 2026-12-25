/** The two commands without a window: send, and say how it went in one line */
import { closeMainWindow, launchCommand, LaunchType, showHUD, showToast, Toast } from "@raycast/api";
import { DropitError, fileProblem, send, type Sent } from "./client";
import { FILES_MAX, nearLine, seqRange } from "./logic";
import { session, withSession } from "./session";

export function sentLine(sent: Sent[], where = "All"): string {
  const range = seqRange(sent.map((s) => s.seq));
  // Several go at once, so the last answer is not the last count: the highest one is
  const near = nearLine(
    sent.map((s) => s.near).reduce((a, b) => ((b?.items_today ?? 0) > (a?.items_today ?? 0) ? b : a), undefined),
  );
  const said = sent.length === 1 && sent[0].deduped ? `Already sent ${range}` : `Sent ${range}`;
  return [`${said.trim()} → ${where}`, near].filter(Boolean).join(" · ");
}

export async function quick(what: { text?: string; files?: string[] } | null, nothing: string) {
  const s = await session();
  if (!s) return launchCommand({ name: "received", type: LaunchType.UserInitiated });
  if (!what) return showHUD(nothing);
  await closeMainWindow();
  try {
    const problem = await fileProblem(what.files ?? [], FILES_MAX);
    if (problem) return await showHUD(`Not sent: ${problem}`);
    if (what.files?.length) await showToast({ style: Toast.Style.Animated, title: "Sending…" });
    const sent = await withSession(s, () => send(s, what));
    await showHUD(`✓ ${sentLine(sent)}`);
  } catch (e) {
    await showHUD(`Not sent: ${e instanceof DropitError ? e.message : "something went wrong. Try again"}`);
  }
}
