"""Deco Launcher's icon and TV banner (4.0), in Nova's app icon family (Nova_Visuals' tools/app_icon.py, copied beside
this file as assets/app_icon.py): on the family's light in steel, a television on its stand drawn in one white line, a bar on
its screen as the chosen tile's line. The banner is the mark on the same ground
with DECO in spaced Futura capitals beside it. Until 3.04 a TV in a crystal ball.

Writes, run from the launcher folder (needs numpy and Pillow):
  app/src/main/res/mipmap-*dpi/ic_launcher_{background,foreground}.webp   the adaptive icon's layers
  app/src/main/res/drawable/ic_launcher_monochrome.xml                    the themed-icon silhouette
  app/src/main/res/drawable-{xhdpi,xxxhdpi}/banner.webp                   the TV banner (320 x 180, 640 x 360)
  docs/icon.png                                                           the icon for the README

    python3 assets/make_icon.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import app_icon as A  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # the launcher folder
RES = os.path.join(ROOT, 'app/src/main/res')
FONT = os.path.join(RES, 'font/futura_bold.otf')


def main():
    A.write_res('tv', RES)
    for folder, (w, h) in (('drawable-xhdpi', (320, 180)), ('drawable-xxxhdpi', (640, 360))):
        A.banner('tv', os.path.join(RES, folder, 'banner.webp'), w, h, 'Deco', font=FONT)
    A.render('tv', 512, A.LEGACY, shape=0.22).save(os.path.join(ROOT, 'docs/icon.png'))


if __name__ == '__main__':
    main()
