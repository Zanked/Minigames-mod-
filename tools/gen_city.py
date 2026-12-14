"""Murder Mystery map "Town" -> structure .nbt + json markup.

A big evening town, 97 x 97 blocks. Ground (streets, grass) at y = 0, players stand at y = 1.
Two-storey buildings: ground floor y 1..4, upper floor surface y = 5 (stand at y = 6), roof y = 10.

Layout: two main avenues cross at a central plaza (fountain). Four quarters:
  NW: cafe, apartments, bank (vault behind a lever), park with a pond
  NE: police station (cells), library, grocery, apartments
  SW: cinema, two houses, warehouse with crates
  SE: hotel, two houses, market yard
Every building has a real interior, wardrobes to hide in, and some have trap buttons
(lights out / sticky floor / alarm) that anyone can press.
"""
import json
import random
import nbtlib
from nbtlib.tag import Compound, List, Int, String

W = D = 96
TOP = 22
blocks = {}
rng = random.Random(11)
meta = {"name": "Town", "spawns": [], "gold": [], "hide": [], "waypoints": [], "gates": [], "secrets": [], "traps": []}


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


def wp(x, y, z):
    meta["waypoints"].append([x + 0.5, y, z + 0.5])


def gold(x, y, z):
    meta["gold"].append([x + 0.5, y, z + 0.5])


def hide(x, y, z):
    meta["hide"].append([x + 0.5, y, z + 0.5])


# ================================================================== ground & streets
fill(0, 0, 0, W, 0, D, "grass_block")
fill(0, -1, 0, W, -1, D, "dirt")
# perimeter: invisible wall + a hedge so nobody leaves the town
for i in range(W + 1):
    fill(i, 1, 0, i, TOP, 0, "barrier")
    fill(i, 1, D, i, TOP, D, "barrier")
    fill(0, 1, i, 0, TOP, i, "barrier")
    fill(W, 1, i, W, TOP, i, "barrier")
for i in range(1, W):
    for (x, z) in [(i, 1), (i, D - 1), (1, i), (W - 1, i)]:
        fill(x, 1, z, x, 3, z, "spruce_leaves", persistent="true")

# avenues: E-W at z 44..52, N-S at x 44..52, 2-wide sidewalks
fill(1, 0, 42, W - 1, 0, 54, "smooth_stone")
fill(42, 0, 1, 54, 0, D - 1, "smooth_stone")
fill(1, 0, 44, W - 1, 0, 52, "gray_concrete")
fill(44, 0, 1, 52, 0, D - 1, "gray_concrete")
for i in range(2, W - 1, 4):  # dashed centre lines
    fill(i, 0, 48, i + 1, 0, 48, "white_concrete")
    fill(48, 0, i, 48, 0, i + 1, "white_concrete")
# crosswalks
for k in range(44, 53, 2):
    fill(k, 0, 39, k, 0, 41, "white_concrete")
    fill(k, 0, 55, k, 0, 57, "white_concrete")
    fill(39, 0, k, 41, 0, k, "white_concrete")
    fill(55, 0, k, 57, 0, k, "white_concrete")
# central plaza
fill(38, 0, 38, 58, 0, 58, "polished_andesite")
for (x, z) in [(38, 38), (58, 38), (38, 58), (58, 58)]:
    fill(x - 1, 0, z - 1, x + 1, 0, z + 1, "chiseled_stone_bricks")
# fountain
fill(44, 0, 44, 52, 0, 52, "stone_bricks")
fill(44, 1, 44, 52, 1, 52, "stone_brick_wall")
clear(45, 1, 45, 51, 1, 51)
fill(45, 0, 45, 51, 0, 51, "water")
fill(47, 1, 47, 49, 2, 49, "chiseled_stone_bricks")
fill(48, 3, 48, 48, 4, 48, "stone_brick_wall")
setb(48, 5, 48, "lantern", hanging="false")
setb(48, 0, 48, "sea_lantern")
# side lanes inside quarters (cobble alleys)
fill(21, 0, 2, 23, 0, 41, "cobblestone")
fill(73, 0, 2, 77, 0, 41, "cobblestone")
fill(23, 0, 55, 25, 0, 94, "cobblestone")
fill(81, 0, 55, 83, 0, 94, "cobblestone")
fill(2, 0, 21, 41, 0, 23, "cobblestone")
fill(55, 0, 21, 94, 0, 23, "cobblestone")
fill(2, 0, 75, 41, 0, 77, "cobblestone")
fill(55, 0, 79, 94, 0, 81, "cobblestone")


def lamp(x, z, h=3):
    fill(x, 1, z, x, h, z, "dark_oak_fence")
    setb(x, h + 1, z, "lantern", hanging="false")


def tree(x, z, h=4, kind="oak"):
    for y in range(1, h + 1):
        setb(x, y, z, kind + "_log")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in (h - 1, h):
                if abs(dx) + abs(dz) < 4 and (dx, dz) != (0, 0) and not get(x + dx, dy, z + dz):
                    setb(x + dx, dy, z + dz, kind + "_leaves", persistent="true")
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            setb(x + dx, h + 1, z + dz, kind + "_leaves", persistent="true")


