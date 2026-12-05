# Media Remote

Control video and music playing on an Android tablet from an iPhone, over Wi-Fi.

![iPhone remote](remote-preview.png)

Built for the training room: the tablet drives the screen or speakers, and the trainer moves freely with the iPhone in hand. Volume changes from the remote do not pop up a volume bar on the tablet, so nothing appears on the projected screen.

## How it works

- **Tablet:** the *Media Remote* Android app runs a small web server on the local network (port 8765). It controls whichever app is playing (YouTube, VLC, the gallery video player, Spotify and so on) through Android's media controls.
- **iPhone:** no App Store install. You scan a QR code on the tablet, and the remote opens in Safari. Add it to the Home Screen and it behaves like an app.
- **Security:** a 6-digit PIN, shown on the tablet, is required for every command. After 8 wrong PINs a device is locked out for a minute. Traffic is plain HTTP inside your Wi-Fi network, so use it on networks you trust. Tap **New PIN** on the tablet to disconnect every paired phone.

## One-time setup

**On the tablet (Android 8 or newer)**

1. Download the APK: on GitHub, open **Actions**, then the latest **Media Remote (Android APK)** run, then the **MediaRemote-apk** artifact. Unzip it and copy `app-debug.apk` to the tablet.
2. Open the APK and allow installing from this source when Android asks.
3. Open **Media Remote** and tap **Grant media access**. Switch on *Media Remote* in the list.
   On Android 13 and newer, sideloaded apps may see *"Restricted setting"*. Tap **App info** in Media Remote, open the **⋮** menu, choose **Allow restricted settings**, then repeat this step.
4. Leave the app running. A notification, *Media Remote is on*, shows the server is up.

**On the iPhone**

1. Join the same Wi-Fi as the tablet.
2. Open the Camera and point it at the QR code on the tablet. Tap the link.
3. In Safari, tap **Share**, then **Add to Home Screen**. From then on, open *Remote* from the Home Screen.

If the remote ever asks for a PIN, enter the one shown on the tablet.

## In the room

- **No venue Wi-Fi?** Turn on the iPhone's Personal Hotspot and join it from the tablet. Then rescan the QR code, because the tablet's address changes.
- **Address keeps changing?** Ask the venue to reserve an IP address for the tablet, or simply rescan the QR code at the start of each session.
- **Nothing playing?** The remote shows *Nothing is playing yet*. Start the video on the tablet once. After that, play, pause, seek, next and volume all work from the phone.
- Seek and ±10 s are greyed out when the playing app does not allow seeking (for example, live streams).

## Updating the app

Each GitHub build is signed with a temporary debug key, so Android may refuse to install a newer APK over an older one. If that happens, uninstall Media Remote first, then install the new APK and grant media access again. For wider rollout, sign with a fixed release key (Android Studio: *Build > Generate Signed APK*).

## For developers

- `android/`: Kotlin app, no AndroidX. Open in Android Studio or run `./gradlew assembleDebug` (needs the Android SDK).
- `android/app/src/main/assets/remote/index.html`: the iPhone remote page, served by the tablet.
- `tools/mock-tablet.js`: a stand-in tablet for working on the remote page without a device. Run `node tools/mock-tablet.js`, then open `http://localhost:8765/#pin=123456`.

API (all calls need the PIN, sent in the `X-Pin` header or a `pin` query parameter):

| Call | Purpose |
|---|---|
| `GET /api/state` | Current app, title, artist, position, duration, playing, volume |
| `POST /api/cmd?action=…&value=…` | `toggle`, `play`, `pause`, `next`, `prev`, `stop`, `seek` (ms), `skip` (±ms), `volup`, `voldown`, `volset` (0..max), `mute` |
| `GET /api/art` | Artwork of the current item (JPEG) |
