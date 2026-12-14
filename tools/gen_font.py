"""SDF-атлас шрифта Nunito (латиница + кириллица, 2 начертания) для плавного текста любого размера."""
import sys, os, io
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from fontTools.ttLib import TTFont
from scipy.ndimage import distance_transform_edt

SRC, OUT = sys.argv[1], sys.argv[2]
BASE, SPREAD, UP = 40, 6, 4          # размер em в атласе, запас поля, сверхвыборка
chars = [chr(c) for c in range(32, 127)] + [chr(c) for c in range(0x410, 0x450)] + ["Ё", "ё"] + list("—–«»…•°№×←→↑↓·±")
weights = [("b", 700), ("h", 900)]

def ttf(path):
    f = TTFont(path); f.flavor = None
    b = io.BytesIO(); f.save(b); b.seek(0)
    return b.getvalue(), set(f.getBestCmap().keys())

glyphs = []  # (weight, ch, sdf array, xoff, yoff, adv)
meta = {}
for wk, wv in weights:
    fonts = []
    for sub in ("latin", "cyrillic"):
        data, cmap = ttf(f"{SRC}/nunito-{sub}-{wv}-normal.woff")
        fonts.append((ImageFont.truetype(io.BytesIO(data), BASE * UP), ImageFont.truetype(io.BytesIO(data), BASE), cmap))
    asc, desc = fonts[0][1].getmetrics()
    meta[wk] = (asc, desc)
    for ch in chars:
        fh = fl = None
        for big, small, cmap in fonts:
            if ord(ch) in cmap:
                fh, fl = big, small
                break
        if fh is None:
            continue
        adv = fh.getlength(ch) / UP
        bb = fh.getbbox(ch)
        if ch == " " or bb[2] <= bb[0]:
            glyphs.append((wk, ch, None, 0, 0, adv))
            continue
        pad = SPREAD * UP
        w = bb[2] - bb[0] + pad * 2; h = bb[3] - bb[1] + pad * 2
        w += (-w) % UP; h += (-h) % UP
        img = Image.new("L", (w, h), 0)
        ImageDraw.Draw(img).text((pad - bb[0], pad - bb[1]), ch, font=fh, fill=255)
        a = np.asarray(img) > 127
        din = distance_transform_edt(a); dout = distance_transform_edt(~a)
        d = (dout - din) / UP           # >0 снаружи (в пикселях атласа)
        d = d.reshape(h // UP, UP, w // UP, UP).mean(axis=(1, 3))
        v = np.clip(0.5 - d / (2 * SPREAD), 0, 1)
        glyphs.append((wk, ch, (v * 255).astype(np.uint8), (bb[0] - pad) / UP, (bb[1] - pad) / UP, adv))

# упаковка полками
AW = 1024
glyphs.sort(key=lambda g: -(g[2].shape[0] if g[2] is not None else 0))
x = y = rowh = 0
place = []
for g in glyphs:
    if g[2] is None:
        place.append((g, 0, 0)); continue
    h, w = g[2].shape
    if x + w + 1 > AW:
        x = 0; y += rowh + 1; rowh = 0
    place.append((g, x, y)); x += w + 1; rowh = max(rowh, h)
AH = 1 << (y + rowh).bit_length()
atlas = np.zeros((AH, AW), np.uint8)
lines = [f"atlas {AW} {AH} {BASE} {SPREAD}"]
for wk, (asc, desc) in meta.items():
    lines.append(f"weight {wk} {asc} {desc}")
for (wk, ch, arr, xo, yo, adv), px, py in place:
    if arr is not None:
        h, w = arr.shape
        atlas[py:py + h, px:px + w] = arr
    else:
        w = h = 0
    lines.append(f"g {wk} {ord(ch)} {px} {py} {w} {h} {xo:.2f} {yo:.2f} {adv:.2f}")
rgba = np.dstack([np.full_like(atlas, 255)] * 3 + [atlas])
rgba[..., 0] = atlas
Image.fromarray(rgba, "RGBA").save(f"{OUT}/ui.png")
open(f"{OUT}/ui.txt", "w").write("\n".join(lines) + "\n")
print("atlas", AW, AH, "glyphs", len(place))
