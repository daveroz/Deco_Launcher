package com.camdeco.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.provider.Settings;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowInstrumentation;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowVisualizer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Drives the launcher the way a remote would, on a simulated 1080p TV. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w960dp-h540dp-land-television-xhdpi")
public class HomeActivityTest {
    private static final String NETFLIX = "com.netflix.ninja";
    private static final String YOUTUBE = "com.google.android.youtube.tv";
    private static final String PRIME = "com.amazon.amazonvideo.livingroom";
    private static final String SPOTIFY = "com.spotify.tv.android";
    private static final String VLC = "org.videolan.vlc";

    private ShadowPackageManager packages;

    @Before
    public void installApps() throws Exception {
        // A TV driven by a remote is never in touch mode, so D-pad focus is visible.
        ShadowInstrumentation.getInstrumentation().setInTouchMode(false);
        MediaHistory.resetCache();
        packages = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        installApp(NETFLIX, "Netflix", Intent.CATEGORY_LEANBACK_LAUNCHER);
        installApp(YOUTUBE, "YouTube", Intent.CATEGORY_LEANBACK_LAUNCHER);
        installApp(PRIME, "Prime Video", Intent.CATEGORY_LEANBACK_LAUNCHER);
        installApp(VLC, "VLC", Intent.CATEGORY_LAUNCHER); // phone-style app
    }

    private void installApp(String pkg, String label, String category) throws Exception {
        ComponentName component = new ComponentName(pkg, pkg + ".Main");
        ActivityInfo info = packages.addActivityIfNotPresent(component);
        info.nonLocalizedLabel = label;
        info.applicationInfo.nonLocalizedLabel = label;
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(category);
        packages.addIntentFilterForActivity(component, filter);
    }

    @Test
    public void homeIsACarouselOfTheTvsAppsThenThePhones() throws Exception {
        HomeActivity home = start().get();
        assertEquals(List.of(NETFLIX, PRIME, YOUTUBE, VLC), row(home));
        // The first app is in the middle, with the remote on it, and its name under it.
        assertEquals(carousel(home), focus(home));
        assertEquals(NETFLIX, home.heroApp.packageName);
        assertEquals("Netflix", text(home, R.id.hero_title));
        assertEquals("nothing more than its name", "", text(home, R.id.hero_kind));
        // It's exactly in the middle of the screen; its neighbours go back round the drum at each side.
        float dp = home.getResources().getDisplayMetrics().density;
        android.graphics.RectF middle = place(home, NETFLIX), right = place(home, PRIME), left = place(home, VLC);
        assertEquals(480 * dp, middle.centerX(), 1);
        assertEquals(270 * dp, middle.centerY(), 1);
        assertEquals(320 * dp, middle.width(), 1);
        assertEquals(270 * dp, right.centerY(), 1);
        assertEquals("the last app is one press left of the first", 480 * dp - left.centerX(), right.centerX() - 480 * dp, 1);
        assertTrue(right.left > middle.right && right.width() < middle.width());
    }

    @Test
    public void leftAndRightMoveTheRowWhichGoesRound() throws Exception {
        HomeActivity home = start().get();
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Prime Video", text(home, R.id.hero_title));
        press(home, KeyEvent.KEYCODE_DPAD_LEFT);
        press(home, KeyEvent.KEYCODE_DPAD_LEFT); // from the first app to the last
        assertEquals("VLC", text(home, R.id.hero_title));
        assertEquals("", text(home, R.id.hero_kind));
        float dp = home.getResources().getDisplayMetrics().density;
        assertEquals("the card glided into the middle", 480 * dp, place(home, VLC).centerX(), 1);
        assertEquals(3f, ((TicksView) home.findViewById(R.id.ticks)).at(), 0f);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Netflix", text(home, R.id.hero_title));
        assertEquals("the remote never left the row", carousel(home), focus(home));
    }

