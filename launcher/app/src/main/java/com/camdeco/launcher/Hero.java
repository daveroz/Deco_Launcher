package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * What Home says about the app in the middle of the carousel, and the light behind it: the light show over the whole
 * screen, where you are among the apps ({@link TicksView}), and under the card the words. For an app they're its name and
 * what kind it is; for a music app what was played last, taking turns; for the app that's playing, the song or video, with
 * how far through it is and a button that pauses it.
 * <p>
 * An album cover makes the middle card a music card: the cover as an LP in its sleeve, beside the app's own tile and name.
 * Videos, and songs without a cover, leave the app's card as it is.
 */
final class Hero {

    /** Where covers come from; load() calls back on the main thread. */
    interface Images {
        Bitmap cached(String url);

        void load(String url, java.util.function.Consumer<Bitmap> done);
    }

    /** Something recently played, taking turns on the music card: a title, who, when, and its cover. */
    static final class Feature {
        final int id;
        final String title;
        final String detail;
        final String when;
        final String cover;

        Feature(int id, String title, String detail, String when, String cover) {
            this.id = id;
            this.title = title;
            this.detail = detail;
            this.when = when;
            this.cover = cover;
        }
    }

    private static final long ROTATE_MS = 8000;
    private static final long PROGRESS_MS = 500;
    /**
     * How long a new song may wait for its cover: players often send the next song's title a moment before its
     * picture. Until then the LP stays as it is (then it changes properly); only after this does the app's own card
     * come back.
     */
    static final long COVER_WAIT_MS = 1500;

    private final Activity activity;
    private final Handler main;
    /** The ticks and the words; the light show behind them and the carousel in front are views of their own. */
    private final View root;
    private final View text;
    private final TicksView ticks;
    private final LightShowView lights;
    private final PhotoView photo;
    private final CarouselView carousel;
    /** The music card, over the middle card, and what's on it. The record spins while the song plays. */
    private final View music;
    private final View musicTile;
    private final ImageView musicLogo;
    private final TextView musicLabel;
    private final TextView musicApp;
    private final RecordView record;
    /** Whose music card is up, or null. */
    private String musicPackage;
    private final TextView title;
    private final TextView kind;
    private final LinearLayout dots;
    private final View hints;
    private final View progress;
    private final ImageButton play, previous, next;
    private final View time;
    private final TextView elapsed;
    private final ProgressLineView bar;
    private final TextView duration;
    private final float density;

    private boolean visible = true;
    private boolean running = true;
    private boolean lightsOn = true;
    /** Where the words and the player are (dp): from the top under the large card, from the foot over the small ones. */
    private static final float WORDS_TOP = 388, SIDE_TOP = 453, LOW_WORDS = 146, LOW_TICKS = 131;
    private final LinearLayout words;
    private final View side;
    private boolean low;
    private ValueAnimator arranging;
    private List<Feature> features = new ArrayList<>();
    private AppEntry featureApp;
    private int featureIndex;
    private Images images;
    private final Runnable rotate = this::nextFeature;
    /** The cover on screen, so play/pause updates don't fade the same picture again. */
    private String shownSong;
    private Bitmap shownArt;
    /** A new song waiting for its cover. */
    private boolean waitingForCover;
    private boolean waitingPlaying;
    private final Runnable noCover = this::giveUpOnCover;
    /** The song whose progress is showing, or null. */
    private NowPlaying.Track progressTrack;
    private final Runnable tick = this::updateProgress;
    private Scene scene = Scene.idle();
    /** The LP to come once the carousel has stopped (making it takes a moment, which would show in the glide), or null. */
    private Runnable reveal;
    private boolean revealPlaying;

