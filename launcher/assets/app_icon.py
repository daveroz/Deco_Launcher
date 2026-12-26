"""Nova's app icons: one family. Each app's one object in a single white line (3.2 dp, square ends and square corners)
with one solid part, on the app's own ground: the cards' light, coming in from the upper right, in a colour of its own.
The light has one shape in every icon; only its colours change (GROUNDS). (Until 26 December 2026 the ground was black,
the line ecru and the solid part burnt sienna.)

    python3 tools/app_icon.py <app> res <res-dir>             the adaptive icon's layers, the legacy icons and the
                                                              themed icon (drawable/ic_launcher_monochrome.xml)
    python3 tools/app_icon.py <app> png <file> <px> [square|round|full|mono]
    python3 tools/app_icon.py <app> banner <file> <width> <height> <label>    an Android TV banner
    python3 tools/app_icon.py sheet <dir>                     every app at 512 px (full, and its themed silhouette)

Apps: budget (BudgetWise), trip (the trip planner), sab (SAB Monitor), loto (LotoLab), fuji (Fuji Remote), worldly
(Worldly) and tv (Deco Launcher). `res` replaces the mipmaps already in the directory in their own format (png or webp) and adds what's
missing as png. Everything is placed on the adaptive icon's 108 dp grid: launchers show about the middle 72 dp, and
each mark keeps inside the 66 dp safe circle."""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

LINE = (0xFF, 0xFF, 0xFF)     # white
W = 3.2                    # the line, dp
H = W / 2


# --- shapes, on the 108 grid. A shape is ('rect', l, t, r, b), ('ring', cx, cy, rx, ry), ('poly', [(x, y), ...]) (filled)
# or ('outline', [(x, y), ...]) (a closed line).
def rect(l, t, r, b):
    return ('rect', l, t, r, b)


def line(*points):
    """An open line of straight runs, square-ended and square-cornered."""
    out = []
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        assert x0 == x1 or y0 == y1, 'runs go across or up and down; use spoke() for a slant'
        out.append(rect(min(x0, x1) - H, min(y0, y1) - H, max(x0, x1) + H, max(y0, y1) + H))
    return out


def frame(l, t, r, b):
    """A rectangle's frame, the line centred on its edge."""
    return line((l, t), (r, t), (r, b), (l, b), (l, t))


def ring(cx, cy, r, ry=None):
    return [('ring', cx, cy, r, ry if ry is not None else r)]


def outline(pts):
    """A closed polygon's line, centred on its edges, with sharp (mitre) corners: for shapes with slanted sides."""
    return [('outline', list(pts))]


def _clockwise(pts):
    area = sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
    return pts if area > 0 else pts[::-1]          # positive: clockwise on screen, y down


def _offset(pts, d):
    """A clockwise polygon moved out by d (in by -d), each corner mitred."""
    out = []
    for i, p1 in enumerate(pts):
        p0, p2 = pts[i - 1], pts[(i + 1) % len(pts)]
        normal = lambda a, b: ((b[1] - a[1]) / math.dist(a, b), -(b[0] - a[0]) / math.dist(a, b))
        n1, n2 = normal(p0, p1), normal(p1, p2)
        bx, by = n1[0] + n2[0], n1[1] + n2[1]
        size = math.hypot(bx, by)
        bx, by = bx / size, by / size
        k = d / (bx * n1[0] + by * n1[1])
        out.append((p1[0] + bx * k, p1[1] + by * k))
    return out


def spoke(cx, cy, r, deg):
    """A line from a centre out to radius r at deg (screen angle: 0 is right, -90 up), its ends cut square."""
    a = math.radians(deg)
    ux, uy = math.cos(a), math.sin(a)
    nx, ny = -uy * H, ux * H
    ex, ey = cx + ux * r, cy + uy * r
    return [('poly', [(cx + nx, cy + ny), (ex + nx, ey + ny), (ex - nx, ey - ny), (cx - nx, cy - ny)])]


def disc(cx, cy, r, n=96):
    """A filled circle."""
    return [('poly', [(cx + r * math.cos(2 * math.pi * i / n), cy + r * math.sin(2 * math.pi * i / n)) for i in range(n)])]


def diamond(cx, cy, d):
    return [('poly', [(cx, cy - d), (cx + d, cy), (cx, cy + d), (cx - d, cy)])]


