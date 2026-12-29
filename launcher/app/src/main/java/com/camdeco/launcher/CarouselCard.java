package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * One app in the carousel: flat in the app's colour with its logo, its corners round. It's laid out as large
 * as the middle card and scaled down by the carousel; away from the middle it's darker. As it's chosen a glint runs
 * through it.
 */
final class CarouselCard extends View {
    /** The logo's size on the middle card: the Apps page's sizes, as much larger as the card is. */
    private static final float LOGO_GAIN = 1.75f;
    private static final float GLINT_WIDTH = 0.24f, GLINT_SKEW = -0.32f;

    final AppEntry app;
    private final int colour;
    private final Drawable logo;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private float radius;
    private final Paint glintPaint = new Paint();
    private ValueAnimator glinting;
    private float dark;
    /** How far the glint has gone, 0 to 1; 1 is gone. */
    private float glint = 1f;

    CarouselCard(Context context, AppEntry app) {
        super(context);
        this.app = app;
        colour = CardAdapter.cardColour(app.colour);
        logo = AppRepository.copy(app.logo);
        if (logo != null && app.logoKind != AppEntry.LOGO_ICON) logo.setTint(CardAdapter.logoColour(colour));
        fill.setColor(colour);
        setOutlineProvider(null);
    }

    int colour() {
        return colour;
    }

    /** So fading it costs no picture of its own first: its logo and colour fade together well enough. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    /** How much darker than its own colour it is, 0 to 1. */
    void setDark(float amount) {
        if (Math.abs(amount - dark) < 0.003f) return;
        dark = amount;
        fill.setColor(Scene.mix(colour, Color.BLACK, amount));
        invalidate();
    }

    /** Its corners, before it's scaled (px). */
    void setRound(float to) {
        if (Math.abs(to - radius) < 0.5f) return;
        radius = to;
        invalidate();
    }

    float dark() {
        return dark;
    }

    void glint() {
        if (glinting != null) glinting.cancel();
        glinting = ValueAnimator.ofFloat(0f, 1f);
        glinting.setDuration(Motion.GLINT_MS);
        glinting.setInterpolator(Motion.EASE);
        glinting.addUpdateListener(a -> {
            glint = (float) a.getAnimatedValue();
            invalidate();
        });
        glinting.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (logo != null) {
            int size = Math.round(CardAdapter.LOGO_DP[app.logoKind] * LOGO_GAIN * getResources().getDisplayMetrics().density);
            // fitted into the square, keeping its shape
            float iw = Math.max(1, logo.getIntrinsicWidth()), ih = Math.max(1, logo.getIntrinsicHeight());
            float scale = size / Math.max(iw, ih);
            int lw = Math.round(iw * scale), lh = Math.round(ih * scale);
            int x = (w - lw) / 2, y = (h - lh) / 2;
            logo.setBounds(x, y, x + lw, y + lh);
        }
        float band = w * GLINT_WIDTH;
        glintPaint.setShader(new LinearGradient(0, 0, band, 0, new int[]{0x00FFFFFF, 0x4DFFFFFF, 0x00FFFFFF}, null,
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawRoundRect(0, 0, w, h, radius, radius, fill);
        if (logo != null) {
            logo.setAlpha(Math.round(255 * (1f - 0.28f * Math.min(1f, dark / 0.42f))));
            logo.draw(canvas);
        }
        if (glint >= 1f) return;
        float band = w * GLINT_WIDTH;
        canvas.save();
        shape.rewind();
        shape.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        canvas.clipPath(shape);
        canvas.translate(band * (-1.6f + 6.2f * glint), 0);
        canvas.skew(GLINT_SKEW, 0);
        glintPaint.setAlpha(Math.round(255 * (1f - glint)));
        canvas.drawRect(0, 0, band, h, glintPaint);
        canvas.restore();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (glinting != null) glinting.cancel();
        super.onDetachedFromWindow();
    }
}
