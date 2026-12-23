package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** An app's light show: a wall of square lamps over the whole screen, played in strips, behind the carousel. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LightShowViewTest {
    private LightShowView view;
    private Bitmap frame;

    @Before
    public void setUp() {
        Context app = RuntimeEnvironment.getApplication();
        view = new LightShowView(app, null);
        float dp = app.getResources().getDisplayMetrics().density;
        int w = Math.round(960 * dp), h = Math.round(540 * dp);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, w, h);
        frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    }

    private void draw() {
        frame.eraseColor(0);
        view.draw(new Canvas(frame));
    }

    @Test
    public void wholeStripsFillTheScreen() {
        assertEquals("whole strips of three, a dark column between them", 3, view.columnsForTests() % 4);
        assertTrue("right across: " + view.columnsForTests(), view.columnsForTests() * 24 > 960 - 4 * 24);
        assertEquals("from top to bottom, as many above the middle as below", 22, view.rowsForTests());
    }

    @Test
    public void theLampsStayDimSoTheCardsAreTheBrightestThing() {
        view.setScene(new Scene(0xFFFFFFFF));
        view.setReactive(true);
        play(100, 100, 100, 90);
        for (int y = 5; y < frame.getHeight(); y += 7) {
            for (int x = 5; x < frame.getWidth() / 8; x += 7) { // clear of the middle card's glow
                assertTrue(Scene.luminance(frame.getPixel(x, y)) < 0.6f * Scene.luminance(view.keyColour()));
            }
        }
    }

    @Test
    public void theAirstreamCrossesTheWall() {
        int lit = 0;
        String before = null;
        boolean changed = false;
        for (int i = 0; i < 40; i++) {
            view.advanceForTests(0.5f);
            draw();
            StringBuilder state = new StringBuilder();
            for (int r = 0; r < view.rowsForTests(); r++) {
                for (int c = 0; c < view.columnsForTests(); c++) {
                    float v = view.lampForTests(c, r);
                    if (v > 0.5f) lit++;
                    state.append(v > 0.5f ? '#' : '.');
                    if (c % 4 == 3) assertEquals("the column between strips stays dark", 0f, v, 0f);
                }
            }
            if (before != null && !before.equals(state.toString())) changed = true;
            before = state.toString();
        }
        assertTrue("lamps light up: " + lit, lit > 100);
        assertTrue("the air moves on", changed);
    }

    @Test
    public void behindTheWordsItsNearlyDark() {
        view.setReactive(true);
        for (int b = 0; b < SoundWave.COLUMNS; b++) view.showForTests(b, 1f);
        draw();
        float dp = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
        float words = brightest(480 * dp, 452 * dp, 60 * dp), side = brightest(60 * dp, 300 * dp, 60 * dp);
        assertTrue("words " + words + " vs side " + side, side > 0.05f && words < 0.35f * side);
    }

    private float brightest(float x, float y, float reach) {
        float best = 0f;
        for (float a = x - reach; a < x + reach; a += 3) {
            for (float b = y - reach / 3; b < y + reach / 3; b += 3) best = Math.max(best, Scene.luminance(frame.getPixel((int) a, (int) b)));
        }
        return best;
    }

    @Test
    public void aPressSendsAWaveOfLightAcross() {
        play(0, 0, 0, 60); // silence: the wall is dark
        view.sweep(1);
        for (int i = 0; i < 12; i++) draw16();
        int early = brightestColumn();
        for (int i = 0; i < 15; i++) draw16();
        assertTrue("it moves to the right: " + early + " then " + brightestColumn(), brightestColumn() > early + 5);
        for (int i = 0; i < 60; i++) draw16();
        assertTrue("and is gone", columnLight(brightestColumn()) < 1.5f);
        view.sweep(-1);
        for (int i = 0; i < 12; i++) draw16();
        assertTrue("to the left, from the right", brightestColumn() > view.columnsForTests() / 2);
    }

    @Test
    public void theGlowLeavesWithTheCardAndComesWithTheNext() {
        view.setScene(new Scene(0xFFE50914));
        view.setRunning(true);
        for (int i = 0; i < 60; i++) draw16();
        float dp = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
        // just above the middle card, in the dark column between two strips
        float x = 480 * dp, y = 146 * dp, still = brightest(x, y, 9 * dp);
        view.sweep(1);
        for (int i = 0; i < 9; i++) draw16();
        assertTrue("gone while the row moves", brightest(x, y, 9 * dp) < 0.4f * still);
        for (int i = 0; i < 60; i++) draw16();
        assertEquals("back round the next card", still, brightest(x, y, 9 * dp), 0.2f * still);
    }

    private float columnLight(int c) {
        float sum = 0f;
        for (int r = 0; r < view.rowsForTests(); r++) sum += view.lampForTests(c, r);
        return sum;
    }

    private int brightestColumn() {
        int best = 0;
        for (int c = 0; c < view.columnsForTests(); c++) if (columnLight(c) > columnLight(best)) best = c;
        return best;
    }

    @Test
    public void itsLitInTheScenesColour() {
        view.setScene(new Scene(0xFFE50914));
        assertEquals(new Scene(0xFFE50914).key, view.keyColour());
        assertNotEquals(Scene.idle().key, view.keyColour());
    }

    // ---- Following the sound ----

    /** Plays this much bass (to 250 Hz), voice (to 4 kHz) and treble for a while, following the sound. */
    private void play(int bass, int voice, int treble, int frames) {
        SoundWave wave = new SoundWave(RuntimeEnvironment.getApplication());
        wave.onFftDataCapture(null, fft(bass, voice, treble), 44100000);
        view.setSource(wave);
        view.setReactive(true);
        for (int i = 0; i < frames; i++) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16));
            draw();
        }
    }

    /** The tallest lit column (in lamps) among the music's columns for these frequencies. */
    private int tallest(double fromHz, double toHz) {
        int from = SoundWave.columnOf(fromHz * 1.01), to = SoundWave.columnOf(toHz * 0.99);
        int best = 0;
        for (int c = 0; c < view.columnsForTests(); c++) {
            int band = view.bandOfColumn(c);
            if (band < from || band > to) continue;
            int lit = 0;
            for (int r = 0; r < view.rowsForTests(); r++) if (view.lampForTests(c, r) > 0.35f) lit++;
            best = Math.max(best, lit);
        }
        return best;
    }

    @Test
    public void whileMusicPlaysBassLightsTheLeftVoicesTheMiddleTrebleTheRight() {
        play(60, 1, 1, 60);
        assertTrue("bass: " + tallest(40, 200) + " vs voice " + tallest(400, 3000), tallest(40, 200) >= 5 && tallest(40, 200) > 2 * tallest(400, 3000));
        play(2, 30, 1, 60);
        assertTrue("voice: " + tallest(400, 3000) + " vs bass " + tallest(40, 200), tallest(400, 3000) >= 4 && tallest(400, 3000) > tallest(40, 200));
        play(6, 3, 3, 60);
        assertTrue("treble: " + tallest(5000, 16000) + " vs bass " + tallest(40, 200), tallest(5000, 16000) > tallest(40, 200));
        // Bass on the left edge, treble at the right edge.
        assertEquals(0, view.bandOfColumn(0));
        assertEquals(SoundWave.COLUMNS - 1, view.bandOfColumn(lastLampColumn()));
    }

    @Test
    public void columnsRiseQuicklyAndSettleGently() {
        int band = SoundWave.columnOf(100);
        play(60, 1, 1, 9); // about 0.15 s of a loud bass
        assertTrue("rises within a moment: " + view.level(band), view.level(band) > 0.6f);
        view.setSource(null); // silence
        for (int i = 0; i < 9; i++) draw16();
        assertTrue("still settling a moment later: " + view.level(band), view.level(band) > 0.3f);
        for (int i = 0; i < 150; i++) draw16();
        assertTrue("dark after a while: " + view.level(band), view.level(band) < 0.05f);
    }

    @Test
    public void columnsOpenUpAndDownFromTheMiddleSofterAtTheirEnds() {
        view.setReactive(true);
        for (int i = 0; i < 60; i++) draw16();
        int c = 1, middle = view.rowsForTests() / 2;
        view.showForTests(view.bandOfColumn(c), 0.5f);
        draw();
        for (int r = 0; r < middle; r++) {
            assertEquals("the same above and below", view.lampForTests(c, r), view.lampForTests(c, view.rowsForTests() - 1 - r), 0.001f);
        }
        assertTrue(view.lampForTests(c, middle) > 0.9f);
        assertTrue("softer toward the end", view.lampForTests(c, middle - 5) < 0.6f && view.lampForTests(c, middle - 5) > 0f);
        assertEquals("dark beyond", 0f, view.lampForTests(c, 0), 0f);
    }

    /** The rightmost column with lamps (the very last may be a dark gap). */
    private int lastLampColumn() {
        int c = view.columnsForTests() - 1;
        while (c > 0 && view.bandOfColumn(c) < 0) c--;
        return c;
    }

    @Test
    public void pausedItGoesBackToItsPatterns() {
        play(60, 1, 1, 60);
        assertTrue(view.bass() > 0.3f);
        view.setReactive(false);
        for (int i = 0; i < 60; i++) draw16();
        assertEquals("no sound on the wall", 0f, view.bass(), 0.01f);
    }

    private void draw16() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16));
        draw();
    }

    /** Music as the visualizer sees it, with this much bass (to 250 Hz), voice (to 4 kHz) and treble. */
    private static byte[] fft(int bass, int voice, int treble) {
        byte[] fft = new byte[1024];
        double binHz = 44100.0 / fft.length;
        for (int k = 1; k < fft.length / 2; k++) {
            double hz = k * binHz;
            byte v = (byte) (hz <= 250 ? bass : hz <= 4000 ? voice : treble);
            fft[2 * k] = v;
            fft[2 * k + 1] = v;
        }
        return fft;
    }
}
