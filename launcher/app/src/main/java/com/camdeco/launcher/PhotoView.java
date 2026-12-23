package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * A photo over the whole screen, behind both pages, in place of the light show: a new one fades in over the last. It's
 * darkened so the words over it read, most at the foot of the screen and behind the Apps page. Between changes it
 * draws nothing at all.
 */
public class PhotoView extends View {
    static final long FADE_MS = 1600;
    /** How much darker it is behind the Apps page. */
    private static final float APPS = 0.35f;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG), shade = new Paint(Paint.DITHER_FLAG),
            corner = new Paint(Paint.DITHER_FLAG);
    private float reach;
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
        // The clock and the bar at the top, the cards in the middle, the words under them.
        shade.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x99000000, 0x33000000, 0x33000000, 0xA6000000, 0xCC000000},
                new float[]{0f, 0.24f, 0.52f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        // And round the clock, whose date is grey: a bright sky would hide it.
        float d = getResources().getDisplayMetrics().density;
        reach = 230 * d;
        corner.setShader(new RadialGradient(w - 70 * d, 45 * d, reach, new int[]{0xB3000000, 0x99000000, 0},
                new float[]{0f, 0.3f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (photo == null) return;
        if (last != null) draw(canvas, last, 1f);
        draw(canvas, photo, fade);
        canvas.drawRect(0, 0, getWidth(), getHeight(), shade);
        canvas.drawRect(getWidth() - 1.4f * reach, 0, getWidth(), 1.3f * reach, corner);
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
