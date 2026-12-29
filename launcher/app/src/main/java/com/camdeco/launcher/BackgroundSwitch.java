package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;

/**
 * The switch at the top left, between the light and the album's photos: a card with a picture for each and a lighter ground
 * that glides to the one that's on. The remote's left and right move it; from the photos right goes on to the tabs. OK shows
 * what there is to choose for the one that's on: a light show, or the albums.
 */
public class BackgroundSwitch extends View {
    interface Listener {
        /** Moved to the photos, or to the light. False if it can't: the remote goes on to what's beside it. */
        boolean onMoved(boolean toPhotos);
    }

    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final Drawable frame, lights, photo;
    private final float density, end, inner;
    private Listener listener;
    private boolean photos;
    /** Where the lighter ground is: 0 on the light, 1 on the photos. */
    private float at;
    private ValueAnimator gliding;

    public BackgroundSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        end = context.getResources().getDimension(R.dimen.group_radius);
        inner = context.getResources().getDimension(R.dimen.inner_radius);
        frame = new Glass.Card(context);
        lights = context.getDrawable(R.drawable.ic_lights).mutate();
        photo = context.getDrawable(R.drawable.ic_photo).mutate();
        setDefaultFocusHighlightEnabled(false);
        setFocusable(true);
        describe();
    }

    void setListener(Listener to) {
        listener = to;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean right = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!right && keyCode != KeyEvent.KEYCODE_DPAD_LEFT) return super.onKeyDown(keyCode, event);
        if (event.getRepeatCount() > 0) return true; // held, it moves once
        if (right == photos) return !right; // at its end already: nothing is further left, the tabs are at the right
        return listener == null || listener.onMoved(right);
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
        float room = 4 * density, each = (w - 3 * room) / 2, left = room + at * (each + room);
        frame.setBounds(0, 0, w, h);
        frame.draw(canvas);
        // Rounder at the card's end it's nearer to.
        float l = end + (inner - end) * at, r = inner + (end - inner) * at;
        shape.rewind();
        shape.addRoundRect(left, room, left + each, h - room, new float[]{l, l, r, r, r, r, l, l}, Path.Direction.CW);
        thumb.setColor(isFocused() ? Glass.FILL : Glass.PICKED);
        canvas.drawPath(shape, thumb);
        icon(canvas, lights, room + each / 2, 1f - at);
        icon(canvas, photo, 2 * room + each * 1.5f, at);
    }

    private void icon(Canvas canvas, Drawable icon, float x, float on) {
        int half = Math.round(10 * density), y = getHeight() / 2, mid = Math.round(x);
        icon.setBounds(mid - half, y - half, mid + half, y + half);
        icon.setTint(Scene.mix(Glass.OFF, Glass.ON, on));
        icon.draw(canvas);
    }
}
