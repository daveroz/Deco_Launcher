package com.camdeco.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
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
 */
public class LightShowView extends View {
    /** Strips are this many lamps wide, with a dark column between them. */
    private static final int STRIP = 3;
    /** From one lamp to the next (dp), and a lamp's size as a share of that. */
    private static final float PITCH = 24f, LAMP = 0.7f;
    /**
     * The haze and wide glows are drawn at this share of the view's size; the tight bloom with pixels this share of a
     * lamp, so it spreads as far into the gaps as on Worldly's.
     */
    private static final float SOFT = 1 / 8f, BLOOM = 0.29f;
    /** Lamps fainter than this give off no light of their own. */
    private static final float GLOWS = 0.08f;
    /** Film's glow round bright points. */
    private static final int HALATION = 0xFFC18B68;
    /** Following the sound: the last lamp of each column, and the one before it, are a little softer. */
    private static final float[] TIP = {0.6f, 0.85f};
    /** How strong the lamps are behind Home's words and the clock, and all over behind the Apps page, which is covered in them. */
    private static final float BEHIND_WORDS = 0.2f, BEHIND_APPS = 0.32f;
    private static final long FRAME_MS = 33;
    private static final int BANDS = SoundWave.COLUMNS;
    /** How long the wall takes to go from the airstream to the sound, or back. */
    private static final float REACT_SECONDS = 0.6f;
    /** The wave a press sends across: its speed (columns a second), its half-width, and how many lamps it adds. */
    private static final float WAVE_SPEED = 55f, WAVE_WIDTH = 4f, WAVE_LAMPS = 3f;
    private final float density;
    private final Paint lamp = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Dark lamps are too faint for their rounded corners to show: plain squares, quicker to draw. */
    private final Paint emberPaint = new Paint();
    private final Paint glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint softPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    /** The tight bloom is light on light: screened, so it brightens and never darkens. */
    private final Paint bloomPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint bloomLamp = new Paint();
    private final Paint fogPaint = new Paint(Paint.DITHER_FLAG);
    /** Thins the haze behind Home's words, fading out round them, so white words read in a pale light too. */
    private final Paint thinPaint = new Paint(Paint.DITHER_FLAG);
    private final Bitmap sprite = Glow.sprite();
    private final Bitmap beam = beamSprite();
    private final RectF rect = new RectF();
    private final Rect bounds = new Rect();
    private Bitmap soft, bloom;
    private Canvas softCanvas, bloomCanvas;
    private final ArgbEvaluator blend = new ArgbEvaluator();
    /** This frame's strength for each lamp, and how strong each may be on Home (dimmer behind the words). */
    private float[] values = new float[0], strength = new float[0];
    private int[] columnBand = new int[0];
    private int columns, rows, strips;
    private float left, top, pitch, cell;
    private Scene scene = Scene.idle();
    /** The light on show, on its way to the scene's: its key, its deep and hot shades and its white-hot one. */
    private int key = scene.key, deep = scene.deep, hot = scene.hot, led = scene.led;
    /** The shade the fog was coloured for. */
    private int fogColour;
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
        glowPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD)); // light adds up
        thinPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        bloomPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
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
        fogColour = 0;
        fogPaint.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x59000000, 0xFF000000, 0x59000000}, null,
                Shader.TileMode.CLAMP));
        RadialGradient words = new RadialGradient(0, 0, 1, new int[]{0xBF000000, 0xB3000000, 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        Matrix place = new Matrix();
        place.setScale(300 * density, 120 * density);
        place.postTranslate(w / 2f, h / 2f + 160 * density);
        words.setLocalMatrix(place);
        thinPaint.setShader(words);
        if (soft != null) soft.recycle();
        if (bloom != null) bloom.recycle();
        soft = bloom = null;
        bounds.set(0, 0, w, h);
        if (w <= 0 || h <= 0 || columns == 0) return;
        soft = Bitmap.createBitmap(Math.max(1, Math.round(w * SOFT)), Math.max(1, Math.round(h * SOFT)), Bitmap.Config.ARGB_8888);
        softCanvas = new Canvas(soft);
        softCanvas.scale(soft.getWidth() / (float) w, soft.getHeight() / (float) h);
        float scale = 1f / Math.max(1f, cell * BLOOM);
        bloom = Bitmap.createBitmap(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
        bloomCanvas = new Canvas(bloom);
        bloomCanvas.scale(bloom.getWidth() / (float) w, bloom.getHeight() / (float) h);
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
        if (soft == null) return;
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
        canvas.drawBitmap(soft, null, bounds, softPaint);
        canvas.drawBitmap(bloom, null, bounds, bloomPaint);
        lamps(canvas, open);

        if (!running || !ValueAnimator.areAnimatorsEnabled()) return; // with animations off it holds still
        boolean busy = reactive || react > 0f || lit < 1f || wave < columns + WAVE_WIDTH || dimmed != (behindApps ? 1f : 0f);
        if (busy) postInvalidateOnAnimation();
        else postInvalidateDelayed(FRAME_MS);
    }

    /**
     * The light the wall gives off, in two small layers spread out over the screen: the haze, the beams and a wide glow
     * round every lit lamp ({@link #soft}), and the lit lamps again, blurred, so their light bleeds into the gaps between
     * them ({@link #bloom}).
     */
    private void glow() {
        soft.eraseColor(0);
        bloom.eraseColor(0);
        Look look = Look.get();
        float haze = look.haze, gain = look.bloomGain(), halation = look.halationGlow();
        float middle = top + rows * pitch / 2;
        float all = 0f;
        for (int s = 0; s < strips; s++) {
            float above = 0f, below = 0f;
            for (int c = s * (STRIP + 1), end = c + STRIP; c < end; c++) {
                for (int r = 0; r < rows / 2; r++) above += values[r * columns + c];
                for (int r = rows / 2; r < rows; r++) below += values[r * columns + c];
            }
            above /= STRIP * rows / 2f;
            below /= STRIP * rows / 2f;
            float light = (above + below) / 2, x = left + (s * (STRIP + 1) + STRIP / 2f) * pitch;
            all += light / strips;
            if (light >= 0.03f) { // the haze round the strip's light
                float rx = STRIP * pitch * 2.2f, ry = rows * pitch * 0.45f;
                float y = middle + (below - above) / (above + below) * rows * pitch / 4;
                glowPaint.setColor(Scene.alpha(deep, Math.min(Math.min(1f, 0.6f * haze), 0.8f * light * haze)));
                rect.set(x - rx, y - ry, x + rx, y + ry);
                softCanvas.drawBitmap(sprite, null, rect, glowPaint);
            }
            beam(x, middle, above, -1, haze);
            beam(x, middle, below, 1, haze);
        }
        // A fog lit by the whole wall, strongest across its middle: the dark is never quite black while it's lit.
        if (fogColour != deep) {
            fogColour = deep;
            fogPaint.setColorFilter(new PorterDuffColorFilter(deep, PorterDuff.Mode.SRC_IN));
        }
        fogPaint.setAlpha(Math.round(255 * Math.min(Math.min(1f, 0.24f * haze), (0.08f + 0.4f * all) * haze)));
        softCanvas.drawRect(bounds, fogPaint);

        float gap = (pitch - cell) / 2, out = cell * 0.45f, spread = cell * 0.12f;
        for (int pass = halation > 0f ? 0 : 1; pass < 2; pass++) { // the halation lies under the bloom
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < columns; c++) {
                    float v = values[r * columns + c];
                    if (v < GLOWS) continue;
                    float x = left + c * pitch + gap, y = top + r * pitch + gap;
                    float by = pass == 0 ? out : spread;
                    bloomLamp.setColor(pass == 0 ? Scene.alpha(HALATION, Math.min(1f, 0.32f * v * halation))
                            : Scene.alpha(deep, Math.min(1f, 0.95f * v * gain)));
                    bloomCanvas.drawRect(x - by, y - by, x + cell + by, y + cell + by, bloomLamp);
                    if (pass == 0) continue;
                    glowPaint.setColor(Scene.alpha(deep, v * 0.3f * gain));
                    rect.set(x - 1.8f * cell, y - 1.8f * cell, x + 2.8f * cell, y + 2.8f * cell);
                    softCanvas.drawBitmap(sprite, null, rect, glowPaint);
                }
            }
        }
        softCanvas.drawRect(bounds, thinPaint);
    }

    /** A soft beam from where a strip's light ends, up (-1) or down (1) and a little aside, widening as it fades. */
    private void beam(float x, float middle, float light, int way, float haze) {
        if (light < 0.15f) return;
        float width = STRIP * pitch * 2.4f, length = 140 * density;
        glowPaint.setColor(Scene.alpha(key, Math.min(1f, 0.35f * light * haze)));
        softCanvas.save();
        softCanvas.translate(x, middle + way * light * rows * pitch / 2);
        softCanvas.scale(1, way);
        softCanvas.rotate(12f);
        rect.set(-width / 2, 0, width / 2, length);
        softCanvas.drawBitmap(beam, null, rect, glowPaint);
        softCanvas.restore();
    }

    /**
     * The lamps. Lit: a core from the deep shade (dim) to the hot one (bright), white-hot only at the very top, its edge
     * softened by a faint skirt of its light. Dark: a faint ember, catching the light of the lamps around it.
     */
    private void lamps(Canvas canvas, float open) {
        int ember = Scene.mix(deep, 0xFF000000, 0.3f);
        float gap = (pitch - cell) / 2, round = cell * 0.18f, skirt = cell * 0.16f, middle = (columns - 1) / 2f;
        for (int c = 0; c < columns; c++) {
            if (gap(c) || Math.abs(c - middle) > open) continue;
            float x = left + c * pitch + gap;
            for (int r = 0; r < rows; r++) {
                float v = values[r * columns + c], y = top + r * pitch + gap;
                if (v < 0.02f) {
                    emberPaint.setColor(Scene.alpha(ember, 0.03f + 0.2f * spill(r, c)));
                    canvas.drawRect(x, y, x + cell, y + cell, emberPaint);
                    continue;
                }
                lamp.setColor(Scene.alpha(deep, 0.35f * v));
                rect.set(x - skirt, y - skirt, x + cell + skirt, y + cell + skirt);
                canvas.drawRoundRect(rect, round + skirt, round + skirt, lamp);
                int core = Scene.mix(Scene.mix(deep, hot, v), led, 0.06f * v * v * v * v);
                lamp.setColor(Scene.alpha(core, Math.min(1f, 0.15f + v)));
                rect.set(x, y, x + cell, y + cell);
                canvas.drawRoundRect(rect, round, round, lamp);
            }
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

    /** A beam's shape: narrow and strong at its start, wider and fading to nothing at its end. */
    private static Bitmap beamSprite() {
        int w = 32, h = 96;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            float t = y / (float) (h - 1);
            float half = 0.3f + 0.7f * t;
            for (int x = 0; x < w; x++) {
                float across = Math.abs((x + 0.5f) / w * 2 - 1) / half;
                float a = across >= 1f ? 0f : (float) Math.pow(1 - t, 1.4) * (1 - across * across);
                pixels[y * w + x] = Math.round(a * 255) << 24;
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
        return bitmap;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (colouring != null) colouring.cancel();
        super.onDetachedFromWindow();
    }
}
