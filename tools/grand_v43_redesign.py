"""Architectural layouts for Grand Royale Palace and Salon Royale on Minecraft 1.21.1.

The Palace organizes 17 games and three service destinations around its central
Poké Ball plaza. The Salon fits eight games and a four-stall market behind the
west card hall. New placements preserve both exterior floor footprints.
"""

from collections import Counter, deque
from itertools import product
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

NS = "cobbleroyale"
DIRECTIONS = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}

# Harmonized Luxury Pokémon Casino Palette (neoclassical quartz + gold/copper + warm oak + velvet zones)
QUARTZ = "smooth_quartz"
QUARTZ_PILLAR = "quartz_pillar[axis=y]"
CHISELED_Q = "chiseled_quartz_block"
CALCITE = "calcite"
DIORITE = "polished_diorite"
SLATE = "polished_deepslate"
TILES = "deepslate_tiles"
DARK = "polished_blackstone"
DARK_BRICK = "polished_blackstone_bricks"
GOLD = "gold_block"
COPPER = "waxed_cut_copper"
TEAL = "waxed_oxidized_cut_copper"
WALNUT = "dark_oak_planks"
SPRUCE = "spruce_planks"
OAK_LOG = "stripped_dark_oak_log[axis=y]"
RED_CONC = "red_concrete"
WHITE_CONC = "white_concrete"
BLACK_CONC = "black_concrete"
VELVET = "red_terracotta"
RED_WOOL = "red_wool"
EMERALD = "green_terracotta"
GREEN_WOOL = "green_wool"
SAPPHIRE = "blue_terracotta"
CYAN_T = "cyan_terracotta"
PURPLE_T = "purple_terracotta"
AMBER_T = "orange_terracotta"
LIGHT_GRAY_T = "light_gray_terracotta"
WARM_LIGHT = "ochre_froglight"
COOL_LIGHT = "pearlescent_froglight"
SEA_LIGHT = "sea_lantern"
GLASS_CLEAR = "white_stained_glass"
GLASS_SKY = "light_blue_stained_glass"
GLASS_CYAN = "cyan_stained_glass"
GLASS_GOLD = "yellow_stained_glass"
MOSS = "moss_block"
LEAVES_AZALEA = "azalea_leaves[persistent=true,waterlogged=false]"
LEAVES_FLOWER = "flowering_azalea_leaves[persistent=true,waterlogged=false]"
WATER = "water[level=0]"
END_ROD = "end_rod[facing=up]"
CHAIN_Y = "chain[axis=y,waterlogged=false]"
CHAIN_X = "chain[axis=x,waterlogged=false]"
CHAIN_Z = "chain[axis=z,waterlogged=false]"
LANTERN_FLOOR = "lantern[hanging=false,waterlogged=false]"
LANTERN_HANG = "lantern[hanging=true,waterlogged=false]"
BOOKSHELF = "bookshelf"
CAULDRON = "cauldron"
FLOWER_POT_AZALEA = "potted_azalea_bush"
FLOWER_POT_TULIP = "potted_red_tulip"
FLOWER_POT_FERN = "potted_fern"


def mc(block):
    return block if ":" in block else f"minecraft:{block}"


def state(name, **props):
    full = mc(name)
    return full + "[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]"


def decor(kind, facing="north"):
    return state(f"{NS}:{kind}", facing=facing)


def slab(mat, kind="bottom"):
    return state(mat, type=kind, waterlogged="false")


def stairs(mat, facing="north", half="bottom"):
    return state(mat, facing=facing, half=half, shape="straight", waterlogged="false")


def door_pair(b, x, z, axis, facing):
    """Place a closed double dark-oak door (2 blocks wide, 2 blocks tall)."""
    if axis == "x":
        for i, hinge in ((0, "left"), (1, "right")):
            for half in ("lower", "upper"):
                y = 1 if half == "lower" else 2
                b.set(x + i, y, z, state("dark_oak_door", facing=facing, half=half,
                                         hinge=hinge, open="false", powered="false"))
    else:
        for i, hinge in ((0, "left"), (1, "right")):
            for half in ("lower", "upper"):
                y = 1 if half == "lower" else 2
                b.set(x, y, z + i, state("dark_oak_door", facing=facing, half=half,
                                         hinge=hinge, open="false", powered="false"))


def single_door(b, x, z, facing, hinge="left"):
    for half in ("lower", "upper"):
        y = 1 if half == "lower" else 2
        b.set(x, y, z, state("dark_oak_door", facing=facing, half=half,
                                 hinge=hinge, open="false", powered="false"))


def place_potted_tree(b, x, z, tall=True, label=None):
    """Decorative indoor cherry-blossom ornamental tree in a marble-and-gold planter."""
    tag = label or f"decor/blossom-tree-{x}-{z}"
    b.place("royale_blossom_tree", tag, x, 1, z, "north")


def place_bistro_table(b, x, z, chairs=("north", "south"), label=None):
    """Luxury octagonal bistro table with warm tabletop lantern & sittable velvet chairs."""
    tag = label or f"decor/bistro-{x}-{z}"
    b.place("royale_bistro_table", tag, x, 1, z, "north")
    for side in chairs:
        dx, dz = DIRECTIONS[side]
        opposite = {"north": "south", "south": "north", "east": "west", "west": "east"}[side]
        b.set(x + dx, 1, z + dz, decor("velvet_chair", opposite))


def place_coffee_table(b, x, z, facing="north", label=None):
    """Luxury walnut & marble lounge coffee table (2x1x1)."""
    tag = label or f"decor/coffee-table-{x}-{z}"
    b.place("royale_coffee_table", tag, x, 1, z, facing)


def try_place_wall_decor(b, key, label, x, y, z, facing):
    """Place upper-wall sconces/banners strictly against solid opaque masonry (never on windows or air)."""
    # Backplate sits on the side opposite `facing` (e.g. facing=north -> wall is at z+1)
    dx, dz = DIRECTIONS[facing]
    wx, wz = x - dx, z - dz
    for wy in (y, y + 1):
        backing = b.blocks.get((wx, wy, wz), "")
        if not backing or "glass" in backing or "door" in backing:
            return
    try:
        b.place(key, label, x, y, z, facing)
    except ValueError:
        pass


