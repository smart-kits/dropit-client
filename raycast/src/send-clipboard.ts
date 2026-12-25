import { Clipboard } from "@raycast/api";
import { clipOf } from "./logic";
import { quick } from "./quick";

export default async function Command() {
  const clip = clipOf(await Clipboard.read());
  await quick(clip && ("file" in clip ? { files: [clip.file] } : clip), "The clipboard is empty");
}
