# Amiro TV: Design Document

**Device:** TCL 43P7K (43-inch 4K QLED, Google TV)
**Status:** Approved by the product owner on 3 December 2026 (app name Amiro TV; D2 to D7 as recommended)
**Note:** The TV has not arrived yet. All testing before delivery runs in a 4K Android TV emulator; the on-TV acceptance checklist runs when the TV arrives.
**Date:** 3 December 2026

## 1. Recommendation

Build an Android TV app with a Netflix-style home screen and a built-in, ad-blocking TV browser that opens any video site you add (cno.to, ok.ru, and others). The app does not extract or re-host video. It gives every site the same polished, remote-friendly experience. This is the only approach that works with any site, survives site redesigns, and can realistically meet the "no bugs" requirement.

## 2. Purpose

Watching web video on the TV today means a general browser, a mouse-like pointer, and a page full of ads and popups. The app replaces that with a lean-back experience that anyone in the household can use with the standard TCL remote, in English, with no account or login.

**Goals**
1. A Netflix-style home screen: featured banner, rows of tiles, smooth focus animation.
2. One-press access to each saved site, with ads, popups and redirect tricks blocked.
3. Full control from the TV remote, including automatic full-screen video.
4. "Continue Watching" and "My List" that work across all sites.
5. Add, edit, reorder and remove sites from the TV itself.
6. Simple one-time installation, with in-app update checks afterwards.

**Non-goals**
1. Native catalogue rows that read each site's listings (Option B, see section 3).
2. A native video player that pulls streams out of websites (Option C).
3. User profiles, accounts, cloud sync, or Arabic interface.
4. Publishing on the Google Play Store.

**Anti-goals (would count as failure even if it works)**
1. Any use of the Netflix name, logo or artwork.
2. An app that crashes, freezes, or loses focus so the remote stops responding.
3. Ads or popups taking over the screen while watching.

## 3. Approaches considered

| | Approach | Netflix feel | Works with any site | Breaks when a site changes | Verdict |
|---|---|---|---|---|---|
| **A** | Netflix-style home + built-in ad-blocking TV browser | High on home, site's own page for browsing titles | Yes | Rarely | **Recommended** |
| B | A + native catalogue rows read from each site | Highest | No, custom code per site | Often | Rejected: cannot be tested against sites I cannot reach, fragile, and not appropriate for sites whose content rights are unverified |
| C | Extract video streams into the app's own player | Highest | No | Constantly | Rejected: streams are deliberately hidden, very unreliable, same rights concern |

Option B can be revisited later for specific licensed sites if there is a clear need.

## 4. User experience

### 4.1 Home screen

```
+--------------------------------------------------------------+
|  AMIRO TV                                        (gear)       |
|                                                              |
|  FEATURED (large banner)                                     |
|  Last thing you watched, poster as background                |
|  [ Resume ]  [ Open site ]                                   |
|                                                              |
|  Continue Watching                                           |
|  [poster] [poster] [poster] [poster] [poster] >              |
|                                                              |
|  Your Sites                                                  |
|  [cno.to] [ok.ru] [ + Add site ]                             |
|                                                              |
|  My List                                                     |
|  [poster] [poster] [poster] >                                |
+--------------------------------------------------------------+
```

The focused tile grows slightly and shows its title, as on Netflix. Empty rows are hidden. The first launch shows only "Your Sites" pre-filled with cno.to and ok.ru, plus the "Add site" tile.

### 4.2 Watching (the in-app browser)

The site opens full screen with a thin top bar that appears only when you press Up at the top of the page or press Menu:

```
+--------------------------------------------------------------+
| < Back   cno.to/series/...   [+ My List] [Pointer] [Shield 12]|
+--------------------------------------------------------------+
|                                                              |
|                     site page                                |
|                                                              |
+--------------------------------------------------------------+
```

"Shield 12" shows how many ads were blocked on this page. When a video starts, it switches to full screen automatically. Every page you open on a site is recorded so "Continue Watching" can return you to it, using the title and preview image the page publishes (falling back to the site logo).

### 4.3 Remote control mapping

| Remote button | Home screen | Browsing a site | Video playing |
|---|---|---|---|
| D-pad | Move between tiles | Jump between links (or move pointer in Pointer mode) | Show player controls / seek with Left-Right |
| OK | Open | Click | Play / Pause |
| Back | Exit prompt | Previous page, then return Home | Leave full screen |
| Play/Pause | (none) | Play/Pause video on page | Play/Pause |
| Menu / long-press OK | Tile options (edit, remove, move) | Toggle top bar | Toggle top bar |
| Home | Google TV home | Google TV home | Google TV home |

