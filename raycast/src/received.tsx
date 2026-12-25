import {
  Action,
  ActionPanel,
  Alert,
  Clipboard,
  Color,
  confirmAlert,
  Icon,
  Keyboard,
  launchCommand,
  LaunchType,
  List,
  open,
  showHUD,
  showInFinder,
  showToast,
  Toast,
} from "@raycast/api";
import { homedir } from "node:os";
import { join } from "node:path";
import { useCallback, useEffect, useState } from "react";
import { devicesOf, download, refresh, textOf } from "./client";
import { Join } from "./join";
import { asCode, fileSize, type Entry } from "./logic";
import { problem } from "./problem";
import { leaveAccount, loadBox, saveBox, session, withSession, type Joined } from "./session";

const iconOf = (e: Entry) =>
  e.kind === "url"
    ? Icon.Link
    : e.kind === "text"
      ? Icon.Text
      : e.mime?.startsWith("image/")
        ? Icon.Image
        : Icon.Document;

export default function Command() {
  const [me, setMe] = useState<Joined | null>();
  const [list, setList] = useState<Entry[]>([]);
  const [names, setNames] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(true);

  useEffect(() => {
    session().then(setMe);
  }, []);

  // Asked for when this opens and when the person says so; nothing runs once it is closed
  const load = useCallback(
    async (why: "open" | "manual") => {
      if (!me) return;
      setBusy(true);
      try {
        const kept = await loadBox(me);
        setList(kept.list);
        const [box] = await Promise.all([
          withSession(me, () => refresh(me, kept, why, (b) => saveBox(me, b))),
          devicesOf(me).then(
            (d) => setNames(d.names),
            () => {},
          ),
        ]);
        setList(box.list);
      } catch (e) {
        await problem("Not refreshed", e);
        setMe(await session());
      } finally {
        setBusy(false);
      }
    },
    [me?.token],
  );
  useEffect(() => {
    load("open");
  }, [load]);

  if (me === null) return <Join onJoined={setMe} />;

  async function save(files: Entry[]) {
    if (!me) return;
    const toast = await showToast({
      style: Toast.Style.Animated,
      title: files.length > 1 ? `Saving ${files.length} files…` : "Saving…",
    });
    try {
      let path = "";
      for (const f of files) path = await withSession(me, () => download(me, f, join(homedir(), "Downloads")));
      toast.style = Toast.Style.Success;
      toast.title = files.length > 1 ? `Saved ${files.length} files to Downloads` : "Saved to Downloads";
      toast.primaryAction = { title: "Show in Finder", onAction: () => showInFinder(path) };
      if (files.length === 1) toast.secondaryAction = { title: "Open", onAction: () => open(path) };
    } catch (e) {
      await problem("Not saved", e);
    }
  }

  async function text(e: Entry, then: (s: string) => Promise<unknown>) {
    if (!me) return;
    try {
      await then(await withSession(me, () => textOf(me, e)));
    } catch (err) {
      await problem("Not copied", err);
    }
  }

  async function leave() {
    if (!me) return;
    const sure = await confirmAlert({
      title: "Leave this account?",
      message:
        "Raycast stops sending and receiving, and what it received is cleared here. Your other devices keep theirs.",
      primaryAction: { title: "Leave", style: Alert.ActionStyle.Destructive },
    });
    if (!sure) return;
    try {
      await leaveAccount(me);
      setList([]);
      setMe(await session());
    } catch (e) {
      await problem("Still joined", e);
    }
  }

  const copy = (e: Entry) => (
    <Action
      title="Copy to Clipboard"
      icon={Icon.Clipboard}
      onAction={() => text(e, (s) => Clipboard.copy(s).then(() => showHUD("Copied to Clipboard")))}
    />
  );
  const paste = (e: Entry) => (
    <Action title="Paste in Active App" icon={Icon.AppWindow} onAction={() => text(e, (s) => Clipboard.paste(s))} />
  );

  const general = (
    <ActionPanel.Section>
      <Action
        title="Refresh"
        icon={Icon.ArrowClockwise}
        shortcut={Keyboard.Shortcut.Common.Refresh}
        onAction={() => load("manual")}
      />
      <Action
        title="Compose Item"
        icon={Icon.Pencil}
        shortcut={Keyboard.Shortcut.Common.New}
        onAction={() => launchCommand({ name: "compose", type: LaunchType.UserInitiated })}
      />
      {me && !me.shared && (
        <Action title="Leave Account" icon={Icon.Logout} style={Action.Style.Destructive} onAction={leave} />
      )}
    </ActionPanel.Section>
  );

  return (
    <List
      actions={<ActionPanel>{general}</ActionPanel>}
      isLoading={me === undefined || busy}
      isShowingDetail={list.length > 0}
      searchBarPlaceholder="Search received items"
    >
      <List.EmptyView
        icon={Icon.Tray}
        title={busy ? "Looking for new items" : "Nothing received yet"}
        description={busy ? undefined : "What your other devices send shows up here for a week."}
      />
      {list.map((e) => {
        const together = e.group ? list.filter((x) => x.kind === "file" && x.group?.id === e.group?.id) : [];
        return (
          <List.Item
            key={e.seq}
            icon={{ source: iconOf(e), tintColor: Color.SecondaryText }}
            title={e.label}
            keywords={[e.host ?? "", (e.text ?? "").slice(0, 500)].filter(Boolean)}
            accessories={[{ date: new Date(e.sent) }]}
            detail={
              <List.Item.Detail
                markdown={
                  e.kind === "file"
                    ? undefined
                    : e.text === undefined
                      ? "This text is long. Copy it to read all of it."
                      : asCode(e.text)
                }
                metadata={
                  <List.Item.Detail.Metadata>
                    <List.Item.Detail.Metadata.Label
                      title="From"
                      text={(e.from && names[e.from]) || "Another device"}
                    />
                    <List.Item.Detail.Metadata.Label title="Sent" text={new Date(e.sent).toLocaleString("en-US")} />
                    {e.kind === "file" && <List.Item.Detail.Metadata.Label title="Name" text={e.label} />}
                    {e.bytes !== undefined && <List.Item.Detail.Metadata.Label title="Size" text={fileSize(e.bytes)} />}
                    <List.Item.Detail.Metadata.Label title="Number" text={`#${e.seq}`} />
                  </List.Item.Detail.Metadata>
                }
              />
            }
            actions={
              <ActionPanel>
                {e.kind === "url" && <Action.OpenInBrowser url={e.text ?? ""} />}
                {e.kind !== "file" && copy(e)}
                {e.kind !== "file" && paste(e)}
                {e.kind === "file" && (
                  <Action title="Save to Downloads" icon={Icon.Download} onAction={() => save([e])} />
                )}
                {together.length > 1 && (
                  <Action
                    title={`Save All ${together.length} Files`}
                    icon={Icon.Download}
                    onAction={() => save(together)}
                  />
                )}
                {general}
              </ActionPanel>
            }
          />
        );
      })}
    </List>
  );
}
