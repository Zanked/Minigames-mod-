"""Murder Mystery map "Mansion" -> structure .nbt + json markup.

Local frame: x 0..50, z 0..38, ground (grass / floor) at y = 0, players stand at y = 1.
Ground floor interior y 1..4, upper floor surface y = 5 (stand at y = 6), roof y = 10.
"""
import json, math, random
import nbtlib
from nbtlib.tag import Compound, List, Int, String

W, D = 50, 38
blocks = {}


def setb(x, y, z, name, **props):
    blocks[(x, y, z)] = (name, {k: str(v).lower() for k, v in props.items()})


def fill(x1, y1, z1, x2, y2, z2, name, **props):
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                setb(x, y, z, name, **props)


def clear(x1, y1, z1, x2, y2, z2):
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                blocks.pop((x, y, z), None)


def get(x, y, z):
    return blocks.get((x, y, z), (None,))[0]


rng = random.Random(7)
meta = {"name": "Mansion", "spawns": [], "gold": [], "hide": [], "waypoints": [], "gates": [], "secrets": []}

# ------------------------------------------------------------------ garden
for x in range(W + 1):
    for z in range(D + 1):
        setb(x, 0, z, "grass_block")
# invisible walls around the garden (vanilla barrier) + hedge inside them
for x in range(W + 1):
    for z in (0, D):
        fill(x, 1, z, x, 12, z, "barrier")
for z in range(D + 1):
    for x in (0, W):
        fill(x, 1, z, x, 12, z, "barrier")
for x in range(1, W):
    for z in (1, D - 1):
        fill(x, 1, z, x, 2, z, "oak_leaves", persistent="true")
for z in range(1, D):
    for x in (1, W - 1):
        fill(x, 1, z, x, 2, z, "oak_leaves", persistent="true")
# paths around the house
for x in range(3, W - 2):
    for z in (3, 4, D - 4, D - 3):
        setb(x, 0, z, "dirt_path")
for z in range(3, D - 2):
    for x in (3, 4, W - 4, W - 3):
        setb(x, 0, z, "dirt_path")
for x in range(23, 28):
    for z in range(32, D - 2):
        setb(x, 0, z, "dirt_path")
# fountain in the front garden
fill(12, 0, 33, 16, 0, 35, "stone_bricks")
fill(12, 1, 33, 16, 1, 35, "stone_brick_wall")
clear(13, 1, 34, 15, 1, 34)
fill(13, 0, 34, 15, 0, 34, "water")
# small hedge maze patches (alternative routes outside)
for (x, z) in [(36, 34), (37, 34), (38, 34), (40, 34), (41, 34), (36, 35), (41, 35), (8, 2), (9, 2), (40, 2), (41, 2)]:
    fill(x, 1, z, x, 2, z, "oak_leaves", persistent="true")
# lamps in the garden
for (x, z) in [(5, 5), (W - 5, 5), (5, D - 5), (W - 5, D - 5), (22, 35), (28, 35)]:
    fill(x, 1, z, x, 2, z, "dark_oak_fence")
    setb(x, 3, z, "lantern", hanging="false")
# gazebo (garden hide spot)
fill(38, 1, 2, 38, 3, 2, "stripped_birch_log")
for (x, z) in [(44, 33), (47, 33), (44, 36), (47, 36)]:
    fill(x, 1, z, x, 3, z, "stripped_birch_log")
fill(44, 4, 33, 47, 4, 36, "birch_slab", type="bottom", waterlogged="false")
meta["hide"].append([45.5, 1, 34.5])

# ------------------------------------------------------------------ house shell
X1, X2, Z1, Z2 = 6, 44, 6, 32
# floors
fill(X1, 0, Z1, X2, 0, Z2, "dark_oak_planks")
fill(X1, 5, Z1, X2, 5, Z2, "spruce_planks")
fill(X1, 10, Z1, X2, 10, Z2, "dark_oak_slab", type="bottom", waterlogged="false")
# outer walls
for y in range(1, 10):
    if y == 5:
        continue
    for x in range(X1, X2 + 1):
        setb(x, y, Z1, "dark_oak_planks")
        setb(x, y, Z2, "dark_oak_planks")
    for z in range(Z1, Z2 + 1):
        setb(X1, y, z, "dark_oak_planks")
        setb(X2, y, z, "dark_oak_planks")
