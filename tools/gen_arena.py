"""Pastel 4-team BedWars arena -> structure .nbt + arena.json metadata.

World frame: centre of the map is (0, 0); islands' top surface is at y = T.
Teams sit on the four axes and face the centre.  Every island is generated once in a
local frame (u = sideways, f = towards the centre) and rotated, so all teams are identical.
"""
import json, math, random
import nbtlib
from nbtlib.tag import Compound, List, Int, String

T = 14                       # top surface height inside the structure
TEAM_DIST = 42               # centre -> team island centre
DIA_POS = 27                 # diamond islands at (+-27, +-27)

blocks = {}                  # (x, y, z) -> (name, props)
def setb(x, y, z, name, **props):
    blocks[(x, y, z)] = (name, {k: str(v).lower() for k, v in props.items()})
def get(x, y, z): return blocks.get((x, y, z))

# ---------------------------------------------------------------- teams
TEAMS = {
    #           dir (towards team from centre)  floor A                        floor B          border                       wool / bed / carpet / flower
    "yellow": dict(d=(0, -1), A="smooth_sandstone", B="bamboo_planks", C="bamboo_mosaic", color="yellow", flower="dandelion"),
    "mint":   dict(d=(1, 0),  A="waxed_oxidized_cut_copper", B="calcite", C="waxed_oxidized_copper", color="lime", flower="lily_of_the_valley"),
    "pink":   dict(d=(0, 1),  A="cherry_planks", B="calcite", C="pink_terracotta", color="pink", flower="pink_tulip"),
    "blue":   dict(d=(-1, 0), A="light_blue_terracotta", B="calcite", C="packed_ice", color="light_blue", flower="cornflower"),
}

def frame(d):
    """local (u, f) -> world (x, z) for a team whose island lies in direction d from the centre.
    f points towards the centre, u is f rotated 90 deg."""
    fx, fz = -d[0], -d[1]
    ux, uz = -fz, fx
    return (fx, fz), (ux, uz)

def facing_of(vx, vz):
    return {(0, -1): "north", (0, 1): "south", (1, 0): "east", (-1, 0): "west"}[(vx, vz)]

# ---------------------------------------------------------------- terrain helpers
rng = random.Random(1234)
UNDER = ["calcite", "calcite", "tuff", "dripstone_block", "calcite", "smooth_basalt"]

def island(cells, wx, wz, depth, seed, top="grass_block"):
    """cells: set of (lx, lz) already in world offsets around (wx, wz). Builds top + tapered underside."""
    r = random.Random(seed)
    cx = sum(c[0] for c in cells) / len(cells); cz = sum(c[1] for c in cells) / len(cells)
    maxd = max(math.hypot(c[0] - cx, c[1] - cz) for c in cells) + 0.5
    for (x, z) in cells:
        setb(x, T, z, top)
        d = math.hypot(x - cx, z - cz) / maxd                       # 0 centre .. 1 edge
        # depth tapers to the edge, with a little hash noise for a hanging-rock look
        h = int(round(depth * (1 - d ** 1.6))) + ((x * 7 + z * 13 + seed) % 3) - 1
        h = max(1, h)
        for k in range(1, h + 1):
            if k <= 2: name = "dirt"
            else: name = UNDER[(x * 3 + z * 5 + k + seed) % len(UNDER)]
            setb(x, T - k, z, name)

def blob(cx, cz, rad, shape="round", lumpy=0.0, seed=0):
    out = set()
    R = int(math.ceil(rad + 2))
    for x in range(-R, R + 1):
        for z in range(-R, R + 1):
            if shape == "round": d = math.hypot(x, z)
            else:  # squircle
                d = (abs(x) ** 4 + abs(z) ** 4) ** 0.25
            wob = lumpy * math.sin(math.atan2(z, x) * 5 + seed)
            if d <= rad + wob: out.add((cx + x, cz + z))
    return out

def cherry_tree(x, z, h=4, leaves="cherry_leaves", log="cherry_log"):
    for k in range(1, h + 1): setb(x, T + k, z, log)
    top = T + h
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in (0, 1):
                if abs(dx) + abs(dz) + dy * 2 <= 3 and not (dx == 0 and dz == 0 and dy == 0):
                    if (dx, dz) != (0, 0) or dy == 1:
                        setb(x + dx, top + dy, z + dz, leaves, persistent="true")
    setb(x, top + 2, z, leaves, persistent="true")
    for (dx, dz) in [(-2, 0), (2, 0), (0, -2), (0, 2)]:
        if get(x + dx, T, z + dz) and get(x + dx, T, z + dz)[0] == "grass_block":
            setb(x + dx, T + 1, z + dz, "pink_petals", flower_amount=3, facing="north")

def lamp(x, z, h=2):
    for k in range(1, h + 1): setb(x, T + k, z, "birch_fence")
    setb(x, T + h + 1, z, "lantern", hanging="false")

meta = {"name": "Pastel Isles", "size": None, "void_y": -10, "teams": {}, "diamond_generators": [], "emerald_generators": []}