    Hero(Activity activity, Handler main) {
        this.activity = activity;
        this.main = main;
        root = activity.findViewById(R.id.hero);
        root.forceHasOverlappingRendering(false); // see Motion.enter
        text = activity.findViewById(R.id.hero_text);
        words = activity.findViewById(R.id.hero_words);
        side = activity.findViewById(R.id.hero_side);
        words.forceHasOverlappingRendering(false);
        side.forceHasOverlappingRendering(false);
        text.forceHasOverlappingRendering(false);
        ticks = activity.findViewById(R.id.ticks);
        lights = activity.findViewById(R.id.hero_show);
        photo = activity.findViewById(R.id.wallpaper);
        carousel = activity.findViewById(R.id.carousel);
        music = activity.findViewById(R.id.music_card);
        musicTile = activity.findViewById(R.id.music_tile);
        musicLogo = activity.findViewById(R.id.music_logo);
        musicLabel = activity.findViewById(R.id.music_label);
        musicApp = activity.findViewById(R.id.music_app);
        record = activity.findViewById(R.id.hero_record);
        title = activity.findViewById(R.id.hero_title);
        kind = activity.findViewById(R.id.hero_kind);
        dots = activity.findViewById(R.id.hero_dots);
        hints = activity.findViewById(R.id.hero_hints);
        progress = activity.findViewById(R.id.hero_progress);
        play = activity.findViewById(R.id.hero_play);
        previous = activity.findViewById(R.id.hero_previous);
        next = activity.findViewById(R.id.hero_next);
        time = activity.findViewById(R.id.hero_time);
        elapsed = activity.findViewById(R.id.hero_elapsed);
        bar = activity.findViewById(R.id.hero_bar);
        duration = activity.findViewById(R.id.hero_duration);
        bar.setOnFocusChangeListener((v, on) -> elapsed.setTextColor(activity.getColor(on ? R.color.text : R.color.text_soft)));
        density = activity.getResources().getDisplayMetrics().density;
    }

    // ---- Light ----

    /** The scene's colour: the light show, the music card's label, the sleeve's glow, the progress line. */
    void setScene(Scene newScene) {
        scene = newScene;
        lights.setScene(newScene);
        musicLabel.setTextColor(newScene.label);
        if (musicPackage != null) record.setGlow(newScene.key); // one on its way out keeps its own
        bar.setScene(newScene);
    }

    Scene scene() {
        return scene;
    }

    // ---- What to show ----

    /** No apps at all: just the light. */
    void showNothing() {
        stopFeatures();
        stopProgress();
        stopWaiting();
        shownSong = null;
        hideMusic();
        setText(null, null);
        hints.setVisibility(View.GONE);
    }

    /** An app: its name, and what kind of app it is. */
    void showApp(AppEntry app, String kindLabel) {
        stopFeatures();
        stopProgress();
        stopWaiting();
        shownSong = null;
        setText(app.label, kindLabel);
        hints.setVisibility(View.VISIBLE);
        hideMusic();
    }

    /** What was played last in a music app, taking turns: each cover as an LP in its sleeve. */
    void showFeatures(AppEntry app, List<Feature> list, Images source) {
        if (list.isEmpty()) return;
        stopWaiting();
        dressMusic(app, activity.getString(R.string.recently_played));
        if (sameFeatures(list)) return; // already showing these, don't restart the turns
        stopProgress();
        shownSong = null;
        features = new ArrayList<>(list);
        featureApp = app;
        images = source;
        hints.setVisibility(View.VISIBLE);
        buildDots();
        showFeature(0);
    }

    /** What this app is playing. */
    void showTrack(AppEntry app, NowPlaying.Track track) {
        stopFeatures();
        setText(track.title, track.artist != null ? track.artist : app.label);
        showProgress(track);
        String song = track.song();
        if (song.equals(shownSong)) {
            if (waitingForCover) {
                waitingPlaying = track.playing;
                if (track.art != null) { // the new song's cover has come: now the LP changes, properly
                    stopWaiting();
                    shownArt = track.art;
                    showPicture(app, track.art, track.playing, song);
                }
                return;
            }
            // The same song. Players resend its cover as a new picture, or drop it for a moment:
            // a new copy just replaces the picture in place, and a missing one changes nothing.
            if (track.art != null && track.art != shownArt) {
                shownArt = track.art;
                showPicture(app, track.art, track.playing, song);
            }
            revealPlaying = track.playing;
            record.setPlaying(track.playing); // play or pause
            return;
        }
        stopWaiting();
        shownSong = song;
        shownArt = track.art;
        if (track.art != null) {
            showPicture(app, track.art, track.playing, song);
        } else if (showsRecord() && app.packageName.equals(musicPackage)) {
            // The next song's title came before its cover: keep the LP as it is for a moment, rather than taking
            // it away and bringing it straight back.
            waitingForCover = true;
            waitingPlaying = track.playing;
            record.postDelayed(noCover, COVER_WAIT_MS);
        } else {
            hideMusic(); // no cover: the app's own card
        }
    }

