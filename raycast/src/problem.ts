import { open, showToast, Toast } from "@raycast/api";
import { DropitError } from "./client";

/** A failure as a toast; where a paid plan lifts the limit, with the way there */
export function problem(title: string, e: unknown) {
  const known = e instanceof DropitError ? e : null;
  const url = known?.upgrade;
  return showToast({
    style: Toast.Style.Failure,
    title,
    message: known?.message ?? "Something went wrong. Try again",
    ...(url ? { primaryAction: { title: "See Plans", onAction: () => open(url) } } : {}),
  });
}