for (x, z) in [(X1, Z1), (X1, Z2), (X2, Z1), (X2, Z2), (18, Z1), (32, Z1), (18, Z2), (32, Z2)]:
    fill(x, 1, z, x, 9, z, "stripped_spruce_log")
# windows
for y in (2, 3, 7, 8):
    for x in range(X1 + 2, X2 - 1, 4):
        setb(x, y, Z1, "glass_pane")
        setb(x, y, Z2, "glass_pane")
    for z in range(Z1 + 2, Z2 - 1, 4):
        setb(X1, y, z, "glass_pane")
        setb(X2, y, z, "glass_pane")


def wall_x(x, z1, z2, y1, y2, name="spruce_planks"):
    for z in range(z1, z2 + 1):
        for y in range(y1, y2 + 1):
            setb(x, y, z, name)


def wall_z(z, x1, x2, y1, y2, name="spruce_planks"):
    for x in range(x1, x2 + 1):
        for y in range(y1, y2 + 1):
            setb(x, y, z, name)


def door_x(x, z1, z2, y1):
    clear(x, y1, z1, x, y1 + 2, z2)


def door_z(z, x1, x2, y1):
    clear(x1, y1, z, x2, y1 + 2, z)


for base in (1, 6):
    top = base + 3
    wall_x(18, Z1 + 1, Z2 - 1, base, top)
    wall_x(32, Z1 + 1, Z2 - 1, base, top)
    wall_z(19, X1 + 1, 17, base, top)
    wall_z(21, 33, X2 - 1, base, top)
    # doorways (2 wide, 3 tall)
    door_x(18, 12, 13, base)
    door_x(18, 25, 26, base)
    door_x(32, 15, 16, base)
    door_x(32, 26, 27, base)
    door_z(19, 11, 12, base)
    door_z(21, 38, 39, base)

# exterior doors (ground floor) — several routes through the garden
door_z(Z2, 24, 26, 1)      # front
door_x(X1, 27, 28, 1)      # kitchen back door
door_x(X2, 14, 15, 1)      # library side door
door_z(Z1, 10, 11, 1)      # dining north door
door_z(Z1, 38, 39, 1)      # library north door

# ------------------------------------------------------------------ hall: atrium, stairs, gallery
clear(22, 5, 12, 28, 5, 26)                       # atrium hole
for x in range(21, 30):
    for z in (11, 27):
        setb(x, 6, z, "dark_oak_fence")
for z in range(11, 28):
    for x in (21, 29):
        setb(x, 6, z, "dark_oak_fence")
for (x, z) in [(21, 11), (29, 11), (21, 27), (29, 27)]:
    fill(x, 1, z, x, 5, z, "stripped_dark_oak_log")
# grand chandelier
fill(25, 9, 19, 25, 9, 19, "chain", axis="y")
setb(25, 8, 19, "lantern", hanging="true")


def staircase(x1, x2):
    # rises toward the north: z 21 (y1) -> z 17 (y5, level with the upper floor)
    clear(x1, 5, 18, x2, 5, 21)                   # head room through the upper floor
    for i, z in enumerate(range(21, 16, -1)):
        y = 1 + i
        for x in range(x1, x2 + 1):
            setb(x, y, z, "dark_oak_stairs", facing="north", half="bottom", shape="straight", waterlogged="false")
            for yy in range(1, y):
                setb(x, yy, z, "dark_oak_planks")
    for z in range(18, 22):                       # railing on the inner side upstairs
        setb(x2 + 1 if x1 < 25 else x1 - 1, 6, z, "dark_oak_fence")


staircase(19, 20)
staircase(30, 31)
# hall carpet
for x in range(22, 29):
    for z in range(13, 31):
        if get(x, 1, z) is None:
            setb(x, 1, z, "red_carpet")

# ------------------------------------------------------------------ furniture helpers


def table(x, z, y=1, w=2, d=1):
    for dx in range(w):
        for dz in range(d):
            setb(x + dx, y, z + dz, "dark_oak_fence")
            setb(x + dx, y + 1, z + dz, "dark_oak_pressure_plate", powered="false")


def chair(x, z, facing, y=1):
    setb(x, y, z, "spruce_stairs", facing=facing, half="bottom", shape="straight", waterlogged="false")


