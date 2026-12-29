package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

import java.util.Arrays;
import java.util.Random;

/**
 * The light behind everything, on Home and on the Apps page. There are five shows to choose from ({@link #setShow}): four on
 * a wall of square lamps in strips of three, like the LED panels on a stage, and silk, a dark cloth whose folds fall slowly.
 * <p>
 * While something plays they follow the sound. On the wall each column of lamps is a part of the music, bass on the left and
 * treble on the right, opening up and down from the middle of the screen; when it's paused the show that was chosen comes
 * back. The silk's folds lift where the sound is. A press left or right sends a wave of light across the wall
 * ({@link #sweep}), and at start-up it lights from the middle out ({@link #enter}).
 * <p>
 * The colours are {@link Tones}: how strong the light is at a place (its tone) decides which of them it has: the app's
 * own colour and, where the light is stronger, the one next to it; on the silk the one across from it. Over the wall lies the lamps' own light, soft,
 * filling the dark between them, and over everything a fine grain that never stands still. Behind words it's darker, so they
 * read with nothing drawn behind them.
 * <p>
 * It has to be cheap: it's behind everything, on TV sticks with little to spare (a Chromecast). So each frame is worked out on
 * a coarse grid and given to the graphics chip as at most three pictures: the soft light, a few hundred pixels wide and spread
 * over the screen; the lamps, one pixel of colour each, through a mask of their shapes; and the grain, one small tile. It moves
 * on 30 times a second, which leaves every other frame free for what moves in front of it.
 */
public class LightShowView extends View {
    /** The shows. */
    static final int AIR = 0, STRIPS = 1, FRAMES = 2, BEAMS = 3, SILK = 4, SHOWS = 5;
    /** Strips are this many lamps wide, with a dark column between them. */
    private static final int STRIP = 3;
    /** From one lamp to the next (dp), a lamp's size and the round of its corners. */
    private static final float PITCH = 24f, LAMP = 17f, ROUND = 4.5f;
    /** The silk is worked out every so many dp; the soft light has a pixel every so many. */
    private static final float SILK_STEP = 12f, PIXEL = 4f;
    /** The dark's own tone, and how much a lamp at full strength adds to it. */
    private static final float DARK = 0.115f, FULL = 0.655f;
    /** How bright the shows between songs are: there's room for louder music above it. */
    private static final float SHOW = 0.70f;
    /** How much light is left behind the Apps page, which is covered in names. */
    private static final float BEHIND_APPS = 0.42f;
    /** The grain takes away up to twice this much light; the colours are brighter by as much. */
    private static final float GRAIN = 0.13f;
    /** The least time between two frames: every other refresh of the screen, 30 a second. */
    private static final long FRAME_MS = 25;
    private static final int BANDS = SoundWave.COLUMNS;
    /** How long the wall takes to go from its show to the sound, or back; and to change from one show to another. */
    private static final float REACT_SECONDS = 0.6f, CHANGE_SECONDS = 0.35f;
    /** The wave a press sends across: its speed (columns a second), its half-width, and how many lamps it adds. */
    private static final float WAVE_SPEED = 55f, WAVE_WIDTH = 4f, WAVE_LAMPS = 3f;
    /**
     * Where it's darker, for the words on Home: across and down from the middle (dp), how far each way, and how much is taken
     * away. The neighbours' names, the app's name, the player's buttons and line, the clock.
     */
    private static final float[][] WORDS = {{-333, 69, 104, 34, .62f}, {250, 69, 104, 34, .62f}, {0, 172, 215, 54, .52f}, {0, 246, 250, 38, .38f}, {425, -224, 95, 42, .42f}};

    /** e to the minus x and the sine, from tables. */
    private static final float[] FADE = new float[2048], SINE = new float[4096];
    private static final float TURN = (float) (2 * Math.PI);

    static {
        for (int i = 0; i < FADE.length; i++) FADE[i] = (float) Math.exp(-i / 256.0);
        for (int i = 0; i < SINE.length; i++) SINE[i] = (float) Math.sin(i * 2 * Math.PI / SINE.length);
    }

