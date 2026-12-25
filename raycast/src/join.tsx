import { Action, ActionPanel, Form, Icon, showToast, Toast } from "@raycast/api";
import { useState } from "react";
import { SERVICE } from "./client";
import { codeIn } from "./logic";
import { problem } from "./problem";
import { joinWith, type Joined } from "./session";

/** Shown by any command with a window while this Mac has not joined */
export function Join({ onJoined }: { onJoined: (s: Joined) => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  async function submit({ code }: { code: string }) {
    if (!codeIn(code)) return setError("Enter the code shown on your other device");
    setBusy(true);
    try {
      const s = await joinWith(code);
      await showToast({ style: Toast.Style.Success, title: "Joined" });
      onJoined(s);
    } catch (e) {
      await problem("Not joined", e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Form
      isLoading={busy}
      actions={
        <ActionPanel>
          <Action.SubmitForm title="Join" icon={Icon.Link} onSubmit={submit} />
          <Action.OpenInBrowser title="Open Dropit on the Web" url={SERVICE} />
          <Action.OpenInBrowser title="Privacy" icon={Icon.Lock} url={`${SERVICE}/privacy`} />
        </ActionPanel>
      }
    >
      <Form.TextField
        id="code"
        title="Pairing Code"
        placeholder="6 characters, valid for 5 minutes"
        error={error}
        onChange={() => setError(undefined)}
      />
      <Form.Description text="On a device that already uses dropit, choose Add a device and enter the code it shows. New to dropit? Choose Open Dropit on the Web in the actions, start there, then add this Mac." />
    </Form>
  );
}
