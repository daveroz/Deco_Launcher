package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

import java.util.Arrays;

/**
 * The silk behind both pages: a dark cloth over the whole screen, its folds swaying where they are. While something plays they lift where
 * the sound is, bass at the left and treble at the right.
 * <p>
 * How lit the cloth is at a place (its tone) decides which of the {@link Tones} it has: from the app's own colour over a pale line
 * to the one across from it. Over it lies a fine sprayed {@link Grain}, which holds still while the silk moves. Behind words it's darker, so they read with
 * nothing drawn behind them.
 * <p>
 * It has to be cheap: it's behind everything, on TV sticks with little to spare (a Chromecast). So each frame is worked out on
 * a coarse grid and given to the graphics chip as two pictures a few hundred pixels wide, which it spreads over the screen and mixes
 * by the grain's tile, all in one go. It moves on 30 times a second, which leaves every other frame free for what moves in
 * front of it.
 */
public class LightShowView extends View {
    /** The silk is worked out every so many dp; its picture has a pixel every so many. */
    private static final float SILK_STEP = 12f, PIXEL = 4f;
    /** How fast its time goes: each fold sways once in 15 to 27 seconds, as in the other Nova apps. */
    private static final double PACE = 1.8;
    /** The dark's own tone, between the folds. */
    private static final float DARK = 0.10f;
    /** How far to either side a tone looks for the way its colours go, which is the way its grain does. */
    private static final float NEAR = 0.03f;
    /** The most light (0 to 255) a grain gives or takes on its own, in the middle tones, where the colours stand still. */
    private static final float GRAIN = 24f;
    /** How much light is left behind the Apps page, which is covered in names. */
    private static final float BEHIND_APPS = 0.42f;
    /** The least time between two frames: every other refresh of the screen, 30 a second. */
    private static final long FRAME_MS = 25;
    private static final int BANDS = SoundWave.COLUMNS;
    /** How long the silk takes to go over to the sound, or back. */
    private static final float REACT_SECONDS = 0.6f;
    /**
     * Where it's darker, for the words on Home: across and down from the middle (dp), how far each way, and how much is taken
     * away. The app's name, the player's buttons and line, the clock.
     */
    private static final float[][] WORDS = {{0, 144, 180, 44, .52f}, {0, 204, 210, 32, .38f}, {412, -226, 84, 32, .42f}};

    /** e to the minus x and the sine, from tables. */
    private static final float[] FADE = new float[2048], SINE = new float[4096];
    private static final float TURN = (float) (2 * Math.PI);

    static {
        for (int i = 0; i < FADE.length; i++) FADE[i] = (float) Math.exp(-i / 256.0);
        for (int i = 0; i < SINE.length; i++) SINE[i] = (float) Math.sin(i * 2 * Math.PI / SINE.length);
    }

    private final float density;
    private final Paint airPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint grainPaint = new Paint();
    /** The grain's tile; null for the first moments, while it's made. */
    private volatile BitmapShader grain;
    private final Matrix airMatrix = new Matrix();
    private final Thread grainMaking;
    /**
     * The cloth twice over: as grains with the most light have it, and as those with the least do. The grain picks between the two at
     * each pixel, and halfway between them are the cloth's own colours. Two of each, in turn: the ones on screen may still be on their way to the
     * graphics chip while the next are made.
     */
    private final Bitmap[] most = new Bitmap[2], least = new Bitmap[2];
    private int turn;
    private int[] mostPixels = new int[0], leastPixels = new int[0];
    private final float[] mostTones = new float[3 * Tones.SIZE], leastTones = new float[3 * Tones.SIZE];
    private int airWidth, airHeight;
    /** How much light is left for the words at each pixel of the cloth. */
    private float[] airLeft = new float[0];
    /** The colours on show, on their way to the scene's: red, green and blue in turn. */
    private float[] tones = Tones.ramp(Scene.idle().key), tonesFrom = tones, tonesTo = tones;
    private ValueAnimator colouring;
    private Scene scene = Scene.idle();
    private boolean running;
    private long lastFrame;
    private final Runnable next = this::nextFrame;
    /** The silk's own clock (s). It runs for days, so whatever goes round is worked out from it in doubles. */
    private double clock = 25;
    /** Spreads the cloth over its picture. */
    private Spread spread;
    /** The silk: where each place is along and across the folds, and how lit it is. */
    private float[] along = new float[0], across = new float[0], cloth = new float[0], lift = new float[0];
    private int silkColumns, silkRows;
    /** The sound: where it comes from, the levels it's heading for, and the levels on show. */
    private SoundWave source;
    private final float[] target = new float[BANDS];
    private final float[] shown = new float[BANDS];
    private double soundTime;
    /** Whether it follows the sound, and how far it has gone over to it (0 on its own, 1 the sound). */
    private boolean reactive;
    private float react;
    /** How far it has lit up at start-up, 0 to 1. */
    private float lit = 1f;
    /** Whether the Apps page is in front, and how far the light has dimmed for it, 0 to 1. */
    private boolean behindApps;
    private float dimmed;

