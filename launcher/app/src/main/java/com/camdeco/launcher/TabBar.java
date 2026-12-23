package com.camdeco.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The tab bar at the top, in Nova (the Nova_Visuals repository): a flat #111 bar with a 1.5 dp #333 line round it
 * (its background, {@link Glass.Card}). The chosen tab's word is ink and Bold, the others label grey and Medium; no
 * line rests under it. Changing tab, a light glides along the bar's foot, the line facing the page, from the old tab
 * to the new one ({@link #glide}): white, clay at its middle, fading at its ends, as along the top line of Nova's
 * phone tab bar ({@code GlassBar}).
 * <p>
 * When focus comes up from the cards it always lands on the current tab, not on whichever tab happens to be closest,
 * so it never switches pages by accident. The pages change only on OK, so passing a tab changes nothing.
 * <p>
 * The player comes first in the bar and comes and goes; the bar's frame glides to its new width, and what stays in it
 * glides along ({@link #onSizeChanged}).
 */
public class TabBar extends LinearLayout {
    /** How long the light takes from the old tab to the new one: in over the first 15%, across by 70%, out by the end. */
    static final long GLIDE_MS = 900;

    private View selectedTab;
    private final Paint glidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator gliding;
    /**
     * The light: the tabs it goes between, how far along it is and how bright (0 to 1). Where that is on the bar is
     * worked out as it's drawn: the player can leave the bar, or come back, with the same press, and the tabs move.
     */
    private View glideFrom, glideTo;
    private float glideMove, glideAlpha;
    private Typeface medium, bold;
    /** The bar's own card, drawn between these edges (px) while its width changes. */
    private Drawable frame;
    private float frameLeft, frameRight;
    private ValueAnimator widening;

    public TabBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
    }

    void setFrame(Drawable card) {
        frame = card;
        invalidate();
    }

    /** The bar is centred, so it grows and shrinks on both sides: its frame and its controls glide from where they were. */
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (widening != null) widening.cancel();
        if (oldw == 0 || oldw == w || !isShown()) {
            spread(0f, w);
            return;
        }
        float half = (oldw - w) / 2f;
        widening = ValueAnimator.ofFloat(half, 0f);
        widening.setDuration(Motion.GLIDE_MS);
        widening.setInterpolator(Motion.EASE);
        widening.addUpdateListener(a -> spread((float) a.getAnimatedValue(), w));
        spread(half, w);
        widening.start();
    }

    private void spread(float half, int w) {
        frameLeft = -half;
        frameRight = w + half;
        // the tabs are at the bar's right end, whatever its width
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setTranslationX(half);
        invalidate();
    }

    void setSelectedTab(View tab) {
        View old = selectedTab;
        selectedTab = tab;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            boolean chosen = child == tab;
            child.setSelected(chosen);
            if (child instanceof TextView) weigh((TextView) child, chosen);
        }
        if (old != null && old != tab) glide(old, tab);
    }

    /** The chosen tab's word in Bold, the others in Medium (Futura 100's Text Medium). */
    private void weigh(TextView tab, boolean chosen) {
        if (medium == null) {
            Typeface family = tab.getTypeface();
            medium = Typeface.create(family, Typeface.NORMAL);
            bold = Typeface.create(family, Typeface.BOLD);
        }
        tab.setTypeface(chosen ? bold : medium);
    }

    /** The light gliding along the bar's foot from tab {@code from} to tab {@code to}, {@link #GLIDE_MS} in all. */
    private void glide(View from, View to) {
        if (gliding != null) gliding.cancel();
        if (!isLaidOut() || from.getWidth() == 0 || to.getWidth() == 0) return;
        glideFrom = from;
        glideTo = to;
        gliding = ValueAnimator.ofFloat(0f, 1f);
        gliding.setDuration(GLIDE_MS);
        gliding.setInterpolator(new AccelerateDecelerateInterpolator());
        gliding.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            glideMove = Math.min(1f, t / 0.7f);
            glideAlpha = t < 0.15f ? t / 0.15f : t > 0.7f ? 1f - (t - 0.7f) / 0.3f : 1f;
            invalidate();
        });
        gliding.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                glideAlpha = 0;
                invalidate();
            }
        });
        gliding.start();
    }

    /** The light's left edge now (px), between the two tabs wherever they are. */
    float glideLeft() {
        float from = glideFrom.getLeft() + glideFrom.getTranslationX(), to = glideTo.getLeft() + glideTo.getTranslationX();
        return from + (to - from) * glideMove;
    }

    /** Its right edge. */
    float glideRight() {
        float from = glideFrom.getRight() + glideFrom.getTranslationX(), to = glideTo.getRight() + glideTo.getTranslationX();
        return from + (to - from) * glideMove;
    }

    /** How bright the gliding light is now (for tests): 0 when it isn't running. */
    float glideForTests() {
        return glideAlpha;
    }

    /** The light's animation, or null before the first change (for tests, to step it). */
    ValueAnimator glidingForTests() {
        return gliding;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (gliding != null) gliding.cancel();
        if (widening != null) widening.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (frame != null) {
            frame.setBounds(Math.round(frameLeft), 0, Math.round(frameRight), getHeight());
            frame.draw(canvas);
        }
        if (glideAlpha <= 0) return;
        float glideLeft = glideLeft(), glideRight = glideRight();
        if (glideRight <= glideLeft) return;
        // along the bar's foot, 3 dp high
        float line = Math.max(1f, Math.round(1.5f * getResources().getDisplayMetrics().density));
        float h = getHeight();
        glidePaint.setShader(new LinearGradient(glideLeft, 0, glideRight, 0,
                new int[]{0x00FFFFFF, 0xFFFFFFFF, Glass.CLAY, 0xFFFFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.3f, 0.5f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        glidePaint.setAlpha(Math.round(255 * glideAlpha));
        canvas.drawRect(Math.max(glideLeft, frameLeft), h - 2 * line, Math.min(glideRight, frameRight), h, glidePaint);
    }

    /** The controls stay inside the bar's frame while it glides. */
    @Override
    protected void dispatchDraw(Canvas canvas) {
        canvas.save();
        canvas.clipRect(frameLeft, 0, frameRight, getHeight());
        super.dispatchDraw(canvas);
        canvas.restore();
    }

    @Override
    public void addFocusables(ArrayList<View> views, int direction, int focusableMode) {
        if (!hasFocus() && selectedTab != null && selectedTab.getVisibility() == VISIBLE
                && direction != FOCUS_FORWARD && direction != FOCUS_BACKWARD) {
            views.add(selectedTab);
            return;
        }
        super.addFocusables(views, direction, focusableMode);
    }
}
