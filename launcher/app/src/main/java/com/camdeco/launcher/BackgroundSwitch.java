package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

/**
 * The switch at the top left, between the light show and the album's photos: a flat bar as the tabs', a picture for
 * each, and a lighter square that glides to the one that's on. OK changes it. With the remote on it the square is
 * lightest, as on the Apps page's filter: no line round it.
 */
public class BackgroundSwitch extends View {
    private final Paint thumb = new Paint();
    private final Drawable frame, lights, photo;
    private final float density;
    private boolean photos;
    /** Where the square is: 0 on the light show, 1 on the photos. */
    private float at;
    private ValueAnimator gliding;

    public BackgroundSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        frame = new Glass.Card(context, 0, false);
        lights = context.getDrawable(R.drawable.ic_lights).mutate();
        photo = context.getDrawable(R.drawable.ic_photo).mutate();
        setDefaultFocusHighlightEnabled(false);
        setFocusable(true);
        describe();
    }

    void setPhotos(boolean on, boolean glide) {
        if (photos == on) return;
        photos = on;
        describe();
        if (gliding != null) gliding.cancel();
        gliding = ValueAnimator.ofFloat(at, on ? 1f : 0f);
        gliding.setDuration(glide ? Motion.GLIDE_MS : 0);
        gliding.setInterpolator(Motion.EASE);
        gliding.addUpdateListener(a -> {
            at = (float) a.getAnimatedValue();
            invalidate();
        });
        gliding.start();
    }

    boolean photos() {
        return photos;
    }

    private void describe() {
        setContentDescription(getContext().getString(R.string.option_background,
                getContext().getString(photos ? R.string.background_album : R.string.background_lights)));
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect from) {
        super.onFocusChanged(focused, direction, from);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float room = 4 * density, each = (w - 2 * room) / 2;
        frame.setBounds(0, 0, w, h);
        frame.draw(canvas);
        thumb.setColor(isFocused() ? Glass.FILL : Glass.PICKED);
        float left = room + at * each;
        canvas.drawRect(left, room, left + each, h - room, thumb);
        icon(canvas, lights, room + each / 2, 1f - at);
        icon(canvas, photo, room + each * 1.5f, at);
    }

    private void icon(Canvas canvas, Drawable icon, float x, float on) {
        int half = Math.round(9 * density), y = getHeight() / 2, mid = Math.round(x);
        icon.setBounds(mid - half, y - half, mid + half, y + half);
        icon.setTint(Scene.mix(Glass.OFF, Glass.ON, on));
        icon.draw(canvas);
    }
}
