package com.camdeco.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Home's apps. Over the silk they stand round a drum: one large in the middle of the screen, the others going back at each side, and
 * the far side's in the dark behind them. Over a photo the drum opens into a straight row of small cards at the foot of the screen,
 * whose ends bend as if behind thick glass ({@link MoltenEnds}). Left and right move the
 * row; it goes round, so the last app is one press left of the first (with one or two apps it just stops). Every card's
 * place, size and shade follow from two numbers, how far the row has moved ({@link #position}) and how far the drum has opened
 * ({@link #stage}), so a press while it's still moving simply carries on from where it is.
 * <p>
 * The view itself holds the remote's focus, whichever app is in the middle: that app is its {@code tag_app}, and OK,
 * holding OK and Menu act on it. What's playing (or was) lies over its app's card ({@code music_card}) and moves with it.
 */
public class CarouselView extends FrameLayout {

    interface Listener {
        /** Another app came to the middle, moved by {@code direction} (1 right, -1 left, 0 put there without a press). */
        void onSelected(AppEntry app, int index, int direction);
    }

    /** The middle card's size, and from one card's middle to the next's along the drum (dp). */
    private static final float CARD_W = 320f, CARD_H = 172f, PITCH = 368f;
    /** The drum's radius, eleven cards round, and how far off it's seen from (dp). */
    private static final float DRUM = PITCH * 11 / (2 * (float) Math.PI), EYE = 1000f;
    /** Up to this many cards from the middle there's room on the drum. */
    private static final float ROUND_IT = 5.5f;
    /** Over a photo: a row of small cards at the foot of the screen, this far under its middle. Between any two there are 12 dp. */
    private static final float LOW_FIRST = 146f, LOW_NEXT = 126.4f, LOW_MIDDLE = 0.48f, LOW_SCALE = 0.3575f, LOW_DARK = 0.35f;
    private static final float LOW_DOWN = 188.7f;
    /** How much light the far side of the drum has. */
    private static final float FAR_LIGHT = 0.26f;
    /** How wide the glass is at each end of the row (dp). */
    private static final float GLASS = 92f;
    /** A card on the drum is bent at so many places; in rows, or its logo's edges would waver. */
    private static final int BENDS = 16, ROWS = 8;
    private static final float SPRING = 7.5f;
    /** From this many apps the row goes round. */
    private static final int ROUND_FROM = 3;

    private final float density;
    private final List<CarouselCard> cards = new ArrayList<>();
    private Listener listener;
    private RoundCard music;
    private String musicPackage;
    /** Where the row is, in cards; it isn't wrapped, so going round is just carrying on. */
    private float position;
    /** How fast it's going (cards a second). */
    private float speed;
    /** How far it has gone from the drum (0) to the row under a photo (1), and what follows from it: how far the drum has opened
     * into a straight line, how far that has gone small and down, and how far its ends are bent. */
    private float stage, open, low, bent;
    private final MoltenEnds ends = Build.VERSION.SDK_INT >= 33 ? new MoltenEnds() : null;
    private final Paint bending = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final float[] mesh = new float[2 * (BENDS + 1) * (ROWS + 1)];
    private final int[] lights = new int[(BENDS + 1) * (ROWS + 1)];
    private final float[] flat = new float[8], quad = new float[8], at = new float[2];
    private final Matrix leaning = new Matrix(), own = new Matrix();
    private final Path outline = new Path();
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
            invalidate();
            return;
        }
        setFocusable(true);
        target = Math.max(0, Math.min(index, cards.size() - 1));
        position = target;
        speed = 0f;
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

    /** The drum opens into a small row at the foot of the screen, out of the photo's way, or it's a drum again in the middle. */
    void setLow(boolean on, boolean glide) {
        if (lowWanted == on) return;
        lowWanted = on;
        if (lowering != null) lowering.cancel();
        float to = on ? 1f : 0f;
        lowering = ValueAnimator.ofFloat(stage, to);
        lowering.setDuration(glide ? Math.round(Motion.UNROLL_MS * Math.abs(to - stage)) : 0);
        lowering.setInterpolator(null);
        lowering.addUpdateListener(a -> {
            stage = (float) a.getAnimatedValue();
            float seconds = stage * Motion.UNROLL_MS / 1000f;
            open = softly(seconds / 0.72f);
            low = softly((seconds - 0.34f) / 0.8f);
            bent = softly((seconds - 0.9f) / 0.7f);
            musicWords.setAlpha(Math.max(0f, 1f - 2f * low)); // too small to read there
            place();
        });
        lowering.start();
    }

    /** Starts softly and stops softly. */
    private static float softly(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * t * (t * (6 * t - 15) + 10);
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
        // A soft spring, just stiff enough not to swing: it takes up whatever speed the row has.
        float off = position - to, push = speed + SPRING * off;
        moving = ValueAnimator.ofFloat(0f, 1f);
        moving.setDuration(Motion.SPRING_MS);
        moving.setInterpolator(null);
        moving.addUpdateListener(a -> {
            float part = a.getAnimatedFraction(), t = part * Motion.SPRING_MS / 1000f, left = (float) Math.exp(-SPRING * t);
            position = part >= 1f ? to : to + (off + push * t) * left;
            speed = part >= 1f ? 0f : (push - SPRING * (off + push * t)) * left;
            place();
        });
        moving.start();
        chosen(direction);
    }

    private void chosen(int direction) {
        int at = index();
        CarouselCard card = cards.get(at);
        setTag(R.id.tag_app, card.app);
        setContentDescription(card.app.label);
        place();
        if (direction != 0) card.glint();
        if (listener != null) listener.onSelected(card.app, at, direction);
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

    /** Where a short row goes round, a card leaves one side and comes in at the other: unseen. */
    private float shown(float a) {
        return !round() ? 1f : Math.max(0f, Math.min(1f, (cards.size() / 2f - a) * 2f));
    }

    /** How large a card so far from the middle is, as the row goes small. */
    private float scale(float a) {
        float near = Math.min(1f, a);
        near = near * near * (3 - 2 * near);
        return 1f + (LOW_MIDDLE + (LOW_SCALE - LOW_MIDDLE) * near - 1f) * low;
    }

    /** How far along the row a card is (dp from the middle), as if it were straight. */
    private float along(float d) {
        float a = Math.abs(d), big = a * PITCH, small = a < 1f ? a * LOW_FIRST : LOW_FIRST + (a - 1) * LOW_NEXT;
        return Math.signum(d) * (big + (small - big) * low);
    }

    private float dark(float a) {
        return low * LOW_DARK * Math.min(1f, a);
    }

    /** The drum's radius now: it grows until it's a straight line (0 for that). */
    private float radius() {
        return open >= 1f ? 0f : DRUM / Math.max(0.004f, 1f - open);
    }

    /** How far round a drum its near side goes: beyond this it's behind its own edge. */
    private static float edge(float radius) {
        return (float) Math.acos(radius / (EYE + radius));
    }

    /** Where a place this far round the drum is seen, into {@link #at}: how far from the middle, and how large. */
    private void see(float radius, float round) {
        float size = EYE / (EYE + radius * (1f - (float) Math.cos(round)));
        at[0] = radius * (float) Math.sin(round) * size;
        at[1] = size;
    }

    private void place() {
        float half = getWidth() == 0 ? 480f : getWidth() / density / 2;
        for (int i = 0; i < cards.size(); i++) {
            CarouselCard card = cards.get(i);
            float d = away(i), a = Math.abs(d), shown = shown(a);
            boolean seen = shown > 0f && (open < 1f ? a < ROUND_IT + 0.5f : Math.abs(along(d)) - CARD_W / 2 * scale(a) < half);
            card.setVisibility(seen ? VISIBLE : INVISIBLE);
            if (!seen) continue;
            transform(card, d, shown);
            card.setDark(dark(a));
        }
        int playing = musicPackage == null ? -1 : indexOf(musicPackage);
        if (playing >= 0) {
            transform(music, away(playing), 1f);
            CarouselCard under = cards.get(playing);
            under.setScaleX(under.getScaleX() * under(under));
            under.setScaleY(under.getScaleY() * under(under));
        }
        invalidate();
    }

    /** A card under what's playing is a touch smaller, the more so the more that covers it: or its colour would show as a line round it. */
    private float under(CarouselCard card) {
        boolean covered = music.getVisibility() == VISIBLE && card.app.packageName.equals(musicPackage);
        return covered ? 1f - 0.02f * music.getAlpha() : 1f;
    }

    private void transform(View card, float d, float shown) {
        float a = Math.abs(d), scale = scale(a), along = along(d), radius = radius();
        if (radius > 0f) {
            see(radius, Math.max(-(float) Math.PI, Math.min((float) Math.PI, along / radius)));
            along = at[0];
            scale *= at[1];
        }
        float middle = Math.max(0f, 1f - a); // only the middle card opens out
        float cover = getRootView().getWidth() == 0 ? 1f
                : 1.02f * Math.max(getRootView().getWidth() / (CARD_W * density), getRootView().getHeight() / (CARD_H * density));
        scale += (cover - scale) * opened * middle;
        card.setScaleX(scale);
        card.setScaleY(scale);
        // As they look on screen 16 dp, whatever the card's size; none once it covers the screen.
        float round = CarouselCard.CORNER * density / scale * (1f - opened * middle);
        if (card == music) music.setRound(round);
        else ((CarouselCard) card).setRound(round);
        card.setTranslationX(along * density);
        float in = entrance(d);
        card.setTranslationY((down(in) * (1f - opened * middle)) * density);
        if (card != music) card.setAlpha(shown * in);
    }

    /** How far under the middle of the screen a card is (dp), this far into its rise at start-up. */
    private float down(float in) {
        return (1f - in) * 14 + LOW_DOWN * low;
    }

    // ---- Drawing ----

    @Override
    protected void dispatchDraw(Canvas canvas) {
        long time = getDrawingTime();
        pictures();
        if (open < 1f) {
            for (int step = Math.round(ROUND_IT + 0.5f); step >= 0; step--) onDrum(canvas, step, true);
            for (int step = 4; step >= 1; step--) onDrum(canvas, step, false);
            int at = cards.isEmpty() ? -1 : Math.floorMod(Math.round(position), cards.size());
            if (opened > 0f && at >= 0) drawChild(canvas, cards.get(at), time); // it's flat as it opens
            else onDrum(canvas, 0, false);
            music(canvas, time);
            return;
        }
        if (bent <= 0f) {
            row(canvas, time);
            return;
        }
        float half = getWidth() / 2f, wide = GLASS * (1f + 0.12f * Math.min(1f, Math.abs(speed) / 4));
        float from = (half - Math.round(wide * density)) / density; // at a whole pixel, or a line would show there
        float reach = getHeight(); // up and down, more than any card there
        float y = getHeight() / 2f + LOW_DOWN * low * density;
        canvas.save();
        canvas.clipRect(half - from * density, y - reach, half + from * density, y + reach);
        row(canvas, time);
        canvas.restore();
        for (int side = 0; side < 2; side++) end(canvas, side, half, y, from);
        if (opened > 0f && selected() != null) { // it covers the ends too
            drawChild(canvas, cards.get(index()), time);
            music(canvas, time);
        }
    }

    /** The straight row, its middle card on top. */
    private void row(Canvas canvas, long time) {
        for (int step = 6; step >= 0; step--) {
            for (int i = 0; i < cards.size(); i++) {
                CarouselCard card = cards.get(i);
                if (Math.round(Math.abs(away(i))) == step && card.getVisibility() == VISIBLE) drawChild(canvas, card, time);
            }
        }
        music(canvas, time);
    }

    /** What's playing, over its app's card; on the drum it leans as that does. */
    private void music(Canvas canvas, long time) {
        if (music.getVisibility() != VISIBLE || music.getAlpha() == 0f) return;
        int playing = musicPackage == null ? -1 : indexOf(musicPackage);
        float d = playing < 0 ? 0f : away(playing);
        if (open >= 1f || opened > 0f || Math.abs(d) < 0.001f) {
            drawChild(canvas, music, time);
            return;
        }
        if (Math.abs(d) > 2f) return;
        own.set(music.getMatrix());
        own.postTranslate(music.getLeft(), music.getTop());
        if (!own.invert(own) || !lean(along(d), scale(Math.abs(d)), down(entrance(d)))) return;
        leaning.preConcat(own);
        canvas.save();
        canvas.concat(leaning);
        drawChild(canvas, music, time);
        canvas.restore();
    }

    /** Into {@link #leaning}: a flat card, leaning as one there on the drum does. */
    private boolean lean(float along, float scale, float down) {
        float radius = radius(), w = CARD_W * density, h = CARD_H * density;
        for (int i = 0; i < 4; i++) {
            boolean right = i == 1 || i == 2, bottom = i > 1;
            flat[2 * i] = right ? w : 0;
            flat[2 * i + 1] = bottom ? h : 0;
            see(radius, (along + (right ? 1 : -1) * CARD_W / 2 * scale) / radius);
            quad[2 * i] = getWidth() / 2f + at[0] * density;
            quad[2 * i + 1] = getHeight() / 2f + (down + (bottom ? 1 : -1) * CARD_H / 2 * scale * at[1]) * density;
        }
        return leaning.setPolyToPoly(flat, 0, quad, 0, 4);
    }

    /** Makes the cards' pictures, the nearest first: a few in a frame, as each takes a moment. */
    private void pictures() {
        if (open >= 1f) return;
        int made = 0;
        for (int step = 0; step <= ROUND_IT; step++) {
            for (int i = 0; i < cards.size(); i++) {
                CarouselCard card = cards.get(i);
                if (card.hasPicture() || (int) Math.abs(away(i)) != step) continue;
                if (made >= 3 && step > 2) {
                    postInvalidateOnAnimation();
                    return;
                }
                card.picture();
                made++;
            }
        }
    }

    /** The cards about this many from the middle, bent round the drum: what's seen of them on its near side, or on its far side. */
    private void onDrum(Canvas canvas, int step, boolean far) {
        float fading = far ? (float) Math.pow(1f - open, 2.5) : 1f;
        if (fading < 0.004f) return;
        float radius = far ? DRUM : radius(), edge = edge(radius);
        for (int i = 0; i < cards.size(); i++) {
            float d = away(i), a = Math.abs(d);
            CarouselCard card = cards.get(i);
            if (Math.round(a) != step || !card.hasPicture()) continue;
            float in = entrance(d), alpha = shown(a) * in * fading;
            float scale = far ? 1f : scale(a), along = far ? d * PITCH : along(d);
            if (alpha <= 0f) continue;
            if (!far) scale *= under(card);
            if (bend(canvas, card, along, scale, down(in), radius, edge, far, alpha) && !far && step == 0 && lean(along, scale, down(in))) {
                canvas.save();
                canvas.concat(leaning);
                card.drawGlint(canvas);
                canvas.restore();
            }
        }
    }

    private boolean bend(Canvas canvas, CarouselCard card, float along, float scale, float down, float radius, float edge, boolean far, float alpha) {
        Bitmap picture = card.picture();
        float pad = CarouselCard.PAD / density, w = CARD_W + 2 * pad, h = (CARD_H + 2 * pad) / 2 * scale;
        float lit = 1f - card.dark(), side = Math.signum(along), first = 0f, last = 0f;
        for (int j = 0; j <= BENDS; j++) {
            float round = (along + (j / (float) BENDS - 0.5f) * w * scale) / radius;
            // Beyond the drum's edge it's on the other side, so it stops there.
            round = far ? side * Math.max(edge, Math.min((float) Math.PI, side * round)) : Math.max(-edge, Math.min(edge, round));
            if (j == 0) first = round;
            last = round;
            see(radius, round);
            float x = getWidth() / 2f + at[0] * (far ? 1f + 0.8f * open : 1f) * density, y = getHeight() / 2f + down * density;
            float tall = h * at[1] * (far ? 1f - 0.35f * open : 1f) * density;
            float light = far ? FAR_LIGHT : (1f - 0.62f * (1f - open) * smooth(0.3f, 1.1f, Math.abs(round))) * lit;
            int grey = Math.round(255 * light);
            column(j, x, y, tall, 0xFF000000 | grey * 0x010101);
        }
        if (Math.abs(last - first) < 1e-4f) return false; // all of it is on the other side
        bending.setAlpha(Math.round(255 * alpha));
        boolean rounder = !far && low > 0f; // its corners stay as round as it goes small
        if (rounder) {
            canvas.save();
            outline(along, scale, down, radius, edge);
            canvas.clipPath(outline);
        }
        canvas.drawBitmapMesh(picture, BENDS, ROWS, mesh, 0, lights, 0, bending);
        if (rounder) canvas.restore();
        return true;
    }

    /** One place where a card is bent: across the screen at x, as far over y as under it, in this much light. */
    private void column(int j, float x, float y, float tall, int light) {
        for (int row = 0, i = j; row <= ROWS; row++, i += BENDS + 1) {
            mesh[2 * i] = x;
            mesh[2 * i + 1] = y + tall * (2f * row / ROWS - 1f);
            lights[i] = light;
        }
    }

    /** Into {@link #outline}: a card's edge with round corners, bent round the drum. */
    private void outline(float along, float scale, float down, float radius, float edge) {
        outline.rewind();
        float hw = CARD_W / 2 * scale, hh = CARD_H / 2 * scale, r = CarouselCard.CORNER;
        for (int corner = 0; corner < 4; corner++) {
            boolean right = corner == 0 || corner == 3, bottom = corner < 2;
            for (int i = 0; i <= 6; i++) {
                double turn = Math.PI / 2 * (corner + i / 6.0);
                float x = (right ? hw - r : r - hw) + r * (float) Math.cos(turn), y = (bottom ? hh - r : r - hh) + r * (float) Math.sin(turn);
                point(along + x, y, down, radius, edge, corner == 0 && i == 0);
            }
            if (corner % 2 == 1) continue;
            for (int i = 1; i < 8; i++) { // the long edges are bent
                float x = (hw - r) * (1f - i / 4f) * (corner == 0 ? 1 : -1);
                point(along + x, corner == 0 ? hh : -hh, down, radius, edge, false);
            }
        }
        outline.close();
    }

    private void point(float along, float y, float down, float radius, float edge, boolean start) {
        see(radius, Math.max(-edge, Math.min(edge, along / radius)));
        float px = getWidth() / 2f + at[0] * density, py = getHeight() / 2f + (down + y * at[1]) * density;
        if (start) outline.moveTo(px, py);
        else outline.lineTo(px, py);
    }

    /** One end of the row over a photo, as seen through the glass there. */
    private void end(Canvas canvas, int side, float x, float y, float from) {
        float left = side == 0 ? 0f : x + from * density, right = side == 0 ? x - from * density : getWidth();
        float wide = getWidth() / density / 2 - from, tall = CARD_H * LOW_SCALE * density;
        boolean glass = ends != null && canvas.isHardwareAccelerated();
        if (glass) ends.begin(side, x, y, density, from, wide, bent, density * CarouselCard.SMALL);
        canvas.save();
        canvas.clipRect(left, y - tall, right, y + tall);
        for (int i = 0; i < cards.size(); i++) {
            float d = away(i), a = Math.abs(d), scale = scale(a), along = along(d), out = side == 0 ? -along : along, hw = CARD_W / 2 * scale;
            float shown = shown(a);
            CarouselCard card = cards.get(i);
            if (shown <= 0f || out + hw < from - 0.5f * wide || out - hw > from + wide || card.small() == null) continue;
            if (glass) ends.card(card.small(), along, scale, 1f - dark(a), shown);
            else stretch(canvas, card, side, out, scale, x, y, from, wide, 1f - dark(a), shown);
        }
        if (glass) ends.draw(canvas, left, y - tall, right, y + tall);
        canvas.restore();
    }

    /** Before Android 13: the card is only drawn out, wider and taller towards the edge. */
    private void stretch(Canvas canvas, CarouselCard card, int side, float out, float scale, float x, float y, float from, float wide, float light, float shown) {
        Bitmap picture = card.picture();
        int grey = 0xFF000000 | Math.round(255 * light) * 0x010101;
        for (int j = 0; j <= BENDS; j++) {
            float u = out + (side == 0 ? -1 : 1) * (j / (float) BENDS - 0.5f) * (CARD_W + 2 * CarouselCard.PAD / density) * scale;
            float t = Math.max(0f, (u - from) / wide), t2 = Math.min(1f, t) * Math.min(1f, t);
            float px = x + (side == 0 ? -1 : 1) * (u + bent * 22 * t * t) * density;
            float tall = (CARD_H / 2 + CarouselCard.PAD / density) * scale * (1f + bent * (0.05f * t2 + 0.1f * t2 * t2)) * density;
            column(j, px, y, tall, grey);
        }
        bending.setAlpha(Math.round(255 * shown));
        canvas.drawBitmapMesh(picture, BENDS, ROWS, mesh, 0, lights, 0, bending);
    }

    private static float smooth(float from, float to, float x) {
        float t = Math.max(0f, Math.min(1f, (x - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }

    /** How long until the row has stopped (ms); 0 when it's still. */
    long untilStill() {
        return moving == null || !moving.isRunning() ? 0 : Math.max(0, Motion.STILL_MS - moving.getCurrentPlayTime());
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

    /** Whose card what's playing lies over. */
    void setMusicApp(String packageName) {
        musicPackage = packageName;
        place();
    }

    /** What's playing fades in or out over it. */
    void musicFades() {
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