    /** No cover came for the new song: the LP goes and the app's own card is back, rather than the last song's cover staying. */
    private void giveUpOnCover() {
        if (!waitingForCover) return;
        waitingForCover = false;
        hideMusic();
    }

    private void stopWaiting() {
        waitingForCover = false;
        record.removeCallbacks(noCover);
    }

    /** Whether a new song is waiting for its cover (for tests). */
    boolean waitingForCover() {
        return waitingForCover;
    }

    static boolean isWide(int width, int height) {
        return width > height * 1.4f;
    }

    private static boolean isWide(Bitmap bitmap) {
        return isWide(bitmap.getWidth(), bitmap.getHeight());
    }

    /**
     * A square picture (an album cover) becomes an LP on the music card; its record comes out and spins while
     * {@code playing}. A wide one (a video's thumbnail) isn't shown: the app's own card stays.
     */
    private void showPicture(AppEntry app, Bitmap bitmap, boolean playing, String song) {
        if (isWide(bitmap)) {
            hideMusic();
        } else {
            showMusic(app, activity.getString(R.string.now_playing_title), bitmap, playing, song);
        }
    }

    /** Which recently played item is on screen (for tests), or null. */
    Feature currentFeature() {
        return features.isEmpty() ? null : features.get(featureIndex);
    }

    // ---- Recently played, taking turns ----

    private void showFeature(int index) {
        featureIndex = index;
        Feature f = features.get(index);
        setText(f.title, f.detail == null ? f.when : f.detail + " · " + f.when);
        // The current item's dash is long and lit. (Plain views need real widths: a
        // wrap_content View would stretch to fill the row.)
        for (int i = 0; i < dots.getChildCount(); i++) {
            View dot = dots.getChildAt(i);
            dot.setActivated(i == index);
            dot.getLayoutParams().width = (int) ((i == index ? 18 : 6) * density);
        }
        dots.requestLayout();
        Bitmap bitmap = images.cached(f.cover);
        if (bitmap != null) {
            setFeatureArt(bitmap);
        } else {
            images.load(f.cover, loaded -> {
                if (features.size() > featureIndex && features.get(featureIndex) == f) setFeatureArt(loaded);
            });
        }
        main.removeCallbacks(rotate);
        if (running && features.size() > 1) main.postDelayed(rotate, ROTATE_MS);
    }

    private void nextFeature() {
        if (features.size() > 1) showFeature((featureIndex + 1) % features.size());
    }

    private void setFeatureArt(Bitmap bitmap) {
        shownSong = null;
        // Played last: the record stays in its sleeve.
        showMusic(featureApp, activity.getString(R.string.recently_played), bitmap, false,
                "feature\n" + features.get(featureIndex).id);
    }

    private void stopFeatures() {
        main.removeCallbacks(rotate);
        features = new ArrayList<>();
        dots.removeAllViews();
        dots.setVisibility(View.GONE);
    }