# --- the family. Each: the line's shapes and the solid part's.
MARKS = {
    # a wallet, its clasp pocket on the right, the snap a coin (until December 2026, as Monthwise: a calendar page).
    # Centred by eye, not by its box: the body sits a dp left of the middle and the belt sticks out 4 dp past it, so
    # the wallet reads as centred
    'budget': dict(
        line=line((74, 46), (74, 37), (32, 37), (32, 73), (74, 73), (74, 64)) + frame(57, 46, 78, 64),
        solid=disc(66, 55, 4.4)),
    # an upright travel case, its pull handle up and two square wheels; the line of the plan's total across it
    'trip': dict(
        line=frame(40, 42, 68, 74) + line((48, 42), (48, 30), (60, 30), (60, 42))
        + [rect(42, 75.6, 47, 79.6), rect(61, 75.6, 66, 79.6)],
        solid=[rect(46, 61, 62, 64.2)]),
    # a weather radar: two range rings and the sweep
    'sab': dict(
        line=ring(54, 54, 23) + ring(54, 54, 11.5),
        solid=spoke(54, 54, 23, -35)),
    # a lab's flask, its lip at the mouth, with a lottery ball inside: the draws, studied
    # (until December 2026 a ball with a seven on it)
    'loto': dict(
        line=outline([(48, 30), (60, 30), (60, 46), (73.5, 75.5), (34.5, 75.5), (48, 46)]) + [rect(44, 28.4, 64, 31.6)],
        solid=disc(54, 65, 7.5)),
    # a rangefinder camera: body, lens, shutter button; the viewfinder solid
    'fuji': dict(
        line=frame(31, 41, 77, 71) + ring(57, 57, 9.5) + line((63, 41), (63, 36), (71, 36), (71, 41)),
        solid=[rect(35.5, 45.6, 45, 50.4)]),
    # Worldly's widgets: three tiles, the fourth turned and solid
    'worldly': dict(
        line=frame(35.5, 35.5, 50.5, 50.5) + frame(35.5, 57.5, 50.5, 72.5) + frame(57.5, 57.5, 72.5, 72.5),
        solid=diamond(65, 43, 9.2)),
    # a television on its stand, the chosen tile's line on it
    'tv': dict(
        line=frame(32, 35, 76, 65) + line((54, 65), (54, 72)) + line((45, 72), (63, 72)),
        solid=[rect(38, 56.4, 52, 59.6)]),
}

# --- the grounds. Each app's colours: the dark corner, the body, the light, the light's edge, the low light.
GROUNDS = {
    'budget': ('#0D1628', '#223D64', '#A65B36', '#CC895A', '#27616E'),    # navy, a sienna light
    'trip': ('#25160A', '#6A461F', '#AF7C36', '#D1A760', '#773C22'),      # amber
    'sab': ('#081C1C', '#18514E', '#348279', '#6DB1A3', '#1E4867'),       # teal
    'loto': ('#19102A', '#442E6B', '#7E5296', '#B283B8', '#2B3C74'),      # purple
    'fuji': ('#111C0E', '#3C5829', '#7D8B3D', '#B6B266', '#1D5444'),      # green
    'worldly': ('#260C10', '#6F2B2F', '#A84F47', '#CC8576', '#512452'),   # red
    'tv': ('#101216', '#3A3F49', '#787E88', '#B1B5BB', '#2E4054'),        # steel
}
EDGE, STRENGTH = 0.095, 0.74   # how soft the light's leading edge is, and how strong the light


def ground(app, w, h=None, view=(0, 0, 108, 108)):
    """The app's ground at w by h, as an array of rgb from 0 to 1: a dark corner at the upper left, the light coming
    in from the upper right and a lower light under it. Blended in linear light."""
    h = h or w
    dark, body, light, crest, low = [(np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)]) / 255) ** 2.2 for c in GROUNDS[app]]
    y, x = np.mgrid[0:h, 0:w]
    u = (view[0] + (x + 0.5) / w * (view[2] - view[0]) - 18) / 72      # 0 to 1 over what a launcher shows
    v = (view[1] + (y + 0.5) / h * (view[3] - view[1]) - 18) / 72

    def ease(q, a, b):
        q = np.clip((q - a) / (b - a), 0, 1)
        return q * q * (3 - 2 * q)

    def fold(at, wave, phase, slope, fade, power):
        s = v - (at + slope * (u - 0.5) + wave * np.sin(2 * np.pi * (u * 0.6 + phase)))
        return np.where(s < 0, np.exp(-(s / EDGE) ** 2), np.exp(-(np.abs(s) / fade) ** power))

    img = np.broadcast_to(dark, (h, w, 3))
    for colour, k in ((body, ease(u * 0.62 + v * 0.5, 0.05, 1.05)),
                      (low, fold(0.98, 0.08, 0.22, -0.62, 0.5, 1.6) * ease(u, 0, 0.8) * 0.85 * STRENGTH),
                      (light, fold(0.30, 0.07, 0.25, -0.78, 0.30, 1.5) * ease(u, 0.18, 0.85) * STRENGTH),
                      (crest, fold(0.30, 0.07, 0.25, -0.78, 0.13, 1.5) * ease(u, 0.45, 1.05) * 0.95 * STRENGTH)):
        img = img + (colour - img) * k[..., None]
    return (img ** (1 / 2.2)).astype(np.float32)


