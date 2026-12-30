/* Deco Launcher's icon: a white television on olive, the music's wave of lamps in copper on it and a second screen see-through behind.
 *
 *     node assets/make_icon.js [<file.png>]      writes the app's icons, or one 512 px picture of it (needs Playwright and its Chromium)
 *     node assets/make_icon.js banner <font file>      writes the TV's banner, the mark with Deco beside it
 *
 * Its units are 512 across what launchers show, about the middle 72 dp of the adaptive icon's 108. It stands where the eye puts its
 * middle, by what each part weighs, not where its box does. The drawing is Budgetwise's way: white that fades to a tint of the ground, one part in the accent,
 * see-through parts behind and a soft shade.
 */
'use strict';
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), RES = path.join(ROOT, 'app/src/main/res');
const PARTS = [ // back to front; turn: degrees and what it turns about
  { fill: 'clear', much: 0.34, turn: [-10, 262, 197], d: 'M154 72H370A52 52 0 0 1 422 124V270A52 52 0 0 1 370 322H154A52 52 0 0 1 102 270V124A52 52 0 0 1 154 72Z' },
  { fill: 'clear', much: 0.5, d: 'M192 372H320A16 16 0 0 1 336 388V388A16 16 0 0 1 320 404H192A16 16 0 0 1 176 388V388A16 16 0 0 1 192 372Z' },
  { fill: 'white', d: 'M134 106H378Q434 106 434 162V290Q434 346 378 346H134Q78 346 78 290V162Q78 106 134 106Z' },
  { fill: 'lamps', d: 'M166 210H178A10 10 0 0 1 188 220V232A10 10 0 0 1 178 242H166A10 10 0 0 1 156 232V220A10 10 0 0 1 166 210ZM208 168H220A10 10 0 0 1 230 178V190A10 10 0 0 1 220 200H208A10 10 0 0 1 198 190V178A10 10 0 0 1 208 168ZM208 210H220A10 10 0 0 1 230 220V232A10 10 0 0 1 220 242H208A10 10 0 0 1 198 232V220A10 10 0 0 1 208 210ZM208 252H220A10 10 0 0 1 230 262V274A10 10 0 0 1 220 284H208A10 10 0 0 1 198 274V262A10 10 0 0 1 208 252ZM250 126H262A10 10 0 0 1 272 136V148A10 10 0 0 1 262 158H250A10 10 0 0 1 240 148V136A10 10 0 0 1 250 126ZM250 168H262A10 10 0 0 1 272 178V190A10 10 0 0 1 262 200H250A10 10 0 0 1 240 190V178A10 10 0 0 1 250 168ZM250 210H262A10 10 0 0 1 272 220V232A10 10 0 0 1 262 242H250A10 10 0 0 1 240 232V220A10 10 0 0 1 250 210ZM250 252H262A10 10 0 0 1 272 262V274A10 10 0 0 1 262 284H250A10 10 0 0 1 240 274V262A10 10 0 0 1 250 252ZM250 294H262A10 10 0 0 1 272 304V316A10 10 0 0 1 262 326H250A10 10 0 0 1 240 316V304A10 10 0 0 1 250 294ZM292 168H304A10 10 0 0 1 314 178V190A10 10 0 0 1 304 200H292A10 10 0 0 1 282 190V178A10 10 0 0 1 292 168ZM292 210H304A10 10 0 0 1 314 220V232A10 10 0 0 1 304 242H292A10 10 0 0 1 282 232V220A10 10 0 0 1 292 210ZM292 252H304A10 10 0 0 1 314 262V274A10 10 0 0 1 304 284H292A10 10 0 0 1 282 274V262A10 10 0 0 1 292 252ZM334 210H346A10 10 0 0 1 356 220V232A10 10 0 0 1 346 242H334A10 10 0 0 1 324 232V220A10 10 0 0 1 334 210Z' },
];
const CENTRE = [256, 230], SIZE = 1; // the mark's middle, and how large it stands
const CLEAR = '#D3DDA0';

const blend = (id, [x1, y1, x2, y2], stops) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}">${stops.map(([at, c]) => `<stop offset="${at}" stop-color="${c}"/>`).join('')}</linearGradient>`;
const DEFS = `<defs>${blend('ground', [0, 0, 0, 512], [[0, '#3E4420'], [1, '#0A0C05']])}
  ${blend('white', [0, 110, 0, 340], [[0, '#FFFFFF'], [.35, '#FDFEFC'], [.6, '#F6F7F0'], [.82, '#EBEDDD'], [1, '#E0E4CB']])}
  ${blend('accent', [0, 126, 0, 326], [[0, '#FFC98A'], [1, '#D7743A']])}
  <filter id="shade" filterUnits="userSpaceOnUse" x="-60" y="-60" width="640" height="640" color-interpolation-filters="sRGB"><feDropShadow dx="0" dy="13" stdDeviation="13" flood-color="#000" flood-opacity=".4"/></filter></defs>`;
