# The music player

An independent, offline Android music player written from scratch. It does not reuse
Musicolet's code, branding, assets, or licensing.

## APK

`TheMusicPlayer.apk` — signed with the project's release key, ready to install.

```
adb install -r TheMusicPlayer.apk
```

Package: `com.themusicplayer.app` · minSdk 23 · targetSdk 34

## Releases

Tagged builds with attached APKs are on the [GitHub Releases page](../../releases):

- **v6.11.7** (latest) - visualizer polish: bars now spread across the full width instead of bunching at the left edge, use a soft vertical fade and rounder caps, and the animation loops seamlessly. Visual behaviour and the off-by-default setting are unchanged
- **v6.11.6** - fixes the widget chevrons: rewind now points left and skip points right
- **v6.11.5** - widget transport refinements: previous/next use double-chevron skip icons, play/pause sits on a translucent disc, and all three circular outlines are tinted with the current accent colour
- **v6.11.4** - the widget's transport controls now match the in-app player: a filled accent play/pause disc with an on-accent glyph, and outlined circular previous/next buttons
- **v6.11.3** - **album-art widget**: the home-screen widget is now built around the cover itself — the artwork fills the whole card behind a gradient scrim, with title/artist, a progress line with elapsed and duration, and large previous/play/next controls. A solid white play disc stays legible over any cover, and separate wide (4×2), square (2×2) and compact (3×1) layouts are chosen automatically, so it looks right at every size and can be resized down to two cells
- **v6.11.2** - **redesigned home-screen widget**: a larger 4×2 card with album art, title/artist, a live progress bar with elapsed/duration and prev/play/next controls, plus a compact 3×1 layout when the widget is short. Colours follow the active theme (including light themes) and change immediately when the theme is switched. Also fixes the default Obsidian secondary-text colours, which were missing their alpha channel and rendered invisible
- **v6.11.1** - AutoEQ import fixes: the picker now filters plain-text files, accepts UTF-8 and UTF-16, supports ParametricEQ.txt and FixedBandEQ.txt filter lines plus GraphicEQ.txt (converted to 10 peaking bands), and gives a clear message when a file has no filters
- **v6.11.0** - **named EQ profiles** and richer smart playlists: save the current parametric/AutoEQ settings under a name, switch or delete profiles, and have imported AutoEQ files saved automatically under the file's name. Smart playlists gain album artist, play count, last played, format, bitrate and sample-rate conditions. The favourite heart now follows each theme's accent instead of the emoji red
- **v6.10.0** - **parametric EQ**: up to 16 peaking, low-shelf or high-shelf bands with editable frequency, gain and Q, a shared ±24 dB preamp and limiter, and one-tap **AutoEQ ParametricEQ.txt** import. The original 10-band graphic EQ remains and is bypassed while parametric mode is on
- **v6.9.3** - **user-defined smart playlists**: combine title/artist/album/folder text, year, duration, date added, favourites and played state with AND rules; create, edit and delete them from the Smart picker, and they are included in backups. Also fixes UI-state restore so the last tab, sort, search and smart list survive a restart
- **v6.9.2** - backup/restore hardening and a CI quality gate: backups now identify the app and format, show a summary (creation time + contents) before restoring, accept legacy format-1 files, refuse newer formats, validate everything before touching preferences, and include library tag edits. Restore was exercised end-to-end through the document picker. CI now runs unit tests and lint before every build
- **v6.9.1** - widget and notification polish: the home-screen widget now shows album artwork alongside title/artist and previous/play/next, restores the last track when placed, and can be pinned from Settings → Appearance. Media notifications use a dedicated music-note icon, large artwork, transport actions, lock-screen visibility and the current theme accent; settings values are high-contrast in every theme
- **v6.9.0** - **CUE sheet albums**: after choosing your music folder once (Settings → Library → Music folder), single-file albums with a `.cue` sheet become individual tracks with the sheet's titles, artists, album, year and track numbers. Playback is clipped to each track's range, so next/previous, queueing and gapless transitions work like separate files
- **v6.8.1** - **batch tag editing**: multi-select any number of tracks and edit artist, album, album artist, genre, year, track and disc together (blank fields keep each track's value, fields select-all on focus). Edits are stored in the app's library because Android 13+ silently ignores third-party MediaStore tag mutations; they are included in backups
- **v6.8.0** - a dedicated **Settings** screen: playback, audio, library, appearance, tools and backup/restore are grouped into one themed, scrollable panel. The ⋯ menu now keeps just playlist/queue actions, sleep timer, Settings and About
- **v6.7.4** - library header now shows the total track count next to "Your Library", and it refreshes automatically after scans, additions and removals
- **v6.7.3** - focus refinements: a silent focus grab (muted feed or a player preparing) no longer pauses playback; real audio appearing still pauses it immediately, and playback resumes within a couple of seconds once that source goes quiet. Calls and transient prompts still pause instantly
- **v6.7.2** - interruption fix: auto-resume waits for confirmed silence and verifies focus is stable before starting, so it no longer starts and instantly stops when the other app hands focus back; spurious "audio becoming noisy" broadcasts right after a start are ignored, and a refused foreground restart can no longer take playback down with it
- **v6.7.1** - efficiency follow-up: playback position broadcasts stop while the library screen is in the background, the playback wake lock renews for long sessions, and idle ticks/widget work are reduced further
- **v6.7** - battery and interruptions: the 250 ms playback tick stops when paused, session state no longer rewrites the whole queue every two seconds, **Auto-resume after other audio** is a first-class option, and folder.jpg/cover.jpg art is read through a one-time SAF folder picker on modern Android
- **v6.6** — library housekeeping: automatic library refresh, background scans, full JSON backup/restore (settings, EQ/channels, playlists, favourites, history, bookmarks), filename relinking for moved tracks, and a “duck short prompts” audio-focus option; folder.jpg/cover.jpg art where Android still allows direct image reads
- **v6.5.1** — versioned builds: the APK reports the release version (`6.5.1`, `versionCode 60501`), About shows it, and every future tag gets a higher version code so updates install cleanly
- **v6.5** — **audio toolkit**: a 10-band equalizer with preamp and soft limiter, headphone crossfeed, mono/channel swap, skip silence, A–B repeat, per-track bookmarks, and R128 gain tags for Opus/OGG
- **v6.4** — **gapless playback** when crossfade is off: the next track is preloaded into the same ExoPlayer playlist so album and queue tracks join without silence. Voice search also understands albums and artists now (“play the album Test Album”), and “play music” starts the library
- **v6.3** — **voice search in Android Auto**: Assistant queries are matched locally against title, artist, album and filename; “play X” starts the best match and keeps the library queue. No microphone or internet permission is added — the car does the speech recognition
- **v6.2** — **Android Auto** support: the car can browse Songs, Albums, Artists and Playlists and start playback through the app's own queue; the same Media3 session also drives Bluetooth, lock-screen and Wear media controls
- **v6.1** — transport and metadata now run on **Media3 `MediaSession`**: the system media card and lock screen show live position, title, artist and cover art, while play/pause/next/previous still go through the app's own queue and shuffle logic
- **v6.0** — playback moved to **AndroidX Media3 / ExoPlayer** and the build to **Gradle + AGP**; same offline app, wider codec support, `minSdk` is now 23
- **v5.17** — GitHub Actions builds every push and publishes a release with the signed APK on each `v*` tag
- **v5.16** — releases are now signed with a dedicated 4096-bit release key instead of the debug key
- **v5.15** — **Tron: Legacy** adds a third Grid variant that blends cyan and orange with a subtle CRT scanline/refresh overlay, dual-colour meters and an orange active row
- **v5.14** — Tron and Tron: Clu use the bundled **Orbitron** face, and the JDK crest now recolours to each theme's ink and accent instead of sitting on a fixed black tile
- **v5.13** — the header now uses the **JDK crest logo** instead of the app-name text, and the Tron themes drop monospace for the standard app typeface
- **v5.12** — **Tron** and **Tron: Clu** themes: a full neon Grid UI with an animated perspective floor, glowing horizon, disc-style transport controls, luminous sliders and themed cover grid placeholders
- **v5.11** — **theme picker** replaces the old cycle button, and a new **Blade Runner** theme changes the whole UI: animated neon skyline with rain and scanlines, amber/cyan dual palette, monospace titles, sharp panel geometry, square transport keys and a slim fader seek bar
- **v5.10** — **Smart** views (Never played, Added this month, Top 100), stereo **Balance**, a duplicate-track finder, search inside the **Queue**, fast-scroll through long lists, **Album**/**Artist** jumps from Now Playing, and a rebuilt shuffle that plays every track once before repeating; fixes auto-advance after a crossfade, repeat-one and end-of-queue playback
- **v5.9.3** — fixes playback stopping when a song ends after a crossfade handover, so the queue keeps advancing to the next track
- **v5.9.2** — tab strip scrolls the active view into sight, **Top** lists only tracks you have played, empty views explain what to do next, and multi-select gains a one-tap **All**
- **v5.9.1** — fixes **Most played** play counts not updating until restart, and crossfade sometimes stalling at the end of a track instead of advancing
- **v5.9** — album artist, track, disc and year metadata; Favorites, Recently added and Most played views; multi-select batch actions; M3U export with M3U/PLS import; sleep timer that fades out or stops at the end of a track; edge-to-edge layout and predictive back
- **v5.8** — fixes the restored session starting playback by itself, pauses more reliably when another app takes audio focus, and filters ringtones, voice notes and other non-music recordings out of the library
- **v5.7** — opening the app restores the queue/position without auto-playing; playback pauses when another audio source takes focus and resumes after transient/short interruptions end
- **v5.6** — Sound panel readability and 3D sliders; presets now refresh band levels and dB labels live, and manual band edits clear the preset highlight
- **v5.5** — new iOS-inspired **Glass** theme, top-lit frosted panels and a redesigned Sound panel with preset chips and accent-tinted sliders
- **v5.4** — peak-aware ReplayGain boost, equal-power crossfade, bass and loudness controls
- **v5.3** — play history with play counts, portable build script and one-click ADB installer
- **v5.2** — faster search and scrolling, plus the Porcelain light theme
- **v5.1** — corrected grouped sorting/filtering across Albums, Artists, Genres and Folders
- **v5.0** — Aurora theme, persistent rotation, reliable active-row highlight
- **v4.0** — optional visualizer, Ivory theme, original echo-play icon
- **v3.2** — visualizer bars removed, other motion restored
- **v3.1** — short-lived fully static now-playing experiment
- **v3.0** — complete UI redesign
- **v2.0** — first published feature build

The raw `TheMusicPlayer.apk` on `main` always tracks the latest build. Builds from v5.16
onward are signed with the project release key; earlier APKs were debug-signed. The APK
version now follows the release tag: `v6.5.1` reports `versionName 6.5.1` and
`versionCode 60501`. Builds from `main` between releases use the last tag with a `-dev`
suffix (for example `6.5.1-dev`).

## Included in v2

### High-end interface (v5 refresh)
- **Settings screen** groups playback, audio, library, appearance, tools and backup/restore into sections with live values and toggles; the ⋯ menu keeps playlist/queue actions, sleep timer, Settings and About
- Nine complete UI moods, chosen from a preview list in Settings → Appearance: **Obsidian** (midnight glass), **Ivory** (warm editorial cream, champagne accents, serif display type and a fine gilt rule), **Aurora** (deep teal night, mint light, wide-spaced sans display), **Porcelain** (cool Apple-inspired white/gray glass, blue accent, fine separators and crisp sans type), **Glass** (iOS-inspired dark frosted material with top-lit gradient panels, luminous hairlines, cool blue/indigo gel and iOS blue accents), **Blade Runner** (rain-soaked neon skyline, amber/cyan dual palette, scanlines, monospace titles, square transport keys and a slim fader seek bar), **Tron** (cyan circuits on the Grid: animated perspective floor, glowing horizon, Orbitron display type, disc transport controls and luminous meters) and **Tron: Clu** (the same Grid UI in Clu's orange) and **Tron: Legacy** (cyan and orange together, a dual-colour meter, orange active row and a light CRT scanline/refresh overlay)
- Rebuilt around custom views instead of stock Android buttons: icon-only circular transport controls (square in Blade Runner, neon discs in Tron), navigation chips and a floating glass mini player
- Header uses the JDK crest, recoloured into each theme's ink and accent and framed by that theme's surface, instead of the app-name wordmark; a small "Your Library · N tracks" reference count updates automatically with the library
- Immersive artwork backdrop: the current cover is blurred behind the library and the full player (Android 12+)
- Animated ambient gradient that drifts and recolours from the cover art
- Bottom-sheet player with rounded top corners, drag handle and slide-up motion
- Large rounded cover art, accent-tinted sliders and active-row highlighting
- **Optional spectrum visualizer**: off by default, toggle from the now-playing screen or Settings → Appearance; remembers your choice. Renders as full-width rounded bars with an accent gradient that fades towards the top
- Active track is clearly tinted in every theme, including Ivory; device tilts no longer reset the open player or playback
- Edge-to-edge layout with inset-aware padding, plus predictive back that closes the player or multi-select before leaving the app
- Staggered list entrance animations, springy chip/button feedback and smooth accent crossfades
- Search is debounced, and group counts, artwork, row backgrounds and text keys are cached so filtering and scrolling stay responsive
- Original echo-into-play launcher icon (adaptive on Android 8+, hand-drawn vectors/PNG for older devices)
- Cover art from embedded tags with generated colour-themed placeholders, plus folder.jpg/cover.jpg through a one-time SAF folder picker on modern Android (or direct file reads on Android 12 and older)

### Playback engine
- **Media3 / ExoPlayer** engine: the queue, crossfade, ReplayGain, speed and effects all run on ExoPlayer, with a small PCM processor providing stereo balance
- **Media3 `MediaSession`** transport: the system media card, lock screen and Bluetooth controls get live position plus title/artist/artwork, and their commands are routed back through the app's queue, shuffle and crossfade logic
- **Android Auto / media browsing**: `MusicService` is also a `MediaBrowserService`; Auto (and other media browsers) can browse Songs, Albums, Artists and Playlists with artwork, then start playback that continues through the app's queue. A `playFromMediaId` request opens the full library at the chosen track
- **Voice search**: Auto's spoken query is matched locally against title, artist, album and filename. Album and artist names are recognised before song titles (“play the album Test Album” starts at track one), “play music” starts the library, and “play Ivory” starts the best song match. The app adds no microphone or internet permission
- **Gapless playback when crossfade is off**: the next track is preloaded in the same ExoPlayer playlist, so consecutive album/queue tracks join without silence; crossfade still owns the boundary when enabled
- Queue with shuffle, repeat off/all/one, play-next, add-to-queue, remove and reorder (drag or menu)
- **Crossfade** between tracks with adjustable 2–15 s fade length
- **ReplayGain** volume normalization (track/album tags, with fallback), now peak-aware:
  positive gain is applied as a safe boost without clipping, with a track/album mode toggle; Opus/OGG **R128** gain tags are read as a fallback
- Equal-power crossfade (no mid-fade loudness dip), effects applied to both players during fades
- Per-song playback speed 0.5x-2x, a **10-band graphic equalizer** with presets plus a **parametric EQ** (up to 16 peaking/shelf bands, editable frequency/gain/Q, AutoEQ ParametricEQ/FixedBandEQ/GraphicEQ import, and named profile save/load), a shared ±24 dB preamp, soft limiter, and optional bass boost and loudness sliders in the **Sound** dialog
- **Headphone crossfeed**, mono downmix and left/right swap, and optional **skip silence**
- **A–B repeat** and per-track **bookmarks** from Settings → Tools; bookmarks resume automatically when a track starts
- Optional **duck short prompts**: navigation and notification sounds lower the music instead of pausing it, with normal pause on sustained focus loss
- **Resume after other audio** (on by default): a focus grab that makes no sound (muted feed, player warming up) no longer stops playback; once real audio starts it pauses, then resumes a moment after that source goes quiet. Calls and short prompts still pause immediately
- Sleep timer with a 5-second fade-out, plus an **end of track** stop option; app volume with ReplayGain-aware scaling
- Background foreground-service playback, notification controls, MediaSession + hardware keys

### Library & organization
- Songs, Albums (grid or list), Artists (grid or list), Genres, Folders, Playlists, Queue, Lyrics and Play History views
- **Favorites**, **Recently added** and **Most played** smart views, with search and per-view sorting; **Top** lists only tracks you have played
- The tab strip scrolls the active view into sight, and each empty view explains what to do next
- Albums and Artists show group names and counts, sorted by the field shown in the Sort chip
- Album artist, track, disc and year metadata: compilations stay together, multi-disc albums play in disc/track order, and untagged tracks sort last
- Genre and folder pickers filter their tabs; a genre no longer duplicates its song list
- Playlists can keep their saved order; search covers title, artist, album, folder and filename
- Sorting uses natural per-tab modes (Album for Albums, Artist for Artists, saved Order for Playlists)
- Playlists: create, rename, delete, add songs, save current queue, export/import via SAF file picker
- Library changes are picked up automatically (new, removed or edited files) with the scan running off the main thread; no manual rescan needed
- **Backup to file** saves one JSON snapshot of settings, EQ/channels, playlists, favourites, history, bookmarks and library tag edits; **Restore** replaces them after confirmation and restarts the app
- Restored queues **relink moved tracks by filename** and drop tracks that no longer exist
- **M3U/M3U8 export and M3U/PLS import** for interchanging playlists with other players
- **Multi-select**: long-press a song or use ⋯ → Select songs, then add to queue, add to a playlist, batch-edit tags, favourite or remove in bulk; **All** selects every visible track
- **Tag editing**: single tracks and multi-selections can change title, artist, album, album artist, genre, year, track and disc; edits are stored per track in the app library (Android blocks direct file/database tag writes for apps that do not own the files) and survive rescans
- **Smart playlists**: save named rule sets in the Smart tab — text contains/equals on title, artist, album, folder or album artist; year, duration, play-count, bitrate and sample-rate thresholds; added or last played within N days; format; favourites; played/never played. Conditions are ANDed, editable or removable, and backed up with the rest of the library data
- **CUE sheet albums**: a `.cue` sheet in the selected music folder turns a single-file rip into individual tracks using the sheet's titles, performers, album, year and numbering. Each virtual track carries its own clip range, so playback, seeking, next/previous, the queue and album/artist views behave like separate files; the original whole-file entry is hidden. CUE tracks are read-only (edit the sheet), and bookmarks/tag editing are disabled for them
- Hide folders from the library
- Ringtones, alarms, notifications, podcasts, audiobooks and recorder/voice-note files are excluded from library lists automatically
- Synchronized `.lrc` / `.txt` lyrics with a full lyric pane
- Tag editor for title / artist / album (where the OS permits MediaStore updates)
- Home-screen widget with full-bleed album artwork behind a scrim, title/artist, a live progress line with elapsed/duration and large controls: chevron previous/next and a translucent play/pause disc, all with accent-tinted circular outlines; wide, square and compact layouts are chosen to fit the placed size, tapping the artwork or text opens the app, and Settings → Appearance can pin it directly
- Media notification with large artwork, a music-note small icon, media-style transport actions, the theme accent and public lock-screen visibility
- Open a local audio file by tapping it in another app

No `INTERNET` permission, no ads, no analytics.

## Session restore and history

The app now saves the active queue (as paths, so it survives MediaStore ID changes), the album
artist, track, disc, year and date-added metadata, current track, playback position,
shuffle/repeat, speed, volume, crossfade, ReplayGain, fade length, sleep timer, theme, tab,
sort mode, grid mode, filters and search text. On relaunch the queue and position are restored
without auto-playing; press play to resume. State is written to `SharedPreferences` on every
meaningful change, on `onStop`, and at least every two seconds while playing, so it survives a
process kill as well as a clean exit.

Play history is stored in its own `SharedPreferences` file, one entry per track with a play
count and last-played time. It is available as the **History** tab, newest first, and powers the
**Top** (most played) view. Tapping a row plays from that point in the history; long-press
removes a single entry, and Settings → Library offers **Clear history**.

## Efficiency notes

- State broadcasts are sent every 500 ms instead of every 250 ms; user actions still update immediately.
- Widget updates are skipped entirely when no widget is placed.
- Genre listings are cached after each library scan instead of re-querying MediaStore during filtering.
- Row artwork is decoded on a two-thread executor and delivered to recycled views only if the
  view still represents the same path, avoiding main-thread `MediaMetadataRetriever` stalls while scrolling.
- Library scans run on a single background executor; a debounced `ContentObserver` refreshes after MediaStore changes.
- The 250 ms playback tick stops when paused, the full queue is serialized only when it changes, and position broadcasts run only while the library screen is visible; state saves every 10 s plus pause/stop/destroy.

## Build

Requires a JDK (17+) and the Android SDK (platform 35, build-tools 35.0.0). Point Gradle at
the SDK with `ANDROID_HOME`/`ANDROID_SDK_ROOT` or a local `local.properties` containing
`sdk.dir`. Then:

```
gradlew.bat :app:releaseApk
```

This produces `app/build/outputs/apk/release/app-release.apk` and copies it to
`TheMusicPlayer.apk` at the repository root. `gradlew.bat :app:debugApk` does the same for a
debug build. Everything else (resources, Java, DEX, zipalign, signing) is handled by Android
Gradle Plugin 9.

### Tests and lint

`gradlew.bat :app:testDebugUnitTest` runs the JVM unit tests (currently CUE sheet parsing) and
`gradlew.bat :app:lintDebug` runs Android lint. Both run in CI before the release build, and
lint errors fail the build.

### Release signing

Releases use a dedicated 4096-bit RSA key instead of the debug key. Create it once:

```
powershell -ExecutionPolicy Bypass -File make-keystore.ps1
```

That writes `release.jks` and `keystore.properties` at the repository root. Both are
git-ignored; **back them up somewhere safe** — losing the key means the app can never be
updated under the same identity. Gradle reads `keystore.properties` and signs with that key
automatically, falling back to the debug key only when the file is missing.

Because the release key differs from the debug key, installing over an older debug build needs
a one-time `adb uninstall com.themusicplayer.app` first.

### Continuous integration

`.github/workflows/build.yml` builds the APK on every push and pull request with the same
Gradle tasks. On a `v*` tag it also publishes a GitHub release with the signed APK attached.
The workflow restores the release keystore from repository secrets:

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Base64 of `release.jks` |
| `KEYSTORE_PASSWORD` | Store and key password |
| `KEY_ALIAS` | Key alias (`themusicplayer`) |

Without those secrets (for example on a fork's pull request) the build falls back to the debug
key and skips publication, so nothing leaks and the job still verifies compilation.

To install on a connected phone/emulator (USB debugging enabled), double-click `install.cmd`
or run `adb install -r TheMusicPlayer.apk`. No device is required to produce the APK.

## Source layout

```
AndroidManifest.xml
settings.gradle.kts, build.gradle.kts, gradle.properties
app/build.gradle.kts      module config: SDK levels, signing, dependencies, APK copy
gradlew, gradlew.bat, gradle/wrapper/
make-keystore.ps1         creates the release keystore and passwords
install.cmd               adb install helper
res/layout/widget.xml, widget_compact.xml, widget_square.xml
res/drawable/widget_bg.xml
res/drawable-nodpi/logo.png
res/raw/orbitron.ttf
res/drawable/ic_launcher_foreground.xml
res/mipmap/ic_launcher.png, ic_launcher_round.png
res/mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml
res/xml/widget_info.xml
res/xml/automotive_app_desc.xml   declares media support to Android Auto
res/values/styles.xml, colors.xml
src/com/themusicplayer/app/
    MainActivity.java        UI, browsing, menus, dialogs, animations
    MusicService.java        Media3 playback engine, crossfade, ReplayGain, media session/browser, notification, equalizer
    BalanceProcessor.java    stereo balance, crossfeed, mono and channel swap PCM processor
    EqProcessor.java         graphic/parametric biquad equalizer, preamp and soft limiter PCM processor
    Library.java             MediaStore queries, sorting, filtering, grouping, genres
    Art.java                 embedded cover art, cache, colour extraction, rounded covers
    AmbientBackground.java   animated translucent gradient backdrop
    CrtOverlay.java          light scanline/vignette CRT finish for Tron: Legacy
    Glass.java               frosted-glass, neon and Tron drawables
    Theme.java               UI palettes and typography (incl. Blade Runner, Tron, Tron: Clu)
    VisualizerView.java      optional animated spectrum bars
    MusicWidget.java         home-screen widget
    ReplayGain.java          lightweight ReplayGain tag reader
    Song.java                song model with album artist, track/disc/year and date added
    Playlists.java           persistent playlists in SharedPreferences
    Favorites.java           persistent favourite tracks by path
    History.java             persistent play history with counts and last-played times
    Backup.java              full JSON backup/restore of settings, playlists, favourites and history
    M3u.java                 M3U/M3U8 writer and M3U/PLS reader
    Lyrics.java              .lrc parser
brand/make_icon.ps1          regenerates the launcher icon PNGs
```

Orbitron is © The Orbitron Project Authors and is bundled under the SIL Open Font License 1.1
(see `licenses/orbitron-OFL.txt`).

## Roadmap

Chromecast / Cast SDK integration (needs internet permission and Google Play services),
true gapless decoding for formats that support it, and a Play Store listing.
