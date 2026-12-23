package com.camdeco.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

/**
 * The light show, behind everything on Home: a wall of square lamps over the whole screen, in strips three wide, dimmed
 * so the carousel in front stays the brightest thing. It takes no room of its own.
 * <p>
 * While something plays it follows the sound: each column of lamps is a part of the music, bass on the left and treble on
 * the right, opening up and down from the middle of the screen, behind the row of cards. When it's paused, or nothing
 * plays, an airstream crosses it ({@link Airstream}). The two blend into each other. A press left or right sends a wave of
 * light across the same way ({@link #sweep}), and at start-up the wall lights from the middle out ({@link #enter}).
 * <p>
 * It's in one light, the focused app's colour or the album cover's ({@link Scene}), fading over to the next. Round the
 * middle card there's a soft glow of it, and behind the words under the card the lamps are darkened so they read. The
 * lamps are drawn in a few shades, all of one shade in one go, so it's light work for a TV.
 */
public class LightShowView extends View {
    /** Strips are this many lamps wide, with a dark column between them. */
    private static final int STRIP = 3;
    /** From one lamp to the next, and a lamp's size (dp). */
    private static final float PITCH = 24f, LAMP = 18f;
    /** How bright a dark lamp and a fully lit one are, as shares of the light's colour. */
    private static final float EMBER = 0.05f, FULL = 0.5f;
    /** The airstream is calmer than the music. */
    private static final float AIR = 0.75f;
    private static final int SHADES = 12;
    private static final long FRAME_MS = 33;
    private static final int BANDS = SoundWave.COLUMNS;
    /** How long the wall takes to go from the airstream to the sound, or back. */
    private static final float REACT_SECONDS = 0.6f;
    /** The wave a press sends across: its speed (columns a second), its half-width, and how many lamps it adds. */
    private static final float WAVE_SPEED = 55f, WAVE_WIDTH = 4f, WAVE_LAMPS = 3f;
    /** The glow round the middle card: how far it reaches (dp), how strong it is, and its picture's pixels a dp. */
    private static final float GLOW_REACH = 56f, GLOW = 0.36f, GLOW_SCALE = 0.25f;
    private static final float CARD_W = 450f, CARD_H = 240f;

    private final float density;
    private final Paint lamp = new Paint();
    private final Paint glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shadePaint = new Paint(Paint.DITHER_FLAG);
    private final RectF glowBounds = new RectF(), shadeBounds = new RectF();
    private final Bitmap glow = glowSprite();
    private final ArgbEvaluator blend = new ArgbEvaluator();
    private float[] values = new float[0];
    /** Lamps' middles by shade: x, y, x, y... */
    private float[][] points = new float[SHADES + 1][0];
    private final int[] pointCount = new int[SHADES + 1];
    private int[] columnBand = new int[0];
    private int columns, rows;
    private float left, top, pitch, cell;
    private Scene scene = Scene.idle();
    /** The colour on show, on its way to the scene's. */
    private int colour = scene.key;
    private ValueAnimator colouring;
    private boolean running;
    private long lastFrame;
    private Airstream air;
    /** The sound: where it comes from, the levels it's heading for, and the levels on show. */
    private SoundWave source;
    private final float[] target = new float[BANDS];
    private final float[] shown = new float[BANDS];
    private double soundTime;
    /** Whether the wall follows the sound, and how far it has gone over to it (0 the airstream, 1 the sound). */
    private boolean reactive;
    private float react;
    /** Where the wave is, in columns from the side it came from; past the wall, it's over. */
    private float wave = Float.MAX_VALUE;
    private int waveDirection = 1;
    /** How far the wall has lit from the middle out at start-up, 0 to 1. */
    private float lit = 1f;
    /** Whether the middle card has the remote's focus, and how strongly its glow shows. */
    private boolean cardFocused = true;
    private float cardGlow = 1f;
    /** Seconds since the row last moved: the glow goes as a card leaves the middle and comes as the next arrives. */
    private float sinceMove = 1f;
    private static final float ARRIVES = 0.22f;