const GROUP = {}; // parts of one light share their shade, so none falls on its neighbour
for (const p of PARTS) (GROUP[p.fill] ||= []).push(p);
const about = ({ turn, size = 1 }) => (turn ? ` transform="rotate(${turn.join(' ')})"` : size !== 1 ? ` transform="translate(256 256) scale(${size}) translate(-256 -256)"` : '');
const MARK = `<g transform="translate(256 256) scale(${SIZE}) translate(${-CENTRE[0]} ${-CENTRE[1]})">${Object.entries(GROUP).map(([fill, parts]) => fill === 'clear'
  ? parts.map((p) => `<path d="${p.d}" fill="${CLEAR}" fill-opacity="${p.much}" fill-rule="evenodd"${about(p)}/>`).join('')
  : `<g${fill === 'lamps' ? '' : ' filter="url(#shade)"'}>${parts.map((p) => `<path d="${p.d}" fill="url(#${fill === 'white' ? 'white' : 'accent'})"${about(p)}/>`).join('')}</g>`).join('')}</g>`;
const GROUND = '<rect x="-128" y="-128" width="768" height="768" fill="url(#ground)"/>';
const SHOWN = [0, 512], WHOLE = [-128, 768];

/** The silhouette for themed icons, on the 108 grid: the see-through parts see-through, as in the icon. */
function silhouette() {
  const k = 72 / 512, two = (n) => +n.toFixed(5);
  const path = ({ fill, much, turn, size = 1, d }) => {
    const p = `<path android:fillColor="#FFFFFFFF"${fill === 'clear' ? ` android:fillAlpha="${Math.max(.3, much)}" android:fillType="evenOdd"` : ''} android:pathData="${d}" />`;
    if (turn) return `<group android:rotation="${turn[0]}" android:pivotX="${turn[1]}" android:pivotY="${turn[2]}">${p}</group>`;
    return size !== 1 ? `<group android:scaleX="${size}" android:scaleY="${size}" android:pivotX="256" android:pivotY="256">${p}</group>` : p;
  };
  // One colour can't show lamps on a screen, so they are cut out of it, and the screen behind stays away.
  const [, stand, screen, lamps] = PARTS, parts = [stand, { fill: 'cut', d: screen.d + lamps.d }];
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- The themed icon's silhouette: a television with the music's wave, drawn by assets/make_icon.js -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="${two(54 - CENTRE[0] * SIZE * k)}" android:translateY="${two(54 - CENTRE[1] * SIZE * k)}" android:scaleX="${two(SIZE * k)}" android:scaleY="${two(SIZE * k)}">
${parts.map((p) => '        ' + path(p)).join('\n')}
    </group>
</vector>
`.replace(/(<path android:fillColor="#FFFFFFFF") (android:pathData)/, '$1 android:fillType="evenOdd" $2');
}

(async () => {
  const browser = await chromium.launch(), page = await browser.newPage();
  const shoot = async (file, w, h, inner, quality = 1) => {
    await page.setViewportSize({ width: w, height: h });
    await page.setContent(`<style>html,body{margin:0;background:none}svg{display:block}</style>${inner}`);
    await page.evaluate(() => document.fonts.load('10px Banner'));
    let shot = await page.screenshot({ omitBackground: true });
    if (file && file.endsWith('.webp')) { // Chromium writes the file; quality 1 keeps every pixel
      const url = await page.evaluate(async ([png, quality]) => {
        const img = new Image();
        img.src = png;
        await img.decode();
        const c = Object.assign(document.createElement('canvas'), { width: img.width, height: img.height });
        c.getContext('2d').drawImage(img, 0, 0);
        return c.toDataURL('image/webp', quality);
      }, ['data:image/png;base64,' + shot.toString('base64'), quality]);
      shot = Buffer.from(url.split(',')[1], 'base64');
    }
    if (file) fs.writeFileSync(file, shot);
    return shot;
  };
  const draw = (file, px, { view = SHOWN, mark = true, back = true, round = 0, quality }) => shoot(file, px, px,
    `<svg width="${px}" height="${px}" viewBox="${view[0]} ${view[0]} ${view[1]} ${view[1]}" style="border-radius:${round * 100}%">${DEFS}${back ? GROUND : ''}${mark ? MARK : ''}</svg>`, quality);
  if (process.argv[2] === 'banner') {
    const face = fs.readFileSync(process.argv[3], 'base64');
    for (const [folder, w] of [['xhdpi', 320], ['xxxhdpi', 640]]) await shoot(path.join(RES, `drawable-${folder}`, 'banner.webp'), w, w * 9 / 16,
      `<style>@font-face{font-family:Banner;src:url(data:font/woff2;base64,${face})}</style><svg width="${w}" height="${w * 9 / 16}" viewBox="0 0 640 360">${DEFS}
        <g transform="scale(1.25 .703125)"><rect width="512" height="512" fill="url(#ground)"/></g><g transform="translate(32 30) scale(.586)">${MARK}</g>
        <text x="336" y="214" font-family="Banner" font-size="100" fill="#F4F3E6">Deco</text></svg>`);
  } else if (process.argv[2]) await draw(process.argv[2], 512, { round: .22 });
  else {
    for (const [dpi, k] of [['mdpi', 1], ['hdpi', 1.5], ['xhdpi', 2], ['xxhdpi', 3], ['xxxhdpi', 4]]) {
      const to = (name) => path.join(RES, `mipmap-${dpi}`, name + '.webp');
      await draw(to('ic_launcher_foreground'), 108 * k, { view: WHOLE, back: false });
      await draw(to('ic_launcher_background'), 108 * k, { view: WHOLE, mark: false });
    }
    await draw(path.join(ROOT, 'docs/icon.png'), 512, { round: .22 });
    fs.writeFileSync(path.join(RES, 'drawable/ic_launcher_monochrome.xml'), silhouette());
  }
  await browser.close();
})();
