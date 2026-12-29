package com.camdeco.launcher;

import android.graphics.Bitmap;

import java.util.Random;

/**
 * Film grain, made the way film makes it. Colour film has no specks: where light fell on a crystal of silver, a soft round cloud
 * of dye is left. The clouds lie anywhere, no two the same size, and where they happen to overlap they clump; that is the grain.
 * So thousands of them are strewn here, their sizes spread as crystals' are (log-normal), and their densities add up.
 * <p>
 * Film has three layers of dye, each with clouds of its own, but its grain is nearly all light and dark: the layers share most of theirs.
 * The picture is grey in the middle and laid over the light as an overlay ({@link LightShowView}), so it's strongest in the
 * middle tones, fades out in black and in white, and leaves the light as bright as it was.
 * All of that is as on film. Only its wide, faint blotches are taken out: they would mottle the light, and grain is there to
 * give it a surface, not to change it.
 */
final class FilmGrain {
    private FilmGrain() {}

    /** The tile's side (px), and the size of an ordinary cloud (dp, its radius) and how much sizes differ. */
    static final int SIZE = 512;
    private static final float CLOUD = 0.62f, SPREAD = 0.3f;
    /** How strong it is (the standard deviation of the grey, 0 to 1), and how much of it each layer has to itself. */
    static final float STRENGTH = 0.022f;
    private static final float OWN = 0.28f;
    /** Clouds over any one place, on average. */
    private static final float DEEP = 6f;

    /** A tile of it that goes on at every side without a seam, for a screen of this density. */
    static Bitmap tile(float density) {
        Random random = new Random(1888);
        float[] shared = layer(random, CLOUD * density);
        int[] pixels = new int[SIZE * SIZE];
        for (int shift = 0; shift <= 16; shift += 8) {
            float[] own = layer(random, CLOUD * density);
            float all = (float) Math.sqrt(1 + OWN * OWN);
            for (int i = 0; i < pixels.length; i++) {
                float v = 0.5f + STRENGTH * (shared[i] + OWN * own[i]) / all;
                pixels[i] |= Math.round(255 * Math.max(0f, Math.min(1f, v))) << shift;
            }
        }
        for (int i = 0; i < pixels.length; i++) pixels[i] |= 0xFF000000;
        return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888);
    }

    /** Takes out whatever is wider than about this many pixels each way: each place, less the average round it. */
    private static float[] fine(float[] from, int reach) {
        float[] across = new float[from.length], out = new float[from.length];
        int wide = 2 * reach + 1, last = SIZE - 1;
        for (int y = 0; y < SIZE; y++) {
            float sum = 0f;
            for (int x = -reach; x <= reach; x++) sum += from[y * SIZE + (x & last)];
            for (int x = 0; x < SIZE; x++) {
                across[y * SIZE + x] = sum / wide;
                sum += from[y * SIZE + (x + reach + 1 & last)] - from[y * SIZE + (x - reach & last)];
            }
        }
        for (int x = 0; x < SIZE; x++) {
            float sum = 0f;
            for (int y = -reach; y <= reach; y++) sum += across[(y & last) * SIZE + x];
            for (int y = 0; y < SIZE; y++) {
                out[y * SIZE + x] = from[y * SIZE + x] - sum / wide;
                sum += across[(y + reach + 1 & last) * SIZE + x] - across[(y - reach & last) * SIZE + x];
            }
        }
        return out;
    }

    /** One layer's density, evened out to 0 on average with a deviation of 1. Denser is darker. */
    private static float[] layer(Random random, float size) {
        float[] density = new float[SIZE * SIZE];
        int clouds = Math.round(DEEP * density.length / (float) (Math.PI * size * size * Math.exp(2 * SPREAD * SPREAD)));
        for (int k = 0; k < clouds; k++) {
            float x = random.nextFloat() * SIZE, y = random.nextFloat() * SIZE;
            float r = size * (float) Math.exp(SPREAD * Math.max(-2.5, Math.min(2.5, random.nextGaussian()))), reach = r + 0.7f, in = 1 / (reach * reach);
            for (int py = (int) Math.floor(y - reach), endY = (int) Math.ceil(y + reach); py < endY; py++) {
                float dy = py + 0.5f - y;
                for (int px = (int) Math.floor(x - reach), endX = (int) Math.ceil(x + reach); px < endX; px++) {
                    float dx = px + 0.5f - x, near = 1 - (dx * dx + dy * dy) * in;
                    // Full in its middle, soft at its edge.
                    if (near > 0f) density[(py & SIZE - 1) * SIZE + (px & SIZE - 1)] += near * (2 - near);
                }
            }
        }
        density = fine(density, Math.round(4 * size));
        double sum = 0, squares = 0;
        for (float v : density) {
            sum += v;
            squares += v * v;
        }
        float mean = (float) (sum / density.length), by = (float) (1 / Math.sqrt(squares / density.length - mean * mean));
        for (int i = 0; i < density.length; i++) {
            float v = (mean - density[i]) * by;
            density[i] = 1.12f * v / (float) Math.sqrt(1 + 0.12f * v * v) + 0.01f; // the rare dense clump is held back, or it's a black dot
        }
        return density;
    }
}
