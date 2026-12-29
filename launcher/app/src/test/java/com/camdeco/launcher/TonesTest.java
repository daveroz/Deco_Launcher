package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The light's colours: an app's own and its neighbour's on the wall, its own and the one across from it on the silk. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TonesTest {
    private static float hue(int colour) {
        double[] lab = Tones.lab(colour);
        return (float) ((Math.toDegrees(Math.atan2(lab[2], lab[1])) + 360) % 360);
    }

    private static float apart(float a, float b) {
        float d = Math.abs(a - b) % 360;
        return Math.min(d, 360 - d);
    }

    @Test
    public void theSilkStartsInTheAppsColourAndEndsAcrossTheWheel() {
        for (int h = 0; h < 360; h += 5) {
            int app = Tones.lch(0.62, 0.12, h);
            int[] stops = Tones.stops(app, false);
            assertTrue("its own colour: " + h, apart(hue(stops[2]), h) < 25);
            assertTrue("another in the heart: " + h + " " + hue(stops[6]), apart(hue(stops[6]), h) > 75);
            assertTrue("the pale line is the lightest", Scene.luminance(stops[4]) > Scene.luminance(stops[3]) && Scene.luminance(stops[4]) > Scene.luminance(stops[5]));
            assertTrue("dark at both ends", Scene.luminance(stops[0]) < 0.05f && Scene.luminance(stops[8]) < 0.05f);
        }
    }

    @Test
    public void theWallNeverHasAColourAgainstTheApps() {
        for (int h = 0; h < 360; h += 5) {
            int[] stops = Tones.stops(Tones.lch(0.62, 0.12, h), true);
            for (int i = 2; i < stops.length; i++) {
                assertTrue("near the app's: " + h + " " + hue(stops[i]), apart(hue(stops[i]), h) < 45);
                assertTrue("ever lighter", Scene.luminance(stops[i]) > Scene.luminance(stops[i - 1]));
            }
        }
    }

    @Test
    public void nextColoursAreAlikeAllRoundTheWheel() {
        for (boolean wall : new boolean[]{true, false}) {
            int[] before = Tones.stops(Tones.lch(0.62, 0.12, 359), wall);
            for (int h = 0; h < 360; h++) {
                int[] stops = Tones.stops(Tones.lch(0.62, 0.12, h), wall);
                for (int i = 0; i < stops.length; i++) {
                    double[] a = Tones.lab(before[i]), b = Tones.lab(stops[i]);
                    double by = Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
                    assertTrue("at " + h + ", colour " + i + ": " + by, by < 0.04);
                }
                before = stops;
            }
        }
    }

    @Test
    public void greyIsSilver() {
        for (int grey : new int[]{0xFF1C1D20, 0xFF808080, 0xFFFFFFFF}) {
            for (boolean wall : new boolean[]{true, false}) {
                for (int colour : Tones.stops(grey, wall)) assertTrue(Math.abs(Color.red(colour) - Color.blue(colour)) < 14);
            }
        }
    }

    @Test
    public void theRampRunsSmoothly() {
        float[] ramp = Tones.ramp(0xFFE50914, false);
        assertEquals(3 * Tones.SIZE, ramp.length);
        for (int i = 3; i < ramp.length; i++) {
            assertTrue(ramp[i] >= 0f && ramp[i] <= 255f);
            assertEquals("no ring", ramp[i - 3], ramp[i], 6f);
        }
    }
}
