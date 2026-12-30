package com.camdeco.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.leanback.widget.VerticalGridView;
import androidx.recyclerview.widget.RecyclerView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The home screen. Home is a carousel ({@link CarouselView}): one app large in the middle of the screen, the others
 * stepping back at each side, with its name, or what it's playing, under it ({@link Hero}). Behind it all a silk
 * follows the sound. The Apps tab shows every app in a grid, where the order can be changed. The bar on top has the
 * player first, then the tabs, which change page on OK.
 *
 * It's drawn in Nova, the driver display: a black page (StageView); the silk and the record in the scene's
 * colour, the focused app's or the album cover's (clay at rest); flat #12110F chrome ({@link Glass}); Futura 100. It moves by
 * the rules of {@link Motion}.
 */
public class HomeActivity extends Activity implements CardAdapter.Listener, Scene.Holder {
    static final int COLUMNS = 5;
    /** Google Play Store, opened from the top bar. */
    static final String PLAY_STORE = "com.android.vending";
    private static final int REQUEST_SOUND = 1;
    /**
     * Players drop their session for a moment between songs or while buffering. Wait this long
     * before hiding the player and leaving the song, so a blip doesn't look like the song ended.
     */
    static final long TRACK_GONE_MS = 1500;
    private static final int PAGE_HOME = 0;
    private static final int PAGE_APPS = 1;
    /** Wait for the remote to settle before swapping the big hero art. */
    private static final long HERO_DELAY_MS = 120;
    /** An app that was opened but never came: the carousel comes back. */
    private static final long OPEN_GIVE_UP_MS = 5000;

    /** The internet, for the album only (tests bring their own). */
    static Album.Web web = Album::open;
    private PhotoView wallpaper;
    private BackgroundSwitch backgroundSwitch;
    /** The switch asked for an album already, since the remote came to it. */
    private boolean albumAsked;
    private Album album;
    private long photoAt;
    /** The photo's album and day, as they're written under the clock; and what's written there now ("" for nothing). */
    private String photoAlbum, photoDay, about = "";
    private final Runnable nextPhoto = () -> syncAlbum(false);
    /** Nobody has used the remote for this long: the photos have the screen to themselves, with the clock. */
    static final long REST_MS = 10 * 60_000;
    private final Runnable rest = () -> {
        if (this.repo.restEnabled()) rest();
    };
    /** Whether it's time for that, and whether everything else has gone (once there's a photo). */
    private boolean resting, alone;
    /** The button that brought everything back: it does nothing else until it's let go. */
    private int wakingKey;
    /** Where the clock is while it's alone, in steps: it moves with each photo, so it never burns into the screen. */
    private int drift;
    /** The menu that's open, or the last one that was. */
    android.app.Dialog sheet;
    private boolean dateOnPhoto;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final ExecutorService imageLoader = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private AppRepository repo;
    private ImageCache images;
    private NowPlaying nowPlaying;
    Hero hero;
    private CardAdapter appsAdapter;
    private CarouselView carousel;
    private VerticalGridView appsGrid;
    private AppPanel panel;
    private View appsPage;
    private View empty;
    private TextView hint;
    private TabBar tabs;
    private StageView stage;
    private FilterRow filters;
    /** Which filter the Apps page is on: its view's id. */
    private int filter = R.id.filter_all;
    /** The apps on show, in order, and how many of Home's (the first ones) are the TV's. */
    private List<AppEntry> visibleApps = new ArrayList<>();
    private int tvCount;
    /** The light on screen, and Home's light (kept while the Apps page shows house light). */
    private Scene scene = Scene.idle();
    private View tabHome;
    private View tabApps;
    private View npBar;
    private View npOpen;
    private ImageView npArt;
    private TextView npTitle;
    private ImageButton npPlay;
    private View storeButton;
    /** What the TV is playing, for the silk. */
    SoundWave soundWave;
    /** The cover of the song that's on, or null; and the light of its colour, once that's known. */
    private Bitmap sceneArt;
    private Scene coverLight;
    /** The app whose cover it is, and what follows if its next cover doesn't come. */
    private String sceneApp;
    private final Runnable sceneWithoutCover = this::lightWithoutCover;
    /** Another app's media stayed in front: the player's card stops showing its song. */
    private final Runnable otherPlayerCheck = this::checkOtherPlayer;
    private boolean resumed;
    /** The song in the mini player, so a moment without its cover doesn't swap in the app icon. */
    private String playerSong;
    /** Whether the mini player shows a cover (not the app's icon), and from which app. */
    private boolean playerHasCover;
    private String playerApp;
    /** No cover came for the mini player's new song: the app's icon stands in. */
    private final Runnable playerIconInstead = () -> {
        NowPlaying.Track now = nowPlaying.track();
        if (isDestroyed() || now == null || now.art != null || !now.song().equals(playerSong)) return;
        npArt.setImageDrawable(appIcon(now.packageName));
        playerHasCover = false;
    };
    private boolean trackGoneSoon;
    private final Runnable trackGone = this::onTrackGone;

    private List<AppEntry> allApps = new ArrayList<>();
    private int page = PAGE_HOME;
    private boolean loaded;
    /** Package of the card being moved, or null when not moving. */
    private String movingPackage;
    AppEntry heroApp;
    /** Whether the hero is showing what's playing (the player's app is in the middle). */
    private boolean heroShowsTrack;

    private final Runnable heroUpdate = () -> {
        // Follow whichever app is in the middle now, not the one that asked: the carousel can move on or
        // refresh in between (hiding an app), and the words must always match the card.
        AppEntry app = carousel.selected();
        if (app != null && app != heroApp) showHero(app);
    };
    private final Runnable closeCard = () -> closeCard(false);
    private final Runnable hideHint = () -> hint.animate().alpha(0f).setDuration(300).start();