# --- drawing
def _mask(shapes, n, view):
    """The shapes' union as an n by n mask of `view` (l, t, r, b on the grid)."""
    vx, vy = view[0], view[1]
    k = n / (view[2] - view[0])
    out = np.zeros((n, n), np.float32)
    for s in shapes:
        m = Image.new('L', (n, n), 0)
        d = ImageDraw.Draw(m)
        if s[0] == 'rect':
            _, l, t, r, b = s
            d.rectangle([(l - vx) * k, (t - vy) * k, (r - vx) * k - 1, (b - vy) * k - 1], fill=255)
        elif s[0] == 'ring':
            _, cx, cy, rx, ry = s
            box = lambda ex, ey: [(cx - ex - vx) * k, (cy - ey - vy) * k, (cx + ex - vx) * k - 1, (cy + ey - vy) * k - 1]
            d.ellipse(box(rx + H, ry + H), fill=255)
            d.ellipse(box(rx - H, ry - H), fill=0)
        elif s[0] == 'outline':
            pts = _clockwise(s[1])
            d.polygon([((x - vx) * k, (y - vy) * k) for x, y in _offset(pts, H)], fill=255)
            d.polygon([((x - vx) * k, (y - vy) * k) for x, y in _offset(pts, -H)], fill=0)
        else:
            d.polygon([((x - vx) * k, (y - vy) * k) for x, y in s[1]], fill=255)
        out = np.maximum(out, np.asarray(m, np.float32) / 255)
    return out


def render(app, px, view=(0, 0, 108, 108), on_ground=True, shape=None, mono=False):
    """The icon at px by px, showing `view` of the grid, on its ground (or clear), cut to `shape` ('circle', or a
    corner radius as a fraction of the side). mono: the themed icon's silhouette, white on clear."""
    mark = MARKS[app]
    ss = 4
    n = px * ss
    down = lambda m: np.asarray(Image.fromarray((m * 255).astype(np.uint8)).resize((px, px), Image.LANCZOS), np.float32) / 255
    c = down(_mask(mark['line'] + mark['solid'], n, view))
    line_rgb = np.array(LINE, np.float32) / 255
    if on_ground and not mono:
        rgb = ground(app, px, view=view)
        rgb = rgb + (line_rgb - rgb) * c[..., None]
        alpha = np.ones((px, px), np.float32)
    else:
        rgb = np.broadcast_to(line_rgb, (px, px, 3))
        alpha = c

    if shape is not None:
        cut = Image.new('L', (n, n), 0)
        dc = ImageDraw.Draw(cut)
        if shape == 'circle':
            dc.ellipse([0, 0, n - 1, n - 1], fill=255)
        else:
            dc.rounded_rectangle([0, 0, n - 1, n - 1], radius=shape * n, fill=255)
        alpha = alpha * np.asarray(cut.resize((px, px), Image.LANCZOS), np.float32) / 255
    a = np.dstack([rgb, alpha])
    return Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGBA')