# ---------------------------------------------------------------- team islands
for tname, t in TEAMS.items():
    (fx, fz), (ux, uz) = frame(t["d"])
    ox, oz = t["d"][0] * TEAM_DIST, t["d"][1] * TEAM_DIST
    W = lambda u, f: (ox + ux * u + fx * f, oz + uz * u + fz * f)
    # island footprint: squircle 11 wide-ish, elongated along f, + small front tongue
    cells = set()
    for u in range(-11, 12):
        for f in range(-11, 11):
            d = ((abs(u) / 10.5) ** 4 + (abs(f + 0.5) / 10.0) ** 4) ** 0.25
            if d <= 1.0: cells.add(W(u, f))
    for u in range(-3, 4):
        for f in range(10, 13): cells.add(W(u, f))          # front tongue (bridge start)
    island(cells, ox, oz, depth=9, seed=hash(tname) % 97)

    # base floor (checker A/B) with border C
    for u in range(-6, 7):
        for f in range(-8, 6):
            x, z = W(u, f)
            edge = abs(u) == 6 or f in (-8, 5)
            setb(x, T, z, t["C"] if edge else (t["A"] if (u + f) % 2 == 0 else t["B"]))
    # path to the front tongue
    for u in range(-1, 2):
        for f in range(6, 13):
            x, z = W(u, f); setb(x, T, z, t["A"] if (u + f) % 2 == 0 else t["B"])

    # generator pad at the back (iron / gold spawn here)
    for u in range(-1, 2):
        for f in range(-7, -4):
            x, z = W(u, f); setb(x, T, z, "chiseled_quartz_block" if (u, f) == (0, -6) else "smooth_quartz")
    gx, gz = W(0, -6)
    # generator nook: low side walls + lanterns, so the "forge" reads at a glance
    for f in range(-8, -3):
        for side in (-1, 1):
            x, z = W(side * 2, f); setb(x, T + 1, z, t["C"])
    for side in (-1, 1):
        x, z = W(side * 2, -4); setb(x, T + 2, z, "lantern", hanging="false")
    # stepping-stone path from spawn to the shops
    for side in (-1, 1):
        for u in (2, 3):
            x, z = W(side * u, -2); setb(x, T, z, "smooth_quartz")

    # bed, towards the centre, head pointing to the centre
    fx_, fz_ = W(0, 2); hx, hz = W(0, 3)
    face = facing_of(hx - fx_, hz - fz_)
    setb(fx_, T + 1, fz_, f"{t['color']}_bed", part="foot", facing=face, occupied="false")
    setb(hx, T + 1, hz, f"{t['color']}_bed", part="head", facing=face, occupied="false")

    # shops: item shop (left), team upgrades (right) — small carpet stalls
    shops = {}
    for side, key in [(-1, "item_shop"), (1, "upgrade_shop")]:
        for u in range(4, 6):
            for f in range(-3, -1):
                x, z = W(side * u, f); setb(x, T + 1, z, f"{t['color']}_carpet")
        sx, sz = W(side * 4.5, -2.5)
        shops[key] = [sx + 0.5, T + 1, sz + 0.5]
        lx, lz = W(side * 6, -4); lamp(lx, lz)

    # decor: trees at the back corners, flowers, lamps at the front
    for side in (-1, 1):
        tx, tz = W(side * 8, -8); cherry_tree(tx, tz)
        lx, lz = W(side * 3, 9); lamp(lx, lz, 1)
    for (u, f) in [(-9, 3), (9, 3), (-10, -5), (10, -5), (-8, 7), (8, 7)]:
        x, z = W(u, f)
        if get(x, T, z) and get(x, T, z)[0] == "grass_block": setb(x, T + 1, z, "flowering_azalea")
    for (u, f) in [(-9, -2), (9, -2), (-8, 3), (8, 3), (-9, 5), (9, 5), (-7, 8), (7, 8), (-10, 0), (10, 0), (-5, 9), (5, 9)]:
        x, z = W(u, f)
        if get(x, T, z) and get(x, T, z)[0] == "grass_block": setb(x, T + 1, z, t["flower"])

    sx, sz = W(0, -1)
    yaw = {(0, 1): 0, (-1, 0): 90, (0, -1): 180, (1, 0): -90}[(fx, fz)]  # MC yaw: 0 = +Z (south)
    meta["teams"][tname] = {
        "wool": f"{t['color']}_wool",
        "spawn": [sx + 0.5, T + 1, sz + 0.5, yaw],
        "bed": [[fx_, T + 1, fz_], [hx, T + 1, hz]],
        "generator": [gx + 0.5, T + 1, gz + 0.5],
        **shops,
    }

