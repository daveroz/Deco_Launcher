package com.camdeco.launcher;

import android.graphics.Bitmap;

/**
 * The silk's grain, sprayed: fine flecks that give the light a little more or less, and a few specks of the next colour. It says how
 * much more or less, about none on average, and {@link LightShowView} turns that into the light's own colours. It holds still while the
 * silk moves under it.
 * <p>
 * It is the grain of Paper Shaders 0.0.84's Grain Gradient (https://github.com/paper-design/shaders), Copyright 2026 Paper, Apache
 * License 2.0 (assets/paper/LICENSE). Changed here: written in Java and worked out once, into a tile; its random numbers are sums,
 * not a picture; and its widest changes, too wide to be seen, are left out.
 */
final class Grain {
    private Grain() {}

    /** The tile's side (px): large, as it holds still and mustn't be seen to repeat. Its grain is too fine for its edges to show. */
    static final int SIZE = 1024;
    /** How fine it is: more is finer. */
    private static final float FINE = 1.25f;
    /** The furthest a grain moves the light along its colours, one way or the other: the tile's darkest and lightest. */
    static final float REACH = 0.08f;
    /** How far the flecks and the specks move it, and what they come to on average. */
    private static final float FLECKS = 0.06f, SPECKS = 0.2f;

    /** The tile made last, and the density it's for: it's always the same grain, so every screen that opens can have this one. */
    private static Bitmap made;
    private static float madeFor;

    /** A tile of it for a screen of this density: its alpha is how much light, half on average. */
    static synchronized Bitmap tile(float density) {
        if (made == null || madeFor != density) {
            made = make(density);
            madeFor = density;
        }
        return made;
    }

    private static Bitmap make(float density) {
        float[] by = new float[SIZE * SIZE];
        double sum = 0;
        for (int y = 0, i = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++, i++) {
                float gx = (x + 0.5f) / density * FINE, gy = (y + 0.5f) / density * FINE;
                float base = simplex(gx * 0.5f, gy * 0.5f);
                float specks = 0.75f * base - 0.2f;
                if (specks > 0) specks -= cloudy(0.4f * (gx * COS_2 - gy * SIN_2), 0.4f * (gx * SIN_2 + gy * COS_2));
                by[i] = FLECKS * base * simplex(gx * 0.2f, gy * 0.2f) + SPECKS * Math.max(0f, specks);
                sum += by[i];
            }
        }
        float mean = (float) (sum / by.length);
        int[] pixels = new int[by.length];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = Math.round(255 * Math.max(0f, Math.min(1f, 0.5f + (by[i] - mean) / (2 * REACH)))) << 24 | 0xFFFFFF;
        }
        return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888);
    }

    private static final float COS_2 = (float) Math.cos(2), SIN_2 = (float) Math.sin(2), COS_03 = (float) Math.cos(0.3), SIN_03 = (float) Math.sin(0.3);

    /** Three layers of soft noise, each finer and fainter, from 0 to about 0.4. */
    private static float cloudy(float x, float y) {
        float all = 0f, much = 0.2f;
        for (int i = 0; i < 3; i++) {
            float turned = x * COS_03 + y * SIN_03;
            y = y * COS_03 - x * SIN_03;
            x = turned;
            all += much * soft(x, y);
            x *= 1.99f;
            y *= 1.99f;
            much *= 0.6f;
        }
        return all;
    }

    private static float soft(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float top = chance(ix, iy) * (1 - fx) + chance(ix + 1, iy) * fx, bottom = chance(ix, iy + 1) * (1 - fx) + chance(ix + 1, iy + 1) * fx;
        return top * (1 - fy) + bottom * fy;
    }

    /** A number from 0 to 1 for these, always the same. */
    private static float chance(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    /** Simplex noise, from -1 to 1. */
    private static float simplex(float x, float y) {
        float skew = (x + y) * 0.36602540f;
        int ix = (int) Math.floor(x + skew), iy = (int) Math.floor(y + skew);
        float back = (ix + iy) * 0.21132487f, x0 = x - ix + back, y0 = y - iy + back;
        int sx = x0 > y0 ? 1 : 0, sy = 1 - sx;
        return 130 * (corner(ix, iy, x0, y0) + corner(ix + sx, iy + sy, x0 - sx + 0.21132487f, y0 - sy + 0.21132487f)
                + corner(ix + 1, iy + 1, x0 - 0.57735027f, y0 - 0.57735027f));
    }

    private static float corner(int ix, int iy, float x, float y) {
        float m = 0.5f - x * x - y * y;
        if (m <= 0) return 0f;
        float p = permute(permute(Math.floorMod(iy, 289)) + Math.floorMod(ix, 289)) * 0.024390244f;
        float a = 2 * (p - (float) Math.floor(p)) - 1, h = Math.abs(a) - 0.5f;
        a -= (float) Math.floor(a + 0.5f);
        m *= m;
        return m * m * (1.7928429f - 0.85373473f * (a * a + h * h)) * (a * x + h * y);
    }

    private static int permute(int x) {
        return (x * 34 + 1) * x % 289;
    }
}
