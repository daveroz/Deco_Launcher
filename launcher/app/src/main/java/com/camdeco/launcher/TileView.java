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
 * The one shown beside the grid is in its full colour, the others darker, and where the remote is it has a light edge. Its size
 * never changes.
 */
public class TileView extends FrameLayout {
    private final float radius;
    /** How much darker the others are: black over it, as the light show behind would show through. */
    static final float DIM = 0.42f;
    private static final long DIM_MS = 150;
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float dim = DIM;
    private ValueAnimator dimming;

    public TileView(Context context, AttributeSet attrs) {
        super(context, attrs);
        radius = context.getResources().getDimension(R.dimen.card_radius);
        setOutlineProvider(rounded(radius));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(3 * context.getResources().getDisplayMetrics().density);
        edge.setColor(Glass.ACCENT);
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
        invalidate();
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
        if (isFocused()) {
            float in = edge.getStrokeWidth() / 2;
            canvas.drawRoundRect(in, in, getWidth() - in, getHeight() - in, radius - in, radius - in, edge);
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
