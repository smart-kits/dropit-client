# dropit

**English** · [简体中文](./README.zh-CN.md)

**Send it on one device. It's waiting on all the others.**

Your devices don't need the same network, and the other one doesn't have to be on.
A link from your phone, a paragraph from your browser, a file from your terminal: one move drops it in,
and a few seconds later it's in Obsidian, in a folder on your computer, or in any browser.
No chat to scroll, no "send to" to pick — just your own devices.

Items are kept for 7 days after they're sent (10 days on a paid plan): dropit delivers, it doesn't store.

This repository holds the open-source clients. The Obsidian plugin has its own:
[smart-kits/dropit-obsidian](https://github.com/smart-kits/dropit-obsidian).

## On every device you own

| On | Use | At its best | Guide |
|---|---|---|---|
| **iPhone · iPad** | The **dropit** shortcut | *Share* → **dropit** from any app — photos, videos, files, links, text. Bound to Back Tap, a double-tap on the back of the phone sends the clipboard | [shortcuts/](./shortcuts/) |
| **Android** | The dropit app (the APK on the website or in Releases) | *Share* → **dropit** sends without opening the app; a notification when something arrives (it needs Google Play services) | [mobile/](./mobile/) |
| **Chrome · Edge** | The extension | Click the icon and <kbd>Enter</kbd> sends the page with its title; <kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>S</kbd> sends the selection; right-click an image to send the file; paste a screenshot | [extension/](./extension/) |
| **Obsidian** (desktop, mobile) | The plugin | Everything you send arrives as a note — titled, images embedded, sources linked; right-click to send notes and files out | [dropit-obsidian](https://github.com/smart-kits/dropit-obsidian) |
| **Terminal** (macOS, Linux) | `dropit` | `pbpaste \| dropit send`, `dropit send -f report.pdf`; `dropit watch` fills a folder; Raycast, Alfred and the Services menu on top | [cli/](./cli/) |
| **Raycast** (macOS) | The extension | Send the clipboard, the selection or a few files with a hotkey; see what your other devices sent | [raycast/](./raycast/) |
| **Claude · Codex · Antigravity** | A plugin, or `dropit mcp install` | “Look at the screenshot I just sent from my phone”; “send the finished PDF to my phone” | [plugin/](./plugin/) |
| **Any browser** | The web inbox at [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) | Nothing to install: type, paste or drag files in; read and download what arrived; add and remove devices | [below](#the-web-inbox) |

Open [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) on any device: it recommends the client that fits
that device, and every client's install steps are under *Devices*.

### Who sends, who receives

One account, every device on it. Some clients only send; know which before you pick:

| | Sends | Receives | Where what arrives shows up |
|---|---|---|---|
| **iPhone shortcut** | ✓ | — | Read it in Obsidian mobile or in the web inbox in Safari |
| **Android app** | ✓ | ✓ | A notification (Copy · Open · Share), and in the app |
| **Chrome · Edge extension** | ✓ | ✓ (when you open it or press *Refresh*; no notifications) | A list in the popup: copy · open · download |
| **Obsidian** | ✓ (right-click) | ✓ | A note, titled, images embedded |
| **Terminal** | ✓ | ✓ | A folder (`dropit watch`) |
| **Raycast** | ✓ | ✓ (when you open the list or press <kbd>⌘</kbd><kbd>R</kbd>) | A list in Raycast |
| **AI apps** (plugin, `dropit mcp`) | ✓ (when you ask) | ✓ (when you ask) | In the conversation; files in `Downloads/dropit` |
| **Web inbox** | ✓ | ✓ (by itself while the page is open) | The page |
| **Bookmarklet** | ✓ | — | — |

### Which to use

- **iPhone + a computer you write on.** iPhone: the shortcut (send from any app). Computer: Obsidian, where everything lands as notes
  (and to read the computer's items on the iPhone, Obsidian mobile with the same plugin, or the web inbox in Safari).
- **Android + a computer.** Android: the app, both ways. Computer: the browser extension to send what you're looking at, and Obsidian,
  the terminal or the web inbox to receive.
- **Don't want to install anything.** The web inbox on every device: type, paste or drag files in, and pull what's new.
- **Scripts and builds.** The terminal: `dropit send "build done ✅"`, and your phone tells you.

Add each device with a pairing code (*Start in three steps*, below): create the account on the first one, show a code, join from the others.

## A day with it

- **On the train**, an article on your phone: *Share* → **dropit**. At your desk it's already a note in Obsidian,
  title and summary included.
- **At your desk**, a paragraph in the browser: select, <kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>S</kbd>. On your phone,
  the paragraph with a link back to the page.
- **A screenshot you'll need on your phone**: <kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>D</kbd>, <kbd>⌘</kbd><kbd>V</kbd>, <kbd>Enter</kbd>.
- **A borrowed computer**: open the web inbox, join with a code, drag the files in, sign out — the device is gone from your account.
- **Away from your computer**: send "Pull the dates out of this" with a PDF from your phone; your own AI agent at home reads it, and the result is waiting there, or is sent back to your phone if you turn that on
  ([set it up](./cli/README.md#let-an-ai-agent-process-what-you-send) with one command).
- **A long build**: `make && dropit send "build done ✅"`, and your phone tells you.

## The web inbox

![An iPhone shares photos, a PDF and a spreadsheet, a page and the clipboard (Back Tap) to dropit; the web inbox and the browser extension pick them up; and the web inbox sends files and text, picks devices and sends again. iPhone screens are drawn; what they send and what arrives is real.](./media/web-ios-tour.webp)

<sub>Shown: a NASA photograph (NASA/Anil Menon). Other pages and files are made for the demo.</sub>

[dropit.smart-kits.xyz](https://dropit.smart-kits.xyz), in any browser, phone or computer. Nothing to install.

**Sending**

- Type or paste into the envelope, press <kbd>Enter</kbd> (or the red stamp). <kbd>Shift</kbd>+<kbd>Enter</kbd> for a new line.
- **Drop files anywhere on the page**, paste a screenshot, or *Attach files* — up to 10 at a time, sent with the text as one delivery.
- A failed send is stamped **RETURNED** with the reason and stays on the envelope; nothing you wrote is lost.

**Receiving**

- Every delivery is a letter with a postmark: the date, the time and where it came from. Links show their title and
  summary; selections and images show *From page ↗*. *Copy* and *Download* are on each letter, with how long it's kept.
- While the page is open, new items show up by themselves; *Pull new items* fetches them at once. *Pull again…* fetches everything,
  the last N items or the last N days.

**Devices**

- *Show pairing code* gives a 6-character code and a QR code (also copied for you). Scan it with a phone camera,
  or type it on the other device; the page notices when it has joined.
- Every device on your account and when it was last seen. The pencil renames one; *Remove* takes one off at once.
- *Delete this account*, at the bottom of the page, deletes the account and everything it still holds.
- Your plan and space used, and the free and paid plans side by side.
- *Create bookmarklet* gives a bookmark that sends the current page, or the selected text, from any browser
  without installing anything. Each bookmarklet is a device of its own, with a send-only key.

**Good to know:** joining in a browser makes it one of your devices — on a borrowed computer, *Sign out on this browser*
removes it from your account right away. The interface is English or Chinese (switch at the top right) and follows
your light or dark setting.

## Start in three steps

1. **Your first device creates the account.** In the web inbox: *Just for now? Use it in this browser* → *Create a new account*.
   Or in the terminal: `dropit pair`; in Obsidian: *Settings → dropit → Create a new account*;
   in the browser extension: *Create a new account* under the join form.
2. **Show a pairing code** on that device: web inbox → *Devices* → *Show pairing code*; terminal: `dropit code`;
   Obsidian: *Settings → dropit → Add a device*; browser extension: it shows one right after creating the account,
   later *+ Add a device* at the top of the popup.
3. **Join from every other device** with the code — or scan its QR code with the phone's camera.
   On an iPhone, scanning it opens the shortcut's setup with the code filled in — tap *Set up the shortcut*.

Codes last 5 minutes, work once, and are forgiving: case, spaces, dashes and `0`/`O` or `1`/`I`/`l` mix-ups don't matter.

**Where the install files come from.** Every version of every client is a [GitHub Release](https://github.com/smart-kits/dropit-client/releases)
(`extension-…`, `cli-…`, `shortcut-…`; the Obsidian plugin's are [in its own repository](https://github.com/smart-kits/dropit-obsidian/releases)),
with each file's SHA-256 in the notes. The downloads on [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) are byte-for-byte copies,
for places where GitHub is hard to reach, and the install script checks the hash before installing.

Using an AI coding agent (Claude Code, Codex, Cursor…)? Paste this:

```text
Install dropit on this machine for me by following
https://raw.githubusercontent.com/smart-kits/dropit-client/main/AGENTS.md
Ask me before creating an account, and never show or commit my token.
```

It installs and joins the terminal client, checks that it works, and tells you exactly what to click for the parts
that need your hands (loading the browser extension, adding the iPhone shortcut). Agent instructions: [AGENTS.md](./AGENTS.md).

## What you can count on

- **Nothing to choose.** Sending never asks a question; everything goes to all your devices.
- **You know whether it went.** Every client shows a clear sent or a clear reason why not — offline is never shown as sent.
- **Nothing lost, nothing twice.** A receiver moves on only after an item is safely written: a crash means a repeat at worst,
  never a gap. The same thing sent twice in a row within a minute (a double tap, a retry) is kept once.
- **Every device on its own.** Each is joined separately and can be removed separately. Send-only devices — the iPhone shortcut
  and bookmarklets — can't read anything you've sent.
- **Small and open.** The terminal client is one Node.js file; the browser extension loads as it is; neither has a build step or dependencies.

## Security & privacy

- Each device's key stays on that device — terminal: `~/.config/dropit/config.json` (readable only by you);
  extension: the browser's local extension storage; Obsidian: the app's local storage on that device, outside the vault; web inbox: the browser's local storage.
- Keys come in two kinds: **full** (send, receive, add devices) and **send-only**. The iPhone shortcut and bookmarklets
  are send-only, so a leaked key can't read your items. The browser extension holds a full key, whether it created the account or
  joined with a code: it can add your other devices and list what they sent, and a leaked one could read your items, so sign
  out of it on a computer that isn't yours. Its key stays in the extension's own local storage and isn't synced by the browser.
  An extension that joined with an earlier version has a send-only key until you choose *Receive on this browser* in it and
  enter a code from a device that already has a full key.
- Lost a device? Remove it from any other one: web inbox → *Devices* → *Revoke*, or `dropit devices` and `dropit revoke <id>`.
- Signing out of the extension removes it from your account. Joining or pairing again on the same computer — after
  reinstalling, say — takes the earlier one's place instead of using another device slot. To recognize it, the client
  sends the key it had, if any, and a fingerprint: a SHA-256 hash of facts that stay put (extension: browser brand,
  platform, CPU cores, memory, time zone, graphics chip; terminal: host name, user, OS, CPU, memory, the machine's ID
  and the config path). Only the hash leaves the device, and it is not a credential.
- What the service keeps, for how long and who can see it: [Privacy](https://dropit.smart-kits.xyz/privacy).

## Problems and ideas

[Open an issue](https://github.com/smart-kits/dropit-client/issues). Every client links there: the extension at the bottom of
its popup, the web inbox at the bottom of the page, the terminal in `dropit`'s help text, Obsidian under *Settings → dropit → Feedback*.
Issues are public — never paste a key (`dk_…`). For questions about your account you'd rather not post publicly, email [support@dropit.smart-kits.xyz](mailto:support@dropit.smart-kits.xyz).

## Contributing

- Turn on the secret scan before your first commit, so a key can never land in the repository:

  ```bash
  brew install gitleaks          # or see https://github.com/gitleaks/gitleaks
  git config core.hooksPath .githooks
  ```

- Run the tests before you push (no dependencies): `node test/i18n.test.mjs`, `node test/extension.test.mjs`,
  `node test/cli-render.test.mjs`, `node test/cli-logic.test.mjs`, `node test/mcp.test.mjs`; for `raycast/`, `npm ci` there first, then `node test/raycast.test.mjs`.
- Every interface string lives in an English and a Chinese table; add both, or the test fails.
- Commit messages are in English. Docs come in pairs: `README.md` (English) and `README.zh-CN.md` (简体中文) — update both.

Interfaces follow your language: English, or Simplified Chinese when the system, browser or Obsidian is set to Chinese.
The terminal reads `LANG`; `DROPIT_LANG=zh` or `DROPIT_LANG=en` overrides.

## License

[MIT](./LICENSE)
