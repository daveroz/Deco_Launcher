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

/** The silk behind both pages: folds in the app's colours, lifted by the music. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LightShowViewTest {
    private LightShowView view;
    private Bitmap frame;

    @Before
    public void setUp() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        view = new LightShowView(app, null);
        view.awaitGrainForTests();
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

    /** The lightest and the darkest of the screen now, from 0 to 1. */
    private float[] range() {
        float low = 1f, high = 0f;
        for (int y = 20; y < frame.getHeight(); y += 40) {
            for (int x = 20; x < frame.getWidth(); x += 40) {
                float v = Scene.luminance(frame.getPixel(x, y));
                low = Math.min(low, v);
                high = Math.max(high, v);
            }
        }
        return new float[]{low, high};
    }

    @Test
    public void itHasTheAppsColourAndTheOneAcrossFromIt() {
        view.setScene(new Scene(0xFFE50914)); // Netflix's red
        for (int i = 0; i < 60; i++) draw16();
        int red = 0, blue = 0;
        for (int y = 5; y < frame.getHeight(); y += 10) {
            for (int x = 5; x < frame.getWidth(); x += 10) {
                int c = frame.getPixel(x, y);
                if (Color.red(c) > 1.8f * Color.blue(c) && Color.red(c) > 60) red++;
                if (Color.blue(c) > 1.2f * Color.red(c) && Color.blue(c) > 60) blue++;
            }
        }
        assertTrue("red folds, blue in their hearts: " + red + " " + blue, red > 1000 && blue > 200);
    }

    /** How bright the screen's 1st, 50th and 99th hundredths are, 0 to 255, in squares of 8 pixels, about what an eye takes in from
     * a sofa; and the average of each square of 40. */
    private float[][] light() {
        int w = frame.getWidth(), h = frame.getHeight();
        int[] pixels = new int[w * h];
        frame.getPixels(pixels, 0, w, 0, 0, w, h);
        float[] all = new float[(w / 8) * (h / 8)], squares = new float[(w / 40) * (h / 40)];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = pixels[y * w + x];
                float v = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c);
                all[y / 8 * (w / 8) + x / 8] += v / 64;
                squares[y / 40 * (w / 40) + x / 40] += v / 1600;
            }
        }
        java.util.Arrays.sort(all);
        return new float[][]{{all[all.length / 100], all[all.length / 2], all[all.length * 99 / 100]}, squares};
    }

    @Test
    public void theGrainLeavesTheLightAndItsRangeAsTheyWere() {
        view.setScene(new Scene(0xFFE50914));
        for (int i = 0; i < 60; i++) draw16();
        float[][] with = light();
        view.withoutGrainForTests();
        draw();
        float[][] without = light();
        String[] name = {"darkest", "middle", "lightest"};
        for (int i = 0; i < 3; i++) assertEquals(name[i], without[0][i], with[0][i], 1.5f);
        for (int i = 0; i < with[1].length; i++) assertEquals("everywhere as bright", without[1][i], with[1][i], 2f); // specks lie a little closer here and there
    }

    @Test
    public void behindTheAppsPageItsDimmer() {
        draw16();
        float before = range()[1];
        assertTrue("lit: " + before, before > 0.4f);
        view.setBehindApps(true);
        for (int i = 0; i < 60; i++) draw16();
        assertTrue("dimmer: " + range()[1], range()[1] < 0.6f * before);
        view.setBehindApps(false);
        for (int i = 0; i < 60; i++) draw16();
        assertEquals(before, range()[1], 0.12f);
    }

    @Test
    public void aFrameIsAHandfulOfPicturesHoweverLoudItIs() {
        play(100, 100, 100, 90); // the loudest there is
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
        assertEquals("the cloth with its grain, in one go", 1, drawn[0]);
        assertEquals("nothing drawn on its own", 0, drawn[1]);
    }

    @Test
    public void theSilksFoldsFallAndLiftWithTheMusic() {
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
    public void behindTheWordsItsDarker() {
        float words = 0f, side = 0f; // the app's name, and the same height at the left
        for (int i = 0; i < 40; i++) {
            view.advanceForTests(2f);
            draw();
            for (int d = -40; d <= 40; d += 20) {
                words += Scene.luminance(frame.getPixel(960 + d, 2 * (270 + 144)));
                side += Scene.luminance(frame.getPixel(140 + d, 2 * (270 + 144)));
            }
        }
        assertTrue("words " + words + " vs side " + side, words < 0.75f * side);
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

    private float loudest(double fromHz, double toHz) {
        float best = 0f;
        for (int b = SoundWave.columnOf(fromHz * 1.01); b <= SoundWave.columnOf(toHz * 0.99); b++) best = Math.max(best, view.level(b));
        return best;
    }

    @Test
    public void whileMusicPlaysItFollowsBassVoicesAndTreble() {
        play(60, 1, 1, 60);
        assertTrue("bass", loudest(40, 200) > 0.5f && loudest(40, 200) > 2 * loudest(400, 3000));
        play(2, 30, 1, 60);
        assertTrue("voice", loudest(400, 3000) > 0.4f && loudest(400, 3000) > loudest(40, 200));
        play(6, 3, 3, 60);
        assertTrue("treble", loudest(5000, 16000) > loudest(40, 200));
    }

    @Test
    public void itRisesQuicklyAndSettlesGently() {
        int band = SoundWave.columnOf(100);
        play(60, 1, 1, 9); // about 0.15 s of a loud bass
        assertTrue("rises within a moment: " + view.level(band), view.level(band) > 0.6f);
        view.setSource(null); // silence
        for (int i = 0; i < 9; i++) draw16();
        assertTrue("still settling a moment later: " + view.level(band), view.level(band) > 0.3f);
        for (int i = 0; i < 150; i++) draw16();
        assertTrue("still after a while: " + view.level(band), view.level(band) < 0.05f);
    }

    @Test
    public void pausedItMovesOnItsOwn() {
        play(60, 1, 1, 60);
        assertTrue(view.bass() > 0.3f);
        view.setReactive(false);
        for (int i = 0; i < 60; i++) draw16();
        assertEquals("no sound in it", 0f, view.bass(), 0.01f);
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