def bench(x, z, facing, n=2):
    for i in range(n):
        if facing in ("north", "south"):
            setb(x + i, 1, z, "spruce_stairs", facing=facing, half="bottom", shape="straight", waterlogged="false")
        else:
            setb(x, 1, z + i, "spruce_stairs", facing=facing, half="bottom", shape="straight", waterlogged="false")


for k in range(4, W - 2, 10):
    if not 36 <= k <= 60:
        lamp(k, 42)
        lamp(k, 54)
        lamp(42, k)
        lamp(54, k)
for (x, z) in [(39, 39), (57, 39), (39, 57), (57, 57)]:
    lamp(x, z, 4)
bench(41, 43, "south", 2)
bench(54, 53, "north", 2)
bench(43, 55, "west", 2)
bench(53, 40, "east", 2)
for (x, z) in [(40, 47), (56, 49)]:
    setb(x, 1, z, "flower_pot")
    setb(x, 0, z, "polished_andesite")


# ================================================================== buildings
def windows(x1, z1, x2, z2, y1, y2):
    for y in (y1 + 1, y1 + 2):
        for x in range(x1 + 2, x2 - 1, 3):
            for z in (z1, z2):
                if get(x, y, z) and "log" not in get(x, y, z):
                    setb(x, y, z, "glass_pane")
        for z in range(z1 + 2, z2 - 1, 3):
            for x in (x1, x2):
                if get(x, y, z) and "log" not in get(x, y, z):
                    setb(x, y, z, "glass_pane")


FULL = {"spruce_slab": "spruce_planks", "dark_oak_slab": "dark_oak_planks", "stone_brick_slab": "stone_bricks",
        "smooth_quartz_slab": "smooth_quartz", "blackstone_slab": "blackstone", "deepslate_tile_slab": "deepslate_tiles",
        "smooth_stone_slab": "smooth_stone", "mud_brick_slab": "mud_bricks", "nether_brick_slab": "nether_bricks",
        "cobblestone_slab": "cobblestone", "cut_sandstone_slab": "cut_sandstone", "brick_slab": "bricks"}


def shell(x1, z1, x2, z2, floors, wall, floor="oak_planks", roof="dark_oak_slab", trim="stripped_spruce_log"):
    top = 5 * floors
    fill(x1, 0, z1, x2, 0, z2, floor)
    for y in range(1, top):
        for x in range(x1, x2 + 1):
            setb(x, y, z1, wall)
            setb(x, y, z2, wall)
        for z in range(z1, z2 + 1):
            setb(x1, y, z, wall)
            setb(x2, y, z, wall)
    for f in range(1, floors):
        fill(x1, 5 * f, z1, x2, 5 * f, z2, floor)
    fill(x1, top, z1, x2, top, z2, FULL.get(roof, roof))
    for x in range(x1, x2 + 1):  # parapet
        setb(x, top + 1, z1, roof, type="bottom", waterlogged="false")
        setb(x, top + 1, z2, roof, type="bottom", waterlogged="false")
    for z in range(z1, z2 + 1):
        setb(x1, top + 1, z, roof, type="bottom", waterlogged="false")
        setb(x2, top + 1, z, roof, type="bottom", waterlogged="false")
    for (x, z) in [(x1, z1), (x1, z2), (x2, z1), (x2, z2)]:
        fill(x, 1, z, x, top, z, trim)
    for f in range(floors):
        windows(x1, z1, x2, z2, 5 * f + 1, 5 * f + 4)
        # ceiling lamps
        for x in range(x1 + 3, x2 - 1, 5):
            for z in range(z1 + 3, z2 - 1, 5):
                setb(x, 5 * f + 4, z, "lantern", hanging="true")


def door(side, x1, z1, x2, z2, at, y=1, name=None, awning="red_wool"):
    """2-wide, 3-high opening in an outer wall. at = offset of the first opening column along the wall."""
    cells = []
    for i in (0, 1):
        for dy in (0, 1, 2):
            if side == "N":
                cells.append((x1 + at + i, y + dy, z1))
            elif side == "S":
                cells.append((x1 + at + i, y + dy, z2))
            elif side == "W":
                cells.append((x1, y + dy, z1 + at + i))
            else:
                cells.append((x2, y + dy, z1 + at + i))
    for c in cells:
        blocks.pop(c, None)
    # awning over street doors
    if y == 1:
        for i in range(-1, 3):
            if side == "N":
                setb(x1 + at + i, 4, z1 - 1, awning)
            elif side == "S":
                setb(x1 + at + i, 4, z2 + 1, awning)
            elif side == "W":
                setb(x1 - 1, 4, z1 + at + i, awning)
            else:
                setb(x2 + 1, 4, z1 + at + i, awning)
    if name:
        meta["gates"].append({"name": name, "blocks": [list(c) for c in cells]})