    private final Hero.Images heroImages = new Hero.Images() {
        @Override
        public Bitmap cached(String url) {
            return images.cached(url);
        }

        @Override
        public void load(String url, Consumer<Bitmap> done) {
            if (imageLoader.isShutdown()) return;
            imageLoader.execute(() -> {
                Bitmap bitmap = images.load(url);
                main.post(() -> {
                    if (bitmap != null && !isDestroyed()) done.accept(bitmap);
                });
            });
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reload();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        repo = new AppRepository(this);
        images = new ImageCache(this);
        nowPlaying = new NowPlaying(this, main, this::onNowPlayingChanged);
        hero = new Hero(this, main);
        wallpaper = findViewById(R.id.wallpaper);
        backgroundSwitch = findViewById(R.id.background_switch);
        backgroundSwitch.setListener(this::switchBackground);
        backgroundSwitch.setOnClickListener(v -> {
            if (backgroundSwitch.photos()) showAlbums();
        });
        backgroundSwitch.setOnFocusChangeListener((v, on) -> albumAsked = false);
        album = new Album(this, main, web, new Album.Listener() {
            @Override
            public void onPhoto(Bitmap photo, String name, String day) {
                if (isDestroyed() || !photosOn()) return;
                photoAlbum = name;
                photoDay = day(day);
                wallpaper.show(photo);
                if (alone) driftClock(++drift);
                syncWave();
            }

            @Override
            public void onRead(int photos) {
                if (isDestroyed()) return;
                if (album.links().isEmpty()) repo.setBackground(AppRepository.LIGHTS); // it couldn't be read
                syncAlbum(true);
                awaitRest();
                if (photos == 0) showHint(R.string.album_unreadable);
                else showHint(getString(R.string.album_ready, photos));
            }
        });
        hero.setSeek(nowPlaying::seekTo);
        findViewById(R.id.hero_bar).setOnClickListener(v -> {
            if (!((ProgressLineView) v).seekNow()) nowPlaying.playPause();
        });
        soundWave = new SoundWave(this);
        hero.setWaveSource(soundWave);

        stage = findViewById(R.id.stage);
        stage.setLevelSource(findViewById(R.id.hero_show));
        appsPage = findViewById(R.id.apps_page);
        empty = findViewById(R.id.empty);
        hint = findViewById(R.id.hint);
        tabs = findViewById(R.id.tabs);
        tabs.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) v.post(this::fitAbout);
        });
        tabHome = findViewById(R.id.tab_home);
        tabApps = findViewById(R.id.tab_apps);
        dressChrome();

        // Mini player in the top bar.
        npBar = findViewById(R.id.np_bar);
        npOpen = findViewById(R.id.np_open);
        npArt = findViewById(R.id.np_art);
        npArt.setClipToOutline(true);
        npTitle = findViewById(R.id.np_title);
        npPlay = findViewById(R.id.np_play);
        npOpen.setOnClickListener(v -> openPlayer());
        npPlay.setOnClickListener(v -> nowPlaying.playPause());
        findViewById(R.id.np_next).setOnClickListener(v -> nowPlaying.next());
        findViewById(R.id.hero_previous).setOnClickListener(v -> nowPlaying.previous());
        findViewById(R.id.hero_play).setOnClickListener(v -> nowPlaying.playPause());
        findViewById(R.id.hero_next).setOnClickListener(v -> nowPlaying.next());

        // Home: the carousel. The view itself has the remote's focus, and its app is the one in the middle.
        carousel = findViewById(R.id.carousel);
        carousel.setListener(this::onSelected);
        carousel.setOnClickListener(v -> {
            AppEntry app = carousel.selected();
            if (app != null && !carousel.isOpen()) onOpen(app);
        });
        carousel.setOnLongClickListener(v -> {
            AppEntry app = carousel.selected();
            if (app != null && !carousel.isOpen()) onOptions(app);
            return true;
        });

        // Apps: every app in a grid.
        appsGrid = findViewById(R.id.apps_grid);
        appsGrid.setNumColumns(COLUMNS);
        appsGrid.setHorizontalSpacing(getResources().getDimensionPixelSize(R.dimen.card_gap));
        appsAdapter = new CardAdapter(this);
        appsGrid.setVerticalSpacing(getResources().getDimensionPixelSize(R.dimen.card_gap));
        appsGrid.setHasFixedSize(true);
        appsGrid.setAdapter(appsAdapter);
        panel = findViewById(R.id.app_panel);
        findViewById(R.id.panel_open).setSelected(true); // what OK does
        onPanel(R.id.panel_open, this::onOpen);
        onPanel(R.id.panel_move, this::startMove);
        onPanel(R.id.panel_hide, this::hide);
        onPanel(R.id.panel_info, this::openInfo);
        onPanel(R.id.panel_uninstall, this::uninstall);

        filters = findViewById(R.id.filters);
        for (int id : new int[]{R.id.filter_all, R.id.filter_tv, R.id.filter_phone}) {
            findViewById(id).setOnClickListener(v -> setFilter(id));
        }

        tabs.setSelectedTab(tabHome);
        // OK on a tab opens its page and goes into it; just passing a tab changes nothing.
        tabHome.setOnClickListener(v -> openPage(PAGE_HOME));
        tabApps.setOnClickListener(v -> openPage(PAGE_APPS));
        storeButton = findViewById(R.id.tab_store);
        storeButton.setOnClickListener(v -> openPackage(PLAY_STORE));
        findViewById(R.id.tab_settings).setOnClickListener(v -> showLauncherOptions());

        // Refresh when apps are installed, removed, updated, enabled or disabled.
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            // These are protected broadcasts: only the system can send them.
            registerReceiver(packageReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(packageReceiver, filter);
        }

        syncLayout(); // as it was left, with nothing moving
        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        nowPlaying.start(); // also picks up notification access granted while we were away
        hero.resume();
        stage.setRunning(true);
        resumed = true;
        closeCard(false); // still open only if the app we opened never covered us
        syncAlbum(true);
        used();
    }

    @Override
    protected void onPause() {
        if (movingPackage != null) endMove();
        nowPlaying.stop();
        hero.pause();
        stage.setRunning(false);
        resumed = false;
        main.removeCallbacks(nextPhoto);
        main.removeCallbacks(rest);
        wallpaper.stopZoom();
        syncWave();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (used()) for (int id : new int[]{R.id.tabs, R.id.background_switch, R.id.carousel, R.id.hero, R.id.apps_page, R.id.empty}) {
            View v = findViewById(id);
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
        closeCard(true); // out of sight behind the app that opened: everything's back in place for our return
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packageReceiver);
        soundWave.stop();
        loader.shutdownNow();
        imageLoader.shutdownNow();
        album.close();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (alone) { // Home only brings everything back, as any button does
            used();
            return;
        }
        // Home pressed while already on the home screen: back to the top of Home.
        boolean alreadyHome = hasWindowFocus()
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0;
        if (alreadyHome) {
            if (movingPackage != null) endMove();
            closeCard(false);
            showPage(PAGE_HOME);
            carousel.select(0);
            focusHome();
        }
    }

    // ---- Loading and showing apps ----

    private void reload() {
        if (loader.isShutdown()) return;
        loader.execute(() -> {
            List<AppEntry> apps = repo.loadAll();
            boolean hasStore = launchIntent(PLAY_STORE) != null;
            main.post(() -> {
                if (isDestroyed()) return;
                storeButton.setVisibility(hasStore ? View.VISIBLE : View.GONE);
                if (movingPackage != null) endMove();
                repo.sort(apps);
                allApps = apps;
                showApps(true);
            });
        });
    }

    /** Rebuilds the carousel and the grid; refocus keeps focus on the same app of the grid. */
    private void showApps(boolean refocus) {
        Set<String> hidden = repo.getHidden();
        List<AppEntry> visible = new ArrayList<>();
        List<AppEntry> tvApps = new ArrayList<>();
        List<AppEntry> otherApps = new ArrayList<>();
        for (AppEntry app : allApps) {
            if (hidden.contains(app.packageName)) continue;
            visible.add(app);
            if (app.leanback) tvApps.add(app);
            else otherApps.add(app);
        }
        visibleApps = visible;
        tvCount = tvApps.size();
        filters.setVisibility(tvApps.isEmpty() || otherApps.isEmpty() ? View.GONE : View.VISIBLE);
        if (filters.getVisibility() != View.VISIBLE) filter = R.id.filter_all;

        String focusedPackage = focusedPackage();
        // Home: the TV's apps, then the phone's. The app in the middle stays there; if it's gone, the next one comes.
        AppEntry middle = carousel.selected();
        int was = Math.max(0, carousel.index());
        List<AppEntry> row = new ArrayList<>(tvApps);
        row.addAll(otherApps);
        int at = was;
        for (int i = 0; middle != null && i < row.size(); i++) {
            if (row.get(i).packageName.equals(middle.packageName)) at = i;
        }
        carousel.submit(row, at);
        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        if (visible.isEmpty()) {
            heroApp = null;
            heroShowsTrack = false;
            hero.showNothing();
            hero.setPlace(0, 0, 0, 0);
        }
        showGrid();

        if (!loaded) {
            loaded = true;
            if (!row.isEmpty()) showHero(row.get(0));
            focusHome();
            enter();
        } else if (page == PAGE_HOME) {
            if (visible.isEmpty()) focusHome();
        } else if (refocus && focusedPackage != null) {
            focusGridCard(appsAdapter.indexOf(focusedPackage));
        }
    }

    /** The page rises into place as the launcher starts, one block after another. */
    private void enter() {
        Motion.rise(findViewById(R.id.top_bar), 0);
        carousel.enter();
        hero.enter();
    }

    // ---- The Apps page: the app chosen in the grid, and the filter ----

    private void onPanel(int id, java.util.function.Consumer<AppEntry> action) {
        findViewById(id).setOnClickListener(v -> {
            if (panel.app() != null) action.accept(panel.app());
        });
    }

    @Override
    public void onFocused(AppEntry app) {
        choose(app, true);
    }

    /** This app's tile is lit, and the panel shows it, and whether it's being moved. */
    private void choose(AppEntry app, boolean gliding) {
        appsAdapter.choose(app == null ? null : app.packageName);
        String words = app != null && app.packageName.equals(movingPackage) ? getString(R.string.moving) : null;
        panel.show(app, words, gliding);
    }

    /** The apps of the chosen filter, in the grid. */
    private void showGrid() {
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry app : visibleApps) if (inFilter(app)) list.add(app);
        AppEntry was = panel.app();
        int place = was == null ? 0 : Math.max(0, appsAdapter.indexOf(was.packageName));
        int up = filters.getVisibility() == View.VISIBLE ? filter : R.id.tab_apps;
        findViewById(R.id.panel_open).setNextFocusUpId(up);
        appsAdapter.submit(list, up);
        // The same app stays chosen; if it's gone, the one that took its place.
        int now = was == null ? -1 : appsAdapter.indexOf(was.packageName);
        if (now < 0) now = Math.min(place, list.size() - 1);
        if (now >= 0) appsGrid.setSelectedPosition(now);
        choose(now < 0 ? null : list.get(now), false);
        for (int i = 0; i < filters.getChildCount(); i++) {
            TabBar.chosen(filters.getChildAt(i), filters.getChildAt(i).getId() == filter);
        }
    }

    /** A menu's own name, in capitals; an app's or an album's stays as it's written. */
    private String heading(int name) {
        return getString(name).toUpperCase(getResources().getConfiguration().getLocales().get(0));
    }

    private boolean inFilter(AppEntry app) {
        return filter == R.id.filter_all || app.leanback == (filter == R.id.filter_tv);
    }

    private void setFilter(int id) {
        if (filter == id) return;
        filter = id;
        showGrid();
        appsGrid.setSelectedPosition(0);
        choose(appsAdapter.getItemCount() == 0 ? null : appsAdapter.items().get(0), true);
    }

    /** The app whose card has focus, or null when focus is elsewhere. */
    private AppEntry focusedApp() {
        View focused = getWindow().getDecorView().findFocus();
        Object app = focused == null ? null : focused.getTag(R.id.tag_app);
        return app instanceof AppEntry ? (AppEntry) app : null;
    }

    private String focusedPackage() {
        AppEntry app = focusedApp();
        return app == null ? null : app.packageName;
    }

    // ---- Pages and focus ----

    private void showPage(int newPage) {
        if (page == newPage) return;
        if (movingPackage != null) endMove();
        page = newPage;
        boolean home = newPage == PAGE_HOME;
        tabs.setSelectedTab(home ? tabHome : tabApps);
        carousel.setVisibility(home ? View.VISIBLE : View.GONE);
        appsPage.setVisibility(home ? View.GONE : View.VISIBLE);
        hero.setVisible(home);
        wallpaper.setBehindApps(!home);
        updatePlayerBar();
        if (!home) {
            Motion.rise(filters, 0);
            Motion.rise(panel, Motion.STEP_MS);
            Motion.rise(appsGrid, 2 * Motion.STEP_MS);
        }
        syncWave();
    }

    /** A tab's OK: its page, and the remote's focus in it. */
    private void openPage(int newPage) {
        showPage(newPage);
        if (newPage == PAGE_HOME) focusHome();
        else if (!appsGrid.requestFocus()) focusGridCard(appsGrid.getSelectedPosition());
    }

    /** The remote on the carousel, or on the tab when there are no apps. */
    private void focusHome() {
        if (carousel.count() == 0 || !carousel.requestFocus()) tabHome.requestFocus();
    }

    private void focusGridCard(int position) {
        int count = appsAdapter.getItemCount();
        if (count == 0) return;
        int p = Math.max(0, Math.min(position, count - 1));
        appsGrid.setSelectedPosition(p);
        retryFocus(() -> {
            RecyclerView.ViewHolder card = appsGrid.findViewHolderForAdapterPosition(p);
            return card != null && card.itemView.requestFocus();
        }, 10);
    }

    private interface Attempt {
        boolean tryNow();
    }

    /** Lists lay out after a data change; try again shortly if the view isn't there yet. */
    private void retryFocus(Attempt attempt, int attemptsLeft) {
        main.post(() -> {
            if (!attempt.tryNow() && attemptsLeft > 0) {
                main.postDelayed(() -> retryFocus(attempt, attemptsLeft - 1), 30);
            }
        });
    }

    // ---- Hero ----

    /** Another app came to the middle of the carousel. */
    private void onSelected(AppEntry app, int index, int direction) {
        hero.setPlace(index, carousel.count(), tvCount, direction);
        main.removeCallbacks(heroUpdate);
        main.postDelayed(heroUpdate, HERO_DELAY_MS);
    }

    private void showHero(AppEntry app) {
        heroApp = app;
        NowPlaying.Track track = nowPlaying.track();
        if (track != null && app.packageName.equals(track.packageName)) {
            // Spotify, YouTube...: while they play, their card shows what's playing.
            heroShowsTrack = true;
            syncLight();
            hero.showTrack(app, track);
            updatePlayerBar();
            syncWave();
            return;
        }
        heroShowsTrack = false;
        // Music apps (Spotify...) when nothing of theirs is playing: the covers of what you played last.
        List<Hero.Feature> recent = recentlyPlayed(app);
        if (recent.isEmpty()) hero.showApp(app);
        else hero.showFeatures(app, recent, heroImages);
        updatePlayerBar();
        syncWave();
        syncLight();
    }

    /**
     * What was played in this app, newest first, as covers that take turns on its card. Only album
     * covers: a video's thumbnail isn't shown, so video apps keep their own card.
     */
    private List<Hero.Feature> recentlyPlayed(AppEntry app) {
        List<Hero.Feature> list = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (MediaHistory.Item item : MediaHistory.withCovers(this, app.packageName)) {
            java.io.File cover = MediaHistory.coverFile(this, item);
            if (!ImageCache.isCover(cover)) continue;
            String detail = item.subtitle != null && item.album != null ? item.subtitle + " · " + item.album
                    : item.subtitle != null ? item.subtitle : item.album;
            String when = android.text.format.DateUtils.getRelativeTimeSpanString(
                    item.time, now, android.text.format.DateUtils.MINUTE_IN_MILLIS).toString();
            // The card says "Recently played" and "Spotify"; under the title, who and when.
            list.add(new Hero.Feature(item.key().hashCode(), item.title, detail, when, "file:" + cover.getPath()));
        }
        return list;
    }

    // ---- Light ----

    @Override
    public Scene scene() {
        return scene;
    }

    /** Lights the stage and the hero in this scene; the Apps page keeps Home's light. */
    private void applyScene(Scene newScene) {
        if (newScene.sameAs(scene)) return;
        scene = newScene;
        stage.setScene(newScene);
        hero.setScene(newScene);
    }

    /**
     * What lights the stage and the record: the app in the middle's own colour or, on the card of the song that's on,
     * its cover's. That's worked out as soon as the song comes, whichever app is in the middle, so its record always
     * comes out in its own colour.
     */
    private void syncLight() {
        NowPlaying.Track track = nowPlaying.track();
        Bitmap art = track == null ? null : track.art;
        if (art != null && !Hero.isWide(art.getWidth(), art.getHeight())) { // a video's picture is no cover
            main.removeCallbacks(sceneWithoutCover);
            if (!track.packageName.equals(sceneApp)) coverLight = null;
            sceneApp = track.packageName;
            if (art != sceneArt && !loader.isShutdown()) {
                sceneArt = art;
                loader.execute(() -> { // its primary colour, worked out in the background
                    int primary = AppColors.primary(new BitmapDrawable(getResources(), art));
                    main.post(() -> {
                        if (isDestroyed() || sceneArt != art) return;
                        coverLight = Scene.of(primary);
                        lightUp();
                    });
                });
            }
        } else if (track != null && art == null && sceneArt != null && track.packageName.equals(sceneApp)) {
            // A moment without a cover (the player dropped it, or sent the next song's title first): keep the
            // cover's light, unless no cover comes for a while.
            main.removeCallbacks(sceneWithoutCover);
            main.postDelayed(sceneWithoutCover, Hero.COVER_WAIT_MS);
        } else if (track != null || !trackGoneSoon) { // no song may be just a blip
            forgetCover();
        }
        lightUp();
    }

    private void lightUp() {
        if (heroApp == null || heroShowsTrack && sceneArt != null && coverLight == null) return; // it's on its way
        applyScene(heroShowsTrack && coverLight != null ? coverLight : Scene.of(heroApp.colour));
    }

    private void forgetCover() {
        main.removeCallbacks(sceneWithoutCover);
        sceneArt = null;
        coverLight = null;
    }

    /** No cover came back. */
    private void lightWithoutCover() {
        NowPlaying.Track track = nowPlaying.track();
        if (isDestroyed() || track != null && track.art != null) return;
        forgetCover();
        lightUp();
    }

    private AppEntry findApp(String packageName) {
        for (AppEntry app : allApps) {
            if (app.packageName.equals(packageName)) return app;
        }
        return null;
    }

    // ---- Sound wave ----

    /**
     * While something plays, the silk follows its sound, whichever app has focus (with Deco
     * on screen, on either page, and the visualizer on). Paused or nothing playing, it plays its patterns.
     */
    private void syncWave() {
        NowPlaying.Track track = nowPlaying.track();
        // The silk is there until the album's first photo is.
        boolean lights = !photosOn() || !wallpaper.hasPhoto();
        hero.showLights(lights);
        syncLayout();
        boolean listen = resumed && lights && track != null && repo.soundWaveEnabled();
        if (listen) {
            soundWave.start();
            soundWave.setPlaying(track.playing);
        } else {
            soundWave.stop();
        }
        hero.showWave(listen && track.playing);
        if (resting && !alone && resumed && wallpaper.hasPhoto()) setAlone(true);
    }

    // ---- The photos alone ----

    private boolean photosOn() {
        return resting || repo.background() == AppRepository.ALBUM;
    }

    /** Someone's using the TV: everything's back if it had gone, and the wait starts again. True if it had gone. */
    boolean used() {
        boolean was = alone;
        if (resting) {
            resting = false;
            if (alone) setAlone(false);
            syncAlbum(true);
        }
        awaitRest();
        return was;
    }

    /** Waits for {@link #REST_MS} without the remote. The TV would show its own screen saver by then: it's kept awake. */
    private void awaitRest() {
        if (resting) return;
        main.removeCallbacks(rest);
        boolean on = repo.restEnabled() && !album.links().isEmpty();
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (on && resumed) main.postDelayed(rest, REST_MS);
    }

    /** The album's photos, over the silk too; the rest of the screen goes once there's one to see. */
    private void rest() {
        if (!resumed || album.links().isEmpty()) return;
        resting = true;
        syncAlbum(true);
    }

    /** Everything but the photo, the clock and the photo's album and day glides off, or back. */
    private void setAlone(boolean on) {
        alone = on;
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // awaitRest sees to it afterwards
            if (sheet != null && sheet.isShowing()) sheet.dismiss();
            if (movingPackage != null) endMove();
            hero.cancelSeek();
        }
        float away = 24 * getResources().getDisplayMetrics().density;
        for (View v : new View[]{tabs, backgroundSwitch}) leave(v, on, -away);
        for (View v : new View[]{carousel, findViewById(R.id.hero), appsPage, empty}) leave(v, on, away);
        wallpaper.setBare(on);
        wallpaper.setBehindApps(!on && page != PAGE_HOME);
        if (!on) driftClock(drift = 0);
        syncAbout();
    }

    /** Off the screen by fading and gliding a little, or back; it keeps the remote's focus meanwhile. */
    private static void leave(View v, boolean gone, float by) {
        v.animate().cancel();
        v.animate().alpha(gone ? 0f : 1f).translationY(gone ? by : 0f).setStartDelay(0)
                .setDuration(gone ? Motion.LAYOUT_MS : Motion.FADE_MS).setInterpolator(Motion.EASE).start();
    }

    /** A few dp round a small square. */
    private void driftClock(int step) {
        float d = 6 * getResources().getDisplayMetrics().density;
        for (int id : new int[]{R.id.top_bar, R.id.photo_about}) {
            // Not with animate(): syncAbout fades with that, and would stop it halfway.
            android.animation.ObjectAnimator move = android.animation.ObjectAnimator.ofPropertyValuesHolder(findViewById(id),
                    android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_X, step % 4 == 1 || step % 4 == 2 ? -d : 0f),
                    android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, step % 4 >= 2 ? d : 0f));
            move.setAutoCancel(true);
            move.setInterpolator(Motion.EASE);
            move.setDuration(Motion.LAYOUT_MS).start();
        }
    }

    // ---- The background ----

    /** Shows the album's photos from now on, one after another, or stops. */
    private void syncAlbum(boolean quick) {
        main.removeCallbacks(nextPhoto);
        if (photosOn() && resumed) {
            if (!wallpaper.hasPhoto() || !quick) {
                album.next(quick);
                photoAt = SystemClock.uptimeMillis();
            }
            timePhoto();
        }
        syncWave();
    }

    /** The next photo, once this one has had its time. */
    private void timePhoto() {
        main.removeCallbacks(nextPhoto);
        long stay = repo.photoSeconds() * 1000L;
        main.postAtTime(nextPhoto, Math.max(SystemClock.uptimeMillis() + 1000, photoAt + stay));
        wallpaper.zoomOver(stay);
    }

    private String photoTime(int seconds) {
        int unit = seconds < 60 ? R.plurals.seconds : seconds < 3600 ? R.plurals.minutes : R.plurals.hours;
        int count = seconds < 60 ? seconds : seconds < 3600 ? seconds / 60 : seconds / 3600;
        return getResources().getQuantityString(unit, count, count);
    }

    private void showPhotoTimes() {
        List<String> items = new ArrayList<>();
        int now = -1;
        for (int seconds : AppRepository.PHOTO_SECONDS) {
            if (seconds == repo.photoSeconds()) now = items.size();
            items.add(photoTime(seconds));
        }
        Sheet.choose(this, heading(R.string.photo_time_title), items, now, which -> {
            repo.setPhotoSeconds(AppRepository.PHOTO_SECONDS[which]);
            syncAlbum(true);
        });
    }

    /**
     * The switch: the light or the photos, each with its own layout. With no album yet it asks for one, once: pressed again,
     * the remote goes on to the tabs (false).
     */
    private boolean switchBackground(boolean toPhotos) {
        if (toPhotos && album.links().isEmpty()) {
            if (albumAsked) return false;
            albumAsked = true;
            askForAlbum();
            return true;
        }
        repo.setBackground(toPhotos ? AppRepository.ALBUM : AppRepository.LIGHTS);
        syncAlbum(true);
        return true;
    }

    /** With a photo Home's cards are small, at the foot of the screen; over the silk large, in the middle. */
    private void syncLayout() {
        boolean photos = repo.background() == AppRepository.ALBUM;
        boolean low = photos && (wallpaper.hasPhoto() || album.ready()), glide = resumed;
        backgroundSwitch.setPhotos(photos, glide);
        syncAbout();
        syncDate(low || resting && wallpaper.hasPhoto(), glide);
        if (carousel.isLow() == low) return;
        carousel.setLow(low, glide);
        hero.setLow(low, glide);
    }

    private void syncDate(boolean onPhoto, boolean glide) {
        if (dateOnPhoto == onPhoto) return;
        dateOnPhoto = onPhoto;
        // The date is white over a photo: grey would be lost on a bright sky.
        TextView date = findViewById(R.id.date);
        android.animation.ObjectAnimator tint = android.animation.ObjectAnimator.ofArgb(date, "textColor",
                date.getCurrentTextColor(), getColor(onPhoto ? R.color.text : R.color.muted));
        tint.setAutoCancel(true);
        tint.setDuration(glide ? Motion.FADE_MS : 0);
        if (glide && !onPhoto) tint.setStartDelay(Motion.FADE_MS); // once the silk has covered the photo
        tint.start();
    }

    /** Under the clock: the photo's album and the day it was taken. Only on Home, or alone; on Apps the hints are there. */
    private void syncAbout() {
        boolean on = (page == PAGE_HOME || alone) && photosOn() && wallpaper.hasPhoto();
        String name = photoAlbum == null ? "" : photoAlbum, day = photoDay == null ? "" : photoDay;
        String now = on ? name + "\n" + day : "";
        if (now.equals(about)) return;
        about = now;
        View view = findViewById(R.id.photo_about);
        view.animate().cancel();
        view.animate().alpha(0f).setDuration(Motion.FADE_MS / 2).withEndAction(() -> {
            if (!on) return;
            TextView album = findViewById(R.id.photo_album), date = findViewById(R.id.photo_day);
            album.setText(name);
            date.setText(day);
            album.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);
            date.setVisibility(day.isEmpty() ? View.GONE : View.VISIBLE);
            findViewById(R.id.photo_dot).setVisibility(name.isEmpty() || day.isEmpty() ? View.GONE : View.VISIBLE);
            fitAbout();
            view.animate().alpha(1f).setDuration(Motion.FADE_MS).withEndAction(null).start();
        }).start();
    }

    /** The line under the clock keeps 24 dp from the tabs, which are wider while the small player is with them: the album's name gives way. */
    private void fitAbout() {
        TextView album = findViewById(R.id.photo_album), day = findViewById(R.id.photo_day);
        int edge = getResources().getDimensionPixelSize(R.dimen.edge);
        float density = getResources().getDisplayMetrics().density, after = day.getVisibility() == View.GONE ? 0f
                : day.getPaint().measureText(day.getText().toString()) + day.getPaint().measureText("·") + 10 * density;
        float room = (findViewById(R.id.root).getWidth() - tabs.getWidth()) / 2f - 2 * edge - after;
        int most = Math.max(0, Math.round(Math.min(200 * density, room)));
        if (album.getMaxWidth() != most) album.setMaxWidth(most);
    }

    /** 2025-09-30 as people write it here: 30 Sep 2025. Null if it isn't a day. */
    private static String day(String day) {
        if (day == null) return null;
        try {
            java.util.Locale here = java.util.Locale.getDefault();
            return java.time.LocalDate.parse(day).format(java.time.format.DateTimeFormatter.ofPattern(
                    android.text.format.DateFormat.getBestDateTimePattern(here, "dMMMyyyy"), here));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /** The albums whose photos take turns: add one, or choose one to take away. */
    private void showAlbums() {
        List<String> links = album.links(), items = new ArrayList<>();
        if (links.isEmpty()) {
            askForAlbum();
            return;
        }
        for (String link : links) items.add(album.name(link));
        items.add(getString(R.string.album_add));
        items.add(getString(R.string.close));
        Sheet.pick(this, heading(R.string.albums_title), getString(R.string.albums_message), items, which -> {
            if (which < links.size()) showAlbum(links.get(which));
            else if (which == links.size()) askForAlbum();
        });
    }

    private void showAlbum(String link) {
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.album_remove));
        items.add(getString(R.string.cancel));
        Sheet.pick(this, album.name(link), null, items, which -> {
            if (which != 0) return;
            album.remove(link);
            if (album.links().isEmpty()) repo.setBackground(AppRepository.LIGHTS);
            syncAlbum(false); // the photo on show may be one of its
            awaitRest();
        });
    }

    private void askForAlbum() {
        Sheet.ask(this, heading(R.string.album_add), getString(R.string.album_message), Album.SHORT,
                getString(R.string.album_hint), "", getString(R.string.album_use), typed -> {
                    String link = Album.clean(typed);
                    if (link == null) {
                        showHint(R.string.album_not_link);
                        return;
                    }
                    repo.setBackground(AppRepository.ALBUM);
                    showHint(R.string.album_reading);
                    album.add(link);
                    photoAt = SystemClock.uptimeMillis();
                    timePhoto();
                    syncWave();
                });
    }

    private void showSoundWaveSetup() {
        boolean on = repo.soundWaveEnabled();
        String message = getString(R.string.sound_wave_message,
                getString(on ? statusText(soundWave.status()) : R.string.sound_wave_off));
        List<String> items = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (on && !soundWave.hasPermission()) {
            items.add(getString(R.string.sound_wave_allow));
            actions.add(() -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_SOUND));
        }
        items.add(getString(on ? R.string.sound_wave_turn_off : R.string.sound_wave_turn_on));
        actions.add(() -> {
            repo.setSoundWaveEnabled(!on);
            syncWave();
        });
        items.add(getString(R.string.close));
        actions.add(() -> { });
        Sheet.pick(this, heading(R.string.sound_wave_title), message, items, which -> actions.get(which).run());
    }

    private static int statusText(SoundWave.Status status) {
        switch (status) {
            case FOLLOWING:
                return R.string.sound_wave_following;
            case NO_PERMISSION:
                return R.string.sound_wave_no_permission;
            case TV_SILENT:
                return R.string.sound_wave_tv_silent;
            case UNAVAILABLE:
                return R.string.sound_wave_unavailable;
            default:
                return R.string.sound_wave_waiting;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_SOUND) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        soundWave.reset(); // try listening again from scratch
        syncWave();
        showHint(granted ? R.string.sound_wave_allowed : R.string.sound_wave_denied);
    }

    // ---- Now playing ----

    private void onNowPlayingChanged() {
        NowPlaying.Track track = nowPlaying.track();
        if (track == null) {
            // Maybe just a blip: tidy up only if nothing comes back for a moment.
            if (!trackGoneSoon) {
                trackGoneSoon = true;
                main.postDelayed(trackGone, TRACK_GONE_MS);
            }
            return;
        }
        main.removeCallbacks(trackGone);
        trackGoneSoon = false;
        bindPlayer(track);
        MediaHistory.record(this, track); // for "Recently played" on the app's card later
        if (heroApp != null && heroApp.packageName.equals(track.packageName)) {
            main.removeCallbacks(otherPlayerCheck);
            showHero(heroApp); // the player's app is in the middle: show its cover
        } else if (heroShowsTrack) {
            // The player's card shows its song, and another app's media is in front now: maybe only for a
            // moment. Look again shortly rather than taking the LP away and bringing it straight back.
            main.removeCallbacks(otherPlayerCheck);
            main.postDelayed(otherPlayerCheck, TRACK_GONE_MS);
        } else {
            syncLight(); // ready for when its card comes to the middle
        }
        syncWave(); // play and pause
    }

    private void checkOtherPlayer() {
        if (heroApp != null && heroShowsTrack) showHero(heroApp);
    }

    /** Nothing has played for a moment: hide the player and show the focused app again. */
    private void onTrackGone() {
        trackGoneSoon = false;
        if (nowPlaying.track() != null) return;
        bindPlayer(null);
        if (heroShowsTrack && heroApp != null) showHero(heroApp);
        else syncLight();
        syncWave(); // nothing playing: no wave
    }

    /** The mini player in the top bar: cover, "title · artist", play/pause and next. */
    private void bindPlayer(NowPlaying.Track track) {
        if (track == null) {
            updatePlayerBar();
            playerSong = null;
            main.removeCallbacks(playerIconInstead);
            return;
        }
        updatePlayerBar();
        String words = track.artist != null ? track.title + " · " + track.artist : track.title;
        if (!words.contentEquals(npTitle.getText())) npTitle.setText(words);
        if (track.art != null) {
            main.removeCallbacks(playerIconInstead);
            Drawable shown = npArt.getDrawable();
            if (!(shown instanceof BitmapDrawable) || ((BitmapDrawable) shown).getBitmap() != track.art) npArt.setImageBitmap(track.art);
            playerHasCover = true;
        } else if (!track.song().equals(playerSong)) {
            if (playerHasCover && track.packageName.equals(playerApp)) {
                // The next song's title came before its cover: keep the last cover a moment rather than
                // putting the app's icon in and swapping it straight out again.
                main.removeCallbacks(playerIconInstead);
                main.postDelayed(playerIconInstead, Hero.COVER_WAIT_MS);
            } else {
                npArt.setImageDrawable(appIcon(track.packageName)); // a song without a cover
                playerHasCover = false;
            }
        }
        playerSong = track.song();
        playerApp = track.packageName;
        npPlay.setImageResource(track.playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    /**
     * The player is in the bar while something plays, except on Home while the app that's playing is itself in the
     * middle: its card and the words under it are the player then, with their own pause button.
     */
    private void updatePlayerBar() {
        NowPlaying.Track track = nowPlaying.track();
        if (track == null && trackGoneSoon) return; // maybe just a blip: leave it as it is for now
        boolean onItsCard = page == PAGE_HOME && heroShowsTrack && heroApp != null;
        boolean show = track != null && !(onItsCard && heroApp.packageName.equals(track.packageName));
        if (show == (npBar.getVisibility() == View.VISIBLE)) return;
        if (!show && isInPlayer(getWindow().getDecorView().findFocus())) {
            (page == PAGE_HOME ? tabHome : tabApps).requestFocus();
        }
        npBar.setVisibility(show ? View.VISIBLE : View.GONE);
        npBar.animate().cancel();
        npBar.setAlpha(show ? 0f : 1f);
        if (show) npBar.animate().alpha(1f).setDuration(Motion.GLIDE_MS).setInterpolator(Motion.EASE).start();
    }

    private boolean isInPlayer(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            if (v == npBar) return true;
        }
        return false;
    }

    private Drawable appIcon(String packageName) {
        try {
            return getPackageManager().getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** Opens the player's own screen for what's playing, or else just the app. */
    private void openPlayer() {
        PendingIntent session = nowPlaying.sessionActivity();
        if (session != null) {
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    // We're on screen, so let the player come to the front.
                    ActivityOptions options = ActivityOptions.makeBasic();
                    options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    session.send(this, 0, null, null, null, null, options.toBundle());
                } else {
                    session.send();
                }
                return;
            } catch (PendingIntent.CanceledException ignored) {
                // Fall back to launching the app.
            }
        }
        String packageName = nowPlaying.packageName();
        if (packageName != null) openPackage(packageName);
    }

    /** Opens an app by package name: its TV screen if it has one, else its phone one. */
    private void openPackage(String packageName) {
        Intent launch = launchIntent(packageName);
        if (launch != null) open(launch);
        else showHint(R.string.cannot_open);
    }

    private Intent launchIntent(String packageName) {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(packageName);
        return launch != null ? launch : pm.getLaunchIntentForPackage(packageName);
    }

    // ---- Cards ----

    @Override
    public void onOpen(AppEntry app) {
        boolean opened = open(new Intent(Intent.ACTION_MAIN)
                .addCategory(app.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        if (!opened || page != PAGE_HOME) return;
        // The card grows to fill the screen while the app starts behind it.
        carousel.open();
        if (!carousel.isOpen()) return;
        hero.setOpening(true);
        main.postDelayed(closeCard, OPEN_GIVE_UP_MS);
    }

    /** Puts the opened card back in its place. */
    private void closeCard(boolean now) {
        main.removeCallbacks(closeCard);
        if (!carousel.isOpen()) return;
        carousel.close(now);
        hero.setOpening(false);
    }

    @Override
    public void onOptions(AppEntry app) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (page == PAGE_APPS) {
            labels.add(getString(R.string.option_move));
            actions.add(() -> startMove(app));
        }
        labels.add(getString(R.string.option_hide));
        actions.add(() -> hide(app));
        labels.add(getString(R.string.option_app_info));
        actions.add(() -> openInfo(app));
        labels.add(getString(R.string.option_uninstall));
        actions.add(() -> uninstall(app));
        Sheet.pick(this, app.label, null, labels, which -> actions.get(which).run());
    }

    private void openInfo(AppEntry app) {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(app)));
    }

    private void uninstall(AppEntry app) {
        open(new Intent(Intent.ACTION_DELETE, packageUri(app)));
    }

    private void hide(AppEntry app) {
        int gridPosition = appsAdapter.indexOf(app.packageName);
        Set<String> hidden = repo.getHidden();
        hidden.add(app.packageName);
        repo.setHidden(hidden);
        showApps(false);
        if (page == PAGE_APPS) focusGridCard(gridPosition);
        showHint(R.string.hidden_hint);
    }

    // ---- Moving cards (Apps page) ----

    private void startMove(AppEntry app) {
        movingPackage = app.packageName;
        choose(app, true);
        focusGridCard(appsAdapter.indexOf(movingPackage));
        showHint(R.string.move_hint);
    }

    private void moveBy(int delta) {
        int from = appsAdapter.indexOf(movingPackage);
        if (from < 0) {
            endMove();
            return;
        }
        int to = Math.max(0, Math.min(appsAdapter.getItemCount() - 1, from + delta));
        if (to == from) return;
        appsAdapter.move(from, to);
        focusGridCard(to);
    }

    private void endMove() {
        movingPackage = null;
        // The grid may show only some of the apps: those take each other's places, the rest stay where they are.
        List<AppEntry> moved = new ArrayList<>(appsAdapter.items());
        List<AppEntry> order = new ArrayList<>(allApps);
        int next = 0;
        for (int i = 0; i < order.size() && next < moved.size(); i++) {
            if (appsAdapter.indexOf(order.get(i).packageName) >= 0) order.set(i, moved.get(next++));
        }
        repo.saveOrder(order);
        repo.sort(allApps);
        showApps(true); // the carousel follows the new order
    }

    // ---- Launcher menu ----

    private void showLauncherOptions() {
        List<AppEntry> hiddenApps = hiddenApps();
        // The cog in the top bar: the TV's own settings first, then Deco's.
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.option_tv_settings));
        items.add(getString(R.string.albums_title));
        items.add(getString(R.string.option_photo_time, photoTime(repo.photoSeconds())));
        items.add(getString(R.string.option_rest, getString(repo.restEnabled() ? R.string.on : R.string.off)));
        items.add(getString(R.string.option_rest_now));
        items.add(getString(R.string.option_hidden_apps, hiddenApps.size()));
        items.add(getString(R.string.option_now_playing, getString(nowPlaying.hasAccess() ? R.string.on : R.string.off)));
        items.add(getString(R.string.option_sound_wave, getString(repo.soundWaveEnabled() ? R.string.on : R.string.off)));
        items.add(getString(R.string.option_home_setup));
        Sheet.pick(this, null, null, items, which -> {
            switch (which) {
                case 0:
                    open(new Intent(Settings.ACTION_SETTINGS));
                    break;
                case 1:
                    showAlbums();
                    break;
                case 2:
                    showPhotoTimes();
                    break;
                case 3:
                    repo.setRestEnabled(!repo.restEnabled());
                    awaitRest();
                    showHint(repo.restEnabled() ? R.string.rest_on : R.string.rest_off);
                    break;
                case 4:
                    if (album.links().isEmpty()) askForAlbum();
                    else rest();
                    break;
                case 5:
                    showHiddenApps(hiddenApps);
                    break;
                case 6:
                    showNowPlayingSetup();
                    break;
                case 7:
                    showSoundWaveSetup();
                    break;
                default:
                    showHomeSetup();
                    break;
            }
        });
    }

    private void showNowPlayingSetup() {
        String message = getString(R.string.now_playing_message,
                getString(nowPlaying.hasAccess() ? R.string.on : R.string.off));
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.open_notification_access));
        items.add(getString(R.string.close));
        Sheet.pick(this, heading(R.string.now_playing_title), message, items, which -> {
            if (which == 0) open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });
    }

    private List<AppEntry> hiddenApps() {
        Set<String> hidden = repo.getHidden();
        List<AppEntry> result = new ArrayList<>();
        for (AppEntry app : allApps) {
            if (hidden.contains(app.packageName)) result.add(app);
        }
        return result;
    }

    private void showHiddenApps(List<AppEntry> hiddenApps) {
        if (hiddenApps.isEmpty()) {
            showHint(R.string.no_hidden_apps);
            return;
        }
        List<String> labels = new ArrayList<>();
        for (AppEntry app : hiddenApps) labels.add(app.label);
        Sheet.checklist(this, heading(R.string.unhide_title), labels, getString(R.string.unhide), checked -> {
            Set<String> hidden = repo.getHidden();
            for (int i = 0; i < checked.length; i++) {
                if (checked[i]) hidden.remove(hiddenApps.get(i).packageName);
            }
            repo.setHidden(hidden);
            showApps(true);
        });
    }

    private void showHomeSetup() {
        String message = getString(R.string.home_setup_message,
                getString(isDefaultHome() ? R.string.yes : R.string.no),
                getString(isOverrideOn() ? R.string.on : R.string.off));
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.open_accessibility));
        items.add(getString(R.string.close));
        Sheet.pick(this, heading(R.string.option_home_setup), message, items, which -> {
            if (which == 0) open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
    }

    private boolean isDefaultHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null
                && getPackageName().equals(info.activityInfo.packageName);
    }

    private boolean isOverrideOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName service = new ComponentName(this, HomeButtonService.class);
        return enabled.contains(service.flattenToString()) || enabled.contains(service.flattenToShortString());
    }

    // ---- Remote buttons ----

    /** The volume and playback buttons: they do what they say, whatever's on the screen. */
    private static boolean isSoundKey(int code) {
        return code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE
                || code == KeyEvent.KEYCODE_HEADSETHOOK || code >= KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && code <= KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PAUSE;
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        return used() || super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
        return used() || super.dispatchGenericMotionEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (down && event.getRepeatCount() == 0) wakingKey = 0;
        if (used() && down && !isSoundKey(code)) wakingKey = code;
        if (wakingKey == code && code != 0) {
            if (!down) wakingKey = 0;
            return true;
        }
        if (movingPackage != null && isMoveKey(code)) {
            if (down) {
                int sideways = appsGrid.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
                switch (code) {
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        moveBy(-sideways);
                        break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        moveBy(sideways);
                        break;
                    case KeyEvent.KEYCODE_DPAD_UP:
                        moveBy(-COLUMNS);
                        break;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        moveBy(COLUMNS);
                        break;
                    default:
                        endMove(); // OK or Back drops the card where it is
                        break;
                }
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (down && event.getRepeatCount() == 0) goBack();
            return true; // the home screen itself has nowhere to go back to
        }
        if (code == KeyEvent.KEYCODE_MENU) {
            View focused = getWindow().getDecorView().findFocus();
            if (focused != null && focused.getTag(R.id.tag_app) != null) {
                if (event.getAction() == KeyEvent.ACTION_UP) focused.performLongClick();
                return true;
            }
        }
        if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && down && nowPlaying.track() != null) {
            nowPlaying.playPause(); // the remote's play button controls what's playing
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    /** Back, as on Apple TV: from the cards up to the tabs, then from Apps to Home. From an app's panel, to its tile. */
    private void goBack() {
        if (hero.cancelSeek()) return;
        if (panel.hasFocus()) {
            focusGridCard(appsGrid.getSelectedPosition());
            return;
        }
        View focused = getWindow().getDecorView().findFocus();
        boolean inTabs = false;
        for (View v = focused; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            if (v == tabs) {
                inTabs = true;
                break;
            }
        }
        if (!inTabs) {
            (page == PAGE_HOME ? tabHome : tabApps).requestFocus();
        } else if (page == PAGE_APPS) {
            showPage(PAGE_HOME);
            tabHome.requestFocus();
        }
    }

    private static boolean isMoveKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BACK:
                return true;
            default:
                return false;
        }
    }

    // ---- Helpers ----

    /** Starts it; false (and says so) if that can't be done. */
    private boolean open(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            showHint(R.string.cannot_open);
            return false;
        }
    }

    private static Uri packageUri(AppEntry app) {
        return Uri.fromParts("package", app.packageName, null);
    }

    /**
     * The chrome in Nova ({@link Glass}): the groups of keys and the message are flat, near black cards, and the lighter ground
     * under the chosen tab glides to it ({@link TabBar}).
     */
    private void dressChrome() {
        tabs.setFrame(new Glass.Card(this));
        for (int id : new int[]{R.id.np_bar, R.id.filters, R.id.hint}) findViewById(id).setBackground(new Glass.Card(this));
        // The keys of each group, rounder at its ends.
        int[][] flat = {{R.id.tab_home, Glass.START}, {R.id.tab_apps, Glass.NONE}, {R.id.tab_store, Glass.NONE}, {R.id.tab_settings, Glass.END},
                {R.id.np_open, Glass.START}, {R.id.np_play, Glass.NONE}, {R.id.np_next, Glass.END}};
        for (int[] key : flat) findViewById(key[0]).setBackground(Glass.flat(this, key[1]));
        int[][] own = {{R.id.hero_previous, Glass.START, Glass.CARD}, {R.id.hero_play, Glass.NONE, Glass.CARD}, {R.id.hero_next, Glass.END, Glass.CARD},
                {R.id.filter_all, Glass.START, 0}, {R.id.filter_tv, Glass.NONE, 0}, {R.id.filter_phone, Glass.END, 0}};
        for (int[] key : own) findViewById(key[0]).setBackground(Glass.key(this, key[1], key[2]));
        int[][] inside = {{R.id.panel_open, Glass.START_TOP | Glass.END_TOP, Glass.PICKED}, {R.id.panel_move, Glass.NONE, Glass.RAISED}, {R.id.panel_hide, Glass.NONE, Glass.RAISED},
                {R.id.panel_info, Glass.START_BOTTOM, Glass.RAISED}, {R.id.panel_uninstall, Glass.END_BOTTOM, Glass.RAISED}};
        for (int[] key : inside) findViewById(key[0]).setBackground(Glass.insideKey(this, key[1], key[2]));
    }

    /** A short message on a card at the bottom of the screen. */
    private void showHint(int message) {
        showHint(getString(message));
    }

    private void showHint(CharSequence message) {
        hint.setText(message);
        hint.animate().cancel();
        hint.animate().alpha(1f).setDuration(150).start();
        main.removeCallbacks(hideHint);
        main.postDelayed(hideHint, 3500);
    }
}
