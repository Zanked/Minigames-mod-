import sys, json, nbtlib
from PIL import Image, ImageDraw
nbt = nbtlib.load(sys.argv[1]); meta = json.load(open(sys.argv[2]))
pal = [str(p["Name"]).split(":")[1] for p in nbt["palette"]]
B = {(int(b["pos"][0]), int(b["pos"][1]), int(b["pos"][2])): pal[int(b["state"])] for b in nbt["blocks"]}
sx, sy, sz = [int(v) for v in nbt["size"]]
S = 12
COL = {"grass_block": (110, 170, 80), "dirt_path": (170, 150, 100), "dark_oak_planks": (70, 48, 30), "spruce_planks": (115, 85, 50),
       "stripped_spruce_log": (120, 90, 55), "bookshelf": (150, 90, 60), "red_carpet": (170, 40, 40), "oak_leaves": (60, 120, 40),
       "barrier": (40, 40, 60), "water": (60, 110, 220), "stone_bricks": (120, 120, 120), "dark_oak_stairs": (90, 60, 40),
       "glass_pane": (190, 220, 230), "dark_oak_fence": (60, 40, 25), "red_wool": (180, 40, 40), "white_wool": (230, 230, 230),
       "quartz_block": (235, 230, 225), "furnace": (100, 100, 100), "smoker": (90, 80, 70), "lever": (255, 255, 0)}
def floor_img(y0, y1, path):
    img = Image.new("RGB", (sx * S, sz * S), (20, 20, 30)); d = ImageDraw.Draw(img)
    for x in range(sx):
        for z in range(sz):
            top = None
            for y in range(y1, y0 - 2, -1):
                n = B.get((x, y, z))
                if n and n not in ("glowstone", "lantern", "chain"):
                    top = (y, n); break
            if not top: continue
            y, n = top
            c = COL.get(n, (200, 120, 200))
            if y >= y0 + 1 and n not in ("red_carpet", "dark_oak_pressure_plate"): c = tuple(int(v * 0.55) for v in c)
            d.rectangle([x * S, z * S, x * S + S - 1, z * S + S - 1], fill=c)
    def dot(p, col, r=4):
        X, Z = p[0] * S, p[2] * S
        d.ellipse([X - r, Z - r, X + r, Z + r], fill=col, outline=(0, 0, 0))
    for p in meta["gold"]:
        if y0 <= p[1] <= y1: dot(p, (255, 215, 0))
    for p in meta["spawns"]:
        if y0 <= p[1] <= y1: dot(p, (255, 255, 255), 6)
    for p in meta["hide"]:
        if y0 <= p[1] <= y1: dot(p, (160, 80, 255), 6)
    for s in meta["secrets"]:
        for b in s["blocks"]:
            if y0 <= b[1] <= y1: d.rectangle([b[0]*S+2, b[2]*S+2, b[0]*S+S-3, b[2]*S+S-3], outline=(0, 255, 255), width=2)
    for g in meta["gates"]:
        for b in g["blocks"]:
            if y0 <= b[1] <= y1: d.rectangle([b[0]*S+3, b[2]*S+3, b[0]*S+S-4, b[2]*S+S-4], outline=(255, 80, 0), width=2)
    img.save(path)
floor_img(1, 4, "mansion_ground.png"); floor_img(6, 9, "mansion_upper.png")
