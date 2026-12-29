package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;

/**
 * What lies on the light, in Nova (see the Nova_Visuals repository) at a TV's distance: flat and neutral, so all the colour is
 * the light's. Its corners follow one rule: a card's are {@code sheet_radius}; what fills it 4 dp from its edge has
 * {@code group_radius} where it meets the card's corners and {@code inner_radius} everywhere else; a group further in, 12 dp
 * from the edge, has {@code inner_radius} at its own corners and {@code least_radius} inside.
 * <ul>
 * <li>{@link Card}: near black, with round corners: a group of keys, a menu, the panel.</li>
 * <li>{@link #key}: one key of a group: nothing of its own at rest, a light grey where the remote is.</li>
 * </ul>
 * (Until 6.0 all of it was square, and the focus burnt sienna. The class's name is from when it was glass, until 4.0.)
 */
final class Glass {
    private Glass() {}

    /** Where the remote is. The chosen one of a few, when it isn't there. A key's own ground, where it has one. */
    static final int FILL = 0xFF6B6963, PICKED = 0xFF303236, RAISED = 0xFF1C1D20;
    /** Words chosen and not chosen. */
    static final int ON = 0xFFEFE9DF, OFF = 0xFFA9A297;
    /** A card's fill. */
    static final int CARD = 0xFF111214;
    /** What's chosen, as a line or a mark: a light grey. */
    static final int ACCENT = 0xFFEDE8DF;

    // ---------------------------------------------------------------- cards

    /** A card: flat, its corners round. */
    static final class Card extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius;

        Card(Context c) {
            radius = c.getResources().getDimension(R.dimen.sheet_radius);
            fill.setColor(CARD);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, fill);
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), radius);
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---------------------------------------------------------------- buttons

    /** An app's tile: flat in its colour, its corners round. */
    static final class Button extends Drawable {
        private final int fill;
        private final float radius;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Button(int fill, float radius) {
            this.fill = fill;
            this.radius = radius;
            paint.setColor(fill);
        }

        /** Its colour. */
        int colour() {
            return fill;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() > 0 && b.height() > 0) canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, paint);
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), radius);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Which of a key's corners lie at its card's corners. */
    static final int NONE = 0, START_TOP = 1, END_TOP = 2, END_BOTTOM = 4, START_BOTTOM = 8,
            START = START_TOP | START_BOTTOM, END = END_TOP | END_BOTTOM, BOTTOM = START_BOTTOM | END_BOTTOM, ALL = START | END;

    /** A flat ground for a key, rounder at the {@code ends}. */
    static GradientDrawable ground(Context c, int colour, int ends) {
        return ground(c, colour, ends, R.dimen.group_radius, R.dimen.inner_radius);
    }

    private static GradientDrawable ground(Context c, int colour, int ends, int outer, int inner) {
        float out = c.getResources().getDimension(outer), in = c.getResources().getDimension(inner);
        boolean turned = c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float[] radii = new float[8];
        for (int i = 0; i < 8; i++) {
            int corner = i / 2; // from the top left, clockwise; the other way round where one reads from the right
            radii[i] = (ends & 1 << (turned ? corner ^ 1 : corner)) != 0 ? out : in;
        }
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadii(radii);
        return g;
    }

    /** A key in a group: lighter where the remote is, a little lighter when it's the one chosen, or as {@code rest}. */
    static Drawable key(Context c, int ends, int rest) {
        return key(c, ends, rest, R.dimen.group_radius, R.dimen.inner_radius);
    }

    /** The same in a group 12 dp in from its card's edge. */
    static Drawable insideKey(Context c, int ends, int rest) {
        return key(c, ends, rest, R.dimen.inner_radius, R.dimen.least_radius);
    }

    private static Drawable key(Context c, int ends, int rest, int outer, int inner) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ground(c, FILL, ends, outer, inner));
        s.addState(new int[]{android.R.attr.state_selected}, ground(c, PICKED, ends, outer, inner));
        s.addState(new int[]{}, ground(c, rest, ends, outer, inner));
        return s;
    }

    /** The same, showing nothing but the remote: what's chosen is marked some other way, or nothing is. */
    static Drawable flat(Context c, int ends) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ground(c, FILL, ends));
        s.addState(new int[]{}, ground(c, 0, ends));
        return s;
    }
}
