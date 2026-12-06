# Amiro Saved: Design Document

**Device:** TCL 43P7K (Google TV), same target as Amiro TV
**Status:** Draft for product owner approval. Recommendations 1 to 6 accepted in conversation on 6 December 2026.
**Date:** 6 December 2026
**Related:** `docs/superpowers/specs/2026-12-03-tv-streaming-app-design.md` (Amiro TV, branch `claude/tv-streaming-app-tcl-jbtl89`)

## 1. Recommendation

Build a second Google TV app, working name "Amiro Saved", on the same technical base as Amiro TV. It plays only the owner's Facebook saved videos, organised by their Facebook Saved collections, and is designed for following instructional videos (mainly recipes, followed while cooking in front of the TV) with full remote and voice control.

The list of saved videos comes from Facebook's official "Download Your Information" export, imported into the app. Playback uses the owner's own Facebook session, signed in once inside the app. The app takes control of the video itself, so all commands come from the app, not from Facebook's page.

Before the full build, a throwaway test app proves that Facebook sign-in, playback and remote pause work on a real device.

## 2. Purpose

The owner saves instructional videos on Facebook and wants to follow them on the TV: start a video from a tidy home screen, then pause, rewind and repeat steps without reaching for a phone or a mouse-style pointer, ideally hands-free while cooking, when hands are busy or messy.

**Goals**
1. Home screen with one row per chosen Facebook Saved collection, a featured banner, and "Continue Watching".
2. The owner chooses which collections appear, in which order, and which thumbnail each video shows.
3. Full playback control from the standard TCL remote, with large on-screen controls readable from the kitchen, about 3 to 5 metres away.
4. Voice control through Google Assistant on the remote ("pause", "play", "next", "go back 30 seconds").
5. Hands-free voice control from a phone standing on the kitchen counter, using the owner's own command words.
6. Remembers where each video was stopped and resumes from there.

**Non-goals**
1. Any content other than the owner's own Facebook saved videos.
2. Multiple users or accounts.
3. Downloading, re-hosting or extracting Facebook video files.
4. Browsing the Facebook feed, comments or messages.
5. Google Play Store publication.

**Anti-goals (failure even if it works)**
1. Anything that puts the owner's Facebook account at risk, such as high-volume automated page reading or storing the password.
2. The remote stops responding, or focus is lost, mid-workout.
3. Facebook's own interface, ads or popups appearing over the video.
4. A voice command that needs the owner to wash their hands and pick up the remote.

## 3. Constraints and facts

1. Facebook has no developer access to Saved items or collections. The supported routes are the owner's logged-in web session and the "Download Your Information" export.
2. Facebook videos only play inside Facebook's own player under the owner's session. The app shows that player inside an embedded browser (Android System WebView), full screen, with Facebook's page interface hidden.
3. Facebook may refuse sign-in inside embedded browsers ("browser not supported"). This is the main unknown and the reason for the throwaway test.
4. The remote's mic button opens Google Assistant, not the app. Assistant sends standard media commands to whichever app holds the active media session (Android MediaSession). Custom phrases need the app's own listening.
5. Remote voice is push-to-talk. Hands-free listening needs another microphone; the design uses the owner's phone.
6. The development container cannot run the Android SDK or an emulator; APKs are built in GitHub Actions (as decided for Amiro TV). Facebook sign-in cannot be tested in CI, so the owner tests on a real device.
7. Everything stays on the TV and the owner's phone. No cloud service, no analytics.

## 4. Approaches considered

| | How the saved list is obtained | Stability | Within Facebook's rules | Owner effort | Verdict |
|---|---|---|---|---|---|
| A | Read the Saved page live through the signed-in session | Breaks on Facebook redesigns | No (automated page reading) | None after sign-in | Rejected as the main route; possible later "refresh now" add-on |
| **B** | **Import the official export; signed-in session used only for playback** | **High** | **Yes** | **Re-import when new videos are saved (a few minutes)** | **Chosen** |
| C | Owner pastes or shares individual video links into the app | High | Yes | High, one by one | Kept only as a fallback to add a single video |

For playback, the only working option is the owner's signed-in session in an embedded browser, with the app driving the page's video element. Extracting the video stream into a native player was rejected (fragile, and against non-goal 3).

## 5. User experience

### 5.1 First run
1. Welcome screen: "Sign in to Facebook" (once) and "Import your saved videos".
2. Sign-in happens on the Facebook page shown inside the app, using the TV keyboard. Facebook keeps the session; the app never sees or stores the password.
3. Import: the TV shows a QR code and a short address. The owner scans it with their phone, which opens an upload page served by the TV app on the home Wi-Fi, and uploads the export file. A USB stick is the backup route.
4. The app lists the collections found. The owner ticks which to show and orders them.

### 5.2 Home screen
```
+--------------------------------------------------------------+
|  AMIRO SAVED                                    (gear)       |
|  FEATURED: last video in progress, "Resume at 12:40"         |
|  [ Resume ]  [ Start over ]                                  |
|                                                              |
|  Continue Watching                                           |
|  [thumb] [thumb] [thumb] >                                   |
|  Recipes                  (a Facebook collection)            |
|  [thumb] [thumb] [thumb] [thumb] >                           |
|  Stretching                                                  |
|  [thumb] [thumb] >                                           |
+--------------------------------------------------------------+
```
Rows scroll as carousels. Long-press OK on a video tile opens: change thumbnail, move to another row, hide, start over.