def inner_wall_x(x, z1, z2, y, door_at=None, mat="white_terracotta"):
    """Wall along z at fixed x, with a 2-wide doorway at z=door_at."""
    for z in range(z1, z2 + 1):
        for dy in range(4):
            setb(x, y + dy, z, mat)
    if door_at is not None:
        clear(x, y, door_at, x, y + 2, door_at + 1)


def inner_wall_z(z, x1, x2, y, door_at=None, mat="white_terracotta"):
    for x in range(x1, x2 + 1):
        for dy in range(4):
            setb(x, y + dy, z, mat)
    if door_at is not None:
        clear(door_at, y, z, door_at + 1, y + 2, z)


def stairs_up(x, z, direction, width=2, mat="oak"):
    """Straight staircase from y=1 to the floor at y=5. direction: +x 'east' or +z 'south'."""
    for i in range(4):
        for w in range(width):
            if direction == "east":
                px, pz = x + i, z + w
            else:
                px, pz = x + w, z + i
            setb(px, i + 1, pz, mat + "_stairs", facing=direction, half="bottom", shape="straight", waterlogged="false")
            for yy in range(1, i + 1):
                setb(px, yy, pz, mat + "_planks")
            for yy in range(i + 2, 6):
                if yy == 5 or not get(px, yy, pz) or "lantern" in (get(px, yy, pz) or ""):
                    blocks.pop((px, yy, pz), None)
    # railing on the upper floor around the hole
    for w in range(width):
        if direction == "east":
            blocks.pop((x - 1, 5, z + w), None) if False else None


def table(x, z, y=1):
    setb(x, y, z, "dark_oak_fence")
    setb(x, y + 1, z, "oak_pressure_plate")


def chair(x, z, facing, y=1):
    setb(x, y, z, "oak_stairs", facing=facing, half="bottom", shape="straight", waterlogged="false")


def bed(x, z, facing, color="red", y=1):
    dx, dz = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}[facing]
    setb(x, y, z, color + "_bed", part="foot", facing=facing, occupied="false")
    setb(x + dx, y, z + dz, color + "_bed", part="head", facing=facing, occupied="false")


def wardrobe(x, z, opening, y=1, mat="spruce_planks"):
    """A tall cupboard you can step into: closed on three sides and the top."""
    sides = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    ox, oz = sides[opening]
    for (dx, dz) in sides.values():
        if (dx, dz) == (ox, oz):
            continue
        fill(x + dx, y, z + dz, x + dx, y + 2, z + dz, mat)
    setb(x, y + 2, z, mat)
    blocks.pop((x, y, z), None)
    blocks.pop((x, y + 1, z), None)
    # open doors as cupboard flaps
    hide(x, y, z)


def shelf_row(x1, z1, x2, z2, y=1, kind="bookshelf", h=2):
    fill(x1, y, z1, x2, y + h - 1, z2, kind)


def trap(name, kind, button, facing, area):
    """Stone button on a wall: everyone inside the area gets the trap effect."""
    setb(*button, "stone_button", face="wall", facing=facing, powered="false")
    meta["traps"].append({"name": name, "kind": kind, "button": list(button),
                          "min": list(area[0]), "max": list(area[1])})


# ------------------------------------------------------------------ NW: cafe (x 4..19, z 4..18)
shell(4, 4, 19, 18, 1, "bricks", floor="birch_planks", roof="spruce_slab")
door("S", 4, 4, 19, 18, 6, name="Дверь кафе")
door("E", 4, 4, 19, 18, 10)
fill(6, 1, 7, 15, 1, 7, "polished_granite")  # counter
fill(6, 2, 7, 15, 2, 7, "spruce_slab", type="bottom", waterlogged="false")
clear(16, 1, 7, 16, 2, 7)
for x in range(6, 16, 3):
    chair(x, 8, "north")
fill(5, 1, 5, 18, 1, 5, "barrel", facing="up", open="false")
setb(6, 2, 5, "smoker", facing="south", lit="false")
setb(8, 2, 5, "furnace", facing="south", lit="false")
setb(10, 2, 5, "cauldron")
for (x, z) in [(7, 12), (11, 12), (15, 12), (7, 15), (11, 15)]:
    table(x, z)
    chair(x - 1, z, "east")
    chair(x + 1, z, "west")
wardrobe(18, 16, "west")
gold(13, 1, 10); gold(17, 1, 6); gold(6, 1, 16)
wp(11, 1, 11); wp(16, 1, 15)
trap("Свет в кафе", "dark", (5, 2, 10), "east", ((5, 1, 5), (18, 4, 17)))

