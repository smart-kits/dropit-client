# dropit for AI apps

**English** · [简体中文](./README.zh-CN.md)

Work with your phone from the AI app on your computer. Send a screenshot from the phone and say “look at what I just sent”; have a result sent back to the phone when it is done. Part of [dropit](https://github.com/smart-kits/dropit-client), a private pipe between your own devices.

## What to ask

- “Look at the screenshot I just sent from my phone. What does this error mean?”
- “Put the three photos I sent into the report as figures.”
- “Send the finished PDF to my phone.”
- “What did I send from my phone today?”

## Install

Needs [Node.js](https://nodejs.org) 18 or newer on this computer.

| App | In a terminal |
|---|---|
| Claude Code (also used by the Claude desktop app for work on this computer) | `claude plugin marketplace add smart-kits/dropit-plugin` then `claude plugin install dropit@dropit` |
| Codex and the ChatGPT desktop app | `codex plugin marketplace add smart-kits/dropit-plugin` then `codex plugin add dropit@dropit` |
| Antigravity | `agy plugin install https://github.com/smart-kits/dropit-plugin` |

Several apps at once: with the [dropit command line](https://github.com/smart-kits/dropit-client/tree/main/cli) installed, `dropit mcp install` finds the AI apps on this computer and sets up all of them after one confirmation. Use one way or the other, not both.

**The first time** an app uses it, a page opens in your browser. Type the pairing code from a device that has dropit (Devices → Add a device), or create an account there and add your phone with a QR code. The page is served by your own computer, only to itself. The code never goes through the AI.

## The three tools

| Tool | What it does |
|---|---|
| `list_recent` | Lists the newest items from your other devices |
| `read_items` | Reads them: text, pictures, small text files. Other files are saved in `Downloads/dropit`; nothing is ever written over |
| `send_to_devices` | Sends text, a link or files to your devices, or to one of them by its name |

## What it runs, sends and keeps

- It runs one file, [`server.cjs`](./server.cjs), started by the AI app and ended with it. No other packages, nothing in the background, no usage statistics.
- It contacts the dropit service (`dropit.smart-kits.xyz`) and nothing else: when a tool is used, and when you connect the computer. Connecting sends the computer's name and a fingerprint hash, used only to manage your devices.
- The account's key is kept in `~/.config/dropit/config.json`, readable only by you, and is never shown to the AI. The dropit command line uses the same file, so this computer takes one device slot.
- What a tool returns goes to the AI app you are using, under that app's own terms.
- A picture over about 700 KB is too large for one answer. On macOS it is made smaller with the system's own `sips` program; on Windows and Linux it is saved in `Downloads/dropit` instead, and the AI gets the path.

**Content from outside.** What arrives is marked as content from another device and not as your words. AI apps can still be misled by text they read, so keep their confirmations on for actions that matter. Hidden files and folders, `Library`, system folders and key files are never sent.

To take a computer off your account, remove it on the Devices page of [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz).

[Privacy](https://dropit.smart-kits.xyz/privacy) · [Questions and problems](https://github.com/smart-kits/dropit-client/issues) · MIT
