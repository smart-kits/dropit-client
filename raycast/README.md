# Dropit for Raycast

Send what is in front of you to your other devices, and pick up what they sent to this Mac. No server to run and no account to register: devices join each other with a 6-character pairing code, and they don't need to be on the same network.

| Command | What it does |
|---|---|
| **Send Clipboard** | Sends the text, link, picture or copied file on the clipboard. No window opens |
| **Send Selection** | Sends the files selected in Finder, or the text selected in any other app. No window opens |
| **Compose Item** | A line of text and up to 10 files, to every device or to the ones you pick |
| **Show Received Items** | What your other devices sent in the last week: copy, paste, open a link, save a file to Downloads |

Assign hotkeys to *Send Clipboard* and *Send Selection* in Raycast's settings, and sending is one keystroke from any app.

## Set up

1. Run **Show Received Items**.
2. On a device that already uses dropit, choose **Add a device**. It shows a pairing code.
3. Enter the code.

New to dropit? Start at [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz), then add this Mac from there.

If the `dropit` command-line tool is already joined on this Mac, there is nothing to set up: the extension uses the same key, and the Mac stays one device on your account.

## Good to know

- **Nothing runs in the background.** Received items are fetched when you open the list or press ⌘R.
- **Send Selection** needs the Accessibility permission for text; macOS asks the first time.
- When several files were copied, the clipboard gives extensions only one of them. Select them in Finder and use *Send Selection* instead.
- Folders can't be sent; compress them first.
- What was received is kept in Raycast's encrypted storage for a week, and cleared when you leave the account. dropit has no analytics in this extension. [Privacy](https://dropit.smart-kits.xyz/privacy)