# ------------------------------------------------------------------ NW: apartments A (x 25..40, z 4..19), 2 floors
shell(25, 4, 40, 19, 2, "light_gray_terracotta", floor="spruce_planks", roof="stone_brick_slab")
door("S", 25, 4, 40, 19, 6, name="Подъезд дома на Северной")
door("W", 25, 4, 40, 19, 5)
stairs_up(27, 6, "east")
inner_wall_x(33, 5, 18, 1, door_at=12)
inner_wall_x(33, 5, 18, 6, door_at=9)
inner_wall_z(12, 34, 39, 6, door_at=36)
# ground: lobby + flat
fill(34, 1, 5, 39, 1, 5, "barrel", facing="up", open="false")
table(36, 9); chair(37, 9, "west"); chair(35, 9, "east")
wardrobe(39, 17, "west")
setb(28, 1, 16, "potted_fern")
# upstairs: two bedrooms + hall
bed(35, 6, "south", "blue", y=6); bed(38, 6, "south", "blue", y=6)
wardrobe(39, 10, "west", y=6)
bed(35, 17, "north", "yellow", y=6)
shelf_row(38, 15, 39, 17, y=6, kind="bookshelf")
wardrobe(26, 18, "north", y=6)
table(30, 15, y=6); chair(30, 16, "north", y=6)
gold(30, 1, 15); gold(36, 1, 14); gold(37, 6, 8); gold(36, 6, 15); gold(29, 6, 10)
wp(30, 1, 13); wp(36, 1, 15); wp(30, 6, 14); wp(36, 6, 8); wp(36, 6, 16)
trap("Липкий пол в подъезде", "slow", (26, 2, 12), "east", ((26, 1, 5), (32, 4, 18)))

# ------------------------------------------------------------------ NW: bank (x 4..19, z 26..40) with a vault
shell(4, 26, 19, 40, 1, "quartz_bricks", floor="polished_diorite", roof="smooth_quartz_slab", trim="quartz_pillar")
door("E", 4, 26, 19, 40, 6, name="Дверь банка")
door("N", 4, 26, 19, 40, 6)
fill(6, 1, 33, 13, 1, 33, "polished_andesite")  # teller desk
fill(6, 2, 33, 13, 2, 33, "iron_bars")
clear(14, 1, 33, 15, 3, 33)
inner_wall_x(9, 34, 39, 1, mat="polished_andesite")
fill(9, 1, 36, 9, 2, 37, "iron_block")  # vault door (opens by lever)
setb(10, 2, 35, "lever", face="wall", facing="east", powered="false")
fill(5, 1, 38, 8, 1, 39, "gold_block")
setb(5, 1, 35, "chest", facing="east", type="single", waterlogged="false")
meta["secrets"].append({"name": "Хранилище банка", "lever": [10, 2, 35],
                        "blocks": [[9, 1, 36], [9, 1, 37], [9, 2, 36], [9, 2, 37]], "block": "iron_block"})
hide(6, 1, 36)
for (x, z) in [(12, 29), (16, 29)]:
    table(x, z); chair(x, z + 1, "north")
gold(7, 1, 37); gold(15, 1, 37); gold(7, 1, 29)
wp(14, 1, 31); wp(13, 1, 37)
trap("Сигнализация банка", "glow", (18, 2, 34), "west", ((5, 1, 27), (18, 4, 39)))

# ------------------------------------------------------------------ NW: park (x 26..40, z 26..40)
fill(26, 0, 26, 40, 0, 40, "grass_block")
fill(30, -1, 30, 35, 0, 35, "water")
for (x, z) in [(30, 30), (35, 30), (30, 35), (35, 35)]:
    setb(x, 0, z, "grass_block")
for x in range(26, 41):
    setb(x, 0, 28, "dirt_path"); setb(x, 0, 38, "dirt_path")
for z in range(26, 41):
    setb(28, 0, z, "dirt_path"); setb(38, 0, z, "dirt_path")
for (x, z) in [(27, 26), (40, 33), (33, 40), (26, 39)]:
    tree(x, z, 5, "oak")
for (x, z) in [(31, 26), (36, 26), (26, 31), (40, 37)]:
    setb(x, 1, z, "rose_bush", half="lower"); setb(x, 2, z, "rose_bush", half="upper")
bench(31, 37, "north", 3)
bench(37, 31, "west", 2)
fill(39, 1, 39, 40, 2, 40, "oak_leaves", persistent="true")  # bush to hide behind
hide(37, 1, 39)
gold(33, 1, 28); gold(28, 1, 36)
wp(33, 1, 29); wp(29, 1, 37)

# ------------------------------------------------------------------ NE: police station (x 56..72, z 4..18)
shell(56, 4, 72, 18, 1, "blue_terracotta", floor="polished_andesite", roof="blackstone_slab", trim="polished_blackstone")
door("S", 56, 4, 72, 18, 7, name="Дверь участка", awning="blue_wool")
door("W", 56, 4, 72, 18, 8)
for x0 in (58, 63, 68):  # cells
    fill(x0, 1, 5, x0 + 3, 3, 5, "stone_bricks")
    fill(x0, 1, 9, x0 + 3, 3, 9, "iron_bars")
    clear(x0 + 1, 1, 9, x0 + 1, 2, 9)
    fill(x0 + 4 if x0 + 4 < 72 else x0, 1, 6, x0 + 4 if x0 + 4 < 72 else x0, 3, 8, "stone_bricks")
    setb(x0 + 2, 1, 6, "white_bed", part="head", facing="north", occupied="false")
    setb(x0 + 2, 1, 7, "white_bed", part="foot", facing="north", occupied="false")
