package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/** The music card: near black, its corners round as those of the app's card under it, and nothing on it reaching past them. */
public class RoundCard extends FrameLayout {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private float radius;

    public RoundCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        fill.setColor(Glass.CARD);
        setOutlineProvider(null);
        setWillNotDraw(false);
    }

    /** Its corners, before it's scaled (px). */
    void setRound(float to) {
        if (Math.abs(to - radius) < 0.5f) return;
        radius = to;
        shaped();
        invalidate();
    }

    float round() {
        return radius;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        shaped();
    }

    private void shaped() {
        shape.rewind();
        shape.addRoundRect(0, 0, getWidth(), getHeight(), radius, radius, Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, fill);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        canvas.save();
        canvas.clipPath(shape);
        super.dispatchDraw(canvas);
        canvas.restore();
    }
}