### 5.3 Thumbnails
By default the app uses the preview image Facebook publishes for the video, fetched the first time the video page is opened and cached on the TV. Until then the tile shows a styled placeholder with the title and collection name (builder's call: fetching every preview up front would be automated page reading, which anti-goal 1 rules out). The owner can instead pick a frame: the app plays the video muted and the owner presses OK on the frame they want.

### 5.4 Player
Full screen, no Facebook interface visible. The app's own control bar appears for 4 seconds after any key, with large text readable from about 3 metres: title, elapsed and total time, step markers if set.

| Remote button | Action |
|---|---|
| OK or Play/Pause | Play / pause |
| Left / Right | Back / forward 10 s (hold to repeat) |
| Up | Show control bar |
| Down | Step menu: speed (0.75x, 1x, 1.25x), "repeat last 30 s", next video |
| Back | Leave the player (position saved) |
| Rewind / Fast-forward keys (if present) | Back / forward 30 s |

"Next" means the next video in the same row.

### 5.5 Voice
**Google Assistant (remote mic, push-to-talk):** play, pause, stop, next, previous, "go back / skip forward N seconds". Delivered through MediaSession, no extra setup beyond Assistant being signed in on the TV.

**Counter phone (hands-free):** the owner's phone stands on the kitchen counter, close to them and away from the extractor fan, and listens continuously. Recognised commands go to the TV over the home Wi-Fi. No wake word: a phrase counts only when the whole utterance is a command ("pause", "back thirty"), so conversation in the kitchen does not trigger anything (builder's call). Large status text on the phone shows "Listening" and the last command heard, and the TV briefly shows the command it received.

How the phone listens depends on its type, because phone browsers only allow the microphone on secure pages and a page served by the TV is not one. Android: a small companion app, installed like the TV app (recommended). iPhone: a companion app needs Apple developer signing (USD 99 a year); the free alternative is a page opened after accepting a security warning, which may stop listening after silence. **Open: phone type to be confirmed by the owner.**

Starting command list (owner to confirm wording): play, pause, stop, next, previous, back ten, back thirty, forward ten, repeat (back 30 s), slower, faster, normal speed, start over, louder, quieter.

### 5.6 Settings
Re-import export, choose and order collections, sign out of Facebook, phone remote QR code, check for update, about.

## 6. How it works (technical summary)

Built after Amiro TV and reusing its code (owner's decision, 6 December 2026): the TV shell, home screen components, WebView player wrapper, update check and CI pipeline come from the Amiro TV repository, extracted into shared modules where needed. Stack: Kotlin, Jetpack Compose for TV, Android System WebView, minimum Android 9, local storage only, signed APK built in GitHub Actions, in-app update check against GitHub releases.

**Export import.** The parser reads the collection names and membership from the export. If the owner's file turns out not to record collection membership, rows fall back to groups the owner builds on the TV, with a single "All saved videos" row until then (builder's call, confirmed against the sample file before parser work starts). The parser reads the JSON "Saved items and collections" files, keeps entries that are videos (facebook.com/watch, /videos/, /reel/, fb.watch links), and records title, link, collection and save date. Links that are not videos are ignored with a count shown after import. Re-import merges by link and keeps the owner's thumbnails, hidden flags, order and positions.

**Playback control.** The video page opens in a single full-screen WebView. An injected script hides Facebook's page interface, finds the main `<video>` element, and exposes play, pause, seek, speed, current time and duration to the app. The app mirrors this state into a MediaSession so Assistant and the TV's system controls work.

**Phone remote.** A small HTTP and WebSocket server inside the app, reachable only on the local network, protected by a random code embedded in the QR link.

**Positions.** Saved every 5 seconds and on exit; resume offered if more than 30 s in and more than 30 s from the end.

## 7. Delivery steps

0. **Amiro TV is built and delivered first** (owner's decision).
1. **Throwaway test:** sign in, play one saved video by link, pause and seek from the remote. Owner installs and reports. Proceed only if it works or a workaround is found.
2. Full app: import, home screen, player, remote control, MediaSession voice.
3. Counter phone remote.
4. Owner acceptance on the TV with a short checklist.

## 8. Needed from the owner

1. An Android device for the throwaway test (the TCL TV, a Google TV box, or an Android phone as a stand-in), with Facebook password and two-factor codes to hand.
2. One Facebook export containing "Saved items and collections", JSON format, all time, and a sample file shared with the builder to confirm the format.
3. A phone and a simple stand for the kitchen counter, on the same Wi-Fi as the TV, and confirmation of whether it is Android or iPhone.
4. Confirmation of the voice command words.
5. Approval to create a new private GitHub repository, and a decision on how install files are published (public releases repository, as with Amiro TV, since the TV cannot download from a private one).

## 9. Risks

| Risk | Likelihood | Mitigation |
|---|---|---|
| Facebook blocks sign-in in the embedded browser | Medium | Throwaway test first; try mobile and desktop user agents and Facebook's mobile site. An embedded browser cannot borrow another browser's login, so if all of these fail the project stops at step 1 and the owner decides whether to continue (builder's call: no cookie-copying workarounds, per anti-goal 1) |
| Facebook changes its video page so the script cannot find the video | Medium over time | Script only relies on the standard `<video>` element; fix shipped through in-app update |
| Export format changes | Low | Parser tolerant of unknown fields; tested against the owner's real file |
| Phone speech recognition stops after silence | Medium | Page restarts listening automatically and shows status; Android Chrome preferred |
| Account flagged by Facebook | Low | No automated page reading; normal viewing only |

## 10. Left to the builder

Visual styling (consistent with Amiro TV, no Facebook branding beyond the sign-in page itself), exact command matching rules, repository name, test matrix, artwork.