    private final float density;
    private final Paint lampPaint = new Paint();
    private final Paint airPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint grainPaint = new Paint();
    private final BitmapShader grain;
    private final Matrix grainPlace = new Matrix(), lampPlace = new Matrix();
    private final Random random = new Random(7);
    /** Every lamp's shape. Drawn once, for the first frame at this size. */
    private Bitmap mask;
    /**
     * The lamps' colours, a pixel each, and the soft light. Two of each, in turn: the one on screen may still be on its way to
     * the graphics chip while the next is made.
     */
    private final Bitmap[] lampColours = new Bitmap[2], airs = new Bitmap[2];
    private int turn;
    private int[] lampPixels = new int[0], airPixels = new int[0];
    private int airWidth, airHeight;
    private final RectF airPlace = new RectF();
    /** How much light is left for the words at each pixel of the soft light, and at each lamp. */
    private float[] airLeft = new float[0], lampLeft = new float[0];
    /** The colours on show, on their way to the scene's: red, green and blue in turn. */
    private float[] tones = Tones.ramp(Scene.idle().key, true), tonesFrom = tones, tonesTo = tones;
    private ValueAnimator colouring;
    private Scene scene = Scene.idle();
    /** The show on screen, the one chosen, and how much of it can be seen: it goes dark between two. */
    private int show = AIR, wanted = AIR;
    private float seen = 1f;
    /** This frame's strength for each lamp, 0 to 1. */
    private float[] values = new float[0];
    private int[] columnBand = new int[0];
    private int columns, rows, strips;
    private float left, top, pitch;
    private boolean running;
    private long lastFrame;
    private final Runnable next = this::nextFrame;
    /** The show's own clock (s). It runs for days, so whatever goes round is worked out from it in doubles. */
    private double clock = 25;
    private Airstream air;
    /** How far from the card's outline each quarter of a lamp is (dp), for the frames; and how bright the frames are there. */
    private int[] outline = new int[0];
    private final float[] frames = new float[640];
    /** The lamps' light, softened, with a margin round it; and how that's spread over the soft light's pixels. */
    private float[] soft = new float[0], softer = new float[0];
    private Spread wallSpread, silkSpread;
    /** The silk: where each place is along and across the folds, and how lit it is. */
    private float[] along = new float[0], across = new float[0], cloth = new float[0], lift = new float[0];
    private int silkColumns, silkRows;
    /** The sound: where it comes from, the levels it's heading for, and the levels on show. */
    private SoundWave source;
    private final float[] target = new float[BANDS];
    private final float[] shown = new float[BANDS];
    private double soundTime;
    /** Whether it follows the sound, and how far it has gone over to it (0 the show, 1 the sound). */
    private boolean reactive;
    private float react;
    /** Where the wave is, in columns from the side it came from; past the wall, it's over. */
    private float wave = Float.MAX_VALUE;
    private int waveDirection = 1;
    /** How far the wall has lit from the middle out at start-up, 0 to 1. */
    private float lit = 1f;
    /** Whether the Apps page is in front, and how far the light has dimmed for it, 0 to 1. */
    private boolean behindApps;
    private float dimmed;