def monochrome_xml(app):
    """The themed icon's silhouette as a vector: every shape wound clockwise, rings' holes anticlockwise, so they
    join under the default non-zero fill."""
    mark = MARKS[app]
    f = lambda v: f'{v:.2f}'.rstrip('0').rstrip('.')
    parts = []
    for s in mark['line'] + mark['solid']:
        if s[0] == 'rect':
            _, l, t, r, b = s
            parts.append(f'M{f(l)},{f(t)}H{f(r)}V{f(b)}H{f(l)}Z')
        elif s[0] == 'ring':
            _, cx, cy, rx, ry = s
            for ex, ey, sweep in ((rx + H, ry + H, 1), (rx - H, ry - H, 0)):
                parts.append(f'M{f(cx - ex)},{f(cy)}a{f(ex)},{f(ey)} 0,1 {sweep},{f(2 * ex)},0'
                             f'a{f(ex)},{f(ey)} 0,1 {sweep},{f(-2 * ex)},0Z')
        elif s[0] == 'outline':
            pts = _clockwise(s[1])
            parts.append('M' + 'L'.join(f'{f(x)},{f(y)}' for x, y in _offset(pts, H)) + 'Z')
            parts.append('M' + 'L'.join(f'{f(x)},{f(y)}' for x, y in _offset(pts, -H)[::-1]) + 'Z')
        else:
            pts = s[1]
            area = sum(x0 * y1 - x1 * y0 for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]))
            if area < 0:                                  # anticlockwise on screen: turn it round
                pts = pts[::-1]
            parts.append('M' + 'L'.join(f'{f(x)},{f(y)}' for x, y in pts) + 'Z')
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The themed icon's silhouette, generated by Nova's tools/app_icon.py ({app}) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFFFF" android:pathData="{''.join(parts)}" />
</vector>
'''


def _image(rgb):
    return Image.fromarray((np.clip(rgb, 0, 1) * 255 + 0.5).astype(np.uint8)).convert('RGBA')


LEGACY = (18, 18, 90, 90)      # what a legacy (pre-adaptive) icon shows of the grid


def write_res(app, res):
    """Replace the launcher icons in res, keeping each file's format; add what a set lacks as png."""
    for dpi, k in (('mdpi', 1), ('hdpi', 1.5), ('xhdpi', 2), ('xxhdpi', 3), ('xxxhdpi', 4)):
        folder = os.path.join(res, f'mipmap-{dpi}')
        os.makedirs(folder, exist_ok=True)
        have = {os.path.splitext(f)[0]: os.path.splitext(f)[1] for f in os.listdir(folder)}
        ext = lambda name: have.get(name, '.png')
        fg, legacy = round(108 * k), round(48 * k)
        images = {
            'ic_launcher_foreground': render(app, fg, on_ground=False),
            'ic_launcher_background': _image(ground(app, fg)),
        }
        if 'ic_launcher' in have or not have:
            images['ic_launcher'] = render(app, legacy, LEGACY, shape=0.22)
        if 'ic_launcher_round' in have or not have:
            images['ic_launcher_round'] = render(app, legacy, LEGACY, shape='circle')
        for name, img in images.items():
            path = os.path.join(folder, name + ext(name))
            if path.endswith('.webp'):
                img.save(path, 'WEBP', lossless=True)
            else:
                img.save(path)
    os.makedirs(os.path.join(res, 'drawable'), exist_ok=True)
    with open(os.path.join(res, 'drawable', 'ic_launcher_monochrome.xml'), 'w') as fh:
        fh.write(monochrome_xml(app))


def png(app, path, px, kind='square'):
    if kind == 'square':
        img = render(app, px, LEGACY, shape=0.22)
    elif kind == 'round':
        img = render(app, px, LEGACY, shape='circle')
    elif kind == 'mono':
        img = render(app, px, mono=True)
    else:
        img = render(app, px)
    img.save(path)


def banner(app, path, w, h, label, font=None):
    """An Android TV banner: the mark at the left on the app's ground, its name in spaced capitals beside it."""
    img = _image(ground(app, w, h, LEGACY))
    side = round(h * 0.72)
    mark = render(app, side, LEGACY, on_ground=False)
    img.alpha_composite(mark, (round(h * 0.18), (h - side) // 2))
    d = ImageDraw.Draw(img)
    size = round(h * 0.17)
    face = None
    for f in [font] + [os.path.join(os.path.dirname(__file__), '..', 'fonts', n) for n in ('futura100-bold.otf',)]:
        if f and os.path.exists(f):
            face = ImageFont.truetype(f, size)
            break
    face = face or ImageFont.load_default()
    text = ' '.join(label.upper())                          # spaced capitals, the display's labels
    x = round(h * 0.18) + side + round(h * 0.08)
    box = d.textbbox((0, 0), text, font=face)
    d.text((x, (h - (box[3] - box[1])) // 2 - box[1]), text, fill=LINE + (255,), font=face)
    img.save(path)


def main():
    a = sys.argv[1:]
    if a[0] == 'sheet':
        os.makedirs(a[1], exist_ok=True)
        for app in MARKS:
            render(app, 512).save(os.path.join(a[1], f'{app}.png'))
            render(app, 512, mono=True).save(os.path.join(a[1], f'{app}-mono.png'))
        return
    app, what = a[0], a[1]
    if what == 'res':
        write_res(app, a[2])
    elif what == 'png':
        png(app, a[2], int(a[3]), a[4] if len(a) > 4 else 'square')
    elif what == 'banner':
        banner(app, a[2], int(a[3]), int(a[4]), a[5], a[6] if len(a) > 6 else None)


if __name__ == '__main__':
    main()
