# dropit for AI apps

**English** · [简体中文](./README.zh-CN.md)

**What is on your phone, in the conversation with your AI. What your AI made, on your phone.**

Send a screenshot from the phone and say “look at what I just sent”. No cable, no emailing yourself, no hunting for the file. When the work is done, have the result sent to your phone. Works in Claude Code, the Claude desktop app, Codex, the ChatGPT desktop app and Antigravity.

Part of [dropit](https://github.com/smart-kits/dropit-client): send once, get it on every device. Free, with no email or phone number.

![Phones, a browser, Obsidian, SiYuan, a terminal and an AI app on one account: photos and a video reach all of them; a sentence goes to one device with the page it came from; files land in a folder; a command tells the phone when it is done; a file with a request is handled by your own AI; and a device that was closed catches up when it opens.](https://raw.githubusercontent.com/smart-kits/dropit-client/main/media/overview-tour.webp)

<sub>The phone screens are drawn; everything else, and all that is sent and received, is real. Shown: the Alfama page of Wikivoyage (CC BY-SA), map data © OpenStreetMap contributors · a photograph of Pitamakan Lake (Glacier National Park Service, public domain) · star trails from the Space Station (NASA/Anil Menon). Other pages and files are made for the demo.</sub>

## What to ask

- “Look at the screenshot I just sent from my phone. What does this error mean?”
- “Put the three photos I sent into the report as figures.”
- “Send the finished PDF to my phone.”
- “What did I send from my phone today?”

## Install

**Claude desktop** (Mac, Windows), for conversations in the app: download [dropit.mcpb](https://dropit.smart-kits.xyz/downloads/dropit.mcpb), open it with a double-click and press Install. Nothing else is needed. If nothing opens, choose the file under Settings → Extensions → Advanced settings → Install Extension. If your organization blocks extensions, an administrator has to allow it. A new version is installed the same way, over the old one.

**The other apps** need [Node.js](https://nodejs.org) 18 or newer. The easy way is to let the AI do it. Send it this:

> Follow the guide at https://dropit.smart-kits.xyz/ai-setup.txt and set up dropit in the app you are running in.

Or do it yourself:

| App | In a terminal |
|---|---|
| Claude Code (also when it runs inside the Claude desktop app) | `claude plugin marketplace add smart-kits/dropit-plugin` then `claude plugin install dropit@dropit` |
| Codex and the ChatGPT desktop app | `codex plugin marketplace add smart-kits/dropit-plugin` then `codex plugin add dropit@dropit` |
| Antigravity | `agy plugin install https://github.com/smart-kits/dropit-plugin` |

Several apps at once: with the [dropit command line](https://github.com/smart-kits/dropit-client/tree/main/cli) installed, `dropit mcp install` finds the AI apps on this computer and sets up all of them after one confirmation. Use one way or the other, not both.

**The first time** an app uses it, a page opens in your browser. Type the pairing code from a device that has dropit (Devices → Add a device), or create an account there and add your phone with a QR code. The page is served by your own computer, only to itself. The code never goes through the AI.

## The tools

| Tool | What it does |
|---|---|
| `list_recent` | Lists the newest items from your other devices |
| `read_items` | Reads them: text, pictures, small text files, and the result if automatic processing already handled the item, or that it is being worked on. Other files are saved in `Downloads/dropit`; nothing is ever written over |
| `send_to_devices` | Sends text, a link or files to your devices, or to one of them by its name |
| `list_devices` | Lists the devices on your account and says which one is this computer |
| `add_device` | Opens a page with a pairing code and a QR code for another phone, computer or browser. The code is only on that page, never in the conversation |
| `set_up_automatic_processing` | Opens the settings page for automatic processing, which also has the button that disconnects this computer. It only opens the page; you decide there |
| `show_progress` | In apps that can show panels: what is being processed, what is done, and the results |

## Process new items automatically

Off by default. Once the computer is connected, the same page asks whether to turn it on. To turn it on, change it or turn it off later, tell the AI “Set up automatic processing in dropit”.

- When a device you chose sends something, Claude Code, Codex or Antigravity on this computer handles it in the background. Nobody has to ask for it in a conversation. It uses your own AI account, at most 10 runs an hour and 30 a day.
- You write what should be done. Unless you change it, texts and links are summed up and the text is taken out of pictures. A note added when sending is followed instead.
- What arrives and the results are saved in `~/dropit`; a result can also be sent back to the device the item came from, as a new item, which uses one of the day's sends.
- **You see how it goes**, the same way in every app. Ask “Is what I just sent done?” anywhere, or look at the last ten on the settings page. Apps that can show panels, such as the Claude desktop app, also open one that updates itself: what is in progress, what is done, with the results. It opens when you read something with dropit, uses no AI quota, and can be turned off on the settings page.
- It needs a Mac or Linux, and Node.js 22 or newer. It does not work on Windows yet.

## What it runs, sends and keeps

- It runs one file, [`server.cjs`](./server.cjs), started by the AI app and ended with it. No other packages, no usage statistics.
- Only automatic processing, once you turn it on, runs in the background: [`dropit.cjs`](./dropit.cjs), the dropit command line, is copied to `~/.local/share/dropit` and starts when you log in. Turned off, it no longer starts.
- How processing goes is noted in `~/.config/dropit/agent` on this computer only.
- It contacts the dropit service (`dropit.smart-kits.xyz`) and nothing else: when a tool is used, and when you connect the computer. Connecting sends the computer's name and a fingerprint hash, used only to manage your devices.
- The account's key is kept in `~/.config/dropit/config.json`, readable only by you, and is never shown to the AI. The dropit command line uses the same file, so this computer takes one device slot.
- What a tool returns goes to the AI app you are using, under that app's own terms.
- A picture over about 700 KB is too large for one answer. On macOS it is made smaller with the system's own `sips` program; on Windows and Linux it is saved in `Downloads/dropit` instead, and the AI gets the path.

**Content from outside.** What arrives is marked as content from another device and not as your words. AI apps can still be misled by text they read, so keep their confirmations on for actions that matter. Hidden files and folders, `Library`, system folders and key files are never sent.

## Disconnect or uninstall

Tell the AI “Disconnect this computer from dropit” and confirm on the page that opens. Automatic processing stops and the computer leaves your account, for every AI app on it and for the `dropit` command line. Received items and results stay in their folder. Then remove the extension or plugin in the app.

Removing only the extension does not stop automatic processing. If you have removed it already, run `node ~/.local/share/dropit/dropit.cjs watch --off` in a terminal, and remove the computer on the Devices page of [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz).

[Privacy](https://dropit.smart-kits.xyz/privacy) · [Questions and problems](https://github.com/smart-kits/dropit-client/issues) · MIT
