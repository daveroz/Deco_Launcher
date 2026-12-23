package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;

/**
 * The launcher's chrome in Nova, the driver display (see the Nova_Visuals repository), at a TV's distance (its lines
 * 1.5 times a phone's):
 * <ul>
 * <li>{@link Card}: a flat #111 card, square, a #333 line round it. The message and the menus; the top bar is the same with no line.</li>
 * <li>{@link #lit}: where the remote's focus is: Nova's lit frame, a line of soft grey (#B2B2B2) over a breath of
 * white, its words in ink. It fills its bounds exactly, so the focused tab is never bigger than the others.</li>
 * <li>{@link #dark}: a key cap or a small tag: black, a #333 line round it.</li>
 * </ul>
 * No glass, no glow, no gradients (until 4.0 deep navy glass with icy rims). The names are kept for the callers.
 */
final class Glass {
    private Glass() {}

    /** Ink, Nova's lightest grey (#F2F2F2); the name is from the glass's icy edge. */
    static final int ICE = Stage.ICE;
    /** Ink on lit things: black. */
    static final int INK = 0xFF000000;
    /** Chosen and not chosen: ink and label grey. */
    static final int ON = 0xFFF2F2F2, OFF = 0xFF8F8F8F;
    /** A card's fill: #111 (the name is from the glass's deep navy). */
    static final int NAVY = 0xFF111111;
    /** How opaque the chrome's cards are: the light show behind barely shows. */
    static final float OPACITY = 0.96f;
    /** A card's or a button's line. */
    static final int EDGE = 0xFF333333;
    /** A frame round a readout, a round button's ring. */
    static final int RING = 0xFF4D4D4D;
    /** The lit frame's line, and the breath of white inside it. */
    static final int LIT = 0xFFB2B2B2, LIT_FILL = 0x0FFFFFFF;
    /** Nova's accent. */
    static final int CLAY = 0xFFC18B68;

    // ---------------------------------------------------------------- the scene's light

    private static Scene light = Scene.idle();

    /** The scene now lit (the light show's colour). The chrome no longer takes it: Nova's cards are flat. */
    static void setLight(Scene scene) {
        light = scene;
    }

    static Scene light() {
        return light;
    }

    private static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    /** A line's width at a TV's distance: 1.5 dp, never under one pixel. */
    private static float line(Context c) {
        return Math.max(1f, Math.round(dp(c, 1.5f)));
    }

    // ---------------------------------------------------------------- cards

    /** A card: flat #111, square, a #333 line round it ({@code radius} is kept for the callers). */
    static final class Card extends Drawable {
        private final Paint fill = new Paint(), stroke = new Paint();
        private final RectF box = new RectF();

        private final boolean lined;

        Card(Context c, float radius) {
            this(c, radius, true);
        }

        Card(Context c, float radius, boolean lined) {
            this.lined = lined;
            fill.setColor(Scene.alpha(NAVY, OPACITY));
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(line(c));
            stroke.setColor(EDGE);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            canvas.drawRect(b, fill);
            if (!lined) return;
            float in = stroke.getStrokeWidth() / 2f;
            box.set(b);
            box.inset(in, in);
            canvas.drawRect(box, stroke);
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRect(getBounds());
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); stroke.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---------------------------------------------------------------- buttons

    /** Kept for the callers: lines are even all round in Nova. */
    static final float[] DARK_RIM = {1f, 1f, 1f, 1f, 1f, 1f, 1f};
    static final float[] LIT_RIM = DARK_RIM;

    /** A line's colour along its length: in Nova an even line in {@code colour}, as strong as the strongest of {@code alphas}. */
    static Shader glassEdge(RectF box, int colour, float[] alphas) {
        float a = 0;
        for (float x : alphas) a = Math.max(a, x);
        int c = Scene.alpha(colour, Math.min(1f, a));
        return new LinearGradient(box.left, box.top, box.right, box.bottom, c, c, Shader.TileMode.CLAMP);
    }

    /** A fill, flat (Nova has no gradients): {@code fill} all over {@code box}. */
    static Shader crystal(RectF box, int fill) {
        return new LinearGradient(box.left, box.top, box.right, box.bottom, fill, fill, Shader.TileMode.CLAMP);
    }

    /**
     * A button or an app's card: a flat fill in its shape (square in Nova), and a line round it in {@code edge} when
     * that differs from the fill.
     */
    static final class Button extends Drawable {
        private final int fill, edge;
        private final float radius, stroke;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Button(int fill, float radius, float stroke, int edge, float[] rim) {
            this.fill = fill;
            this.radius = radius;
            this.stroke = Math.max(1f, stroke);
            this.edge = edge;
        }

        /** Its colour. */
        int colour() {
            return fill;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            box.set(b);
            float r = Math.min(radius, Math.min(b.width(), b.height()) / 2f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRoundRect(box, r, r, paint);
            if (edge == fill || (edge >>> 24) == 0) return;
            float in = stroke / 2;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(edge);
            box.inset(in, in);
            canvas.drawRoundRect(box, Math.max(0, r - in), Math.max(0, r - in), paint);
        }

        @Override
        public void getOutline(Outline outline) {
            Rect b = getBounds();
            outline.setRoundRect(b, Math.min(radius, Math.min(b.width(), b.height()) / 2f));
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Focus: Nova's lit frame, a 1.5 dp line of #B2B2B2 over a breath of white, square ({@code radius} kept for the callers). */
    static Drawable lit(Context c, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(LIT_FILL);
        g.setStroke(Math.round(line(c)), LIT);
        return g;
    }

    /** A key cap or a tag: black, a #333 line round it, square. */
    static Drawable dark(Context c, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF000000);
        g.setStroke(Math.round(line(c)), EDGE);
        return g;
    }

    // ---------------------------------------------------------------- the chrome's states

    /**
     * A control in the top bar or a menu: the lit frame when focused, otherwise nothing, so the card behind it shows.
     * The current tab has no mark of its own beyond its word in ink and Bold (TabBar). {@code radius} in pixels.
     */
    static Drawable control(Context c, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, lit(c, radius));
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    /** A control in the top bar: a flat #333 fill when focused, no line; otherwise nothing. */
    static Drawable flat() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(EDGE));
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    /** A thing to do with an app, on the Apps page's panel: flat with no lines, the first ({@code selected}) lighter, the focused one lightest. */
    static Drawable button() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(0xFF666666));
        s.addState(new int[]{android.R.attr.state_selected}, new ColorDrawable(EDGE));
        s.addState(new int[]{}, new ColorDrawable(0xFF1C1C1C));
        return s;
    }

    /** One of a few to choose from (the Apps page's filter), flat with no lines: the chosen one lighter, the focused one lightest. */
    static Drawable chip() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(0xFF666666));
        s.addState(new int[]{android.R.attr.state_selected}, new ColorDrawable(EDGE));
        s.addState(new int[]{}, new ColorDrawable(NAVY));
        return s;
    }
}
