package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The grain: fine, there to be seen, and neither lighter nor darker on the whole. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrainTest {
    private static final int N = Grain.SIZE;
    private final int[] pixels = new int[N * N];

    /** How alike two channels are, this many pixels apart, from 0 to 1. */
    private float alike(int channel, int other, int dx, int dy) {
        double sum = 0, a2 = 0, b2 = 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double a = (pixels[y * N + x] >> channel & 255) - 127.5, b = (pixels[(y + dy) % N * N + (x + dx) % N] >> other & 255) - 127.5;
                sum += a * b;
                a2 += a * a;
                b2 += b * b;
            }
        }
        return (float) (sum / Math.sqrt(a2 * b2));
    }

    @Test
    public void itIsCrispAndEven() {
        Bitmap tile = Grain.tile(2f);
        tile.getPixels(pixels, 0, N, 0, 0, N, N);
        double sum = 0, squares = 0;
        for (int p : pixels) {
            double v = (p >>> 24) / 255.0;
            sum += v;
            squares += v * v;
        }
        double mean = sum / pixels.length;
        assertEquals("as bright as without it", 0.5, mean, 0.004);
        double span = Math.sqrt(squares / pixels.length - mean * mean);
        assertTrue("there, and gentle: " + span, span > 0.06 && span < 0.16);
        assertTrue("fine: " + alike(24, 24, 1, 0), alike(24, 24, 1, 0) < 0.3f);
        assertTrue("and sharp: " + alike(24, 24, 2, 0), alike(24, 24, 2, 0) < 0.15f);
        assertEquals("round", alike(24, 24, 1, 0), alike(24, 24, 0, 1), 0.03f);
        assertTrue("no blotches", Math.abs(alike(24, 24, 6, 0)) < 0.05f);
    }
}
