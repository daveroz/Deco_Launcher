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
 * <li>{@link Card}: a flat #12110F card, square, no line: the message, the menus and the top bar.</li>
 * <li>{@link #lit}: where the remote's focus is: a flat burnt sienna (#8B5333), its words in ecru. It fills its bounds exactly, so the focused tab is never bigger than the others.</li>
 * <li>{@link #dark}: a key cap or a small tag: flat #22201D, with no line round it.</li>
 * </ul>
 * No glass, no glow, no gradients (until 4.0 deep navy glass with icy rims). The names are kept for the callers.
 */
final class Glass {
    private Glass() {}

    /** Ink, Nova's lightest grey (#E9E0D0); the name is from the glass's icy edge. */
    static final int ICE = Stage.ICE;
    /** Ink on lit things: black. */
    static final int INK = 0xFF000000;
    /** Burnt sienna: where the remote's focus is, its words in ecru. The chosen one of a few, when it isn't there. */
    static final int FILL = 0xFF8B5333, PICKED = 0xFF4A463E;
    /** Words chosen and not chosen: ecru and label grey. */
    static final int ON = 0xFFE9E0D0, OFF = 0xFF9C958A;
    /** A card's fill: #12110F (the name is from the glass's deep navy). */
    static final int NAVY = 0xFF12110F;
    /** How opaque the chrome's cards are: the light show behind barely shows. */
    static final float OPACITY = 0.96f;
    /** A card's or a button's line. */
    static final int EDGE = 0xFF3A3731;
    /** A frame round a readout, a round button's ring. */
    static final int RING = 0xFF5C574E;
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

    /** A card: flat #12110F, square, with no line, or a #3A3731 one when {@code lined} ({@code radius} is kept for the callers). */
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

    /** Focus: filled in burnt sienna (#8B5333), its words in ecru, square ({@code radius} kept for the callers). */
    static Drawable lit(Context c, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(FILL);
        return g;
    }

    /** A key cap or a tag: flat #22201D, square, with no line round it. */
    static Drawable dark(Context c, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF22201D);
        return g;
    }

    // ---------------------------------------------------------------- the chrome's states

    /**
     * A control in a menu: filled in burnt sienna when focused, otherwise nothing, so the card behind it shows.
     * The current tab has no mark of its own beyond its word in clay and Bold (TabBar). {@code radius} in pixels.
     */
    static Drawable control(Context c, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, lit(c, radius));
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    /** A control in the top bar: filled in burnt sienna when focused, no line; otherwise nothing. */
    static Drawable flat() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(FILL));
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    /** A thing to do with an app, on the Apps page's panel: flat with no lines, the first ({@code selected}) lighter, the focused one in burnt sienna. */
    static Drawable button() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(FILL));
        s.addState(new int[]{android.R.attr.state_selected}, new ColorDrawable(PICKED));
        s.addState(new int[]{}, new ColorDrawable(0xFF22201D));
        return s;
    }

    /** One of a few to choose from (the Apps page's filter), flat with no lines: the chosen one lighter, the focused one in burnt sienna. */
    static Drawable chip() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(FILL));
        s.addState(new int[]{android.R.attr.state_selected}, new ColorDrawable(PICKED));
        s.addState(new int[]{}, new ColorDrawable(NAVY));
        return s;
    }
}
