package com.camdeco.launcher;

import android.graphics.Color;

/**
 * The light's colours, worked out from one colour: the app in the middle, or the cover that's playing.
 * <p>
 * The wall's never clash with it: from near black through the colour itself to the one next to it on the wheel (red to orange,
 * blue to teal, purple to pink), ever lighter. The silk's go from dark to bright and round to dark again: near black, the
 * colour itself, a pale cream line, then the colour across from it, and near black, so the edges of a fold carry the app's own
 * colour and its heart glows in the other one.
 * <p>
 * The colours are chosen in OKLCH, where the same lightness looks as light in any hue. Which hue lies across isn't exactly
 * the opposite one: it was picked by eye for five apps' colours ({@link #OUT}) and goes evenly from one to the next.
 * Something with no real colour of its own (Max, Apple TV) gets graphite and silver.
 */
final class Tones {
    private Tones() {}

    /** How many colours a ramp has, and the tone its last one stands for (the first is 0). */
    static final int SIZE = 512;
    static final float TOP = 1.2f;
    /** Below this much colour, a colour counts as grey. */
    private static final float GREY = 0.04f;
    /** Where each of the nine colours lies. */
    private static final float[] AT = {0f, 0.20f, 0.32f, 0.405f, 0.47f, 0.545f, 0.63f, 0.73f, 0.84f};
    /** How far the colours run into each other: enough that none of them leaves a ring. */
    private static final float SOFT = 0.0355f;

    /**
     * For these hues of the colour (degrees): the hue across from it, the one that turns to where it brightens, and the one
     * the colour itself turns to near the pale line. They only go up, past a full turn, so there's always a way between two.
     */
    private static final float[] HUE = {28, 84, 149, 232, 262, 285, 296, 388};
    private static final float[] OUT = {215, 262, 325, 408, 390, 425, 525, 575};
    private static final float[] OUT_LIGHT = {200, 225, 350, 428, 405, 450, 500, 560};
    private static final float[] IN_LIGHT = {62, 78, 128, 205, 250, 300, 330, 422};

    private static final int[] SILVER = {0xFF060607, 0xFF141517, 0xFF3B3E43, 0xFF85898F, 0xFFE9EBEC, 0xFFBFC4C9, 0xFF6A6E73, 0xFF3A3C40, 0xFF111214};
    private static final int[] WALL_SILVER = {0xFF060607, 0xFF141517, 0xFF3B3E43, 0xFF6A6E73, 0xFF85898F, 0xFFA4A8AD, 0xFFBFC4C9, 0xFFD6D9DB, 0xFFE9EBEC};

    /** The nine colours for this one, the wall's or the silk's. */
    static int[] stops(int colour, boolean wall) {
        double[] lab = lab(colour);
        if (Math.hypot(lab[1], lab[2]) < GREY) return (wall ? WALL_SILVER : SILVER).clone();
        float h = (float) ((Math.toDegrees(Math.atan2(lab[2], lab[1])) + 360) % 360);
        if (h < HUE[0]) h += 360;
        float out = between(OUT, h), outLight = between(OUT_LIGHT, h), inLight = between(IN_LIGHT, h);
        // A dark yellow is an olive green: its deep shades lean to amber instead.
        float own = h - 22 * Math.max(0f, 1f - Math.abs(h - 88) / 32);
        if (wall) {
            return new int[]{lch(.13, .01, own), lch(.18, .035, own), lch(.41, .13, own), lch(.56, .16, h + (inLight - h) * .45), lch(.66, .155, inLight),
                    lch(.75, .13, inLight), lch(.82, .105, inLight), lch(.88, .07, inLight), lch(.92, .045, inLight)};
        }
        return new int[]{lch(.13, .01, own), lch(.18, .035, own), lch(.41, .13, own), lch(.70, .135, inLight), lch(.88, .075, 92),
                lch(.76, .12, outLight), lch(.57, .14, out), lch(.33, .085, out), lch(.13, .02, out)};
    }