def paint_zone_floor(b, x0, z0, x1, z1, field, border=GOLD, trim=SLATE, light_step=0):
    """Luxury flush inlaid floor at y=0 with trim border and optional subtle recessed warm light."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = min(x - x0, x1 - x, z - z0, z1 - z)
            if edge == 0:
                mat = trim
            elif edge == 1:
                mat = border if ((x + z) % 2 == 0) else field
            else:
                mat = field
                if light_step and (x - x0) % light_step == 3 and (z - z0) % light_step == 3:
                    mat = WARM_LIGHT
            b.set(x, 0, z, mat)


def paint_circular_plaza(b, cx, cz, radius):
    """Radial luxury quartz/calcite/gold inlaid floor for the central Poké Ball plaza."""
    for x in range(cx - radius - 1, cx + radius + 2):
        for z in range(cz - radius - 1, cz + radius + 2):
            d = math.hypot(x - cx, z - cz)
            if d > radius + 0.4:
                continue
            if abs(d - radius) <= 0.7:
                mat = GOLD
            elif abs(d - (radius - 1.2)) <= 0.65:
                mat = SLATE
            elif abs(d - (radius - 4.0)) <= 0.6:
                mat = GOLD if (x + z) % 2 == 0 else QUARTZ
            elif d <= radius - 5.0:
                mat = CALCITE if (x + z) % 2 == 0 else QUARTZ
            else:
                mat = QUARTZ if ((x - cx) % 2 == 0 or (z - cz) % 2 == 0) else CALCITE
            b.set(x, 0, z, mat)


def build_pokeball_fountain(b, cx, cz, large=True):
    """Sculptural 3D Poké Ball Fountain on a stepped circular glowing water basin."""
    basin_r = 5 if large else 3
    ball_r = 3 if large else 2
    ball_cy = 7 if large else 5

    # Circular water basin & quartz rim at y=1
    for x in range(cx - basin_r, cx + basin_r + 1):
        for z in range(cz - basin_r, cz + basin_r + 1):
            d = math.hypot(x - cx, z - cz)
            if d > basin_r + 0.35:
                continue
            if d >= basin_r - 0.75:
                b.set(x, 0, z, SLATE)
                b.set(x, 1, z, QUARTZ if (x + z) % 2 == 0 else CHISELED_Q)
                if (x == cx or z == cz) and large:
                    b.set(x, 1, z, GOLD)
            elif d >= 1.6:
                b.set(x, 0, z, SEA_LIGHT if (abs(x - cx) == 2 and abs(z - cz) == 2) else DIORITE)
                b.set(x, 1, z, WATER)
            else:
                b.set(x, 0, z, SLATE)
                b.set(x, 1, z, QUARTZ)

    # Central stepped pedestal rising from water to base of sphere
    ped_top = ball_cy - ball_r
    for y in range(1, ped_top + 1):
        for dx, dz in product(range(-1, 2), range(-1, 2)):
            if y == 1 or abs(dx) + abs(dz) <= 1:
                mat = GOLD if y == ped_top else (QUARTZ_PILLAR if dx == 0 and dz == 0 else QUARTZ)
                b.set(cx + dx, y, cz + dz, mat)

    # 3D Sculpted Poké Ball Sphere (sleeker rounded silhouette + clean equatorial seam)
    for dx, dy, dz in product(range(-ball_r, ball_r + 1),
                              range(-ball_r, ball_r + 1),
                              range(-ball_r, ball_r + 1)):
        dist = math.sqrt(dx * dx + dy * dy + dz * dz)
        if dist > ball_r + 0.22:
            continue
        if dy == 0:
            mat = BLACK_CONC
        elif dy > 0:
            mat = RED_CONC
        else:
            mat = QUARTZ
        b.set(cx + dx, ball_cy + dy, cz + dz, mat)

    # Iconic luminous center Poké Ball button cleanly inset on the black equatorial band
    faces = [(0, -ball_r), (0, ball_r)] + ([(-ball_r, 0), (ball_r, 0)] if large else [])
    for fx, fz in faces:
        b.set(cx + fx, ball_cy, cz + fz, SEA_LIGHT)
        if large:
            if fx == 0:
                b.set(cx - 1, ball_cy, cz + fz, QUARTZ)
                b.set(cx + 1, ball_cy, cz + fz, QUARTZ)
            else:
                b.set(cx + fx, ball_cy, cz - 1, QUARTZ)
                b.set(cx + fx, ball_cy, cz + 1, QUARTZ)

    # Four diagonal curved lush planter beds ringing the fountain basin
    planter_dist = 7 if large else 4
    for sx, sz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        px, pz = cx + sx * planter_dist, cz + sz * planter_dist
        if large:
            # 3x3 diagonal L-shaped planter curb with flowering azalea bushes
            for ox, oz in ((0, 0), (-sx, 0), (0, -sz)):
                tx, tz = px + ox, pz + oz
                b.set(tx, 1, tz, MOSS)
                b.set(tx, 2, tz, LEAVES_FLOWER if (ox == 0 and oz == 0) else LEAVES_AZALEA)
                if ox == 0 and oz == 0:
                    b.set(tx, 3, tz, LEAVES_FLOWER)
            b.set(px + sx, 1, pz, WARM_LIGHT)
            b.set(px + sx, 2, pz, slab("smooth_quartz_slab", "bottom"))
        else:
            b.set(px, 1, pz, MOSS)
            b.set(px, 2, pz, LEAVES_FLOWER)
            b.set(px, 3, pz, LEAVES_AZALEA)


def build_facade_pokeball_medallion(b, cx, z_face, cy, r):
    """Sculpted circular Poké Ball crest on the monumental arched entrance pediment."""
    for dx in range(-r - 1, r + 2):
        for dy in range(-r - 1, r + 2):
            d = math.hypot(dx, dy)
            if d > r + 1.15:
                continue
            if d > r + 0.15:
                # Gold & quartz neoclassical arch surround
                mat = GOLD if (abs(dx) + abs(dy)) % 2 == 0 else QUARTZ
            elif dy == 0:
                mat = BLACK_CONC
            elif dy > 0:
                mat = RED_CONC
            else:
                mat = QUARTZ
            b.set(cx + dx, cy + dy, z_face, mat)
    b.set(cx, cy, z_face, SEA_LIGHT)
    if r >= 4:
        b.set(cx - 1, cy, z_face, QUARTZ)
        b.set(cx + 1, cy, z_face, QUARTZ)


def build_exterior_wall_x(b, z, x0, x1, y_top, window_centers, win_half=2, win_low=3, win_high=9,
                          outward_dz=-1):
    """Neoclassical exterior wall running along X with pilasters, arched windows and cornices."""
    for x in range(x0, x1 + 1):
        for y in range(1, y_top + 1):
            if y == 1:
                mat = SLATE
            elif y == 2:
                mat = CHISELED_Q
            elif y == y_top:
                mat = SLATE
            elif y == y_top - 1:
                mat = GOLD if x % 4 == 0 else QUARTZ
            elif y == y_top - 2:
                mat = TEAL
            else:
                mat = CALCITE if y % 2 == 0 else QUARTZ
            b.set(x, y, z, mat)
    # Recessed neoclassical arched window bays with flanking quartz pilasters
    for cx in window_centers:
        for dx in range(-win_half - 1, win_half + 2):
            wx = cx + dx
            if wx <= x0 + 1 or wx >= x1 - 1:
                continue
            if abs(dx) == win_half + 1:
                for y in range(2, y_top - 1):
                    b.set(wx, y, z, QUARTZ_PILLAR)
                b.set(wx, 2, z + outward_dz, SLATE)
                for y in range(3, y_top - 2):
                    b.set(wx, y, z + outward_dz, QUARTZ_PILLAR)
                b.set(wx, y_top - 2, z + outward_dz, GOLD)
                b.set(wx, 3, z + outward_dz, WARM_LIGHT)
            else:
                b.set(wx, win_low - 1, z, QUARTZ)
                b.set(wx, win_low - 1, z + outward_dz, slab("smooth_quartz_slab", "top"))
                for y in range(win_low, win_high + 1):
                    arch_cut = (y == win_high and abs(dx) == win_half)
                    b.set(wx, y, z, QUARTZ if arch_cut else (GLASS_GOLD if y == win_high else GLASS_SKY))
                b.set(wx, win_high + 1, z, GOLD if dx == 0 else QUARTZ)


def build_exterior_wall_z(b, x, z0, z1, y_top, window_centers, win_half=2, win_low=3, win_high=9,
                          outward_dx=-1):
    """Neoclassical exterior wall running along Z with pilasters, arched windows and cornices."""
    for z in range(z0, z1 + 1):
        for y in range(1, y_top + 1):
            if y == 1:
                mat = SLATE
            elif y == 2:
                mat = CHISELED_Q
            elif y == y_top:
                mat = SLATE
            elif y == y_top - 1:
                mat = GOLD if z % 4 == 0 else QUARTZ
            elif y == y_top - 2:
                mat = TEAL
            else:
                mat = CALCITE if y % 2 == 0 else QUARTZ
            b.set(x, y, z, mat)
    for cz in window_centers:
        for dz in range(-win_half - 1, win_half + 2):
            wz = cz + dz
            if wz <= z0 + 1 or wz >= z1 - 1:
                continue
            if abs(dz) == win_half + 1:
                for y in range(2, y_top - 1):
                    b.set(x, y, wz, QUARTZ_PILLAR)
                b.set(x + outward_dx, 2, wz, SLATE)
                for y in range(3, y_top - 2):
                    b.set(x + outward_dx, y, wz, QUARTZ_PILLAR)
                b.set(x + outward_dx, y_top - 2, wz, GOLD)
                b.set(x + outward_dx, 3, wz, WARM_LIGHT)
            else:
                b.set(x, win_low - 1, wz, QUARTZ)
                b.set(x + outward_dx, win_low - 1, wz, slab("smooth_quartz_slab", "top"))
                for y in range(win_low, win_high + 1):
                    arch_cut = (y == win_high and abs(dz) == win_half)
                    b.set(x, y, wz, QUARTZ if arch_cut else (GLASS_GOLD if y == win_high else GLASS_SKY))
                b.set(x, win_high + 1, wz, GOLD if dz == 0 else QUARTZ)


def build_arched_partition_z(b, x, z0, z1, y_top, arch_spans):
    """Elegant interior colonnade divider along Z: low wainscoting + wide open arches + gold entablature."""
    for z in range(z0, z1 + 1):
        # Upper entablature beam runs cleanly across the colonnade
        b.set(x, y_top - 2, z, QUARTZ)
        b.set(x, y_top - 1, z, GOLD if z % 3 == 0 else TEAL)
        b.set(x, y_top, z, QUARTZ)
        in_arch = any(a0 <= z <= a1 for a0, a1 in arch_spans)
        if in_arch:
            # Subtle curved arch shoulders at top corners of opening
            for a0, a1 in arch_spans:
                if z in (a0, a1):
                    b.set(x, y_top - 3, z, QUARTZ)
            continue
        # Framed pillar/wainscoting section between arches
        b.set(x, 1, z, WALNUT)
        b.set(x, 2, z, SLATE)
        b.set(x, 3, z, slab("smooth_quartz_slab", "bottom"))
        # Full vertical quartz piers flanking every arch opening
        is_jamb = any(z == a0 - 1 or z == a1 + 1 for a0, a1 in arch_spans) or z in (z0, z1)
        if is_jamb:
            for y in range(1, y_top - 2):
                b.set(x, y, z, SLATE if y == 1 else (GOLD if y in (2, y_top - 3) else QUARTZ_PILLAR))
            b.set(x, 4, z, WARM_LIGHT)


def build_arched_partition_x(b, z, x0, x1, y_top, arch_spans):
    """Elegant interior colonnade divider along X: low wainscoting + wide open arches + gold entablature."""
    for x in range(x0, x1 + 1):
        b.set(x, y_top - 2, z, QUARTZ)
        b.set(x, y_top - 1, z, GOLD if x % 3 == 0 else TEAL)
        b.set(x, y_top, z, QUARTZ)
        in_arch = any(a0 <= x <= a1 for a0, a1 in arch_spans)
        if in_arch:
            for a0, a1 in arch_spans:
                if x in (a0, a1):
                    b.set(x, y_top - 3, z, QUARTZ)
            continue
        b.set(x, 1, z, WALNUT)
        b.set(x, 2, z, SLATE)
        b.set(x, 3, z, slab("smooth_quartz_slab", "bottom"))
        is_jamb = any(x == a0 - 1 or x == a1 + 1 for a0, a1 in arch_spans) or x in (x0, x1)
        if is_jamb:
            for y in range(1, y_top - 2):
                b.set(x, y, z, SLATE if y == 1 else (GOLD if y in (2, y_top - 3) else QUARTZ_PILLAR))
            b.set(x, 4, z, WARM_LIGHT)


def build_horseshoe_bar(b, cx, front_z, half_w, depth, large=True):
    """Grand curved horseshoe Bar & Lounge matching Image 1 & Image 2."""
    # Back-bar wall/cabinetry spine
    back_z = front_z + depth
    # Curved U-shaped counter using cobbleroyale:casino_counter
    for x in range(cx - half_w + 1, cx + half_w):
        if x == cx:
            b.merchant("snackmaster", x, front_z, "north", "bar")
            continue
        b.set(x, 1, front_z, decor("casino_counter", "north"))
        # Keep a public approach in front of the central Atelier.
        if (x - cx) % 2 == 0 or abs(x - cx) <= 2:
            b.set(x, 1, front_z - 1, decor("dealer_stool", "south"))
    # Curved corners & side wings of horseshoe counter
    for dz in range(1, depth - 1):
        b.set(cx - half_w, 1, front_z + dz, decor("casino_counter", "west"))
        b.set(cx + half_w, 1, front_z + dz, decor("casino_counter", "east"))
        if dz % 2 == 1:
            b.set(cx - half_w - 1, 1, front_z + dz, decor("dealer_stool", "east"))
            b.set(cx + half_w + 1, 1, front_z + dz, decor("dealer_stool", "west"))
    # Corner diagonal connectors
    b.set(cx - half_w, 1, front_z, SLATE)
    b.set(cx + half_w, 1, front_z, SLATE)
    b.set(cx - half_w, 2, front_z, LANTERN_FLOOR)
    b.set(cx + half_w, 2, front_z, LANTERN_FLOOR)

    # Symmetrical illuminated luxury back-bar crystal bottle cabinetry + central trophy centerpiece!
    back_x0 = cx - half_w + 1
    back_x1 = cx + half_w - 1
    # Place symmetrical 2-wide backbar cabinets left & right of center x=cx
    idx = 0
    for bx in range(cx - 2, back_x0 - 1, -2):
        b.place("royale_bar_backbar", f"bar/backbar-l-{idx}", bx, 1, back_z, "north")
        idx += 1
    b.place("royale_trophy_vitrine", "bar/backbar-center-trophy", cx, 1, back_z, "north")
    idx = 0
    for bx in range(cx + 1, back_x1, 2):
        b.place("royale_bar_backbar", f"bar/backbar-r-{idx}", bx, 1, back_z, "north")
        idx += 1
    # Floating illuminated soffit canopy suspended cleanly from the ceiling by vertical chains + warm pendant lanterns!
    canopy_y = 6 if large else 5
    ceil_y = 16 if large else 11
    for x in range(cx - half_w, cx + half_w + 1):
        for z in range(front_z, back_z + 1):
            edge = x in (cx - half_w, cx + half_w) or z in (front_z, back_z)
            if edge:
                b.set(x, canopy_y, z, GOLD if (x + z) % 3 == 0 else WALNUT)
                if x in (cx - half_w, cx + half_w) and z in (front_z, back_z):
                    for cy in range(canopy_y + 1, ceil_y):
                        if (x, cy, z) not in b.blocks:
                            b.set(x, cy, z, CHAIN_Y)
            elif (x - cx) % 2 == 0 and z == front_z + 1:
                b.set(x, canopy_y, z, WARM_LIGHT)
            else:
                b.set(x, canopy_y, z, SPRUCE)
    for lx in (cx - half_w + 2, cx, cx + half_w - 2):
        b.set(lx, canopy_y - 1, front_z, LANTERN_HANG)


def build_emergency_exit_x(b, x, cz, facing):
    """Clearly framed emergency exit double doorway along an X exterior wall."""
    for dz in (-1, 0):
        for y in range(1, 5):
            b.set(x, y, cz + dz, None)
    door_pair(b, x, cz - 1, "z", facing)
    b.set(x, 3, cz - 1, GLASS_CYAN)
    b.set(x, 3, cz, GLASS_CYAN)
    b.set(x, 4, cz - 1, WARM_LIGHT)
    b.set(x, 4, cz, WARM_LIGHT)
    # Clear exterior step pad outside wall
    out_x = x - 1 if x < b.size[0] // 2 else x + 1
    for dz in (-1, 0):
        b.set(out_x, 0, cz + dz, QUARTZ)
        for y in range(1, 5):
            b.set(out_x, y, cz + dz, None)


def build_domed_skylight(b, cx, cz, half_x, half_z, base_y, peak_y):
    """Soaring stepped octagonal glass dome skylight flooding the central Poké Ball plaza."""
    # Clear interior shaft cleanly up to dome
    for x in range(cx - half_x + 1, cx + half_x):
        for z in range(cz - half_z + 1, cz + half_z):
            for y in range(base_y, peak_y):
                b.set(x, y, z, None)
    # Stepped concentric skylight drum & glazed dome
    tiers = peak_y - base_y
    for step in range(tiers + 1):
        y = base_y + step
        rx = max(2, half_x - step)
        rz = max(2, half_z - step)
        for x in range(cx - rx, cx + rx + 1):
            for z in range(cz - rz, cz + rz + 1):
                # Octagonal bevel at corners
                corner = abs(x - cx) + abs(z - cz) > (rx + rz - max(2, step // 2 + 2))
                if corner:
                    continue
                on_rim = (abs(x - cx) == rx or abs(z - cz) == rz
                          or abs(x - cx) + abs(z - cz) == (rx + rz - max(2, step // 2 + 2)))
                if step == tiers:
                    # Top crown glass + central gold finial
                    mat = GOLD if (x == cx and z == cz) else (QUARTZ if on_rim else GLASS_SKY)
                    b.set(x, y, z, mat)
                elif on_rim:
                    is_rib = (x == cx or z == cz or abs(x - cx) == abs(z - cz))
                    mat = GOLD if (step == 0 and (x + z) % 2 == 0) else (QUARTZ if is_rib else (GLASS_SKY if step >= 2 else TEAL))
                    b.set(x, y, z, mat)


# ==============================================================================
# 1. GRAND ROYALE PALACE (96 x 28 x 96) — Faithful to Image 2 Floorplan
# ==============================================================================

def build_grand_royale_palace(Building, manifests):
    b = Building("grand_royale_palace", (96, 28, 96), manifests)
    b.entry = (48, 1, 0)

    # --- 1. Base Foundation Floor (y=0) covering [2..93] x [0..94] (zero overhang!) ---
    for x, z in product(range(2, 94), range(0, 95)):
        edge = min(x - 2, 93 - x, z, 94 - z)
        mat = SLATE if edge == 0 else (GOLD if edge == 1 and (x + z) % 4 == 0 else QUARTZ if edge <= 2 else CALCITE)
        b.set(x, 0, z, mat)

    # --- 2. Zone-Differentiated Luxury Floor Inlays (y=0) ---
    # Front Arrival Promenade (z=0..16, x=43..53)
    paint_zone_floor(b, 43, 0, 53, 16, VELVET, border=GOLD, trim=SLATE)
    # Reception Foyer (x=32..63, z=10..24)
    paint_zone_floor(b, 32, 10, 63, 24, CALCITE, border=GOLD, trim=SLATE, light_step=8)
    # Inlaid mini Poké Ball carpet crest right in front of Reception at (48, 0, 14)
    for dx, dz in product(range(-3, 4), range(-2, 3)):
        d = math.hypot(dx, dz)
        if d <= 2.7:
            b.set(48 + dx, 0, 14 + dz, BLACK_CONC if dz == 0 else (RED_CONC if dz < 0 else QUARTZ))
    b.set(48, 0, 14, SEA_LIGHT)

    # The north wings announce the two service destinations from the entrance.
    copper = "waxed_cut_copper"
    paint_zone_floor(b, 5, 10, 30, 24, VELVET, border=copper, trim=SLATE, light_step=7)
    paint_zone_floor(b, 19, 10, 30, 23, "brown_terracotta", border=copper, trim=WALNUT)
    paint_zone_floor(b, 65, 10, 90, 24, CYAN_T, border=copper, trim=SLATE)
    for x, color in ((69, EMERALD), (75, SAPPHIRE), (81, VELVET), (87, PURPLE_T)):
        paint_zone_floor(b, x - 2, 10, x + 2, 15, color, border=copper, trim=WALNUT)
    paint_zone_floor(b, 65, 16, 90, 21, QUARTZ, border=copper, trim=SLATE)
    for x in range(46, 51):
        for z in range(16, 25):
            b.set(x, 0, z, VELVET if 47 <= x <= 49 else copper)

    # West Wings: Fast Games (Amber), Card Games (Sapphire), VIP Poker (Emerald)
    paint_zone_floor(b, 5, 26, 30, 42, AMBER_T, border=TEAL, trim=SLATE, light_step=8)
    paint_zone_floor(b, 5, 44, 30, 60, SAPPHIRE, border=GOLD, trim=SLATE, light_step=8)
    paint_zone_floor(b, 5, 62, 30, 78, EMERALD, border=GOLD, trim=SLATE, light_step=8)

    # East Wings: Slots Gallery (Purple/Gold), Special/Arcade (Cyan), VIP Roulette (Crimson)
    paint_zone_floor(b, 65, 26, 90, 42, PURPLE_T, border=GOLD, trim=SLATE, light_step=8)
    paint_zone_floor(b, 65, 44, 90, 60, CYAN_T, border=GOLD, trim=SLATE, light_step=8)
    paint_zone_floor(b, 65, 62, 90, 78, VELVET, border=GOLD, trim=SLATE, light_step=8)

    # Central Grand Atrium & Circular Poké Ball Plaza (x=32..63, z=25..57)
    paint_zone_floor(b, 32, 25, 63, 57, QUARTZ, border=GOLD, trim=SLATE)
    paint_circular_plaza(b, 48, 41, 14)
    # Wide radial main promenade stripes connecting plaza to N/S/E/W
    for z in range(25, 58):
        for x in range(46, 51):
            if math.hypot(x - 48, z - 41) > 6.0:
                b.set(x, 0, z, VELVET if x in (47, 48, 49) else GOLD)
    for x in range(31, 65):
        for z in range(39, 44):
            if math.hypot(x - 48, z - 41) > 6.0:
                b.set(x, 0, z, VELVET if z in (40, 41, 42) else GOLD)

    # Bar & Lounge (x=32..63, z=58..78) — warm walnut parquet & gold trim
    paint_zone_floor(b, 32, 58, 63, 78, SPRUCE, border=GOLD, trim=WALNUT, light_step=8)

    # Rear Service Spine, Restrooms & Back-of-House (z=80..90)
    paint_zone_floor(b, 5, 80, 17, 90, LIGHT_GRAY_T, border=QUARTZ, trim=SLATE)   # Restrooms H/M
    paint_zone_floor(b, 18, 80, 77, 82, DIORITE, border=QUARTZ, trim=SLATE)       # Service corridor
    paint_zone_floor(b, 18, 83, 38, 90, SPRUCE, border=WALNUT, trim=SLATE)        # Storage
    paint_zone_floor(b, 40, 83, 56, 90, LIGHT_GRAY_T, border=TEAL, trim=SLATE)    # Staff room
    paint_zone_floor(b, 58, 83, 77, 90, WALNUT, border=GOLD, trim=SLATE)          # Admin office
    paint_zone_floor(b, 79, 80, 90, 90, VELVET, border=GOLD, trim=SLATE)          # Private VIP vault

    # --- 3. Neoclassical Exterior Perimeter Walls (y=1..13) ---
    # Front Facade at z=9
    build_exterior_wall_x(b, 9, 4, 91, 13, (12, 22, 34, 62, 74, 84), win_half=2, win_low=3, win_high=9, outward_dz=-1)
    # Rear Facade at z=91
    build_exterior_wall_x(b, 91, 4, 91, 13, (12, 26, 40, 56, 70, 84), win_half=2, win_low=4, win_high=9, outward_dz=1)
    # West Facade at x=4
    build_exterior_wall_z(b, 4, 9, 91, 13, (17, 34, 52, 70, 85), win_half=3, win_low=3, win_high=9, outward_dx=-1)
    # East Facade at x=91
    build_exterior_wall_z(b, 91, 9, 91, 13, (17, 34, 52, 70, 85), win_half=3, win_low=3, win_high=9, outward_dx=1)

    # Corner solid neoclassical quoins
    for cx, cz in ((4, 9), (91, 9), (4, 91), (91, 91)):
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                px, pz = cx + dx, cz + dz
                if 2 <= px <= 93 and 1 <= pz <= 93:
                    for y in range(1, 14):
                        b.set(px, y, pz, SLATE if y <= 2 else (GOLD if y == 12 else QUARTZ_PILLAR))

    # --- 4. Monumental Entry Portico, Poké Ball Arch Pediment & Front Gardens (z=0..9) ---
    # Open grand double-height archway in front wall z=9
    for x in range(43, 54):
        for y in range(1, 8):
            if y == 7 and x in (43, 53):
                b.set(x, y, 9, QUARTZ)
            else:
                b.set(x, y, 9, None)
    # Portico Columns & Stepped Pediment (z=4..9, strictly within y=0 floor!)
    for px in (38, 42, 54, 58):
        for y in range(1, 12):
            b.set(px, y, 5, SLATE if y == 1 else (GOLD if y in (2, 11) else QUARTZ_PILLAR))
        b.set(px, 1, 4, SLATE)
        b.set(px, 2, 4, WARM_LIGHT)
    # Grand Portico Canopy & Upper Clerestory Pediment (y=11..23, z=5..9)
    b.fill(37, 11, 5, 59, 12, 9, QUARTZ)
    b.fill(36, 12, 4, 60, 12, 4, GOLD)
    b.fill(40, 13, 6, 56, 20, 9, QUARTZ)
    for step, y in enumerate((21, 22, 23)):
        b.fill(42 + step * 2, y, 7, 54 - step * 2, y, 9, QUARTZ if step != 1 else GOLD)
    # Sculpted Circular Poké Ball Medallion right on the Monumental Arch Pediment!
    build_facade_pokeball_medallion(b, 48, 5, 17, 4)
    # Hanging vertical crimson-gold facade banners flanking the portico (like Image 1!)
    for bx in (35, 61):
        for y in range(5, 12):
            b.set(bx, y, 8, GOLD if y in (5, 11) else (BLACK_CONC if y == 8 else (RED_CONC if y > 8 else QUARTZ)))
            b.set(bx, y, 7, None)
    # Symmetrical Front Landscaped Esplanade Fountains & Topiary Gardens (z=1..7)
    for fx in (17, 79):
        for x in range(fx - 8, fx + 9):
            for z in range(2, 7):
                if abs(x - fx) <= 3 and 3 <= z <= 5:
                    b.set(x, 0, z, DIORITE)
                    b.set(x, 1, z, QUARTZ if (abs(x - fx) == 3 or z in (3, 5)) else WATER)
                elif z in (2, 6):
                    b.set(x, 0, z, MOSS)
                    b.set(x, 1, z, LEAVES_FLOWER if x % 2 == 0 else LEAVES_AZALEA)
        b.set(fx, 1, 4, QUARTZ)
        b.set(fx, 2, 4, GOLD)
        b.set(fx, 3, 4, SEA_LIGHT)
    # Clear front arrival carpet completely
    b.fill(43, 1, 0, 53, 6, 8, None)

    # Four Emergency Exits along West/East outer walls (SW, SE, W, E — matching Image 2!)
    build_emergency_exit_x(b, 4, 17, "east")
    build_emergency_exit_x(b, 91, 17, "west")
    build_emergency_exit_x(b, 4, 81, "east")
    build_emergency_exit_x(b, 91, 81, "west")

    # --- 5. Interior Arched Colonnades & Room Dividers ---
    # Main West & East Colonnades separating the Central Spine from the 6 Gaming Wings (x=31, x=64)
    wing_arches = [(14, 21), (30, 38), (48, 56), (66, 74)]
    build_arched_partition_z(b, 31, 10, 78, 12, wing_arches)
    build_arched_partition_z(b, 64, 10, 78, 12, wing_arches)

    # Horizontal arched wing dividers between Waiting / Front / Mid / Back rooms (z=25, z=43, z=61)
    for z_div in (25, 43, 61):
        build_arched_partition_x(b, z_div, 5, 30, 12, [(14, 22)])
        build_arched_partition_x(b, z_div, 65, 90, 12, [(73, 81)])

    # Rear solid neoclassical acoustic wall separating Public Casino from Service Spine at z=79
    for x in range(5, 91):
        is_pilaster = (x % 6 == 0)
        for y in range(1, 12):
            if y == 1:
                mat = SLATE
            elif y == 2:
                mat = WALNUT
            elif y == 3:
                mat = GOLD if is_pilaster else CHISELED_Q
            elif y == 10:
                mat = TEAL
            elif y == 11:
                mat = GOLD
            elif is_pilaster:
                mat = QUARTZ_PILLAR
            elif y == 6 and (x % 6 == 3):
                mat = WARM_LIGHT
            else:
                mat = CALCITE if y % 2 == 0 else QUARTZ
            b.set(x, y, 79, mat)
    # Discreet service double doors into the Rear Service Corridor with golden transom lintels (no gap at y=3!)
    for dx in (19, 36, 58, 75):
        b.fill(dx, 1, 79, dx + 1, 2, 79, None)
        door_pair(b, dx, 79, "x", "south")
        b.set(dx, 3, 79, GLASS_GOLD)
        b.set(dx + 1, 3, 79, GLASS_GOLD)
        b.set(dx, 4, 79, GOLD)
        b.set(dx + 1, 4, 79, GOLD)

    # Interior partitions inside Rear Service Spine (z=80..90)
    # Restrooms block wall at x=18 (z=80..90) with separate Hombres (z=80..84) and Mujeres (z=86..90) doors
    for z in range(80, 91):
        for y in range(1, 12):
            b.set(18, y, z, SLATE if y == 1 else QUARTZ)
    b.fill(18, 1, 81, 18, 2, 82, None)
    single_door(b, 18, 81, "west")
    # Divider between Men's and Women's restrooms at z=85
    for x in range(5, 18):
        for y in range(1, 10):
            b.set(x, y, 85, QUARTZ)
    b.fill(15, 1, 85, 16, 2, 85, None)
    single_door(b, 15, 85, "south")
    # Rear Service Rooms north wall along service corridor at z=83 (x=19..77)
    for x in range(19, 78):
        for y in range(1, 12):
            b.set(x, y, 83, SLATE if y == 1 else QUARTZ)
    for rx in (39, 57, 78):
        for z in range(83 if rx != 78 else 80, 91):
            for y in range(1, 12):
                b.set(rx, y, z, SLATE if y == 1 else QUARTZ)
    # Doorways into Storage (28), Staff Room (48), Admin Office (67), and VIP Vault (78, z=81)
    for dx in (28, 48, 67):
        b.fill(dx, 1, 83, dx + 1, 2, 83, None)
        door_pair(b, dx, 83, "x", "south")
    b.fill(78, 1, 81, 78, 2, 81, None)
    single_door(b, 78, 81, "east")

    # --- 6. Bright Coffered Ceilings, Stepped Mansard Roof & Central Domed Skylight ---
    # Side wings ceiling at y=12 (interior height 11 blocks — airy and bright!)
    for x0, x1 in ((5, 31), (64, 90)):
        for x in range(x0, x1 + 1):
            for z in range(10, 91):
                is_beam = (x in (x0, x1, (x0 + x1) // 2) or z % 9 == 0)
                is_skylight = (not is_beam and z in range(28, 76) and abs(x - (x0 + x1) // 2) <= 4 and z % 9 in (3, 4, 5, 6))
                if is_skylight:
                    b.set(x, 12, z, GLASS_SKY)
                elif is_beam:
                    b.set(x, 12, z, QUARTZ)
                elif (x + z) % 8 == 0:
                    b.set(x, 12, z, WARM_LIGHT)
                else:
                    b.set(x, 12, z, CALCITE)
    # Rear Service ceiling at y=12 (x=32..63, z=79..90)
    for x in range(32, 64):
        for z in range(79, 91):
            b.set(x, 12, z, WARM_LIGHT if (x % 6 == 0 and z == 85) else CALCITE)

    # Central Grand Atrium Clerestory Walls rising from y=13..16 around x=31..64, z=10..79
    for z in range(10, 80):
        for x in (31, 64):
            for y in range(13, 17):
                win = (y in (14, 15) and z % 6 in (2, 3, 4))
                b.set(x, y, z, GLASS_SKY if win else (GOLD if y == 16 else QUARTZ))
    for x in range(31, 65):
        for z in (10, 79):
            for y in range(13, 17):
                win = (y in (14, 15) and x % 6 in (2, 3, 4))
                b.set(x, y, z, GLASS_SKY if win else (GOLD if y == 16 else QUARTZ))
    # Central Atrium Coffered Ceiling at y=16
    for x in range(32, 64):
        for z in range(11, 79):
            is_beam = (x in (32, 48, 63) or z % 8 == 0)
            b.set(x, 16, z, QUARTZ if is_beam else (WARM_LIGHT if (x % 6 == 0 and z % 6 == 0) else CALCITE))

    # Exterior Stepped Neoclassical Mansard Roof over Side Wings (y=13..18)
    for step, y in enumerate((13, 14, 15, 16)):
        for x0, x1 in ((4, 30), (65, 91)):
            rx0, rx1 = x0 + step, x1 - step
            rz0, rz1 = 9 + step, 91 - step
            if rx0 > rx1 or rz0 > rz1:
                continue
            for x in range(rx0, rx1 + 1):
                for z in range(rz0, rz1 + 1):
                    on_edge = x in (rx0, rx1) or z in (rz0, rz1)
                    if step == 3:
                        # Top cap with skylight glazing over gaming halls
                        sky = (z in range(28, 76) and abs(x - (x0 + x1) // 2) <= 4 and z % 9 in (3, 4, 5, 6))
                        b.set(x, y, z, GLASS_SKY if sky else (TEAL if on_edge else TILES))
                    elif on_edge:
                        b.set(x, y, z, GOLD if (step == 0 and (x + z) % 6 == 0) else (TILES if step % 2 == 1 else SLATE))

    # Central Atrium Roof Deck (y=17..19)
    for step, y in enumerate((17, 18, 19)):
        rx0, rx1 = 31 + step, 64 - step
        rz0, rz1 = 10 + step, 79 - step
        for x in range(rx0, rx1 + 1):
            for z in range(rz0, rz1 + 1):
                if step == 2 or x in (rx0, rx1) or z in (rz0, rz1):
                    b.set(x, y, z, TEAL if step == 2 and (x in (rx0, rx1) or z in (rz0, rz1)) else TILES)

    # SOARING CENTRAL OCTAGONAL GLASS DOME SKYLIGHT directly over the Poké Ball Plaza! (y=16..27)
    build_domed_skylight(b, 48, 41, 11, 11, 16, 26)

    # --- 7. Central Poké Ball Fountain Plaza, Reception & Grand Horseshoe Bar ---
    build_pokeball_fountain(b, 48, 41, large=True)
    # The ball's unmodified highest block is (48, 10, 41).
    for pos in product(range(45, 52), range(11, 16), range(38, 45)):
        assert pos not in b.blocks, ("Iron Tail display clearance", pos)
    assert b.blocks[(48, 10, 41)] == mc(RED_CONC)
    b.set(48, 11, 41, state(f"{NS}:iron_tail_display", facing="north"))

    # Twin low desks leave the five-block sightline open from entry to fountain.
    b.place("royale_reception", "lobby/reception-west", 38, 1, 18, "north")
    b.merchant("cashier", 42, 18, "north", "reception")
    b.place("royale_reception", "lobby/reception-east", 55, 1, 18, "north")
    for x, facing in ((37, "west"), (59, "east")):
        b.set(x, 1, 18, decor("casino_counter", facing))
        b.set(x, 2, 18, decor("art_deco_lamp", "north"))
    for x in (35, 36, 60, 61):
        b.place("royale_velvet_stanchion", f"lobby/stanchion-{x}", x, 1, 14, "north")

    # Banking desks have their own queue, on the way into the west lounge.
    b.merchant("banker", 20, 13, "south", "banking")
    b.merchant("chip_dealer", 26, 13, "south", "banking")
    for x in (18, 24):
        b.place("royale_trophy_shelf", f"bank/cabinet-{x}", x, 1, 11, "south")
    for x in (21, 27):
        b.set(x, 1, 13, decor("casino_counter", "south"))
    b.place("royale_zone_directory", "bank/directory", 27, 1, 22, "north")

    # Four ateliers share a gallery, with displays behind the counters and a continuous public aisle.
    market_stalls = (
        ("prize_dealer", 69, "royale_medal_display"),
        ("tm_instructor", 75, "royale_trophy_shelf"),
        ("battle_gear", 81, "royale_medal_display"),
        ("mr_lucky", 87, "royale_trophy_shelf"),
    )
    for role, x, showcase in market_stalls:
        b.merchant(role, x, 13, "south", "market")
        b.place(showcase, f"market/{role}-collection", x - 1, 1, 11, "south")
        b.place("royale_trophy_vitrine", f"market/{role}-vitrine", x + 1, 1, 13, "south")
        b.set(x - 1, 1, 13, decor("casino_counter", "south"))
        for xx in range(x - 2, x + 3):
            b.set(xx, 5, 13, copper if xx in (x - 2, x + 2) else WALNUT)
            b.set(xx, 5, 12, WALNUT)
        for xx in (x - 2, x + 2):
            b.set(xx, 4, 13, LANTERN_HANG)
            for y in range(6, 16):
                if (xx, y, 13) in b.blocks:
                    break
                b.set(xx, y, 13, CHAIN_Y)
    b.place("royale_zone_directory", "market/directory", 66, 1, 22, "north")
    b.place("royale_settee", "market/rest", 83, 1, 22, "north")

    # Grand Horseshoe Bar & Lounge (z=68..75, centered at x=48)
    build_horseshoe_bar(b, 48, 68, 7, 6, large=True)
    # 4 Luxury Bistro Lounge Tables overlooking the Bar & Central Plaza (z=61..64)
    place_bistro_table(b, 38, 61, ("north", "south", "west", "east"), "bar/bistro-nw")
    place_bistro_table(b, 58, 61, ("north", "south", "west", "east"), "bar/bistro-ne")
    place_bistro_table(b, 43, 63, ("north", "south", "west", "east"), "bar/bistro-sw")
    place_bistro_table(b, 53, 63, ("north", "south", "west", "east"), "bar/bistro-se")

    # Separate tables by play family and preserve two ways around every cabinet row.
    games = [
        ("coin_flip", "fast/coin-flip", 8, 1, 31, "north"),
        ("chuck_a_luck", "fast/chuck-a-luck", 15, 1, 30, "north"),
        ("fan_tan", "fast/fan-tan", 23, 1, 31, "north"),
        ("blackjack", "cards/blackjack", 8, 1, 48, "north"),
        ("stud", "cards/caribbean-stud", 20, 1, 48, "north"),
        ("red_dog", "cards/red-dog", 7, 1, 55, "north"),
        ("hilo", "cards/hilo", 15, 1, 55, "north"),
        ("andar_bahar", "cards/andar-bahar", 23, 1, 55, "north"),
        ("poker", "poker/texas-holdem", 8, 1, 67, "north"),
        ("omaha", "poker/omaha", 20, 1, 70, "south"),
        ("mines", "specials/mines", 68, 1, 47, "north"),
        ("crash", "specials/crash", 76, 1, 48, "north"),
        ("limbo", "specials/limbo", 85, 1, 47, "north"),
        ("boule", "specials/boule", 77, 1, 55, "north"),
        ("european_roulette", "roulette/european", 68, 1, 69, "north"),
        ("american_roulette", "roulette/american", 80, 1, 69, "south"),
    ]
    for side, x, facing in (("west", 69, "east"), ("east", 85, "west")):
        for index, z in enumerate((27, 29, 32, 35, 38, 40), 1):
            games.append(("slots", f"slots/{side}-{index}", x, 1, z, facing))
    for key, label, x, y, z, facing in games:
        b.place(key, label, x, y, z, facing, with_seats=True)
    paint_zone_floor(b, 74, 26, 81, 42, WALNUT, border=copper, trim=SLATE, light_step=5)

    # --- 9. ALL 14 GRAND FURNITURE FAMILIES + Lush Luxury Accents ---
    furniture = [
        # Entrance & Reception (Grand Arrival Hall)
        ("royale_sign_royale", "lobby/sign-royale", 43, 1, 11, "north"),
        ("royale_automaton_grand", "lobby/greeter-west", 40, 1, 11, "north"),
        ("royale_automaton_grand", "lobby/greeter-east", 55, 1, 11, "north"),
        ("royale_carpet", "lobby/carpet-west", 36, 1, 15, "north"),
        ("royale_carpet", "lobby/carpet-east", 57, 1, 15, "north"),
        ("royale_grand_chandelier", "lobby/chandelier", 47, 13, 16, "north"),
        ("royale_zone_directory", "lobby/directory-west", 33, 1, 10, "south"),
        ("royale_zone_directory", "lobby/directory-east", 61, 1, 10, "south"),
        ("royale_grand_clock", "lobby/clock-west", 36, 1, 10, "south"),
        ("royale_grand_clock", "lobby/clock-east", 59, 1, 10, "south"),
        ("royale_ottoman_bench", "lobby/bench-west", 34, 1, 20, "north"),
        ("royale_ottoman_bench", "lobby/bench-east", 60, 1, 20, "north"),
        ("royale_vip_standard", "lobby/standard-west", 44, 1, 10, "south"),
        ("royale_vip_standard", "lobby/standard-east", 52, 1, 10, "south"),

        # West & East Waiting Lounges (z=10..24) — Rich Social & Art Gallery Lounges
        ("royale_settee", "wait-west/sofa-north", 12, 1, 12, "south"),
        ("royale_settee", "wait-west/sofa-south", 12, 1, 20, "north"),
        ("royale_lounge_armchair", "wait-west/armchair-w", 9, 1, 16, "east"),
        ("royale_lounge_armchair", "wait-west/armchair-e", 17, 1, 16, "west"),
        ("royale_vitrine", "wait-west/vitrine", 8, 1, 22, "south"),
        ("royale_accent_fountain", "wait-west/fountain", 22, 1, 20, "north"),
        ("royale_trophy_shelf", "wait-west/shelf-n", 17, 1, 10, "south"),
        ("royale_medal_display", "wait-west/medals-s", 16, 1, 23, "north"),
        ("royale_sculpture_flame", "wait-west/sculpt-flame", 7, 1, 12, "east"),
        ("royale_sculpture_tide", "wait-west/sculpt-tide", 7, 1, 21, "east"),
        ("royale_floor_lamp", "wait-west/lamp-1", 10, 1, 12, "north"),
        ("royale_floor_lamp", "wait-west/lamp-2", 16, 1, 12, "north"),
        ("royale_grand_chandelier", "wait-west/chandelier", 16, 9, 17, "north"),

        ("royale_grand_chandelier", "wait-east/chandelier", 78, 9, 17, "north"),

        # Central Poké Ball Plaza — 4 Columns + 4 Benches + Peripheral Sculptures & Planter Benches (Fountain 100% intact!)
        ("royale_column", "plaza/col-nw", 35, 1, 28, "north"),
        ("royale_column", "plaza/col-ne", 59, 1, 28, "north"),
        ("royale_column", "plaza/col-sw", 35, 1, 52, "north"),
        ("royale_column", "plaza/col-se", 59, 1, 52, "north"),
        ("royale_settee", "plaza/bench-nw", 35, 1, 34, "east"),
        ("royale_settee", "plaza/bench-ne", 59, 1, 34, "west"),
        ("royale_settee", "plaza/bench-sw", 35, 1, 46, "east"),
        ("royale_settee", "plaza/bench-se", 59, 1, 46, "west"),
        ("royale_planter_bench", "plaza/pbench-nw", 40, 1, 26, "south"),
        ("royale_planter_bench", "plaza/pbench-ne", 55, 1, 26, "south"),
        ("royale_planter_bench", "plaza/pbench-sw", 40, 1, 56, "north"),
        ("royale_planter_bench", "plaza/pbench-se", 55, 1, 56, "north"),
        ("royale_sculpture_flame", "plaza/sculpt-nw", 38, 1, 27, "south"),
        ("royale_sculpture_tide", "plaza/sculpt-ne", 58, 1, 27, "south"),
        ("royale_sculpture_nature", "plaza/sculpt-sw", 38, 1, 55, "north"),
        ("royale_sculpture_astral", "plaza/sculpt-se", 58, 1, 55, "north"),
        ("royale_elemental_lamp", "plaza/lamp-nw", 33, 1, 27, "north"),
        ("royale_elemental_lamp", "plaza/lamp-ne", 62, 1, 27, "north"),
        ("royale_elemental_lamp", "plaza/lamp-sw", 33, 1, 55, "north"),
        ("royale_elemental_lamp", "plaza/lamp-se", 62, 1, 55, "north"),
        ("royale_grand_chandelier", "plaza/crown-north", 47, 13, 28, "north"),
        ("royale_grand_chandelier", "plaza/crown-south", 47, 13, 54, "north"),
        ("royale_grand_chandelier", "plaza/crown-west", 36, 13, 41, "north"),
        ("royale_grand_chandelier", "plaza/crown-east", 58, 13, 41, "north"),

        # Zone Plaques flanking the Colonnade Arches
        ("royale_sign_mechanisms", "plaza/sign-fast", 32, 1, 32, "east"),
        ("royale_sign_cards", "plaza/sign-cards", 32, 1, 50, "east"),
        ("royale_sign_classic", "plaza/sign-poker", 32, 1, 68, "east"),
        ("royale_sign_mechanisms", "plaza/sign-slots", 62, 1, 32, "west"),
        ("royale_sign_mechanisms", "plaza/sign-specials", 62, 1, 50, "west"),
        ("royale_sign_classic", "plaza/sign-roulette", 62, 1, 68, "west"),

        # Fast Games Hall Decor (West Front — Amber/Fire Accent)
        ("royale_chandelier", "fast/chandelier-w", 12, 9, 34, "north"),
        ("royale_chandelier", "fast/chandelier-e", 23, 9, 34, "north"),
        ("royale_floor_lamp", "fast/lamp-nw", 6, 1, 27, "north"),
        ("royale_floor_lamp", "fast/lamp-sw", 6, 1, 41, "north"),
        ("royale_screen", "fast/divider", 15, 1, 41, "north"),
        ("royale_elemental_lamp", "fast/elamp-ne", 29, 1, 27, "north"),
        ("royale_elemental_lamp", "fast/elamp-se", 29, 1, 41, "north"),
        ("royale_planter_divider", "fast/trellis-n", 10, 1, 26, "south"),
        ("royale_ottoman_bench", "fast/bench-e", 28, 1, 35, "west"),
        ("royale_trophy_vitrine", "fast/trophy-w", 6, 1, 34, "east"),

        # Card Games Hall Decor (West Mid — Sapphire/Tide Accent)
        ("royale_carpet", "cards/center-rug", 16, 1, 51, "north"),
        ("royale_chandelier", "cards/chandelier-w", 12, 9, 52, "north"),
        ("royale_chandelier", "cards/chandelier-e", 23, 9, 52, "north"),
        ("royale_vitrine", "cards/vitrine", 6, 1, 52, "east"),
        ("royale_floor_lamp", "cards/lamp-nw", 6, 1, 45, "north"),
        ("royale_floor_lamp", "cards/lamp-sw", 6, 1, 59, "north"),
        ("royale_lounge_armchair", "cards/armchair-n1", 15, 1, 45, "south"),
        ("royale_lounge_armchair", "cards/armchair-s1", 15, 1, 59, "north"),
        ("royale_sculpture_tide", "cards/sculpt-ne", 29, 1, 45, "west"),
        ("royale_sculpture_tide", "cards/sculpt-se", 29, 1, 59, "west"),
        ("royale_medal_display", "cards/medals-s", 23, 1, 59, "north"),
        ("royale_trophy_vitrine", "cards/trophy-n", 26, 1, 45, "south"),

        # VIP Poker Room Decor (West Back — Emerald High-Roller VIP Sanctuary)
        ("royale_carpet", "poker/center-rug", 16, 1, 69, "north"),
        ("royale_vip_booth", "poker/vip-booth", 15, 1, 76, "north"),
        ("royale_vip_table", "poker/vip-table", 15, 1, 73, "north"),
        ("royale_vitrine", "poker/trophy-case", 6, 1, 76, "north"),
        ("royale_screen", "poker/screen-w", 11, 1, 77, "north"),
        ("royale_screen", "poker/screen-e", 23, 1, 77, "north"),
        ("royale_trophy_shelf", "poker/shelf-n", 7, 1, 62, "south"),
        ("royale_medal_display", "poker/medals-n", 25, 1, 62, "south"),
        ("royale_crown_monument", "poker/crown-w", 6, 1, 65, "east"),
        ("royale_vip_standard", "poker/std-ne", 29, 1, 65, "west"),
        ("royale_vip_standard", "poker/std-se", 29, 1, 75, "west"),
        ("royale_lectern_welcome", "poker/lectern", 29, 1, 70, "west"),
        ("royale_trophy_vitrine", "poker/trophy-se", 28, 1, 77, "north"),
        ("royale_grand_clock", "poker/clock-nw", 11, 1, 62, "south"),
        ("royale_floor_lamp", "poker/lamp-nw", 6, 1, 63, "north"),
        ("royale_floor_lamp", "poker/lamp-ne", 28, 1, 63, "north"),
        ("royale_grand_chandelier", "poker/chandelier-holdem", 10, 9, 69, "north"),
        ("royale_grand_chandelier", "poker/chandelier-omaha", 22, 9, 69, "north"),

        # Slots Gallery Decor (East Front — Amethyst/Gold Arcade Elegance)
        ("royale_carpet", "slots/aisle-rug-n", 75, 1, 27, "north"),
        ("royale_carpet", "slots/aisle-rug-s", 75, 1, 39, "north"),
        ("royale_vitrine", "slots/jackpot-case", 88, 1, 33, "west"),
        ("royale_floor_lamp", "slots/lamp-ne", 89, 1, 27, "north"),
        ("royale_floor_lamp", "slots/lamp-se", 89, 1, 41, "north"),
        ("royale_elemental_lamp", "slots/elamp-nw", 66, 1, 27, "north"),
        ("royale_elemental_lamp", "slots/elamp-sw", 66, 1, 41, "north"),
        ("royale_trophy_vitrine", "slots/trophy-n", 73, 1, 27, "south"),
        ("royale_trophy_vitrine", "slots/trophy-s", 73, 1, 41, "north"),
        ("royale_ottoman_bench", "slots/bench-s", 81, 1, 41, "north"),
        ("royale_sculpture_astral", "slots/sculpt-n", 83, 1, 27, "south"),
        ("royale_chandelier", "slots/chandelier-w", 72, 9, 33, "north"),
        ("royale_chandelier", "slots/chandelier-e", 82, 9, 33, "north"),

        # Special / Arcade Games Decor (East Mid — Cyan, preserving full 360° Crash clearance!)
        ("royale_settee", "specials/spectator-sofa", 68, 1, 58, "north"),
        ("royale_floor_lamp", "specials/lamp-ne", 89, 1, 45, "north"),
        ("royale_floor_lamp", "specials/lamp-se", 89, 1, 59, "north"),
        ("royale_planter_divider", "specials/trellis-n", 81, 1, 44, "south"),
        ("royale_sculpture_astral", "specials/sculpt-nw", 66, 1, 45, "east"),
        ("royale_sculpture_tide", "specials/sculpt-sw", 66, 1, 59, "east"),
        ("royale_trophy_vitrine", "specials/trophy-s", 83, 1, 59, "north"),
        ("royale_lounge_armchair", "specials/chair-s1", 72, 1, 59, "north"),
        ("royale_chandelier", "specials/chandelier-w", 72, 9, 52, "north"),
        ("royale_chandelier", "specials/chandelier-e", 82, 9, 52, "north"),

        # VIP Roulette Hall Decor (East Back — Crimson Grand Salon)
        ("royale_carpet", "roulette/center-rug", 76, 1, 69, "north"),
        ("royale_vip_booth", "roulette/vip-booth", 75, 1, 76, "north"),
        ("royale_vip_table", "roulette/vip-table", 75, 1, 73, "north"),
        ("royale_vitrine", "roulette/trophy-case", 86, 1, 76, "north"),
        ("royale_screen", "roulette/screen-w", 70, 1, 77, "north"),
        ("royale_screen", "roulette/screen-e", 82, 1, 77, "north"),
        ("royale_trophy_shelf", "roulette/shelf-n", 85, 1, 62, "south"),
        ("royale_medal_display", "roulette/medals-n", 68, 1, 62, "south"),
        ("royale_crown_monument", "roulette/crown-e", 88, 1, 65, "west"),
        ("royale_vip_standard", "roulette/std-nw", 66, 1, 65, "east"),
        ("royale_vip_standard", "roulette/std-sw", 66, 1, 75, "east"),
        ("royale_lectern_welcome", "roulette/lectern", 66, 1, 70, "east"),
        ("royale_trophy_vitrine", "roulette/trophy-sw", 67, 1, 77, "north"),
        ("royale_grand_clock", "roulette/clock-ne", 83, 1, 62, "south"),
        ("royale_floor_lamp", "roulette/lamp-nw", 66, 1, 63, "north"),
        ("royale_floor_lamp", "roulette/lamp-ne", 89, 1, 63, "north"),
        ("royale_grand_chandelier", "roulette/chandelier-eu", 71, 9, 70, "north"),
        ("royale_grand_chandelier", "roulette/chandelier-us", 83, 9, 70, "north"),

        # Grand Bar & Lounge Decor (Center Back — Luxury Cocktail Social Hub)
        ("royale_vitrine", "bar/display-w", 42, 1, 76, "north"),
        ("royale_vitrine", "bar/display-e", 52, 1, 76, "north"),
        ("royale_settee", "bar/lounge-w", 34, 1, 72, "east"),
        ("royale_settee", "bar/lounge-e", 60, 1, 72, "west"),
        ("royale_loveseat", "bar/loveseat-nw", 34, 1, 65, "east"),
        ("royale_loveseat", "bar/loveseat-ne", 60, 1, 65, "west"),
        ("royale_bar_high_table", "bar/high-w1", 37, 1, 68, "north"),
        ("royale_bar_high_table", "bar/high-e1", 59, 1, 68, "north"),
        ("royale_bar_high_table", "bar/high-w2", 37, 1, 74, "north"),
        ("royale_bar_high_table", "bar/high-e2", 59, 1, 74, "north"),
        ("royale_planter_divider", "bar/trellis-w", 34, 1, 77, "north"),
        ("royale_planter_divider", "bar/trellis-e", 59, 1, 77, "north"),
        ("royale_grand_chandelier", "bar/chandelier-main", 47, 13, 65, "north"),
        ("royale_floor_lamp", "bar/lamp-w", 34, 1, 60, "north"),
        ("royale_floor_lamp", "bar/lamp-e", 61, 1, 60, "north"),

        # Back-of-House Admin Office, Staff Room & Private VIP Vault
        ("royale_reception", "office/executive-desk", 66, 1, 86, "north"),
        ("royale_carpet", "office/rug", 62, 1, 85, "north"),
        ("royale_vitrine", "office/cabinet", 73, 1, 88, "west"),
        ("royale_trophy_shelf", "office/shelf-1", 59, 1, 89, "north"),
        ("royale_trophy_shelf", "office/shelf-2", 61, 1, 89, "north"),
        ("royale_grand_clock", "office/clock", 76, 1, 84, "west"),
        ("royale_medal_display", "office/medals", 69, 1, 89, "north"),
        ("royale_settee", "staff/break-sofa", 47, 1, 88, "north"),
        ("royale_vip_booth", "vault/vip-booth", 83, 1, 87, "north"),
        ("royale_crown_monument", "vault/crown", 84, 1, 82, "south"),
        ("royale_trophy_vitrine", "vault/trophy-w", 80, 1, 89, "north"),
        ("royale_trophy_vitrine", "vault/trophy-e", 89, 1, 89, "north"),
    ]
    for key, label, x, y, z, facing in furniture:
        b.place(key, label, x, y, z, facing)

    # Waiting Lounge Luxury Coffee Tables, Side Bistro Vignettes & Indoor Blossom Trees
    place_coffee_table(b, 12, 16, "north", "wait-west/coffee")


    for tx, tz in ((6, 11), (28, 11), (68, 22), (89, 22),
                   (33, 23), (62, 23), (33, 58), (62, 58),
                   (33, 77), (62, 77), (6, 23), (89, 23)):
        place_potted_tree(b, tx, tz, tall=True)

    # Architectural Upper-Wall Sconces & Tapestry Banners (y=5..6 — completely above player headroom, zero obstruction!)
    # Rear acoustic wall z=78 (facing north into Poker VIP, Grand Bar, Roulette VIP)
    for wx in (8, 14, 21, 27, 35, 42, 48, 54, 61, 69, 75, 82, 88):
        key = "royale_wall_banner" if wx in (14, 21, 42, 54, 75, 82) else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"wall-rear/{key}-{wx}", wx, 5, 78, "north")
    # Front interior wall z=10 (facing south into Waiting Lounges & Lobby — strictly between windows!)
    for wx in (8, 17, 27, 38, 58, 69, 79, 88):
        key = "royale_wall_banner" if wx in (17, 38, 58, 79) else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"wall-front/{key}-{wx}", wx, 5, 10, "south")
    # West & East outer interior walls (x=5 facing east, x=90 facing west — between arched window piers)
    for wz in (11, 23, 28, 40, 46, 58, 64, 76):
        key = "royale_wall_banner" if wz in (28, 46, 64) else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"wall-west/{key}-{wz}", 5, 5, wz, "east")
        try_place_wall_decor(b, key, f"wall-east/{key}-{wz}", 90, 5, wz, "west")
    # Service corridor warm sconces (z=82 facing north)
    for wx in (24, 36, 48, 60, 72):
        try_place_wall_decor(b, "royale_wall_sconce", f"service/sconce-{wx}", wx, 4, 82, "north")
    # Private VIP Vault tapestries & sconces (strictly on solid masonry piers, never glass!)
    try_place_wall_decor(b, "royale_wall_banner", "vault/banner-w", 79, 5, 85, "east")
    try_place_wall_decor(b, "royale_wall_sconce", "vault/sconce-sw", 80, 5, 90, "north")
    try_place_wall_decor(b, "royale_wall_sconce", "vault/sconce-se", 88, 5, 90, "north")
    try_place_wall_decor(b, "royale_wall_sconce", "vault/sconce-nw", 80, 5, 80, "south")
    try_place_wall_decor(b, "royale_wall_sconce", "vault/sconce-ne", 88, 5, 80, "south")

    # Restrooms detailing (Baños Hombres z=80..84 & Mujeres z=86..90, x=5..17)
    for rz in (80, 90):
        for sx in (6, 8, 10):
            b.set(sx, 1, rz, CAULDRON)
            b.set(sx, 2, rz, GLASS_SKY)
        b.set(12, 1, rz, SLATE)
        b.set(12, 2, rz, LANTERN_FLOOR)
    # Privacy stalls along west restroom wall
    for sz in (82, 88):
        b.set(6, 1, sz, stairs("smooth_quartz_stairs", "east", "bottom"))
        b.set(8, 1, sz, WALNUT)
        b.set(8, 2, sz, WALNUT)

    # Storage shelves & central supply worktable (x=19..38, z=84..90)
    for sx in (20, 22, 24, 33, 35, 37):
        for sy in (1, 2, 3):
            b.set(sx, sy, 89, BOOKSHELF if sy == 2 else SPRUCE)
    for sx in (25, 26, 27, 30, 31, 32):
        b.set(sx, 1, 87, WALNUT)
    b.set(26, 2, 87, LANTERN_FLOOR)
    b.set(31, 2, 87, LANTERN_FLOOR)
    # Staff break tables & locker wall (x=40..56, z=84..90)
    place_bistro_table(b, 43, 86, ("north", "south", "west", "east"), "staff/bistro-w")
    place_bistro_table(b, 53, 86, ("north", "south", "west", "east"), "staff/bistro-e")
    for sx in (41, 42, 54, 55):
        b.set(sx, 1, 89, SLATE)
        b.set(sx, 2, 89, SLATE)
    # Admin office executive chair & visitor seating (vanilla bookshelves upgraded to royale_trophy_shelf above!)
    b.set(67, 1, 88, decor("high_back_chair", "north"))
    b.set(66, 1, 85, decor("velvet_chair", "south"))
    b.set(69, 1, 85, decor("velvet_chair", "south"))
    b.set(60, 1, 85, decor("art_deco_lamp", "north"))

    # Cobblemon's display cases render the installed species models as collectible figures.
    b.pokemon_exhibit("eevee", 10, 14, "east")
    b.pokemon_exhibit("vulpix", 10, 19, "east")
    b.pokemon_exhibit("squirtle", 72, 12, "south")
    b.pokemon_exhibit("growlithe", 84, 12, "south")

    # Chandelier chains up to solid ceiling
    b.attach_chandeliers()

    # Key Circulation Passages & Waypoints for strict BFS reachability verification
    b.path(46, 1, 50, 29, 1)      # Front arrival and the open reception axis
    b.path(64, 16, 89, 19, 1)     # Four-block entrance and market gallery
    b.path(75, 27, 80, 40, 1)     # Six-block aisle between the facing machine banks
    b.path(34, 21, 38, 25, 1)     # West lobby -> plaza passage
    b.path(57, 21, 61, 25, 1)     # East lobby -> plaza passage
    b.path(46, 56, 50, 60, 1)     # Plaza -> Bar & Lounge axis
    b.waypoints.update({
        "reception": (48, 1, 15),
        "west_lounge": (18, 1, 17),
        "banking": (23, 1, 16),
        "pokemon_market": (77, 1, 17),
        "plaza_north": (48, 1, 33),
        "plaza_south": (48, 1, 49),
        "fast_games": (17, 1, 34),
        "card_games": (17, 1, 52),
        "poker_vip": (17, 1, 65),
        "slots_gallery": (76, 1, 28),
        "specials": (74, 1, 51),
        "roulette_vip": (76, 1, 66),
        "bar_lounge": (48, 1, 65),
        "service_corridor": (48, 1, 81),
        "restrooms_m": (12, 1, 82),
        "restrooms_f": (12, 1, 87),
        "storage": (28, 1, 86),
        "staff_room": (48, 1, 85),
        "admin_office": (67, 1, 85),
        "vip_vault": (86, 1, 83),
    })
    return b


# ==============================================================================
# 2. SALON ROYALE (48 x 23 x 56) — Faithful to Image 1 (48x56 Isometric)
# ==============================================================================

def build_salon_royale(Building, manifests):
    b = Building("salon_royale", (48, 23, 56), manifests)
    b.entry = (24, 1, 0)

    # --- 1. Base Foundation Floor (y=0) covering [1..46] x [0..54] (zero overhang!) ---
    for x, z in product(range(1, 47), range(0, 55)):
        edge = min(x - 1, 46 - x, z, 54 - z)
        mat = SLATE if edge == 0 else (GOLD if edge == 1 and (x + z) % 4 == 0 else QUARTZ if edge <= 2 else CALCITE)
        b.set(x, 0, z, mat)

    # --- 2. Zone-Differentiated Luxury Floor Inlays (y=0) ---
    paint_zone_floor(b, 3, 8, 19, 16, CALCITE, border=GOLD, trim=SLATE)          # Reception
    paint_zone_floor(b, 29, 8, 44, 16, VELVET, border=GOLD, trim=SLATE)          # Waiting lounge
    paint_zone_floor(b, 3, 17, 15, 42, SAPPHIRE, border=GOLD, trim=SLATE, light_step=7)  # West Cards
    paint_zone_floor(b, 32, 17, 44, 29, PURPLE_T, border=GOLD, trim=SLATE)       # East Slots Bank
    paint_zone_floor(b, 32, 30, 44, 42, CYAN_T, border=TEAL, trim=SLATE)         # East Quick/Specials
    paint_zone_floor(b, 16, 17, 31, 37, QUARTZ, border=GOLD, trim=SLATE)         # Central Plaza
    paint_circular_plaza(b, 24, 26, 6)
    # Continuous crimson arrival runway flowing seamlessly from Entrance into Central Plaza!
    for x in range(21, 28):
        for z in range(0, 20):
            b.set(x, 0, z, GOLD if x in (21, 27) else VELVET)
    paint_zone_floor(b, 16, 38, 31, 52, SPRUCE, border=GOLD, trim=WALNUT)        # Curved Bar & Lounge
    paint_zone_floor(b, 3, 44, 6, 52, LIGHT_GRAY_T, border=QUARTZ, trim=SLATE)
    paint_zone_floor(b, 8, 43, 15, 52, EMERALD, border="waxed_cut_copper", trim=WALNUT)
    paint_zone_floor(b, 9, 44, 15, 48, QUARTZ, border="waxed_cut_copper", trim=SLATE)
    paint_zone_floor(b, 33, 43, 44, 52, VELVET, border=GOLD, trim=SLATE)         # VIP Roulette Salon

    # --- 3. Neoclassical Exterior Perimeter Walls (y=1..12) ---
    build_exterior_wall_x(b, 7, 2, 45, 12, (9, 38), win_half=2, win_low=3, win_high=8, outward_dz=-1)
    build_exterior_wall_x(b, 53, 2, 45, 12, (9, 24, 38), win_half=2, win_low=4, win_high=8, outward_dz=1)
    build_exterior_wall_z(b, 2, 7, 53, 12, (12, 23, 35, 47), win_half=2, win_low=3, win_high=8, outward_dx=-1)
    build_exterior_wall_z(b, 45, 7, 53, 12, (12, 23, 35, 47), win_half=2, win_low=3, win_high=8, outward_dx=1)

    for cx, cz in ((2, 7), (45, 7), (2, 53), (45, 53)):
        for y in range(1, 13):
            b.set(cx, y, cz, SLATE if y <= 2 else (GOLD if y == 11 else QUARTZ_PILLAR))

    # --- 4. Monumental Entry Portico & Poké Ball Arch Pediment (z=0..7) ---
    for x in range(21, 28):
        for y in range(1, 7):
            if y == 6 and x in (21, 27):
                b.set(x, y, 7, QUARTZ)
            else:
                b.set(x, y, 7, None)
    for px in (18, 20, 28, 30):
        for y in range(1, 10):
            b.set(px, y, 4, SLATE if y == 1 else (GOLD if y in (2, 9) else QUARTZ_PILLAR))
        b.set(px, 1, 3, SLATE)
        b.set(px, 2, 3, WARM_LIGHT)
    b.fill(17, 10, 4, 31, 10, 7, QUARTZ)
    b.fill(17, 11, 3, 31, 11, 3, GOLD)
    b.fill(18, 11, 5, 30, 18, 7, QUARTZ)
    for step, y in enumerate((19, 20)):
        b.fill(20 + step * 2, y, 5, 28 - step * 2, y, 7, QUARTZ if step == 0 else GOLD)
    build_facade_pokeball_medallion(b, 24, 4, 15, 3)
    # Hanging crimson-gold facade banners
    for bx in (15, 33):
        for y in range(4, 10):
            b.set(bx, y, 6, GOLD if y in (4, 9) else (BLACK_CONC if y == 7 else (RED_CONC if y > 7 else QUARTZ)))
    # Front landscaped hedges & lanterns
    for x0, x1 in ((4, 13), (35, 44)):
        for x in range(x0, x1 + 1):
            b.set(x, 0, 2, MOSS)
            b.set(x, 1, 2, LEAVES_FLOWER if x % 2 == 0 else LEAVES_AZALEA)
        b.set((x0 + x1) // 2, 1, 3, SLATE)
        b.set((x0 + x1) // 2, 2, 3, LANTERN_FLOOR)
    b.fill(21, 1, 0, 27, 5, 6, None)

    # Three Emergency Exits (matching Image 1: Exit 1 West-Front, Exit 2 East-Back, Exit 3 East-Front!)
    build_emergency_exit_x(b, 2, 12, "east")
    build_emergency_exit_x(b, 45, 12, "west")
    build_emergency_exit_x(b, 45, 47, "west")

    # --- 5. Interior Partitions (Service Alcove + VIP Roulette Arch) ---
    # The rear annex has two public entrances and a shielded service room.
    build_arched_partition_x(b, 43, 3, 14, 10, [(10, 13)])
    build_arched_partition_z(b, 15, 43, 52, 10, [(45, 48)])
    b.fill(7, 1, 43, 7, 10, 52, QUARTZ)
    b.fill(7, 1, 47, 7, 2, 47, None)
    single_door(b, 7, 47, "west")
    b.set(7, 3, 47, GLASS_GOLD)
    # VIP Roulette Salon Arched Entrance (x=32, z=43..52 & z=43, x=32..44)
    build_arched_partition_z(b, 32, 43, 52, 11, [(45, 50)])
    build_arched_partition_x(b, 43, 33, 44, 11, [(36, 41)])

    # --- 6. Bright Coffered Ceiling, Stepped Mansard Roof & Central Skylight Lantern ---
    for x in range(3, 45):
        for z in range(8, 53):
            is_beam = (x in (15, 32) or z in (17, 36, 43))
            b.set(x, 11, z, QUARTZ if is_beam else (WARM_LIGHT if (x % 7 == 0 and z % 7 == 0) else CALCITE))
    # Stepped exterior mansard roof (y=12..17)
    for step, y in enumerate((12, 13, 14, 15)):
        rx0, rx1 = 2 + step, 45 - step
        rz0, rz1 = 7 + step, 53 - step
        for x in range(rx0, rx1 + 1):
            for z in range(rz0, rz1 + 1):
                on_edge = x in (rx0, rx1) or z in (rz0, rz1)
                if step == 3:
                    b.set(x, y, z, TEAL if on_edge else TILES)
                elif on_edge:
                    b.set(x, y, z, GOLD if (step == 0 and (x + z) % 5 == 0) else (TILES if step % 2 == 1 else SLATE))
    # Soaring Central Skylight Dome crowning Salon Royale's roofline above the Poké Ball Plaza (y=11..22)
    build_domed_skylight(b, 24, 26, 8, 8, 11, 22)

    # --- 7. Central Poké Ball Fountain, Reception & Horseshoe Bar ---
    build_pokeball_fountain(b, 24, 26, large=False)

    # The entry wing doubles as a compact service desk with a continuous public route.
    b.place("royale_reception", "lobby/reception", 7, 1, 12, "north")
    b.merchant("cashier", 11, 12, "north", "reception")
    b.merchant("banker", 14, 12, "north", "reception")
    b.merchant("chip_dealer", 17, 12, "north", "reception")
    for x in (12, 15, 18):
        b.set(x, 1, 12, decor("casino_counter", "north"))
    b.set(6, 1, 12, decor("casino_counter", "west"))
    b.set(6, 2, 12, decor("art_deco_lamp", "north"))

    # Curved Horseshoe Bar & Lounge (Rear-Center, x=18..30, z=45..50)
    build_horseshoe_bar(b, 24, 45, 5, 5, large=False)
    # 2 Cozy Lounge Bistro Tables overlooking the Bar & Plaza
    place_bistro_table(b, 19, 40, ("west", "east"), "salon-bar/bistro-w")
    place_bistro_table(b, 29, 40, ("west", "east"), "salon-bar/bistro-e")

    # --- 8. ALL 8 EXISTING SALON ROYALE GAMES (Organized Symmetrically) ---
    games = [
        # West Card & Classic Salon (z=17..42)
        ("blackjack", "cards/blackjack", 6, 1, 20, "north"),
        ("andar_bahar", "cards/andar-bahar", 6, 1, 27, "north"),
        ("red_dog", "cards/red-dog", 6, 1, 34, "north"),
        ("hilo", "cards/hilo", 5, 1, 39, "north"),

        # East Slots Gallery (8 gleaming machines in 2 facing arcade rows — matching Image 1!)
        ("slots", "slots/west-1", 34, 1, 18, "east"),
        ("slots", "slots/west-2", 34, 1, 21, "east"),
        ("slots", "slots/west-3", 34, 1, 24, "east"),
        ("slots", "slots/west-4", 34, 1, 27, "east"),
        ("slots", "slots/east-1", 41, 1, 18, "west"),
        ("slots", "slots/east-2", 41, 1, 21, "west"),
        ("slots", "slots/east-3", 41, 1, 24, "west"),
        ("slots", "slots/east-4", 41, 1, 27, "west"),

        # East Quick & Special Bay
        ("coin_flip", "specials/coin-flip", 36, 1, 31, "north"),
        ("mines", "specials/mines", 36, 1, 37, "north"),

        # Rear-Right VIP Roulette Salon (Salón VIP in Image 1!)
        ("european_roulette", "vip/european-roulette", 34, 1, 47, "north"),
    ]
    for key, label, x, y, z, facing in games:
        b.place(key, label, x, y, z, facing, with_seats=True)
    # Lamp between paired Slot Machines
    b.set(42, 1, 23, SLATE)
    b.set(42, 2, 23, decor("art_deco_lamp", "west"))

    # --- 9. ALL 14 GRAND FURNITURE FAMILIES + BOUTIQUE INTERIOR EXPANSION (SALON ROYALE) ---
    furniture = [
        # Lobby, Reception & Boutique Waiting Lounge
        ("royale_sign_royale", "lobby/sign", 16, 1, 15, "north"),
        ("royale_automaton_grand", "lobby/concierge", 10, 1, 14, "north"),
        ("royale_carpet", "lobby/runner", 23, 1, 13, "north"),
        ("royale_zone_directory", "lobby/directory", 5, 1, 15, "north"),
        ("royale_lectern_welcome", "lobby/lectern", 15, 1, 14, "north"),
        ("royale_grand_clock", "lobby/clock", 6, 1, 8, "south"),
        ("royale_velvet_stanchion", "lobby/stanchion-w", 20, 1, 10, "east"),
        ("royale_velvet_stanchion", "lobby/stanchion-e", 28, 1, 10, "west"),
        ("royale_settee", "wait/sofa-n", 35, 1, 9, "south"),
        ("royale_settee", "wait/sofa-s", 35, 1, 14, "north"),
        ("royale_lounge_armchair", "wait/armchair-e", 40, 1, 12, "west"),
        ("royale_lounge_armchair", "wait/armchair-w", 32, 1, 12, "east"),
        ("royale_vitrine", "wait/vitrine", 30, 1, 8, "south"),
        ("royale_medal_display", "wait/medals", 39, 1, 15, "north"),
        ("royale_trophy_vitrine", "wait/trophy", 43, 1, 11, "west"),
        ("royale_floor_lamp", "wait/lamp-e", 42, 1, 9, "north"),
        ("royale_grand_chandelier", "lobby/chandelier", 23, 8, 13, "north"),

        # Central Plaza — 4 Framing Columns + 4 Elemental Sculptures + Zone Signs (Fountain 100% intact!)
        ("royale_column", "plaza/col-nw", 17, 1, 19, "north"),
        ("royale_column", "plaza/col-ne", 29, 1, 19, "north"),
        ("royale_column", "plaza/col-sw", 17, 1, 31, "north"),
        ("royale_column", "plaza/col-se", 29, 1, 31, "north"),
        ("royale_sculpture_flame", "plaza/sculpt-nw", 20, 1, 18, "south"),
        ("royale_sculpture_tide", "plaza/sculpt-ne", 28, 1, 18, "south"),
        ("royale_sculpture_nature", "plaza/sculpt-sw", 20, 1, 35, "north"),
        ("royale_sculpture_astral", "plaza/sculpt-se", 28, 1, 35, "north"),
        ("royale_ottoman_bench", "plaza/bench-s", 23, 1, 36, "north"),
        ("royale_sign_cards", "west/sign-cards", 17, 1, 18, "north"),
        ("royale_sign_mechanisms", "east/sign-arcade", 29, 1, 18, "north"),
        ("royale_sign_classic", "vip/sign-roulette", 33, 1, 44, "north"),

        # West & East Wing Boutique Lighting, Dividers & Accents
        ("royale_screen", "west/divider", 3, 1, 24, "north"),
        ("royale_screen", "east/divider", 40, 1, 29, "north"),
        ("royale_planter_divider", "west/trellis-n", 10, 1, 17, "south"),
        ("royale_trophy_shelf", "west/shelf-w", 3, 1, 30, "east"),
        ("royale_lounge_armchair", "west/chair-1", 13, 1, 24, "west"),
        ("royale_lounge_armchair", "west/chair-2", 13, 1, 37, "west"),
        ("royale_elemental_lamp", "east/elamp-n", 33, 1, 17, "north"),
        ("royale_elemental_lamp", "east/elamp-s", 33, 1, 41, "north"),
        ("royale_ottoman_bench", "east/bench-mid", 33, 1, 35, "east"),
        ("royale_trophy_vitrine", "east/trophy-se", 43, 1, 34, "west"),
        ("royale_floor_lamp", "west/lamp-1", 4, 1, 18, "north"),
        ("royale_floor_lamp", "west/lamp-2", 4, 1, 41, "north"),
        ("royale_floor_lamp", "east/lamp-2", 43, 1, 41, "north"),
        ("royale_chandelier", "west/chandelier-n", 9, 8, 23, "north"),
        ("royale_chandelier", "west/chandelier-s", 9, 8, 36, "north"),
        ("royale_chandelier", "east/chandelier-n", 37, 8, 22, "north"),
        ("royale_chandelier", "east/chandelier-s", 37, 8, 36, "north"),

        # Bar & Boutique VIP Roulette Salon Decor
        ("royale_vitrine", "bar/display", 23, 1, 51, "north"),
        ("royale_bar_high_table", "bar/high-w", 17, 1, 44, "north"),
        ("royale_bar_high_table", "bar/high-e", 30, 1, 44, "north"),
        ("royale_grand_chandelier", "bar/chandelier", 23, 8, 41, "north"),
        ("royale_carpet", "vip/rug", 37, 1, 42, "north"),
        ("royale_settee", "vip/sofa", 37, 1, 51, "north"),
        ("royale_vip_standard", "vip/std-nw", 33, 1, 46, "east"),
        ("royale_vip_standard", "vip/std-sw", 33, 1, 51, "east"),
        ("royale_medal_display", "vip/medals-e", 42, 1, 44, "south"),
        ("royale_grand_chandelier", "vip/chandelier", 37, 8, 47, "north"),
        ("royale_floor_lamp", "vip/lamp", 43, 1, 51, "north"),
    ]
    for key, label, x, y, z, facing in furniture:
        b.place(key, label, x, y, z, facing)

    # Waiting Lounge Luxury Coffee Table & Indoor Blossom Trees
    place_coffee_table(b, 35, 12, "north", "wait/coffee")
    for tx, tz in ((4, 9), (16, 9), (29, 9), (43, 15), (17, 41), (31, 41)):
        place_potted_tree(b, tx, tz, tall=True)

    # Boutique Upper-Wall Sconces & Tapestry Banners (y=4..5 — zero floor obstruction!)
    for wx in (6, 14, 33, 41):
        key = "royale_wall_banner" if wx in (14, 33) else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"salon-front/{key}-{wx}", wx, 4, 8, "south")
    for wx in (18, 24, 30, 36, 42):
        key = "royale_wall_banner" if wx in (24, 36) else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"salon-rear/{key}-{wx}", wx, 4, 52, "north")
    for wz in (16, 28, 40):
        key = "royale_wall_banner" if wz == 28 else "royale_wall_sconce"
        try_place_wall_decor(b, key, f"salon-west/{key}-{wz}", 3, 4, wz, "east")
        try_place_wall_decor(b, key, f"salon-east/{key}-{wz}", 44, 4, wz, "west")
    # Partition wall sconces facing bar & cards
    try_place_wall_decor(b, "royale_wall_sconce", "salon-part/sconce-w1", 7, 4, 42, "north")
    try_place_wall_decor(b, "royale_wall_sconce", "salon-part/sconce-w2", 11, 4, 42, "north")
    try_place_wall_decor(b, "royale_wall_sconce", "salon-part/sconce-bar", 16, 4, 48, "east")

    # Specialty stalls face the same cross-aisle, with a small specimen display at its head.
    for role, x, z, facing in (
        ("prize_dealer", 9, 50, "north"),
        ("tm_instructor", 12, 50, "north"),
        ("battle_gear", 14, 50, "north"),
        ("mr_lucky", 8, 45, "east"),
    ):
        b.merchant(role, x, z, facing, "market")
    b.place("royale_trophy_shelf", "market/specimen-wall", 9, 1, 52, "north")
    b.place("royale_medal_display", "market/rewards-wall", 12, 1, 52, "north")
    b.place("royale_trophy_vitrine", "market/vitrine", 14, 1, 52, "north")
    b.pokemon_exhibit("bulbasaur", 8, 44, "east")
    b.place("royale_grand_chandelier", "market/chandelier", 10, 8, 47, "north")
    b.place("royale_wall_sconce", "market/sconce", 8, 4, 51, "east")
    b.place("royale_wall_sconce", "market/service-sconce", 6, 4, 50, "west")
    b.place("royale_trophy_shelf", "service/linen", 4, 1, 44, "south")
    b.set(4, 1, 52, CAULDRON)
    b.set(4, 2, 52, GLASS_SKY)
    b.set(4, 1, 50, stairs("smooth_quartz_stairs", "east", "bottom"))

    b.attach_chandeliers()

    b.path(22, 1, 26, 16, 1)
    b.path(14, 21, 16, 33, 1)
    b.path(10, 41, 13, 48, 1)
    b.path(12, 45, 16, 48, 1)
    b.path(37, 18, 39, 28, 1)
    b.path(31, 21, 33, 33, 1)
    b.waypoints.update({
        "reception": (12, 1, 10),
        "wait_lounge": (33, 1, 13),
        "plaza_north": (24, 1, 21),
        "plaza_south": (24, 1, 31),
        "cards_west": (13, 1, 28),
        "slots_east": (38, 1, 22),
        "specials_east": (34, 1, 34),
        "bar_lounge": (24, 1, 42),
        "vip_roulette": (37, 1, 45),
        "pokemon_market": (11, 1, 48),
        "service_restroom": (5, 1, 47),
    })
    return b


# ==============================================================================
# 3. DEEP ARCHITECTURAL, COLLISION, OVERHANG & PHASE-4 SEAT AUDIT + BLUEPRINTS
# ==============================================================================

PHASE4_OUTER_SEAT_REQUIREMENTS = {
    "boule": 2,
    "chuck_a_luck": 3,
    "fan_tan": 1,
    "crash": 5,
}
ALL_17_GAMES = {
    "slots", "blackjack", "european_roulette", "american_roulette", "poker",
    "omaha", "stud", "red_dog", "hilo", "coin_flip", "chuck_a_luck",
    "fan_tan", "andar_bahar", "boule", "crash", "mines", "limbo",
}
SALON_8_GAMES = {
    "slots", "blackjack", "european_roulette", "coin_flip",
    "hilo", "mines", "red_dog", "andar_bahar",
}
MERCHANT_ROLES = {
    "cashier", "banker", "chip_dealer", "prize_dealer", "tm_instructor",
    "battle_gear", "snackmaster", "mr_lucky",
}
SINGLE_BLOCK_SEATS = {"velvet_chair", "dealer_stool", "high_back_chair"}
ALL_14_FURNITURE = {
    "royale_automaton_grand", "royale_carpet", "royale_chandelier", "royale_column",
    "royale_floor_lamp", "royale_reception", "royale_screen", "royale_settee",
    "royale_sign_cards", "royale_sign_classic", "royale_sign_mechanisms", "royale_sign_royale",
    "royale_table_perch", "royale_vitrine",
}


def passable_v43(b, p):
    v = b.blocks.get(p, "")
    return p not in b.merchant_volume and (
        not v or v.startswith(f"{NS}:royale_carpet[") or "dark_oak_door[" in v
    )


def walkable_v43(b, p):
    x, y, z = p
    return (0 <= x < b.size[0] and 1 <= y < b.size[1] - 2 and 0 <= z < b.size[2]
            and not passable_v43(b, (x, y - 1, z))
            and all(passable_v43(b, (x, y + dy, z)) for dy in range(2)))


def audit_redesign(b):
    """Comprehensive verification: zero overhang, all games/furniture, BFS routes, Phase-4 perimeter seats."""
    # 1. Zero roof overhang beyond y=0 floor footprint (critical for FloorFootprint & natural worldgen!)
    floor_cols = {(x, z) for (x, y, z) in b.blocks if y == 0}
    overhangs = [(x, y, z) for (x, y, z) in b.blocks if y > 0 and (x, z) not in floor_cols]
    assert not overhangs, f"{b.name}: {len(overhangs)} overhang blocks outside y=0 floor, e.g. {overhangs[:5]}"

    # 2. Verify all required games & all 14 furniture families are present
    ids = Counter(p["id"] for p in b.placements)
    required_games = ALL_17_GAMES if b.name == "grand_royale_palace" else SALON_8_GAMES
    missing_games = required_games - set(ids)
    assert not missing_games, f"{b.name}: missing games {missing_games}"
    missing_furn = ALL_14_FURNITURE - set(ids)
    assert not missing_furn, f"{b.name}: missing furniture families {missing_furn}"

    assert sum(ids[game] for game in required_games) >= (
        28 if b.name == "grand_royale_palace" else 15
    ), (b.name, "station count")
    audit_merchant_volume(b)

    # Full BFS walkability from the main entrance, with doors opened by the player.
    assert walkable_v43(b, b.entry), f"{b.name}: entry {b.entry} not walkable"
    visited = {b.entry}
    q = deque([b.entry])
    while q:
        x, y, z = q.popleft()
        for dx, dz in DIRECTIONS.values():
            nxt = (x + dx, y, z + dz)
            if nxt not in visited and walkable_v43(b, nxt):
                visited.add(nxt)
                q.append(nxt)

    for label, pt in b.waypoints.items():
        assert pt in visited, f"{b.name}: waypoint {label} at {pt} unreachable (block={b.blocks.get(pt)})"
    for x0, z0, x1, z1, y in b.passages:
        for x, z in product(range(x0, x1 + 1), range(z0, z1 + 1)):
            assert (x, y, z) in visited, f"{b.name}: passage {(x, y, z)} obstructed by {b.blocks.get((x, y, z))}"

    for station in b.merchants:
        assert station["approach"] in visited, (b.name, station["role"], "approach unreachable")
    for exhibit in b.exhibits:
        x, y, z = exhibit["position"]
        dx, dz = DIRECTIONS[exhibit["facing"]]
        assert (x + dx, y - 1, z + dz) in visited, (b.name, exhibit, "unreachable exhibit")
    audit_model_access(b, visited)

    # Verify every custom perch and its approach, plus special-game perimeter clearance.
    p4_report = {}
    for p in b.placements:
        for seat in p["seats"]:
            sx, sy, sz = seat["position"]
            assert (sx, sy - 1, sz) in b.blocks and b.owners.get((sx, sy, sz)) == seat["perch"], (b.name, p["label"], seat)
            assert all(passable_v43(b, (sx, sy + dy, sz)) for dy in (1, 2)), (b.name, p["label"], seat, "headroom blocked")
            assert seat["approach"] in visited, (b.name, p["label"], seat, "approach unreachable")
        if p["id"] in PHASE4_OUTER_SEAT_REQUIREMENTS:
            (x0, y0, z0), (x1, _, z1) = p["bounding_box"]
            ring = []
            for x in range(x0 - 1, x1 + 2):
                ring.append((x, y0, z0 - 1))
                ring.append((x, y0, z1 + 1))
            for z in range(z0, z1 + 1):
                ring.append((x0 - 1, y0, z))
                ring.append((x1 + 1, y0, z))
            free = [pos for pos in ring if pos in visited and pos not in b.owners]
            needed = PHASE4_OUTER_SEAT_REQUIREMENTS[p["id"]]
            assert len(free) >= needed + 4, f"{b.name}: {p['label']} only {len(free)}/{len(ring)} free perimeter seats (need {needed})"
            p4_report[p["label"]] = (len(free), len(ring), needed)

    return visited, p4_report


def audit_merchant_volume(b):
    assert {m["role"] for m in b.merchants} == MERCHANT_ROLES and len(b.merchants) == len(MERCHANT_ROLES), b.name
    b.merchant_volume.clear()
    for station in b.merchants:
        x, y, z = station["position"]
        dx, dz = DIRECTIONS[station["facing"]]
        approach = (x + dx, y, z + dz)
        floor = b.blocks.get((x, y - 1, z))
        assert floor and "[" not in floor, (b.name, station, "unsupported merchant")
        for py in range(y, y + 3):
            pos = (x, py, z)
            assert all(0 <= a < limit for a, limit in zip(pos, b.size)), (b.name, station, "out of bounds")
            assert pos not in b.blocks and pos not in b.merchant_volume, (b.name, station, "station overlap")
            b.merchant_volume.add(pos)
        station.update(floor=floor, approach=approach)
    for station in b.merchants:
        x, y, z = station["approach"]
        assert all((x, py, z) not in b.blocks and (x, py, z) not in b.merchant_volume for py in (y, y + 1)), (
            b.name, station, "blocked front"
        )


def audit_model_access(b, visited):
    def adjacent_floor(pos):
        x, y, z = pos
        return any((x + dx, y, z + dz) in visited for dx, dz in DIRECTIONS.values())

    for model in b.placements:
        key, facing = model["id"], model["facing"]
        manifest = b.manifests[key]
        turn = manifest["rotation"][facing]
        parts = model["parts"]
        assert {part: tuple(a + b for a, b in zip(model["root"], offset))
                for part, offset in turn["offsets"].items()} == parts, (b.name, model["label"], "unmatched parts")
        for part, pos in parts.items():
            assert b.blocks[pos] == state(manifest["block_id"], facing=facing, part=part)
        ground = [pos for pos in parts.values() if pos[1] == 1]
        if ground:
            assert all((x, 0, z) in b.blocks for x, _, z in ground), (b.name, model["label"], "missing floor")
        elif key in ("royale_wall_sconce", "royale_wall_banner"):
            dx, dz = DIRECTIONS[facing]
            for x, y, z in parts.values():
                wall = b.blocks.get((x - dx, y, z - dz), "")
                assert wall and "glass" not in wall and "door" not in wall, (b.name, model["label"], "missing backing")
        if manifest["game_id"]:
            assert model["seats"] and all(s["approach"] in visited for s in model["seats"]), (
                b.name, model["label"], "game without a public interaction"
            )
        elif key != "royale_table_perch":
            for seat in turn["seats"]:
                pos = tuple(a + b for a, b in zip(model["root"], seat["offset"]))
                assert adjacent_floor(pos), (b.name, model["label"], pos, "unreachable furniture seat")
    for pos, block in b.blocks.items():
        if pos[1] == 1 and block.removeprefix(f"{NS}:").partition("[")[0] in SINGLE_BLOCK_SEATS:
            assert adjacent_floor(pos), (b.name, pos, "unreachable chair")


def render_topdown_blueprint(b, out_path: Path):
    """Render a crisp color-coded block-scale top-down floorplan PNG for visual comparison against sketches."""
    w, _, d = b.size
    scale = 10 if w > 60 else 16
    pad = 44
    sheet_width = w * scale + pad * 2
    footer = pad + d * scale
    ink = "#222b35"
    paper = "#f4f1e8"
    img = Image.new("RGB", (sheet_width, footer + 142), paper)
    draw = ImageDraw.Draw(img)
    title = ImageFont.load_default(size=26)
    text = ImageFont.load_default(size=14)
    marker = ImageFont.load_default(size=12)
    draw.text((pad, 7), b.name.replace("_", " ").title(), font=title, fill=ink)
    draw.text((sheet_width - pad, 13), "N arriba  ·  1 celda = 1 bloque  ·  planta y=1",
              anchor="ra", font=text, fill=ink)

    floor_colors = {
        mc(QUARTZ): (236, 232, 224),
        mc(CALCITE): (228, 225, 218),
        mc(DIORITE): (208, 206, 202),
        mc(SLATE): (82, 86, 94),
        mc(GOLD): (232, 192, 74),
        mc("waxed_cut_copper"): (181, 106, 77),
        mc("brown_terracotta"): (92, 69, 56),
        mc(TEAL): (94, 158, 148),
        mc(VELVET): (158, 56, 56),
        mc(EMERALD): (62, 118, 72),
        mc(SAPPHIRE): (68, 92, 146),
        mc(AMBER_T): (178, 108, 62),
        mc(PURPLE_T): (122, 76, 134),
        mc(CYAN_T): (78, 128, 136),
        mc(SPRUCE): (148, 108, 74),
        mc(WALNUT): (98, 68, 44),
        mc(LIGHT_GRAY_T): (186, 182, 174),
        mc(MOSS): (96, 146, 68),
        mc(RED_CONC): (204, 42, 42),
        mc(BLACK_CONC): (36, 36, 42),
        mc(SEA_LIGHT): (182, 240, 236),
        mc(WARM_LIGHT): (248, 226, 156),
    }

    # Draw y=0 floor
    for x in range(w):
        for z in range(d):
            blk = b.blocks.get((x, 0, z))
            if not blk:
                continue
            c = floor_colors.get(blk, (210, 205, 195))
            x0, y0 = pad + x * scale, pad + z * scale
            draw.rectangle((x0, y0, x0 + scale - 1, y0 + scale - 1), fill=c)

    # Draw y=1..2 interior structures (walls, water, Poké Ball fountain, greenery, counters, chairs)
    for x in range(w):
        for z in range(d):
            b1 = b.blocks.get((x, 1, z), "")
            if not b1 or b1.startswith(f"{NS}:royale_carpet["):
                continue
            x0, y0 = pad + x * scale, pad + z * scale
            if b1 == mc(WATER):
                c = (74, 158, 224)
            elif "azalea_leaves" in b1 or b1 == mc(MOSS):
                c = (52, 138, 62)
            elif "casino_counter" in b1:
                c = (118, 64, 34)
            elif "dealer_stool" in b1 or "velvet_chair" in b1 or "high_back_chair" in b1:
                c = (196, 122, 64)
            elif "royale_table_perch" in b1:
                c = (212, 162, 86)
            elif "royale_column" in b1 or "quartz_pillar" in b1:
                c = (248, 246, 240)
            elif "dark_oak_door" in b1:
                c = (176, 126, 68)
            elif b1.startswith(f"{NS}:"):
                c = (44, 146, 132)
            elif b1 in (mc(SLATE), mc(QUARTZ), mc(WALNUT), mc(CHISELED_Q), mc(CALCITE)):
                c = (54, 58, 66)
            else:
                c = (142, 136, 128)
            draw.rectangle((x0, y0, x0 + scale - 1, y0 + scale - 1), fill=c)

    # Highlight Poké Ball fountain top in red/black/white!
    cx, cz = (48, 41) if w > 60 else (24, 26)
    br = 3 if w > 60 else 2
    for dx in range(-br, br + 1):
        for dz in range(-br, br + 1):
            if math.hypot(dx, dz) <= br + 0.3:
                x0, y0 = pad + (cx + dx) * scale, pad + (cz + dz) * scale
                c = (32, 32, 38) if dz == 0 else ((218, 44, 44) if dz < 0 else (248, 248, 248))
                if dx == 0 and dz == 0:
                    c = (160, 242, 240)
                draw.rectangle((x0, y0, x0 + scale - 1, y0 + scale - 1), fill=c)

    # Outline & label every game table cleanly
    game_colors = {
        "poker": (24, 152, 72), "omaha": (24, 152, 72),
        "european_roulette": (196, 46, 56), "american_roulette": (196, 46, 56),
        "blackjack": (46, 98, 192), "stud": (46, 98, 192), "red_dog": (46, 98, 192), "hilo": (46, 98, 192),
        "coin_flip": (214, 126, 38), "chuck_a_luck": (214, 126, 38), "fan_tan": (214, 126, 38),
        "andar_bahar": (46, 98, 192), "boule": (34, 162, 174),
        "slots": (152, 66, 186), "mines": (34, 162, 174), "crash": (34, 162, 174), "limbo": (34, 162, 174),
    }
    for p in b.placements:
        if p["id"] not in game_colors:
            continue
        (x0, _, z0), (x1, _, z1) = p["bounding_box"]
        rx0, ry0 = pad + x0 * scale, pad + z0 * scale
        rx1, ry1 = pad + (x1 + 1) * scale - 1, pad + (z1 + 1) * scale - 1
        draw.rectangle((rx0, ry0, rx1, ry1), fill=game_colors[p["id"]], outline=(255, 240, 180), width=2)

    # Label local grid ticks and mark both occupation and approach for each merchant.
    for x in range(0, w, 8):
        px = pad + x * scale + scale / 2
        draw.text((px, footer + 3), str(x), anchor="mt", font=marker, fill=ink)
    for z in range(0, d, 8):
        pz = pad + z * scale + scale / 2
        draw.text((pad - 6, pz), str(z), anchor="rm", font=marker, fill=ink)
    draw.text((pad - 10, pad - 9), "Z", font=marker, fill=ink)
    draw.text((sheet_width - pad, footer + 4), "X", anchor="rt", font=marker, fill=ink)

    for index, station in enumerate(b.merchants, 1):
        x, _, z = station["position"]
        dx, dz = DIRECTIONS[station["facing"]]
        px, pz = pad + (x + 0.5) * scale, pad + (z + 0.5) * scale
        draw.line((px, pz, px + dx * scale * 1.4, pz + dz * scale * 1.4), fill=ink, width=3)
        draw.ellipse((px - 8, pz - 8, px + 8, pz + 8), fill=ink, outline=paper)
        draw.text((px, pz), str(index), anchor="mm", font=marker, fill=paper)
        role = station["role"].replace("_", " ").title().replace("Tm ", "TM ").replace("Mr ", "Mr. ")
        label = f"{index}. {role} ({x}, {z})"
        lx = pad + (index - 1) % 3 * (sheet_width - 2 * pad) / 3
        ly = footer + 37 + (index - 1) // 3 * 23
        draw.text((lx, ly), label, font=text, fill=ink)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_path)
    print(f"Blueprint rendered: {out_path} ({img.size[0]}x{img.size[1]})")