    public LightShowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        lampPaint.setFilterBitmap(false); // each lamp one even colour, not blended into the next
        grain = new BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        grainPaint.setFilterBitmap(false);
        grainPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
    }

    /** A tile of grey specks that take a little of the light away: more to see in the bright parts than in the dark. */
    private static Bitmap grain() {
        int size = 256;
        int[] pixels = new int[size * size];
        Random random = new Random(11);
        for (int i = 0; i < pixels.length; i++) {
            float v = 1f - GRAIN - 0.42f * GRAIN * (float) Math.max(-2.3, Math.min(2.3, random.nextGaussian()));
            int g = Math.round(255 * Math.min(1f, v));
            pixels[i] = 0xFF000000 | g << 16 | g << 8 | g;
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
    }

    /** Fades over to this scene's colours. */
    void setScene(Scene newScene) {
        if (newScene.key == scene.key) return;
        scene = newScene;
        if (colouring != null) colouring.cancel();
        tonesFrom = tones.clone();
        tonesTo = Tones.ramp(newScene.key, show != SILK);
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

    /** The colour the show is lit in, or on its way to (for tests). */
    int keyColour() {
        return scene.key;
    }

    /** Which show plays: one of {@link #AIR}, {@link #STRIPS}, {@link #FRAMES}, {@link #BEAMS} and {@link #SILK}. */
    void setShow(int which) {
        if (wanted == which) return;
        wanted = which;
        if (!isShown() || !ValueAnimator.areAnimatorsEnabled()) play(which);
        invalidate();
    }

    /** Another show, in its own colours: at once, as nothing of it is seen yet. */
    private void play(int which) {
        show = which;
        if (colouring != null) colouring.cancel();
        tones = tonesFrom = tonesTo = Tones.ramp(scene.key, which != SILK);
    }

    /** The show chosen (for tests). */
    int show() {
        return wanted;
    }

    /** Where the sound comes from. */
    void setSource(SoundWave from) {
        source = from;
    }

    /** Follow the sound (something is playing), or play the show (paused, or nothing playing). */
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
        clock += seconds;
    }

    /** How lit a lamp is right now, 0 to 1, after the last frame drawn (for tests). */
    float lampForTests(int column, int row) {
        return values[row * columns + column];
    }

    /** How lit the silk is at this share of the way across and down, 0 to about 1, after the last frame drawn (for tests). */
    float silkForTests(float x, float y) {
        int c = 3 + (int) (x * (silkColumns - 7)), r = 3 + (int) (y * (silkRows - 7));
        return cloth[r * silkColumns + c];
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
        for (int i = 0; i < 2; i++) lampColours[i] = airs[i] = null;
        mask = null;
        if (w <= 0 || h <= 0 || columns == 0 || rows == 0) return;
        lampPixels = new int[values.length];
        lampLeft = new float[values.length];
        outline = new int[values.length * 4];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                float x = lampX(c), y = lampY(r);
                lampLeft[r * columns + c] = left(x, y);
                for (int q = 0; q < 4; q++) outline[(r * columns + c) * 4 + q] = fromCard(x + (q % 2 == 0 ? -6 : 6), y + (q < 2 ? -6 : 6));
            }
        }
        for (int i = 0; i < 2; i++) lampColours[i] = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888);
        lampPlace.setScale(pitch, pitch);
        lampPlace.postTranslate(left, top);

        float pixel = PIXEL * density;
        airWidth = (int) Math.ceil(w / pixel);
        airHeight = (int) Math.ceil(h / pixel);
        airPlace.set(0, 0, airWidth * pixel, airHeight * pixel);
        airPixels = new int[airWidth * airHeight];
        airLeft = new float[airPixels.length];
        for (int y = 0; y < airHeight; y++) {
            for (int x = 0; x < airWidth; x++) {
                airLeft[y * airWidth + x] = left(((x + 0.5f) * pixel - w / 2f) / density, ((y + 0.5f) * pixel - h / 2f) / density);
            }
        }
        for (int i = 0; i < 2; i++) {
            airs[i] = Bitmap.createBitmap(airWidth, airHeight, Bitmap.Config.ARGB_8888);
            airs[i].setHasAlpha(false); // it's the page's black too, so nothing under it needs blending
        }
        int margin = 3;
        soft = new float[(columns + 2 * margin) * (rows + 2 * margin)];
        softer = new float[soft.length];
        wallSpread = new Spread(columns + 2 * margin, rows + 2 * margin, pitch / pixel, left / pixel - margin * pitch / pixel, top / pixel - margin * pitch / pixel);
        float step = SILK_STEP / PIXEL;
        silkColumns = (int) Math.ceil(airWidth / step) + 6;
        silkRows = (int) Math.ceil(airHeight / step) + 6;
        silkSpread = new Spread(silkColumns, silkRows, step, -3 * step, -3 * step);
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

    /** A lamp's middle, from the middle of the screen (dp). */
    private float lampX(int column) {
        return (column - (columns - 1) / 2f) * PITCH;
    }

    private float lampY(int row) {
        return (row - (rows - 1) / 2f) * PITCH;
    }

    /** How much of the light is left at this place (dp from the middle), for the words there to read. */
    private static float left(float x, float y) {
        float all = 0.95f;
        for (float[] w : WORDS) {
            float dx = (x - w[0]) / w[2], dy = (y - w[1]) / w[3];
            all *= 1f - w[4] * (float) Math.exp(-Math.pow(dx * dx + dy * dy, 1.3));
        }
        return all / (1f - GRAIN); // the grain takes that much
    }

    /** How far outside the middle card's outline this place is (dp), its corners round. */
    private static int fromCard(float x, float y) {
        float dx = Math.abs(x) - 172, dy = Math.abs(y) - 89, ox = Math.max(0f, dx), oy = Math.max(0f, dy);
        double out = Math.sqrt(Math.sqrt((double) ox * ox * ox * ox + (double) oy * oy * oy * oy));
        return Math.max(0, (int) Math.round(out + Math.min(0f, Math.max(dx, dy)) - 18));
    }

    /** Every lamp of the wall as a mask. */
    private Bitmap lampShapes(int w, int h) {
        Bitmap shapes = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
        Canvas canvas = new Canvas(shapes);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rect = new RectF();
        float size = LAMP * density, gap = (pitch - size) / 2, round = ROUND * density;
        for (int c = 0; c < columns; c++) {
            if (gap(c)) continue;
            for (int r = 0; r < rows; r++) {
                float x = left + c * pitch + gap, y = top + r * pitch + gap;
                rect.set(x, y, x + size, y + size);
                canvas.drawRoundRect(rect, round, round, paint);
            }
        }
        return shapes;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (columns == 0 || rows == 0) return;
        long now = AnimationUtils.currentAnimationTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        clock += dt;
        if (show != wanted) {
            seen = Math.max(0f, seen - dt / CHANGE_SECONDS);
            if (seen == 0f) play(wanted);
        } else {
            seen = Math.min(1f, seen + dt / CHANGE_SECONDS);
        }
        if (show == AIR && react < 1f) air.step(dt);
        listen(dt);
        lit = Math.min(1f, lit + dt * 1000 / Motion.SETTLED_MS);
        if (wave < columns + WAVE_WIDTH) wave += WAVE_SPEED * dt;
        float dim = dt * 1000 / Motion.FADE_MS;
        dimmed = behindApps ? Math.min(1f, dimmed + dim) : Math.max(0f, dimmed - dim);
        float bright = (1f - (1f - BEHIND_APPS) * dimmed) * seen * seen * (3 - 2 * seen);
        turn = 1 - turn;
        if (show == SILK) {
            silk();
            silkSpread.paint(cloth, 0.10f, bright * lit * lit * (3 - 2 * lit));
        } else {
            light((1f - (1f - lit) * (1f - lit)) * (columns + 1) / 2f); // columns lit so far, each side of the middle
            soften();
            wallSpread.paint(soft, DARK, bright);
        }
        airs[turn].setPixels(airPixels, 0, airWidth, 0, 0, airWidth, airHeight);
        canvas.drawBitmap(airs[turn], null, airPlace, airPaint);
        if (show != SILK) {
            if (mask == null) mask = lampShapes(getWidth(), getHeight());
            for (int i = 0; i < values.length; i++) {
                // A dark lamp catches the light it's in.
                float around = DARK + 0.04f + soft[(i / columns + 3) * (columns + 6) + i % columns + 3];
                lampPixels[i] = gap(i % columns) ? 0 : tone(Math.max(around, DARK + FULL * values[i]), lampLeft[i] * bright);
            }
            lampColours[turn].setPixels(lampPixels, 0, columns, 0, 0, columns, rows);
            // A new shader each time: one goes on showing the colours its picture had when it was made.
            BitmapShader colours = new BitmapShader(lampColours[turn], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            colours.setLocalMatrix(lampPlace);
            lampPaint.setShader(colours);
            canvas.drawBitmap(mask, 0, 0, lampPaint);
        }
        // The grain: its one tile, somewhere else each time, a speck a whole number of pixels.
        int speck = Math.max(1, Math.round(0.75f * density));
        grainPlace.setScale(speck, speck);
        grainPlace.postTranslate(-speck * random.nextInt(256), -speck * random.nextInt(256));
        grain.setLocalMatrix(grainPlace);
        grainPaint.setShader(grain);
        canvas.drawPaint(grainPaint);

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

    /** The colour of this tone, with this much of its light. */
    private int tone(float tone, float bright) {
        int i = 3 * Math.max(0, Math.min(Tones.SIZE - 1, (int) (tone * ((Tones.SIZE - 1) / Tones.TOP) + 0.5f)));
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

    // ---- The wall ----

    /** Every lamp's strength for now: the show, blended over to the sound, and the wave a press sent across. */
    private void light(float open) {
        float sound = react * react * (3 - 2 * react), middle = (columns - 1) / 2f, half = rows / 2f;
        if (sound < 1f) {
            if (show == STRIPS) strips();
            else if (show == FRAMES) frames();
            else if (show == BEAMS) beams();
            else air();
        }
        for (int c = 0; c < columns; c++) {
            if (gap(c)) continue;
            boolean dark = Math.abs(c - middle) > open; // not lit yet, at start-up
            float behind = Math.abs((waveDirection > 0 ? c : columns - 1 - c) - wave);
            float push = Math.max(0f, 1f - behind / WAVE_WIDTH);
            float high = Math.min(half, shown[columnBand[c]] * half + push * WAVE_LAMPS);
            for (int r = 0; r < rows; r++) {
                int i = r * columns + c;
                float calm = Math.min(1f, values[i] + push * 0.35f), music = 0f;
                if (sound > 0f) {
                    // Deeper inside the column, further along the colours; its last lamp comes and goes softly.
                    float in = high - Math.abs(r - (rows - 1) / 2f) + 0.5f;
                    if (in > 0f) music = Math.min(1f, in) * (0.12f + 0.88f * (float) Math.sqrt(Math.min(1f, in * PITCH / 210)));
                }
                values[i] = dark ? 0f : calm + (music - calm) * sound;
            }
        }
    }

    /** The original show: two streams of air come in at the left and curl across. */
    private void air() {
        for (int r = 0, i = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++, i++) values[i] = gap(c) ? 0f : SHOW * smooth((air.light(r, c) - 0.60f) / 0.43f);
        }
    }

    /** Lights run along the strips, up one and down the next, from the middle of the wall outwards. */
    private void strips() {
        float round = 1.55f * rows;
        for (int s = 0; s < strips; s++) {
            float side = Math.abs(s - (strips - 1) / 2f), hum = 0.075f * (0.5f + 0.5f * sin(clock * 0.7 + s * 0.9));
            float first = (float) (((clock * 7 - side * 3.1f) % round + round) % round), second = (first + round / 2) % round;
            for (int r = 0; r < rows; r++) {
                float y = s % 2 == 0 ? rows - r - 0.5f : r + 0.5f;
                float v = Math.min(1f, SHOW * Math.max(run(first - 6 - y), run(second - 6 - y)) + hum);
                for (int c = s * (STRIP + 1), end = c + STRIP; c < end; c++) values[r * columns + c] = v;
            }
        }
    }

    /** A running light, this many lamps behind its head: a round front and a long tail. */
    private static float run(float d) {
        return d < 0f ? fade(d * d / 0.64f) : fade(d / 3.6f);
    }

    /** The middle card's outline grows out from it, one after another, each as bright as it likes, fading as it goes. */
    private void frames() {
        double gone = clock * 30;
        long first = (long) Math.floor(gone / 84);
        Arrays.fill(frames, 0f);
        for (int k = 0; k < 6; k++) {
            float at = (float) (gone - (first - k) * 84.0), far = 1f - at / 430;
            if (far <= 0f) break;
            float bright = (0.62f + 0.38f * sin((first - k) * 2.4)) * Math.min(1f, at / 60) * (float) Math.pow(far, 0.6) * 0.977f;
            for (int g = 0; g < frames.length; g++) {
                float d = g - at, v = bright * (d > 0 ? fade((float) Math.pow(d / 13, 1.7)) : fade((float) Math.pow(-d / 38, 1.15)));
                if (v > frames[g]) frames[g] = v;
            }
        }
        for (int i = 0; i < values.length; i++) {
            float sum = 0f;
            for (int q = 4 * i; q < 4 * i + 4; q++) sum += frames[Math.min(frames.length - 1, outline[q])];
            values[i] = gap(i % columns) ? 0f : sum / 4;
        }
    }

    /** Beams from above the stage, four on each side, opening and closing in pairs. */
    private void beams() {
        Arrays.fill(values, 0f);
        for (int k = 0; k < 4; k++) {
            float turned = 0.50f * sin(clock * 0.55 + k * 0.55) + 0.10f, bright = (0.80f + 0.30f * sin(clock * 1.1 - k * 1.1)) * 0.763f;
            for (int side = -1; side <= 1; side += 2) {
                float cos = (float) Math.cos(turned), sin = -side * (float) Math.sin(turned), from = side * (70 + k * 118);
                for (int c = 0; c < columns; c++) {
                    if (gap(c)) continue;
                    float x = lampX(c) - from;
                    for (int r = 0; r < rows; r++) {
                        float y = lampY(r) + 340, down = Math.max(0f, x * sin + y * cos), off = x * cos - y * sin, wide = 15 + 0.05f * down;
                        if (Math.abs(off) > 3 * wide + 7) continue;
                        float a = (off - 6) / wide, b = (off + 6) / wide;
                        float v = bright * 0.5f * (fade(a * a) + fade(b * b)) * fade(down / 1100);
                        int i = r * columns + c;
                        if (v > values[i]) values[i] = v;
                    }
                }
            }
        }
        for (int i = 0; i < values.length; i++) values[i] = Math.min(1f, values[i]);
    }

    /** The lamps' light round them, as tones over the dark, into {@link #soft}: no brighter than the app's own colour. */
    private void soften() {
        int margin = 3, w = columns + 2 * margin, h = rows + 2 * margin;
        for (int r = 0; r < h; r++) {
            int from = Math.max(0, Math.min(rows - 1, r - margin)) * columns;
            for (int c = 0; c < w; c++) {
                int at = c - margin;
                soft[r * w + c] = at < 0 || at >= columns || gap(at) ? 0f : values[from + at] * FULL;
            }
        }
        blur(soft, softer, w, h, 1, w);
        blur(softer, soft, w, h, w, h);
        float sound = react * react * (3 - 2 * react);
        for (int c = 0; c < w; c++) {
            // A faint glow in the air while music plays, about as high as the sound is near there.
            float high = 0f;
            if (sound > 0f) {
                for (int b = -4; b <= 4; b++) high += shown[Math.max(0, Math.min(BANDS - 1, Math.round((c - margin) * (BANDS - 1f) / Math.max(1, columns - 1)) + b))];
                high = high / 9 * rows / 2 * PITCH * 1.1f;
            }
            for (int r = 0; r < h; r++) {
                float glow = sound == 0f ? 0f : sound * 0.115f * fade(Math.max(0f, Math.abs(lampY(r - margin)) - high) / 135);
                soft[r * w + c] = Math.min(0.24f, soft[r * w + c]) * 0.8f + glow;
            }
        }
    }

    /** Runs each value into its neighbours, {@code step} apart; {@code length} of them in a line. */
    private static void blur(float[] from, float[] to, int w, int h, int step, int length) {
        for (int i = 0; i < w * h; i++) {
            int at = step == 1 ? i % w : i / w;
            float a = at > 0 ? from[i - step] : from[i], b = at < length - 1 ? from[i + step] : from[i];
            to[i] = 0.24f * a + 0.52f * from[i] + 0.24f * b;
        }
    }

    // ---- The silk ----

    /** How lit the cloth is everywhere, into {@link #cloth}: folds falling slowly, lifted where the sound is. */
    private void silk() {
        double time = 20 + clock * 0.8;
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

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }

    /** Spreads a coarse grid over the soft light's pixels, as one even, soft surface (a cubic B-spline), and colours them. */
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

        /** Into {@link #airPixels}: {@code grid}'s tones over {@code base}, with this much of their light. */
        void paint(float[] grid, float base, float bright) {
            for (int y = 0, i = 0; y < airHeight; y++) {
                int at = fromY[y] * width;
                float a = byY[4 * y], b = byY[4 * y + 1], c = byY[4 * y + 2], d = byY[4 * y + 3];
                for (int x = 0; x < width; x++, at++) row[x] = a * grid[at] + b * grid[at + width] + c * grid[at + 2 * width] + d * grid[at + 3 * width];
                for (int x = 0; x < airWidth; x++, i++) {
                    int f = fromX[x], w = 4 * x;
                    airPixels[i] = tone(base + byX[w] * row[f] + byX[w + 1] * row[f + 1] + byX[w + 2] * row[f + 2] + byX[w + 3] * row[f + 3], airLeft[i] * bright);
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