# ---------------------------------------------------------------- diamond islands
for sx_ in (-1, 1):
    for sz_ in (-1, 1):
        cx, cz = sx_ * DIA_POS, sz_ * DIA_POS
        cells = blob(cx, cz, 5.2, "round", lumpy=0.6, seed=sx_ * 3 + sz_)
        island(cells, cx, cz, depth=6, seed=17 + sx_ + 2 * sz_)
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                setb(cx + dx, T, cz + dz, "diamond_block" if (dx, dz) == (0, 0) else "calcite")
        for (dx, dz) in [(-3, 1), (2, -3), (3, 2), (-2, -3), (1, 3)]:
            if get(cx + dx, T, cz + dz) and get(cx + dx, T, cz + dz)[0] == "grass_block":
                setb(cx + dx, T + 1, cz + dz, "allium")
        setb(cx - sx_ * 3, T + 1, cz - sz_ * 3, "amethyst_block")
        setb(cx - sx_ * 3, T + 2, cz - sz_ * 3, "amethyst_cluster", facing="up")
        meta["diamond_generators"].append([cx + 0.5, T + 1, cz + 0.5])

# ---------------------------------------------------------------- centre island
cells = blob(0, 0, 11.5, "squircle", lumpy=0.0)
island(cells, 0, 0, depth=11, seed=5)
for x in range(-6, 7):
    for z in range(-6, 7):
        d = max(abs(x), abs(z))
        setb(x, T, z, "smooth_quartz" if d < 6 else "calcite")
# raised middle platform with stairs
for x in range(-3, 4):
    for z in range(-3, 4):
        setb(x, T + 1, z, "cherry_planks" if (x + z) % 2 == 0 else "birch_planks")
for k in range(-3, 4):
    setb(k, T + 1, -4, "smooth_quartz_stairs", facing="south", half="bottom")
    setb(k, T + 1, 4, "smooth_quartz_stairs", facing="north", half="bottom")
    setb(-4, T + 1, k, "smooth_quartz_stairs", facing="east", half="bottom")
    setb(4, T + 1, k, "smooth_quartz_stairs", facing="west", half="bottom")
for (x, z) in [(-4, -4), (4, -4), (-4, 4), (4, 4)]:
    setb(x, T + 1, z, "smooth_quartz")
# emerald pads
for (x, z) in [(-2, 0), (2, 0)]:
    setb(x, T + 1, z, "emerald_block")
    meta["emerald_generators"].append([x + 0.5, T + 2, z + 0.5])
# pavilion: 4 cherry pillars + leafy roof
for (x, z) in [(-3, -3), (3, -3), (-3, 3), (3, 3)]:
    for k in range(2, 7): setb(x, T + k, z, "stripped_cherry_log")
for x in range(-4, 5):
    for z in range(-4, 5):
        if max(abs(x), abs(z)) <= 4:
            setb(x, T + 7, z, "cherry_slab", type="bottom", waterlogged="false")
for x in range(-3, 4):
    for z in range(-3, 4):
        if abs(x) + abs(z) <= 4: setb(x, T + 8, z, "cherry_leaves", persistent="true")
setb(0, T + 6, 0, "lantern", hanging="true")
# corner trees + flowers on the centre island
for (x, z) in [(-8, -8), (8, -8), (-8, 8), (8, 8)]:
    cherry_tree(x, z, h=5)
for (x, z) in [(-9, 2), (9, -2), (2, 9), (-2, -9), (-9, -3), (9, 3), (3, -9), (-3, 9)]:
    if get(x, T, z) and get(x, T, z)[0] == "grass_block": setb(x, T + 1, z, "azure_bluet")

# ---------------------------------------------------------------- write structure
xs = [p[0] for p in blocks]; ys = [p[1] for p in blocks]; zs = [p[2] for p in blocks]
mnx, mny, mnz = min(xs), min(ys), min(zs)
size = [max(xs) - mnx + 1, max(ys) - mny + 1, max(zs) - mnz + 1]
palette, pidx, blist = [], {}, []
for (x, y, z), (name, props) in sorted(blocks.items()):
    key = (name, tuple(sorted(props.items())))
    if key not in pidx:
        pidx[key] = len(palette)
        c = Compound({"Name": String("minecraft:" + name)})
        if props: c["Properties"] = Compound({k: String(v) for k, v in props.items()})
        palette.append(c)
    blist.append(Compound({"pos": List[Int]([Int(x - mnx), Int(y - mny), Int(z - mnz)]), "state": Int(pidx[key])}))
nbt = nbtlib.File({
    "DataVersion": Int(3955),                                   # Minecraft 1.21.1
    "size": List[Int]([Int(s) for s in size]),
    "palette": List[Compound](palette),
    "blocks": List[Compound](blist),
    "entities": List[Compound]([]),
})
nbt.save("pastel_isles.nbt", gzipped=True)

# metadata in structure-local coordinates
def L(p):
    q = list(p); q[0] -= mnx; q[1] -= mny; q[2] -= mnz; return q
for t in meta["teams"].values():
    for k in ("spawn", "generator", "item_shop", "upgrade_shop"):
        t[k] = L(t[k])
    t["bed"] = [L(b) for b in t["bed"]]
meta["diamond_generators"] = [L(p) for p in meta["diamond_generators"]]
meta["emerald_generators"] = [L(p) for p in meta["emerald_generators"]]
meta["size"] = size
meta["void_y"] = -5   # relative to the structure: below the lowest block
json.dump(meta, open("pastel_isles.json", "w"), indent=2)
print("size", size, "blocks", len(blocks), "palette", len(palette))
