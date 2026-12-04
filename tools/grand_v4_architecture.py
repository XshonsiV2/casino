"""Liga Palace and Salón elevations in the existing template coordinate system."""

from itertools import product

STONE = "calcite"
QUARTZ = "smooth_quartz"
COPPER = "waxed_weathered_cut_copper"
TEAL = "waxed_oxidized_cut_copper"
SLATE = "polished_deepslate"
DARK = "deepslate_tiles"
LIGHT = "ochre_froglight"
RUST = "red_terracotta"


def upper_floor_inlay(b, y, xs, zs, field, band):
    for x, z in product(xs, zs):
        p = (x, y, z)
        block = b.blocks.get(p, "")
        if p in b.stairs or p in b.owners or not block or block.startswith("cobbleroyale:"):
            continue
        b.set(*p, band if (x-z) % 12 in (0, 1) else field)


def window_bays(b, alignment, plane, centers, width, low, high, glass):
    """Replace the original solid window wall and add outside mullion relief."""
    outer = plane-1 if plane in (2, 3, 8, 9) else plane+1
    def put(a, y, block, position=plane):
        if alignment == "x":
            b.set(a, y, position, block)
        else:
            b.set(position, y, a, block)

    for center in centers:
        for a, y in product(range(center-width-1, center+width+2), range(low, high+1)):
            distance = abs(a-center)
            in_glass = (
                distance <= width and low < y < high and
                (high-y > distance-width+2)
            )
            material = glass if in_glass else STONE if y == high else QUARTZ
            if a == center or y in (low, high-3):
                material = TEAL
            put(a, y, material)
        for a in (center-width-1, center+width+1):
            for y in range(low, high-1):
                put(a, y, STONE, outer)
            put(a, low, LIGHT, outer)
        for y in range(low+1, high-2):
            put(center, y, COPPER, outer)


def palace_entrance(b):
    for x, d in ((30, 1), (66, -1)):
        # The fins cantilever from the existing entrance slab, above the plaza.
        for y, z, reach in ((7, 8, 2), (10, 6, 3), (13, 4, 4), (16, 3, 3)):
            b.fill(x-reach, y, z, x+reach, y+2, 9, STONE)
            b.fill(x-reach, y+2, z, x+reach, y+2, z+1, TEAL)
        a, c = sorted((x, x+d*12))
        b.fill(a, 15, 5, c, 16, 9, COPPER)
        b.fill(a, 14, 6, c, 14, 7, LIGHT)
    for tier, y in enumerate((15, 17, 19, 21, 23)):
        b.fill(35+tier*2, y, 4+tier, 61-tier*2, y+1, 11+tier, QUARTZ)
        b.fill(36+tier*2, y+1, 4+tier, 60-tier*2, y+1, 4+tier,
               RUST if tier in (1, 3) else TEAL)
    b.fill(44, 20, 6, 52, 20, 6, "cyan_stained_glass")
    for z in (6, 7, 8):
        b.fill(47, 17, z, 49, 17, z, LIGHT)
    # Roof lanterns have solid rails and glazing above the existing weatherproof roof.
    for x0, x1 in ((10, 28), (68, 86)):
        for z0, z1 in ((26, 41), (54, 69)):
            b.fill(x0, 22, z0, x1, 22, z1, TEAL)
            for y, inset in ((23, 1), (24, 2), (25, 4)):
                b.fill(x0+inset, y, z0+inset, x1-inset, y, z1-inset,
                       "cyan_stained_glass" if y < 25 else COPPER)
            b.fill(x0+6, 26, z0+6, x1-6, 26, z1-6, QUARTZ)


def palace(b):
    for plane in (3, 92):
        for centers, width in (((16, 43, 73), 4), ((28, 58, 84), 2)):
            window_bays(b, "z", plane, centers, width, 4, 18,
                        "light_blue_stained_glass" if plane == 3 else "cyan_stained_glass")
    for plane, centers in ((9, (12, 22, 75, 85)), (91, (12, 27, 46, 66, 82))):
        window_bays(b, "x", plane, centers, 3, 12 if plane == 9 else 4, 18,
                    "purple_stained_glass" if plane == 91 else "cyan_stained_glass")
    palace_entrance(b)
    upper_floor_inlay(b, 0, range(36, 61), range(12, 46), "smooth_stone", TEAL)
    upper_floor_inlay(b, 0, range(6, 31), range(16, 61), "light_gray_terracotta", COPPER)
    upper_floor_inlay(b, 0, range(65, 90), range(14, 45), "cyan_terracotta", SLATE)
    upper_floor_inlay(b, 0, range(65, 90), range(45, 64), SLATE, "purple_terracotta")
    upper_floor_inlay(b, 9, range(7, 90), range(69, 89), "purple_terracotta", SLATE)
    for x0, x1, tint in ((6, 28, "cyan_stained_glass"), (67, 89, "purple_stained_glass")):
        for z in (25, 37, 49, 61, 77):
            for x in range(x0, x1+1, 3):
                if (x, 19, z) not in b.owners:
                    b.set(x, 19, z, LIGHT if (x-x0)%6 == 0 else tint)
    for x in (39, 57):
        for z in (20, 29, 38, 47):
            if all((x, y, z) not in b.owners for y in range(16, 20)):
                b.fill(x, 16, z, x, 19, z, TEAL)
            for u in range(x-2, x+3):
                if (u, 16, z) not in b.owners:
                    b.set(u, 16, z, LIGHT)


def station(b):
    for x in (2, 45):
        window_bays(b, "z", x, (16, 33, 47), 3, 4, 17, "orange_stained_glass")
    window_bays(b, "x", 53, (9, 17, 31, 39), 2, 4, 16, "cyan_stained_glass")
    window_bays(b, "x", 8, (9, 16, 32, 39), 2, 11, 19, "orange_stained_glass")
    # Low canopy and three raised ventilation bays read as a transit station.
    for y, inset, finish in ((7, 0, TEAL), (8, 1, QUARTZ), (9, 3, COPPER)):
        b.fill(9+inset, y, 1+inset, 39-inset, y, 8, finish)
    b.fill(13, 6, 3, 35, 6, 3, LIGHT)
    for x0, x1 in ((7, 16), (19, 29), (32, 41)):
        for y, inset in ((19, 0), (20, 0), (21, 1), (22, 2)):
            b.fill(x0+inset, y, 11+inset, x1-inset, y, 22-inset,
                   "orange_stained_glass" if y == 21 else COPPER)
        b.fill(x0+2, 22, 30, x1-2, 22, 48, TEAL)
    upper_floor_inlay(b, 0, range(4, 19), range(12, 51), "light_gray_terracotta", TEAL)
    upper_floor_inlay(b, 0, range(29, 44), range(11, 51), "red_terracotta", COPPER)
    upper_floor_inlay(b, 8, range(5, 43), range(44, 52), "spruce_planks", SLATE)
    for z in (16, 22, 29):
        b.fill(19, 13, z, 29, 13, z, TEAL)
        b.fill(22, 13, z, 26, 13, z, LIGHT)
        for x in (19, 29):
            b.fill(x, 14, z, x, 19, z, COPPER)
