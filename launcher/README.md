# Deco Launcher

A lightweight home screen for the Chromecast with Google TV and other Android TV
devices. No ads, no sponsored rows and no accounts. It uses the internet for one thing only, and only if you choose
it: the photos of a [Lightroom album](#background) as the background. The APK is about 500 KB.

![Deco Launcher home screen](docs/preview-home.jpg)

*Previews rendered from the app with made-up music, in the 7.1 look. On your TV, each card has the app's own colour and
logo (the robots stand in for two apps' own icons here).*

## Design

**Nova** (the [Nova_Visuals](https://github.com/daveroz/nova_visuals) repository) at a TV's distance: all the colour is in the
light behind everything, and what lies on it is near black, warm white and light grey. (Until 6.0 a black page with square
cards, spaced capitals and burnt sienna where the remote was.)

- **Silk behind everything:** a dark cloth, its folds each swaying once in 15 to 27 seconds (since 7.6), under a fine sprayed grain. **While something
  plays** (in any app) the folds lift where the sound is, bass on the left and treble on the right. Behind words, and behind the
  Apps page, it's darker, so they read with nothing drawn behind them. (6.0 and 6.1 had four other light shows, of square lamps.)
- **The grain is sprayed** (`Grain.java`): the one of [Paper Shaders](https://github.com/paper-design/shaders)' Grain Gradient (Copyright 2026
  Paper, Apache License 2.0; its licence and notice are in `app/src/main/assets/paper/`), written in Java and worked out once. It holds still
  while the silk moves under it. It's never a black speck over the picture: each grain moves the light a little along its own colours, so in the
  green one is yellow, and in the yellow copper. In black there's none, and on average the silk is as bright as it would be without.
- **It has the colours of the app in the middle**, or of the album cover on the card of the song that's on: a fold goes from the
  app's own colour through a line of soft yellow to the colour across from it, as vivid. Another app's fade in as it comes to the middle. Apps and
  covers with no real colour get graphite and silver (`Tones.java`).
- **A drum of apps, over the silk.** One app is large, exactly in the middle of the screen, the others go back round a drum at each
  side, and its far side is seen in the dark through the gaps. Under it the app's name, then a tick for each app with a wider space between the TV's
  apps and the phone's. The row goes round, so the last app is one press left of the first.
- **A straight row, over a photo.** The drum opens into a straight line, which goes small and down to the foot of the screen.
- **The record is lit from inside its sleeve**, as on Worldly's Sound widget: the cover keeps its own colours, and the
  light of the record fades out round the sleeve's mouth, where its corners are square. Its card is bent round the drum as the others are, the record turning.
- **Groups of keys.** At the top are the background's switch, the player while something plays, and the pages with the
  store and the settings: each a card with its keys 4 dp from its edge and from each other. The chosen one is on a lighter ground, which glides to
  the next.
- **Four sizes of type:** 24 sp for the name in the middle, 20 for the clock and a panel's name, 14 for what you press, read or
  choose, 12 for the quiet rest (times, the photo's album and day).
- **Round corners by one rule**, Nova's at 1.33 times a phone's: 16 dp for a card, 12 dp for a key at its card's corners, 8 dp
  for every other key, 10 dp for the Apps page's tiles. A group 12 dp in from its card's edge (the panel's buttons, a menu's rows) is
  8 dp at its corners and 4 inside. Keys are 32 dp high, icons 16.
- **The Apps page stands 32 dp under the bar**, twice the gap between its own blocks, so the bar reads as a thing of its own.
- **Nova's gaps only**: 4 dp in a group, 12 between things, 16 between blocks, 24 from the screen's edge (`NovaSizesTest`).
- **Light grey is where the remote is** (`#6B6963`), in the bar, the menus and the Apps page's buttons alike; what's chosen is `#303236`.
- **It moves by Budgetwise's and Trip planner's rules.** What moves glides in 460 ms on one ease-out curve, the apps come to rest as if on a soft spring, colours fade
  in 480, words roll up into place, and at start-up the cards rise one after another while the silk lights
  up. A press sends a glint through the card that arrives. OK
  grows the card until it covers the screen as the app opens. With the TV's animations turned off (Developer options →
  Animator duration scale), nothing moves.
- **Apps are flat in their own colour**, with the app's logo in white (or dark, on a light colour), from
  [Simple Icons](https://simpleicons.org) (CC0; each brand belongs to its owner) for about 40 TV apps: Netflix,
  YouTube, Spotify, Max, Apple TV, Plex, Kodi, VLC, Twitch, Crunchyroll, Paramount+, the Play Store and more. Other
  apps get their own primary colour and the one-colour icon Android 13+ apps ship for themed icons, or their own icon.
- **The focused app is the brightest**: it's in its full colour, and the others are darker. On Home it's in the middle too; on the Apps
  page it's also a little larger, within the gap round it, and the panel beside the grid shows the app large.
- **Only what's needed.** No titles over what speaks for itself, no hints, nothing said twice. What you read is in sentences, in
  Medium, the clock and the numbers too. Demibold is for a menu's own name and what's chosen, Bold for buttons alone, in capitals (since 7.8); the tabs are written plainly, not in capitals (since 7.9).
  A button is words or an icon, never both.
- **It's drawn to be cheap**, for TV sticks: the whole silk is two small pictures a frame, mixed by one tile of grain, 30 times a second, and what
  stays still on the record and its sleeve is drawn once.
- **Icons are thin lines**; only the play controls are filled.
- **Type is Futura 100**, Nova's, in Text Medium, Demibold and Bold. It's a licensed face, so its files are never in the repository:
  `.github/futura100.tar.enc` holds them locked with AES-256, and the build unlocks them into
  `app/src/main/res/font/` with the `FUTURA100_KEY` secret, the same one the other Nova apps use; without it the
  theme takes the system's sans. Colours: cards `#111214`, keys on them `#1C1D20`, words `#EFE9DF` / `#D8D3C6` / `#C9C2B7` / `#A9A297`, ticks and lines `#EDE8DF`.

| An app, with the player in the bar | Apps page | Settings |
|---|---|---|
| ![An app in the carousel](docs/preview-app.jpg) | ![Apps page](docs/preview-apps.jpg) | ![Settings menu](docs/preview-menu.jpg) |

### Icon

<img src="docs/icon.png" width="128" alt="Deco Launcher icon">

A white television on olive, the music's wave of lamps in copper on its screen and a second screen see-through behind, in one family
with Nova's other apps. (From 6.1 to 7.4 it was silver on olive; before, a television in one white line on steel.)

- It's an adaptive icon, so it works in any shape the system uses (circle, rounded square), and it has a one-colour
  layer for Android's themed icons.
- The TV banner (what Google TV shows in its apps row) has the mark on the left and Deco beside it, in Jost, the open font closest to
  Futura.
- Everything is drawn by [`assets/make_icon.js`](assets/make_icon.js) (needs Playwright and its Chromium): run it from the launcher folder
  to redraw the layers, the themed icon and `docs/icon.png`, and with `banner <font file>` for the banner.

## What it does

- **Home:** your apps round a drum (or in a row under a photo), the TV's first, then the phone's. Left and right move it, OK opens the app.
- **Player** in the top bar while something plays (see [Now playing](#now-playing)). It comes first in the bar, so
  going to it never passes a tab.
- **Apps:** every app in a grid five across, 30 on the screen, all of them or just the TV's or the phone's. The one
  you're on shows large at the left, with its name and what to do with it: **Open**, **Move** (use the arrows to slide it,
  then press OK), **Hide**, **App info** and **Uninstall**. Go left from the grid to reach them. The order you set here
  is used everywhere.
- **The tabs change page on OK**, not as the remote passes them.
- **Hold OK on a card** (or press Menu on remotes that have one):
  - **Hide**, **App info**, **Uninstall**, and on the Apps tab **Move**
- **Play Store** (the bag icon) opens Google Play; it only shows when the Play Store is
  installed. **⚙ Settings** has the TV's own settings first, then the [background](#background), hidden apps, Now playing setup,
  the audio visualizer on/off, and Home button setup.
- **Up**, or **Back** from anywhere, goes to the tabs, always to the current one. Back on the Apps tab goes to Home.
- **Home** while already home brings the first app back to the middle.
- **Play/pause** on the remote controls what's playing.
- **Updates by itself** when apps are installed, removed, updated or disabled.
- **English and Spanish:** it follows the TV's language (Settings → System → Language) and
  switches by itself when you change it.

## Background

The switch at the top left (Left from the top bar) changes what's behind Home and Apps, and Home's layout with it. **Left and
right on the remote move it**; from the photos, right goes on to the tabs. The cards, the words and the player glide from one to the other:

- **Silk:** the cards large in the middle of the screen.
- **Lightroom album:** photos of albums you've shared, over the whole screen, a new one every 5 minutes
  (**⚙ Settings → New photo every** has 15 seconds to an hour). Each photo zooms in very slightly, evenly over
  the whole of its time. The cards are
  a row of small ones at the foot of the screen, with the app's name (or the song and its player) just over them. With a
  song there, Up from the cards goes to its player.

The first time, the switch asks for the album. **⚙ Settings → Lightroom albums**, or OK on the switch while the photos are on, adds more and removes them.
Every photo of all the albums is shown once, in random order, before any comes again; the launcher remembers which, also
after a restart. (Without internet, the ones on the TV repeat.) Under the clock, on one line, are the photo's album and the day it was taken.

**After 10 minutes without the remote,** the photos have the screen to themselves, over the silk too: everything
glides off but the clock, the album and the day. Any button brings it all back, and does nothing else (volume and
playback buttons also do their job). The clock moves a few dp with each photo, so it doesn't burn into the screen. For
this the TV is kept awake while the launcher is open, so its own screen saver doesn't start there. It needs an album.
**⚙ Settings → Photos on their own after 10 min** turns it off, and **Show only the photos now** does it without the wait.

In Lightroom, share the album so anyone with the link can view it, and type the code at the end of its short link
(what comes after `adobe.ly/`, capitals matter) when the launcher asks. From a computer or Termux,
`adb shell input text <code>` types it into the open box.

Only horizontal photos are shown, cropped to the screen, and darkened only at the top for the clock and at the foot for
the cards (all over behind Apps). The list of photos is read again once a day. The last 30 photos shown stay on the TV and take turns when there's no internet. The
link stays on the TV too. Adobe has no official way to read a shared album without signing in, so the launcher reads what
the album's own web page reads: if Adobe changes that page, new photos stop until the launcher is updated.

## Now playing

While Spotify, YouTube (or any app with standard media controls) is playing or paused, a small
player appears first in the top bar: the cover, "title · artist", play/pause and next. OK on the cover opens
the player's own app. When the app that's playing is in the middle of the carousel, its card is the player instead, and
the bar's goes: Spotify's card has the cover as an LP lit in its own colours, with the song and how far through it is
under it. Down reaches its controls: previous, play/pause and next, and Down again the progress line. There, left and
right choose another part of the song, ten seconds a press or faster while held; it goes there when you stop, or on OK,
and Back leaves the song where it was. A control the app doesn't offer is dim (some apps don't let others skip or seek). A YouTube video keeps YouTube's card, with the video's title and
progress under it.

**Recently played.** When nothing is playing, Spotify's (and any music app's) card shows what you
last played in it, taking turns every 8 seconds: the cover as an LP in its sleeve, title, artist
and when. Video thumbnails aren't shown, so video apps keep their own card. The launcher notes each track or video as it plays, even while you're in another app, and
keeps the last 8 per app with their covers on the TV only (nothing is sent anywhere). It needs the
same notification access as the mini player, and fills up as you play things.

Android only shows other apps' media to apps with notification access, and Android TV has no
screen to turn that on, so do it once from Termux:

```bash
adb shell cmd notification allow_listener com.camdeco.launcher/com.camdeco.launcher.MediaListenerService
```

Go back to Home and start some music. **⚙ Settings → Now playing** shows whether access is on. To turn it
off, run the same command with `disallow_listener`.

### The record

The album cover is shown as an LP: the cover is the sleeve. When the song plays, the record slides
out to the left and spins at 33⅓ rpm; on pause it slows to a stop. When the song changes, the
record stops, slides back into the sleeve, the sleeve changes to the new cover, and the new record
slides out and spins. The record is pressed in the light's colour, with grooves and the cover art
on its label, and only changes colour while it's back in the sleeve: the old record goes back in its
own colour and the new one comes out in the new song's, like a different disc. Recently played songs
show their LP with the record in the sleeve.

It's lit as on Worldly's Sound widget. The record is luminous coloured vinyl, with warm light
caught in its grooves in two soft wedges that stay put while it turns, and a soft halo of light
round its edge. The light comes from inside the sleeve rather than from behind it: a dark cover's
bright parts shine as if lit from within, taking on a little of the light's colour (the art keeps
its own colours), with a thin halo hugging them (a bright cover is left as it is), on the sleeve and
on the record's label alike; a line of light runs along the sleeve's mouth and falls on the record
and its label as it comes out, brightest nearest the sleeve; and around the sleeve there's
only a soft glow and a faint rim.

Players often resend the song they're playing, sometimes with a new copy of the cover or for a
moment without one, some drop out for a split second between songs, and many send the next song's
title a moment before its cover. Skipping to another part of a song, Spotify sends it again for a
moment without its cover, or with its logo while the cover loads. Deco goes by the song itself (app,
title, artist and album, allowing for one of those missing for a moment), not the picture, waits 1.5
seconds before deciding something has stopped, keeps a song's cover through a moment without it and
only takes up a different picture for the same song once it has stayed 1.5 seconds, and waits up to
1.5 seconds for a new song's cover (keeping the LP and its light as they are until it comes). A
player pausing for an instant doesn't let another app's paused media take the LP away either. So
none of that sends the record back into its sleeve, flashes the app's card, logo or colour, or
flickers the mini player.

### Audio visualizer

While something plays, in any app, the silk behind both pages follows the sound (see [Design](#design)): its folds lift with
the bass (from 40 Hz) on the left, voices in the middle and the treble (to 16 kHz) on the right, rising quickly and settling back
gently. Paused, or when nothing plays, it falls on its own.

All the music shares one volume scale, so a bassy song lifts mostly the left and a sung part mostly
the middle. Higher parts get lifted to make up for music naturally carrying far more energy in
the bass.

To follow the real song, Deco listens to what the TV plays through Android's audio visualizer.
Android files that under the microphone permission ("record audio"), but Deco only reads the TV's
own sound, at low detail, and never opens a microphone. Allow it from **⚙ Settings → Audio visualizer** (the
TV asks once), or from Termux:

```bash
adb shell pm grant com.camdeco.launcher android.permission.RECORD_AUDIO
```

**⚙ Settings → Audio visualizer** says what the silk is doing on your TV:

- **it follows the music**: Deco hears the TV's sound.
- **it moves on its own**: Deco isn't allowed to listen, or the TV keeps its sound private (some
  TVs give apps only silence). The silk still lifts while music plays and settles on pause, but
  it doesn't follow the song.

The same menu turns the visualizer off. It only runs while it's on screen, so it costs nothing
otherwise.

## Install

One APK works on the Chromecast with Google TV **HD** and **4K**, and on any Android TV running
Android 8.0 or later. Install the same file on each TV. It has no native code, and its layout is
measured in screen-independent units, so it looks the same on a 1080p and a 4K screen.

From Termux on your phone (see the main README for setting up `adb`):

```bash
curl -LO https://github.com/daveroz/Cam-deco/releases/download/launcher-latest/DecoLauncher.apk
adb connect 192.168.x.x:5555
adb install -r DecoLauncher.apk
```

That link always points to the latest build from GitHub Actions (see [Building](#building)).

Then open **Deco Launcher** from the Google TV apps list to try it out.

## Make the Home button open it

On a Chromecast, Google TV keeps the Home button for itself. There are two ways
around that. Try the launcher for a while before using either.

### Option 1: Home button override (keeps Google TV installed)

On the TV, go to **Settings → System → Accessibility → Deco Launcher Home button**
and turn it on. If the switch is greyed out, run this instead:

```bash
adb shell settings put secure enabled_accessibility_services com.camdeco.launcher/com.camdeco.launcher.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

The first command replaces the list of enabled accessibility services. Any other
accessibility service you had on, such as TalkBack, gets turned off.

Each time Google TV's home screen appears, Deco Launcher opens on top of it, so
Google TV may flash for a moment. Panels that Google TV itself opens (from its
home screen app) will also bounce back to Deco Launcher. The service only
watches Google TV's windows and doesn't read anything on screen.

### Option 2: Turn off Google TV (frees the most memory)

The HD model only has 1.5 GB of RAM (the 4K has 2 GB), and Google TV's home screen is the biggest
thing running on it.
The safest way to turn it off is the script in this repo, which makes Deco Launcher Home first,
turns off only the Google TV home screen, checks Home, WiFi, Settings, casting and the rest, and
puts Google TV back by itself if anything goes wrong:

```bash
curl -LO https://raw.githubusercontent.com/daveroz/Cam-deco/ccr-beaea807-gbu79w/scripts/disable-google-tv.sh
bash disable-google-tv.sh 192.168.x.x
```

By hand, in the TV's own command line (or with `adb shell "..."` in front), this one line does
the same and was confirmed on a Chromecast HD. The 4K runs the same Google TV, so use the same line
there. It stops if Deco Launcher isn't installed, and puts Google TV back if Home doesn't open
Deco Launcher:

```
[ -n "$(pm path com.camdeco.launcher)" ] && { cmd package set-home-activity --user 0 com.camdeco.launcher/com.camdeco.launcher.HomeActivity; pm disable-user --user 0 com.google.android.apps.tv.launcherx; pm disable-user --user 0 com.google.android.tungsten.setupwraith; input keyevent KEYCODE_HOME; sleep 5; if dumpsys window | grep mCurrentFocus | grep -q com.camdeco.launcher; then echo "OK: Home opens Deco Launcher"; else echo "Home opened: $(dumpsys window | grep mCurrentFocus)"; pm enable com.google.android.apps.tv.launcherx; pm enable com.google.android.tungsten.setupwraith; echo "Google TV is back on"; fi; } || echo "STOP: Deco Launcher is not installed, nothing was changed"
```

Why the setup app goes too: on a Chromecast with Google TV, four apps can be Home, in this order:
Google TV's home screen (priority 2), Google TV setup's **recovery screen** (`setupwraith`,
priority 1), Deco Launcher (0) and Android's fallback (−1000). With only the home screen off, the
Home button lands on the recovery screen instead of Deco Launcher. (Android doesn't let the
command line turn off just that one screen, only the whole setup app.) To see the list:
`cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME`

To undo:

```bash
bash disable-google-tv.sh 192.168.x.x --undo
# or in the TV's command line:
#   pm enable com.google.android.apps.tv.launcherx; pm enable com.google.android.tungsten.setupwraith
```

**Keep the undo command.** If Deco Launcher is ever uninstalled while Google TV is off, the Home
button does nothing until you run it. With Google TV off, its own features (profiles, the For You
tab, recommendations) are gone. Casting, voice search, Settings and the Play Store are separate
apps and keep working; the script checks them.

## Updating

Download the latest APK again and install it over the old one with `adb install -r DecoLauncher.apk`.
Hidden apps and the order are kept.

Android only installs an update that is signed with the same key as the version already on the TV.
Every build on the `launcher-latest` release is signed with the same key, so they install over each
other. Only install from that link: the **DecoLauncher.apk** artifacts of early GitHub runs (before
the signing key was set up) used a different key.

If the TV says **"package conflicts with an existing package"** (or adb says
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), the copy on the TV has a different key. Replace it once,
making sure the TV keeps a home screen meanwhile (this resets hidden apps and the order):

```bash
adb shell pm enable com.google.android.apps.tv.launcherx   # a home screen while Deco is away
adb uninstall com.camdeco.launcher
adb install DecoLauncher.apk
bash disable-google-tv.sh 192.168.x.x                      # Deco Launcher as Home again
```

## Building

### On GitHub

[`.github/workflows/build.yml`](../.github/workflows/build.yml) runs on every push that changes
`launcher/`, and from **Actions → Build APK → Run workflow**. It runs the tests, builds the release
APK, uploads it as the **DecoLauncher.apk** artifact and, on the default branch, publishes it to the
[`launcher-latest`](https://github.com/daveroz/Cam-deco/releases/tag/launcher-latest) release. The
run's summary shows the version and the signing key's SHA-256 fingerprint.

The signing key lives in one repository secret: **Settings → Secrets and variables → Actions →
New repository secret**, named `DECO_KEYSTORE_BASE64`, holding the keystore file encoded with
`base64 -w0`. It's a standard debug-style keystore (password `android`, alias `androiddebugkey`);
for a different keystore, also add `DECO_KEYSTORE_PASSWORD`, `DECO_KEY_ALIAS` and
`DECO_KEY_PASSWORD`. Without the secret, builds still run but are signed with a throwaway key and
aren't published to the release.

### On your own computer

Needs JDK 21 and the Android SDK with platform 36.

```bash
./gradlew testReleaseUnitTest    # Robolectric tests that drive the launcher with remote key presses
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
```

To sign with the fixed key, point `DECO_KEYSTORE_FILE` at the keystore file first; otherwise the
build uses your computer's debug key.
