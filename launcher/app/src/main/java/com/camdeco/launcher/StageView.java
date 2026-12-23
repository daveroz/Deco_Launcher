package com.camdeco.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;

import java.util.Random;

/**
 * The page behind everything, on Home and Apps alike: Nova's black, plain. It still knows the scene (the colour of
 * what's in focus or playing) for whoever asks, but draws none of it: the light show in front carries the colour.
 * Until 4.0 two soft washes of the scene's light drifted in the dark and swelled with the bass; {@link #paintSoft}
 * and the grain are kept, unused, should a wash ever come back.
 */
public class StageView extends View {
    /** The stage is laid out on a 1280 × 720 grid: 4/3 of a dp on a 960 × 540 dp TV. */
    private static final float W = 1280f, H = 720f;
    private static final int SOFT_W = 160, SOFT_H = 90;
    private static final long FRAME_MS = 33;
    private static final float BLEND_SECONDS = 0.7f;

    /** The light of one scene: a soft glow of its colour, where it fades into the dark. */
    private static final class Lights {
        final Scene scene;
        final Shader key;

        Lights(Scene scene) {
            this.scene = scene;
            key = unit(Scene.mix(scene.key, scene.deep, 0.5f));
        }
    }

    private final Bitmap soft = Bitmap.createBitmap(SOFT_W, SOFT_H, Bitmap.Config.ARGB_8888);
    private final Canvas softCanvas = new Canvas(soft);
    private final Paint softPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint glowPaint = new Paint(Paint.DITHER_FLAG);
    private final Paint grainPaint = new Paint();
    private final Matrix matrix = new Matrix();
    private final Rect screen = new Rect();
    private Lights lights = new Lights(Scene.idle());
    private Lights previous;
    private float blend = 1f;
    private boolean running;
    private long lastFrame;
    private float air;
    private float bass;
    private LightShowView levels;

    public StageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        softCanvas.scale(SOFT_W / W, SOFT_H / H); // the glows are placed on the stage's grid
        glowPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD)); // light adds up
        grainPaint.setShader(new BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    /** Changes the light to this scene, blending over a moment. */
    void setScene(Scene scene) {
        if (scene.sameAs(lights.scene)) return;
        previous = lights;
        lights = new Lights(scene);
        blend = 0f;
        invalidate();
    }

    Scene scene() {
        return lights.scene;
    }

    /** The light show, whose bass makes the washes swell while it follows the sound. */
    void setLevelSource(LightShowView view) {
        levels = view;
    }

    /** Animates while the launcher is on screen; otherwise it holds still. */
    void setRunning(boolean run) {
        if (running == run) return;
        running = run;
        lastFrame = 0;
        if (run) invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = AnimationUtils.currentAnimationTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        air += dt;
        if (blend < 1f) {
            blend = Math.min(1f, blend + dt / BLEND_SECONDS);
            if (blend >= 1f) previous = null;
        }
        float level = levels != null && levels.isShown() ? levels.bass() : 0f;
        bass += (level - bass) * Math.min(1f, dt * 6);

        // Nothing to draw: the window is Nova's black already, and the light show brings its own.
    }

    /** The washes of one scene, at this strength. */
    private void paintSoft(Lights l, float weight) {
        glow(l.key, 1100 + 30 * (float) Math.sin(air * 0.07), 230 + 20 * (float) Math.cos(air * 0.05), 640, 620,
                (0.11f + 0.05f * bass) * weight);
        glow(l.key, 260 + 50 * (float) Math.sin(air * 0.06 + 1), 660, 600, 560, (0.045f + 0.03f * bass) * weight);
    }

    /** A soft glow on the small canvas, in stage units: centre, radii and strength. */
    private void glow(Shader shader, float x, float y, float rx, float ry, float strength) {
        if (strength < 0.004f) return;
        matrix.setScale(rx, ry);
        matrix.postTranslate(x, y);
        shader.setLocalMatrix(matrix);
        glowPaint.setShader(shader);
        glowPaint.setAlpha(Math.min(255, Math.round(strength * 255)));
        softCanvas.drawRect(x - rx, y - ry, x + rx, y + ry, glowPaint);
    }

    /** A round glow of radius 1 around the origin, from the colour to nothing. */
    private static Shader unit(int colour) {
        return new RadialGradient(0, 0, 1, colour | 0xFF000000, colour & 0x00FFFFFF, Shader.TileMode.CLAMP);
    }

    /** A tile of faint white specks, to dither the washes' gradients. */
    private static Bitmap grain() {
        int size = 128;
        int[] pixels = new int[size * size];
        Random random = new Random(7);
        for (int i = 0; i < pixels.length; i++) {
            float v = random.nextFloat();
            int a = v > 0.5f ? Math.round((v - 0.5f) * 2 * 6) : 0;
            pixels[i] = (a << 24) | 0x00FFFFFF;
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
    }
}
