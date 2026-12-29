package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * A photo over the whole screen, behind both pages, in place of the silk: a new one fades in over the last. It's
 * darkened only at the top, for the clock, and at the foot, for the cards and their words, and all over behind Apps.
 * A photo comes very slightly closer, evenly, all the time it stays.
 */
public class PhotoView extends View {
    static final long FADE_MS = 1600;
    /** How much closer a photo comes while it stays; and at most, if the next is late. */
    private static final float ZOOM = 0.07f, ZOOM_MOST = 1.1f;
    /** How far (pixels) a photo's edge moves between drawings: too little to see as steps. */
    private static final float SLIVER = 0.05f;
    /** How much darker it is behind the Apps page. */
    private static final float APPS = 0.5f;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG), top = new Paint(Paint.DITHER_FLAG),
            bottom = new Paint(Paint.DITHER_FLAG);
    private float head, foot;
    private final Rect from = new Rect(), to = new Rect();
    private Bitmap photo, last;
    private float fade = 1f, dimmed, zoom = 1f, lastZoom = 1f;
    /** How much closer photos come each millisecond, and when they last did. */
    private float pace;
    private long movedAt;
    private final Runnable step = this::step;
    /** How far the shade behind the words and the cards has gone: 1 when they're away. */
    private float bare;
    private ValueAnimator fading, dimming, baring;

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
        advance();
        last = photo;
        lastZoom = zoom;
        photo = next;
        zoom = 1f;
        step();
        if (last == null) { // the first: the silk fades off it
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

    /** Photos come closer at an even pace from now on, by {@link #ZOOM} over the time each one stays. */
    void zoomOver(long stayMs) {
        advance();
        pace = ValueAnimator.areAnimatorsEnabled() ? ZOOM / stayMs : 0f;
        step();
    }

    /** Stays as close as it is: nobody's looking. */
    void stopZoom() {
        advance();
        pace = 0f;
        removeCallbacks(step);
    }

    /** As close as they should be by now, the last photo too while it's still fading. */
    private void advance() {
        long now = SystemClock.uptimeMillis();
        float more = pace * (now - movedAt);
        movedAt = now;
        zoom = Math.min(ZOOM_MOST, zoom + more);
        lastZoom += more;
    }

    /** Moves on, and again once it would have moved by a sliver of a pixel: a long stay needs hardly any drawing. */
    private void step() {
        removeCallbacks(step);
        if (photo == null || pace == 0f || getWidth() == 0) return;
        advance();
        invalidate();
        if (zoom < ZOOM_MOST) postOnAnimationDelayed(step, (long) (SLIVER / (pace * getWidth() / 2f)));
    }

    float zoom() {
        return zoom;
    }

    /** No photo: the album is gone. */
    void clear() {
        removeCallbacks(step);
        zoom = 1f;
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

    /** Nothing at the foot of the screen to darken it for, or the cards are back. */
    void setBare(boolean on) {
        if (baring != null) baring.cancel();
        baring = ValueAnimator.ofFloat(bare, on ? 1f : 0f);
        baring.setDuration(Motion.LAYOUT_MS);
        baring.addUpdateListener(a -> {
            bare = (float) a.getAnimatedValue();
            bottom.setAlpha(Math.round(255 * (1f - bare)));
            invalidate();
        });
        baring.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        post(step);
        float d = getResources().getDisplayMetrics().density;
        // From the top edge down, just past the clock and the photo's album and day under it, easing off so it has no edge of its own.
        head = 150 * d;
        top.setShader(new LinearGradient(0, 0, 0, head, new int[]{0x8C000000, 0x7A000000, 0x52000000, 0x26000000, 0x0A000000, 0},
                new float[]{0f, 0.2f, 0.45f, 0.68f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        // Behind the words over the row of cards, and the row. The photo between is as it was taken.
        foot = h - 220 * d;
        bottom.setShader(new LinearGradient(0, foot, 0, h, new int[]{0, 0x33000000, 0x99000000, 0xCC000000},
                new float[]{0f, 0.2f, 0.45f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(step);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (photo == null) return;
        if (last != null) draw(canvas, last, 1f, lastZoom);
        draw(canvas, photo, fade, zoom);
        canvas.drawRect(0, 0, getWidth(), head, top);
        if (bare < 1f) canvas.drawRect(0, foot, getWidth(), getHeight(), bottom);
        if (dimmed > 0) canvas.drawColor(Scene.alpha(0xFF000000, APPS * dimmed));
    }

    /** Fills the screen, losing as much at each side as it must. */
    private void draw(Canvas canvas, Bitmap b, float alpha, float closer) {
        int w = getWidth(), h = getHeight();
        float scale = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        int wide = Math.round(w / scale), high = Math.round(h / scale);
        int x = (b.getWidth() - wide) / 2, y = (b.getHeight() - high) / 2;
        from.set(x, y, x + wide, y + high);
        to.set(0, 0, w, h);
        paint.setAlpha(Math.round(255 * alpha));
        canvas.save();
        canvas.scale(closer, closer, w / 2f, h / 2f);
        canvas.drawBitmap(b, from, to, paint);
        canvas.restore();
    }
}