for (x, z) in [(60, 13), (65, 13), (69, 15)]:
    table(x, z); chair(x, z + 1, "north")
setb(71, 1, 17, "lectern", facing="west", has_book="false", powered="false")
wardrobe(57, 17, "east")
gold(59, 1, 7); gold(64, 1, 15); gold(70, 1, 11)
wp(64, 1, 12); wp(70, 1, 16)
trap("Свет в участке", "dark", (71, 2, 12), "west", ((57, 1, 5), (71, 4, 17)))

# ------------------------------------------------------------------ NE: library (x 79..94, z 4..20), 2 floors
shell(79, 4, 94, 20, 2, "dark_oak_planks", floor="dark_oak_planks", roof="deepslate_tile_slab", trim="dark_oak_log")
door("W", 79, 4, 94, 20, 6, name="Дверь библиотеки", awning="green_wool")
door("S", 79, 4, 94, 20, 6)
stairs_up(81, 6, "south")
for z in (7, 10, 13):
    shelf_row(85, z, 92, z, kind="bookshelf", h=3)
    clear(88, 1, z, 89, 3, z)
for z in (7, 11):
    shelf_row(84, z, 92, z, y=6, kind="bookshelf", h=3)
    clear(87, 6, z, 88, 8, z)
for (x, z) in [(91, 16), (87, 17)]:
    table(x, z); chair(x - 1, z, "east")
table(83, 9, y=6); chair(83, 10, "north", y=6)
wardrobe(93, 18, "west", y=6)
# secret reading room behind shelves upstairs (lever by the desk)
fill(84, 6, 14, 93, 9, 14, "bookshelf")
clear(85, 6, 15, 93, 9, 19)
fill(84, 6, 15, 84, 9, 19, "bookshelf")
fill(89, 6, 14, 90, 7, 14, "bookshelf")
setb(86, 7, 13, "lever", face="wall", facing="north", powered="false")
meta["secrets"].append({"name": "Тайная читальня", "lever": [86, 7, 13],
                        "blocks": [[89, 6, 14], [90, 6, 14], [89, 7, 14], [90, 7, 14]], "block": "bookshelf"})
setb(92, 6, 18, "chest", facing="west", type="single", waterlogged="false")
hide(91, 6, 17)
gold(90, 1, 8); gold(86, 1, 12); gold(92, 1, 15); gold(90, 6, 9); gold(83, 6, 6)
wp(83, 1, 9); wp(90, 1, 15); wp(88, 6, 9); wp(82, 6, 12)
trap("Свет в библиотеке", "dark", (80, 2, 14), "east", ((80, 1, 5), (93, 9, 19)))

# ------------------------------------------------------------------ NE: grocery (x 56..71, z 26..40)
shell(56, 26, 71, 40, 1, "white_terracotta", floor="smooth_stone", roof="smooth_stone_slab", trim="stripped_birch_log")
door("S", 56, 26, 71, 40, 6, name="Дверь магазина", awning="lime_wool")
door("N", 56, 26, 71, 40, 6)
for z in (29, 33, 37):
    fill(58, 1, z, 63, 2, z, "barrel", facing="up", open="false")
    fill(65, 1, z, 69, 1, z, "composter")
    setb(65, 2, z, "pumpkin"); setb(67, 2, z, "melon")
setb(70, 1, 28, "chest", facing="west", type="single", waterlogged="false")
wardrobe(57, 39, "east")
gold(60, 1, 31); gold(67, 1, 35); gold(69, 1, 39)
wp(63, 1, 31); wp(63, 1, 38)
trap("Пролитый мёд", "slow", (70, 2, 33), "west", ((57, 1, 27), (70, 4, 39)))

# ------------------------------------------------------------------ NE: apartments B (x 78..94, z 26..40), 2 floors
shell(78, 26, 94, 40, 2, "terracotta", floor="oak_planks", roof="mud_brick_slab")
door("W", 78, 26, 94, 40, 4, name="Подъезд дома у сквера", awning="orange_wool")
door("N", 78, 26, 94, 40, 10)
stairs_up(80, 36, "east")
inner_wall_x(86, 27, 39, 1, door_at=31)
inner_wall_x(86, 27, 39, 6, door_at=31)
bed(90, 28, "south", "pink", y=6); bed(92, 28, "south", "pink", y=6)
wardrobe(93, 38, "west", y=6)
wardrobe(87, 39, "north", y=6)
table(82, 30, y=6); chair(83, 30, "west", y=6)
setb(92, 1, 28, "furnace", facing="west", lit="false"); setb(93, 1, 28, "smoker", facing="west", lit="false")
table(90, 33); chair(90, 34, "north"); chair(91, 33, "west")
wardrobe(93, 39, "west")
gold(89, 1, 30); gold(82, 1, 30); gold(90, 6, 35); gold(82, 6, 33)
wp(82, 1, 31); wp(90, 1, 36); wp(90, 6, 33); wp(84, 6, 32)

