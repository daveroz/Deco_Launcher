"""Deco Launcher's icon and TV banner: a television with the music's wave of squares on its screen, in silver on olive, lines
like the silk's folds behind.

    python3 assets/make_icon.py [<file.png>]    writes the app's icons, or one 512 px picture of it (needs numpy, Pillow, shapely)
    python3 assets/make_icon.py banner <font>   writes the TV banner, its word in that font (Jost 500 in the one here)

Placed on the adaptive icon's 108 dp grid, of which launchers show about the middle 72."""
import os
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont
from shapely.geometry import box
from shapely.ops import unary_union

DARK, LINE = '#12130B', '#2A2C1A'
LIGHT = [(0, '#F3F3EE'), (0.45, '#B4B8B4'), (1, '#747A62')]  # across the mark, from the upper right to the lower left
WAVE = (1, 3, 5, 3, 1)                                       # squares in each column of the screen's wave
SQUARE, GAP = 4.4, 1.7                                       # dp


def rounded(x, y, w, h, r):
    """A rectangle with round corners, from its middle."""
    return box(x - w / 2 + r, y - h / 2 + r, x + w / 2 - r, y + h / 2 - r).buffer(r, quad_segs=32)


def mark():
    """The screen with the wave cut out of it, and its stand; and the wave's squares."""
    step = SQUARE + GAP
    wave = [rounded(54 + (i - (len(WAVE) - 1) / 2) * step, 50 + (j - (n - 1) / 2) * step, SQUARE, SQUARE, 1.1)
            for i, n in enumerate(WAVE) for j in range(n)]
    return unary_union([rounded(54, 50, 54, 36, 6), rounded(54, 75, 22, 4, 2)]).difference(unary_union(wave)), wave


MARK, HOLES = mark()
PARTS = list(MARK.geoms)


def ground(n, view):
    """The dark of the page, and the lines of the app's picture on it, thicker toward the bottom."""
    a, b = view
    y, x = np.mgrid[0:n, 0:n]
    x, y = a + (x + 0.5) / n * (b - a), a + (y + 0.5) / n * (b - a)
    u, v = (x - 18) / 72, (y - 18) / 72
    at = y + x * 0.95 + 7 * np.sin(x / 72 * 2 * np.pi * 0.55 + 0.6)
    step, wide = 7.6, np.clip(u * 0.4 + v * 0.8 - 0.05, 0, 1) * 2.6 + 0.15
    gy, gx = np.gradient(at)
    g = np.hypot(gx, gy)
    on = np.clip(wide / 2 / g - np.abs(at / step - np.round(at / step)) * step / g + 0.5, 0, 1)[..., None]
    rgb = lambda c: (np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)]) / 255) ** 2.2
    img = (rgb(DARK) + (rgb(LINE) - rgb(DARK)) * on) ** (1 / 2.2)
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8)).convert('RGBA')


def draw(px, mark=True, back=True, view=(0, 108), shape=None):
    n, (a, b) = px * 4, view
    k = n / (b - a)
    img = ground(n, view) if back else Image.new('RGBA', (n, n), (0, 0, 0, 0))
    if mark:
        on = Image.new('L', (n, n), 0)
        d = ImageDraw.Draw(on)
        for p in PARTS:
            d.polygon([((x - a) * k, (y - a) * k) for x, y in p.exterior.coords], fill=255)
            for h in p.interiors:
                d.polygon([((x - a) * k, (y - a) * k) for x, y in h.coords], fill=0)
        l, t, r, e = MARK.bounds
        y, x = np.mgrid[0:n, 0:n]
        x, y = a + (x + 0.5) / k, a + (y + 0.5) / k
        s = np.clip((r - x) / (r - l) * 0.38 + (y - t) / (e - t) * 0.62, 0, 1)
        lit = np.dstack([np.interp(s, [q for q, _ in LIGHT], [int(c[i:i + 2], 16) for _, c in LIGHT]) for i in (1, 3, 5)])
        img.paste(Image.fromarray((lit + 0.5).astype(np.uint8)), (0, 0), on)
        holes = Image.new('L', (n, n), 0)               # the squares are plain dark: no lines of the ground in them
        for p in HOLES:
            ImageDraw.Draw(holes).polygon([((x - a) * k, (y - a) * k) for x, y in p.exterior.coords], fill=255)
        if not back:                                    # its colour runs on under the clear, so its edge stays clean
            img = Image.merge('RGBA', (*Image.fromarray((lit + 0.5).astype(np.uint8)).split(), ImageChops.lighter(on, holes)))
        img.paste(Image.new('RGBA', (n, n), DARK), (0, 0), holes)
    if shape is not None:
        cut = Image.new('L', (n, n), 0)
        ImageDraw.Draw(cut).rounded_rectangle([0, 0, n - 1, n - 1], radius=shape * n, fill=255)
        img.putalpha(ImageChops.multiply(img.getchannel('A'), cut))
    return img.resize((px, px), Image.LANCZOS)


SHOWN = (18, 90)


def banner(w, h, font):
    """What Google TV shows in its row of apps: the mark on the same ground, and the name beside it."""
    img = ground(w * 4, SHOWN).crop((0, 0, w * 4, h * 4)).resize((w, h), Image.LANCZOS)
    side = round(h * 0.86)
    sign = draw(side, back=False, view=SHOWN)
    face = ImageFont.truetype(font, round(h * 0.27))
    word = face.getbbox('Deco')
    gap = round(h * 0.02)
    x = (w - side - gap - (word[2] - word[0])) // 2
    img.alpha_composite(sign, (x, (h - side) // 2))
    ImageDraw.Draw(img).text((x + side + gap - word[0], (h - word[3] - word[1]) // 2), 'Deco', fill='#EFE9DF', font=face)
    return img.convert('RGB')


def main():
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
    res = os.path.join(root, 'app/src/main/res')
    if sys.argv[1:2] == ['banner']:
        for folder, w, h in (('xhdpi', 320, 180), ('xxxhdpi', 640, 360)):
            banner(w, h, sys.argv[2]).save(os.path.join(res, f'drawable-{folder}', 'banner.webp'), lossless=True)
        return
    if len(sys.argv) > 1:
        return draw(512, view=SHOWN, shape=0.22).save(sys.argv[1])
    for dpi, k in (('mdpi', 1), ('hdpi', 1.5), ('xhdpi', 2), ('xxhdpi', 3), ('xxxhdpi', 4)):
        to = lambda name: os.path.join(res, f'mipmap-{dpi}', name + '.webp')
        draw(round(108 * k), back=False).save(to('ic_launcher_foreground'), lossless=True)
        draw(round(108 * k), mark=False).convert('RGB').save(to('ic_launcher_background'), lossless=True)
    draw(512, view=SHOWN, shape=0.22).save(os.path.join(root, 'docs/icon.png'))
    rings = [q.simplify(0.01) for p in PARTS for q in [p.exterior, *p.interiors]]
    path = ''.join('M' + 'L'.join(f'{x:.2f},{y:.2f}' for x, y in list(q.coords)[:-1]) + 'Z' for q in rings)
    with open(os.path.join(res, 'drawable/ic_launcher_monochrome.xml'), 'w') as f:
        f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The themed icon's silhouette: a television with the music's wave, drawn by assets/make_icon.py -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFFFF" android:fillType="evenOdd" android:pathData="{path}" />
</vector>
''')


if __name__ == '__main__':
    main()
