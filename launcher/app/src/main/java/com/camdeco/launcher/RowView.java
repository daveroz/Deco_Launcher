package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.TextView;

/** A row of a menu: what it is at the left and, if there's one, what it's set to at the right. */
public class RowView extends TextView {
    private String value = "";

    public RowView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setValue(String text) {
        value = text;
        setContentDescription(getText() + ", " + text);
        invalidate();
    }

    /** What it's set to, or nothing. */
    String value() {
        return value;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (value.isEmpty()) return;
        Paint paint = getPaint();
        int was = paint.getColor();
        paint.setColor(isFocused() ? Glass.ON : Glass.OFF);
        boolean turned = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        canvas.drawText(value, turned ? getPaddingLeft() : getWidth() - getPaddingRight() - paint.measureText(value), getBaseline(), paint);
        paint.setColor(was);
    }
}
