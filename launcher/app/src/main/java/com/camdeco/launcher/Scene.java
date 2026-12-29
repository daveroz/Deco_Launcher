package com.camdeco.launcher;

import android.graphics.Color;

/**
 * The light, as Nova (Worldly's visual language) has it: one colour, the primary colour of what is in focus (an app's
 * own colour, or the album cover playing), and the near-white of an LED's core. One colour and white, never more: the
 * colour's shades are the same light seen differently, deeper where its glow fades into the dark, hot (overexposed) at
 * a lamp's core. Art with no real colour (grey, black or white) gets a cool white, and with nothing in focus the light
 * is Nova's own: ice ({@link #idle}).
 */
final class Scene {
    /** Anything that can say which scene is on, for views that draw in its colours. */
    interface Holder {
        Scene scene();
    }

    final int key;
    final int led;
    /**
     * The key overexposed, as a camera sees a bright light: each channel times 1.6, clipping, so the colour shifts
     * toward its lighter neighbour (orange toward yellow, teal toward cyan), with a third of white.
     */
    final int hot;
    /** The key's haze, where its glow fades into the dark: more contrast (each channel to the power 1.25), a little darker. */
    final int deep;
    /** The key, a little lighter, for text: labels in the light stay easy to read over the silk. */
    final int label;
    /** The key paled toward a warm white, for structure in the light (rules, ticks). */
    final int line;

    /** A light of colour {@code key}, its shades by Nova's rule. */
    Scene(int key) {
        this(key, deepOf(key), mix(gain(key, 1.6f), Color.WHITE, 0.33f));
    }

    /** A light whose deep and hot shades are given rather than worked out from its key (Nova's own, {@link #idle}). */
    private Scene(int key, int deep, int hot) {
        this.key = key | 0xFF000000;
        this.led = mix(key, Color.WHITE, 0.88f);
        this.hot = hot | 0xFF000000;
        this.deep = deep | 0xFF000000;
        this.label = mix(key, Color.WHITE, 0.25f);
        this.line = mix(this.key, 0xFFF4EFE6, 0.3f);
    }

    private static int deepOf(int key) {
        return Color.rgb(deepChannel(Color.red(key)), deepChannel(Color.green(key)), deepChannel(Color.blue(key)));
    }

    private static int deepChannel(int c) {
        return Math.round(0.93f * 255f * (float) Math.pow(c / 255f, 1.25f));
    }

    /**
     * Nova's accent, the driver display's one warm colour: clay where it's lit, a deeper clay where its glow fades, a
     * pale clay at its core. Until 4.0 it was ice (#8FCBFF).
     */
    static final int IDLE = 0xFFC18B68, IDLE_DEEP = 0xFF8E6248, IDLE_HOT = 0xFFE6C7B1;

    /** The light before anything has focus: Nova's clay. */
    static Scene idle() {
        return new Scene(IDLE, IDLE_DEEP, IDLE_HOT);
    }

    /** A cool white, for apps and covers with no real colour of their own. */
    static Scene neutral() {
        return new Scene(0xFFD2DEEA);
    }

    /**
     * The scene for a primary colour ({@link AppColors#NONE} for none): the colour lifted so it
     * reads as light, keeping its hue.
     */
    static Scene of(int primary) {
        if (primary == AppColors.NONE) return neutral();
        float[] hsv = new float[3];
        Color.colorToHSV(primary, hsv);
        if (hsv[1] < 0.2f || hsv[2] < 0.12f) return neutral(); // grey, black or white
        hsv[1] = Math.max(0.55f, Math.min(0.85f, hsv[1]));
        hsv[2] = Math.max(0.92f, hsv[2]);
        return new Scene(Color.HSVToColor(hsv));
    }

    boolean sameAs(Scene other) {
        return other != null && key == other.key;
    }

    /** What a cached picture drawn in this light depends on: its colour, its hot shade and the look. */
    String tag() {
        return Integer.toHexString(key) + "." + Integer.toHexString(hot) + Look.get().tag();
    }

    static int alpha(int colour, float a) {
        int value = Math.max(0, Math.min(255, Math.round(a * 255)));
        return (value << 24) | (colour & 0x00FFFFFF);
    }

    /** A colour {@code g} times as bright, each channel clipping at full, as an overexposed light does. */
    static int gain(int colour, float g) {
        return Color.rgb(Math.min(255, Math.round(Color.red(colour) * g)), Math.min(255, Math.round(Color.green(colour) * g)),
                Math.min(255, Math.round(Color.blue(colour) * g)));
    }

    static int mix(int from, int to, float f) {
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * f);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * f);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f);
        return Color.rgb(r, g, b);
    }

    /** Relative brightness, 0 (black) to 1 (white), as the eye sees it. */
    static float luminance(int colour) {
        return (0.2126f * Color.red(colour) + 0.7152f * Color.green(colour) + 0.0722f * Color.blue(colour)) / 255f;
    }
}
