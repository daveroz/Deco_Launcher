package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * A photo over the whole screen, behind both pages, in place of the light show: a new one fades in over the last. It's
 * darkened only at the top, for the clock, and at the foot, for the cards and their words, and all over behind Apps.
 * Between changes it draws nothing at all.
 */
public class PhotoView extends View {
    static final long FADE_MS = 1600;
    /** How much darker it is behind the Apps page. */
    private static final float APPS = 0.5f;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG), top = new Paint(Paint.DITHER_FLAG),
            bottom = new Paint(Paint.DITHER_FLAG);
    private float head, foot;
    private final Rect from = new Rect(), to = new Rect();
    private Bitmap photo, last;
    private float fade = 1f, dimmed;
    private ValueAnimator fading, dimming;

    public PhotoView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    boolean hasPhoto() {
        return photo != null;
    }

    Bitmap photo() {
        return photo;
    }

    void show(Bitmap next) {
        if (fading != null) fading.cancel();
        last = photo;
        photo = next;
        if (last == null) { // the first: the light show fades off it
            fade = 1f;
            invalidate();
            return;
        }
        fade = 0f;
        fading = ValueAnimator.ofFloat(0f, 1f);
        fading.setDuration(FADE_MS);
        fading.addUpdateListener(a -> {
            fade = (float) a.getAnimatedValue();
            if (fade >= 1f) last = null;
            invalidate();
        });
        fading.start();
    }

    /** No photo: the album is gone. */
    void clear() {
        if (fading != null) fading.cancel();
        photo = last = null;
        invalidate();
    }

    void setBehindApps(boolean apps) {
        if (dimming != null) dimming.cancel();
        dimming = ValueAnimator.ofFloat(dimmed, apps ? 1f : 0f);
        dimming.setDuration(Motion.FADE_MS);
        dimming.addUpdateListener(a -> {
            dimmed = (float) a.getAnimatedValue();
            invalidate();
        });
        dimming.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float d = getResources().getDisplayMetrics().density;
        // From the top edge down, just past the clock, easing off so it has no edge of its own.
        head = 104 * d;
        top.setShader(new LinearGradient(0, 0, 0, head, new int[]{0x99000000, 0x80000000, 0x4D000000, 0x1A000000, 0},
                new float[]{0f, 0.3f, 0.6f, 0.83f, 1f}, Shader.TileMode.CLAMP));
        // Behind the words over the row of cards, and the row. The photo between is as it was taken.
        foot = h - 236 * d;
        bottom.setShader(new LinearGradient(0, foot, 0, h, new int[]{0, 0x33000000, 0x99000000, 0xCC000000},
                new float[]{0f, 0.2f, 0.45f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (photo == null) return;
        if (last != null) draw(canvas, last, 1f);
        draw(canvas, photo, fade);
        canvas.drawRect(0, 0, getWidth(), head, top);
        canvas.drawRect(0, foot, getWidth(), getHeight(), bottom);
        if (dimmed > 0) canvas.drawColor(Scene.alpha(0xFF000000, APPS * dimmed));
    }

    /** Fills the screen, losing as much at each side as it must. */
    private void draw(Canvas canvas, Bitmap b, float alpha) {
        int w = getWidth(), h = getHeight();
        float scale = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        int wide = Math.round(w / scale), high = Math.round(h / scale);
        int x = (b.getWidth() - wide) / 2, y = (b.getHeight() - high) / 2;
        from.set(x, y, x + wide, y + high);
        to.set(0, 0, w, h);
        paint.setAlpha(Math.round(255 * alpha));
        canvas.drawBitmap(b, from, to, paint);
    }
}
