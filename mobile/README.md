# dropit for Android

**English** · [简体中文](./README.zh-CN.md)

> Download the APK from [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) or the [Releases page](https://github.com/smart-kits/dropit-client/releases). Not on Google Play yet.

**Share from any app, and it is on your computer, in your browser and in your notes. The app you are in carries on.**

- **Send without opening dropit.** *Share* → **dropit**, select text → **dropit**, *Open with* → **dropit**, *Send clipboard* from quick
  settings, or a floating button (off by default) for apps that can only copy a link.
- **Say what it is for.** A small strip waits two seconds before it sends. Tap the speech bubble to add a note; leave it alone and it goes by itself.
- **Let your own AI do it.** With an AI connected on your computer, the note is what it does: "list the dates in this", with a PDF.
- **No network? Send anyway.** It goes out by itself once there is one (it waits up to 3 days).
- **Receive with the app closed.** A notification says which device it came from, with *Copy*, *Open*, *Share* or *Download* on it. It uses system
  push, and the app's own connection on phones without Google Play services.
- **Files where you expect them.** On Wi-Fi, files up to 20 MB are saved to Downloads/dropit by themselves (Android 10 and newer; *Settings → Receive*
  turns it off). Bigger ones, and everything on mobile data, wait for a tap. Each file says until when it can still be saved.
- **One place for your devices.** Join by scanning a QR code or typing a pairing code; add, rename and remove devices, or delete the account.

The build from the website checks for updates by itself.

![Share a video link while the video plays on; send copied text with one tap on the floating button; take a photo, write a line and send it to one computer; share with no connection, and it goes when the phone is back online; a file from the browser saves itself on the phone; copy text from the notification; and ask about a photo, answered by the AI on the computer.](../media/android-tour.webp)

<sub>The phone screens are drawn; what they send and what arrives is real. Shown: a photograph of Pitamakan Lake (Glacier National Park Service, public domain) · star trails from the Space Station (NASA/Anil Menon). Other pages and files are made for the demo.</sub>

When many accounts were created from one network in a day, creating one more may take a few seconds of computing on the phone first: it shows "Getting the account ready…", then goes on by itself.

It looks like the rest of dropit: an airmail envelope you send from, a red button that sends (with a small devices icon beside it, to
choose who gets it), and a pale-red card with the reason for what did not go. English by default, Chinese when the phone is set to Chinese; light and dark
follow the system.

## Layout

| Directory | What it is |
|---|---|
| `shared/` | Kotlin Multiplatform: the protocol and the rules every client agrees on (what a payload looks like, batches, error wording). Built for the JVM and for iOS, so an iPhone app can reuse it later |
| `androidApp/` | The Android app: the ways in, the background upload, the screens |
| `androidApp/src/main/res/font/` | The two label faces: Barlow Condensed 600 for Latin, and a subset of Smiley Sans (renamed "dropit Label ZH") holding only the Chinese characters the labels use. Both under the SIL Open Font License: `licenses/` |
| `tools/label_font.py` | Rebuilds the Chinese subset after a Chinese label changes; a test fails when a character is missing |
| `../test/vectors/` | Cases worked out by the browser extension; the shared tests check this code gives the same answers |

## Speed, and receiving with the app closed

- **A connection ahead of time.** When the share sheet, the clipboard entry or the app's screen comes up, the app asks once for a tiny static file on the service's own address (no key, nothing sent, at most once every 5 minutes), so the connection is already open when you send. If that fails nothing is shown and nothing is retried.
- **Three at a time.** A drop of a text and several files goes out three requests at a time, in order. After the first failure nothing new starts; the ones on their way finish. Only what did not go is sent again by Retry, under the same batch.
- **One request per file.** Every file, whatever its size, is one request; there is no separate preparation step.
- **Smaller photos (a setting, on by default).** A JPEG over 2 MB is re-encoded at quality 85, with its own details (date, orientation, location) copied across unchanged, and the smaller copy is used only when it is at least 10% smaller. Screenshots, PNG, HEIC, video and PDF are never touched; a photo it cannot read or that takes too long is sent as it is. So is any photo that is more than one picture (a motion photo's video, a second picture, an HDR gain map, anything after the end of the picture), or whose details cannot be found to copy across: re-encoding would lose them. Photos are made smaller one at a time. `Store.imageMode` / `shrinkImages` is the switch.
- **Receiving with the app closed.** System push where it gets through; where it does not (no Google services, or they cannot be reached), the app keeps one connection open from a foreground service with the quietest notice the system allows, and pulls what it missed after each reconnect. One switch, "Real-time delivery". It waits for a network instead of asking without one, uses at most 60 connection attempts a day on a phone, and backs off from 1 second to 5 minutes; a network that comes back or changes ends such a wait at once. Without a connection for a minute, the notice says so instead of "receiving". On many phones the battery setting must be "unrestricted" or the screen lock cuts the connection. When it is not available for the moment, the settings row says so, and it comes back by itself later.
- **Tiles.** "Send clipboard" and "Get latest" (puts the newest text or link from another device on the clipboard; files open the app). Whether a tile is really in the panel is what the system answered when asked to add it; the app's own record is only a hint. Anything that sends the clipboard in one step (the tile, the floating button, the shortcut) leaves it alone when the app that put it there marked it as sensitive (Android 13+): it is not sent, not shown in the offer at the top, and you are told so; paste it into the text box to send it yourself.
- **What other apps can hand over.** Only files served by another app's content provider are copied in; `file://` addresses and the app's own provider are refused, and a copy that stops moving for 20 seconds is given up on. A file over the single-item size limit, and files past the tenth, are listed in the result but never copied. A link is opened only if it is an http(s) address, whatever the sender called it; otherwise it is copied.
- **You stay in the app you are in.** The app hands what was shared to a foreground service, which keeps a copy and waits two seconds (2, 3, 5 or 10 in the settings) before it sends. Meanwhile a small strip says what is about to go; left alone, it goes by itself. With the *display over other apps* permission (`site` build only) the strip floats over the app you are in, which carries on. Without it the strip is in a small window of dropit's own: apps such as Douyin pause their video for that moment, and a touch anywhere else sends at once and closes it. Some apps, the system's Files for one, let nothing be drawn over them; there it is the small window too. On Xiaomi, Redmi and POCO phones without *no restrictions* in the battery settings, the system stops an app the moment it leaves the screen, so there a small window stays until it has gone. Tried with text, links, pictures and a 67 MB video on a Samsung Galaxy S22; not yet on a Xiaomi.
- **Add a note as you share.** The speech bubble with a plus on the strip opens a line to write on, in place, and stops the clock. The note goes with what was shared, in the same send, and shows on it everywhere. Push the strip aside and it is only out of the way: it goes at once, or, while you write, back to the wait with your words kept. There is no cancel on it; a long upload has one on its progress notification, and swiping that notification off only puts it away.
- **Your own AI.** A computer of yours can process what you send as it arrives, once per item, with the AI installed there; a note you added goes along. Results stay on that computer; they can also be set to come back, as an ordinary send. *Connect your AI* on the devices page has the steps, and those for AI apps on a computer, ChatGPT and Claude. What an AI sent carries an *AI* tag in the list.
- **Download from a notification.** A notice about one file has a Download button that saves it without opening the app.
- **A floating button (off by default, `site` build only).** One tap sends the clipboard, read by the button itself without opening a screen; it runs as a foreground service so the system leaves it alone, comes back after a restart or an update, and stays where you dragged it. It is for apps whose share panel can only copy a link, such as Douyin. The `play` build has neither it nor its permission.

## Who gets it, the two lists, and settings

- **Choosing who gets it.** The red **Send** button has two parts: the left sends to this phone's *default* in one press; the right (a devices icon and an arrow), or a long press on the left, opens a panel: the default devices are ticked, a tick can be changed for this one send (*Only* on a row leaves just that device), at least one stays ticked, and nothing goes until the big button at the bottom is pressed. Everyone ticked means "everyone" and the request carries no `to`, so a device that joins later is included. With fewer than two other devices that can receive there is only the left part. Past three lines of text (phone upright) the button moves under the box, which then takes the whole width. What is written and not sent is kept: it is still there after looking at another screen, and after this phone was removed and joined again; signing out by hand clears it.
- **The default.** The ticks on the *Devices* screen (one tick saves; shown when two or more other devices can receive; the bottom line of the send panel opens it). It is kept on this phone only. The same screen has *Remove* on every other device and *Sign out* on this phone. Each time the list of devices is read, devices that were removed drop out of the default (you are told once); if none of it is left it is everyone again. If the service says the chosen devices are gone (`TARGET_UNAVAILABLE`), the default goes back to everyone, you are told, and what was being sent stays held with a one-tap "Send to all this time" (on the notification, the card in the Sent list, the pill and the box on the home screen).
- **Sent and Received.** The *Sent* list says where each thing went (`→ All`, `→ Mac`, `→ 3 devices`; never a list of names), when, and who has it (`waiting for Mac`, `Mac has it`, or `2/3 have it ●●○` for several; from each device's own place in the line, read with the devices list). A batch that stopped part-way is a card with a pale-red edge saying which photo or file did not go and why; its button retries only what is left. Tapping where it went (or the row's button, for files) opens *Send again*: nothing is ticked, each device says whether it has it, is waiting for it, or was not sent it, and the button waits for a choice. Sending again is a new send: it uses one of the day's, and it is marked *Again* at the top of the list. It is not possible once the service no longer keeps the item.
- **Pull again.** *Settings → Receive → Pull again*: everything the service still keeps, the newest 50, or the last 3 days (cut on the phone). It moves the phone's place in the line back and reads again; what comes back goes into the list without a notification. At most once a minute.
- **Settings** is one page in five groups: the account first, Receive, Send, Devices and About. The floating button row exists only in the `site` build.
- **While sending from another app** a small pill floats 34 dp above the bottom of the screen (48 dp, one line, no dim over the screen): a turning ring, what is going and how far; then a check and "Sent" for a moment; or a pale-red edge, the reason, and the whole pill is Retry. About 78% see-through, with a blur of what is behind it on Android 12+ when the system blur is on, otherwise about 94% solid.

## Build and test

Needs JDK 17 and the Android SDK (platform 36).

```bash
./gradlew :androidApp:assembleSiteDebug          # a debug build
./gradlew :shared:jvmTest :shared:iosSimulatorArm64Test :androidApp:testSiteDebugUnitTest
```

The iOS tests need Xcode. With `DROPIT_DEV_URL` set to a local dropit service, the JVM tests also run one
end-to-end check against it. A debug build talks to `127.0.0.1:8799` on the phone, so forward it with
`adb reverse tcp:8799 tcp:8799`.

Three build types: `debug`, `release`, and `qa` — shrunk exactly like a release but talking to the local
service like a debug build, for checking that nothing breaks once the code is shrunk
(`./gradlew :androidApp:assembleSiteQa`).

The camera is used for two things, each only when its button is tapped. Scanning a pairing code: frames are read on the phone
by an open-source reader (ZXing) and never leave it. Taking a photo to send: the phone's own camera app takes it, and it goes out only when you send it. When scanning, only a 6-character code or dropit's own pairing link does
anything; any other QR code is ignored.

Two flavors: `site` (from the website, updates itself) and `play` (Google Play). Release signing reads a
`keystore.properties` kept outside this repository: the path in `DROPIT_SIGNING`, otherwise
`../../signing/keystore.properties`. Its `storeFile` is relative to that file. Without it, release builds are unsigned.

## The other devices

dropit has a client for each of your devices, and they all join the same account with a pairing code. Which ones send, which receive, and how to
combine them: [all the clients](../README.md#on-every-device-you-own). Or open [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) on any device: it recommends one.
