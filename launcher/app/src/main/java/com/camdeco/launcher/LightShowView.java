package com.camdeco.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

/**
 * The light show, behind everything on Home and on the Apps page: Worldly's Sound wall over the whole screen, square
 * lamps in strips three wide, like the LED panels on a stage. It takes no room of its own.
 * <p>
 * While something plays it follows the sound: each column of lamps is a part of the music, bass on the left and treble on
 * the right, opening up and down from the middle of the screen, its end lamps fading in and out. When it's paused, or
 * nothing plays, an airstream crosses it ({@link Airstream}). The two blend into each other. A press left or right sends
 * a wave of light across the same way ({@link #sweep}), and at start-up the wall lights from the middle out
 * ({@link #enter}).
 * <p>
 * The light is Worldly's, by Nova's one rule ({@link Scene}): hot cores, deep blooms. Each lit lamp has a core from the
 * light's deep shade (dim) to its hot one (bright), white-hot only at full strength, with a soft edge; its light blooms
 * into the gaps between lamps and glows wider round it, with a red-orange halation; it scatters in the air over each lit
 * strip (haze) and in a fog lit by the whole wall, and lit strips throw soft beams up and down past their ends. How
 * strong each is comes from {@link Look}. Dark lamps keep a faint ember that catches the light of the lamps next to them.
 * Behind words the lamps themselves are dimmer, so the words read with nothing drawn behind them.
 * <p>
 * It has to be cheap: it's behind everything, on TV sticks with little to spare (a Chromecast). So the whole wall is two
 * pictures to the graphics chip, whatever is lit: all the light it gives off, worked out on a small grid of its own
 * ({@link #glow}) and spread over the screen, and the lamps, one pixel of colour each, through a mask of their shapes
 * ({@link #lamps}). (Until 5.2 every lamp was two shapes, some 1,300 a frame.) It moves on 30 times a second, which
 * leaves every other frame free for what moves in front of it.
 */
public class LightShowView extends View {
    /** Strips are this many lamps wide, with a dark column between them. */
    private static final int STRIP = 3;
    /** From one lamp to the next (dp), and a lamp's size as a share of that. */
    private static final float PITCH = 24f, LAMP = 0.7f;
    /** The light the wall gives off is worked out with this many pixels from one lamp to the next. */
    private static final int GRID = 5;
    /** Lamps fainter than this give off no light of their own. */
    private static final float GLOWS = 0.08f;
    /** Film's glow round bright points. */
    private static final int HALATION = 0xFFC18B68;
    /** Following the sound: the last lamp of each column, and the one before it, are a little softer. */
    private static final float[] TIP = {0.6f, 0.85f};
    /** How strong the lamps are behind Home's words and the clock, and all over behind the Apps page, which is covered in them. */
    private static final float BEHIND_WORDS = 0.2f, BEHIND_APPS = 0.32f;
    /** The least time between two frames: every other refresh of the screen, 30 a second. */
    private static final long FRAME_MS = 25;
    private static final int BANDS = SoundWave.COLUMNS;
    /** How long the wall takes to go from the airstream to the sound, or back. */
    private static final float REACT_SECONDS = 0.6f;
    /** The wave a press sends across: its speed (columns a second), its half-width, and how many lamps it adds. */
    private static final float WAVE_SPEED = 55f, WAVE_WIDTH = 4f, WAVE_LAMPS = 3f;
    private final float density;
    private final Paint lampPaint = new Paint();
    private final Paint glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    /** Every lamp's shape. Drawn once, for the first frame at this size. */
    private Bitmap mask;
    /**
     * The lamps' colours, a pixel each, and the light, {@link #GRID} pixels a lamp. Two of each, in turn: the one on
     * screen may still be on its way to the graphics chip while the next is made.
     */
    private final Bitmap[] lampColours = new Bitmap[2], glows = new Bitmap[2];
    private int turn;
    private int[] lampPixels = new int[0], glowPixels = new int[0];
    /** The light, by its colour: the deep shade's, the key's (the beams), the bloom's and the halation's. */
    private float[] deepLight = new float[0], keyLight = new float[0], bloomLight = new float[0], halationLight = new float[0];
    /** How much of the light stays at each pixel (it's thinned behind Home's words), and the fog's strength in each row. */
    private float[] thin = new float[0], fog = new float[0];
    private int glowWidth, glowHeight, padX, padY;
    private final RectF glowPlace = new RectF();
    private final Matrix lampPlace = new Matrix();
    /** One light of each kind, on the glow's grid. */
    private Spot wide, tight, warm, haze, beamDown, beamUp;
    /** A lit lamp's colour for each strength, for the light on show. */
    private final int[] lampShade = new int[256];
    private int shadeDeep, shadeHot, shadeLed;
    private boolean shaded;
    private final ArgbEvaluator blend = new ArgbEvaluator();
    private final Runnable next = this::nextFrame;
    /** This frame's strength for each lamp, and how strong each may be on Home (dimmer behind the words). */
    private float[] values = new float[0], strength = new float[0];
    private int[] columnBand = new int[0];
    private int columns, rows, strips;
    private float left, top, pitch, cell;
    private Scene scene = Scene.idle();
    /** The light on show, on its way to the scene's: its key, its deep and hot shades and its white-hot one. */
    private int key = scene.key, deep = scene.deep, hot = scene.hot, led = scene.led;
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
    /** Whether the Apps page is in front, and how far the wall has dimmed for it, 0 to 1. */
    private boolean behindApps;
    private float dimmed;