def ceiling_lights(x1, z1, x2, z2, y):
    for x in range(x1 + 2, x2, 5):
        for z in range(z1 + 2, z2, 5):
            setb(x, y, z, "glowstone")


# dining room (ground, west-north)
table(10, 12, w=5, d=2)
for x in range(10, 15):
    chair(x, 11, "south")
    chair(x, 14, "north")
fill(8, 1, 7, 9, 3, 7, "bookshelf")
setb(16, 1, 8, "flower_pot")
# kitchen (ground, west-south)
for x in range(7, 18):
    setb(x, 1, 31, "smoker" if x % 4 == 0 else "furnace", facing="north", lit="false")
setb(7, 1, 20, "crafting_table")
setb(8, 1, 20, "cauldron")
table(11, 25, w=3, d=1)
fill(7, 1, 29, 8, 3, 29, "spruce_planks")            # pantry wall
clear(8, 1, 29, 8, 2, 29)
meta["hide"].append([7.5, 1, 30.5])
# library (ground, east-north) with the secret room in the corner
for z in range(8, 21):
    fill(43, 1, z, 43, 4, z, "bookshelf")
for x in range(37, 43):
    fill(x, 1, 7, x, 4, 7, "bookshelf")
# secret room x 33..36, z 7..11, walls of bookshelves; the door is 2 bookshelves at z = 12, x 34..35
fill(33, 1, 12, 36, 4, 12, "bookshelf")
fill(37, 1, 7, 37, 4, 12, "bookshelf")
setb(34, 1, 9, "chest", facing="south", type="single", waterlogged="false")
setb(35, 3, 8, "lantern", hanging="false")
setb(35, 2, 8, "dark_oak_fence")
meta["hide"].append([34.5, 1, 10.5])
secret1 = [[34, 1, 12], [35, 1, 12], [34, 2, 12], [35, 2, 12]]
setb(36, 2, 13, "lever", face="wall", facing="south", powered="false")
meta["secrets"].append({"name": "Тайник библиотеки", "lever": [36, 2, 13], "blocks": secret1, "block": "bookshelf"})
table(38, 15, w=2, d=2)
chair(37, 15, "east")
chair(40, 16, "west")
# lounge (ground, east-south)
for x in range(35, 42):
    chair(x, 30, "north")
fill(43, 1, 25, 43, 3, 27, "stone_bricks")      # fireplace
setb(42, 1, 26, "lantern", hanging="false")
table(37, 26, w=3, d=1)
meta["hide"].append([42.5, 1, 22.5])
# upstairs: bedrooms (west), study + bathroom (east)
for (z0, z1) in [(7, 18), (20, 31)]:
    fill(8, 6, z0 + 1, 9, 6, z0 + 3, "red_wool")
    fill(8, 6, z0 + 4, 9, 6, z0 + 4, "white_wool")
    fill(15, 6, z1 - 1, 16, 8, z1 - 1, "spruce_planks")   # wardrobe
    clear(15, 6, z1 - 1, 15, 7, z1 - 1)
    meta["hide"].append([15.5, 6, z1 - 0.5])
# secret passage between the bedrooms: bookshelves in wall z=19 at x 8..9, lever in bedroom 1
fill(8, 6, 19, 9, 7, 19, "bookshelf")
setb(10, 7, 18, "lever", face="wall", facing="north", powered="false")
meta["secrets"].append({"name": "Проход между спальнями", "lever": [10, 7, 18],
                        "blocks": [[8, 6, 19], [9, 6, 19], [8, 7, 19], [9, 7, 19]], "block": "bookshelf"})
# study
for z in range(8, 20):
    fill(43, 6, z, 43, 8, z, "bookshelf")
table(36, 12, w=3, d=2)
chair(37, 11, "south")
# bathroom
fill(40, 6, 28, 42, 6, 30, "quartz_block")
setb(41, 7, 29, "cauldron")
meta["hide"].append([42.5, 6, 23.5])

# lights
for (x1, z1, x2, z2) in [(7, 7, 17, 18), (7, 20, 17, 31), (33, 7, 42, 20), (33, 22, 42, 31), (19, 7, 31, 31)]:
    ceiling_lights(x1, z1, x2, z2, 5)
    ceiling_lights(x1, z1, x2, z2, 10)
# keep the atrium & stair holes open (lights may have landed there)
clear(22, 5, 12, 28, 5, 26)
clear(19, 5, 18, 20, 5, 21)
clear(30, 5, 18, 31, 5, 21)

