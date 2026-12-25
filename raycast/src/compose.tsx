import { Action, ActionPanel, Form, Icon, popToRoot, showToast, Toast } from "@raycast/api";
import { useEffect, useRef, useState } from "react";
import { attempt, devicesOf, fileProblem, send, type Attempt, type Device } from "./client";
import { Join } from "./join";
import { FILES_MAX } from "./logic";
import { problem } from "./problem";
import { sentLine } from "./quick";
import { session, withSession, type Joined } from "./session";

type Values = { text: string; files: string[]; to?: string[] };

export default function Command() {
  const [me, setMe] = useState<Joined | null>();
  const [targets, setTargets] = useState<Device[]>([]);
  const [busy, setBusy] = useState(false);
  // What stopped halfway: sent again unchanged, only the rest goes
  const last = useRef<{ what: string; attempt: Attempt }>(undefined);

  useEffect(() => {
    session().then(setMe);
  }, []);
  useEffect(() => {
    // Without the list the item goes to every device, as it does by default
    if (me)
      devicesOf(me).then(
        (d) => setTargets(d.targets),
        () => {},
      );
  }, [me?.deviceId]);

  if (me === null) return <Join onJoined={setMe} />;

  async function submit({ text, files, to = [] }: Values) {
    if (!me) return;
    if (!text.trim() && !files.length)
      return void showToast({ style: Toast.Style.Failure, title: "Nothing to send yet" });
    const wrong = await fileProblem(files, FILES_MAX);
    if (wrong) return void showToast({ style: Toast.Style.Failure, title: "Not sent", message: wrong });
    const what = JSON.stringify([text, files, to]);
    if (last.current?.what !== what) last.current = { what, attempt: attempt() };
    const mine = last.current.attempt;
    setBusy(true);
    const toast = await showToast({ style: Toast.Style.Animated, title: "Sending…" });
    try {
      const sent = await withSession(me, () => send(me, { text, files, to }, mine));
      const names = targets.filter((d) => to.includes(d.device_id)).map((d) => d.name);
      toast.style = Toast.Style.Success;
      toast.title = sentLine(
        sent,
        !names.length ? "All" : names.length <= 2 ? names.join(", ") : `${names.length} devices`,
      );
      await popToRoot();
    } catch (e) {
      await problem("Not sent", e);
      setMe(await session());
    } finally {
      setBusy(false);
    }
  }

  return (
    <Form
      isLoading={me === undefined || busy}
      enableDrafts
      actions={
        <ActionPanel>
          <Action.SubmitForm title="Send" icon={Icon.Airplane} onSubmit={submit} />
        </ActionPanel>
      }
    >
      <Form.TextArea id="text" title="Text" placeholder="Text or a link" autoFocus />
      <Form.FilePicker id="files" title="Files" canChooseDirectories={false} />
      {targets.length >= 2 && (
        <Form.TagPicker id="to" title="Devices" placeholder="All devices" info="Leave empty to send to every device">
          {targets.map((d) => (
            <Form.TagPicker.Item key={d.device_id} value={d.device_id} title={d.name} />
          ))}
        </Form.TagPicker>
      )}
    </Form>
  );
}