# ------------------------------------------------------------------ SW: cinema (x 4..20, z 57..73)
shell(4, 57, 20, 73, 1, "red_terracotta", floor="red_wool", roof="nether_brick_slab", trim="crimson_stem")
door("E", 4, 57, 20, 73, 3, name="Вход в кинотеатр", awning="black_wool")
door("N", 4, 57, 20, 73, 12)
fill(5, 1, 72, 19, 4, 72, "white_wool")  # screen
fill(5, 1, 71, 19, 1, 71, "black_concrete")
for row, z in enumerate((63, 65, 67)):
    for x in range(6, 18):
        if x in (11, 12):
            continue
        setb(x, 1, z, "red_wool" if row % 2 == 0 else "red_wool")
        setb(x, 2, z, "crimson_stairs", facing="north", half="bottom", shape="straight", waterlogged="false") if False else None
        setb(x, 1, z, "crimson_stairs", facing="south", half="bottom", shape="straight", waterlogged="false")
fill(5, 1, 58, 8, 1, 58, "polished_granite")  # popcorn counter
setb(6, 2, 58, "cake", bites=0)
wardrobe(19, 58, "west")
gold(9, 1, 60); gold(15, 1, 69); gold(6, 1, 69)
wp(12, 1, 60); wp(12, 1, 69)
trap("Сеанс начался", "dark", (19, 2, 64), "west", ((5, 1, 58), (19, 4, 72)))