    private static float between(float[] by, float h) {
        int i = 0;
        while (i < HUE.length - 2 && h > HUE[i + 1]) i++;
        float t = Math.max(0f, Math.min(1f, (h - HUE[i]) / (HUE[i + 1] - HUE[i])));
        return by[i] + (by[i + 1] - by[i]) * t;
    }

    /** The whole ramp for this colour, red, green and blue in turn (0 to 255), {@link #SIZE} of them. */
    static float[] ramp(int colour, boolean wall) {
        int[] stops = stops(colour, wall);
        float step = TOP / (SIZE - 1);
        int reach = (int) Math.ceil(3 * SOFT / step);
        float[] weight = new float[2 * reach + 1];
        float all = 0f;
        for (int i = -reach; i <= reach; i++) all += weight[i + reach] = (float) Math.exp(-0.5 * Math.pow(i * step / SOFT, 2));
        float[] sharp = new float[(SIZE + 2 * reach) * 3], ramp = new float[SIZE * 3];
        for (int i = 0, s = 0; i < SIZE + 2 * reach; i++) {
            float v = (i - reach) * step;
            while (s < AT.length - 2 && v > AT[s + 1]) s++;
            float t = Math.max(0f, Math.min(1f, (v - AT[s]) / (AT[s + 1] - AT[s])));
            sharp[i * 3] = Color.red(stops[s]) + (Color.red(stops[s + 1]) - Color.red(stops[s])) * t;
            sharp[i * 3 + 1] = Color.green(stops[s]) + (Color.green(stops[s + 1]) - Color.green(stops[s])) * t;
            sharp[i * 3 + 2] = Color.blue(stops[s]) + (Color.blue(stops[s + 1]) - Color.blue(stops[s])) * t;
        }
        for (int i = 0; i < SIZE; i++) {
            for (int k = 0; k < weight.length; k++) {
                float w = weight[k] / all;
                for (int c = 0; c < 3; c++) ramp[i * 3 + c] += sharp[(i + k) * 3 + c] * w;
            }
        }
        return ramp;
    }

    private static double linear(int c) {
        double v = c / 255.0;
        return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
    }

    /** A colour in OKLab. */
    static double[] lab(int colour) {
        double r = linear(Color.red(colour)), g = linear(Color.green(colour)), b = linear(Color.blue(colour));
        double l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b);
        double m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b);
        double s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b);
        return new double[]{.2104542553 * l + .793617785 * m - .0040720468 * s,
                1.9779984951 * l - 2.428592205 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .808675766 * s};
    }

    /** The colour with this lightness, strength and hue (degrees); paler if a screen can't show it that strong. */
    static int lch(double lightness, double chroma, double hue) {
        double[] rgb = null;
        for (int i = 0; i < 250; i++, chroma *= .99) {
            double a = chroma * Math.cos(Math.toRadians(hue)), b = chroma * Math.sin(Math.toRadians(hue));
            double l = Math.pow(lightness + .3963377774 * a + .2158037573 * b, 3), m = Math.pow(lightness - .1055613458 * a - .0638541728 * b, 3),
                    s = Math.pow(lightness - .0894841775 * a - 1.291485548 * b, 3);
            rgb = new double[]{4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s,
                    -.0041960863 * l - .7034186147 * m + 1.707614701 * s};
            if (Math.min(rgb[0], Math.min(rgb[1], rgb[2])) >= -1e-4 && Math.max(rgb[0], Math.max(rgb[1], rgb[2])) <= 1.0001) break;
        }
        return Color.rgb(byteOf(rgb[0]), byteOf(rgb[1]), byteOf(rgb[2]));
    }

    private static int byteOf(double v) {
        v = Math.max(0, Math.min(1, v));
        return (int) Math.round(255 * (v <= .0031308 ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - .055));
    }
}
