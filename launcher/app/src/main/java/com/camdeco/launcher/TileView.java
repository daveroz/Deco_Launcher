package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/**
 * An app on the Apps page: a tile in its own colour with its logo, its corners round (see CardAdapter).
 * The one shown beside the grid is in its full colour, the others darker, and where the remote is it's a little larger, within
 * the gap round it. Nothing is drawn round it.
 */
public class TileView extends FrameLayout {
    private final float radius;
    /** How much darker the others are: black over it, as the silk behind would show through. */
    static final float DIM = 0.52f;
    /** How much larger it is where the remote is: under half the gap to the next one, on each side. */
    static final float GROWN = 1.08f;
    private static final long DIM_MS = 150, GROW_MS = 240;
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float dim = DIM;
    private ValueAnimator dimming, growing;

    public TileView(Context context, AttributeSet attrs) {
        super(context, attrs);
        radius = context.getResources().getDimension(R.dimen.card_radius);
        setOutlineProvider(rounded(radius));
    }

    /** Full colour, or a little darker. */
    void setLit(boolean lit, boolean gliding) {
        if (dimming != null) dimming.cancel();
        float to = lit ? 0f : DIM;
        if (!gliding || !ValueAnimator.areAnimatorsEnabled()) {
            dim = to;
            invalidate();
            return;
        }
        dimming = ValueAnimator.ofFloat(dim, to);
        dimming.setDuration(DIM_MS);
        dimming.addUpdateListener(a -> {
            dim = (float) a.getAnimatedValue();
            invalidate();
        });
        dimming.start();
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect from) {
        super.onFocusChanged(focused, direction, from);
        if (growing != null) growing.cancel();
        float to = focused ? GROWN : 1f;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            size(to);
            return;
        }
        growing = ValueAnimator.ofFloat(getScaleX(), to);
        growing.setDuration(GROW_MS);
        growing.setInterpolator(Motion.EASE);
        growing.addUpdateListener(a -> size((float) a.getAnimatedValue()));
        growing.start();
    }

    private void size(float scale) {
        setScaleX(scale);
        setScaleY(scale);
    }

    /** How much darker it is right now (for tests). */
    float dim() {
        return dim;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (dim > 0f) {
            shade.setColor(Scene.alpha(0xFF000000, dim));
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, shade);
        }
    }

    private static ViewOutlineProvider rounded(float radius) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        };
    }
}
