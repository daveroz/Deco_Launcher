package com.camdeco.launcher;

import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * The launcher's motion, by the rules Budgetwise and Trip planner share ({@code js/motion.js}): what moves glides on one
 * ease-out curve, colours fade, words roll up into place and pages rise from below, one block after another. Everything
 * here runs on Android's animators, so with animations turned off on the TV nothing moves.
 */
final class Motion {
    private Motion() {}

    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
    /** What slides to a new place; what changes colour or strength; a word's roll; a block's rise, and the wait between two. */
    static final long GLIDE_MS = 460, FADE_MS = 480, ROLL_MS = 420, RISE_MS = 560, STEP_MS = 45;
    /** What changes with the background: silk or a photo. */
    static final long LAYOUT_MS = 800;
    /** The apps going from the drum to the row under a photo, or back: it opens, goes down, and its ends bend. */
    static final long UNROLL_MS = 1600;
    /** The carousel comes to rest after a press as if on a soft spring; by {@link #STILL_MS} it's as good as there. */
    static final long SPRING_MS = 1100, STILL_MS = 700;
    /** The glint through a newly chosen card, and when a start-up has settled. */
    static final long GLINT_MS = 760, SETTLED_MS = 1200;

    /** A word rolls up into place. */
    static void roll(View v, long delay) {
        enter(v, 6, ROLL_MS, delay);
    }

    /** A block of the page rises into place. */
    static void rise(View v, long delay) {
        enter(v, 14, RISE_MS, delay);
    }

    private static void enter(View v, float dp, long duration, long delay) {
        v.animate().cancel();
        // Fades each thing in it on its own: otherwise all of it is drawn off screen first, every frame it fades.
        v.forceHasOverlappingRendering(false);
        v.setAlpha(0f);
        v.setTranslationY(dp * v.getResources().getDisplayMetrics().density);
        v.animate().alpha(1f).translationY(0f).setDuration(duration).setStartDelay(delay).setInterpolator(EASE).start();
    }
}
