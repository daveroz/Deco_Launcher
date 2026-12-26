# Deco Launcher

A lightweight home screen for the Chromecast with Google TV and other Android TV
devices. No ads, no sponsored rows and no accounts. It uses the internet for one thing only, and only if you choose
it: the photos of a [Lightroom album](#background) as the background. The APK is about 500 KB.

![Deco Launcher home screen](docs/preview-home.jpg)

*Previews rendered from the app with made-up music, in the 5.4 look. On your TV, each card has the app's own colour and
logo (the robots stand in for two apps' own icons here).*

## Design

**Nova**, the driver display (the [Nova_Visuals](https://github.com/daveroz/nova_visuals) repository), as Worldly,
LotoLab, Fuji Remote and SAB Monitor have it since their own Nova updates: a black page, flat #12110F cards with
no frames, ecru words, burnt sienna (`#8B5333`) where the remote is, clay (`#C18B68`) for what's current, and Futura
100. (Nova's warm, earthy palette since 5.10.) (Until 4.2 Nova's robot face sat in the top bar too.)

- **A black page**, with the light show over the whole screen, behind both pages.
- **The light is what's playing or in focus.** The light show takes the focused app's own colour. On the
  card of the song that's on, it and the record take the main colour of the album cover, by Nova's rule: deeper where its glow fades into the dark, hot at a
  lamp's core. Apps and covers with no real colour get a cool white; before anything has focus, the light is Nova's
  clay (`#C18B68`, deep `#8E6248`, hot `#E6C7B1`; ice until 4.0). The chrome doesn't take it.
- **A carousel.** One app is large, exactly in the middle of the screen, and the others step back at each side, smaller
  and darker. Under it: a tick for each app with a wider space between the TV's apps and the phone's, then its name.
  The row goes round, so the last app is one press left of the first. A flat bar sits at the top with the clock beside
  it. (Until 5.0 a hero with two rows of cards, after the Apple TV app, and the DECO mark at the top left.)
- **It moves by Budgetwise's and Trip planner's rules.** What moves glides in 460 ms on one ease-out curve, colours fade
  in 480, words roll up into place, and at start-up the cards rise one after another while the light opens from the
  middle. A press sends a glint through the card that arrives and a wave of light across the screen the same way. OK
  grows the card until it covers the screen as the app opens. With the TV's animations turned off (Developer options →
  Animator duration scale), nothing moves.
- **Flat cards.** The tab bar is #12110F with no line round it; nor have the menus and the message (until 5.10 a 1.5 dp
  line). All square. The remote's keys (OK, HOLD OK) are small flat #22201D key caps, with no line round them (until 5.8 black with one).
- **The tab bar is Nova's.** The current tab's word is clay and Bold, the others label grey and Medium, and nothing
  rests under it (until 4.2 a short clay line did). Changing tab, a light glides along the bar's foot from the old
  tab to the new one in 0.9 s, clay, fading at its ends, as along the top of Nova's phone
  tab bar. Every word and icon in the bar has 20 dp of room each side and the dividers stand 6 dp clear of the
  frames, so the gaps either side of a divider match. The mini player's cover is square (rounded until 4.2).
- **Focus is burnt sienna** (`#8B5333`), flat, its words in ecru, in the bar, the menus and the Apps page's buttons and
  chips alike (until 5.10 a grey fill in the bar and a lit frame in the menus).
- **The light show is the background**, on Home and on the Apps page: Worldly's Sound wall on the TV, in the light of the
  app in the middle, or the album cover's. Square lamps in strips three wide, from edge to edge, with hot cores, blooms,
  haze and beams. **While something plays** (in any app), it follows the sound: each lamp column is a part of the music,
  bass on the left and treble on the right, opening up and down from the middle of the screen. **When it's paused, or
  nothing plays,** an airstream crosses it, the same as Worldly's Sound widget. Behind words, and behind the Apps page,
  the lamps are dimmer, so they read with nothing drawn behind them.
- **Cards are flat in the app's colour**, square, with the app's logo in white (or dark, on a light colour), from
  [Simple Icons](https://simpleicons.org) (CC0; each brand belongs to its owner) for about 40 TV apps: Netflix,
  YouTube, Spotify, Max, Apple TV, Plex, Kodi, VLC, Twitch, Crunchyroll, Paramount+, the Play Store and more. Other
  apps get their own primary colour and the one-colour icon Android 13+ apps ship for themed icons, or their own icon.
  (Until 4.0 crystal buttons with a glass rim and 12 dp corners.)
- **The focused card is the brightest thing, with no line round it** on either page: it's in its full colour, and the
  others are darker. On Home it's larger too; on the Apps page no tile changes size, and the panel beside the grid shows
  the app large. (Until 5.1 a white frame on the Apps page, and until 5.2 the focused one grew.) The filter's chips are flat fills too, the
  chosen one lighter.
- **Spaced capitals act, sentences read.** Tabs, keys and small labels (NOW PLAYING, RECENTLY PLAYED) are in spaced
  capitals; everything you read is in sentence case.
- **It's drawn to be cheap**, for TV sticks: the whole light show is two pictures a frame, 30 times a second, and what
  stays still on the record and its sleeve is drawn once. (Until 5.2 each lamp was drawn on its own.)
- **Icons are thin lines**; only the play controls are filled.
- **Type is Futura 100**, Nova's: Text Medium for what you read, Bold for titles, labels and the clock, which is a
  figure: Bold, tabular, a touch tighter, in ecru. It's a licensed face, so its files are never in the repository
  (since 5.9.1): `.github/futura100.tar.enc` holds the two cuts locked with AES-256, and the build unlocks them into
  `app/src/main/res/font/` with the `FUTURA100_KEY` secret, the same one the other Nova apps use; without it the
  theme takes the system's sans. Colours: the page `#000000`, cards `#12110F`,
  hairlines `#2A2824`, ticks `#5C574E`, focus `#8B5333`, the chosen chip `#4A463E`, text `#E9E0D0` / `#BDB6A9` / `#9C958A` / `#7F796F`, clay
  `#C18B68` for what's current or needs a look and sage `#AAA58C` for "fine".

| An app, with the player in the bar | Apps page | Settings |
|---|---|---|
| ![An app in the carousel](docs/preview-app.jpg) | ![Apps page](docs/preview-apps.jpg) | ![Settings menu](docs/preview-menu.jpg) |

### Icon

<img src="docs/icon.png" width="128" alt="Deco Launcher icon">

Deco's mark in the Nova app icon family, beside Worldly's tiles, LotoLab's ball and SAB Monitor's radar: a television
on its stand drawn in one white line, a bar on its screen as the chosen tile's line, on the family's light in steel. Until 3.04 a TV in a crystal ball on deep space.

- It's an adaptive icon, so it works in any shape the system uses (circle, rounded square), and it has a one-colour
  layer for Android's themed icons.
- The TV banner (what Google TV shows in its apps row) has the mark on the left and DECO in spaced Futura capitals.
- Everything is drawn by [`assets/make_icon.py`](assets/make_icon.py) with Nova_Visuals' `tools/app_icon.py` (a copy
  sits beside it; needs numpy and Pillow): run `python3 assets/make_icon.py` from the launcher folder to redraw the
  layers, the themed icon, the banner and `docs/icon.png`.

## What it does

- **Home:** your apps as a carousel, the TV's first, then the phone's. Left and right move it, OK opens the app.
- **Player** in the top bar while something plays (see [Now playing](#now-playing)). It comes first in the bar, so
  going to it never passes a tab.
- **Apps:** every app in a grid four across, 20 on the screen, all of them or just the TV's or the phone's. The one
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

The switch at the top left (Left from the top bar) changes what's behind Home and Apps, and Home's layout with it. The
cards, the words and the player glide from one to the other:

- **Light show:** the cards large in the middle of the screen.
- **Lightroom album:** photos of albums you've shared, over the whole screen, a new one every 5 minutes
  (**⚙ Settings → New photo every** has 15 seconds to an hour). Each photo zooms in very slightly, evenly over
  the whole of its time. The cards are
  a row of small ones at the foot of the screen, with the app's name (or the song and its player) just over them. With a
  song there, Up from the cards goes to its player.

The first time, the switch asks for the album. **⚙ Settings → Lightroom albums** adds more and removes them.
Every photo of all the albums is shown once, in random order, before any comes again; the launcher remembers which, also
after a restart. (Without internet, the ones on the TV repeat.) Under the clock are the photo's album and the day it was taken.

**After 10 minutes without the remote,** the photos have the screen to themselves, over the light show too: everything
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
player appears first in the top bar: the cover (square), "title · artist", play/pause and next. OK on the cover opens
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
and its label as it comes out, brightest nearest the sleeve; and around the square sleeve there's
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

While something plays, in any app, the lights behind both pages follow the sound (see
[Design](#design)): each lamp column is a part of the music, from the bass on the left (40 Hz)
through voices in the middle to the treble on the right (16 kHz), and opens up and down from the middle of the screen
with it, rising quickly and settling back gently, softer toward its ends. They're in the colour of the app in the
middle, or the album cover's on the card of the app that's playing. Paused, or when nothing plays, they go back to the airstream.

All the music shares one volume scale, so a bassy song lights mostly the left and a sung part mostly
the middle. Higher parts get lifted to make up for music naturally carrying far more energy in
the bass.

To follow the real song, Deco listens to what the TV plays through Android's audio visualizer.
Android files that under the microphone permission ("record audio"), but Deco only reads the TV's
own sound, at low detail, and never opens a microphone. Allow it from **⚙ Settings → Audio visualizer** (the
TV asks once), or from Termux:

```bash
adb shell pm grant com.camdeco.launcher android.permission.RECORD_AUDIO
```

**⚙ Settings → Audio visualizer** says what the lamps are doing on your TV:

- **it follows the music**: Deco hears the TV's sound.
- **it moves on its own**: Deco isn't allowed to listen, or the TV keeps its sound private (some
  TVs give apps only silence). The lamps still move while music plays and go dark on pause, but
  they don't follow the song.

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
