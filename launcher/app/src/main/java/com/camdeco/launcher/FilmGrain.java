package com.camdeco.launcher;

import android.graphics.Bitmap;

import java.util.Random;

/**
 * Film grain, made the way film makes it. Where light fell on a crystal of silver, a tiny round cloud of dye is left.
 * The clouds lie anywhere, no two the same size, and where they happen to overlap it's denser; that is the grain. Their
 * edges are sharp, so it's crisp, and they're about a pixel and a half wide: any smaller and they'd be gone from a sofa.
 * So thousands of them are strewn here, their sizes spread as crystals' are (log-normal), and their densities add up.
 * <p>
 * On film the grain isn't something dark laid over the picture: it is the picture, each grain a little more or a little less of the light
 * that fell there, and as often one as the other. So this only says how much more or less, and {@link LightShowView} turns that into the
 * light's own colours. Only its wide, faint blotches are taken out, as they would mottle the light.
 */
final class FilmGrain {
    private FilmGrain() {}

    /** The tile's side (px), and the size of an ordinary cloud (dp, its radius) and how much sizes differ. */
    static final int SIZE = 512;
    private static final float CLOUD = 0.34f, SPREAD = 0.3f;
    /** How far it goes from the middle on average (the standard deviation, of 1 from least to most light). */
    static final float SPAN = 0.24f;
    /** Clouds over any one place, on average. */
    private static final float DEEP = 3f;

    /** The tile made last, and the density it's for: it's always the same grain, so every screen that opens can have this one. */
    private static Bitmap made;
    private static float madeFor;

    /** A tile of it that goes on at every side without a seam, for a screen of this density: its alpha is how much light, half on average. */
    static synchronized Bitmap tile(float density) {
        if (made == null || madeFor != density) {
            made = make(density);
            madeFor = density;
        }
        return made;
    }

    private static Bitmap make(float density) {
        float[] grain = layer(new Random(1888), CLOUD * density);
        int[] pixels = new int[SIZE * SIZE];
        for (int i = 0; i < pixels.length; i++) pixels[i] = Math.round(255 * Math.max(0f, Math.min(1f, 0.5f + SPAN * grain[i]))) << 24 | 0xFFFFFF;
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

    /** One layer's density, evened out. A cloud gives light or takes it, as likely one as the other. */
    private static float[] layer(Random random, float size) {
        float[] density = new float[SIZE * SIZE];
        int clouds = Math.round(DEEP * density.length / (float) (Math.PI * size * size * Math.exp(2 * SPREAD * SPREAD)));
        for (int k = 0; k < clouds; k++) {
            float x = random.nextFloat() * SIZE, y = random.nextFloat() * SIZE;
            float r = size * (float) Math.exp(SPREAD * Math.max(-2.5, Math.min(2.5, random.nextGaussian()))), reach = r + 0.5f;
            float light = random.nextBoolean() ? 1f : -1f;
            for (int py = (int) Math.floor(y - reach), endY = (int) Math.ceil(y + reach); py < endY; py++) {
                float dy = py + 0.5f - y;
                for (int px = (int) Math.floor(x - reach), endX = (int) Math.ceil(x + reach); px < endX; px++) {
                    float dx = px + 0.5f - x, covered = Math.min(1f, reach - (float) Math.sqrt(dx * dx + dy * dy)); // of this pixel
                    if (covered > 0f) density[(py & SIZE - 1) * SIZE + (px & SIZE - 1)] += light * covered;
                }
            }
        }
        density = fine(density, Math.max(3, Math.round(5 * size)));
        even(density);
        for (int i = 0; i < density.length; i++) density[i] /= (float) Math.sqrt(1 + 0.15f * density[i] * density[i]); // the rare clump is held back
        even(density);
        return density;
    }

    /** To 0 on average, with a deviation of 1. */
    private static void even(float[] values) {
        double sum = 0, squares = 0;
        for (float v : values) {
            sum += v;
            squares += v * v;
        }
        double mean = sum / values.length, by = 1 / Math.sqrt(squares / values.length - mean * mean);
        for (int i = 0; i < values.length; i++) values[i] = (float) ((values[i] - mean) * by);
    }
}