### 4.4 Add / edit site

A form with the TV on-screen keyboard: site name, address, optional logo (taken from the site automatically if left blank). Per-site settings: ad-blocking level, desktop or mobile layout, default navigation mode.

### 4.5 Settings

Ad-blocking level, filter-list update now, clear history, check for app update, optional PIN, about.

## 5. How it works (technical summary)

**App:** Kotlin, Jetpack Compose for TV (Google's current TV interface toolkit), minimum Android TV 9 so older TCL firmware is covered.

**Browser:** Android System WebView (Chromium engine, kept up to date by Google Play on the TV). Vivaldi itself cannot be embedded in another app.

**Ad and popup blocking, in four layers:**
1. Network blocking: every request the page makes is checked against EasyList, EasyPrivacy and uBlock-style popup and malware lists, the same filter family Vivaldi uses. Lists are bundled with the app and refreshed weekly in the background.
2. Popup blocking: new windows and tabs opened by the page are refused.
3. Redirect protection: if the page tries to send you to a different website that you did not choose, the jump is blocked and a small notice offers "Allow once".
4. Cosmetic cleanup: hidden overlay and ad-container elements are removed from the page.

Video players embedded from other domains (which cno.to-type sites rely on) are allowed so playback is not broken.

**Storage:** sites, history and My List are stored locally on the TV only. Nothing is sent anywhere.

**Installation:** the app is built automatically into a signed install file (APK) on GitHub. On the TV: enable Developer Mode, allow unknown apps for the Downloader app, enter a short code in Downloader, install. About 5 minutes, with an illustrated guide. After that, the app checks for new versions itself and offers to install them.

## 6. Quality and testing

Automated tests for the parts that have logic (filter matching, history, site storage). Every screen exercised by remote-key tests in an Android TV emulator at 4K resolution. Ad blocking tested against reachable ad-heavy sites. Memory kept low because TV hardware has limited RAM; only one site page is kept in memory at a time.

**What cannot be verified before you install it:** cno.to's own behaviour, since it is not reachable from the development environment. If a site refuses to play when it detects ad blocking, the per-site "relax ad blocking" setting is the fallback, followed by a filter fix in the next update. The final acceptance test is yours, on the TV, using a short checklist I will provide.

## 7. Decisions (agreed)

All recommendations below were approved.

| # | Decision | Options | Recommended |
|---|---|---|---|
| D1 | App name | **Amiro TV** | Agreed |
| D2 | Default way the remote moves on a site | (a) Jump between links, Pointer available on demand; (b) Pointer always | **(a)**: faster and more TV-like; pointer remains for awkward pages |
| D3 | Ad-blocking strength | (a) Standard: ads, trackers, popups, redirects; (b) Strict: also cookie banners and "annoyances" | **(a)** by default, with (b) as a setting; strict mode breaks more sites |
| D4 | Site layout | (a) Desktop layout by default; (b) Mobile layout by default | **(a)**: better use of a 43-inch screen; switchable per site |
| D5 | Protection against changes | (a) Optional 4-digit PIN for adding/removing sites and settings, off by default; (b) No PIN | **(a)**: anyone can watch, but the setup can be locked if wanted |
| D6 | Updates | (a) App checks GitHub for updates and offers to install; (b) Manual reinstall each time | **(a)** |
| D7 | Where the code lives | (a) New private GitHub repository for the TV app; (b) Folder inside the current training-clock repository | **(a)**: keeps two unrelated products separate |

## 8. Risks

| Risk | Likelihood | Mitigation |
|---|---|---|
| A site blocks playback when it detects ad blocking | Medium | Per-site relax setting; filter fixes via update |
| A site's video player needs features the TV WebView lacks | Low | WebView is the same Chromium engine as Chrome; desktop/mobile layout switch |
| Old WebView on the TV | Low | Install guide includes updating "Android System WebView" from Play Store |
| Sideloaded app installation blocked by future Google TV policy | Low | Developer Mode route remains supported today; guide will be kept current |
| Content legality on third-party sites | Depends on site | The app is a general browser; what is watched is the user's responsibility. No stream extraction or re-hosting |

## 9. Left to the builder

Exact visual styling (dark theme, red-free accent colour to avoid Netflix trade dress), animation timing, filter-list parsing implementation, emulator test matrix, icon and banner artwork.
