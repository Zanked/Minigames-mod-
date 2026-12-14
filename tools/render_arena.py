"""Isometric + top-down preview of a structure .nbt (approximate block colours)."""
import sys, json, nbtlib
from PIL import Image, ImageDraw, ImageFilter

C = {  # name -> top colour (sides are shaded automatically)
    "grass_block": (126, 186, 92), "dirt": (134, 96, 67), "calcite": (222, 223, 219), "tuff": (108, 109, 102),
    "dripstone_block": (134, 107, 92), "smooth_basalt": (72, 72, 78), "smooth_sandstone": (223, 214, 170),
    "bamboo_planks": (214, 190, 86), "bamboo_mosaic": (200, 174, 74), "waxed_oxidized_cut_copper": (84, 164, 136),
    "waxed_oxidized_copper": (82, 160, 132), "cherry_planks": (226, 178, 172), "pink_terracotta": (162, 78, 79),
    "light_blue_terracotta": (114, 109, 138), "packed_ice": (141, 180, 250), "smooth_quartz": (235, 229, 222),
    "chiseled_quartz_block": (231, 226, 218), "diamond_block": (98, 237, 228), "emerald_block": (42, 203, 88),
    "amethyst_block": (134, 98, 191), "amethyst_cluster": (163, 126, 207), "birch_planks": (192, 175, 121),
    "smooth_quartz_stairs": (235, 229, 222), "stripped_cherry_log": (215, 145, 148), "cherry_log": (54, 33, 44),
    "cherry_slab": (226, 178, 172), "cherry_leaves": (229, 172, 196), "pink_petals": (240, 170, 200),
    "birch_fence": (192, 175, 121), "lantern": (250, 200, 100), "dandelion": (255, 236, 79),
    "lily_of_the_valley": (240, 240, 240), "pink_tulip": (240, 160, 200), "cornflower": (70, 110, 220),
    "allium": (180, 120, 220), "azure_bluet": (230, 240, 240), "flowering_azalea": (118, 160, 70),
    "yellow_bed": (248, 199, 39), "lime_bed": (128, 199, 31), "pink_bed": (243, 139, 170), "light_blue_bed": (58, 179, 218),
    "yellow_carpet": (248, 199, 39), "lime_carpet": (128, 199, 31), "pink_carpet": (243, 139, 170), "light_blue_carpet": (58, 179, 218),
}
SMALL = {"pink_petals": .12, "birch_fence": .35, "lantern": .45, "dandelion": .4, "lily_of_the_valley": .4,
         "pink_tulip": .45, "cornflower": .45, "allium": .45, "azure_bluet": .35, "amethyst_cluster": .5}
FLAT = {"yellow_carpet", "lime_carpet", "pink_carpet", "light_blue_carpet", "pink_petals"}
HALF = {"cherry_slab", "smooth_quartz_stairs", "yellow_bed", "lime_bed", "pink_bed", "light_blue_bed"}

nbt = nbtlib.load(sys.argv[1])
pal = [str(p["Name"]).split(":")[1] for p in nbt["palette"]]
B = {(int(b["pos"][0]), int(b["pos"][1]), int(b["pos"][2])): pal[int(b["state"])] for b in nbt["blocks"]}
sx, sy, sz = [int(v) for v in nbt["size"]]
meta = json.load(open(sys.argv[2])) if len(sys.argv) > 2 else None

def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)
def solid(p): n = B.get(p); return n is not None and n not in SMALL and n not in FLAT and n not in HALF

def iso(rot, path, scale=7):
    # rotate the map around Y so we can look from different corners
    def R(x, z):
        for _ in range(rot): x, z = sz - 1 - z, x
        return x, z
    W, H = int((sx + sz) * scale * 1.0) + 40, int((sx + sz) * scale * 0.5 + sy * scale * 1.15) + 60
    img = Image.new("RGB", (W, H), (240, 238, 234)); d = ImageDraw.Draw(img)
    ox, oy = W / 2, sy * scale * 1.15 + 30
    def P(x, y, z): return (ox + (x - z) * scale, oy + (x + z) * scale * 0.5 - y * scale * 1.15)
    items = []
    for (x, y, z), n in B.items():
        rx, rz = R(x, z); items.append((rx + rz + y * 0.01, rx, y, rz, n, (x, y, z)))
    items.sort()
    # neighbour test in rotated space
    RB = {}
    for _, rx, y, rz, n, _o in items: RB[(rx, y, rz)] = n
    def rsolid(p): n = RB.get(p); return n is not None and n not in SMALL and n not in FLAT and n not in HALF
    for _, x, y, z, n, _o in items:
        c = C.get(n, (255, 0, 255))
        s = SMALL.get(n, 1.0); h = 0.12 if n in FLAT else (0.5 if n in HALF else 1.0)
        if n in SMALL and n not in FLAT: h = s * 1.4
        m = (1 - s) / 2
        x0, x1, z0, z1, y0, y1 = x + m, x + 1 - m, z + m, z + 1 - m, y, y + h
        if not rsolid((x, y + 1, z)) or h < 1:
            d.polygon([P(x0, y1, z0), P(x1, y1, z0), P(x1, y1, z1), P(x0, y1, z1)], fill=c)
        if not rsolid((x + 1, y, z)) or s < 1 or h < 1:
            d.polygon([P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1)], fill=shade(c, .78))
        if not rsolid((x, y, z + 1)) or s < 1 or h < 1:
            d.polygon([P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1)], fill=shade(c, .64))
    bbox = Image.eval(img, lambda v: 255 - v).getbbox() if False else None
    bb = Image.eval(img, lambda v: 0 if v > 230 else 255).convert("L").getbbox()
    if bb: img = img.crop((bb[0]-20, bb[1]-20, bb[2]+20, bb[3]+20))
    img.save(path)

def top(path, scale=8):
    img = Image.new("RGB", (sx * scale, sz * scale), (40, 44, 60)); d = ImageDraw.Draw(img)
    hm = {}
    for (x, y, z), n in B.items():
        if (x, z) not in hm or y > hm[(x, z)][0]: hm[(x, z)] = (y, n)
    for (x, z), (y, n) in hm.items():
        c = shade(C.get(n, (255, 0, 255)), 0.75 + 0.25 * y / sy)
        d.rectangle([x * scale, z * scale, x * scale + scale - 1, z * scale + scale - 1], fill=c)
    if meta:
        def dot(p, col, r=6, label=None):
            X, Z = p[0] * scale, p[2] * scale
            d.ellipse([X - r, Z - r, X + r, Z + r], fill=col, outline=(20, 20, 20), width=2)
        for t in meta["teams"].values():
            dot(t["spawn"], (255, 255, 255)); dot(t["generator"], (200, 200, 200))
            dot(t["item_shop"], (255, 170, 60)); dot(t["upgrade_shop"], (170, 90, 255))
            b = t["bed"][1]; dot([b[0] + .5, 0, b[2] + .5], (230, 40, 40))
        for p in meta["diamond_generators"]: dot(p, (80, 240, 240), 8)
        for p in meta["emerald_generators"]: dot(p, (40, 220, 90), 8)
    img.save(path)

if __name__ == "__main__":
    iso(0, "iso_a.png", 10); iso(2, "iso_b.png", 10); top("top.png")