# ------------------------------------------------------------------ markup
rooms = {
    "hall": (25.5, 1, 22.5), "hall_n": (25.5, 1, 9.5), "dining": (12.5, 1, 9.5), "kitchen": (12.5, 1, 27.5),
    "library": (39.5, 1, 18.5), "lounge": (38.5, 1, 27.5), "gallery_n": (25.5, 6, 9.5), "gallery_s": (25.5, 6, 29.5),
    "gallery_w": (20.5, 6, 25.5), "gallery_e": (30.5, 6, 25.5), "bed1": (12.5, 6, 12.5), "bed2": (12.5, 6, 26.5),
    "study": (37.5, 6, 15.5), "bath": (37.5, 6, 26.5), "front": (25.5, 1, 35.5), "garden_w": (3.5, 1, 19.5),
    "garden_e": (46.5, 1, 19.5), "garden_n": (25.5, 1, 3.5), "garden_sw": (8.5, 1, 35.5), "garden_se": (42.5, 1, 35.5),
}
meta["waypoints"] = [list(v) for v in rooms.values()]
spawn_keys = ["hall", "hall_n", "dining", "kitchen", "library", "lounge", "bed1", "bed2", "study", "bath",
              "front", "garden_w", "garden_e", "gallery_n"]
meta["spawns"] = [list(rooms[k]) for k in spawn_keys]
gold = [(9, 1, 16), (16, 1, 9), (14, 1, 22), (9, 1, 24), (16, 1, 29), (24, 1, 8), (27, 1, 30), (20, 1, 23),
        (34, 1, 18), (41, 1, 10), (35, 1, 24), (42, 1, 29), (10, 6, 9), (16, 6, 16), (10, 6, 29), (16, 6, 22),
        (35, 6, 9), (41, 6, 19), (35, 6, 29), (41, 6, 24), (24, 6, 8), (27, 6, 30), (3, 1, 10), (47, 1, 28),
        (10, 1, 36), (40, 1, 3), (25, 1, 36), (46, 1, 8), (34, 1, 9)]
meta["gold"] = [[x + 0.5, y, z + 0.5] for (x, y, z) in gold]
# passages the "closed passage" event can block with iron bars
meta["gates"] = [
    {"name": "Дверь в столовую", "blocks": [[18, y, z] for z in (12, 13) for y in (1, 2, 3)]},
    {"name": "Дверь в библиотеку", "blocks": [[32, y, z] for z in (15, 16) for y in (1, 2, 3)]},
    {"name": "Боковая дверь библиотеки", "blocks": [[44, y, z] for z in (14, 15) for y in (1, 2, 3)]},
    {"name": "Дверь кухни", "blocks": [[6, y, z] for z in (27, 28) for y in (1, 2, 3)]},
    {"name": "Дверь спальни", "blocks": [[18, y, z] for z in (25, 26) for y in (6, 7, 8)]},
]

# ------------------------------------------------------------------ write
xs = [p[0] for p in blocks]; ys = [p[1] for p in blocks]; zs = [p[2] for p in blocks]
mnx, mny, mnz = min(xs), min(ys), min(zs)
assert (mnx, mny, mnz) == (0, 0, 0), (mnx, mny, mnz)
size = [max(xs) + 1, max(ys) + 1, max(zs) + 1]
palette, pidx, blist = [], {}, []
for (x, y, z), (name, props) in sorted(blocks.items()):
    key = (name, tuple(sorted(props.items())))
    if key not in pidx:
        pidx[key] = len(palette)
        c = Compound({"Name": String("minecraft:" + name)})
        if props:
            c["Properties"] = Compound({k: String(v) for k, v in props.items()})
        palette.append(c)
    blist.append(Compound({"pos": List[Int]([Int(x), Int(y), Int(z)]), "state": Int(pidx[key])}))
nbtlib.File({"DataVersion": Int(3955), "size": List[Int]([Int(s) for s in size]),
             "palette": List[Compound](palette), "blocks": List[Compound](blist),
             "entities": List[Compound]([])}).save("mansion.nbt", gzipped=True)
meta["size"] = size
json.dump(meta, open("mansion.json", "w"), indent=1, ensure_ascii=False)
print("size", size, "blocks", len(blocks), "gold", len(meta["gold"]), "spawns", len(meta["spawns"]))