# ------------------------------------------------------------------ SW: houses (x 28..40, z 57..70) and (x 28..40, z 80..93)
def house(x1, z1, x2, z2, wall, color, door_side, door_at, name):
    shell(x1, z1, x2, z2, 2, wall, floor="oak_planks", roof="spruce_slab", trim="spruce_log")
    door(door_side, x1, z1, x2, z2, door_at, name=name, awning=color + "_wool")
    stairs_up(x1 + 2, z1 + 1, "east")
    table(x1 + 7, z2 - 3); chair(x1 + 6, z2 - 3, "east"); chair(x1 + 8, z2 - 3, "west")
    setb(x2 - 1, 1, z1 + 1, "furnace", facing="west", lit="false")
    setb(x2 - 1, 1, z1 + 2, "crafting_table")
    bed(x2 - 2, z2 - 2, "north", color, y=6)
    wardrobe(x1 + 1, z2 - 1, "east", y=6)
    wardrobe(x2 - 1, z1 + 4, "west")
    shelf_row(x1 + 6, z1 + 1, x1 + 8, z1 + 1, y=6, kind="bookshelf")
    gold(x1 + 4, 1, z2 - 2); gold(x2 - 3, 6, z1 + 3); gold(x1 + 5, 6, z2 - 3)
    wp((x1 + x2) // 2, 1, (z1 + z2) // 2 + 2); wp((x1 + x2) // 2, 6, (z1 + z2) // 2 + 1)


house(28, 57, 40, 70, "birch_planks", "light_blue", "W", 7, "Дверь голубого дома")
house(28, 80, 40, 93, "stripped_birch_log", "yellow", "N", 6, "Дверь жёлтого дома")
tree(30, 74, 4, "birch")
tree(38, 76, 4, "birch")

# ------------------------------------------------------------------ SW: warehouse (x 4..20, z 79..94)
shell(4, 79, 20, 94, 2, "stone_bricks", floor="cobblestone", roof="cobblestone_slab", trim="oak_log")
clear(5, 5, 80, 19, 5, 93)  # double-height hall
fill(5, 5, 80, 19, 5, 83, "spruce_planks")  # mezzanine
fill(7, 6, 84, 19, 6, 84, "spruce_fence")
for i in range(4):  # stairs up to the mezzanine along the west wall
    for x in (5, 6):
        setb(x, 1 + i, 87 - i, "spruce_stairs", facing="north", half="bottom", shape="straight", waterlogged="false")
        for yy in range(1, 1 + i):
            setb(x, yy, 87 - i, "spruce_planks")
door("E", 4, 79, 20, 94, 6, name="Ворота склада", awning="brown_wool")
door("N", 4, 79, 20, 94, 8)
for (x, z) in [(12, 88), (15, 88), (12, 91), (17, 91), (14, 85)]:
    fill(x, 1, z, x + 1, 2, z + 1, "barrel", facing="up", open="false")
setb(15, 3, 88, "barrel", facing="up", open="false")
hide(13, 1, 90)
wardrobe(19, 93, "west")
setb(6, 6, 81, "chest", facing="east", type="single", waterlogged="false")
gold(10, 1, 89); gold(18, 1, 82); gold(8, 6, 82); gold(16, 6, 81)
wp(14, 1, 83); wp(9, 1, 91); wp(12, 6, 81)
trap("Ящики падают", "slow", (19, 2, 87), "west", ((5, 1, 85), (19, 4, 93)))

# ------------------------------------------------------------------ SE: hotel (x 57..78, z 57..76), 2 floors
shell(57, 57, 78, 76, 2, "smooth_sandstone", floor="birch_planks", roof="cut_sandstone_slab", trim="stripped_jungle_log")
door("N", 57, 57, 78, 76, 9, name="Вход в отель", awning="purple_wool")
door("W", 57, 57, 78, 76, 9)
fill(64, 1, 62, 71, 1, 62, "stripped_jungle_log", axis="x")  # reception
setb(70, 2, 62, "bell", attachment="floor", facing="north", powered="false")
stairs_up(59, 72, "east")
inner_wall_z(66, 58, 77, 6, door_at=67)
for x0 in (58, 64, 70):  # rooms upstairs
    inner_wall_x(x0 + 5 if x0 + 5 < 77 else 77, 58, 65, 6) if x0 < 70 else None
    bed(x0 + 2, 59, "south", "purple", y=6)
    wardrobe(x0 + 4, 64, "west", y=6)
    clear(x0 + 2, 6, 66, x0 + 3, 8, 66)
for x0 in (58, 70):
    table(x0 + 2, 74, y=6); chair(x0 + 3, 74, "west", y=6)
for (x, z) in [(61, 67), (66, 70), (73, 68)]:
    table(x, z); chair(x - 1, z, "east"); chair(x + 1, z, "west")
setb(75, 1, 74, "jukebox", has_record="false")
wardrobe(77, 59, "west")
gold(60, 1, 60); gold(74, 1, 65); gold(68, 1, 74); gold(60, 6, 61); gold(72, 6, 61); gold(68, 6, 72)
wp(67, 1, 66); wp(65, 1, 73); wp(74, 1, 70); wp(61, 6, 62); wp(67, 6, 62); wp(73, 6, 62); wp(68, 6, 71)
trap("Пожарная тревога", "glow", (58, 2, 66), "east", ((58, 1, 58), (77, 9, 75)))

# ------------------------------------------------------------------ SE: houses (x 86..94, z 57..69) and (x 86..94, z 84..94)
def cottage(x1, z1, x2, z2, wall, color, door_side, door_at, name):
    shell(x1, z1, x2, z2, 1, wall, floor="spruce_planks", roof="brick_slab", trim="dark_oak_log")
    door(door_side, x1, z1, x2, z2, door_at, name=name, awning=color + "_wool")
    bed(x2 - 2, z1 + 1, "south", color)
    wardrobe(x2 - 1, z2 - 1, "west")
    table(x1 + 2, z2 - 2); chair(x1 + 3, z2 - 2, "west")
    setb(x1 + 1, 1, z1 + 1, "furnace", facing="east", lit="false")
    gold(x1 + 3, 1, z1 + 3); gold(x2 - 3, 1, z2 - 2)
    wp((x1 + x2) // 2, 1, (z1 + z2) // 2)


cottage(86, 57, 94, 69, "mossy_stone_bricks", "green", "W", 5, "Дверь зелёного домика")
cottage(86, 84, 94, 94, "andesite", "cyan", "W", 4, "Дверь бирюзового домика")

# ------------------------------------------------------------------ SE: market yard (x 57..79, z 83..94)
fill(57, 0, 83, 79, 0, 94, "packed_mud")
for x0 in (58, 64, 70, 76):  # stalls
    if x0 + 3 > 79:
        continue
    for (x, z) in [(x0, 85), (x0 + 3, 85), (x0, 88), (x0 + 3, 88)]:
        fill(x, 1, z, x, 3, z, "oak_fence")
    fill(x0, 4, 85, x0 + 3, 4, 88, ["red_wool", "white_wool", "yellow_wool", "blue_wool"][(x0 // 6) % 4])
    fill(x0 + 1, 1, 85, x0 + 2, 1, 85, "barrel", facing="up", open="false")
for (x, z) in [(60, 92), (68, 92), (75, 92)]:
    fill(x, 1, z, x + 1, 1, z, "hay_block")
tree(78, 93, 4, "spruce") if False else tree(79, 93, 4, "oak")
hide(77, 1, 86)
gold(61, 1, 87); gold(67, 1, 90); gold(73, 1, 87)
wp(63, 1, 90); wp(74, 1, 90)

# ------------------------------------------------------------------ outdoors: fences, trees, street gold & waypoints
for (x, z) in [(3, 20), (40, 20), (3, 24), (56, 20), (94, 24), (3, 52), (94, 44), (24, 95), (82, 95),
               (60, 79), (25, 54), (79, 54), (26, 42), (72, 42)]:
    if not get(x, 1, z):
        tree(x, z, 4, "oak" if (x + z) % 2 else "birch")
for (x, z) in [(20, 30), (22, 8), (75, 12), (75, 33), (24, 66), (82, 66), (30, 22), (66, 22), (20, 76), (70, 80),
               (48, 30), (48, 66), (30, 48), (66, 48), (48, 8), (48, 88), (8, 48), (88, 48)]:
    gold(x, 1, z)
for (x, z) in [(48, 40), (48, 56), (40, 48), (56, 48), (48, 20), (48, 76), (20, 48), (76, 48), (48, 92), (48, 4),
               (4, 48), (92, 48), (22, 22), (75, 22), (24, 77), (82, 80), (12, 22), (64, 22), (34, 76), (66, 80)]:
    wp(x, 1, z)
# wooden fences in back yards for cover
for (x1, z1, x2, z2) in [(42 - 1, 5, 41, 18), (55, 26, 55, 38), (42 - 1, 60, 41, 72), (55, 84, 55, 92)]:
    for z in range(z1, z2 + 1):
        setb(x1, 1, z, "spruce_fence")
        if z % 4 == 0:
            blocks.pop((x1, 1, z), None)

spawn_pts = [(48, 1, 41), (41, 1, 48), (55, 1, 48), (48, 1, 55), (11, 1, 11), (30, 1, 13), (14, 1, 31), (33, 1, 29),
             (64, 1, 12), (83, 1, 9), (63, 1, 31), (82, 1, 31), (12, 1, 60), (34, 1, 65), (14, 1, 83), (67, 1, 66),
             (90, 1, 63), (63, 1, 90), (34, 1, 88), (90, 1, 88)]
meta["spawns"] = [[x + 0.5, y, z + 0.5] for (x, y, z) in spawn_pts]

# ------------------------------------------------------------------ supports for hanging/attached blocks
FACE = {"north": (0, 0, 1), "south": (0, 0, -1), "west": (1, 0, 0), "east": (-1, 0, 0)}
for (x, y, z), (name, props) in list(blocks.items()):
    if name == "lantern" and props.get("hanging") == "true":
        above = get(x, y + 1, z)
        if above is None or "pane" in above:
            blocks.pop((x, y, z), None)
    if name in ("stone_button", "lever") and props.get("face") == "wall":
        dx, dy, dz = FACE[props["facing"]]
        sup = get(x + dx, y, z + dz)
        if sup is None or "pane" in sup or "bars" in sup:
            setb(x + dx, y, z + dz, "stripped_spruce_log")

# ------------------------------------------------------------------ sanity: nothing solid where players spawn/walk to
solid_ok = {None, "water", "lantern", "stone_button", "lever", "oak_pressure_plate", "dirt_path"}
for key in ("spawns", "waypoints", "gold", "hide"):
    for (x, y, z) in meta[key]:
        bx, by, bz = int(x), int(y), int(z)
        for yy in (by, by + 1):
            b = get(bx, yy, bz)
            if b not in solid_ok:
                blocks.pop((bx, yy, bz), None)
                print("cleared", key, (bx, yy, bz), b)
        assert get(bx, by - 1, bz) is not None, (key, x, y, z)

# ------------------------------------------------------------------ write
xs = [p[0] for p in blocks]; ys = [p[1] for p in blocks]; zs = [p[2] for p in blocks]
mny = min(ys)
assert (min(xs), min(zs)) == (0, 0)
# shift so that the lowest layer is y = 0 in the template
shifted = {(x, y - mny, z): v for (x, y, z), v in blocks.items()}
for key in ("spawns", "waypoints", "gold", "hide"):
    meta[key] = [[x, y - mny, z] for (x, y, z) in meta[key]]
for g in meta["gates"]:
    g["blocks"] = [[x, y - mny, z] for (x, y, z) in g["blocks"]]
for s in meta["secrets"]:
    s["lever"] = [s["lever"][0], s["lever"][1] - mny, s["lever"][2]]
    s["blocks"] = [[x, y - mny, z] for (x, y, z) in s["blocks"]]
for t in meta["traps"]:
    t["button"] = [t["button"][0], t["button"][1] - mny, t["button"][2]]
    t["min"] = [t["min"][0], t["min"][1] - mny, t["min"][2]]
    t["max"] = [t["max"][0], t["max"][1] - mny, t["max"][2]]
size = [max(xs) + 1, max(ys) - mny + 1, max(zs) + 1]
palette, pidx, blist = [], {}, []
for (x, y, z), (name, props) in sorted(shifted.items()):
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
             "entities": List[Compound]([])}).save("town.nbt", gzipped=True)
meta["size"] = size
json.dump(meta, open("town.json", "w"), indent=1, ensure_ascii=False)
print("size", size, "blocks", len(blocks), "gold", len(meta["gold"]), "spawns", len(meta["spawns"]),
      "waypoints", len(meta["waypoints"]), "hide", len(meta["hide"]), "traps", len(meta["traps"]),
      "gates", len(meta["gates"]), "secrets", len(meta["secrets"]))
