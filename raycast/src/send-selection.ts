import { getSelectedFinderItems, getSelectedText } from "@raycast/api";
import { quick } from "./quick";

export default async function Command() {
  // Finder answers only when it is the app in front; anywhere else the selection is text
  const files = (await getSelectedFinderItems().catch(() => [])).map((f) => f.path.replace(/(.)\/$/, "$1"));
  if (files.length) return quick({ files }, "");
  const text = await getSelectedText().catch(() => "");
  await quick(text.trim() ? { text } : null, "Nothing is selected");
}
