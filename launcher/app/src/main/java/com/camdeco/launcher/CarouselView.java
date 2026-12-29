package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Home's apps, one large in the middle of the screen and the others stepping back at each side. Left and right move the
 * row; it goes round, so the last app is one press left of the first (with one or two apps it just stops). Every card's
 * place, size and shade follow from one number, how far the row has moved ({@link #position}), so a press while it's
 * still moving simply carries on from where it is.
 * <p>
 * The view itself holds the remote's focus, whichever app is in the middle: that app is its {@code tag_app}, and OK,
 * holding OK and Menu act on it. What's playing (or was) lies over its app's card ({@code music_card}) and moves with it.
 */
public class CarouselView extends FrameLayout {

    interface Listener {
        /** Another app came to the middle, moved by {@code direction} (1 right, -1 left, 0 put there without a press). */
        void onSelected(AppEntry app, int index, int direction);
    }

    /** The middle card's size, and by how far a card is from the middle: its middle's distance, its scale, how dark.
     * Between any two cards there are 12 dp. */
    private static final float CARD_W = 320f, CARD_H = 172f;
    private static final float[] AWAY = {0f, 244f, 381.6f, 487.2f, 571.2f};
    private static final float[] SCALE = {1f, 0.45f, 0.335f, 0.25f, 0.2f};
    private static final float[] DARK = {0f, 0.42f, 0.62f, 0.62f, 0.62f};
    /** The same over a photo: a row of small cards at the foot of the screen, this far under its middle. */
    private static final float[] LOW_AWAY = {0f, 146f, 272.4f, 398.8f, 560f};
    private static final float[] LOW_SCALE = {0.48f, 0.3575f, 0.3575f, 0.3575f, 0.3575f};
    private static final float[] LOW_DARK = {0f, 0.35f, 0.35f, 0.35f, 0.35f};
    private static final float LOW_DOWN = 188.7f;
    private static final int REACH = AWAY.length - 1;
    /** From this many apps the row goes round. */
    private static final int ROUND_FROM = 3;
    /** The neighbours' names come once the cards have nearly arrived. */
    private static final long NAMES_DELAY = 260;

    private final float density;
    private final List<CarouselCard> cards = new ArrayList<>();
    private Listener listener;
    private RoundCard music;
    private TextView nameBefore, nameAfter;
    private String musicPackage;
    /** Whether the music card is all there, over its app's own. */
    private boolean musicCovers;
    /** Where the row is, in cards; it isn't wrapped, so going round is just carrying on. */
    private float position;
    /** How far the row has gone from large in the middle (0) to small at the foot of the screen (1). */
    private float low;
    private boolean lowWanted;
    private ValueAnimator lowering;
    private View musicWords;
    private int target;
    private ValueAnimator moving, opening, entering;
    /** How far the middle card has opened out over the screen, 0 to 1. */
    private float opened;
    /** Milliseconds into the start-up, or -1 when it's over. */
    private float entered = -1f;

    public CarouselView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        setFocusable(true);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setDefaultFocusHighlightEnabled(false);
        setClipChildren(false);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        music = findViewById(R.id.music_card);
        musicWords = findViewById(R.id.music_words);
        nameBefore = findViewById(R.id.name_before);
        nameAfter = findViewById(R.id.name_after);
        nameBefore.setTranslationZ(-9 * density); // under the cards as they pass
        nameAfter.setTranslationZ(-9 * density);
    }

    void setListener(Listener l) {
        listener = l;
    }

    // ---- The apps ----

    /** Shows these apps, with {@code index} in the middle. */
    void submit(List<AppEntry> apps, int index) {
        if (moving != null) moving.cancel();
        for (CarouselCard card : cards) removeView(card);
        cards.clear();
        for (AppEntry app : apps) {
            CarouselCard card = new CarouselCard(getContext(), app);
            cards.add(card);
            addView(card, 0, new LayoutParams(Math.round(CARD_W * density), Math.round(CARD_H * density),
                    android.view.Gravity.CENTER));
        }
        if (cards.isEmpty()) {
            setFocusable(false);
            setTag(R.id.tag_app, null);
            setContentDescription(null);
            name(nameBefore, null);
            name(nameAfter, null);
            return;
        }
        setFocusable(true);
        target = Math.max(0, Math.min(index, cards.size() - 1));
        position = target;
        chosen(0);
    }

    int count() {
        return cards.size();
    }

    /** Which app is in the middle (or on its way there). */
    int index() {
        return cards.isEmpty() ? -1 : Math.floorMod(target, cards.size());
    }

    AppEntry selected() {
        return cards.isEmpty() ? null : cards.get(index()).app;
    }

    int indexOf(String packageName) {
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).app.packageName.equals(packageName)) return i;
        return -1;
    }

    List<AppEntry> apps() {
        List<AppEntry> list = new ArrayList<>();
        for (CarouselCard card : cards) list.add(card.app);
        return list;
    }

    CarouselCard card(int index) {
        return cards.get(index);
    }

    // ---- Over a photo ----

    /** The row goes small to the foot of the screen, out of the photo's way, or comes back large to the middle. */
    void setLow(boolean on, boolean glide) {
        if (lowWanted == on) return;
        lowWanted = on;
        if (lowering != null) lowering.cancel();
        lowering = ValueAnimator.ofFloat(low, on ? 1f : 0f);
        lowering.setDuration(glide ? Motion.LAYOUT_MS : 0);
        lowering.setInterpolator(Motion.EASE);
        lowering.addUpdateListener(a -> {
            low = (float) a.getAnimatedValue();
            musicWords.setAlpha(Math.max(0f, 1f - 2f * low)); // too small to read there
            place();
        });
        lowering.start();
        for (TextView name : new TextView[]{nameBefore, nameAfter}) {
            if (on) name.setVisibility(INVISIBLE);
            else if (name.getText().length() > 0) name(name, name.getText().toString());
        }
    }

    boolean isLow() {
        return lowWanted;
    }

    // ---- Moving ----

    private boolean round() {
        return cards.size() >= ROUND_FROM;
    }

    /** Moves the row one app along; false when there's nothing further that way. */
    boolean move(int direction) {
        if (cards.isEmpty() || opened > 0f) return false;
        int to = target + direction;
        if (!round() && (to < 0 || to >= cards.size())) return false;
        glideTo(to, direction);
        return true;
    }

    /** Brings an app to the middle, the short way round. */
    void select(int index) {
        if (index < 0 || index >= cards.size()) return;
        int by = index - index();
        if (round()) {
            int n = cards.size();
            by = Math.floorMod(by, n);
            if (by > n / 2) by -= n;
        }
        if (by != 0) glideTo(target + by, Integer.signum(by));
    }

    private void glideTo(int to, int direction) {
        target = to;
        if (moving != null) moving.cancel();
        moving = ValueAnimator.ofFloat(position, to);
        moving.setDuration(Motion.GLIDE_MS);
        moving.setInterpolator(Motion.EASE);
        moving.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            place();
        });
        moving.start();
        chosen(direction);
    }

    private void chosen(int direction) {
        int n = cards.size(), at = index();
        CarouselCard card = cards.get(at);
        setTag(R.id.tag_app, card.app);
        setContentDescription(card.app.label);
        name(nameBefore, round() || at > 0 ? cards.get(Math.floorMod(at - 1, n)).app.label : null);
        name(nameAfter, round() || at < n - 1 ? cards.get((at + 1) % n).app.label : null);
        place();
        if (direction != 0) card.glint();
        if (listener != null) listener.onSelected(card.app, at, direction);
    }

    private void name(TextView view, String label) {
        view.setText(label);
        view.setVisibility(label == null || lowWanted ? INVISIBLE : VISIBLE);
        Motion.roll(view, NAMES_DELAY);
    }

    /** How far a card is from the middle, in cards: left of it below 0. Round the row, the shorter way. */
    private float away(int index) {
        float d = index - position;
        if (!round()) return d;
        int n = cards.size();
        d = d % n;
        if (d > n / 2f) d -= n;
        if (d < -n / 2f) d += n;
        return d;
    }

    private float between(float[] by, float[] lowBy, float a) {
        int i = Math.min(REACH - 1, (int) a);
        float part = Math.min(1f, a - i), high = by[i] + (by[i + 1] - by[i]) * part;
        return high + (lowBy[i] + (lowBy[i + 1] - lowBy[i]) * part - high) * low;
    }

    private void place() {
        int n = cards.size();
        for (int i = 0; i < n; i++) {
            CarouselCard card = cards.get(i);
            float d = away(i), a = Math.abs(d);
            // Where a short row goes round, a card leaves one side and comes in at the other: unseen.
            float shown = !round() ? 1f : Math.max(0f, Math.min(1f, (n / 2f - a) * 2f));
            if (a >= REACH + 0.1f || shown == 0f) {
                card.setVisibility(INVISIBLE);
                continue;
            }
            card.setVisibility(VISIBLE);
            transform(card, d, shown);
            card.setDark(between(DARK, LOW_DARK, a));
        }
        int playing = musicPackage == null ? -1 : indexOf(musicPackage);
        if (playing >= 0) {
            transform(music, away(playing), 1f);
            music.setTranslationZ(music.getTranslationZ() + density / 4); // just over its card
            if (musicCovers && music.getVisibility() == VISIBLE && music.getAlpha() == 1f) {
                // its card is a touch smaller, or its colour would show as a line round this one
                CarouselCard under = cards.get(playing);
                under.setScaleX(under.getScaleX() * 0.98f);
                under.setScaleY(under.getScaleY() * 0.98f);
            }
        }
    }

    private void transform(View card, float d, float shown) {
        float a = Math.abs(d), scale = between(SCALE, LOW_SCALE, a);
        float middle = Math.max(0f, 1f - a); // only the middle card opens out
        float cover = getRootView().getWidth() == 0 ? 1f
                : 1.02f * Math.max(getRootView().getWidth() / (CARD_W * density), getRootView().getHeight() / (CARD_H * density));
        scale += (cover - scale) * opened * middle;
        card.setScaleX(scale);
        card.setScaleY(scale);
        // As they look on screen 16 dp, whatever the card's size; none once it covers the screen.
        float round = 16 * density / scale * (1f - opened * middle);
        if (card == music) music.setRound(round);
        else ((CarouselCard) card).setRound(round);
        card.setTranslationX(Math.signum(d) * between(AWAY, LOW_AWAY, a) * density);
        float in = entrance(d);
        card.setTranslationY(((1f - in) * 14 + LOW_DOWN * low * (1f - opened * middle)) * density);
        card.setTranslationZ(-a * density);
        if (card != music) card.setAlpha(shown * in);
    }

    /** How long until the row has stopped (ms); 0 when it's still. */
    long untilStill() {
        return moving == null || !moving.isRunning() ? 0 : Math.max(0, Motion.GLIDE_MS - moving.getCurrentPlayTime());
    }

    // ---- Start-up ----

    /** The cards rise into place, one after another from the left. */
    void enter() {
        if (entering != null) entering.cancel();
        entering = ValueAnimator.ofFloat(0f, Motion.SETTLED_MS);
        entering.setDuration(Motion.SETTLED_MS);
        entering.setInterpolator(null);
        entering.addUpdateListener(a -> {
            entered = a.getAnimatedFraction() >= 1f ? -1f : (float) a.getAnimatedValue();
            place();
        });
        entering.start();
    }

    private float entrance(float d) {
        if (entered < 0f) return 1f;
        float delay = 90 + Math.max(0f, Math.min(4f, d + 2)) * Motion.STEP_MS;
        return Motion.EASE.getInterpolation(Math.max(0f, Math.min(1f, (entered - delay) / Motion.RISE_MS)));
    }

    // ---- What's playing ----

    /** Whose card what's playing lies over, and whether it covers it now rather than fading in or out. */
    void setMusicApp(String packageName, boolean covers) {
        musicPackage = packageName;
        musicCovers = covers;
        place();
    }

    // ---- Opening ----

    /** The middle card grows until it covers the screen, as its app opens. */
    void open() {
        if (cards.isEmpty() || !ValueAnimator.areAnimatorsEnabled()) return;
        setTranslationZ(12 * density); // over the top bar and the words
        openTo(1f);
    }

    /** Back in its place: at once (nobody's looking), or gliding. */
    void close(boolean now) {
        if (opened == 0f && opening == null) return;
        if (now) {
            if (opening != null) opening.cancel();
            opening = null;
            opened = 0f;
            setTranslationZ(0f);
            place();
        } else {
            openTo(0f);
        }
    }

    boolean isOpen() {
        return opened > 0f || opening != null;
    }

    private void openTo(float to) {
        if (opening != null) opening.cancel();
        ValueAnimator animator = ValueAnimator.ofFloat(opened, to);
        opening = animator;
        animator.setDuration(Motion.GLIDE_MS);
        animator.setInterpolator(Motion.EASE);
        animator.addUpdateListener(a -> {
            opened = (float) a.getAnimatedValue();
            if (a.getAnimatedFraction() >= 1f && to == 0f) {
                opening = null;
                setTranslationZ(0f);
            }
            place();
        });
        animator.start();
    }

    // ---- The remote ----

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            move(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            return true; // at an end too: sideways never leaves the row
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDetachedFromWindow() {
        for (ValueAnimator a : new ValueAnimator[]{moving, opening, entering, lowering}) if (a != null) a.cancel();
        super.onDetachedFromWindow();
    }
}
