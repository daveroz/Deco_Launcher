package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;

/**
 * How far through the song: a round bar, light as far as the song is.
 * <p>
 * With the remote on it, left and right choose another part of the song: ten seconds a press, gliding on while held.
 * The line and the time show the part chosen, and the song goes there once the presses stop, on OK, or when the remote
 * leaves the line. Back lets it be.
 */
public class ProgressLineView extends View {
    private final float density;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private float progress;

    /** What choosing a part of the song does. */
    interface Listener {
        /** This part (ms) is chosen for now: shown, not played yet. */
        void onAim(long at);

        /** Go there. */
        void onSeek(long at);
    }

    /** One press, one repeat while held, and how long after the last of them the song goes there. */
    static final long STEP_MS = 10_000, HELD_STEP_MS = 2_000, SETTLE_MS = 600;
    private Listener listener;
    private long duration;
    /** The part chosen and not gone to yet (ms), or -1. */
    private long aim = -1;
    private final Runnable go = this::seekNow;

    public ProgressLineView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        track.setColor(context.getColor(R.color.hairline_strong));
        line.setColor(Glass.ACCENT);
        setDefaultFocusHighlightEnabled(false);
    }

    /** 0 at the start of the song, 1 at the end. */
    void setProgress(float fraction) {
        float value = Math.max(0f, Math.min(1f, fraction));
        if (Math.abs(value - progress) < 0.0005f) return;
        progress = value;
        invalidate();
    }

    void setListener(Listener to) {
        listener = to;
    }

    /** The song's length (ms); a part chosen in another song is forgotten. */
    void setDuration(long length) {
        duration = length;
    }

    /** Whether a part is chosen that the song hasn't gone to yet. */
    boolean isAiming() {
        return aim >= 0;
    }

    /** Lets the song be. False if nothing was chosen. */
    boolean cancelAim() {
        removeCallbacks(go);
        boolean was = aim >= 0;
        aim = -1;
        return was;
    }

    /** Goes to the part chosen now. False if none is. */
    boolean seekNow() {
        long at = aim;
        if (!cancelAim()) return false;
        if (listener != null) listener.onSeek(at);
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean right = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!right && keyCode != KeyEvent.KEYCODE_DPAD_LEFT) return super.onKeyDown(keyCode, event);
        if (duration <= 0) return true;
        long from = aim >= 0 ? aim : (long) (progress * duration);
        // Held, it crosses any song or film in a few seconds.
        long step = event.getRepeatCount() == 0 ? STEP_MS : Math.max(HELD_STEP_MS, duration / 150);
        aim = Math.max(0, Math.min(Math.max(0, duration - 1000), from + (right ? step : -step)));
        setProgress(aim / (float) duration);
        if (listener != null) listener.onAim(aim);
        removeCallbacks(go);
        postDelayed(go, SETTLE_MS);
        return true;
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect from) {
        super.onFocusChanged(focused, direction, from);
        if (!focused) seekNow();
        invalidate();
    }

    float progress() {
        return progress;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float mid = getHeight() / 2f, half = 4 * density, w = getWidth();
        bar.set(0, mid - half, w, mid + half);
        canvas.drawRoundRect(bar, half, half, track);
        float at = Math.max(2 * half, w * progress);
        if (progress > 0f) {
            bar.right = at;
            canvas.drawRoundRect(bar, half, half, line);
        }
        if (!isFocused()) return;
        float x = Math.max(8 * density, Math.min(w - 8 * density, w * progress)); // the remote is on it: something to move
        canvas.drawCircle(x, mid, 8 * density, line);
    }
}