    public LightShowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        lampPaint.setFilterBitmap(false); // each lamp one even colour, not blended into the next
    }

    /** Fades over to this scene's light. */
    void setScene(Scene newScene) {
        if (newScene.key == scene.key) return;
        scene = newScene;
        if (colouring != null) colouring.cancel();
        int fromKey = key, fromDeep = deep, fromHot = hot, fromLed = led;
        colouring = ValueAnimator.ofFloat(0f, 1f);
        colouring.setDuration(Motion.FADE_MS);
        colouring.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            key = (int) blend.evaluate(t, fromKey, newScene.key);
            deep = (int) blend.evaluate(t, fromDeep, newScene.deep);
            hot = (int) blend.evaluate(t, fromHot, newScene.hot);
            led = (int) blend.evaluate(t, fromLed, newScene.led);
            if (!running) invalidate(); // otherwise its next frame shows it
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
        wave = -WAVE_WIDTH;
        invalidate();
    }

    /** The wall lights from the middle out. */
    void enter() {
        lit = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
        invalidate();
    }

    /** The Apps page is in front (its names lie all over the wall, so it dims), or Home is. */
    void setBehindApps(boolean apps) {
        behindApps = apps;
        if (!ValueAnimator.areAnimatorsEnabled()) dimmed = apps ? 1f : 0f;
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
        cell = LAMP * pitch;
        // Whole strips, centred; the wall starts and ends on lamps.
        strips = Math.max(0, (int) ((w / pitch + 1) / (STRIP + 1)));
        columns = strips == 0 ? 0 : strips * (STRIP + 1) - 1;
        rows = (int) (h / pitch) / 2 * 2; // even, so it opens from the middle
        left = (w - columns * pitch) / 2;
        top = (h - rows * pitch) / 2;
        values = new float[rows * columns];
        air = new Airstream(columns, rows);
        for (int i = 0; i < 60; i++) air.step(1 / 12f); // the wall starts already in motion
        // The music shared out between the columns, bass first.
        int lamps = strips * STRIP, index = 0;
        columnBand = new int[columns];
        for (int c = 0; c < columns; c++) {
            columnBand[c] = gap(c) ? -1 : Math.round(index++ * (BANDS - 1) / (float) Math.max(1, lamps - 1));
        }
        strength = new float[values.length];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                strength[r * columns + c] = strengthAt((left + (c + 0.5f) * pitch - w / 2f) / density,
                        (top + (r + 0.5f) * pitch - h / 2f) / density);
            }
        }
        for (int i = 0; i < 2; i++) lampColours[i] = glows[i] = null;
        mask = null;
        if (w <= 0 || h <= 0 || columns == 0 || rows == 0) return;
        lampPixels = new int[values.length];
        for (int i = 0; i < 2; i++) lampColours[i] = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888);
        lampPlace.setScale(pitch, pitch);
        lampPlace.postTranslate(left, top);

        // The glow's grid: whole pixels to a lamp, reaching just past the edges of the screen.
        float pixel = pitch / GRID;
        padX = (int) Math.ceil(left / pixel);
        padY = (int) Math.ceil(top / pixel);
        glowWidth = columns * GRID + 2 * padX;
        glowHeight = rows * GRID + 2 * padY;
        float x0 = left - padX * pixel, y0 = top - padY * pixel;
        glowPlace.set(x0, y0, x0 + glowWidth * pixel, y0 + glowHeight * pixel);
        int size = glowWidth * glowHeight;
        glowPixels = new int[size];
        deepLight = new float[size];
        keyLight = new float[size];
        bloomLight = new float[size];
        halationLight = new float[size];
        for (int i = 0; i < 2; i++) {
            glows[i] = Bitmap.createBitmap(glowWidth, glowHeight, Bitmap.Config.ARGB_8888);
            glows[i].setHasAlpha(false); // it's the page's black too, so nothing under it needs blending
        }
        fog = new float[glowHeight];
        for (int y = 0; y < glowHeight; y++) {
            float across = Math.min(1f, Math.abs((y + 0.5f) * 2 / glowHeight - 1));
            fog[y] = 1f - 0.65f * across; // strongest across the middle
        }
        thin = new float[size];
        for (int y = 0; y < glowHeight; y++) {
            for (int x = 0; x < glowWidth; x++) {
                float dx = (x0 + (x + 0.5f) * pixel - w / 2f) / (300 * density);
                float dy = (y0 + (y + 0.5f) * pixel - h / 2f - 160 * density) / (120 * density);
                float d = (float) Math.hypot(dx, dy);
                float less = d < 0.45f ? 0.75f - 0.05f * d / 0.45f : 0.7f * Math.max(0f, 1f - (d - 0.45f) / 0.55f);
                thin[y * glowWidth + x] = 1f - less;
            }
        }
        float middle = GRID / 2f, lampHalf = LAMP * GRID / 2;
        wide = Spot.round(middle, middle, 2.3f * LAMP * GRID, 2.3f * LAMP * GRID);
        tight = Spot.square(middle, lampHalf + 0.12f * LAMP * GRID);
        warm = Spot.square(middle, lampHalf + 0.45f * LAMP * GRID);
        haze = Spot.round(STRIP * GRID / 2f, 0, STRIP * GRID * 2.2f, rows * GRID * 0.45f);
        float width = STRIP * GRID * 2.4f, length = 140 * density / pixel;
        beamDown = Spot.beam(STRIP * GRID / 2f, width, length, 1);
        beamUp = Spot.beam(STRIP * GRID / 2f, width, length, -1);
    }

    /** Every lamp of the wall as a mask. The softness of their edges is the bloom's. */
    private Bitmap lampShapes(int w, int h) {
        Bitmap shapes = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        Canvas canvas = new Canvas(shapes);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rect = new RectF();
        float gap = (pitch - cell) / 2, round = cell * 0.18f;
        for (int c = 0; c < columns; c++) {
            if (gap(c)) continue;
            for (int r = 0; r < rows; r++) {
                float x = left + c * pitch + gap, y = top + r * pitch + gap;
                rect.set(x, y, x + cell, y + cell);
                canvas.drawRoundRect(rect, round, round, paint);
            }
        }
        return shapes;
    }

    /** How strong a lamp may be on Home, this far (dp) from the middle: dimmer behind the words, easing off round them. */
    private static float strengthAt(float x, float y) {
        float words = outside(x, y - 160, 170, 46);
        float names = outside(Math.abs(x) - 290, y - 59, 74, 8);
        float clock = outside(x - 402, y + 220, 34, 22);
        float t = Math.min(1f, Math.min(words / 80, Math.min(names, clock) / 30));
        return BEHIND_WORDS + (1 - BEHIND_WORDS) * t * t * (3 - 2 * t);
    }

    /** How far a place is outside a box round (0, 0) reaching this far each way; 0 inside it. */
    private static float outside(float x, float y, float halfWidth, float halfHeight) {
        return (float) Math.hypot(Math.max(0f, Math.abs(x) - halfWidth), Math.max(0f, Math.abs(y) - halfHeight));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (columns == 0 || rows == 0) return;
        if (mask == null) mask = lampShapes(getWidth(), getHeight());
        long now = AnimationUtils.currentAnimationTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (react < 1f) air.step(dt);
        listen(dt);
        lit = Math.min(1f, lit + dt * 1000 / Motion.SETTLED_MS);
        if (wave < columns + WAVE_WIDTH) wave += WAVE_SPEED * dt;
        float dim = dt * 1000 / Motion.FADE_MS;
        dimmed = behindApps ? Math.min(1f, dimmed + dim) : Math.max(0f, dimmed - dim);
        float open = (1f - (1f - lit) * (1f - lit)) * (columns + 1) / 2f; // columns lit so far, each side of the middle
        light(open);
        glow();
        lamps(open);
        turn = 1 - turn;
        glows[turn].setPixels(glowPixels, 0, glowWidth, 0, 0, glowWidth, glowHeight);
        lampColours[turn].setPixels(lampPixels, 0, columns, 0, 0, columns, rows);
        canvas.drawBitmap(glows[turn], null, glowPlace, glowPaint);
        // A new shader each time: one goes on showing the colours its picture had when it was made.
        BitmapShader colours = new BitmapShader(lampColours[turn], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        colours.setLocalMatrix(lampPlace);
        lampPaint.setShader(colours);
        canvas.drawBitmap(mask, 0, 0, lampPaint);

        if (!running || !ValueAnimator.areAnimatorsEnabled()) return; // with animations off it holds still
        removeCallbacks(next); // one at a time, whoever else asked for this frame
        postOnAnimation(next);
    }

    /** Counted in the screen's own refreshes, so the frames come evenly however long each took to draw. */
    private void nextFrame() {
        if (!running) return;
        if (AnimationUtils.currentAnimationTimeMillis() - lastFrame < FRAME_MS) postOnAnimation(next);
        else invalidate();
    }

    /**
     * The light the wall gives off, into {@link #glowPixels}: the haze round each lit strip, the beams past its ends, a
     * fog lit by the whole wall and a wide glow round every lit lamp, and over them the lit lamps again, softened, so
     * their light bleeds into the gaps between them, with film's halation under that.
     */
    private void glow() {
        java.util.Arrays.fill(deepLight, 0f);
        java.util.Arrays.fill(keyLight, 0f);
        java.util.Arrays.fill(bloomLight, 0f);
        java.util.Arrays.fill(halationLight, 0f);
        Look look = Look.get();
        float hazy = look.haze, gain = look.bloomGain(), halation = look.halationGlow();
        float half = rows * GRID / 2f, middle = padY + half;
        float all = 0f;
        for (int s = 0; s < strips; s++) {
            float above = 0f, below = 0f;
            for (int c = s * (STRIP + 1), end = c + STRIP; c < end; c++) {
                for (int r = 0; r < rows / 2; r++) above += values[r * columns + c];
                for (int r = rows / 2; r < rows; r++) below += values[r * columns + c];
            }
            above /= STRIP * rows / 2f;
            below /= STRIP * rows / 2f;
            float light = (above + below) / 2;
            int x = padX + s * (STRIP + 1) * GRID;
            all += light / strips;
            if (light >= 0.03f) { // the haze round the strip's light
                haze.add(deepLight, glowWidth, glowHeight, x, middle + (below - above) / (above + below) * half / 2,
                        Math.min(Math.min(1f, 0.6f * hazy), 0.8f * light * hazy));
            }
            // A soft beam from where the strip's light ends, up and down and a little aside, widening as it fades.
            if (above >= 0.15f) beamUp.add(keyLight, glowWidth, glowHeight, x, middle - above * half, Math.min(1f, 0.35f * above * hazy));
            if (below >= 0.15f) beamDown.add(keyLight, glowWidth, glowHeight, x, middle + below * half, Math.min(1f, 0.35f * below * hazy));
        }
        // A fog lit by the whole wall, strongest across its middle: the dark is never quite black while it's lit.
        float foggy = Math.min(Math.min(1f, 0.24f * hazy), (0.08f + 0.4f * all) * hazy);
        for (int y = 0, i = 0; y < glowHeight; y++) {
            float f = foggy * fog[y], through = 1f - f;
            for (int x = 0; x < glowWidth; x++, i++) {
                deepLight[i] = f + deepLight[i] * through;
                keyLight[i] *= through;
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                float v = values[r * columns + c];
                if (v < GLOWS) continue;
                int x = padX + c * GRID, y = padY + r * GRID;
                wide.add(deepLight, glowWidth, glowHeight, x, y, v * 0.3f * gain);
                tight.add(bloomLight, glowWidth, glowHeight, x, y, Math.min(1f, 0.95f * v * gain));
                if (halation > 0f) warm.add(halationLight, glowWidth, glowHeight, x, y, Math.min(1f, 0.32f * v * halation));
            }
        }
        // All of it in its colours: the bloom screened over the rest (light on light brightens, never darkens).
        float dr = Color.red(deep), dg = Color.green(deep), db = Color.blue(deep);
        float kr = Color.red(key), kg = Color.green(key), kb = Color.blue(key);
        float hr = Color.red(HALATION), hg = Color.green(HALATION), hb = Color.blue(HALATION);
        for (int i = 0; i < glowPixels.length; i++) {
            float d = deepLight[i] * thin[i], k = keyLight[i] * thin[i], b = bloomLight[i], h = halationLight[i] * (1f - b);
            glowPixels[i] = 0xFF000000 | screen(dr * d + kr * k, dr * b + hr * h) << 16
                    | screen(dg * d + kg * k, dg * b + hg * h) << 8 | screen(db * d + kb * k, db * b + hb * h);
        }
    }

    private static int screen(float a, float b) {
        if (a > 255f) a = 255f;
        if (b > 255f) b = 255f;
        return (int) (a + b - a * b / 255f + 0.5f);
    }

    /**
     * The lamps' colours, into {@link #lampPixels}. Lit: a core from the deep shade (dim) to the hot one (bright),
     * white-hot only at the very top. Dark: a faint ember, catching the light of the lamps around it.
     */
    private void lamps(float open) {
        if (!shaded || shadeDeep != deep || shadeHot != hot || shadeLed != led) shades();
        int ember = Scene.mix(deep, 0xFF000000, 0.3f);
        float middle = (columns - 1) / 2f;
        for (int c = 0; c < columns; c++) {
            boolean dark = gap(c) || Math.abs(c - middle) > open;
            for (int r = 0; r < rows; r++) {
                int i = r * columns + c;
                float v = values[i];
                lampPixels[i] = dark ? 0 : v < 0.02f ? Scene.alpha(ember, 0.03f + 0.2f * spill(r, c))
                        : lampShade[Math.min(255, Math.round(v * 255))];
            }
        }
    }

    /** A lit lamp's colour at every strength: its core over a faint, wider light of its own. */
    private void shades() {
        shaded = true;
        shadeDeep = deep;
        shadeHot = hot;
        shadeLed = led;
        for (int i = 0; i < 256; i++) {
            float v = i / 255f, over = Math.min(1f, 0.15f + v), under = 0.35f * v * (1f - over), all = over + under;
            int core = Scene.mix(Scene.mix(deep, hot, v), led, 0.06f * v * v * v * v);
            lampShade[i] = Scene.alpha(Scene.mix(core, deep, under / all), all);
        }
    }

    /** How much light a dark lamp catches from the lamps around it, 0 to 1. */
    private float spill(int r, int c) {
        float s = 0.6f * Math.max(at(r - 1, c), at(r + 1, c));
        s = Math.max(s, 0.45f * Math.max(at(r, c - 1), at(r, c + 1)));
        s = Math.max(s, 0.3f * Math.max(at(r - 2, c), at(r + 2, c)));
        return Math.max(s, 0.3f * Math.max(Math.max(at(r - 1, c - 1), at(r - 1, c + 1)), Math.max(at(r + 1, c - 1), at(r + 1, c + 1))));
    }

    private float at(int r, int c) {
        return r < 0 || r >= rows || c < 0 || c >= columns ? 0f : values[r * columns + c];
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

    /**
     * Every lamp's strength for now: the airstream, blended over to the sound, and the wave a press sent across; dimmer
     * behind words. Lit lamps are as bright as the music's, so the wall is as bright between songs as during them.
     */
    private void light(float open) {
        float sound = react * react * (3 - 2 * react), middle = (columns - 1) / 2f;
        int half = rows / 2;
        for (int c = 0; c < columns; c++) {
            if (gap(c)) continue;
            boolean dark = Math.abs(c - middle) > open; // not lit yet, at start-up
            float behind = Math.abs((waveDirection > 0 ? c : columns - 1 - c) - wave);
            float push = Math.max(0f, 1f - behind / WAVE_WIDTH);
            float level = Math.min(half, shown[columnBand[c]] * half + push * WAVE_LAMPS);
            int full = (int) level, last = full < half && level - full >= 0.03f ? full : full - 1;
            for (int r = 0; r < rows; r++) {
                int out = r < half ? half - 1 - r : r - half; // 0 for the two middle rows
                float music = out < full ? 1f : out == full ? level - full : 0f;
                if (music > 0f && last >= out && last - out < TIP.length) music *= TIP[last - out];
                float calm = Math.min(1f, air.at(r, c) + push * 0.5f);
                int i = r * columns + c;
                float most = strength[i] + (Math.min(BEHIND_APPS, strength[i]) - strength[i]) * dimmed;
                values[i] = dark ? 0f : (calm + (music - calm) * sound) * most;
            }
        }
    }

    /** The shape of one light on the glow's grid: how strong it is at each pixel round the place it's put. */
    private static final class Spot {
        final int x, y, width, height;
        final float[] at;

        private Spot(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            at = new float[width * height];
        }

        /** Reaching this far each way from (cx, cy). */
        private static Spot reaching(float cx, float cy, float rx, float ry) {
            int x = (int) Math.floor(cx - rx), y = (int) Math.floor(cy - ry);
            return new Spot(x, y, (int) Math.ceil(cx + rx) - x, (int) Math.ceil(cy + ry) - y);
        }

        /** Round, brightest in its middle. */
        static Spot round(float cx, float cy, float rx, float ry) {
            Spot s = reaching(cx, cy, rx, ry);
            for (int j = 0; j < s.height; j++) {
                for (int i = 0; i < s.width; i++) {
                    float d = Math.min(1f, (float) Math.hypot((s.x + i + 0.5f - cx) / rx, (s.y + j + 0.5f - cy) / ry));
                    s.at[j * s.width + i] = (1 - d) * (1 - d);
                }
            }
            return s;
        }

        /** Square and even, its edge pixels as strong as the share of them it covers. */
        static Spot square(float c, float half) {
            Spot s = reaching(c, c, half, half);
            for (int j = 0; j < s.height; j++) {
                for (int i = 0; i < s.width; i++) s.at[j * s.width + i] = cover(s.x + i, c, half) * cover(s.y + j, c, half);
            }
            return s;
        }

        private static float cover(int pixel, float c, float half) {
            return Math.max(0f, Math.min(pixel + 1, c + half) - Math.max(pixel, c - half));
        }

        /** From (cx, 0) down (1) or up (-1) and a little aside: narrow and strong at its start, wider and fading to nothing. */
        static Spot beam(float cx, float width, float length, int way) {
            float reach = width / 2 + length;
            Spot s = reaching(cx, 0, reach, reach);
            double turn = Math.toRadians(12);
            float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
            for (int j = 0; j < s.height; j++) {
                for (int i = 0; i < s.width; i++) {
                    float dx = s.x + i + 0.5f - cx, dy = way * (s.y + j + 0.5f);
                    float t = (dy * cos - dx * sin) / length;
                    if (t < 0f || t > 1f) continue;
                    float across = Math.abs(dx * cos + dy * sin) / (width / 2) / (0.3f + 0.7f * t);
                    if (across < 1f) s.at[j * s.width + i] = (float) Math.pow(1 - t, 1.4) * (1 - across * across);
                }
            }
            return s.trimmed();
        }

        /** Without the rows and columns that have nothing in them. */
        private Spot trimmed() {
            int l = width, t = height, r = -1, b = -1;
            for (int j = 0; j < height; j++) {
                for (int i = 0; i < width; i++) {
                    if (at[j * width + i] <= 0f) continue;
                    l = Math.min(l, i);
                    r = Math.max(r, i);
                    t = Math.min(t, j);
                    b = Math.max(b, j);
                }
            }
            if (r < 0) return new Spot(0, 0, 0, 0);
            Spot s = new Spot(x + l, y + t, r - l + 1, b - t + 1);
            for (int j = 0; j < s.height; j++) System.arraycopy(at, (t + j) * width + l, s.at, j * s.width, s.width);
            return s;
        }

        /** Adds it, this strong, at (px, py); between two rows it's shared between them, so it moves smoothly. */
        void add(float[] light, int w, int h, int px, float py, float strength) {
            int row = (int) Math.floor(py);
            float part = py - row;
            add(light, w, h, px, row, strength * (1f - part));
            if (part > 0.01f) add(light, w, h, px, row + 1, strength * part);
        }

        private void add(float[] light, int w, int h, int px, int py, float strength) {
            int fromX = Math.max(0, -(px + x)), toX = Math.min(width, w - px - x);
            int fromY = Math.max(0, -(py + y)), toY = Math.min(height, h - py - y);
            for (int j = fromY; j < toY; j++) {
                int from = j * width, to = (py + y + j) * w + px + x;
                for (int i = fromX; i < toX; i++) light[to + i] += strength * at[from + i];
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
