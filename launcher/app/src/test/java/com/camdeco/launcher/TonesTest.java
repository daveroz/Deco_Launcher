package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The light's colours: an app's own and the one across from it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TonesTest {
    private static float hue(int colour) {
        double[] lab = Tones.lab(colour);
        return (float) ((Math.toDegrees(Math.atan2(lab[2], lab[1])) + 360) % 360);
    }

    private static double strength(int colour) {
        double[] lab = Tones.lab(colour);
        return Math.hypot(lab[1], lab[2]);
    }

    private static float apart(float a, float b) {
        float d = Math.abs(a - b) % 360;
        return Math.min(d, 360 - d);
    }

    @Test
    public void theSilkStartsInTheAppsColourAndEndsAcrossTheWheel() {
        for (int h = 0; h < 360; h += 5) {
            int app = Tones.lch(0.62, 0.12, h);
            int[] stops = Tones.stops(app);
            assertTrue("its own colour: " + h, apart(hue(stops[2]), h) < 25);
            assertTrue("another in the heart: " + h + " " + hue(stops[6]), apart(hue(stops[6]), h) > 75);
            assertTrue("soft yellow between them, light: " + h, apart(hue(stops[4]), 88) < 6 && Scene.luminance(stops[4]) > Scene.luminance(stops[3]));
            // An olive's other colour is blue, straight across from the yellow: there neither way is nearer. A violet's is a gold, there already.
            float across = apart(hue(stops[6]), 88);
            assertTrue("it turns towards the yellow on its way: " + h, across > 145 || apart(hue(stops[5]), 88) < Math.max(across, 30));
            assertTrue("the other colour is as vivid: " + h, strength(stops[6]) > 0.1f && strength(stops[2]) > 0.06f);
            assertTrue("dark at both ends", Scene.luminance(stops[0]) < 0.05f && Scene.luminance(stops[8]) < 0.05f);
        }
    }

    @Test
    public void nextColoursAreAlikeAllRoundTheWheel() {
        int[] before = Tones.stops(Tones.lch(0.62, 0.12, 359));
        for (int h = 0; h < 360; h++) {
            int[] stops = Tones.stops(Tones.lch(0.62, 0.12, h));
            for (int i = 0; i < stops.length; i++) {
                double[] a = Tones.lab(before[i]), b = Tones.lab(stops[i]);
                double by = Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
                assertTrue("at " + h + ", colour " + i + ": " + by, by < 0.04);
            }
            before = stops;
        }
    }

    @Test
    public void greyIsSilver() {
        for (int grey : new int[]{0xFF1C1D20, 0xFF808080, 0xFFFFFFFF}) {
            for (int colour : Tones.stops(grey)) assertTrue(Math.abs(Color.red(colour) - Color.blue(colour)) < 14);
        }
    }

    @Test
    public void theRampRunsSmoothly() {
        float[] ramp = Tones.ramp(0xFFE50914);
        assertEquals(3 * Tones.SIZE, ramp.length);
        for (int i = 3; i < ramp.length; i++) {
            assertTrue(ramp[i] >= 0f && ramp[i] <= 255f);
            assertEquals("no ring", ramp[i - 3], ramp[i], 6f);
        }
    }
}
