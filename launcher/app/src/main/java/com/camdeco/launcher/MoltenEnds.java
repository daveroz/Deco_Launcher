package com.camdeco.launcher;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

/**
 * The two ends of the row over a photo, as thick glass at the screen's sides shows it: a card there is drawn out like something
 * molten, turns back on itself and dissolves into light. Along the row the glass looks at places ever closer together, stands still
 * and goes back; each colour turns at its own place, more so further out, so at the very edge only light is left. It's one small
 * picture at each side, worked out by the graphics chip (from Android 13).
 */
@TargetApi(33)
final class MoltenEnds {
    private static final String GLASS = ""
            + "uniform shader oneCard, otherCard;"
            + "uniform float2 middle;"          // the row's middle (px)
            + "uniform float dp, from, wide, bent, tall;" // px in a dp; where the glass starts and how wide it is (dp); how bent; a picture's px per dp
            + "uniform float4 one, other;"      // a card's middle along the row (dp), its scale, its light, and whether it's there
            + "const int LOOKS = 24;"
            + "float cover(float2 at, float scale, float soft) {"
            + "  float r = 16 / scale;"
            + "  float2 q = abs(at) - float2(160, 86) + r;"
            + "  float away = (length(max(q, 0)) + min(max(q.x, q.y), 0) - r) * scale;"
            + "  return clamp(0.5 - away / soft, 0, 1);"
            + "}"
            + "half4 main(float2 p) {"
            + "  float2 q = (p - middle) / dp;"
            + "  float side = sign(q.x), out_ = abs(q.x), t = clamp((out_ - from) / wide, 0, 1), t2 = t * t;"
            + "  float soft = max(1 / dp, bent * wide * 0.034 * t2 * t);"
            + "  float3 light = float3(0), there = float3(0), all = float3(0);"
            + "  for (int i = 0; i < LOOKS; i++) {"
            + "    float l = -1 + 2 * float(i) / float(LOOKS - 1);"
            + "    float along = side * (out_ + bent * (from + wide * (t - (0.92 + 0.34 * l * t) * t2 * 1.15) - out_));"
            + "    float size = 1 + bent * ((0.05 + 0.05 * l) * t2 + 0.1 * (1 + 0.5 * l) * t2 * t2 * t);"
            + "    float3 hue = (l + float3(0.6, 0, -0.6)) / 0.45; hue = exp(-hue * hue);"
            + "    float2 a = float2(along - one.x, q.y / size) / one.y, b = float2(along - other.x, q.y / size) / other.y;"
            + "    float ca = one.w * cover(a, one.y, soft), cb = other.w * cover(b, other.y, soft);"
            + "    float3 c = float3(oneCard.eval((a + float2(160, 86)) * tall).rgb) * ca * one.z"
            + "        + float3(otherCard.eval((b + float2(160, 86)) * tall).rgb) * cb * other.z;"
            + "    light += c * hue; there += (ca + cb) * hue; all += hue;"
            + "  }"
            + "  light /= all; there /= all;"
            + "  light += 0.62 * (there - min(there.r, min(there.g, there.b))) * float3(1, 0.86, 1);" // where only some colours are left they shine
            + "  float gone = bent * smoothstep(0.55, 1.02, t);" // and the card itself lets go
            + "  light = clamp(light * (1 - 0.45 * gone), 0, 1); there *= 1 - 0.8 * gone;"
            + "  float solid = max((there.r + there.g + there.b) / 3, max(light.r, max(light.g, light.b)));"
            + "  return half4(half3(light), half(min(solid, 1)));"
            + "}";

    private final RuntimeShader[] glass = {new RuntimeShader(GLASS), new RuntimeShader(GLASS)};
    private final Paint paint = new Paint();
    private final BitmapShader nothing = new BitmapShader(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    private int side, cards;

    /** One end: the left (0) or the right (1). The row's middle is at (x, y) px, the glass starts {@code from} dp from it. */
    void begin(int side, float x, float y, float dp, float from, float wide, float bent, float picture) {
        this.side = side;
        cards = 0;
        RuntimeShader s = glass[side];
        s.setFloatUniform("middle", x, y);
        s.setFloatUniform("dp", dp);
        s.setFloatUniform("from", from);
        s.setFloatUniform("wide", wide);
        s.setFloatUniform("bent", bent);
        s.setFloatUniform("tall", picture);
        for (String name : new String[]{"one", "other"}) {
            s.setFloatUniform(name, 0f, 1f, 0f, 0f);
            s.setInputShader(name + "Card", nothing);
        }
    }

    /** A card the glass may show: at most two do. */
    void card(BitmapShader picture, float along, float scale, float light, float shown) {
        if (cards == 2) return;
        String name = cards++ == 0 ? "one" : "other";
        glass[side].setFloatUniform(name, along, scale, light, shown);
        glass[side].setInputShader(name + "Card", picture);
    }

    void draw(Canvas canvas, float left, float top, float right, float bottom) {
        if (cards == 0) return;
        paint.setShader(glass[side]);
        canvas.drawRect(left, top, right, bottom, paint);
    }
}