    @Test
    public void severalPressesBeforeItSettlesLandOnTheRightApp() throws Exception {
        HomeActivity home = start().get();
        for (int i = 0; i < 6; i++) {
            home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40));
        }
        assertEquals(YOUTUBE, carousel(home).selected().packageName); // once round, and two more
        idle();
        assertEquals("YouTube", text(home, R.id.hero_title));
        float dp = home.getResources().getDisplayMetrics().density;
        assertEquals(480 * dp, place(home, YOUTUBE).centerX(), 1);
    }

    @Test
    public void withTwoAppsTheRowStopsAtItsEnds() throws Exception {
        new AppRepository(RuntimeEnvironment.getApplication()).setHidden(java.util.Set.of(YOUTUBE, VLC));
        HomeActivity home = start().get();
        assertEquals(List.of(NETFLIX, PRIME), row(home));
        press(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("Netflix", text(home, R.id.hero_title));
        assertEquals(carousel(home), focus(home));
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Prime Video", text(home, R.id.hero_title));
    }

    @Test
    public void withoutAppsItSaysSoAndTheTabsStillWork() throws Exception {
        HomeActivity home = start().get();
        for (int i = 0; i < 4; i++) {
            carousel(home).performLongClick();
            choose("Hide");
        }
        assertEquals(View.VISIBLE, home.findViewById(R.id.empty).getVisibility());
        assertEquals("", text(home, R.id.hero_title));
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        // Bringing one back brings the carousel back.
        home.findViewById(R.id.tab_settings).performClick();
        choose("Hidden apps: 4");
        choose("YouTube");
        choose("Show again");
        assertEquals("YouTube", text(home, R.id.hero_title));
        assertEquals(View.GONE, home.findViewById(R.id.empty).getVisibility());
    }

    @Test
    public void openingAnAppGrowsItsCardOverTheScreenAndItsBackInPlaceOnReturn() throws Exception {
        ActivityController<HomeActivity> controller = start();
        HomeActivity home = controller.get();
        float dp = home.getResources().getDisplayMetrics().density;
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull(shadowOf(home).getNextStartedActivity());
        android.graphics.RectF open = place(home, NETFLIX);
        assertTrue("covers the screen", open.left <= 0 && open.top <= 0 && open.right >= 960 * dp && open.bottom >= 540 * dp);
        assertEquals("the words fade", 0f, home.findViewById(R.id.hero_text).getAlpha(), 0.01f);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("it's opening: the row stays put", NETFLIX, carousel(home).selected().packageName);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNull("nor does it open twice", shadowOf(home).getNextStartedActivity());

        controller.pause().stop();
        assertEquals(320 * dp, place(home, NETFLIX).width(), 1);
        controller.restart().start().resume();
        idle();
        assertEquals(1f, home.findViewById(R.id.hero_text).getAlpha(), 0.01f);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Prime Video", text(home, R.id.hero_title));
    }

    @Test
    public void ifTheAppNeverComesTheCardGoesBack() throws Exception {
        HomeActivity home = start().get();
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(carousel(home).isOpen());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6));
        assertFalse(carousel(home).isOpen());
        float dp = home.getResources().getDisplayMetrics().density;
        assertEquals(320 * dp, place(home, NETFLIX).width(), 1);
    }

    @Test
    public void withTheTvsAnimationsOffNothingMovesButEverythingWorks() throws Exception {
        animationSpeed(0f);
        try {
            HomeActivity home = start().get();
            home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(17)); // the next frame
            float dp = home.getResources().getDisplayMetrics().density;
            assertEquals("there at once", 480 * dp, place(home, PRIME).centerX(), 1);
            idle();
            assertEquals("Prime Video", text(home, R.id.hero_title));
            assertEquals(1f, home.findViewById(R.id.hero_title).getAlpha(), 0f);
            press(home, KeyEvent.KEYCODE_DPAD_CENTER);
            assertNotNull(shadowOf(home).getNextStartedActivity());
            assertFalse("no card over the screen", carousel(home).isOpen());
        } finally {
            animationSpeed(1f);
        }
    }

    @Test
    public void passingATabChangesNothingOkOpensItsPage() throws Exception {
        HomeActivity home = start().get();
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(home.findViewById(R.id.tab_apps), focus(home));
        assertEquals("still Home", View.VISIBLE, carousel(home).getVisibility());
        assertTrue(home.findViewById(R.id.tab_home).isSelected());
        remote(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(View.VISIBLE, home.findViewById(R.id.apps_page).getVisibility());
        assertTrue(home.findViewById(R.id.tab_apps).isSelected());
        assertEquals("on the first app", gridCard(home, 0), focus(home));
    }

    @Test
    public void thePlayerComesFirstSoReachingItNeverChangesTab() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", null);
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.np_next), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.np_play), focus(home));
        assertEquals("the page and the words stay", "Netflix", text(home, R.id.hero_title));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.np_open), focus(home));
        assertTrue(home.findViewById(R.id.tab_home).isSelected());
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(carousel(home), focus(home));

        // It stops while the remote is on it: the remote lands on the tab, not nowhere.
        home.findViewById(R.id.np_play).requestFocus();
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
    }

    @Test
    public void aBlipDoesNotTakeThePlayerOutOfTheBar() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", null);
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        carousel(home).move(1);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); // half a second later, on another card
        assertEquals(View.VISIBLE, home.findViewById(R.id.np_bar).getVisibility());
        afterTheGrace();
        assertEquals(View.GONE, home.findViewById(R.id.np_bar).getVisibility());
    }

    @Test
    public void onItsOwnCardTheSongHasItsPauseButtonUnderIt() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Speed", "Bad Colours", null);
        assertEquals(View.VISIBLE, home.findViewById(R.id.np_bar).getVisibility());
        go(home, SPOTIFY);
        assertEquals("the card is the player now", View.GONE, home.findViewById(R.id.np_bar).getVisibility());
        View pause = home.findViewById(R.id.hero_play);
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(pause, focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.hero_previous), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(carousel(home), focus(home));
        // On the Apps page the bar has it again.
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals(View.VISIBLE, home.findViewById(R.id.np_bar).getVisibility());
    }

    @Test
    public void theAppsColourDoesNotShowRoundTheMusicCard() throws Exception {
        for (String name : new String[]{"One", "Two", "Three", "Four"}) installApp("com.example." + name, name, Intent.CATEGORY_LEANBACK_LAUNCHER);
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Speed", "Bad Colours", android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888));
        go(home, SPOTIFY);
        idle();
        View music = home.findViewById(R.id.music_card);
        assertEquals(View.VISIBLE, music.getVisibility());
        android.graphics.RectF card = place(home, SPOTIFY);
        assertTrue("under it, a touch smaller", card.width() < music.getWidth() * music.getScaleX() - 4);
        // Away from the middle the music card is gone, and the app's own is as large as any other there.
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        idle();
        CarouselView row = carousel(home);
        assertEquals(View.INVISIBLE, music.getVisibility());
        assertEquals(row.card((row.indexOf(SPOTIFY) + 2) % row.count()).getScaleX(), row.card(row.indexOf(SPOTIFY)).getScaleX(), 0.001f);
    }

    /** How far down the window something is (px). */
    private static int top(View view) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        return at[1];
    }

    @Test
    public void whatsAtTheLeftOfTheAppsPageIsLevelWithTheGrid() throws Exception {
        HomeActivity both = start().get();
        both.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals("the filters", top(gridCard(both, 1)), top(both.findViewById(R.id.filters)));
        installApp(VLC, "VLC", Intent.CATEGORY_LEANBACK_LAUNCHER); // only TV apps now: nothing to filter
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals(View.GONE, home.findViewById(R.id.filters).getVisibility());
        assertEquals("the panel", top(gridCard(home, 1)), top(home.findViewById(R.id.app_panel)));
    }

    @Test
    public void theAlbumIsCloseUnderTheClockAndClearOfTheTabs() throws Exception {
        HomeActivity home = start().get();
        float dp = home.getResources().getDisplayMetrics().density;
        View clock = home.findViewById(R.id.clock), about = home.findViewById(R.id.photo_about), tabs = home.findViewById(R.id.tabs);
        float under = (top(about) - top(clock) - clock.getHeight()) / dp;
        assertTrue("one block with the clock: " + under, under >= 0 && under <= 6);

        ((TextView) home.findViewById(R.id.photo_album)).setText("A very long name for an album of photos of the mountains");
        ((TextView) home.findViewById(R.id.photo_day)).setText("30 Sept 2025");
        for (int wide : new int[]{0, 500}) { // as wide as with the small player
            tabs.setMinimumWidth(Math.round(wide * dp));
            idle();
            idle();
            int[] at = new int[2], tabsAt = new int[2];
            about.getLocationInWindow(at);
            tabs.getLocationInWindow(tabsAt);
            assertTrue("the tabs are " + wide, tabs.getWidth() >= wide * dp - 1);
            assertTrue(wide + ": " + (at[0] - tabsAt[0] - tabs.getWidth()) / dp, at[0] - tabsAt[0] - tabs.getWidth() >= 23 * dp);
        }
    }

    @Test
    public void theAppsPageShowsThirtyAtOnceAndFilters() throws Exception {
        for (int i = 0; i < 26; i++) installApp("com.example.app" + (char) ('a' + i), "Z app " + (char) ('A' + i), Intent.CATEGORY_LAUNCHER);
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals(30, grid(home).size());
        int[] at = new int[2];
        View last = gridCard(home, 29), root = home.findViewById(R.id.root), panel = home.findViewById(R.id.app_panel);
        last.getLocationInWindow(at);
        // Six rows of five, whole, with the same room under them as at the sides.
        int side = root.getWidth() - at[0] - last.getWidth();
        assertEquals(24 * home.getResources().getDisplayMetrics().density, side, 1);
        assertEquals("the same gap below as at the right", side, root.getHeight() - at[1] - last.getHeight(), 1);
        panel.getLocationInWindow(at);
        assertEquals("and at the left", side, at[0], 1);
        assertEquals("the panel ends where the tiles do", side, root.getHeight() - at[1] - panel.getHeight(), 1);

        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.filter_all), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        remote(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(List.of(NETFLIX, PRIME, YOUTUBE), grid(home));
        home.findViewById(R.id.filter_phone).performClick();
        assertEquals(27, grid(home).size());

        // Moving one of a filtered list only changes places within it.
        home.findViewById(R.id.filter_tv).performClick();
        idle();
        gridCard(home, 0).requestFocus();
        gridCard(home, 0).performLongClick();
        choose("Move");
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(List.of(PRIME, NETFLIX, YOUTUBE), grid(home));
        home.findViewById(R.id.filter_all).performClick();
        assertEquals(List.of(PRIME, NETFLIX, VLC, YOUTUBE), grid(home).subList(0, 4));
        assertEquals(30, grid(home).size());
    }

    @Test
    public void theWordsFollowTheAppInTheMiddle() throws Exception {
        HomeActivity home = start().get();
        go(home, YOUTUBE);
        idle();
        assertEquals(YOUTUBE, home.heroApp.packageName);
        go(home, VLC);
        idle();
        assertEquals(VLC, home.heroApp.packageName);
    }

    @Test
    public void theWordsFollowWhenTheMiddleCardChangesApp() throws Exception {
        HomeActivity home = start().get(); // Netflix highlighted
        carousel(home).performLongClick();
        choose("Hide");
        idle();
        // The same spot now holds Prime Video; the hero must follow it.
        AppEntry highlighted = (AppEntry) focus(home).getTag(R.id.tag_app);
        assertEquals(PRIME, highlighted.packageName);
        assertEquals(PRIME, home.heroApp.packageName);
    }

    @Test
    public void appsTabMovesCardsAndTheOrderIsUsedEverywhere() throws Exception {
        ActivityController<HomeActivity> controller = start();
        HomeActivity home = controller.get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals(View.VISIBLE, home.findViewById(R.id.apps_page).getVisibility());
        assertEquals(View.GONE, carousel(home).getVisibility());
        assertEquals(View.GONE, home.findViewById(R.id.hero).getVisibility());
        assertEquals(List.of(NETFLIX, PRIME, VLC, YOUTUBE), grid(home));

        gridCard(home, 0).requestFocus();
        idle();
        gridCard(home, 0).performLongClick();
        choose("Move");
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(NETFLIX, grid(home).get(2));
        press(home, KeyEvent.KEYCODE_DPAD_LEFT);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER); // drop it
        assertEquals(List.of(PRIME, NETFLIX, VLC, YOUTUBE), grid(home));
        assertEquals(List.of(PRIME, NETFLIX, YOUTUBE, VLC), row(home));

        // After the drop, arrows move focus again instead of the card.
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(List.of(PRIME, NETFLIX, VLC, YOUTUBE), grid(home));

        // The order survives the launcher being restarted.
        controller.pause().stop().destroy();
        assertEquals(List.of(PRIME, NETFLIX, VLC, YOUTUBE), grid(start().get()));
    }

    @Test
    public void sheetsOpenWithTheFirstChoiceHighlighted() throws Exception {
        HomeActivity home = start().get();
        carousel(home).performLongClick();
        idle();
        Dialog sheet = ShadowDialog.getLatestDialog();
        LinearLayout items = sheet.findViewById(R.id.sheet_rows);
        assertEquals(items.getChildAt(0), sheet.getWindow().getDecorView().findFocus());
    }

    @Test
    public void theCardMenuIsSimple() throws Exception {
        HomeActivity home = start().get();
        carousel(home).performLongClick();
        // No Favourites, and Move is only offered on the Apps page.
        assertEquals(List.of("Hide", "App info", "Uninstall"), sheetItems());
    }

    @Test
    @Config(qualifiers = "+es")
    public void followsTheTvLanguage() throws Exception {
        HomeActivity home = start().get(); // the TV is set to Spanish
        assertEquals("Inicio", text(home, R.id.tab_home));
        assertEquals("Teléfono", text(home, R.id.filter_phone));

        carousel(home).performLongClick();
        assertEquals(List.of("Ocultar", "Información de la app", "Desinstalar"), sheetItems());
    }

    @Test
    public void playStoreSitsInTheTopBarBeforeSettings() throws Exception {
        HomeActivity home = start().get();
        View store = home.findViewById(R.id.tab_store);
        View settings = home.findViewById(R.id.tab_settings);
        assertEquals(View.GONE, store.getVisibility()); // not installed

        installApp(HomeActivity.PLAY_STORE, "Google Play Store", Intent.CATEGORY_LEANBACK_LAUNCHER);
        RuntimeEnvironment.getApplication().sendBroadcast(new Intent(Intent.ACTION_PACKAGE_ADDED,
                Uri.parse("package:" + HomeActivity.PLAY_STORE)));
        waitFor(() -> store.getVisibility() == View.VISIBLE);
        LinearLayout tabs = home.findViewById(R.id.tabs);
        assertEquals(tabs.indexOfChild(settings) - 1, tabs.indexOfChild(store));

        // Left of settings on the remote; OK opens the Play Store.
        settings.requestFocus();
        assertEquals(store, settings.focusSearch(View.FOCUS_LEFT));
        store.requestFocus();
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        Intent started = shadowOf(home).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(HomeActivity.PLAY_STORE, started.getComponent().getPackageName());
    }

    @Test
    public void theChosenTabsGroundStaysInTheBarWhenThePlayerLeavesIt() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Speed", "Bad Colours", null);
        go(home, SPOTIFY);
        idle();
        TabBar bar = home.findViewById(R.id.tabs);
        View homeTab = home.findViewById(R.id.tab_home), appsTab = home.findViewById(R.id.tab_apps);
        // To Apps the player comes into the bar; back to Home, on Spotify's card, it leaves: the bar changes width.
        for (View tab : new View[]{appsTab, homeTab}) {
            int before = bar.getWidth();
            tab.performClick();
            for (int ms = 0; ms < Motion.GLIDE_MS; ms += 16) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
                assertTrue("in the bar at " + ms, bar.glideLeft() >= Math.min(homeTab.getX(), appsTab.getX()) - 1
                        && bar.glideRight() <= Math.max(homeTab.getX() + homeTab.getWidth(), appsTab.getX() + appsTab.getWidth()) + 1);
            }
            assertTrue("the bar did change", bar.getWidth() != before);
            assertEquals("it ends behind the chosen tab", tab.getX(), bar.glideLeft(), 1);
            idle();
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) // real fonts, which have a weight
    public void theChosenTabsGroundGlidesToTheNextAndItsWordTurnsBold() throws Exception {
        HomeActivity home = start().get();
        TabBar bar = home.findViewById(R.id.tabs);
        TextView homeTab = home.findViewById(R.id.tab_home), appsTab = home.findViewById(R.id.tab_apps);
        assertEquals("behind Home", homeTab.getX(), bar.glideLeft(), 1);
        assertNull("still before a change", bar.glidingForTests());
        assertTrue("the chosen one is bold", homeTab.getTypeface().isBold() && !appsTab.getTypeface().isBold());
        int wide = homeTab.getWidth(), next = appsTab.getWidth();
        appsTab.requestFocus();
        assertTrue("not by passing it", homeTab.isSelected() && bar.glidingForTests() == null);
        appsTab.performClick();
        android.animation.ValueAnimator glide = bar.glidingForTests();
        glide.setCurrentPlayTime(60);
        assertTrue("on its way: " + bar.glideLeft(), bar.glideLeft() > homeTab.getX() && bar.glideLeft() < appsTab.getX());
        glide.end();
        assertEquals("behind Apps", appsTab.getX(), bar.glideLeft(), 1);
        assertEquals(appsTab.getX() + appsTab.getWidth(), bar.glideRight(), 1);
        assertTrue("the chosen one is bold", appsTab.getTypeface().isBold() && !homeTab.getTypeface().isBold());
        idle();
        assertEquals("no wider for it", wide, homeTab.getWidth());
        assertEquals("no wider for it", next, appsTab.getWidth());

        // Down into the grid: Apps stays chosen.
        home.findViewById(R.id.apps_grid).requestFocus();
        idle();
        assertTrue(appsTab.isSelected());
        assertFalse(appsTab.isFocused());
    }

    @Test
    public void hiddenAppsDisappearAndCanBeShownAgain() throws Exception {
        HomeActivity home = start().get();
        carousel(home).performLongClick();
        choose("Hide");
        assertEquals(List.of(PRIME, YOUTUBE, VLC), row(home));
        assertFalse(grid(home).contains(NETFLIX));

        home.findViewById(R.id.tab_settings).performClick();
        idle();
        choose("Hidden apps: 1");
        choose("Netflix"); // tick it
        choose("Show again");
        assertEquals(List.of(NETFLIX, PRIME, YOUTUBE, VLC), row(home));
    }

    @Test
    public void backGoesUpToTheTabsThenFromAppsToHome() throws Exception {
        HomeActivity home = start().get();
        View tabHome = home.findViewById(R.id.tab_home);
        View tabApps = home.findViewById(R.id.tab_apps);

        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(tabHome, focus(home));
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(tabHome, focus(home));
        assertFalse(home.isFinishing());

        tabApps.performClick();
        idle();
        gridCard(home, 1).requestFocus();
        idle();
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(tabApps, focus(home));
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(tabHome, focus(home));
        assertEquals(View.VISIBLE, carousel(home).getVisibility());
    }

    @Test
    public void upFromTheAppsGoesToTheTabs() throws Exception {
        HomeActivity home = start().get();
        // What the system does when Up is pressed: ask the focused view for the next focus upward.
        assertEquals(home.findViewById(R.id.tab_home), carousel(home).focusSearch(View.FOCUS_UP));

        home.findViewById(R.id.tab_apps).performClick();
        idle();
        gridCard(home, 1).requestFocus();
        idle();
        View filter = gridCard(home, 1).focusSearch(View.FOCUS_UP);
        assertEquals(home.findViewById(R.id.filter_all), filter);
        assertEquals(home.findViewById(R.id.tab_apps), filter.focusSearch(View.FOCUS_UP));
    }

    @Test
    public void focusComingUpFromTheCardsLandsOnTheCurrentTab() throws Exception {
        HomeActivity home = start().get();
        TabBar tabs = home.findViewById(R.id.tabs);
        ArrayList<View> targets = new ArrayList<>();
        tabs.addFocusables(targets, View.FOCUS_UP);
        assertEquals(List.of(home.findViewById(R.id.tab_home)), targets);

        // Once inside the bar, every tab and button can be reached.
        home.findViewById(R.id.tab_home).requestFocus();
        targets.clear();
        tabs.addFocusables(targets, View.FOCUS_RIGHT);
        assertEquals(List.of(home.findViewById(R.id.tab_home), home.findViewById(R.id.tab_apps),
                home.findViewById(R.id.tab_settings)), targets); // the Play Store isn't installed
    }

    @Test
    public void openingACardLaunchesTheTvActivity() throws Exception {
        HomeActivity home = start().get();
        carousel(home).performClick();
        Intent started = shadowOf(home).getNextStartedActivity();
        assertEquals(new ComponentName(NETFLIX, NETFLIX + ".Main"), started.getComponent());
        assertTrue(started.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER));
        assertTrue((started.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
    }

    @Test
    public void menuButtonOpensTheFocusedCardsMenu() throws Exception {
        HomeActivity home = start().get();
        press(home, KeyEvent.KEYCODE_MENU);
        Dialog sheet = ShadowDialog.getLatestDialog();
        assertNotNull(sheet);
        assertTrue(sheet.isShowing());
        assertEquals("Netflix", ((TextView) sheet.findViewById(R.id.sheet_title)).getText().toString());
    }

    @Test
    public void newlyInstalledAppsAppearWithoutRestarting() throws Exception {
        HomeActivity home = start().get();
        installApp("com.plexapp.android", "Plex", Intent.CATEGORY_LEANBACK_LAUNCHER);
        home.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_ADDED,
                Uri.fromParts("package", "com.plexapp.android", null)));
        for (int i = 0; i < 100 && !grid(home).contains("com.plexapp.android"); i++) {
            idle();
            Thread.sleep(20);
        }
        assertTrue(row(home).contains("com.plexapp.android"));
        assertEquals("the app in the middle stays there", NETFLIX, carousel(home).selected().packageName);
    }

    @Test
    public void streamingAppsGlowInTheirOwnLightWithNoPreviews() throws Exception {
        android.graphics.Bitmap red = android.graphics.Bitmap.createBitmap(160, 90, android.graphics.Bitmap.Config.ARGB_8888);
        red.eraseColor(0xFFE50914); // Netflix red
        ActivityInfo info = packages.addActivityIfNotPresent(new ComponentName(NETFLIX, NETFLIX + ".Main"));
        info.banner = 0x7f990001;
        packages.addDrawableResolution(NETFLIX, info.banner,
                new android.graphics.drawable.BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), red));
        HomeActivity home = start().get(); // Netflix is the first card and has focus
        waitFor(() -> hue(home.scene().key) < 10 || hue(home.scene().key) > 350);
        // No shows from the internet: its name, and the silk in its own red.
        assertEquals("Netflix", text(home, R.id.hero_title));
        assertFalse(home.hero.showsRecord());
        assertEquals(home.scene().key, home.hero.showColour());
        // Its card: Netflix's own red, with its logo in white.
        assertEquals(0xFFE50914, carousel(home).card(0).colour());
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        View card = gridCard(home, 0).findViewById(R.id.card);
        assertEquals(0xFFE50914, ((Glass.Button) card.getBackground()).colour());
        android.widget.ImageView logo = card.findViewById(R.id.logo);
        assertNotNull(logo.getDrawable());
        assertEquals(android.graphics.Color.WHITE, logo.getImageTintList().getDefaultColor());
        assertTrue("nothing online unless an album is the background", WEB.isEmpty());
    }

    @Test
    public void whatsPlayingShowsAsASmallPlayerInTheTopBar() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Midnight City", "M83", null);

        // A mini player in the top bar; the row and focus stay as they were.
        assertEquals(View.VISIBLE, home.findViewById(R.id.np_bar).getVisibility());
        assertEquals("Midnight City · M83", text(home, R.id.np_title));
        assertEquals(carousel(home), focus(home));
        assertEquals("Netflix", text(home, R.id.hero_title));

        // Spotify's own card says what's playing; other apps keep their names.
        go(home, SPOTIFY); // Netflix, Prime Video, Spotify, YouTube
        idle();
        assertEquals("Midnight City", text(home, R.id.hero_title));
        go(home, YOUTUBE);
        idle();
        assertEquals("YouTube", text(home, R.id.hero_title));

        // Paused: still there. Stopped: gone.
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PAUSED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        idle();
        assertEquals(View.VISIBLE, home.findViewById(R.id.np_bar).getVisibility());
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        assertEquals(View.GONE, home.findViewById(R.id.np_bar).getVisibility());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void squareCoversBecomeAnLpLitInTheirOwnColours() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Midnight City", "M83", cover());
        go(home, SPOTIFY); // Spotify
        waitFor(() -> home.hero.showsRecord() && hue(home.scene().key) > 300);
        assertEquals("Spotify", text(home, R.id.music_app));
        // The pink cover's primary colour is the only light.
        assertEquals(330f, hue(home.scene().key), 8f);
        StageView stage = home.findViewById(R.id.stage);
        assertTrue(home.scene().sameAs(stage.scene()));

        // Only on its own card: the others light the stage in their own colours, and it's back on the way back.
        int pink = home.scene().key;
        for (int i = 0; i < 2; i++) {
            go(home, i == 0 ? NETFLIX : YOUTUBE);
            idle();
            assertEquals(Scene.of(home.heroApp.colour).key, home.scene().key);
            assertEquals(home.scene().key, home.hero.showColour());
            go(home, SPOTIFY);
            idle();
            assertEquals("the album's again", pink, home.scene().key);
            assertEquals(pink, home.hero.showColour());
            assertEquals("and the record's", pink, home.hero.recordForTests().tint());
        }

        // The song goes: the light is the app's own.
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        idle();
        assertEquals(Scene.of(home.heroApp.colour).key, home.scene().key);
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aSongStartingBehindAnotherAppsCardHasItsColourReady() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        int before = home.scene().key;
        play(SPOTIFY, "Midnight City", "M83", cover()); // Netflix is in the middle
        for (int i = 0; i < 10; i++) {
            idle();
            Thread.sleep(20);
        }
        assertEquals("not on another app's card", before, home.scene().key);
        go(home, SPOTIFY);
        waitFor(() -> Math.abs(hue(home.scene().key) - 330f) < 8f);
        waitFor(() -> Math.abs(hue(home.hero.recordForTests().tint()) - 330f) < 8f);
    }

    @Test
    public void aSongShowsHowFarThroughItIs() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Midnight City", "M83", null); // a minute into four
        go(home, SPOTIFY);
        idle();
        assertEquals("4:00", text(home, R.id.hero_duration));
        assertTrue(home.hero.elapsedText(), home.hero.elapsedText().startsWith("1:0"));
        ProgressLineView bar = home.findViewById(R.id.hero_bar);
        assertTrue("about a quarter: " + bar.progress(), bar.progress() > 0.24f && bar.progress() < 0.3f);
        // The player takes the place of the ticks.
        assertEquals(View.INVISIBLE, home.findViewById(R.id.ticks).getVisibility());

        // It keeps counting while it plays.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertTrue(home.hero.elapsedText(), home.hero.elapsedText().startsWith("1:1"));

        // An app's card: the ticks are back, the player gone.
        go(home, NETFLIX);
        idle();
        assertEquals(View.VISIBLE, home.findViewById(R.id.ticks).getVisibility());
        assertNull(home.hero.elapsedText());
    }

    @Test
    public void everyCardIsOneColourWithAMatchingLogo() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        // YouTube has a brand logo: its red, with a white glyph.
        View youtube = gridCard(home, 3).findViewById(R.id.card);
        assertEquals(0xFFFF0000, ((Glass.Button) youtube.getBackground()).colour());
        assertNotNull(((android.widget.ImageView) youtube.findViewById(R.id.logo)).getImageTintList());
        // Prime Video has none here and no colour of its own in this test: a slate card with its icon.
        View prime = gridCard(home, 1).findViewById(R.id.card);
        assertEquals(CardAdapter.cardColour(AppColors.NONE), ((Glass.Button) prime.getBackground()).colour());
        // Every brand logo is a drawable that loads: one that didn't would take the launcher down with it.
        for (java.lang.reflect.Field field : R.drawable.class.getFields()) {
            if (field.getName().startsWith("logo_")) assertNotNull(field.getName(), home.getDrawable(field.getInt(null)));
        }
        // A light brand colour gets a dark logo, so it still reads.
        assertTrue(Scene.luminance(CardAdapter.cardColour(0xFF1ED760)) > 0.55f); // Spotify green
    }

    @Test
    public void theAppsPageKeepsHomesLight() throws Exception {
        HomeActivity home = start().get();
        StageView stage = home.findViewById(R.id.stage);
        idle();
        Scene before = stage.scene();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertTrue("the same background", before.sameAs(stage.scene()));
        assertEquals(4, grid(home).size());
    }

    @Test
    public void theFocusedCardIsTheBrightest() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        View first = gridCard(home, 0), second = gridCard(home, 1);
        assertEquals(0f, ((TileView) first).dim(), 0.01f);
        assertTrue("others step back", ((TileView) second).dim() > 0.2f);
        assertEquals("but the silk doesn't show through them", 1f, second.getAlpha(), 0f);
        android.graphics.Rect before = new android.graphics.Rect(), after = new android.graphics.Rect();
        second.getGlobalVisibleRect(before);
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(second, focus(home));
        assertEquals(0f, ((TileView) second).dim(), 0.01f);
        assertTrue(((TileView) first).dim() > 0.2f);
        second.getGlobalVisibleRect(after);
        assertEquals("a little larger", TileView.GROWN, second.getScaleX(), 0.001f);
        assertEquals("the one before is its own size again", 1f, first.getScaleX(), 0.001f);
        assertEquals("grown evenly, where it was", before.centerX(), after.centerX(), 1);
        assertEquals(before.centerY(), after.centerY(), 1);
        assertTrue("clear of the next one", after.left - before.left > -12);
        for (View tile : new View[]{first, second}) {
            assertEquals(tile.getScaleX(), tile.getScaleY(), 0f);
            assertEquals(0f, tile.getTranslationY(), 0f);
            assertEquals(first.getHeight(), tile.getHeight());
        }
    }

    @Test
    public void thePanelShowsTheChosenAppAndWhatToDoWithIt() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        AppPanel panel = home.findViewById(R.id.app_panel);
        assertEquals("Netflix", text(home, R.id.panel_name));
        assertEquals(View.GONE, home.findViewById(R.id.panel_kind).getVisibility());
        assertEquals(0xFFE50914, panel.colour());
        gridCard(home, 3).requestFocus();
        idle();
        assertEquals("YouTube", text(home, R.id.panel_name));
        assertEquals(View.GONE, home.findViewById(R.id.panel_kind).getVisibility());
        assertEquals(0xFFFF0000, panel.colour());

        // Left from the first column goes to Open; the app stays chosen, and right goes back to it.
        gridCard(home, 0).requestFocus();
        idle();
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.panel_open), focus(home));
        assertEquals(0f, ((TileView) gridCard(home, 0)).dim(), 0.01f);
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(home.findViewById(R.id.panel_move), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(home.findViewById(R.id.panel_info), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("nothing further down", home.findViewById(R.id.panel_info), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(home.findViewById(R.id.panel_uninstall), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(gridCard(home, 0), focus(home));
        // Up from Open is the filter; back from the panel, the app's tile.
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.filter_all), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("down from the filter is the grid", gridCard(home, 0), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(gridCard(home, 0), focus(home));

        home.findViewById(R.id.panel_uninstall).performClick();
        assertEquals(Intent.ACTION_DELETE, shadowOf(home).getNextStartedActivity().getAction());
        home.findViewById(R.id.panel_info).performClick();
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(home).getNextStartedActivity().getAction());
        home.findViewById(R.id.panel_open).performClick();
        assertEquals(NETFLIX, shadowOf(home).getNextStartedActivity().getComponent().getPackageName());
    }

    @Test
    public void thePanelMovesAndHidesTheChosenApp() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        home.findViewById(R.id.panel_move).performClick();
        idle();
        assertEquals("on the tile, to move it", gridCard(home, 0), focus(home));
        assertEquals("Moving · OK to drop", text(home, R.id.panel_kind));
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("Netflix", text(home, R.id.panel_name));
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(List.of(PRIME, NETFLIX, VLC, YOUTUBE), grid(home));
        assertEquals("not being moved", View.GONE, home.findViewById(R.id.panel_kind).getVisibility());

        home.findViewById(R.id.panel_hide).performClick();
        idle();
        assertEquals(List.of(PRIME, VLC, YOUTUBE), grid(home));
        assertEquals("the next one takes its place", "VLC", text(home, R.id.panel_name));
        assertEquals(gridCard(home, 1), focus(home));
        assertEquals(0f, ((TileView) gridCard(home, 1)).dim(), 0.01f);
        // The filter shows its first app.
        home.findViewById(R.id.filter_tv).performClick();
        idle();
        assertEquals("Prime Video", text(home, R.id.panel_name));
        assertEquals("not being moved", View.GONE, home.findViewById(R.id.panel_kind).getVisibility());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aCardsDarkeningStaysOnTheCard() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        View card = gridCard(home, 1).findViewById(R.id.card);
        int w = card.getWidth(), h = card.getHeight();
        android.graphics.Bitmap around = android.graphics.Bitmap.createBitmap(w + 40, h + 40, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(around);
        canvas.translate(20, 20);
        card.draw(canvas);
        assertEquals("solid", 255, android.graphics.Color.alpha(around.getPixel(20 + w / 4, 30)));
        assertEquals("nothing outside it", 0, around.getPixel(10, 10));
        assertEquals(0, around.getPixel(w + 30, h + 30));

        // Round corners; the one the remote is on has nothing drawn round it.
        assertEquals(0, around.getPixel(20, 20));
        card = gridCard(home, 0).findViewById(R.id.card);
        gridCard(home, 0).requestFocus();
        idle();
        around.eraseColor(0);
        card.draw(canvas);
        assertEquals(0xFFE50914, around.getPixel(22, 20 + h / 2));
        assertEquals(0xFFE50914, around.getPixel(30, 20 + h / 2));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aGroupsCardIsFlatWithRoundCorners() {
        android.graphics.drawable.Drawable bar = new Glass.Card(RuntimeEnvironment.getApplication());
        android.graphics.Bitmap drawn = android.graphics.Bitmap.createBitmap(200, 96, android.graphics.Bitmap.Config.ARGB_8888);
        bar.setBounds(0, 0, 200, 96);
        bar.draw(new android.graphics.Canvas(drawn));
        assertEquals(Glass.CARD, drawn.getPixel(100, 48));
        assertEquals("no line round it", Glass.CARD, drawn.getPixel(100, 0));
        assertEquals("round", 0, drawn.getPixel(1, 1));
    }

    @Test
    public void theCogOpensSettingsWithTheTvsOwnFirst() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_settings).performClick();
        List<String> items = sheetItems();
        assertEquals("TV settings", items.get(0));
        assertTrue(items.contains("Hidden apps: 0"));
        choose("TV settings");
        Intent started = shadowOf(home).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(Settings.ACTION_SETTINGS, started.getAction());
    }

    private static float hue(int colour) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(colour, hsv);
        return hsv[0];
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void playingMusicShowsAnLpThatSpinsAndStopsOnPause() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Midnight City", "M83", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        assertTrue("the cover is an LP", home.hero.showsRecord());
        RecordView record = home.hero.recordForTests();
        assertTrue("its record comes out and spins", record.isPlaying());

        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PAUSED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        idle();
        assertFalse("paused: the record stops", record.isPlaying());
        assertTrue(home.hero.showsRecord());

        go(home, NETFLIX); // Netflix: its own card, no LP
        idle();
        assertFalse(home.hero.showsRecord());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aBlipFromThePlayerDoesNotLookLikeANewSong() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        RecordView record = home.hero.recordForTests();
        android.widget.ImageView miniCover = home.findViewById(R.id.np_art);
        assertTrue(home.hero.showsRecord());

        // The player resends the song for a moment without its cover, then with a new copy of it.
        resend(spotify, "Speed", "Bad Colours", null);
        assertFalse("not a new song", record.songChanging());
        assertTrue("the mini player keeps the cover", miniCover.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        resend(spotify, "Speed", "Bad Colours", cover());
        assertFalse("still not a new song", record.songChanging());

        // It drops its session for half a second, then comes back.
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        assertEquals("nothing changes during the blip", "Speed", text(home, R.id.hero_title));
        assertTrue(home.hero.showsRecord());
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PLAYING));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        assertTrue(home.hero.showsRecord());
        assertFalse(record.songChanging());
        assertTrue(record.isPlaying());

        // A real next song does change the record.
        android.graphics.Bitmap other = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        other.eraseColor(0xFF1E40AF);
        resend(spotify, "Promise", "Bad Colours", other);
        assertTrue("a new song", record.songChanging());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aNewSongsTitleBeforeItsCoverKeepsTheLpAndTheLightUntilTheCoverComes() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        waitFor(() -> home.hero.showsRecord() && hue(home.scene().key) > 300);
        RecordView record = home.hero.recordForTests();
        android.graphics.drawable.Drawable before = record.shownCover();
        int light = home.scene().key;

        // The next song's title arrives a moment before its cover.
        resend(spotify, "Promise", "Bad Colours", null);
        org.junit.Assert.assertSame("the LP keeps its cover: no app icon in the sleeve for a moment", before, record.shownCover());
        assertFalse(record.songChanging());
        assertTrue(home.hero.waitingForCover());
        assertEquals("and the light keeps the cover's colour", light, home.scene().key);

        // Then its cover: now the record goes back and the sleeve changes, properly.
        android.graphics.Bitmap other = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        other.eraseColor(0xFF1E40AF);
        resend(spotify, "Promise", "Bad Colours", other);
        assertFalse(home.hero.waitingForCover());
        assertTrue("a new song", record.songChanging());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aNewSongThatNeverGetsACoverLetsTheLastCoverGoAfterAMoment() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        RecordView record = home.hero.recordForTests();
        resend(spotify, "A podcast", "Someone", null);
        assertTrue(home.hero.waitingForCover());
        assertTrue("the LP stays for a moment", home.hero.showsRecord());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(Hero.COVER_WAIT_MS));
        idle();
        assertFalse(home.hero.waitingForCover());
        assertFalse("then the last song's cover goes, and the app's own card is back", home.hero.showsRecord());
        assertNull(record.shownCover());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aHiccupInThePlayerDoesNotLetAnotherAppsPausedMediaTakeTheLpAway() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        // A video paused earlier in YouTube, listed first, and a song playing in Spotify.
        MediaController youtube = play(YOUTUBE, "A video", "A channel", null);
        shadowOf(youtube).setPlaybackState(state(PlaybackState.STATE_PAUSED));
        shadowOf(youtube).executeOnPlaybackStateChanged(youtube.getPlaybackState());
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        assertTrue(home.hero.showsRecord());
        RecordView record = home.hero.recordForTests();
        android.graphics.drawable.Drawable shown = record.shownCover();

        // Spotify stalls for an instant (paused while it buffers), then plays on.
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PAUSED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertTrue("the LP stays", home.hero.showsRecord());
        org.junit.Assert.assertSame("with its cover", shown, record.shownCover());
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PLAYING));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        assertTrue(home.hero.showsRecord());
        assertTrue(record.isPlaying());
        assertFalse("still the same song", record.songChanging());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void skippingWithinASongKeepsItsCoverRatherThanTheAppsLogo() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY); // Spotify
        idle();
        RecordView record = home.hero.recordForTests();
        android.widget.ImageView miniCover = home.findViewById(R.id.np_art);
        assertEquals(0xFFDB2777, coverColour(record.shownCover()));

        // Skipping to another part of the song, the player sends its details again: for a moment without
        // the cover, then with its logo while the cover loads, without the album, then with the cover again.
        android.graphics.Bitmap logo = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
        logo.eraseColor(0xFF1DB954);
        resend(spotify, "Speed", "Bad Colours", null);
        assertEquals("the cover stays", 0xFFDB2777, coverColour(record.shownCover()));
        resend(spotify, "Speed", "Bad Colours", logo);
        assertEquals("not the logo", 0xFFDB2777, coverColour(record.shownCover()));
        assertEquals("nor in the mini player", 0xFFDB2777, coverColour(miniCover.getDrawable()));
        resend(spotify, "Speed", null, logo);
        assertEquals(0xFFDB2777, coverColour(record.shownCover()));
        assertFalse("the same song", record.songChanging());
        resend(spotify, "Speed", "Bad Colours", cover());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(NowPlaying.COVER_SETTLE_MS + 100));
        assertTrue(home.hero.showsRecord());
        assertEquals(0xFFDB2777, coverColour(record.shownCover()));
        assertEquals(0xFFDB2777, coverColour(miniCover.getDrawable()));
        assertFalse(record.songChanging());

        // A new picture that stays is the song's cover now.
        android.graphics.Bitmap better = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        better.eraseColor(0xFF1E40AF);
        resend(spotify, "Speed", "Bad Colours", better);
        assertEquals(0xFFDB2777, coverColour(record.shownCover()));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(NowPlaying.COVER_SETTLE_MS + 100));
        assertEquals(0xFF1E40AF, coverColour(record.shownCover()));
        assertEquals(0xFF1E40AF, coverColour(miniCover.getDrawable()));
        assertFalse(record.songChanging());
    }

    /** A player as a real TV gives it: every time its details are read, the cover comes as a new picture. */
    @org.robolectric.annotation.Implements(MediaController.class)
    public static class CopyingController extends org.robolectric.shadows.ShadowMediaController {
        static int reads;

        @Override
        @org.robolectric.annotation.Implementation
        public MediaMetadata getMetadata() {
            MediaMetadata m = super.getMetadata();
            android.graphics.Bitmap art = m == null ? null : m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (art == null) return m;
            reads++;
            return new MediaMetadata.Builder(m)
                    .putBitmap(MediaMetadata.METADATA_KEY_ART, art.copy(android.graphics.Bitmap.Config.ARGB_8888, false)).build();
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @org.robolectric.annotation.Config(shadows = CopyingController.class)
    public void aSongPlayingOnDoesNotKeepReadingItsCover() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", cover());
        go(home, SPOTIFY);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        android.widget.ImageView miniCover = home.findViewById(R.id.np_art);
        android.graphics.drawable.Drawable shown = home.hero.recordForTests().shownCover(), mini = miniCover.getDrawable();
        assertEquals(0xFFDB2777, coverColour(shown));

        // It plays on, saying where it is now and then: nothing is read or changed again.
        CopyingController.reads = 0;
        for (int i = 0; i < 10; i++) {
            shadowOf(spotify).executeOnPlaybackStateChanged(state(PlaybackState.STATE_PLAYING));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        }
        assertEquals("its cover isn't read again", 0, CopyingController.reads);
        assertSame(shown, home.hero.recordForTests().shownCover());
        assertSame(mini, miniCover.getDrawable());

        // It sends the same details again, the cover as another copy: the one on show stays.
        resend(spotify, "Speed", "Bad Colours", cover());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        assertSame(shown, home.hero.recordForTests().shownCover());
        assertSame(mini, miniCover.getDrawable());
    }

    /** What the launcher asks the player to do. */
    @org.robolectric.annotation.Implements(MediaController.TransportControls.class)
    public static class Asked {
        static final java.util.List<String> LIST = new java.util.ArrayList<>();

        @org.robolectric.annotation.Implementation
        public void play() {
            LIST.add("play");
        }

        @org.robolectric.annotation.Implementation
        public void pause() {
            LIST.add("pause");
        }

        @org.robolectric.annotation.Implementation
        public void skipToNext() {
            LIST.add("next");
        }

        @org.robolectric.annotation.Implementation
        public void skipToPrevious() {
            LIST.add("previous");
        }

        @org.robolectric.annotation.Implementation
        public void seekTo(long at) {
            LIST.add("seek " + Math.round(at / 10000f) * 10);
        }

        static String take() {
            String all = String.join(", ", LIST);
            LIST.clear();
            return all;
        }
    }

    @Test
    @org.robolectric.annotation.Config(shadows = Asked.class)
    public void aPlayersCardHasItsControls() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Speed", "Bad Colours", null); // a minute into four
        go(home, SPOTIFY);
        Asked.take();
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(home.findViewById(R.id.hero_next), focus(home));
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("pause, previous, next", Asked.take());

        // The line: a press shows the part chosen; the song goes there once the presses stop.
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        ProgressLineView bar = home.findViewById(R.id.hero_bar);
        assertEquals(bar, focus(home));
        for (int i = 0; i < 6; i++) home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(home.hero.elapsedText(), home.hero.elapsedText().startsWith("2:0"));
        assertEquals("not yet", "", Asked.take());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ProgressLineView.SETTLE_MS + 50));
        assertTrue(Asked.take().matches("seek 1[23]0"));
        idle();
        assertTrue("it counts on from there: " + home.hero.elapsedText(), home.hero.elapsedText().startsWith("2:0"));

        // Back lets the song be, and stays on the line; OK goes at once, or pauses with nothing chosen.
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(bar, focus(home));
        assertTrue(home.hero.elapsedText(), home.hero.elapsedText().startsWith("2:0"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals("", Asked.take());
        for (int i = 0; i < 20; i++) home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        assertEquals("no further than the start", "0:00", home.hero.elapsedText());
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("seek 0", Asked.take());
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("pause", Asked.take());
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.hero_play), focus(home));
    }

    @Test
    public void aControlThePlayerDoesNotTakeIsDimAndPassedOver() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Speed", "Bad Colours", null);
        go(home, SPOTIFY);
        shadowOf(spotify).setPlaybackState(new PlaybackState.Builder(state(PlaybackState.STATE_PLAYING))
                .setActions(PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT).build());
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        idle();
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        View play = home.findViewById(R.id.hero_play);
        assertEquals(play, focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("no previous", play, focus(home));
        assertTrue(home.findViewById(R.id.hero_previous).getAlpha() < 0.5f);
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("nor another part of the song", play, focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(home.findViewById(R.id.hero_next), focus(home));
    }

    /** Every address the launcher opened. */
    private static final List<String> WEB = java.util.Collections.synchronizedList(new ArrayList<>());
    private static final String SPACE = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", ALBUM = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            SECOND = "cccccccccccccccccccccccccccccccc";

    @org.junit.Before
    public void watchTheWeb() {
        WEB.clear();
        HomeActivity.web = url -> {
            WEB.add(url);
            throw new java.io.IOException("no internet");
        };
    }

    private static String photo(int n, int width, int height) {
        String id = String.format("%032x", n);
        return "{\"id\":\"x\",\"asset\":{\"id\":\"" + id + "\",\"links\":{\"self\":{\"href\":\"assets/" + id
                + "\"},\"/rels/rendition_type/2048\":{\"href\":\"assets/" + id + "/revisions/" + id + "/renditions/" + id
                + "\"}},\"payload\":{\"develop\":{\"croppedWidth\":" + width + ",\"croppedHeight\":" + height + "},\"captureDate\":\"2025-09-0"
                + n + "T18:00:16.020-05:00\"}},\"payload\":{}}";
    }

    /** A shared album of two pages: photos 1 and 3 are horizontal, 2 is vertical. */
    private static java.io.InputStream lightroom(String url) throws java.io.IOException {
        WEB.add(url);
        String list = "https://photos.adobe.io/v2/spaces/" + SPACE + "/albums/" + ALBUM + "/assets?";
        String text;
        if (url.equals("https://adobe.ly/AbC123")) {
            text = "<html>{\"href\":\"spaces/" + SPACE + "/albums/" + ALBUM + "\"}";
        } else if (url.startsWith("https://photos.adobe.io/v2/spaces/" + SPACE + "/albums/" + ALBUM + "?")) {
            text = "while (1) {}\n{\"id\":\"x\",\"payload\":{\"cover\":{\"id\":\"y\"},\"name\":\"The Alps\"}}";
        } else if (url.equals("https://adobe.ly/Second1")) {
            text = "<html>{\"href\":\"spaces/" + SPACE + "/albums/" + SECOND + "\"}";
        } else if (url.startsWith("https://photos.adobe.io/v2/spaces/" + SPACE + "/albums/" + SECOND + "?")) {
            text = "while (1) {}\n{\"payload\":{\"name\":\"Home\"}}";
        } else if (url.startsWith("https://photos.adobe.io/v2/spaces/" + SPACE + "/albums/" + SECOND + "/assets?")) {
            text = "while (1) {}\n{\"resources\":[" + photo(5, 300, 200) + "],\"links\":{}}";
        } else if (url.startsWith(list) && !url.contains("captured_after")) {
            text = "while (1) {}\n{\"base\":\"b\",\"resources\":[" + photo(1, 300, 200) + "," + photo(2, 200, 300)
                    + "],\"links\":{\"next\":{\"href\":\"albums/" + ALBUM + "/assets?limit=100&captured_after=2025-10-01T20%3A13\"}}}";
        } else if (url.startsWith(list)) {
            text = "while (1) {}\n{\"resources\":[" + photo(3, 300, 200) + "],\"links\":{}}";
        } else if (url.contains("/renditions/")) {
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(300, 200, android.graphics.Bitmap.Config.ARGB_8888);
            b.eraseColor(0xFF336699);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out);
            return new java.io.ByteArrayInputStream(out.toByteArray());
        } else {
            throw new java.io.IOException(url);
        }
        return new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void severalAlbumsTakeTurnsAndTheirNamesAreUnderTheClock() throws Exception {
        HomeActivity.web = HomeActivityTest::lightroom;
        HomeActivity home = start().get();
        PhotoView wallpaper = home.findViewById(R.id.wallpaper);
        View about = home.findViewById(R.id.photo_about);
        assertEquals(0f, about.getAlpha(), 0f);

        // A code that isn't an album's isn't kept, and the silk is back.
        flick(home, "Wrong99");
        waitFor(() -> text(home, R.id.hint).startsWith("Couldn't read that album"));
        assertFalse(((BackgroundSwitch) home.findViewById(R.id.background_switch)).photos());

        flick(home, "AbC123");
        waitFor(() -> text(home, R.id.hint).equals("Album ready: 2 horizontal photos"));
        waitFor(() -> about.getAlpha() == 1f);
        assertEquals("The Alps", text(home, R.id.photo_album));
        assertTrue(text(home, R.id.photo_day), text(home, R.id.photo_day).matches("Sep [13], 2025"));

        // Another: one of its photos is shown at once.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("Lightroom albums");
        tapRow("Add an album");
        ((TextView) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(R.id.sheet_field)).setText("Second1");
        tapRow("Add this album");
        waitFor(() -> text(home, R.id.photo_album).equals("Home") && about.getAlpha() == 1f);
        assertEquals("Sep 5, 2025", text(home, R.id.photo_day));

        // On the Apps page the hints are there instead.
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertEquals(0f, about.getAlpha(), 0f);
        home.findViewById(R.id.tab_home).performClick();
        idle();
        idle();
        assertEquals(1f, about.getAlpha(), 0f);

        // Its photo goes with it when it's removed; the first album's go on.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("Lightroom albums");
        tapRow("Home");
        tapRow("Remove this album");
        waitFor(() -> text(home, R.id.photo_album).equals("The Alps"));
        java.io.File[] kept = new java.io.File(home.getNoBackupFilesDir(), "album").listFiles((d, n) -> n.endsWith("5.jpg"));
        assertEquals(0, kept.length);

        // The last one too: the silk.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("Lightroom albums");
        tapRow("The Alps");
        tapRow("Remove this album");
        waitFor(() -> !wallpaper.hasPhoto());
        idle();
        assertEquals(0f, about.getAlpha(), 0f);
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void theAlbumFromBeforeThereCouldBeSeveralGoesOn() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("album", 0).edit()
                .putString("link", "https://adobe.ly/AbC123").putLong("read", System.currentTimeMillis()).commit();
        new AppRepository(RuntimeEnvironment.getApplication()).setBackground(AppRepository.ALBUM);
        HomeActivity.web = HomeActivityTest::lightroom;
        HomeActivity home = start().get();
        waitFor(() -> text(home, R.id.photo_album).equals("The Alps"));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void afterTenMinutesThePhotosAreAloneUntilAButton() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("album", 0).edit()
                .putString("link", "https://adobe.ly/AbC123").putLong("read", System.currentTimeMillis()).commit();
        HomeActivity.web = HomeActivityTest::lightroom;
        ActivityController<HomeActivity> controller = start();
        HomeActivity home = controller.get(); // over the silk
        PhotoView wallpaper = home.findViewById(R.id.wallpaper);
        View[] things = {home.findViewById(R.id.tabs), home.findViewById(R.id.background_switch), carousel(home),
                home.findViewById(R.id.hero), home.findViewById(R.id.apps_page)};
        View about = home.findViewById(R.id.photo_about), clock = home.findViewById(R.id.clock);
        int awake = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        assertTrue("before the TV's own screen saver", (home.getWindow().getAttributes().flags & awake) != 0);

        // The remote starts the wait again, in a menu too.
        minutes(9);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        minutes(9);
        home.findViewById(R.id.tab_settings).performClick();
        android.app.Dialog menu = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN));
        minutes(9);
        assertFalse(wallpaper.hasPhoto());
        assertTrue(menu.isShowing());

        minutes(1);
        waitFor(wallpaper::hasPhoto);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertFalse("the menu too", menu.isShowing());
        for (View v : things) assertEquals(0f, v.getAlpha(), 0f);
        assertEquals("The Alps", text(home, R.id.photo_album));
        assertEquals(1f, about.getAlpha(), 0f);
        assertTrue(clock.isShown());
        assertEquals(View.GONE, home.findViewById(R.id.hero_show).getVisibility());

        // The next photo, with the clock a little to the side.
        android.graphics.Bitmap first = wallpaper.photo();
        minutes(5);
        waitFor(() -> wallpaper.photo() != first);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertTrue(home.findViewById(R.id.top_bar).getTranslationX() < 0);
        assertEquals("in line", home.findViewById(R.id.top_bar).getTranslationX(), about.getTranslationX(), 0f);
        assertEquals(0f, things[0].getAlpha(), 0f);

        // The first press only brings everything back, the silk too.
        AppEntry app = carousel(home).selected();
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertNull("opened nothing", shadowOf(home).getNextStartedActivity());
        assertEquals(app, carousel(home).selected());
        for (View v : things) {
            assertEquals(1f, v.getAlpha(), 0f);
            assertEquals(0f, v.getTranslationY(), 0f);
        }
        assertEquals(0f, about.getAlpha(), 0f);
        assertEquals(0f, home.findViewById(R.id.top_bar).getTranslationX(), 0f);
        assertEquals(0f, about.getTranslationX(), 0f);
        assertEquals(View.VISIBLE, home.findViewById(R.id.hero_show).getVisibility());
        assertFalse(wallpaper.hasPhoto());
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertNotSame("the second does its job", app, carousel(home).selected());

        // From Apps as well, and leaving for another app puts it all back.
        home.findViewById(R.id.tab_apps).performClick();
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        minutes(10);
        waitFor(wallpaper::hasPhoto);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(0f, things[4].getAlpha(), 0f);
        assertEquals(1f, about.getAlpha(), 0f);
        controller.pause().stop();
        assertEquals(1f, things[4].getAlpha(), 0f);
        controller.start().resume();
        idle();

        // Off in the settings.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("Photos on their own after 10 min: On");
        assertEquals(0, home.getWindow().getAttributes().flags & awake);
        minutes(20);
        assertEquals(1f, things[4].getAlpha(), 0f);

        // Without the wait, even then.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("Show only the photos now");
        waitFor(wallpaper::hasPhoto);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(0f, things[4].getAlpha(), 0f);
        assertEquals(1f, about.getAlpha(), 0f);
        assertTrue("awake", (home.getWindow().getAttributes().flags & awake) != 0);
        press(home, KeyEvent.KEYCODE_BACK);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(1f, things[4].getAlpha(), 0f);
        assertEquals("the TV sleeps as it likes again", 0, home.getWindow().getAttributes().flags & awake);
    }

    private static void minutes(int count) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(count));
    }

    private static final long PHOTO_MS = 5 * 60_000;

    /** The switch at the top left; the album's link is typed if it's asked for. */
    private static void flick(HomeActivity home, String link) {
        BackgroundSwitch toggle = home.findViewById(R.id.background_switch);
        home.findViewById(R.id.carousel).requestFocus();
        toggle.requestFocus();
        press(home, toggle.photos() ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
        if (link == null) return;
        idle();
        ((TextView) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(R.id.sheet_field)).setText(link);
        tapRow("Add this album");
    }

    private static void tapRow(String start) {
        ViewGroup rows = org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(R.id.sheet_rows);
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            if (!(row instanceof TextView) || !label(row).startsWith(start)) continue;
            row.performClick();
            idle();
            return;
        }
        throw new AssertionError("no row " + start);
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aSharedAlbumCanBeTheBackground() throws Exception {
        HomeActivity.web = HomeActivityTest::lightroom;
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        PhotoView wallpaper = home.findViewById(R.id.wallpaper);
        View lights = home.findViewById(R.id.hero_show);

        BackgroundSwitch toggle = home.findViewById(R.id.background_switch);
        TextView title = home.findViewById(R.id.hero_title);
        CarouselCard card = carousel(home).card(carousel(home).index());
        int[] before = place(title);
        float ticksBefore = home.findViewById(R.id.ticks).getTranslationY();

        flick(home, "http://example.com/abc");
        assertTrue("not a link to an album", WEB.isEmpty());
        assertFalse(toggle.photos());
        assertEquals(View.VISIBLE, lights.getVisibility());

        flick(home, "AbC123");
        waitFor(() -> text(home, R.id.hint).equals("Album ready: 2 horizontal photos"));
        waitFor(wallpaper::hasPhoto);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertTrue(toggle.photos());
        assertEquals("the photo in place of the silk", View.GONE, lights.getVisibility());
        for (String url : WEB) assertFalse("not the vertical one", url.contains("renditions/" + String.format("%032x", 2)));
        // Home's cards are small, at the foot of the screen, their name over them at the left.
        float d = home.getResources().getDisplayMetrics().density;
        assertEquals(0.48f, card.getScaleX(), 0.01f);
        assertEquals(189 * d, card.getTranslationY(), 1);
        assertEquals(24 * d, place(title)[0], 1);
        View side = home.findViewById(R.id.hero_side), clock = home.findViewById(R.id.clock);
        assertEquals("in line with the switch", place(toggle)[0], place(title)[0], 1);
        assertEquals("and the clock", place(clock)[0] + clock.getWidth(), place(side)[0] + side.getWidth(), 1);
        assertEquals("as far from the side as from the top", place(toggle)[1], place(toggle)[0]);
        TextView date = home.findViewById(R.id.date);
        assertEquals("the date reads over a bright sky", home.getColor(R.color.text), date.getCurrentTextColor());

        // Another after a while, and it stays while music plays.
        android.graphics.Bitmap first = wallpaper.photo();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PHOTO_MS));
        waitFor(() -> wallpaper.photo() != first);
        play(SPOTIFY, "Speed", "Bad Colours", null);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(View.GONE, lights.getVisibility());

        // How long each stays is chosen in the settings.
        home.findViewById(R.id.tab_settings).performClick();
        tapRow("New photo every: 5 minutes");
        tapRow("30 seconds");
        assertEquals(30, new AppRepository(home).photoSeconds());
        android.graphics.Bitmap second = wallpaper.photo();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31));
        waitFor(() -> wallpaper.photo() != second);

        // Each comes a little closer, evenly over the whole of its time, and the next starts as it is.
        frameByFrame(true);
        try {
            android.graphics.Bitmap third = wallpaper.photo();
            for (int i = 0; i < 100 && wallpaper.photo() == third; i++) secondOn();
            android.graphics.Bitmap fourth = wallpaper.photo();
            assertNotSame(third, fourth);
            assertEquals("starts as it is", 1f, wallpaper.zoom(), 0.0035f);
            float zoom = wallpaper.zoom();
            for (int i = 0; i < 4; i++) {
                for (int n = 0; n < 5; n++) secondOn();
                assertSame(fourth, wallpaper.photo());
                assertEquals("5 of its 30 seconds", zoom + 0.07f / 6, wallpaper.zoom(), 0.0007f);
                zoom = wallpaper.zoom();
            }
            for (int i = 0; i < 100 && wallpaper.photo() == fourth; i++) {
                zoom = wallpaper.zoom();
                secondOn();
            }
            assertTrue("the whole way: " + zoom, zoom > 1.063f && zoom <= 1.1f);
        } finally {
            frameByFrame(false);
        }

        // The player is over the cards there: up reaches it, then the tabs; down comes back.
        go(home, SPOTIFY);
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.hero_bar), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.hero_play), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        home.findViewById(R.id.hero_bar).requestFocus();
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(carousel(home), focus(home));
        go(home, NETFLIX);

        // Back to the silk: everything glides to where it was.
        frameByFrame(true);
        try {
            flick(home, null);
            home.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(96));
            float scale = card.getScaleX();
            StringBuilder seen = new StringBuilder("from " + scale + " low " + carousel(home).isLow() + " photos " + toggle.photos() + " app " + carousel(home).index() + "/" + carousel(home).count() + " paused " + org.robolectric.shadows.ShadowChoreographer.isPaused() + " ");
            for (int ms = 0; ms < 240; ms += 16) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
                home.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
                assertTrue("growing evenly: " + scale + " to " + card.getScaleX(),
                        card.getScaleX() >= scale && card.getScaleX() < scale + 0.12f);
                scale = card.getScaleX();
                seen.append(scale).append(" ");
            }
            assertTrue("on its way: " + scale + " " + seen, scale > 0.55f && scale < 1f);
            assertEquals("no words while the cards pass", 0f, home.findViewById(R.id.hero_text).getAlpha() * ((View) title.getParent()).getAlpha(), 0f);
        } finally {
            frameByFrame(false);
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(1f, card.getScaleX(), 0f);
        assertEquals(0f, card.getTranslationY(), 0f);
        assertArrayEquals(before, place(title));
        assertEquals(home.getColor(R.color.muted), date.getCurrentTextColor());
        assertEquals(ticksBefore, home.findViewById(R.id.ticks).getTranslationY(), 0f);
        assertEquals(View.VISIBLE, lights.getVisibility());
        assertFalse(wallpaper.hasPhoto());
        int asked = WEB.size();
        new AppRepository(home).setRestEnabled(false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2 * PHOTO_MS));
        assertEquals("nothing more from the internet", asked, WEB.size());

        // No internet at the next start: a photo kept on the TV, in its layout from the first frame.
        flick(home, null);
        watchTheWeb();
        HomeActivity again = start().get();
        assertEquals(0.48f, carousel(again).card(carousel(again).index()).getScaleX(), 0.01f);
        waitFor(() -> ((PhotoView) again.findViewById(R.id.wallpaper)).hasPhoto());
    }

    /** Animations at the screen's own pace, a frame each 16 ms; otherwise the test's clock runs each to its end. */
    private static void frameByFrame(boolean on) {
        org.robolectric.shadows.ShadowChoreographer.setPaused(on);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(on ? 16 : 1));
    }

    /** A second goes by, and work off the main thread gets a moment. */
    private static void secondOn() throws Exception {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        Thread.sleep(5);
    }

    private static int[] place(View v) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        return at;
    }

    @Test
    public void theBackgroundSwitchIsAtTheLeftOfTheBar() throws Exception {
        HomeActivity home = start().get();
        remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals("up goes to the tab, not the switch", home.findViewById(R.id.tab_home), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(home.findViewById(R.id.background_switch), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("nothing further left", home.findViewById(R.id.background_switch), focus(home));
        // No album yet: right asks for one, and pressed again goes on to the tabs.
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        idle();
        Dialog asking = ShadowDialog.getLatestDialog();
        assertNotNull(asking.findViewById(R.id.sheet_field));
        asking.dismiss();
        idle();
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(home.findViewById(R.id.tab_home), focus(home));
        remote(home, KeyEvent.KEYCODE_DPAD_LEFT);
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(carousel(home), focus(home));

        // On the Apps page down goes into the page, and up from it to its tab.
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        home.findViewById(R.id.background_switch).requestFocus();
        remote(home, KeyEvent.KEYCODE_DPAD_DOWN);
        View page = home.findViewById(R.id.apps_page);
        assertTrue("into the page: " + focus(home), page.hasFocus());
        for (int i = 0; i < 4 && page.hasFocus(); i++) remote(home, KeyEvent.KEYCODE_DPAD_UP);
        assertEquals(home.findViewById(R.id.tab_apps), focus(home));
    }

    @Test
    public void leftAndRightMoveTheSwitchAndOkShowsTheAlbums() throws Exception {
        HomeActivity.web = HomeActivityTest::lightroom;
        HomeActivity home = start().get();
        BackgroundSwitch toggle = home.findViewById(R.id.background_switch);
        toggle.requestFocus();
        Dialog before = ShadowDialog.getLatestDialog();
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertSame("the silk has nothing to choose", before, ShadowDialog.getLatestDialog());

        flick(home, "AbC123");
        waitFor(toggle::photos);
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue("the albums", sheetItems().contains("Add an album"));
        ShadowDialog.getLatestDialog().dismiss();
        idle();
        press(home, KeyEvent.KEYCODE_DPAD_LEFT);
        assertFalse(toggle.photos());
        assertEquals("the remote stays on it", toggle, focus(home));
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(toggle.photos());
        remote(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("then on to the tabs", home.findViewById(R.id.tab_home), focus(home));
        assertTrue(toggle.photos());
    }

    @Test
    public void onlyLinksToSharedAlbumsAreOpened() {
        assertEquals("https://adobe.ly/3AbCdEf", Album.clean(" adobe.ly/3AbCdEf "));
        assertEquals("https://lightroom.adobe.com/shares/" + SPACE, Album.clean("http://lightroom.adobe.com/shares/" + SPACE + "/?x=1"));
        assertNull(Album.clean("https://adobe.ly.example.com/3AbCdEf"));
        assertNull(Album.clean("adobe.ly/../x"));
        assertEquals("only its code", "https://adobe.ly/3AbCdEf", Album.clean(" 3AbCdEf "));
        assertNull(Album.clean("3Ab CdEf"));
        assertNull(Album.clean(""));
    }

    private static int coverColour(android.graphics.drawable.Drawable d) {
        android.graphics.Bitmap b = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
        return b.getPixel(b.getWidth() / 2, b.getHeight() / 2);
    }

    /** The player sends the song's details again, as players do. */
    private static void resend(MediaController controller, String title, String artist, android.graphics.Bitmap art) {
        MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 240000);
        if (art != null) metadata.putBitmap(MediaMetadata.METADATA_KEY_ART, art);
        shadowOf(controller).setMetadata(metadata.build());
        shadowOf(controller).executeOnMetadataChanged(controller.getMetadata());
        idle();
    }

    /** Past the moment the launcher waits before deciding a song has really stopped. */
    private static void afterTheGrace() {
        idle();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(HomeActivity.TRACK_GONE_MS + 100));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void appsWithNothingToShowGlowWithTheirOwnColours() throws Exception {
        android.graphics.Bitmap orange = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
        orange.eraseColor(0xFFFF8800); // VLC's cone
        packages.setUnbadgedApplicationIcon(VLC, new android.graphics.drawable.BitmapDrawable(
                RuntimeEnvironment.getApplication().getResources(), orange));
        HomeActivity home = start().get();

        go(home, VLC); // VLC: no shows, nothing playing
        waitFor(() -> VLC.equals(home.heroApp.packageName));
        assertEquals("", text(home, R.id.hero_kind));
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(home.hero.showColour(), hsv);
        assertTrue("glows orange, not " + hsv[0], hsv[0] > 20 && hsv[0] < 45 && hsv[1] > 0.5f);

        // Something playing in it: the LP, lit by the cover's colours, replaces the wall.
        play(VLC, "Midnight City", "M83", cover());
        waitFor(() -> hue(home.scene().key) > 300);
        assertTrue(home.hero.showsRecord());
        assertTrue("the silk follows the music", home.hero.followsSound());
    }

    @Test
    public void theAppsPageHasTheLightShowTooAndItFollowsTheMusic() throws Exception {
        HomeActivity home = start().get();
        play(VLC, "Midnight City", "M83", cover());
        assertTrue(home.hero.followsSound());
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertTrue("the wall stays on screen", home.findViewById(R.id.hero_show).isShown());
        assertFalse(carousel(home).isShown());
        assertTrue("and follows the music", home.hero.followsSound());
    }

    /** What the graphics chip makes of it. */
    static android.graphics.Bitmap drawn(int w, int h, java.util.function.Consumer<android.graphics.Canvas> what) {
        try (android.media.ImageReader screen = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1)) {
            android.graphics.HardwareRenderer chip = new android.graphics.HardwareRenderer();
            android.graphics.RenderNode page = new android.graphics.RenderNode("page");
            page.setPosition(0, 0, w, h);
            what.accept(page.beginRecording());
            page.endRecording();
            chip.setOpaque(false);
            chip.setSurface(screen.getSurface());
            chip.setContentRoot(page);
            chip.createRenderRequest().setWaitForPresent(true).syncAndDraw();
            android.media.Image.Plane plane = screen.acquireNextImage().getPlanes()[0];
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(plane.getRowStride() / plane.getPixelStride(), h, android.graphics.Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(plane.getBuffer());
            chip.destroy();
            return b;
        }
    }

    /** The colour of the carousel at a place (dp from the middle of the screen), on nothing. */
    private static int seen(HomeActivity home, float x, float y) {
        CarouselView row = carousel(home);
        float dp = home.getResources().getDisplayMetrics().density;
        return drawn(Math.round(960 * dp), Math.round(540 * dp), c -> {
            c.translate(row.getLeft(), row.getTop());
            row.draw(c);
        }).getPixel(Math.round((480 + x) * dp), Math.round((270 + y) * dp));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void theAppsStandRoundADrumAndInAStraightRowUnderAPhoto() throws Exception {
        String[] more = {"com.plexapp.android", "tv.twitch.android.app", "com.stremio.one", "org.xbmc.kodi", "com.disney.disneyplus", "com.wbd.stream", "com.soundcloud.android"};
        for (String app : more) installApp(app, app, Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        idle();
        CarouselView row = carousel(home);
        assertEquals("the middle one in its own colour", row.card(row.index()).colour(), seen(home, -120, 60));
        assertEquals("and tall", 255, android.graphics.Color.alpha(seen(home, 0, 84)));
        assertEquals("the next is as tall by it", 255, android.graphics.Color.alpha(seen(home, 230, 76)));
        assertEquals("and lower further round", 0, android.graphics.Color.alpha(seen(home, 420, 80)));
        int far = seen(home, 180, 0);
        assertTrue("the far side, dark, through the gap: " + Integer.toHexString(far), android.graphics.Color.alpha(far) > 200 && Scene.luminance(far) < 0.3f);

        row.setLow(true, true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals("nothing where it was", 0, seen(home, 0, 0));
        CarouselCard next = row.card((row.index() + 1) % row.count()), third = row.card((row.index() + 3) % row.count());
        assertEquals("146 dp along", 146 * home.getResources().getDisplayMetrics().density, next.getTranslationX(), 1);
        assertEquals("as far as today's", 0.3575f, next.getScaleX(), 0.001f);
        assertEquals("a gap with nothing behind it", 0, seen(home, 83, 189));
        assertNotEquals("the third ends", 0, seen(home, 452, 189));
        assertEquals("24 dp from the side", 0, seen(home, 460, 189));
        assertEquals("with nothing after it", 0, seen(home, 478, 189));
        assertEquals(View.VISIBLE, third.getVisibility());

        row.setLow(false, true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals("a drum again", row.card(row.index()).colour(), seen(home, -120, 60));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void whatsPlayingCoversItsAppsCardAllTheWayDownToThePhotosRow() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Midnight City", "M83", cover());
        go(home, SPOTIFY);
        waitFor(() -> home.hero.showsRecord());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        CarouselView row = carousel(home);
        CarouselCard under = row.card(row.index());
        assertTrue(home.hero.showsRecord());
        float dp = home.getResources().getDisplayMetrics().density;
        frameByFrame(true);
        try {
            for (boolean low : new boolean[]{true, false}) {
                row.setLow(low, true);
                for (int ms = 0; ms < 1200; ms += 48) {
                    for (int i = 0; i < 3; i++) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
                    float middle = under.getTranslationY() / dp, half = 86 * under.getScaleY();
                    // the words' side of the card, clear of its tile, down to its foot
                    for (float y : new float[]{-0.3f, 0f, 0.5f, 0.9f}) {
                        assertNotEquals("low " + low + ", " + ms + " ms, " + y + " of the way to its foot",
                                under.colour(), seen(home, -135 * under.getScaleX(), middle + y * half));
                    }
                }
            }
        } finally {
            frameByFrame(false);
        }
    }

    @Test
    public void theLightShowFillsTheScreenBehindEverything() throws Exception {
        HomeActivity home = start().get();
        LightShowView wall = home.findViewById(R.id.hero_show);
        View root = home.findViewById(R.id.root);
        assertEquals(root.getWidth(), wall.getWidth());
        assertEquals(root.getHeight(), wall.getHeight());
        // Behind the words, the carousel and the bar.
        android.view.ViewGroup page = home.findViewById(R.id.root);
        View hero = home.findViewById(R.id.hero);
        assertTrue(page.indexOfChild(wall) < page.indexOfChild(hero));
        assertTrue(page.indexOfChild(hero) < page.indexOfChild(carousel(home)));
        assertTrue(page.indexOfChild(wall) < page.indexOfChild(home.findViewById(R.id.apps_page)));
        assertTrue(page.indexOfChild(carousel(home)) < page.indexOfChild(home.findViewById(R.id.top_bar)));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void mediaAppsShowWhatWasRecentlyPlayedWhenIdle() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        Context app = RuntimeEnvironment.getApplication();
        MediaController spotify = play(SPOTIFY, "Midnight City", "M83", cover());
        waitFor(() -> !MediaHistory.withCovers(app, SPOTIFY).isEmpty()); // saved in the background

        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        afterTheGrace();
        assertEquals(View.GONE, home.findViewById(R.id.np_bar).getVisibility());

        // Nothing playing: Spotify's card shows what was played, with its cover, instead of the logo.
        go(home, SPOTIFY);
        waitFor(() -> "Midnight City".equals(text(home, R.id.hero_title)) && home.hero.showsRecord());
        assertEquals("Spotify", text(home, R.id.music_app));
        assertTrue(text(home, R.id.hero_kind), text(home, R.id.hero_kind).startsWith("M83 · "));
        assertFalse("its record stays in the sleeve", home.hero.recordForTests().isPlaying());

        // Apps with no history keep their own card.
        go(home, NETFLIX); // Netflix
        idle();
        assertEquals("Netflix", text(home, R.id.hero_title));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void aVideosThumbnailIsNotShownOnceItStops() throws Exception {
        HomeActivity home = start().get();
        Context app = RuntimeEnvironment.getApplication();
        android.graphics.Bitmap thumbnail = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888);
        thumbnail.eraseColor(0xFF2266AA);
        MediaController youtube = play(YOUTUBE, "Lofi Hip Hop Radio", "Lofi Girl", thumbnail);
        waitFor(() -> !MediaHistory.withCovers(app, YOUTUBE).isEmpty());
        shadowOf(youtube).setPlaybackState(state(PlaybackState.STATE_STOPPED));
        shadowOf(youtube).executeOnPlaybackStateChanged(youtube.getPlaybackState());
        afterTheGrace();

        // No previews: YouTube's card shows its name and wall, not the video it played.
        go(home, YOUTUBE);
        idle();
        assertEquals("YouTube", text(home, R.id.hero_title));
        assertNull(home.hero.currentFeature());
    }

    private static android.graphics.Bitmap cover() {
        android.graphics.Bitmap cover = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        cover.eraseColor(0xFFDB2777);
        return cover;
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void theSoundWaveFollowsTheMusicUnderTheSong() throws Exception {
        allowListening();
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Midnight City", "M83", cover());
        go(home, SPOTIFY); // Spotify: the hero shows the song, the silk follows it
        idle();
        assertTrue(home.hero.followsSound());

        // The TV shares its sound: the panel follows it. A bassy song lights the bass columns...
        android.media.audiofx.Visualizer visualizer = home.soundWave.visualizerForTests();
        assertNotNull(visualizer);
        ShadowVisualizer audio = org.robolectric.shadow.api.Shadow.extract(visualizer);
        float[] levels = new float[SoundWave.COLUMNS];
        audio.setSource(spectrum(60, 1, 1));
        audio.triggerDataCapture();
        assertEquals(SoundWave.Status.FOLLOWING, home.soundWave.status());
        home.soundWave.levels(1.0, levels);
        assertTrue("bass lit", average(levels, 40, 250) > 0.7f);
        assertTrue("little voice or treble", average(levels, 250, 4000) < 0.35f && average(levels, 4000, 16000) < 0.35f);

        // ...a sung part the voice columns...
        audio.setSource(spectrum(2, 30, 1));
        audio.triggerDataCapture();
        home.soundWave.levels(1.0, levels);
        assertTrue("voice lit", average(levels, 250, 4000) > 0.5f);
        assertTrue(average(levels, 40, 250) < 0.3f && average(levels, 4000, 16000) < 0.3f);

        // ...and cymbals the treble, even though they carry less raw energy than the kick under them.
        audio.setSource(spectrum(6, 3, 3));
        audio.triggerDataCapture();
        home.soundWave.levels(1.0, levels);
        float bass = average(levels, 40, 250), voice = average(levels, 250, 4000), treble = average(levels, 4000, 16000);
        assertTrue("treble leads: " + bass + " " + voice + " " + treble, treble > bass && treble > voice);

        // The menu says so.
        home.findViewById(R.id.tab_settings).performClick();
        choose("Audio visualizer: On");
        assertTrue(sheetMessage().contains("Right now: it follows the music."));
        choose("Close");

        // Other apps' cards follow the music too, in their own colour.
        go(home, NETFLIX); // Netflix
        idle();
        assertTrue(home.hero.followsSound());
        assertNotNull(home.soundWave.visualizerForTests()); // still listening
        assertFalse(home.hero.showsRecord()); // only the music app gets the LP

        // On Apps the silk isn't there, but Deco keeps listening, so coming back to Home doesn't start the
        // visualizer afresh while the tab bar's light glides.
        home.findViewById(R.id.tab_apps).performClick();
        idle();
        assertNotNull(home.soundWave.visualizerForTests());
    }

    @Test
    public void aTvThatKeepsItsSoundPrivateStillGetsAMovingLine() throws Exception {
        allowListening();
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        MediaController spotify = play(SPOTIFY, "Midnight City", "M83", null);
        go(home, SPOTIFY);
        idle();
        ShadowVisualizer audio = org.robolectric.shadow.api.Shadow.extract(home.soundWave.visualizerForTests());
        audio.setSource(music(0)); // only silence, however long it plays
        for (int i = 0; i < 7; i++) {
            audio.triggerDataCapture();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        }
        assertEquals(SoundWave.Status.TV_SILENT, home.soundWave.status());
        float[] levels = new float[SoundWave.COLUMNS];
        home.soundWave.levels(1.3, levels);
        assertTrue("it moves on its own while playing", max(levels) > 0.2f);

        // Paused: the line goes flat.
        shadowOf(spotify).setPlaybackState(state(PlaybackState.STATE_PAUSED));
        shadowOf(spotify).executeOnPlaybackStateChanged(spotify.getPlaybackState());
        idle();
        home.soundWave.levels(1.3, levels);
        assertEquals(0f, max(levels), 0f);
        assertFalse("paused: back to the airstream", home.hero.followsSound());
    }

    @Test
    public void withoutPermissionTheWaveMovesOnItsOwnAndCanBeTurnedOff() throws Exception {
        installApp(SPOTIFY, "Spotify", Intent.CATEGORY_LEANBACK_LAUNCHER);
        HomeActivity home = start().get();
        play(SPOTIFY, "Midnight City", "M83", null);
                idle();
        assertTrue(home.hero.followsSound());
        assertNull(home.soundWave.visualizerForTests()); // not allowed to listen
        assertEquals(SoundWave.Status.NO_PERMISSION, home.soundWave.status());
        float[] levels = new float[SoundWave.COLUMNS];
        home.soundWave.levels(2.0, levels);
        assertTrue(max(levels) > 0.2f);

        // The menu offers to allow it, and to turn the wave off.
        home.findViewById(R.id.tab_settings).performClick();
        choose("Audio visualizer: On");
        assertTrue(sheetMessage().contains("Deco isn't allowed to hear the TV's sound"));
        assertEquals(List.of("Let Deco hear the TV's sound", "Turn off the visualizer", "Close"), sheetItems());
        choose("Turn off the visualizer");
        assertFalse(home.hero.followsSound()); // just the airstream
        home.findViewById(R.id.tab_settings).performClick();
        assertTrue(sheetItems().contains("Audio visualizer: Off"));
    }

    private static void allowListening() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    }

    /** The TV's sound as the visualizer sees it: the same loudness in every frequency. */
    private static ShadowVisualizer.VisualizerSource music(int loudness) {
        return new ShadowVisualizer.VisualizerSource() {
            @Override
            public int getSamplingRate() {
                return 44100000; // in millihertz
            }

            @Override
            public int getFft(byte[] fft) {
                java.util.Arrays.fill(fft, (byte) loudness);
                return android.media.audiofx.Visualizer.SUCCESS;
            }
        };
    }

    /** Music as the visualizer sees it, with this much bass (to 250 Hz), voice (to 4 kHz) and treble. */
    private static ShadowVisualizer.VisualizerSource spectrum(int bass, int voice, int treble) {
        return new ShadowVisualizer.VisualizerSource() {
            @Override
            public int getSamplingRate() {
                return 44100000; // in millihertz
            }

            @Override
            public int getFft(byte[] fft) {
                double binHz = 44100.0 / fft.length;
                for (int k = 1; k < fft.length / 2; k++) {
                    double hz = k * binHz;
                    byte v = (byte) (hz <= 250 ? bass : hz <= 4000 ? voice : treble);
                    fft[2 * k] = v;
                    fft[2 * k + 1] = v;
                }
                return android.media.audiofx.Visualizer.SUCCESS;
            }
        };
    }

    /** The average level of the panel's columns between these frequencies. */
    private static float average(float[] levels, double fromHz, double toHz) {
        int from = SoundWave.columnOf(fromHz * 1.01), to = SoundWave.columnOf(toHz * 0.99);
        float sum = 0;
        for (int c = from; c <= to; c++) sum += levels[c];
        return sum / (to - from + 1);
    }

    private static float max(float[] values) {
        float m = 0;
        for (float v : values) m = Math.max(m, v);
        return m;
    }

    private static String sheetMessage() {
        return ((TextView) ShadowDialog.getLatestDialog().findViewById(R.id.sheet_message)).getText().toString();
    }

    @Test
    public void aPlayingVideoGetsTheLightShowInItsAppsColourNotItsThumbnail() throws Exception {
        HomeActivity home = start().get();
        android.graphics.Bitmap thumbnail = android.graphics.Bitmap.createBitmap(1280, 720, android.graphics.Bitmap.Config.ARGB_8888);
        thumbnail.eraseColor(0xFF2266AA); // a blue picture
        play(YOUTUBE, "Lofi Hip Hop Radio", "Lofi Girl", thumbnail);
        go(home, YOUTUBE); // YouTube
        idle();
        assertEquals("Lofi Hip Hop Radio", text(home, R.id.hero_title));
        assertFalse("only music gets an LP", home.hero.showsRecord());
        assertTrue(home.hero.followsSound());
        assertEquals("YouTube's red, not the thumbnail's blue", 0f, hue(home.scene().key), 5f);
    }

    @Test
    public void withoutNotificationAccessThereIsNoPlayerRow() throws Exception {
        HomeActivity home = start().get();
        home.findViewById(R.id.tab_settings).performClick();
        idle();
        assertTrue(sheetItems().contains("Now playing: Off"));
        assertEquals(View.GONE, home.findViewById(R.id.np_bar).getVisibility());
    }

    @Test
    public void homeButtonServiceOnlyReactsToGoogleTv() {
        HomeButtonService service = Robolectric.setupService(HomeButtonService.class);

        AccessibilityEvent other = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        other.setPackageName(YOUTUBE);
        service.onAccessibilityEvent(other);
        assertNull(shadowOf(service).getNextStartedActivity());

        AccessibilityEvent googleTv = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        googleTv.setPackageName(HomeButtonService.GOOGLE_TV);
        service.onAccessibilityEvent(googleTv);
        Intent started = shadowOf(service).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(HomeActivity.class.getName(), started.getComponent().getClassName());
    }

    @Test
    public void manifestDeclaresTheHomeEntry() {
        PackageManager pm = RuntimeEnvironment.getApplication().getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        boolean found = false;
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
            if (ri.activityInfo.name.equals(HomeActivity.class.getName())) found = true;
        }
        assertTrue("HomeActivity must answer the HOME intent", found);
    }

    // ---- helpers ----

    private ActivityController<HomeActivity> start() throws Exception {
        ActivityController<HomeActivity> controller = Robolectric.buildActivity(HomeActivity.class).setup();
        HomeActivity home = controller.get();
        for (int i = 0; i < 250; i++) {
            idle();
            View focused = focus(home);
            if (focused != null && focused.getTag(R.id.tag_app) != null) return controller;
            Thread.sleep(20);
        }
        throw new AssertionError("the launcher never showed its apps");
    }

    private interface Check {
        boolean ok();
    }

    /** Waits for background work (TVmaze, images) to show up on screen. */
    private static void waitFor(Check check) throws Exception {
        for (int i = 0; i < 150; i++) {
            idle();
            if (check.ok()) return;
            Thread.sleep(20);
        }
        throw new AssertionError("timed out waiting");
    }

    private static PlaybackState state(int state) {
        return new PlaybackState.Builder().setState(state, 60000, state == PlaybackState.STATE_PLAYING ? 1f : 0f).build();
    }

    /** Something starts playing in an app, with notification access on. */
    private static MediaController play(String pkg, String title, String artist, android.graphics.Bitmap art) {
        Context app = RuntimeEnvironment.getApplication();
        Settings.Secure.putString(app.getContentResolver(), "enabled_notification_listeners",
                new ComponentName(app, MediaListenerService.class).flattenToString());
        MediaController controller = new MediaSession(app, pkg).getController();
        shadowOf(controller).setPackageName(pkg);
        MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 240000);
        if (art != null) metadata.putBitmap(MediaMetadata.METADATA_KEY_ART, art);
        shadowOf(controller).setMetadata(metadata.build());
        shadowOf(controller).setPlaybackState(state(PlaybackState.STATE_PLAYING));
        shadowOf(app.getSystemService(MediaSessionManager.class)).addController(controller);
        idle();
        return controller;
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
    }

    private static View focus(HomeActivity home) {
        return home.getWindow().getDecorView().findFocus();
    }

    private static String text(HomeActivity home, int id) {
        return ((TextView) home.findViewById(id)).getText().toString();
    }

    private static void press(HomeActivity home, int keyCode) {
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        idle();
    }

    /** A press of the remote that may also move focus, as the system does when nothing takes the arrow. */
    private static void remote(HomeActivity home, int keyCode) {
        boolean taken = home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        int direction = keyCode == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : keyCode == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (!taken && direction != 0) {
            View next = focus(home).focusSearch(direction);
            if (next != null) next.requestFocus(direction);
        }
        idle();
    }

    /** The TV's "Animator duration scale": 0 turns animations off. */
    private static void animationSpeed(float scale) {
        org.robolectric.util.ReflectionHelpers.callStaticMethod(android.animation.ValueAnimator.class, "setDurationScale",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(float.class, scale));
    }

    private static CarouselView carousel(HomeActivity home) {
        return home.findViewById(R.id.carousel);
    }

    /** Home's apps, in order. */
    private static List<String> row(HomeActivity home) {
        List<String> packages = new ArrayList<>();
        for (AppEntry app : carousel(home).apps()) packages.add(app.packageName);
        return packages;
    }

    /** Presses right until this app is in the middle. */
    private static void go(HomeActivity home, String packageName) {
        carousel(home).requestFocus();
        for (int i = 0; i < carousel(home).count() && !packageName.equals(carousel(home).selected().packageName); i++) {
            press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        }
        assertEquals(packageName, carousel(home).selected().packageName);
    }

    /** Where an app's card is on the screen (px). */
    private static android.graphics.RectF place(HomeActivity home, String packageName) {
        CarouselView row = carousel(home);
        View card = row.card(row.indexOf(packageName));
        android.graphics.RectF at = new android.graphics.RectF(0, 0, card.getWidth(), card.getHeight());
        card.getMatrix().mapRect(at);
        at.offset(card.getLeft() + row.getLeft(), card.getTop() + row.getTop());
        return at;
    }

    private static List<String> grid(HomeActivity home) {
        RecyclerView grid = home.findViewById(R.id.apps_grid);
        List<String> result = new ArrayList<>();
        for (AppEntry app : ((CardAdapter) grid.getAdapter()).items()) result.add(app.packageName);
        return result;
    }

    private static View gridCard(HomeActivity home, int position) {
        RecyclerView grid = home.findViewById(R.id.apps_grid);
        RecyclerView.ViewHolder card = grid.findViewHolderForAdapterPosition(position);
        assertNotNull("grid card " + position + " not laid out", card);
        return card.itemView;
    }

    private static List<String> sheetItems() {
        idle();
        Dialog sheet = ShadowDialog.getLatestDialog();
        assertNotNull("no sheet open", sheet);
        LinearLayout items = sheet.findViewById(R.id.sheet_rows);
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < items.getChildCount(); i++) {
            if (items.getChildAt(i) instanceof TextView) {
                labels.add(label(items.getChildAt(i)));
            }
        }
        return labels;
    }

    /** A row's words, and what it's set to after a colon. */
    private static String label(View row) {
        String value = row instanceof RowView ? ((RowView) row).value() : "";
        return ((TextView) row).getText() + (value.isEmpty() ? "" : ": " + value);
    }

    /** Presses OK on the sheet row with this label. */
    private static void choose(String label) {
        List<String> labels = sheetItems();
        LinearLayout items = ShadowDialog.getLatestDialog().findViewById(R.id.sheet_rows);
        for (int i = 0; i < items.getChildCount(); i++) {
            View row = items.getChildAt(i);
            if (row instanceof TextView && label(row).equals(label)) {
                row.performClick();
                idle();
                return;
            }
        }
        throw new AssertionError("no \"" + label + "\" in " + labels);
    }
}
