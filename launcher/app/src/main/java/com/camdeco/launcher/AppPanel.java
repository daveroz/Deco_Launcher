package com.camdeco.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The app chosen in the Apps page's grid, large beside it: its colour and logo, its name (and that it's being moved), and everything there is to do
 * with it. Its colour fades over to the next app's and its logo and words roll up. The remote comes here by going left
 * from the grid, onto Open; the way up to the filter and down from it never leads here.
 */
public class AppPanel extends LinearLayout {
    /** The logo, as much larger than on Home's middle card's as the picture is taller than the grid's. */
    private static final float LOGO_GAIN = 1.6f;
    private final ArgbEvaluator blend = new ArgbEvaluator();
    private View picture;
    private ImageView logo;
    private TextView name, kind;
    private AppEntry app;
    private int colour;
    private ValueAnimator colouring;

    public AppPanel(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        picture = findViewById(R.id.panel_picture);
        logo = findViewById(R.id.panel_logo);
        name = findViewById(R.id.panel_name);
        kind = findViewById(R.id.panel_kind);
        setBackground(new Glass.Card(getContext()));
    }

    /** The app it shows, or null. */
    AppEntry app() {
        return app;
    }

    /** Shows this app, with this under its name; {@code gliding} from the one before it. */
    void show(AppEntry next, String words, boolean gliding) {
        boolean same = app != null && next != null && app.packageName.equals(next.packageName);
        boolean changed = app != next;
        app = next;
        setVisibility(next == null ? INVISIBLE : VISIBLE);
        if (next == null) return;
        kind.setText(words);
        kind.setVisibility(words == null ? GONE : VISIBLE);
        if (!changed) return;
        name.setText(next.label);
        int to = CardAdapter.cardColour(next.colour);
        logo.setImageDrawable(AppRepository.copy(next.logo));
        logo.setImageTintList(next.logoKind == AppEntry.LOGO_ICON ? null : ColorStateList.valueOf(CardAdapter.logoColour(to)));
        int size = Math.round(getResources().getDisplayMetrics().density * CardAdapter.LOGO_DP[next.logoKind] * LOGO_GAIN);
        ViewGroup.LayoutParams lp = logo.getLayoutParams();
        if (lp.width != size) {
            lp.width = lp.height = size;
            logo.setLayoutParams(lp);
        }
        if (colouring != null) colouring.cancel();
        if (same || !gliding || !ValueAnimator.areAnimatorsEnabled()) {
            paint(to);
            return;
        }
        int from = colour;
        colouring = ValueAnimator.ofFloat(0f, 1f);
        colouring.setDuration(Motion.FADE_MS);
        colouring.setInterpolator(Motion.EASE);
        colouring.addUpdateListener(a -> paint((int) blend.evaluate((float) a.getAnimatedValue(), from, to)));
        colouring.start();
        Motion.roll(logo, 0);
        Motion.roll(name, 0);
        Motion.roll(kind, Motion.STEP_MS);
    }

    private void paint(int now) {
        colour = now;
        picture.setBackground(Glass.ground(getContext(), now, Glass.START_TOP | Glass.END_TOP));
    }

    /** The picture's colour now (for tests). */
    int colour() {
        return colour;
    }

    @Override
    public void addFocusables(ArrayList<View> views, int direction, int focusableMode) {
        if (!hasFocus() && direction != FOCUS_FORWARD && direction != FOCUS_BACKWARD) {
            boolean toward = direction == (getLayoutDirection() == LAYOUT_DIRECTION_RTL ? FOCUS_RIGHT : FOCUS_LEFT);
            View open = findViewById(R.id.panel_open);
            if (toward && isShown()) views.add(open);
            return;
        }
        super.addFocusables(views, direction, focusableMode);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (colouring != null) colouring.cancel();
        super.onDetachedFromWindow();
    }
}
