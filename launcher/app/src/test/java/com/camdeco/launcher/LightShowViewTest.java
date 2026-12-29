package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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
        frame.eraseColor(0xFF000000); // the black page
        view.draw(new Canvas(frame));
    }

    @Test
    public void wholeStripsFillTheScreen() {
        assertEquals("whole strips of three, a dark column between them", 3, view.columnsForTests() % 4);
        assertTrue("right across: " + view.columnsForTests(), view.columnsForTests() * 24 > 960 - 4 * 24);
        assertEquals("from top to bottom, as many above the middle as below", 22, view.rowsForTests());
    }

    @Test
    public void theLampsHaveTheirColoursAndTheirLightLiesSoftlyRoundThem() {
        view.setScene(new Scene(0xFFE50914)); // Netflix's red
        loud();
        int heart = pixel(1, 11), end = pixel(1, 0), gap = pixel(3, 11);
        float lamp = 0f;
        for (int r = 0; r < 22; r++) lamp = Math.max(lamp, Scene.luminance(pixel(1, r)));
        assertTrue("light in the dark column beside it", Scene.luminance(gap) > 0.02f);
        assertTrue("but softer than the lamp", Scene.luminance(gap) < 0.9f * lamp);
        // The app's own red towards the ends, orange in the heart, and nothing against it anywhere.
        assertTrue("red: " + Integer.toHexString(end), Color.red(end) > 1.3f * Color.blue(end));
        assertTrue("orange: " + Integer.toHexString(heart), Color.red(heart) > Color.green(heart) && Color.green(heart) > 1.2f * Color.blue(heart));
        for (int r = 0; r < 22; r++) assertTrue(Color.red(pixel(1, r)) > Color.blue(pixel(1, r)));
    }

    @Test
    public void behindTheAppsPageItsDimmer() {
        play(60, 1, 1, 90);
        float before = brightest(60, 540, 40);
        view.setBehindApps(true);
        play(60, 1, 1, 60);
        assertEquals(0.42f, brightest(60, 540, 40) / before, 0.06f);
        view.setBehindApps(false);
        play(60, 1, 1, 60);
        assertEquals(before, brightest(60, 540, 40), 0.06f);
    }

    /** The loudest music there is. */
    private void loud() {
        for (int b = 0; b < SoundWave.COLUMNS; b++) view.showForTests(b, 1f);
        view.setReactive(true);
        draw();
    }

    /** The colour on screen at a lamp's middle. */
    private int pixel(int column, int row) {
        float pitch = frame.getHeight() / 22.5f;
        return frame.getPixel(Math.round((frame.getWidth() - view.columnsForTests() * pitch) / 2 + (column + 0.5f) * pitch),
                Math.round((frame.getHeight() - 22 * pitch) / 2 + (row + 0.5f) * pitch));
    }

    @Test
    public void aFrameIsAHandfulOfPicturesHoweverMuchIsLit() {
        play(100, 100, 100, 90); // everything lit
        int[] drawn = new int[2];
        view.draw(new Canvas(frame) {
            @Override
            public void drawBitmap(Bitmap b, float x, float y, android.graphics.Paint p) {
                drawn[0]++;
                super.drawBitmap(b, x, y, p);
            }

            @Override
            public void drawBitmap(Bitmap b, android.graphics.Rect from, android.graphics.RectF to, android.graphics.Paint p) {
                drawn[0]++;
                super.drawBitmap(b, from, to, p);
            }

            @Override
            public void drawPaint(android.graphics.Paint p) {
                drawn[0]++;
            }

            @Override
            public void drawRect(android.graphics.RectF r, android.graphics.Paint p) {
                drawn[1]++;
            }

            @Override
            public void drawRoundRect(android.graphics.RectF r, float x, float y, android.graphics.Paint p) {
                drawn[1]++;
            }
        });
        assertEquals("the soft light, the lamps and the grain", 3, drawn[0]);
        assertEquals("no lamp drawn on its own", 0, drawn[1]);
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
                    if (v > 0.4f) lit++;
                    state.append(v > 0.4f ? '#' : '.');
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
    public void everyShowMovesAndIsItsOwn() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int show = 0; show < LightShowView.SILK; show++) {
            view.setShow(show);
            String before = null;
            float most = 0f, all = 0f;
            for (int i = 0; i < 6; i++) {
                view.advanceForTests(1f);
                draw();
                StringBuilder state = new StringBuilder();
                for (int r = 0; r < view.rowsForTests(); r++) {
                    for (int c = 0; c < view.columnsForTests(); c++) {
                        float v = view.lampForTests(c, r);
                        assertTrue(v >= 0f && v <= 1f && (c % 4 != 3 || v == 0f));
                        most = Math.max(most, v);
                        all += v / view.rowsForTests() / view.columnsForTests() / 6;
                        state.append(Math.round(v * 9));
                    }
                }
                assertNotEquals("it moves", before, before = state.toString());
                assertTrue("unlike the others", seen.add(before));
            }
            assertTrue("bright lights in the dark: " + show + " " + most + " " + all, most > 0.55f && all > 0.04f && all < 0.4f);
        }
    }

    @Test
    public void theSilksFoldsFallAndLiftWithTheMusic() {
        view.setShow(LightShowView.SILK);
        draw();
        float low = 1f, high = 0f, moved = 0f;
        float[][] before = new float[20][20];
        for (int y = 0; y < 20; y++) for (int x = 0; x < 20; x++) before[y][x] = view.silkForTests(x / 19f, y / 19f);
        view.advanceForTests(1f);
        draw();
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 20; x++) {
                float v = view.silkForTests(x / 19f, y / 19f);
                low = Math.min(low, v);
                high = Math.max(high, v);
                moved = Math.max(moved, Math.abs(v - before[y][x]));
                before[y][x] = v;
            }
        }
        assertTrue("lit folds, dark between them: " + low + " to " + high, low < 0.1f && high > 0.4f);
        assertTrue("moving, gently: " + moved, moved > 0.02f && moved < 0.45f);
        for (int b = 0; b < SoundWave.COLUMNS / 4; b++) view.showForTests(b, 0.8f); // a loud bass, at the left
        view.setReactive(true);
        draw();
        float left = 0f, right = 0f;
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 20; x++) {
                float by = Math.abs(view.silkForTests(x / 19f, y / 19f) - before[y][x]);
                if (x < 5) left += by;
                if (x > 14) right += by;
            }
        }
        assertTrue("lifted where the sound is: " + left + " vs " + right, left > 4 * right);
    }

    @Test
    public void behindTheWordsTheLampsAreDimmer() {
        loud();
        float words = Scene.luminance(pixel(17, 18)), side = Scene.luminance(pixel(1, 18)); // the same tone, both lit in full
        assertTrue("words " + words + " vs side " + side, side > 0.1f && words < 0.65f * side);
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
            for (int r = 0; r < view.rowsForTests(); r++) if (view.lampForTests(c, r) > 0.25f) lit++;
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
        assertTrue(view.lampForTests(c, middle) > 0.65f);
        assertTrue("softer toward the end", view.lampForTests(c, middle - 5) < 0.7f * view.lampForTests(c, middle) && view.lampForTests(c, middle - 5) > 0f);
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
