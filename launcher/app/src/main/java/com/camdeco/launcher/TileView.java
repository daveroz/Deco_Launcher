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
 * A tile that is always 16:9, in its app's own colour with its logo, square, with no line round it (see CardAdapter).
 * With the remote's focus it's in its full colour; without it, darker. (Until 5.1 the focused one wore a white frame.)
 */
public class TileView extends FrameLayout {
    private final float radius;
    /** How much darker a card without the remote's focus is: black over it, as the light show behind would show through. */
    static final float DIM = 0.42f;
    private static final long DIM_MS = 150;
    private final Paint shade = new Paint();
    private float dim = DIM;
    private ValueAnimator dimming;

    public TileView(Context context, AttributeSet attrs) {
        super(context, attrs);
        radius = context.getResources().getDimension(R.dimen.card_radius);
        setOutlineProvider(rounded(radius)); // its shape (square in Nova)
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
    }

    /** Full colour with the remote's focus, a little darker without it. */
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

    /** How much darker it is right now (for tests). */
    float dim() {
        return dim;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (dim > 0f) { // a rectangle, as nothing clips the card's drawing to it
            shade.setColor(Scene.alpha(0xFF000000, dim));
            canvas.drawRect(0, 0, getWidth(), getHeight(), shade);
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