    public LightShowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        grainPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        Thread making = new Thread(() -> {
            grain = new BitmapShader(Grain.tile(density), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            postInvalidate();
        }, "grain");
        making.setPriority(Thread.MIN_PRIORITY);
        making.start();
        grainMaking = making;
    }

    /** Leaves the grain out from now on (for tests). */
    void withoutGrainForTests() {
        grain = null;
    }

    /** Waits for the grain (for tests). */
    void awaitGrainForTests() throws InterruptedException {
        grainMaking.join();
    }

    /** Fades over to this scene's colours. */
    void setScene(Scene newScene) {
        if (newScene.key == scene.key) return;
        scene = newScene;
        if (colouring != null) colouring.cancel();
        tonesFrom = tones.clone();
        tonesTo = Tones.ramp(newScene.key);
        colouring = ValueAnimator.ofFloat(0f, 1f);
        colouring.setDuration(Motion.FADE_MS);
        colouring.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            float[] now = new float[tonesTo.length];
            for (int i = 0; i < now.length; i++) now[i] = tonesFrom[i] + (tonesTo[i] - tonesFrom[i]) * t;
            tones = now;
            if (!running) invalidate(); // otherwise its next frame shows it
        });
        colouring.start();
    }

    /** The colour the silk is lit in, or on its way to (for tests). */
    int keyColour() {
        return scene.key;
    }

    /** Where the sound comes from. */
    void setSource(SoundWave from) {
        source = from;
    }

    /** Follow the sound (something is playing), or move on its own (paused, or nothing playing). */
    void setReactive(boolean on) {
        if (reactive == on) return;
        reactive = on;
        invalidate();
    }

    boolean isReactive() {
        return reactive;
    }

    /** The silk lights up. */
    void enter() {
        lit = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
        invalidate();
    }

    /** The Apps page is in front (its names lie all over the light, so it dims), or Home is. */
    void setBehindApps(boolean apps) {
        behindApps = apps;
        if (!ValueAnimator.areAnimatorsEnabled()) dimmed = apps ? 1f : 0f;
        invalidate();
    }

    /** How loud the bass is right now, 0 to 1. */
    float bass() {
        return react * part(0, BANDS / 6);
    }

    /** How loud a part of the music is, from one band up to another, 0 to 1. */
    private float part(int from, int to) {
        float sum = 0f;
        for (int b = from; b < to; b++) sum += shown[b];
        return sum / (to - from);
    }

    /** How lit a part of the music is right now (for tests). */
    float level(int band) {
        return shown[band];
    }

    /** Shows this level for a band at once (for tests), with the silk gone over to the sound. */
    void showForTests(int band, float level) {
        shown[band] = level;
        react = 1f;
    }

    /** Animates while it is on screen and the launcher is in front. */
    void setRunning(boolean run) {
        if (running == run) return;
        running = run;
        lastFrame = 0;
        if (run) invalidate();
    }

    /** Moves the silk on by this many seconds (for tests). */
    void advanceForTests(float seconds) {
        clock += seconds;
    }

    /** How lit the silk is at this share of the way across and down, 0 to about 1, after the last frame drawn (for tests). */
    float silkForTests(float x, float y) {
        int c = 3 + (int) (x * (silkColumns - 7)), r = 3 + (int) (y * (silkRows - 7));
        return cloth[r * silkColumns + c];
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        most[0] = most[1] = null;
        if (w <= 0 || h <= 0) return;
        float pixel = PIXEL * density;
        airWidth = (int) Math.ceil(w / pixel);
        airHeight = (int) Math.ceil(h / pixel);
        airMatrix.setScale(pixel, pixel);
        mostPixels = new int[airWidth * airHeight];
        leastPixels = new int[mostPixels.length];
        airLeft = new float[mostPixels.length];
        for (int y = 0; y < airHeight; y++) {
            for (int x = 0; x < airWidth; x++) {
                airLeft[y * airWidth + x] = left(((x + 0.5f) * pixel - w / 2f) / density, ((y + 0.5f) * pixel - h / 2f) / density);
            }
        }
        for (int i = 0; i < 2; i++) {
            most[i] = Bitmap.createBitmap(airWidth, airHeight, Bitmap.Config.ARGB_8888);
            least[i] = Bitmap.createBitmap(airWidth, airHeight, Bitmap.Config.ARGB_8888);
            most[i].setHasAlpha(false); // it's the page's black too, so nothing under it needs blending
            least[i].setHasAlpha(false);
        }
        float step = SILK_STEP / PIXEL;
        silkColumns = (int) Math.ceil(airWidth / step) + 6;
        silkRows = (int) Math.ceil(airHeight / step) + 6;
        spread = new Spread(silkColumns, silkRows, step, -3 * step, -3 * step);
        cloth = new float[silkColumns * silkRows];
        along = new float[cloth.length];
        across = new float[cloth.length];
        lift = new float[silkColumns];
        for (int r = 0; r < silkRows; r++) {
            for (int c = 0; c < silkColumns; c++) {
                float x = (c - 2.5f) * SILK_STEP * 0.62f, y = (r - 2.5f) * SILK_STEP * 0.62f;
                along[r * silkColumns + c] = x * 0.921f + y * 0.389f;
                across[r * silkColumns + c] = y * 0.921f - x * 0.389f;
            }
        }
    }

    /** How much of the light is left at this place (dp from the middle), for the words there to read. */
    private static float left(float x, float y) {
        float all = 0.95f;
        for (float[] w : WORDS) {
            float dx = (x - w[0]) / w[2], dy = (y - w[1]) / w[3];
            all *= 1f - w[4] * (float) Math.exp(-Math.pow(dx * dx + dy * dy, 1.3));
        }
        return all;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (most[0] == null) return;
        long now = AnimationUtils.currentAnimationTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        clock += dt;
        listen(dt);
        lit = Math.min(1f, lit + dt * 1000 / Motion.SETTLED_MS);
        float dim = dt * 1000 / Motion.FADE_MS;
        dimmed = behindApps ? Math.min(1f, dimmed + dim) : Math.max(0f, dimmed - dim);
        float bright = (1f - (1f - BEHIND_APPS) * dimmed) * lit * lit * (3 - 2 * lit);
        turn = 1 - turn;
        silk();
        lean();
        spread.paint(cloth, DARK, bright);
        most[turn].setPixels(mostPixels, 0, airWidth, 0, 0, airWidth, airHeight);
        least[turn].setPixels(leastPixels, 0, airWidth, 0, 0, airWidth, airHeight);
        BitmapShader spray = grain, bare = light(least[turn]), lit = light(most[turn]);
        if (spray != null && Build.VERSION.SDK_INT >= 33) {
            // All in one go: the brighter cloth where the grain says so, the darker one behind it.
            airPaint.setShader(new ComposeShader(new ComposeShader(lit, spray, PorterDuff.Mode.DST_IN), bare, PorterDuff.Mode.DST_OVER));
            canvas.drawPaint(airPaint);
        } else {
            airPaint.setShader(bare);
            canvas.drawPaint(airPaint);
            // The same in steps: before Android 13 a shader within another shows its pixels as blocks. Without the grain yet, half of each.
            int layer = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), spray == null ? 128 : 255);
            airPaint.setShader(lit);
            canvas.drawPaint(airPaint);
            if (spray != null) {
                grainPaint.setShader(spray);
                canvas.drawPaint(grainPaint);
            }
            canvas.restoreToCount(layer);
        }

        if (!running || !ValueAnimator.areAnimatorsEnabled()) return; // with animations off it holds still
        removeCallbacks(next); // one at a time, whoever else asked for this frame
        postOnAnimation(next);
    }

    /** A picture spread over the screen. A new one each time, as one goes on showing the picture it was made with. */
    private BitmapShader light(Bitmap picture) {
        BitmapShader light = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        light.setLocalMatrix(airMatrix);
        if (Build.VERSION.SDK_INT >= 33) light.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        return light;
    }

    /**
     * The colours of the grains with the most light and the least, at each tone. A grain moves the light along its own colours, so a speck
     * has the colour that comes next there: yellow in the green, copper in the yellow, never a grey or a black one.
     */
    private void lean() {
        int near = 3 * Math.round(NEAR * (Tones.SIZE - 1) / Tones.TOP), last = tones.length - 3;
        for (int i = 0; i < tones.length; i += 3) {
            int before = Math.max(0, i - near), after = Math.min(last, i + near);
            float light = light(i) / 255f, own = (light(after) < light(before) ? -4 : 4) * GRAIN * light * (1 - light);
            for (int c = 0; c < 3; c++) {
                float now = tones[i + c], room = Math.min(now, 255 - now);
                float by = (tones[after + c] - tones[before + c]) * Grain.REACH / (2 * NEAR) + own;
                by = Math.max(-room, Math.min(room, by)); // as far one way as the other, or the light would change
                mostTones[i + c] = now + by;
                leastTones[i + c] = now - by;
            }
        }
    }

    /** How bright this tone is, 0 to 255. */
    private float light(int i) {
        return 0.2126f * tones[i] + 0.7152f * tones[i + 1] + 0.0722f * tones[i + 2];
    }

    /** Counted in the screen's own refreshes, so the frames come evenly however long each took to draw. */
    private void nextFrame() {
        if (!running) return;
        if (AnimationUtils.currentAnimationTimeMillis() - lastFrame < FRAME_MS) postOnAnimation(next);
        else invalidate();
    }

    private static int colour(float[] tones, int i, float bright) {
        int r = (int) (tones[i] * bright + 0.5f), g = (int) (tones[i + 1] * bright + 0.5f), b = (int) (tones[i + 2] * bright + 0.5f);
        return 0xFF000000 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }

    // ---- The sound ----

    private void listen(float dt) {
        float step = dt / REACT_SECONDS;
        react = reactive ? Math.min(1f, react + step) : Math.max(0f, react - step);
        soundTime += dt;
        if (source != null && (reactive || react > 0f)) source.levels(soundTime, target);
        else Arrays.fill(target, 0f);
        // Rise quickly but eased; settle back over about a second.
        float rise = Math.min(1f, dt * 14);
        float settle = (float) Math.pow(0.06, dt);
        for (int b = 0; b < BANDS; b++) {
            float l = target[Math.max(0, b - 1)], r = target[Math.min(BANDS - 1, b + 1)];
            float goal = 0.2f * l + 0.6f * target[b] + 0.2f * r;
            shown[b] = goal > shown[b] ? shown[b] + (goal - shown[b]) * rise : goal + (shown[b] - goal) * settle;
        }
    }

    // ---- The silk ----

    /** How lit the cloth is everywhere, into {@link #cloth}: folds falling slowly, lifted where the sound is. */
    private void silk() {
        double time = 20 + clock * PACE;
        float sound = react, low = sound * Math.min(1f, 1.25f * part(0, BANDS / 4)), mid = sound * Math.min(1f, 1.25f * part(BANDS / 4, BANDS * 3 / 4)),
                high = sound * Math.min(1f, 1.25f * part(BANDS * 3 / 4, BANDS));
        for (int c = 0; c < silkColumns; c++) {
            float u = (c - 2.5f) / (silkColumns - 6), a = (u - .12f) / .2f, b = (u - .5f) / .2f, d = (u - .88f) / .18f;
            lift[c] = low * fade(a * a) + 1.1f * mid * fade(b * b) + 1.2f * high * fade(d * d);
        }
        int folds = 14, first = -6;
        float[] own = new float[folds], other = new float[folds], phaseA = new float[folds], phaseB = new float[folds], phaseC = new float[folds];
        for (int k = 0; k < folds; k++) {
            int j = first + k;
            own[k] = chance(j + 20, 3, 7);
            other[k] = chance(j + 20, 9, 2);
            phaseA[k] = turned(6.28 * other[k] + time * (.16 + .08 * own[k]));
            phaseB[k] = turned(2.6 * j - time * .13);
            phaseC[k] = turned(4 * other[k] + 1.9 * j + time * .17);
        }
        for (int r = 0, i = 0; r < silkRows; r++) {
            for (int c = 0; c < silkColumns; c++, i++) {
                float x = along[i], y = across[i] - 24 * lift[c], best = 0f;
                int near = (int) Math.floor(y / 118) - first;
                for (int k = Math.max(0, near - 1), end = Math.min(folds - 1, near + 2); k <= end; k++) {
                    float o = own[k], g = other[k], a = x * (.0085f + .003f * o) + phaseA[k], b = x * .0047f + phaseB[k];
                    float lean = 20 * (.0085f * sin(a + TURN / 4) + .0037f * sin(b + TURN / 4));
                    float d = (y - (k + first + .35f * (o - .5f)) * 118 - 20 * (sin(a) + .8f * sin(b))) / (float) Math.sqrt(1 + lean * lean);
                    float edge = d > 0 ? d / (30 * (.8f + .5f * o)) : -d / (62 * (.8f + .5f * g));
                    if (edge > 3.2f) continue;
                    float lit = (.5f + .16f * g) * (.42f + .58f * (.5f + .5f * sin(x * .0105f + phaseC[k])));
                    float v = lit * fade(d > 0 ? edge * (float) Math.sqrt(edge) * (0.9f + 0.1f * edge) : edge * (0.55f + 0.45f * edge));
                    if (v > best) best = v;
                }
                cloth[i] = 0.92f * best * (1 + .26f * lift[c]);
            }
        }
    }

    /** A number from 0 to 1 for these, always the same. */
    private static float chance(double a, double b, double c) {
        a = part(a * .1031);
        b = part(b * .1031);
        c = part(c * .1031);
        double add = a * (c + 31.32) + b * (b + 31.32) + c * (a + 31.32);
        a += add;
        b += add;
        c += add;
        return (float) part((a + b) * c);
    }

    private static double part(double v) {
        return v - Math.floor(v);
    }

    private static float turned(double angle) {
        return (float) (angle % (2 * Math.PI));
    }

    // ---- Sums ----

    /** e to the minus x. */
    private static float fade(float x) {
        int i = (int) (x * 256);
        return i >= FADE.length ? 0f : FADE[i];
    }

    private static float sin(float a) {
        return SINE[(int) Math.floor(a * (SINE.length / TURN)) & SINE.length - 1];
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    /** Spreads a coarse grid over the picture's pixels, as one even, soft surface (a cubic B-spline), and colours them. */
    private final class Spread {
        final int width, height;
        private final int[] fromX, fromY;
        private final float[] byX, byY, row;

        /** A grid of so many cells, each {@code cell} pixels wide, the first starting at (x, y). */
        Spread(int width, int height, float cell, float x, float y) {
            this.width = width;
            this.height = height;
            fromX = new int[airWidth];
            byX = new float[airWidth * 4];
            fromY = new int[airHeight];
            byY = new float[airHeight * 4];
            row = new float[width];
            weigh(fromX, byX, width, cell, x);
            weigh(fromY, byY, height, cell, y);
        }

        private void weigh(int[] from, float[] by, int cells, float cell, float start) {
            for (int i = 0; i < from.length; i++) {
                float at = (i + 0.5f - start) / cell - 0.5f;
                int first = (int) Math.floor(at);
                float t = at - first, u = 1 - t;
                from[i] = Math.max(0, Math.min(cells - 4, first - 1));
                by[4 * i] = u * u * u / 6;
                by[4 * i + 1] = (3 * t * t * t - 6 * t * t + 4) / 6;
                by[4 * i + 2] = (3 * u * u * u - 6 * u * u + 4) / 6;
                by[4 * i + 3] = t * t * t / 6;
            }
        }

        /** Into {@link #mostPixels} and {@link #leastPixels}: {@code grid}'s tones over {@code base}, with this much of their light. */
        void paint(float[] grid, float base, float bright) {
            for (int y = 0, i = 0; y < airHeight; y++) {
                int at = fromY[y] * width;
                float a = byY[4 * y], b = byY[4 * y + 1], c = byY[4 * y + 2], d = byY[4 * y + 3];
                for (int x = 0; x < width; x++, at++) row[x] = a * grid[at] + b * grid[at + width] + c * grid[at + 2 * width] + d * grid[at + 3 * width];
                for (int x = 0; x < airWidth; x++, i++) {
                    int f = fromX[x], w = 4 * x;
                    float tone = base + byX[w] * row[f] + byX[w + 1] * row[f + 1] + byX[w + 2] * row[f + 2] + byX[w + 3] * row[f + 3];
                    int at3 = 3 * Math.max(0, Math.min(Tones.SIZE - 1, (int) (tone * ((Tones.SIZE - 1) / Tones.TOP) + 0.5f)));
                    float left = airLeft[i] * bright;
                    mostPixels[i] = colour(mostTones, at3, left);
                    leastPixels[i] = colour(leastTones, at3, left);
                }
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (colouring != null) colouring.cancel();
        removeCallbacks(next);
        super.onDetachedFromWindow();
    }
}
