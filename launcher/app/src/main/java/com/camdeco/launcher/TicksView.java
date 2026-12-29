package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * Where you are among the apps: a line of ticks under its name, one an app, with a wider space between the TV's
 * apps and the phone's. The light on the current one glides along to the next.
 */
public class TicksView extends View {
    private final float density;
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG), light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int count, firstPart;
    private float at;
    private ValueAnimator gliding;

    public TicksView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        tick.setColor(context.getColor(R.color.hairline_strong));
        light.setColor(context.getColor(R.color.accent));
    }

    /** {@code count} ticks, the first {@code firstPart} of them (the TV's apps) set apart from the rest. */
    void setCount(int count, int firstPart) {
        this.count = count;
        this.firstPart = firstPart;
        invalidate();
    }

    void moveTo(int index, boolean glide) {
        if (gliding != null) gliding.cancel();
        if (!glide) {
            at = index;
            invalidate();
            return;
        }
        gliding = ValueAnimator.ofFloat(at, index);
        gliding.setDuration(Motion.GLIDE_MS);
        gliding.setInterpolator(Motion.EASE);
        gliding.addUpdateListener(a -> {
            at = (float) a.getAnimatedValue();
            invalidate();
        });
        gliding.start();
    }

    float at() {
        return at;
    }

    private boolean parted() {
        return firstPart > 0 && firstPart < count;
    }

    private float space() {
        return (count > 60 ? 1 : 4) * density;
    }

    private float width() {
        return Math.max(1f, (getWidth() - (count - 1) * space() - (parted() ? 8 * density : 0)) / count);
    }

    private float left(int index) {
        return index * (width() + space()) + (parted() && index >= firstPart ? 8 * density : 0);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (count < 2) return;
        float w = width(), h = getHeight();
        for (int i = 0; i < count; i++) canvas.drawRoundRect(left(i), 0, left(i) + w, h, h / 2, h / 2, tick);
        int from = Math.max(0, Math.min(count - 1, (int) Math.floor(at))), to = Math.min(count - 1, from + 1);
        float x = left(from) + (left(to) - left(from)) * (at - from);
        canvas.drawRoundRect(x, 0, x + w, h, h / 2, h / 2, light);
    }
}