    private boolean sameFeatures(List<Feature> list) {
        if (list.size() != features.size()) return false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id != features.get(i).id) return false;
        }
        return true;
    }

    private void buildDots() {
        dots.removeAllViews();
        dots.setVisibility(features.size() > 1 ? View.VISIBLE : View.GONE);
        int size = (int) (6 * density);
        for (int i = 0; i < features.size(); i++) {
            View dot = new View(activity);
            dot.setBackgroundResource(R.drawable.hero_dot);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, (int) (2 * density));
            lp.setMarginEnd((int) (4 * density));
            dots.addView(dot, lp);
        }
    }

    // ---- Lifecycle, paging, motion ----

    /** Stops the turns, the light show and the clock while the launcher is in the background. */
    void pause() {
        running = false;
        main.removeCallbacks(rotate);
        main.removeCallbacks(tick);
        lights.setRunning(false);
    }

    void resume() {
        running = true;
        main.removeCallbacks(rotate);
        if (features.size() > 1) main.postDelayed(rotate, ROTATE_MS);
        lights.setRunning(lightsOn);
        if (progressTrack != null) updateProgress();
    }

    /**
     * Home's words over the row of cards at the foot of the screen, the name at the left and the player or the hints at
     * the right (with a photo), or centred under the large card. They fade as the cards pass and settle in the new place.
     */
    void setLow(boolean on, boolean glide) {
        if (low == on) return;
        low = on;
        View[] moved = {words, title, kind, side};
        int[][] was = new int[moved.length][2];
        for (int i = 0; i < moved.length; i++) moved[i].getLocationInWindow(was[i]);
        float ticksWere = ticks.getTranslationY(), ticksGo = on ? LOW_TICKS * density : 0f;
        if (arranging != null) arranging.cancel();
        arranging = null;

        // in line with the switch and the clock over them
        int edge = activity.getResources().getDimensionPixelSize(R.dimen.overscan_v);
        for (View v : new View[]{words, side}) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            boolean left = v == words;
            lp.gravity = on ? Gravity.BOTTOM | (left ? Gravity.LEFT : Gravity.RIGHT) : Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.leftMargin = on && left ? edge : 0;
            lp.rightMargin = on && !left ? edge : 0;
            lp.topMargin = on ? 0 : Math.round((left ? WORDS_TOP : SIDE_TOP) * density);
            lp.bottomMargin = on ? Math.round(LOW_WORDS * density) : 0;
            v.setLayoutParams(lp);
        }
        words.setGravity(on ? Gravity.LEFT : Gravity.CENTER_HORIZONTAL);
        for (TextView v : new TextView[]{title, kind}) v.setMaxWidth(Math.round((on ? 440 : 700) * density));
        for (View v : moved) v.setTranslationX(0f);
        words.setTranslationY(0f);
        side.setTranslationY(0f);
        ticks.setTranslationY(ticksGo);
        paths();
        float shownFrom = words.getAlpha();
        words.setAlpha(1f);
        side.setAlpha(1f);
        if (!glide || !root.isShown()) return;

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                if (low != on) return true; // changed back already
                float[] x = new float[moved.length];
                int[] now = new int[2];
                float wordsY = 0f, sideY = 0f;
                for (int i = 0; i < moved.length; i++) {
                    moved[i].getLocationInWindow(now);
                    x[i] = was[i][0] - now[0];
                    if (moved[i] == title || moved[i] == kind) x[i] -= x[0]; // within the words, which move too
                    if (moved[i] == words) wordsY = was[i][1] - now[1];
                    if (moved[i] == side) sideY = was[i][1] - now[1];
                }
                float wordsFrom = wordsY, sideFrom = sideY;
                arranging = ValueAnimator.ofFloat(1f, 0f);
                arranging.setDuration(Motion.LAYOUT_MS);
                arranging.setInterpolator(Motion.EASE);
                arranging.addUpdateListener(a -> {
                    float left = (float) a.getAnimatedValue();
                    for (int i = 0; i < moved.length; i++) moved[i].setTranslationX(x[i] * left);
                    words.setTranslationY(wordsFrom * left);
                    side.setTranslationY(sideFrom * left);
                    ticks.setTranslationY(ticksGo + (ticksWere - ticksGo) * left);
                    float time = left == 0f ? 1f : (float) a.getCurrentPlayTime() / Motion.LAYOUT_MS;
                    float shown = Math.max(shownFrom * (1f - time / 0.12f), Math.min(1f, (time - 0.35f) / 0.4f));
                    words.setAlpha(Math.max(0f, shown));
                    side.setAlpha(Math.max(0f, shown));
                });
                arranging.start();
                return true;
            }
        });
    }

    /** The light show comes, over the photo, or goes and leaves it. */
    void showLights(boolean on) {
        if (on == lightsOn) return;
        lightsOn = on;
        lights.animate().cancel();
        if (on) {
            lights.setVisibility(View.VISIBLE);
            lights.setRunning(running);
        }
        lights.animate().alpha(on ? 1f : 0f).setDuration(PhotoView.FADE_MS / 2).withEndAction(() -> {
            if (lightsOn) {
                photo.clear(); // the light covers it all
                return;
            }
            lights.setRunning(false);
            lights.setVisibility(View.GONE);
        }).start();
    }

    boolean lightsOn() {
        return lightsOn;
    }

    /** Home's page comes (its words fade in) or goes; the light stays, dimmer behind the Apps page. */
    void setVisible(boolean show) {
        if (visible == show) return;
        visible = show;
        lights.setBehindApps(!show);
        root.setVisibility(show ? View.VISIBLE : View.GONE);
        root.animate().cancel();
        root.setAlpha(show ? 0f : 1f);
        if (show) root.animate().alpha(1f).setDuration(Motion.FADE_MS).start();
    }

    /** At start-up: the light opens from the middle, and the words rise after the cards. */
    void enter() {
        lights.enter();
        ticks.setAlpha(0f);
        ticks.animate().alpha(1f).setStartDelay(270).setDuration(Motion.FADE_MS).start();
        Motion.rise(text, 315);
    }

    /** The app is opening: its card covers the screen and the rest fades; or it's all back. */
    void setOpening(boolean opening) {
        float to = opening ? 0f : 1f;
        ticks.animate().alpha(to).setStartDelay(0).setDuration(Motion.GLIDE_MS).start();
        text.animate().alpha(to).setStartDelay(0).setDuration(Motion.GLIDE_MS).start();
        if (musicPackage != null) music.animate().alpha(to).setDuration(Motion.GLIDE_MS).withEndAction(null).start();
    }

    /** Which of the apps is in the middle; the TV's apps come first, {@code tvApps} of them. */
    void setPlace(int index, int count, int tvApps, int direction) {
        ticks.setCount(count, tvApps);
        ticks.moveTo(index, direction != 0);
        if (direction != 0) lights.sweep(direction);
    }

    // ---- Text ----

    /** The words under the card; new ones roll up into place. */
    private void setText(String titleText, String kindText) {
        say(title, titleText, 0);
        say(kind, kindText, Motion.STEP_MS);
    }

    private static void say(TextView view, String words, long delay) {
        if (android.text.TextUtils.equals(view.getText(), words == null ? "" : words)) return;
        view.setText(words);
        Motion.roll(view, delay);
    }

    // ---- How far through the song ----

    /** Where a part chosen on the line goes. */
    void setSeek(java.util.function.LongConsumer seek) {
        bar.setListener(new ProgressLineView.Listener() {
            @Override
            public void onAim(long at) {
                setIfNew(elapsed, clock(at));
            }

            @Override
            public void onSeek(long at) {
                seek.accept(at);
            }
        });
    }

    /** Back: lets the song be if another part was being chosen. False if none was. */
    boolean cancelSeek() {
        if (!bar.cancelAim()) return false;
        updateProgress();
        return true;
    }

    /** A control the player doesn't take is dim and passed over; not while the remote is on it, or it would jump away. */
    private static void allow(View control, boolean on) {
        if (control.isFocused()) return;
        control.setFocusable(on);
        control.setAlpha(on ? 1f : 0.3f);
    }

    /** What's playing: a button that pauses it takes the place of the remote's hints, and how far through it is if known. */
    private void showProgress(NowPlaying.Track track) {
        hints.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        play.setImageResource(track.playing ? R.drawable.ic_pause : R.drawable.ic_play);
        allow(previous, track.takes(PlaybackState.ACTION_SKIP_TO_PREVIOUS));
        allow(next, track.takes(PlaybackState.ACTION_SKIP_TO_NEXT));
        play.setNextFocusLeftId(previous.isFocusable() ? R.id.hero_previous : R.id.hero_play);
        play.setNextFocusRightId(next.isFocusable() ? R.id.hero_next : R.id.hero_play);
        boolean timed = track.duration > 0;
        boolean seeks = timed && track.takes(PlaybackState.ACTION_SEEK_TO);
        if (progressTrack == null || !progressTrack.song().equals(track.song())) bar.cancelAim(); // that was another song
        if (!timed && bar.isFocused()) play.requestFocus();
        if (!bar.isFocused()) bar.setFocusable(seeks);
        paths();
        bar.setDuration(track.duration);
        time.setVisibility(timed ? View.VISIBLE : View.GONE);
        progressTrack = timed ? track : null;
        if (timed && !clock(track.duration).contentEquals(duration.getText())) {
            String all = clock(track.duration);
            duration.setText(all);
            // As wide as it will ever be in this song, so a new second doesn't lay the whole page out again.
            int wide = (int) Math.ceil(elapsed.getPaint().measureText(all.replaceAll("[0-9]", "0")) + 2 * density);
            elapsed.getLayoutParams().width = Math.max(elapsed.getMinWidth(), wide);
            elapsed.requestLayout();
        }
        updateProgress();
    }

    private void stopProgress() {
        progressTrack = null;
        main.removeCallbacks(tick);
        bar.cancelAim();
        if (progress.hasFocus()) carousel.requestFocus(); // it's about to go
        progress.setVisibility(View.GONE);
        paths();
    }

    /** Where up and down lead: the player is under the large card, but over the row of small ones, with a photo. */
    private void paths() {
        boolean playing = progress.getVisibility() == View.VISIBLE, seeks = playing && bar.isFocusable();
        carousel.setNextFocusDownId(playing ? R.id.hero_play : View.NO_ID);
        carousel.setNextFocusUpId(playing && low ? seeks ? R.id.hero_bar : R.id.hero_play : View.NO_ID);
        for (View button : new View[]{previous, play, next}) {
            button.setNextFocusUpId(low ? R.id.tab_home : R.id.carousel);
            button.setNextFocusDownId(seeks ? R.id.hero_bar : low ? R.id.carousel : button.getId());
        }
        bar.setNextFocusDownId(low ? R.id.carousel : R.id.hero_bar);
    }

    private void updateProgress() {
        main.removeCallbacks(tick);
        NowPlaying.Track track = progressTrack;
        if (track == null) return;
        long at = track.positionAt(SystemClock.elapsedRealtime());
        if (!bar.isAiming()) { // otherwise they show the part being chosen
            setIfNew(elapsed, clock(at));
            bar.setProgress(at / (float) track.duration);
        }
        if (running && track.playing) main.postDelayed(tick, PROGRESS_MS);
    }

    /** Sets these words only when they've changed: setting them again would still lay the page out. */
    private static void setIfNew(TextView view, String words) {
        if (!words.contentEquals(view.getText())) view.setText(words);
    }

    /** 3:58, or 1:02:07 for an hour or more. */
    static String clock(long ms) {
        long seconds = Math.max(0, ms / 1000);
        long h = seconds / 3600, m = seconds / 60 % 60, s = seconds % 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
                : String.format(java.util.Locale.ROOT, "%d:%02d", m, s);
    }

    /** The song's time as shown (for tests). */
    String elapsedText() {
        return progress.getVisibility() == View.VISIBLE && time.getVisibility() == View.VISIBLE ? elapsed.getText().toString() : null;
    }

    // ---- The music card ----

    /** Lays the music card over this app's card, with this cover as an LP. */
    private void showMusic(AppEntry app, String label, Bitmap cover, boolean playing, String song) {
        if (!app.packageName.equals(musicPackage)) {
            record.clear(); // another app's card: it starts with this cover rather than changing to it
            music.animate().cancel();
            music.setAlpha(0f);
            record.setGlow(scene.key);
            musicPackage = app.packageName;
            carousel.setMusicApp(musicPackage);
        }
        dressMusic(app, label);
        music.setVisibility(View.VISIBLE);
        if (reveal != null) main.removeCallbacks(reveal);
        revealPlaying = playing;
        reveal = () -> {
            reveal = null;
            music.animate().alpha(1f).setDuration(280).withEndAction(null).start();
            record.show(new BitmapDrawable(activity.getResources(), cover), revealPlaying, song);
        };
        long wait = carousel.untilStill();
        if (wait > 0) main.postDelayed(reveal, wait);
        else reveal.run();
    }

    /** The app's tile and name on the music card, and whether it's playing or was played last. */
    private void dressMusic(AppEntry app, String label) {
        if (!app.packageName.equals(musicPackage)) return;
        int colour = CardAdapter.cardColour(app.colour);
        musicTile.setBackgroundColor(colour);
        musicLogo.setImageDrawable(AppRepository.copy(app.logo));
        musicLogo.setImageTintList(app.logoKind == AppEntry.LOGO_ICON ? null
                : ColorStateList.valueOf(CardAdapter.logoColour(colour)));
        musicLabel.setText(label);
        musicApp.setText(app.label);
    }

    private void hideMusic() {
        if (musicPackage == null) return;
        musicPackage = null;
        if (reveal != null) main.removeCallbacks(reveal);
        reveal = null;
        music.animate().cancel();
        music.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            music.setVisibility(View.INVISIBLE);
            record.clear();
        }).start();
    }

    // ---- Sound ----

    void setWaveSource(SoundWave source) {
        lights.setSource(source);
    }

    /** The light show follows the sound while something plays; otherwise it plays its patterns. */
    void showWave(boolean follow) {
        lights.setReactive(follow);
    }

    /** Whether the light show is following the sound (for tests). */
    boolean followsSound() {
        return lights.isReactive();
    }

    /** The colour the light show is lit in (for tests). */
    int showColour() {
        return lights.keyColour();
    }

    /** Whether the LP is on screen (for tests). */
    boolean showsRecord() {
        return musicPackage != null && music.getVisibility() == View.VISIBLE;
    }

    RecordView recordForTests() {
        return record;
    }
}
