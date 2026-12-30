package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The top bar's middle: what's playing, a group of its own that comes and goes, and beside it the pages, the store and the
 * settings on a card ({@link Glass.Card}). The chosen tab is on a lighter ground, which glides to the next one
 * ({@link #glide}) and its word is bold; each tab is as wide as its word is in bold, so the weight moves nothing.
 * <p>
 * When focus comes up from the cards it always lands on the current tab, not on whichever tab happens to be closest,
 * so it never switches pages by accident. The pages change only on OK, so passing a tab changes nothing.
 * <p>
 * The bar is centred, so everything moves when the player comes or goes: it all glides along ({@link #onSizeChanged}).
 */
public class TabBar extends LinearLayout {
    private View selectedTab;
    private final Paint pickedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final float end, inner;
    private ValueAnimator gliding;
    /**
     * The lighter ground: the tabs it goes between and how far along it is, 0 to 1. Where that is on the bar is worked out as
     * it's drawn: the player can leave the bar, or come back, with the same press, and the tabs move.
     */
    private View glideFrom, glideTo;
    private float glideMove = 1f;
    /** The pages' card, and the bar's edges (px) while its width changes. */
    private Drawable frame;
    private float frameLeft, frameRight;
    private ValueAnimator widening;

    public TabBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        end = context.getResources().getDimension(R.dimen.group_radius);
        inner = context.getResources().getDimension(R.dimen.inner_radius);
        pickedPaint.setColor(Glass.PICKED);
        setWillNotDraw(false);
    }

    /** Room for each word in bold, whether it's chosen or not. */
    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        for (int i = 0; i < getChildCount(); i++) {
            if (!(getChildAt(i) instanceof TextView)) continue;
            TextView word = (TextView) getChildAt(i);
            TextPaint bold = new TextPaint(word.getPaint());
            bold.setTypeface(Typeface.create(word.getTypeface(), Typeface.BOLD));
            String says = word.getText().toString().toUpperCase(getResources().getConfiguration().getLocales().get(0));
            word.setMinWidth((int) Math.ceil(bold.measureText(says)) + word.getPaddingStart() + word.getPaddingEnd());
        }
    }

    /** What's chosen is Demibold (the family's bold, res/font/futura.xml), the others Medium. */
    static void chosen(View view, boolean on) {
        view.setSelected(on);
        if (!(view instanceof TextView)) return;
        TextView word = (TextView) view;
        word.setTypeface(Typeface.create(word.getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL));
    }

    void setFrame(Drawable card) {
        frame = card;
        invalidate();
    }

    /** The bar is centred, so it grows and shrinks on both sides: what's in it glides from where it was. */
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
        for (int i = 0; i < getChildCount(); i++) chosen(getChildAt(i), getChildAt(i) == tab);
        if (old == tab) return;
        glideFrom = old == null ? tab : old;
        glideTo = tab;
        glide(old != null);
    }

    private void glide(boolean moving) {
        if (gliding != null) gliding.cancel();
        glideMove = 1f;
        invalidate();
        if (!moving || !isLaidOut()) return;
        gliding = ValueAnimator.ofFloat(0f, 1f);
        gliding.setDuration(Motion.GLIDE_MS);
        gliding.setInterpolator(Motion.EASE);
        gliding.addUpdateListener(a -> {
            glideMove = (float) a.getAnimatedValue();
            invalidate();
        });
        gliding.start();
    }

    /** The lighter ground's left edge now (px), between the two tabs wherever they are. */
    float glideLeft() {
        float from = glideFrom.getLeft() + glideFrom.getTranslationX(), to = glideTo.getLeft() + glideTo.getTranslationX();
        return from + (to - from) * glideMove;
    }

    /** Its right edge. */
    float glideRight() {
        float from = glideFrom.getRight() + glideFrom.getTranslationX(), to = glideTo.getRight() + glideTo.getTranslationX();
        return from + (to - from) * glideMove;
    }

    /** How round its outer end is: it's the group's at the first tab, a key's anywhere else. */
    private float round(View tab) {
        return tab == getChildAt(1) ? end : inner;
    }

    /** Its animation, or null before the first change (for tests, to step it). */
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
        if (glideTo == null) return;
        // The pages' card: from the first of them, just after the player.
        View first = getChildAt(1);
        if (frame != null) {
            frame.setBounds(Math.round(first.getLeft() + first.getTranslationX()) - getPaddingLeft(), 0, Math.round(frameRight), getHeight());
            frame.draw(canvas);
        }
        float a = round(glideFrom) + (round(glideTo) - round(glideFrom)) * glideMove, b = inner;
        shape.rewind();
        shape.addRoundRect(glideLeft(), getPaddingTop(), glideRight(), getHeight() - getPaddingBottom(),
                new float[]{a, a, b, b, b, b, a, a}, Path.Direction.CW);
        canvas.drawPath(shape, pickedPaint);
    }

    /** Nothing reaches past the bar while it glides. */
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