    public LightShowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        lamp.setStrokeCap(Paint.Cap.SQUARE); // a point is a square lamp
    }

    /** Fades over to this scene's light. */
    void setScene(Scene newScene) {
        if (newScene.key == scene.key) return;
        scene = newScene;
        if (colouring != null) colouring.cancel();
        int from = colour;
        colouring = ValueAnimator.ofFloat(0f, 1f);
        colouring.setDuration(Motion.FADE_MS);
        colouring.addUpdateListener(a -> {
            colour = (int) blend.evaluate((float) a.getAnimatedValue(), from, newScene.key);
            invalidate();
        });
        colouring.start();
    }

    /** The colour the show is lit in, or on its way to (for tests). */
    int keyColour() {
        return scene.key;
    }

    /** Where the sound comes from. */
    void setSource(SoundWave from) {
        source = from;
    }

    /** Follow the sound (something is playing), or show the airstream (paused, or nothing playing). */
    void setReactive(boolean on) {
        if (reactive == on) return;
        reactive = on;
        invalidate();
    }

    boolean isReactive() {
        return reactive;
    }

    /** A wave of light crosses the wall, to the right (1) or to the left (-1). */
    void sweep(int direction) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        waveDirection = direction;
        sinceMove = 0f;
        wave = -WAVE_WIDTH;
        invalidate();
    }

    /** The wall lights from the middle out. */
    void enter() {
        lit = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
        invalidate();
    }

    /** The middle card glows while the remote is on it, and less while it's elsewhere. */
    void setCardFocused(boolean focused) {
        cardFocused = focused;
        invalidate();
    }

    /** How loud the bass is on the wall right now, 0 to 1. */
    float bass() {
        float sum = 0f;
        for (int b = 0; b < 8; b++) sum += shown[b];
        return react * sum / 8;
    }

    /** How lit a part of the music is right now (for tests). */
    float level(int band) {
        return shown[band];
    }

    /** Shows this level for a band at once (for tests), with the wall gone over to the sound. */
    void showForTests(int band, float level) {
        shown[band] = level;
        react = 1f;
    }

    /** Which part of the music a column shows while following the sound, or -1 (for tests). */
    int bandOfColumn(int column) {
        return columnBand[column];
    }

    /** Animates while the show is on screen and the launcher is in front. */
    void setRunning(boolean run) {
        if (running == run) return;
        running = run;
        lastFrame = 0;
        if (run) invalidate();
    }

    /** Moves the show on by this many seconds (for tests). */
    void advanceForTests(float seconds) {
        for (float t = 0f; t < seconds && air != null; t += 1 / 12f) air.step(1 / 12f);
    }

    /** How lit a lamp is right now, 0 to 1, after the last frame drawn (for tests). */
    float lampForTests(int column, int row) {
        return values[row * columns + column];
    }

    int columnsForTests() {
        return columns;
    }

    int rowsForTests() {
        return rows;
    }

    /** Whether a column is a dark gap between strips: the last of every four. */
    static boolean gap(int column) {
        return column % (STRIP + 1) == STRIP;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        pitch = PITCH * density;
        cell = LAMP * density;
        // Whole strips, centred; the wall starts and ends on lamps.
        int strips = Math.max(0, (int) ((w / pitch + 1) / (STRIP + 1)));
        columns = strips == 0 ? 0 : strips * (STRIP + 1) - 1;
        rows = (int) (h / pitch) / 2 * 2; // even, so it opens from the middle
        left = (w - columns * pitch) / 2;
        top = (h - rows * pitch) / 2;
        values = new float[rows * columns];
        points = new float[SHADES + 1][values.length * 2];
        lamp.setStrokeWidth(cell);
        air = new Airstream(columns, rows);
        for (int i = 0; i < 60; i++) air.step(1 / 12f); // the wall starts already in motion
        // The music shared out between the columns, bass first.
        int lamps = strips * STRIP, index = 0;
        columnBand = new int[columns];
        for (int c = 0; c < columns; c++) {
            columnBand[c] = gap(c) ? -1 : Math.round(index++ * (BANDS - 1) / (float) Math.max(1, lamps - 1));
        }
        float cardLeft = (w - CARD_W * density) / 2, cardTop = (h - CARD_H * density) / 2, reach = GLOW_REACH * density;
        glowBounds.set(cardLeft - reach, cardTop - reach, w - cardLeft + reach, h - cardTop + reach);
        // The words under the card stand in the dark.
        float x = w / 2f, y = h / 2f + 182 * density, rx = 380 * density, ry = 95 * density;
        RadialGradient dark = new RadialGradient(0, 0, 1, new int[]{0xDB000000, 0xB3000000, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        Matrix place = new Matrix();
        place.setScale(rx, ry);
        place.postTranslate(x, y);
        dark.setLocalMatrix(place);
        shadePaint.setShader(dark);
        shadeBounds.set(x - rx, y - ry, x + rx, y + ry);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (columns == 0) return;
        long now = AnimationUtils.currentAnimationTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (react < 1f) air.step(dt);
        listen(dt);
        lit = Math.min(1f, lit + dt * 1000 / Motion.SETTLED_MS);
        if (wave < columns + WAVE_WIDTH) wave += WAVE_SPEED * dt;
        sinceMove += dt;
        boolean between = sinceMove < ARRIVES;
        cardGlow += ((between ? 0f : cardFocused ? 1f : 0.5f) - cardGlow) * Math.min(1f, dt * (between ? 30 : 8));
        light();

        java.util.Arrays.fill(pointCount, 0);
        float open = 1f - (1f - lit) * (1f - lit), middle = (columns - 1) / 2f;
        for (int c = 0; c < columns; c++) {
            if (gap(c) || Math.abs(c - middle) > open * (middle + 1)) continue;
            float x = left + (c + 0.5f) * pitch;
            for (int r = 0; r < rows; r++) {
                int shade = Math.round(values[r * columns + c] * SHADES);
                int at = pointCount[shade];
                points[shade][at] = x;
                points[shade][at + 1] = top + (r + 0.5f) * pitch;
                pointCount[shade] = at + 2;
            }
        }
        for (int s = 0; s <= SHADES; s++) {
            if (pointCount[s] == 0) continue;
            lamp.setColor(Scene.mix(Color.BLACK, colour, EMBER + (FULL - EMBER) * s / SHADES));
            canvas.drawPoints(points[s], 0, pointCount[s], lamp);
        }
        canvas.drawRect(shadeBounds, shadePaint);
        glowPaint.setColor(Scene.alpha(colour, GLOW * cardGlow * open));
        canvas.drawBitmap(glow, null, glowBounds, glowPaint);

        if (!running || !ValueAnimator.areAnimatorsEnabled()) return; // with animations off it holds still
        boolean busy = reactive || react > 0f || lit < 1f || wave < columns + WAVE_WIDTH;
        if (busy) postInvalidateOnAnimation();
        else postInvalidateDelayed(FRAME_MS);
    }

    /** Moves the sound's levels on, and the blend between the airstream and the sound. */
    private void listen(float dt) {
        float step = dt / REACT_SECONDS;
        react = reactive ? Math.min(1f, react + step) : Math.max(0f, react - step);
        soundTime += dt;
        if (source != null && (reactive || react > 0f)) source.levels(soundTime, target);
        else java.util.Arrays.fill(target, 0f);
        // Rise quickly but eased; settle back over about a second.
        float rise = Math.min(1f, dt * 18);
        float settle = (float) Math.pow(0.06, dt);
        for (int b = 0; b < BANDS; b++) {
            float l = target[Math.max(0, b - 1)], r = target[Math.min(BANDS - 1, b + 1)];
            float goal = 0.2f * l + 0.6f * target[b] + 0.2f * r;
            shown[b] = goal > shown[b] ? shown[b] + (goal - shown[b]) * rise : goal + (shown[b] - goal) * settle;
        }
    }

    /** Every lamp's strength for now: the airstream, blended over to the sound, and the wave a press sent across. */
    private void light() {
        float sound = react * react * (3 - 2 * react), half = rows / 2f;
        for (int c = 0; c < columns; c++) {
            if (gap(c)) continue;
            float behind = Math.abs((waveDirection > 0 ? c : columns - 1 - c) - wave);
            float push = Math.max(0f, 1f - behind / WAVE_WIDTH);
            float level = shown[columnBand[c]] * half + push * WAVE_LAMPS;
            for (int r = 0; r < rows; r++) {
                float far = Math.abs(r + 0.5f - half) + 0.5f; // 1 for the two middle rows
                // brightest at the middle, softer toward the column's ends
                float music = far > level + 1f ? 0f : Math.min(1f, (level + 1f - far) / (half * 0.5f));
                float calm = Math.min(1f, air.at(r, c) * AIR + push * 0.5f);
                values[r * columns + c] = calm + (music - calm) * sound;
            }
        }
    }

    /** The glow round the middle card: strongest at its edge, fading out into the dark and in behind the card. */
    private static Bitmap glowSprite() {
        int w = Math.round((CARD_W + 2 * GLOW_REACH) * GLOW_SCALE), h = Math.round((CARD_H + 2 * GLOW_REACH) * GLOW_SCALE);
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float dx = Math.abs((x + 0.5f) / GLOW_SCALE - GLOW_REACH - CARD_W / 2) - CARD_W / 2;
                float dy = Math.abs((y + 0.5f) / GLOW_SCALE - GLOW_REACH - CARD_H / 2) - CARD_H / 2;
                float d = dx > 0 && dy > 0 ? (float) Math.hypot(dx, dy) : Math.max(dx, dy);
                float a = Math.max(0f, 1f - (d > 0 ? d / GLOW_REACH : -d / 24f));
                pixels[y * w + x] = Math.round(255 * a * a) << 24;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
        return bitmap;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (colouring != null) colouring.cancel();
        super.onDetachedFromWindow();
    }
}
