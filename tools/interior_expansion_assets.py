"""Casinomon Royale — Interior Expansion & Premium Furniture Overhaul (Phase C / D).

Builds 30 original, zero-BlockEntity GrandFurnitureBlock assemblies across all 10 families (C1-C10),
generates 32x32/64x64 pixel-art materials & smooth flipbook .mcmeta animations, exports bounded
Minecraft 1.21.1 JSON block/item models, blockstates, manifests, editable Blockbench .bbmodel files,
loot tables, unique shaped crafting recipes, and validates geometry/collisions/UVs.
"""

from argparse import ArgumentParser
from collections import defaultdict
from dataclasses import replace
from itertools import product
import json
import math
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

from PIL import Image, ImageDraw

from casino_world_art import ASSETS, ROOT, bounds as face_bounds, write_json
from export_casino_blockbench import project_cube, project_textures
from generate_grand_v3 import (
    ART,
    MODEL,
    NS,
    PIXELS,
    RUNTIME_MANIFESTS,
    collisions,
    item_document,
    json_file,
    material_ref,
    offset,
    part_id,
    pixel_word,
    rgb,
    shade,
    tile_hash,
    tiles,
    to_root,
    local_bounds,
    visible_faces,
)
from grand_v3_geometry import Assembly, DIRECTIONS, FACING, MATERIALS, fan, frame, lantern, panel, pedestal, raster_disc, snap, terraces
from grand_v4_textures import pokeball_medallion
from royale_relief import add_assembly_relief

# Register new luxury materials into MATERIALS so Assembly.box() accepts them cleanly
NEW_STATIC_MATERIALS = {
    "crimson_velvet": ("881c2e", "cloth"),
    "royal_violet": ("5b2d82", "cloth"),
    "plum_velvet": ("3a1b56", "cloth"),
    "mahogany_rich": ("562a1f", "wood"),
    "blossom_pink": ("e87ca6", "foliage"),
    "blossom_light": ("f6b4cc", "foliage"),
    "foliage_emerald": ("387d42", "foliage"),
    "foliage_deep": ("23542c", "foliage"),
    "smoked_glass": ("49435e", "glass"),
    "gold_filigree": ("e5bf5e", "metal"),
    "crimson_lacquer": ("7a1628", "wood"),
    "league_ceramic": ("efe6d8", "porcelain"),
    "league_graphite": ("22242c", "stone"),
    "amber_enamel": ("f0a83c", "metal"),
    "ore_crystal": ("65d8ff", "light"),
    "psychic_glow": ("b57bff", "light"),
    "magenta_glow": ("e052b8", "light"),
}

ANIMATED_MATERIALS = {
    "crystal_flame_glow": ("ff7a38", "ffcf62", "d93a1e"),
    "crystal_tide_glow": ("48c8ff", "aef0ff", "1f6eb8"),
    "crystal_astral_glow": ("b57bff", "ebd0ff", "6a2fb8"),
    "crystal_nature_glow": ("5be07a", "bdf7b8", "228c45"),
    "fountain_water_glow": ("4cc4f5", "a8eeff", "2278b8"),
    "chandelier_crystal_glow": ("ffdc7d", "fff4c4", "e0a038"),
}

GRAPHIC_MATERIALS = {
    "mark_ie_directory",
    "mark_ie_welcome_page",
    "mark_ie_vip_table_top",
    "mark_ie_vip_standard",
    "mark_ie_wall_banner",
    "mark_ie_medal_board",
    "mark_ie_clock_face",
    "mark_ie_bar_bottles",
}

FRONT_GRAPHIC_MATERIALS = {
    "mark_ie_directory",
    "mark_ie_vip_standard",
    "mark_ie_wall_banner",
    "mark_ie_medal_board",
    "mark_ie_clock_face",
    "mark_ie_bar_bottles",
}

EMISSIVE_MATERIALS = {
    "amber", "mint", "opal", "ore_crystal", "psychic_glow", "magenta_glow",
    *ANIMATED_MATERIALS.keys(),
}

for _k, _v in NEW_STATIC_MATERIALS.items():
    MATERIALS.setdefault(_k, _v)
for _k in ANIMATED_MATERIALS:
    MATERIALS.setdefault(_k, ("ffd57a", "light"))
for _k in GRAPHIC_MATERIALS:
    MATERIALS.setdefault(_k, ("e5bf5e", "metal"))


# ==============================================================================
# 1. HIGH-CRAFT 32x32 / 64x64 PIXEL-ART TEXTURE & FLIPBOOK .MCMETA GENERATOR
# ==============================================================================

def make_32_material(key, hex_color, kind):
    base = rgb(hex_color)
    if kind == "glass":
        im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        # Subtle smoked glass border + crisp diagonal specular gleams (cutout-safe)
        rim = shade(base, -10) + (255,)
        glint = shade(base, 75) + (255,)
        soft = shade(base, 40) + (255,)
        for i in range(32):
            if i % 2 == 0:
                d.point((i, 0), rim)
                d.point((i, 31), rim)
                d.point((0, i), rim)
                d.point((31, i), rim)
        for p in range(5, 11):
            d.point((p, 14 - p), glint)
            d.point((p + 1, 14 - p), soft)
        for p in range(19, 24):
            d.point((p, 44 - p), soft)
        return im

    im = Image.new("RGB", (32, 32), base)
    d = ImageDraw.Draw(im)
    for y, x in product(range(32), repeat=2):
        h = tile_hash(x, y, 41)
        h2 = tile_hash(x, y, 97)
        if kind == "cloth":
            # Plush tufted casino velvet with subtle diagonal sheen & micro-nap
            nap = 3 if (x + y) % 2 == 0 else -3
            tuft = -6 if (x % 8 == 4 and y % 8 == 4) else (4 if (x % 8 == 3 and y % 8 == 3) else 0)
            wave = int(4 * math.sin((x + y * 0.5) * math.pi / 8.0))
            d.point((x, y), shade(base, nap + tuft + wave + (2 if h > 210 else -2 if h < 45 else 0)))
        elif kind == "wood":
            # Fine mahogany/walnut grain with warm satin luster
            drift = int(1.5 * math.sin(y * math.pi / 16.0))
            grain = int(6 * math.sin(((x + drift) % 16) * math.pi / 8.0))
            pore = -6 if (h < 20 and y % 2 == 0) else (3 if h2 > 235 else 0)
            d.point((x, y), shade(base, grain + pore))
        elif kind == "foliage":
            # Organic layered botanical leaves / cherry blossom petals
            cluster = 12 if ((x // 2 + y // 3) % 3 == 0 and h > 95) else (-12 if h < 75 else 0)
            petal = 18 if (key.startswith("blossom") and h2 > 228) else (-8 if h2 < 28 else 0)
            d.point((x, y), shade(base, cluster + petal))
        else:
            sheen = int(5 * math.sin(y * math.pi / 16.0))
            d.point((x, y), shade(base, sheen + (3 if h > 200 else -3 if h < 55 else 0)))
    return im


def make_animated_flipbook(key, c_mid, c_hi, c_lo):
    """Create a 32x128 (4 frames of 32x32) smooth interpolated flipbook texture + .mcmeta."""
    mid, hi, lo = rgb(c_mid), rgb(c_hi), rgb(c_lo)
    frames = 4
    im = Image.new("RGB", (32, 32 * frames))
    d = ImageDraw.Draw(im)
    for f in range(frames):
        phase = f * (2.0 * math.pi / frames)
        y_off = f * 32
        for y in range(32):
            for x in range(32):
                nx = (x - 15.5) / 15.5
                ny = (y - 15.5) / 15.5
                dist = math.hypot(nx, ny)
                if "water" in key:
                    ripple = 0.5 + 0.5 * math.sin((x * 0.45 + y * 0.35) + phase)
                    t = 0.35 + 0.55 * ripple
                else:
                    pulse = 0.5 + 0.5 * math.sin(phase + (x + y) * 0.14)
                    facet = 0.25 if ((x // 4 + y // 4) % 2 == 0) else -0.15
                    t = max(0.0, min(1.0, (1.0 - dist * 0.65) * 0.6 + pulse * 0.35 + facet * 0.25))
                if t >= 0.5:
                    u = (t - 0.5) * 2.0
                    col = tuple(int(mid[i] * (1 - u) + hi[i] * u) for i in range(3))
                else:
                    u = t * 2.0
                    col = tuple(int(lo[i] * (1 - u) + mid[i] * u) for i in range(3))
                d.point((x, y_off + y), col)
    mcmeta = {"animation": {"interpolate": True, "frametime": 8}}
    return im, mcmeta


def make_graphic_texture(key):
    if key == "mark_ie_directory":
        # 96x64 Casino Zone Directory Plaque
        im = Image.new("RGB", (96, 64), rgb("181426"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 95, 63), outline=rgb("e5bf5e"))
        d.rectangle((2, 2, 93, 61), outline=rgb("8f681d"))
        d.rectangle((4, 4, 91, 17), fill=rgb("5e1426"), outline=rgb("e5bf5e"))
        pixel_word(d, "ROYALE MAP", 11, 8, rgb("fff0c2"), 2)
        # Mini stylized architectural floorplan schematic on left
        d.rectangle((6, 21, 44, 58), fill=rgb("221c34"), outline=rgb("c9973a"))
        d.rectangle((8, 23, 18, 33), fill=rgb("b86832"))   # Fast
        d.rectangle((8, 35, 18, 45), fill=rgb("345ca8"))   # Cards
        d.rectangle((8, 47, 18, 56), fill=rgb("287a48"))   # Poker VIP
        d.rectangle((32, 23, 42, 33), fill=rgb("7e3898"))  # Slots
        d.rectangle((32, 35, 42, 45), fill=rgb("2c8ea0"))  # Specials
        d.rectangle((32, 47, 42, 56), fill=rgb("a82436"))  # Roulette VIP
        d.rectangle((20, 47, 30, 56), fill=rgb("8a593a"))  # Bar
        pokeball_medallion(d, 25, 34, 5)
        # Legend bars on right
        rows = [
            ("POKER", "287a48"), ("ROULETTE", "a82436"), ("SLOTS", "7e3898"),
            ("CARDS", "345ca8"), ("BAR", "c9973a"),
        ]
        for idx, (label, col) in enumerate(rows):
            ry = 22 + idx * 7
            d.rectangle((48, ry, 53, ry + 4), fill=rgb(col), outline=rgb("e5bf5e"))
            pixel_word(d, label, 56, ry, rgb("f5ead6"), 1)
        return im

    if key == "mark_ie_welcome_page":
        im = Image.new("RGB", (64, 64), rgb("f2e8d4"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 63, 63), outline=rgb("7a1628"))
        d.rectangle((2, 2, 61, 61), outline=rgb("c9973a"))
        d.line((32, 2, 32, 61), fill=rgb("c4b49a"), width=2)
        pokeball_medallion(d, 16, 18, 7)
        for ry in (30, 36, 42, 48, 54):
            d.line((7, ry, 27, ry), fill=rgb("5c3824"), width=2)
        for ry in (12, 18, 24, 30, 36, 42, 48, 54):
            d.line((37, ry, 57, ry), fill=rgb("4a3228"), width=2)
        return im

    if key == "mark_ie_vip_table_top":
        im = Image.new("RGB", (64, 64), rgb("4b246b"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 63, 63), outline=rgb("2c1442"))
        d.rectangle((2, 2, 61, 61), outline=rgb("e5bf5e"))
        d.rectangle((4, 4, 59, 59), outline=rgb("8f681d"))
        d.ellipse((7, 7, 56, 56), outline=rgb("e5bf5e"), width=2)
        # Golden compass points
        for pt in ((32, 8), (32, 55), (8, 32), (55, 32)):
            d.rectangle((pt[0]-2, pt[1]-2, pt[0]+2, pt[1]+2), fill=rgb("f5cf68"))
        pokeball_medallion(d, 32, 32, 12)
        return im

    if key == "mark_ie_vip_standard":
        im = Image.new("RGB", (32, 64), rgb("4b246b"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 31, 63), outline=rgb("e5bf5e"))
        d.rectangle((2, 2, 29, 61), outline=rgb("c9973a"))
        d.rectangle((4, 4, 27, 14), fill=rgb("7a1628"))
        # Golden crown motif at top
        d.polygon(((8, 12), (8, 6), (12, 9), (16, 5), (20, 9), (24, 6), (24, 12)), fill=rgb("f5cf68"))
        pokeball_medallion(d, 16, 32, 9)
        # Bottom diamond & fringe
        d.polygon(((16, 46), (22, 52), (16, 58), (10, 52)), fill=rgb("e5bf5e"))
        for x in range(2, 30, 3):
            d.line((x, 59, x, 63), fill=rgb("f5cf68"))
        return im

    if key == "mark_ie_wall_banner":
        im = Image.new("RGB", (32, 64), rgb("7c182c"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 31, 63), outline=rgb("e5bf5e"))
        d.rectangle((2, 2, 29, 61), outline=rgb("9c6f26"))
        d.rectangle((4, 4, 27, 57), outline=rgb("f5cf68"))
        # Crown + Laurel + Poké Medallion
        d.polygon(((9, 14), (9, 8), (13, 11), (16, 7), (19, 11), (23, 8), (23, 14)), fill=rgb("f5cf68"))
        d.ellipse((6, 19, 26, 39), outline=rgb("d9ab4c"), width=2)
        pokeball_medallion(d, 16, 29, 8)
        d.polygon(((16, 43), (23, 50), (16, 56), (9, 50)), outline=rgb("f5cf68"), fill=rgb("4b246b"))
        for x in range(3, 29, 3):
            d.line((x, 58, x, 63), fill=rgb("f5cf68"))
        return im

    if key == "mark_ie_medal_board":
        im = Image.new("RGB", (96, 48), rgb("3a1b56"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 95, 47), outline=rgb("e5bf5e"))
        d.rectangle((2, 2, 93, 45), outline=rgb("8f681d"))
        # Top velvet pennant ribbons
        for cx, col in ((20, "881c2e"), (48, "5b2d82"), (76, "1b5c58")):
            d.rectangle((cx - 7, 3, cx + 7, 15), fill=rgb(col), outline=rgb("e5bf5e"))
            # Original fictional Casinomon Royale Championship Medallions
            d.ellipse((cx - 10, 18, cx + 10, 38), fill=rgb("d4a438"), outline=rgb("fff0c2"))
            d.ellipse((cx - 7, 21, cx + 7, 35), fill=rgb(col), outline=rgb("f5cf68"))
            d.polygon(((cx, 23), (cx + 4, 28), (cx, 33), (cx - 4, 28)), fill=rgb("fff0c2"))
        return im

    if key == "mark_ie_clock_face":
        im = Image.new("RGB", (32, 32), rgb("221c2c"))
        d = ImageDraw.Draw(im)
        d.ellipse((1, 1, 30, 30), fill=rgb("e5bf5e"), outline=rgb("8f681d"))
        d.ellipse((3, 3, 28, 28), fill=rgb("f6eedc"), outline=rgb("6e4c18"))
        # Radial hour marks
        for ang in range(0, 360, 30):
            rad = math.radians(ang)
            x0, y0 = 15.5 + 9.5 * math.cos(rad), 15.5 + 9.5 * math.sin(rad)
            x1, y1 = 15.5 + 11.5 * math.cos(rad), 15.5 + 11.5 * math.sin(rad)
            d.line((x0, y0, x1, y1), fill=rgb("2b1c18"), width=1)
        # Elegant clock hands at 10:10
        d.line((15.5, 15.5, 10, 11), fill=rgb("1a1420"), width=2)
        d.line((15.5, 15.5, 22, 10), fill=rgb("881c2e"), width=2)
        d.ellipse((14, 14, 17, 17), fill=rgb("d4a438"))
        return im

    if key == "mark_ie_bar_bottles":
        im = Image.new("RGB", (64, 32), rgb("281814"))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 63, 31), outline=rgb("c9973a"))
        # Warm amber glow backplate
        d.rectangle((2, 2, 61, 29), fill=rgb("4a2a1c"))
        d.rectangle((4, 15, 59, 17), fill=rgb("c9973a"))
        # Row of decorative glowing crystal bottles (purely ornamental)
        bottles = [
            (7, "ff8c38"), (15, "5be07a"), (23, "b57bff"), (31, "ffdc7d"),
            (39, "48c8ff"), (47, "e052b8"), (55, "ff7a38"),
        ]
        for bx, col in bottles:
            for row_y in (4, 19):
                d.rectangle((bx - 2, row_y + 3, bx + 2, row_y + 10), fill=rgb(col), outline=rgb("fff2cc"))
                d.rectangle((bx - 1, row_y, bx + 1, row_y + 3), fill=rgb("e5bf5e"))
        return im

    raise KeyError(key)


# ==============================================================================
# 2. 30 ORIGINAL PRODUCTION FURNITURE ASSEMBLIES (C1 - C10)
# ==============================================================================

def _new_decor(key, title, dims, root):
    return Assembly(key, title, dims, root, category="furniture", registry=key)


# --- C1. MOBILIARIO LOUNGE (5) ---

def royale_lounge_armchair():
    """Sillón Ejecutivo Royale (1x1x2, sittable)."""
    m = _new_decor("royale_lounge_armchair", "Royale Executive Armchair", (1, 1, 2), (0, 0, 0))
    # Turned mahogany & brass legs
    for x in (2.5, 13.5):
        for z in (2.5, 13.5):
            m.box("Legs/brass foot", "gold_filigree", x-1.2, 0, z-1.2, x+1.2, 1.4, z+1.2, solid=True)
            m.box("Legs/shaft", "mahogany_rich", x-.9, 1.4, z-.9, x+.9, 5.0, z+.9, solid=True)
    # Molded frame & brass piping
    m.box("Frame/apron", "mahogany_rich", 1.8, 4.6, 1.8, 14.2, 6.6, 14.2, solid=True)
    m.box("Frame/gold piping", "gold_filigree", 1.5, 6.6, 1.5, 14.5, 7.5, 14.5)
    # Plush crimson velvet seat cushion
    m.box("Upholstery/seat base", "crimson_velvet", 2.0, 7.5, 2.0, 14.0, 10.6, 13.6, solid=True)
    m.box("Upholstery/seat crown", "crimson_velvet", 2.8, 10.6, 2.6, 13.2, 11.4, 12.6)
    # Carved wingback mahogany armrests + velvet bolsters
    for x0, x1 in ((1.2, 3.8), (12.2, 14.8)):
        m.box("Frame/arm upright", "mahogany_rich", x0, 6.6, 2.4, x1, 13.6, 13.8, solid=True)
        m.box("Upholstery/arm pad", "crimson_velvet", x0-.2, 13.6, 2.2, x1+.2, 15.2, 14.0)
        m.box("Frame/arm trim", "gold_filigree", x0+.3, 12.8, 2.0, x1-.3, 13.7, 2.5)
    # High tufted executive backrest extending into y=1 cell
    m.box("Frame/back shell", "mahogany_rich", 2.0, 7.5, 12.4, 14.0, 23.5, 14.8, solid=True)
    m.box("Upholstery/back cushion", "crimson_velvet", 2.8, 11.0, 11.0, 13.2, 22.8, 12.6, solid=True)
    # Tuft buttons + gilded crest finial
    for bx in (5.5, 10.5):
        for by in (14.5, 18.8):
            m.box("Upholstery/button", "gold_filigree", bx-.45, by-.45, 10.75, bx+.45, by+.45, 11.1)
    m.box("Crown/crest arch", "gold_filigree", 3.2, 23.5, 12.2, 12.8, 25.4, 14.6, solid=True)
    m.box("Crown/crest peak", "gold_filigree", 5.8, 25.4, 12.4, 10.2, 27.2, 14.4)
    m.box("Crown/crest emblem", "royal_violet", 6.8, 24.0, 12.0, 9.2, 26.2, 12.5)
    m.seat(0, 0, facing="north", mount_y=11.4)
    return m


def royale_loveseat():
    """Sofá Royale de Dos Plazas (2x2x2, sittable x2)."""
    m = _new_decor("royale_loveseat", "Royale Velvet Loveseat", (2, 2, 2), (0, 0, 0))
    for x in (4.5, 27.5):
        for z in (6.5, 25.5):
            m.box("Legs/brass foot", "gold_filigree", x-1.4, 0, z-1.4, x+1.4, 1.5, z+1.4, solid=True)
            m.box("Legs/shaft", "mahogany_rich", x-1.0, 1.5, z-1.0, x+1.0, 5.2, z+1.0, solid=True)
    m.box("Frame/base rail", "mahogany_rich", 2.5, 5.2, 4.5, 29.5, 7.4, 27.5, solid=True)
    m.box("Frame/brass trim", "gold_filigree", 2.0, 7.4, 4.0, 30.0, 8.4, 28.0)
    # Two plush cushions with royal velvet bolsters
    for cx0, cx1 in ((5.4, 15.6), (16.4, 26.6)):
        m.box("Upholstery/seat", "crimson_velvet", cx0, 8.4, 5.5, cx1, 11.8, 23.5, solid=True)
        m.box("Upholstery/seat top", "crimson_velvet", cx0+.6, 11.8, 6.2, cx1-.6, 12.5, 22.4)
        m.box("Upholstery/backrest", "crimson_velvet", cx0, 11.5, 21.8, cx1, 23.5, 25.5, solid=True)
        m.box("Upholstery/tuft", "gold_filigree", (cx0+cx1)/2-.5, 17.0, 21.5, (cx0+cx1)/2+.5, 18.0, 21.9)
    # Rolled arms + carved back crown
    for ax0, ax1 in ((2.0, 5.4), (26.6, 30.0)):
        m.box("Frame/arm", "mahogany_rich", ax0, 8.4, 5.2, ax1, 16.5, 26.2, solid=True)
        m.box("Upholstery/arm roll", "crimson_velvet", ax0-.3, 16.5, 5.0, ax1+.3, 18.6, 26.6)
        m.box("Frame/arm cap", "gold_filigree", ax0+.4, 18.6, 6.0, ax1-.4, 19.4, 25.0)
    m.box("Frame/back casing", "mahogany_rich", 2.6, 8.4, 25.2, 29.4, 24.8, 28.0, solid=True)
    m.box("Frame/crown bar", "gold_filigree", 5.0, 24.8, 24.8, 27.0, 26.6, 27.8, solid=True)
    m.box("Frame/crest badge", "mark_v4_crest", 12.0, 21.5, 21.4, 20.0, 27.5, 22.0)
    m.seat(0, 0, facing="north", mount_y=12.5)
    m.seat(1, 0, facing="north", mount_y=12.5)
    return m


def royale_ottoman_bench():
    """Banco Tapizado Royale (2x1x1, sittable x2, low profile for plaza/galleries)."""
    m = _new_decor("royale_ottoman_bench", "Royale Tufted Ottoman Bench", (2, 1, 1), (0, 0, 0))
    for x in (3.5, 16.0, 28.5):
        for z in (3.2, 12.8):
            m.box("Legs/shoe", "gold_filigree", x-1.1, 0, z-1.1, x+1.1, 1.5, z+1.1, solid=True)
            m.box("Legs/post", "mahogany_rich", x-.85, 1.5, z-.85, x+.85, 5.5, z+.85, solid=True)
    m.box("Frame/apron", "mahogany_rich", 1.8, 5.0, 2.2, 30.2, 6.8, 13.8, solid=True)
    m.box("Frame/gold belt", "gold_filigree", 1.4, 6.8, 1.8, 30.6, 7.8, 14.2)
    m.box("Upholstery/cushion", "crimson_velvet", 1.8, 7.8, 2.2, 30.2, 11.0, 13.8, solid=True)
    m.box("Upholstery/pillow", "crimson_velvet", 2.8, 11.0, 3.0, 29.2, 11.8, 13.0)
    for bx in (7.0, 16.0, 25.0):
        m.box("Upholstery/tuft button", "gold_filigree", bx-.55, 11.7, 7.45, bx+.55, 12.15, 8.55)
    # Subtle side bolster rails
    for x0, x1 in ((1.6, 3.6), (28.4, 30.4)):
        m.box("Upholstery/bolster", "royal_violet", x0, 11.0, 2.6, x1, 12.8, 13.4)
        m.box("Upholstery/bolster trim", "gold_filigree", x0+.4, 12.8, 3.2, x1-.4, 13.3, 12.8)
    m.seat(0, 0, facing="north", mount_y=11.8)
    m.seat(1, 0, facing="north", mount_y=11.8)
    return m


def royale_coffee_table():
    """Mesa Baja de Salón Royale (2x1x1)."""
    m = _new_decor("royale_coffee_table", "Royale Lounge Coffee Table", (2, 1, 1), (0, 0, 0))
    for x in (3.0, 29.0):
        for z in (2.8, 13.2):
            m.box("Legs/brass cap", "gold_filigree", x-1.2, 0, z-1.2, x+1.2, 1.4, z+1.2, solid=True)
            m.box("Legs/post", "mahogany_rich", x-.95, 1.4, z-.95, x+.95, 8.4, z+.95, solid=True)
    # Lower display shelf
    m.box("Shelf/lower", "mahogany_rich", 2.6, 2.8, 2.6, 29.4, 3.8, 13.4, solid=True)
    m.box("Shelf/gold trim", "gold_filigree", 3.2, 3.8, 3.2, 28.8, 4.2, 12.8)
    # Beveled walnut + inlaid marble tabletop
    m.box("Top/apron", "ebony", 1.8, 7.8, 1.8, 30.2, 9.2, 14.2, solid=True)
    m.box("Top/gold rim", "gold_filigree", 1.2, 9.2, 1.2, 30.8, 10.0, 14.8, solid=True)
    m.box("Top/marble slab", "league_ceramic", 2.0, 10.0, 2.0, 30.0, 10.8, 14.0, solid=True)
    m.box("Top/violet runner", "royal_violet", 11.5, 10.8, 2.4, 20.5, 11.15, 13.6)
    # Decorative crystal centerpiece bowl & warm tea candle
    m.box("Decor/tray", "gold_filigree", 12.6, 11.15, 5.0, 19.4, 11.75, 11.0)
    m.box("Decor/crystal", "crystal_astral_glow", 14.6, 11.75, 6.6, 17.4, 14.2, 9.4)
    return m


def royale_bistro_table():
    """Mesa Circular Bistró Royale (1x1x1, light=8) — replaces fence+carpet hack!"""
    m = _new_decor("royale_bistro_table", "Royale Bistro Table", (1, 1, 1), (0, 0, 0))
    # Stepped octagonal weighted brass & ebony pedestal base
    m.box("Pedestal/base x", "ebony", 3.0, 0, 4.5, 13.0, 1.4, 11.5, solid=True)
    m.box("Pedestal/base z", "ebony", 4.5, 0, 3.0, 11.5, 1.4, 13.0, solid=True)
    m.box("Pedestal/brass collar", "gold_filigree", 5.2, 1.4, 5.2, 10.8, 2.6, 10.8, solid=True)
    m.box("Pedestal/stem", "mahogany_rich", 6.4, 2.6, 6.4, 9.6, 10.4, 9.6, solid=True)
    m.box("Pedestal/capital", "gold_filigree", 5.0, 10.4, 5.0, 11.0, 11.6, 11.0, solid=True)
    # Octagonal luxury tabletop (walnut + gold rim + ivory marble)
    m.box("Top/oct x", "mahogany_rich", 0.6, 11.6, 3.0, 15.4, 12.8, 13.0, solid=True)
    m.box("Top/oct z", "mahogany_rich", 3.0, 11.6, 0.6, 13.0, 12.8, 15.4, solid=True)
    m.box("Top/oct mid", "mahogany_rich", 1.6, 11.6, 1.6, 14.4, 12.8, 14.4, solid=True)
    m.box("Top/gold rim x", "gold_filigree", 0.8, 12.8, 3.2, 15.2, 13.4, 12.8)
    m.box("Top/gold rim z", "gold_filigree", 3.2, 12.8, 0.8, 12.8, 13.4, 15.2)
    m.box("Top/marble surface", "league_ceramic", 2.0, 13.4, 2.0, 14.0, 13.9, 14.0, solid=True)
    # Warm mini table lantern centerpiece
    m.box("Lamp/foot", "gold_filigree", 6.6, 13.9, 6.6, 9.4, 14.4, 9.4)
    m.box("Lamp/shade", "amber", 6.9, 14.4, 6.9, 9.1, 15.6, 9.1)
    m.box("Lamp/cap", "gold_filigree", 6.7, 15.6, 6.7, 9.3, 16.0, 9.3)
    m.anchor("light", 8, 15, 8)
    return m


# --- C2. MOBILIARIO DE RECEPCIÓN (3) ---

def royale_velvet_stanchion():
    """Poste con Cuerda de Terciopelo (1x1x2) — modular queue divider."""
    m = _new_decor("royale_velvet_stanchion", "Royale Velvet Rope Stanchion", (1, 1, 2), (0, 0, 0))
    # Weighted stepped obsidian & gold base
    m.box("Post/base", "ebony", 4.2, 0, 4.2, 11.8, 1.6, 11.8, solid=True)
    m.box("Post/plinth", "gold_filigree", 5.2, 1.6, 5.2, 10.8, 3.0, 10.8, solid=True)
    # Turned brushed-gold vertical stanchion shaft
    m.box("Post/shaft", "gold_filigree", 6.8, 3.0, 6.8, 9.2, 17.5, 9.2, solid=True)
    m.box("Post/ring", "brass_dark", 6.0, 14.0, 6.0, 10.0, 15.2, 10.0)
    # Iconic crowned finial orb
    m.box("Post/finial", "gold_filigree", 6.0, 17.5, 6.0, 10.0, 20.6, 10.0, solid=True)
    m.box("Post/crest", "crimson_velvet", 6.6, 18.4, 5.8, 9.4, 19.8, 10.2)
    # Draped crimson velvet rope wings extending left & right (catenary sag)
    for sx in (-1, 1):
        cx = 8 + sx * 2.5
        m.box("Rope/clasp", "gold_filigree", min(8, cx)-.5, 14.1, 7.2, max(8, cx)+.5, 15.1, 8.8)
        x0, x1 = (0.0, 3.0) if sx < 0 else (13.0, 16.0)
        m.box("Rope/outer sag", "crimson_velvet", x0, 11.6, 7.2, x1, 13.2, 8.8)
        m2_0, m2_1 = (3.0, 6.0) if sx < 0 else (10.0, 13.0)
        m.box("Rope/mid sag", "crimson_velvet", m2_0, 12.6, 7.2, m2_1, 14.2, 8.8)
    return m


def royale_zone_directory():
    """Directorio Monumental de Zonas Royale (2x1x3, light=10)."""
    m = _new_decor("royale_zone_directory", "Royale Casino Directory", (2, 1, 3), (0, 0, 0))
    # Grand stepped marble & walnut pedestal base
    m.box("Base/plinth", "ebony", 1.5, 0, 2.5, 30.5, 2.5, 13.5, solid=True)
    m.box("Base/gold trim", "gold_filigree", 2.5, 2.5, 3.2, 29.5, 4.0, 12.8, solid=True)
    m.box("Base/cabinet", "mahogany_rich", 3.2, 4.0, 4.0, 28.8, 14.0, 12.0, solid=True)
    # Side fluted pillars
    for px in (4.0, 28.0):
        m.box("Frame/pillar", "gold_filigree", px-1.6, 14.0, 4.6, px+1.6, 39.0, 11.4, solid=True)
        m.box("Frame/lantern", "amber", px-1.2, 39.0, 5.2, px+1.2, 42.5, 10.8)
        m.box("Frame/finial", "gold_filigree", px-1.5, 42.5, 4.9, px+1.5, 44.0, 11.1)
    # Central backlit directory display housing
    m.box("Board/backing", "ebony", 5.6, 14.0, 5.6, 26.4, 38.5, 10.8, solid=True)
    m.box("Board/frame", "gold_filigree", 4.8, 14.5, 4.8, 27.2, 38.0, 6.2)
    m.box("Board/map face", "mark_ie_directory", 5.8, 16.0, 4.4, 26.2, 36.5, 5.0)
    # Neoclassical pediment & royal crown crest
    m.box("Crown/lintel", "mahogany_rich", 2.0, 38.0, 4.2, 30.0, 41.0, 11.8, solid=True)
    m.box("Crown/pediment", "gold_filigree", 6.0, 41.0, 4.8, 26.0, 44.2, 11.2, solid=True)
    m.box("Crown/apex", "crimson_lacquer", 11.0, 44.2, 5.6, 21.0, 47.0, 10.4)
    m.anchor("light", 16, 28, 8)
    return m


def royale_lectern_welcome():
    """Atril de Bienvenida Royale (1x1x2, light=6)."""
    m = _new_decor("royale_lectern_welcome", "Royale Welcome Lectern", (1, 1, 2), (0, 0, 0))
    terraces(m, "Lectern/base", 8, 8, (
        (0, 1.5, 5.6, 5.6, "ebony"),
        (1.5, 3.0, 4.6, 4.6, "gold_filigree"),
        (3.0, 14.5, 2.4, 2.4, "mahogany_rich"),
        (14.5, 16.0, 3.6, 3.2, "gold_filigree"),
    ))
    # Crimson velvet front banner drape
    m.box("Lectern/drape", "crimson_velvet", 5.8, 4.5, 5.0, 10.2, 14.5, 5.8)
    m.box("Lectern/drape trim", "gold_filigree", 5.6, 4.0, 4.9, 10.4, 4.6, 5.9)
    # Stepped reading desk & illuminated open guestbook
    m.box("Desk/lower lip", "mahogany_rich", 1.8, 16.0, 3.2, 14.2, 18.2, 12.8, solid=True)
    m.box("Desk/upper slope", "mahogany_rich", 1.8, 18.2, 7.0, 14.2, 20.4, 13.0, solid=True)
    m.box("Desk/gold rail", "gold_filigree", 1.6, 17.6, 2.8, 14.4, 18.8, 3.8)
    m.box("Desk/book cover", "crimson_lacquer", 3.0, 18.2, 4.2, 13.0, 19.0, 11.6)
    m.box("Desk/pages", "mark_ie_welcome_page", 3.4, 19.0, 4.6, 12.6, 19.7, 11.2)
    # Mini brass reading lamp on corner
    m.box("Desk/lamp stem", "gold_filigree", 12.2, 20.4, 10.4, 13.4, 23.8, 11.6)
    m.box("Desk/lamp glow", "amber", 11.4, 23.4, 9.6, 14.0, 25.0, 12.0)
    m.anchor("light", 8, 22, 8)
    return m


# --- C3. MOBILIARIO VIP (3) ---

def royale_vip_booth():
    """Sofá Semicircular VIP (3x2x2, sittable x3) — Royal Violet & Gold curved banquette."""
    m = _new_decor("royale_vip_booth", "Royale VIP Curved Booth", (3, 2, 2), (1, 0, 0))
    # Curved horseshoe mahogany base & gold kickboard
    m.box("Base/center", "ebony", 8.0, 0, 8.0, 40.0, 2.4, 29.0, solid=True)
    m.box("Base/left wing", "ebony", 2.0, 0, 2.0, 12.0, 2.4, 26.0, solid=True)
    m.box("Base/right wing", "ebony", 36.0, 0, 2.0, 46.0, 2.4, 26.0, solid=True)
    m.box("Base/gold trim c", "gold_filigree", 7.6, 2.4, 7.6, 40.4, 4.0, 29.4)
    m.box("Base/gold trim l", "gold_filigree", 1.6, 2.4, 1.6, 12.4, 4.0, 26.4)
    m.box("Base/gold trim r", "gold_filigree", 35.6, 2.4, 1.6, 46.4, 4.0, 26.4)
    # Plush royal violet & crimson cushions wrapping in a semicircle
    m.box("Seat/center", "royal_violet", 11.0, 4.0, 11.0, 37.0, 11.6, 24.5, solid=True)
    m.box("Seat/left", "crimson_velvet", 3.5, 4.0, 2.8, 14.5, 11.6, 22.0, solid=True)
    m.box("Seat/right", "crimson_velvet", 33.5, 4.0, 2.8, 44.5, 11.6, 22.0, solid=True)
    # Curved high outer mahogany + gold-capped wraparound shell
    m.box("Back/rear shell", "mahogany_rich", 8.0, 4.0, 24.5, 40.0, 24.0, 29.0, solid=True)
    m.box("Back/left curve", "mahogany_rich", 1.8, 4.0, 2.2, 6.2, 22.0, 26.0, solid=True)
    m.box("Back/right curve", "mahogany_rich", 41.8, 4.0, 2.2, 46.2, 22.0, 26.0, solid=True)
    # Tufted inner wraparound velvet backrest
    m.box("Back/center tuft", "royal_violet", 8.5, 11.2, 22.2, 39.5, 23.0, 24.8, solid=True)
    m.box("Back/left tuft", "royal_violet", 6.0, 11.2, 3.0, 8.2, 21.0, 23.5, solid=True)
    m.box("Back/right tuft", "royal_violet", 39.8, 11.2, 3.0, 42.0, 21.0, 23.5, solid=True)
    # Gold crown molding & corner pillars
    m.box("Crown/rear gold", "gold_filigree", 7.5, 24.0, 24.0, 40.5, 25.8, 29.4, solid=True)
    m.box("Crown/left gold", "gold_filigree", 1.5, 22.0, 1.8, 6.6, 23.6, 26.4)
    m.box("Crown/right gold", "gold_filigree", 41.4, 22.0, 1.8, 46.5, 23.6, 26.4)
    fan(m, "Crown/vip crest", 24.0, 25.8, 25.6, 14.0, 4.8, "gold_filigree")
    for x in (14.0, 24.0, 34.0):
        m.box("Back/gold stud", "gold_filigree", x-.5, 17.5, 21.9, x+.5, 18.5, 22.4)
    # 3 comfortable seats along the curve
    m.seat(0, 0, facing="north", mount_y=11.6)
    m.seat(1, 0, facing="north", mount_y=11.6)
    m.seat(2, 0, facing="north", mount_y=11.6)
    return m


def royale_vip_table():
    """Mesa Privada VIP de Conversación (2x2x1, light=10) — clearly social, NOT a game table."""
    m = _new_decor("royale_vip_table", "Royale VIP Conversation Table", (2, 2, 1), (0, 0, 0))
    # Sculpted central column pedestal with 4 flared brass-tipped feet
    terraces(m, "Pedestal/core", 16, 16, (
        (0, 1.6, 8.5, 8.5, "ebony"),
        (1.6, 3.0, 7.0, 7.0, "gold_filigree"),
        (3.0, 9.6, 4.2, 4.2, "mahogany_rich"),
        (9.6, 11.0, 6.5, 6.5, "gold_filigree"),
    ))
    # Octagonal luxury conversation tabletop (32x32 voxel span)
    m.box("Top/oct x", "mahogany_rich", 1.5, 11.0, 6.0, 30.5, 12.6, 26.0, solid=True)
    m.box("Top/oct z", "mahogany_rich", 6.0, 11.0, 1.5, 26.0, 12.6, 30.5, solid=True)
    m.box("Top/oct mid", "mahogany_rich", 3.5, 11.0, 3.5, 28.5, 12.6, 28.5, solid=True)
    m.box("Top/gold bevel x", "gold_filigree", 2.2, 12.6, 6.5, 29.8, 13.3, 25.5)
    m.box("Top/gold bevel z", "gold_filigree", 6.5, 12.6, 2.2, 25.5, 13.3, 29.8)
    m.box("Top/inlay cloth", "mark_ie_vip_table_top", 4.5, 13.2, 4.5, 27.5, 13.8, 27.5, solid=True)
    # Warm centerpiece lantern on brass salver
    m.box("Center/salver", "gold_filigree", 13.0, 13.8, 13.0, 19.0, 14.3, 19.0)
    m.box("Center/glow", "amber", 13.8, 14.3, 13.8, 18.2, 15.5, 18.2)
    m.box("Center/cap", "gold_filigree", 13.5, 15.5, 13.5, 18.5, 16.0, 18.5)
    m.anchor("light", 16, 15, 16)
    return m


def royale_vip_standard():
    """Estandarte de Pie Royale (1x1x3) — standing brass & velvet banner standard."""
    m = _new_decor("royale_vip_standard", "Royale Standing Banner", (1, 1, 3), (0, 0, 0))
    terraces(m, "Standard/plinth", 8, 8, (
        (0, 1.8, 5.2, 5.2, "ebony"),
        (1.8, 3.4, 4.2, 4.2, "gold_filigree"),
        (3.4, 5.0, 3.2, 3.2, "league_ceramic"),
    ))
    m.box("Standard/pole", "gold_filigree", 7.1, 5.0, 7.8, 8.9, 43.0, 9.6, solid=True)
    m.box("Standard/crossbar", "gold_filigree", 1.2, 40.5, 7.2, 14.8, 42.2, 9.2, solid=True)
    for ex in (1.0, 15.0):
        m.box("Standard/bar finial", "gold_filigree", ex-.9, 40.2, 7.0, ex+.9, 42.5, 9.4)
    m.box("Standard/crown apex", "gold_filigree", 6.4, 43.0, 7.4, 9.6, 46.8, 10.0)
    # Richly embroidered hanging banner cloth
    m.box("Banner/cloth", "mark_ie_vip_standard", 2.2, 12.0, 6.4, 13.8, 40.5, 7.4, solid=True)
    return m


# --- C4. EXPOSITORES Y COLECCIONES (3) ---

def royale_trophy_vitrine():
    """Vitrina Vertical de Trofeo Royale (1x1x3, cutout glass, light=10)."""
    m = _new_decor("royale_trophy_vitrine", "Royale Trophy Vitrine", (1, 1, 3), (0, 0, 0))
    # Pedestal base (y=0..16)
    terraces(m, "Base/plinth", 8, 8, (
        (0, 2.0, 6.8, 6.8, "ebony"),
        (2.0, 3.4, 6.2, 6.2, "gold_filigree"),
        (3.4, 13.4, 5.6, 5.6, "mahogany_rich"),
        (13.4, 14.8, 6.4, 6.4, "gold_filigree"),
        (14.8, 16.0, 5.8, 5.8, "league_ceramic"),
    ))
    # Crimson velvet cushion inside glass case
    m.box("Trophy/cushion", "crimson_velvet", 4.6, 16.0, 4.6, 11.4, 17.6, 11.4, solid=True)
    # Sculpted Golden Championship Cup (y=17.6..33.5)
    m.box("Trophy/cup foot", "gold_filigree", 5.8, 17.6, 5.8, 10.2, 19.2, 10.2)
    m.box("Trophy/cup stem", "brass", 7.0, 19.2, 7.0, 9.0, 23.0, 9.0)
    m.box("Trophy/cup bowl", "gold_filigree", 5.2, 23.0, 5.2, 10.8, 30.2, 10.8)
    m.box("Trophy/cup rim", "amber", 4.8, 29.8, 4.8, 11.2, 31.2, 11.2)
    # Twin handles
    for hx0, hx1 in ((3.6, 5.2), (10.8, 12.4)):
        m.box("Trophy/handle", "gold_filigree", hx0, 25.0, 7.2, hx1, 29.4, 8.8)
    # Glass vitrine corner posts & crystal panels (y=16..39)
    for cx in (2.2, 13.8):
        for cz in (2.2, 13.8):
            m.box("Case/corner post", "gold_filigree", cx-.6, 16.0, cz-.6, cx+.6, 39.0, cz+.6, solid=True)
    m.box("Case/glass front", "glass", 2.8, 16.2, 2.0, 13.2, 38.8, 2.5)
    m.box("Case/glass back", "glass", 2.8, 16.2, 13.5, 13.2, 38.8, 14.0)
    m.box("Case/glass left", "glass", 2.0, 16.2, 2.8, 2.5, 38.8, 13.2)
    m.box("Case/glass right", "glass", 13.5, 16.2, 2.8, 14.0, 38.8, 13.2)
    # Illuminated canopy crown (y=39..45)
    m.box("Canopy/light panel", "opal", 3.6, 38.4, 3.6, 12.4, 39.4, 12.4)
    m.box("Canopy/cornice", "mahogany_rich", 1.4, 39.0, 1.4, 14.6, 41.6, 14.6, solid=True)
    m.box("Canopy/gold cap", "gold_filigree", 2.4, 41.6, 2.4, 13.6, 43.2, 13.6)
    m.box("Canopy/finial", "gold_filigree", 6.2, 43.2, 6.2, 9.8, 45.2, 9.8)
    m.anchor("light", 8, 36, 8)
    return m


def royale_trophy_shelf():
    """Estantería de Trofeos y Curiosidades (2x1x3, light=6)."""
    m = _new_decor("royale_trophy_shelf", "Royale Trophy Bookcase", (2, 1, 3), (0, 0, 0))
    # Cabinet plinth & side stiles
    m.box("Case/plinth", "ebony", 0.8, 0, 2.0, 31.2, 3.0, 14.8, solid=True)
    m.box("Case/gold base", "gold_filigree", 1.2, 3.0, 2.4, 30.8, 4.0, 14.4)
    m.box("Case/back", "mahogany_rich", 1.6, 4.0, 12.0, 30.4, 42.0, 14.8, solid=True)
    for sx0, sx1 in ((1.2, 3.6), (28.4, 30.8)):
        m.box("Case/stile", "mahogany_rich", sx0, 4.0, 2.6, sx1, 42.0, 14.6, solid=True)
        m.box("Case/gold trim", "gold_filigree", sx0+.5, 4.0, 2.2, sx1-.5, 42.0, 2.7)
    # 3 display shelves
    for sy in (14.0, 26.0, 38.0):
        m.box("Case/shelf", "mahogany_rich", 3.4, sy, 3.2, 28.6, sy+1.6, 12.2, solid=True)
        m.box("Case/shelf trim", "gold_filigree", 3.4, sy+.2, 2.8, 28.6, sy+1.2, 3.4)
    # Lower shelf: crimson & royal violet luxury bound ledgers
    book_cols = ("crimson_velvet", "royal_violet", "ebony", "crimson_lacquer", "lapis", "gold_filigree")
    for idx in range(10):
        bx = 4.5 + idx * 2.3
        bh = 7.2 + (idx % 3) * 1.1
        m.box("Decor/book", book_cols[idx % len(book_cols)], bx, 4.0, 5.2, bx+1.8, 4.0+bh, 11.4)
    # Middle shelf: 2 miniature golden cups + glowing mineral crystal
    for tx in (8.5, 23.5):
        m.box("Decor/mini cup base", "gold_filigree", tx-1.6, 15.6, 6.2, tx+1.6, 17.2, 9.4)
        m.box("Decor/mini cup body", "gold_filigree", tx-2.0, 17.2, 6.0, tx+2.0, 22.4, 9.6)
    m.box("Decor/geode", "crystal_astral_glow", 14.2, 15.6, 6.0, 17.8, 21.8, 9.8)
    # Upper shelf: grand central championship cup flanked by glowing orbs
    m.box("Decor/top cup base", "gold_filigree", 13.4, 27.6, 5.6, 18.6, 29.6, 10.6)
    m.box("Decor/top cup bowl", "gold_filigree", 12.6, 29.6, 5.4, 19.4, 35.8, 10.8)
    m.box("Decor/orb left", "crystal_flame_glow", 6.2, 27.6, 6.4, 9.4, 31.2, 9.6)
    m.box("Decor/orb right", "crystal_tide_glow", 22.6, 27.6, 6.4, 25.8, 31.2, 9.6)
    # Arched gilded crown cornice
    m.box("Crown/cornice", "mahogany_rich", 0.6, 41.6, 2.0, 31.4, 44.2, 15.0, solid=True)
    m.box("Crown/arch", "gold_filigree", 5.0, 44.2, 2.8, 27.0, 46.8, 14.0)
    m.box("Crown/crest", "crimson_lacquer", 12.0, 45.2, 2.4, 20.0, 47.6, 13.6)
    m.anchor("light", 16, 32, 6)
    return m


def royale_medal_display():
    """Panel Ornamental de Medallas Royale (2x1x2)."""
    m = _new_decor("royale_medal_display", "Royale Medal Display", (2, 1, 2), (0, 0, 0))
    # Pedestal console base
    m.box("Base/plinth", "ebony", 2.0, 0, 4.0, 30.0, 2.2, 14.8, solid=True)
    m.box("Base/body", "mahogany_rich", 3.0, 2.2, 5.0, 29.0, 9.5, 14.6, solid=True)
    m.box("Base/gold sill", "gold_filigree", 1.8, 9.5, 3.8, 30.2, 11.2, 14.8, solid=True)
    # Framed shadow-box display housing
    m.box("Board/cabinet", "mahogany_rich", 2.0, 11.2, 6.5, 30.0, 29.0, 14.8, solid=True)
    m.box("Board/gold frame", "gold_filigree", 1.6, 11.5, 5.8, 30.4, 28.8, 7.0)
    m.box("Board/medal panel", "mark_ie_medal_board", 3.0, 12.8, 5.4, 29.0, 27.4, 6.1)
    # Crown crest above
    m.box("Crown/bar", "gold_filigree", 5.0, 29.0, 6.0, 27.0, 31.2, 14.2)
    m.box("Crown/jewel", "royal_violet", 13.0, 29.6, 5.6, 19.0, 31.8, 6.6)
    return m


# --- C5. ESCULTURAS ORIGINALES ELEMENTALES (4, abstract, ZERO living creatures) ---

def _sculpture_pedestal(m):
    terraces(m, "Pedestal/plinth", 8, 8, (
        (0, 1.8, 6.6, 6.6, "ebony"),
        (1.8, 3.4, 5.8, 5.8, "gold_filigree"),
        (3.4, 10.6, 4.8, 4.8, "league_ceramic"),
        (10.6, 12.0, 5.8, 5.8, "gold_filigree"),
        (12.0, 13.6, 5.2, 5.2, "ebony"),
    ))
    m.box("Pedestal/emblem", "mark_v4_crest", 5.4, 4.8, 2.9, 10.6, 9.4, 3.4)


def royale_sculpture_flame():
    """Escultura Elemental: Llama (1x1x2, light=12, animated glow)."""
    m = _new_decor("royale_sculpture_flame", "Elemental Sculpture: Flame", (1, 1, 2), (0, 0, 0))
    _sculpture_pedestal(m)
    # Abstract spiraling molten flame spire in stepped voxel ribbons
    m.box("Flame/hearth", "gold_filigree", 4.6, 13.6, 4.6, 11.4, 15.2, 11.4, solid=True)
    m.box("Flame/core lower", "crystal_flame_glow", 5.2, 15.2, 5.2, 10.8, 21.0, 10.8, solid=True)
    m.box("Flame/spiral w", "crystal_flame_glow", 3.4, 16.5, 6.0, 6.0, 24.5, 10.2)
    m.box("Flame/spiral e", "amber_enamel", 10.0, 18.0, 5.6, 12.6, 25.5, 9.8)
    m.box("Flame/core mid", "crystal_flame_glow", 5.8, 21.0, 5.8, 10.2, 27.5, 10.2, solid=True)
    m.box("Flame/crest tongue", "amber", 6.8, 27.5, 6.8, 9.2, 31.2, 9.2)
    m.box("Flame/ribbon gold", "gold_filigree", 4.2, 22.0, 4.2, 11.8, 23.0, 5.2)
    for x, y, width in ((4.6, 19.2, 2.6), (5.7, 21.3, 2.2), (6.8, 23.4, 1.8), (7.8, 25.3, 1.2)):
        m.box("Flame/faceted rising ribbon", "crystal_flame_glow", x, y, 4.7, x+width, y+2.1, 6.0)
    m.box("Flame/ribbon gleam", "amber", 8.8, 26.9, 5.1, 9.6, 28.5, 6.8)
    m.anchor("light", 8, 24, 8)
    return m


def royale_sculpture_tide():
    """Escultura Elemental: Marea (1x1x2, light=10, animated glow)."""
    m = _new_decor("royale_sculpture_tide", "Elemental Sculpture: Tide", (1, 1, 2), (0, 0, 0))
    _sculpture_pedestal(m)
    # Abstract curling ocean wave crest in luminous sapphire & aqua crystal
    m.box("Tide/basin", "lapis", 4.2, 13.6, 4.2, 11.8, 15.6, 11.8, solid=True)
    m.box("Tide/wave base", "crystal_tide_glow", 4.8, 15.6, 5.0, 11.2, 19.6, 11.2, solid=True)
    m.box("Tide/sweep rise", "crystal_tide_glow", 8.0, 19.6, 5.5, 12.2, 26.8, 10.5, solid=True)
    m.box("Tide/crest arch", "crystal_tide_glow", 4.6, 25.2, 5.8, 11.6, 29.2, 10.2)
    m.box("Tide/crest tip", "ore_crystal", 3.4, 22.8, 6.4, 6.2, 26.4, 9.6)
    m.box("Tide/gold ring", "gold_filigree", 4.6, 19.0, 4.6, 7.6, 20.2, 7.6)
    for x, y, width in ((9.8, 27.65, 2.7), (7.5, 28.65, 3.5), (5.45, 27.9, 2.3), (4.1, 26.4, 1.8)):
        m.box("Tide/crested foam", "ore_crystal", x, y, 4.85, x+width, y+1.05, 6.15)
    m.box("Tide/foam drop", "opal", 3.85, 25.9, 5.85, 4.75, 27.05, 7.30)
    m.anchor("light", 8, 24, 8)
    return m


def royale_sculpture_astral():
    """Escultura Elemental: Energía Astral (1x1x2, light=12, animated glow — replaces incubator)."""
    m = _new_decor("royale_sculpture_astral", "Elemental Sculpture: Astral Prism", (1, 1, 2), (0, 0, 0))
    _sculpture_pedestal(m)
    # Gilded brass astrolabe cradle framing a radiant crystal amethyst prism cluster
    m.box("Astral/ring base", "gold_filigree", 4.4, 13.6, 4.4, 11.6, 15.0, 11.6, solid=True)
    for ax in (3.2, 12.8):
        m.box("Astral/arc post", "gold_filigree", ax-.6, 15.0, 7.2, ax+.6, 28.5, 8.8)
    m.box("Astral/arc top", "gold_filigree", 3.2, 28.0, 7.2, 12.8, 29.4, 8.8)
    m.box("Astral/center prism", "crystal_astral_glow", 6.0, 16.5, 6.0, 10.0, 27.2, 10.0, solid=True)
    m.box("Astral/shard w", "psychic_glow", 4.2, 17.5, 6.4, 6.2, 23.8, 9.6)
    m.box("Astral/shard e", "magenta_glow", 9.8, 18.2, 6.4, 11.8, 24.4, 9.6)
    m.box("Astral/apex star", "opal", 7.0, 29.4, 7.0, 9.0, 31.4, 9.0)
    for x in (4.4, 11.6):
        m.box("Astral/astrolabe crossbar", "amber_enamel", x-1.2, 23.9, 6.82, x+1.2, 24.7, 9.18)
    m.box("Astral/prism chamfer", "psychic_glow", 6.85, 26.8, 6.85, 9.15, 28.35, 9.15)
    m.box("Astral/prism caustic", "opal", 7.65, 18.0, 5.55, 8.35, 26.45, 6.0)
    m.anchor("light", 8, 23, 8)
    return m


def royale_sculpture_nature():
    """Escultura Elemental: Naturaleza (1x1x2, light=8, animated glow)."""
    m = _new_decor("royale_sculpture_nature", "Elemental Sculpture: Nature", (1, 1, 2), (0, 0, 0))
    _sculpture_pedestal(m)
    # Abstract intertwined botanical emerald spire & golden leaf blades
    m.box("Nature/ring", "gold_filigree", 4.8, 13.6, 4.8, 11.2, 15.0, 11.2, solid=True)
    m.box("Nature/trunk", "mahogany_rich", 6.4, 15.0, 6.4, 9.6, 25.0, 9.6, solid=True)
    m.box("Nature/leaf low w", "crystal_nature_glow", 3.4, 16.8, 5.8, 7.0, 21.8, 10.2)
    m.box("Nature/leaf mid e", "crystal_nature_glow", 9.0, 20.0, 5.8, 12.6, 26.2, 10.2)
    m.box("Nature/leaf high", "crystal_nature_glow", 5.6, 24.8, 5.6, 10.4, 30.8, 10.4)
    m.box("Nature/gold bud", "gold_filigree", 6.8, 29.6, 6.8, 9.2, 31.6, 9.2)
    for x, y, z in ((3.0, 18.6, 6.85), (4.4, 20.15, 5.2), (10.6, 23.25, 5.4), (7.2, 26.4, 5.15)):
        m.box("Nature/polished leaf", "crystal_nature_glow", x, y, z, x+1.5, y+1.2, z+1.85)
    m.box("Nature/new growth", "opal", 8.55, 29.7, 5.15, 9.35, 30.45, 6.8)
    m.anchor("light", 8, 24, 8)
    return m


# --- C6. VEGETACIÓN ORNAMENTAL (3) ---

def royale_blossom_tree():
    """Árbol Ornamental de Interior — Cerezo Royale (1x1x3, light=6)."""
    m = _new_decor("royale_blossom_tree", "Royale Blossom Indoor Tree", (1, 1, 3), (0, 0, 0))
    # Luxury marble & brushed-gold illuminated square planter box
    m.box("Planter/base", "ebony", 2.0, 0, 2.0, 14.0, 1.8, 14.0, solid=True)
    m.box("Planter/body", "league_ceramic", 2.4, 1.8, 2.4, 13.6, 11.4, 13.6, solid=True)
    for cx in (2.2, 13.8):
        for cz in (2.2, 13.8):
            m.box("Planter/corner gold", "gold_filigree", cx-.8, 1.8, cz-.8, cx+.8, 12.4, cz+.8)
    m.box("Planter/glow strip", "amber", 5.0, 5.0, 2.2, 11.0, 8.2, 13.8)
    m.box("Planter/glow strip x", "amber", 2.2, 5.0, 5.0, 13.8, 8.2, 11.0)
    m.box("Planter/lip", "gold_filigree", 1.8, 11.4, 1.8, 14.2, 12.8, 14.2, solid=True)
    m.box("Planter/moss", "foliage_deep", 3.0, 12.4, 3.0, 13.0, 13.4, 13.0)
    # Sculpted curved dark trunk & branching limbs
    m.box("Tree/trunk lower", "mahogany_rich", 6.2, 13.0, 6.2, 9.8, 23.0, 9.8, solid=True)
    m.box("Tree/trunk bend", "mahogany_rich", 5.6, 22.0, 6.0, 9.4, 29.0, 9.6, solid=True)
    m.box("Tree/branch e", "mahogany_rich", 8.4, 26.0, 6.8, 12.2, 30.5, 9.2)
    m.box("Tree/branch w", "mahogany_rich", 3.8, 27.0, 6.8, 7.6, 31.2, 9.2)
    # Lush layered cherry blossom canopy (pink + soft light pink + emerald underside)
    m.box("Canopy/base", "blossom_pink", 1.2, 29.0, 1.8, 14.8, 36.5, 14.2, solid=True)
    m.box("Canopy/cross", "blossom_pink", 2.0, 30.5, 0.8, 14.0, 38.0, 15.2)
    m.box("Canopy/mid light", "blossom_light", 2.6, 35.5, 2.6, 13.4, 42.5, 13.4, solid=True)
    m.box("Canopy/crown", "blossom_pink", 4.0, 41.5, 4.0, 12.0, 46.2, 12.0)
    m.box("Canopy/accent e", "blossom_light", 11.5, 33.0, 4.5, 15.6, 39.0, 11.5)
    m.box("Canopy/accent w", "blossom_light", 0.4, 32.0, 4.5, 4.5, 38.5, 11.5)
    m.anchor("light", 8, 8, 8)
    return m


def royale_planter_bench():
    """Jardinera con Asiento Integrado (2x1x2, sittable x2) — Sheet 2 inspiration!"""
    m = _new_decor("royale_planter_bench", "Royale Planter Bench", (2, 1, 2), (0, 0, 0))
    # Marble & gold flanking planter end piers
    for px0, px1 in ((0.6, 6.4), (25.6, 31.4)):
        m.box("Pier/base", "ebony", px0, 0, 1.8, px1, 1.6, 14.8, solid=True)
        m.box("Pier/marble", "league_ceramic", px0+.3, 1.6, 2.2, px1-.3, 13.0, 14.4, solid=True)
        m.box("Pier/gold cap", "gold_filigree", px0, 13.0, 1.8, px1, 14.4, 14.8, solid=True)
    # Crimson velvet cushioned bench spanning the front between piers
    m.box("Bench/frame", "mahogany_rich", 6.2, 4.0, 2.4, 25.8, 7.6, 11.8, solid=True)
    m.box("Bench/gold rail", "gold_filigree", 6.2, 7.6, 2.2, 25.8, 8.4, 12.0)
    m.box("Bench/cushion", "crimson_velvet", 6.4, 8.4, 2.6, 25.6, 11.8, 11.4, solid=True)
    # Rear raised planter trough & lush flowering foliage hedge backing
    m.box("Planter/rear box", "league_ceramic", 5.8, 1.6, 10.6, 26.2, 14.0, 14.8, solid=True)
    m.box("Planter/rear rim", "gold_filigree", 5.6, 14.0, 10.2, 26.4, 15.2, 15.0)
    m.box("Foliage/hedge low", "foliage_deep", 2.0, 14.4, 10.2, 30.0, 21.8, 14.8, solid=True)
    m.box("Foliage/hedge top", "foliage_emerald", 1.4, 21.0, 9.8, 30.6, 27.6, 15.0)
    for fx in (5.0, 12.0, 19.5, 26.5):
        m.box("Foliage/blossom", "blossom_pink", fx-1.4, 18.0 + (int(fx)%3)*2, 9.4, fx+1.4, 20.6 + (int(fx)%3)*2, 11.0)
    m.seat(0, 0, facing="north", mount_y=11.8)
    m.seat(1, 0, facing="north", mount_y=11.8)
    return m


def royale_planter_divider():
    """Separador Vegetal Ornamental (2x1x2) — Sheet 5 planter + brass trellis vines!"""
    m = _new_decor("royale_planter_divider", "Royale Botanical Trellis Divider", (2, 1, 2), (0, 0, 0))
    # Walnut & brass planter trough
    m.box("Trough/base", "ebony", 1.0, 0, 3.0, 31.0, 2.0, 13.0, solid=True)
    m.box("Trough/body", "mahogany_rich", 1.6, 2.0, 3.6, 30.4, 10.5, 12.4, solid=True)
    m.box("Trough/gold rim", "gold_filigree", 1.0, 10.5, 3.0, 31.0, 11.8, 13.0, solid=True)
    # Brass trellis frame & vertical lattice
    for px in (2.4, 29.6):
        m.box("Trellis/post", "mahogany_rich", px-1.2, 11.8, 6.4, px+1.2, 30.4, 9.6, solid=True)
        m.box("Trellis/finial", "gold_filigree", px-1.5, 30.4, 6.1, px+1.5, 31.8, 9.9)
    m.box("Trellis/top bar", "gold_filigree", 2.4, 28.8, 6.8, 29.6, 30.4, 9.2, solid=True)
    for lx in (6.5, 11.2, 16.0, 20.8, 25.5):
        m.box("Trellis/bar", "gold_filigree", lx-.4, 11.8, 7.5, lx+.4, 29.0, 8.5)
    for ly in (16.5, 22.5):
        m.box("Trellis/cross", "gold_filigree", 3.6, ly-.4, 7.5, 28.4, ly+.4, 8.5)
    # Lush cascading emerald vines & violet/pink flowers
    m.box("Vines/bed", "foliage_deep", 3.0, 11.8, 4.4, 29.0, 15.6, 11.6, solid=True)
    m.box("Vines/climb w", "foliage_emerald", 4.5, 15.0, 6.2, 14.0, 27.8, 9.8)
    m.box("Vines/climb e", "foliage_emerald", 17.5, 15.0, 6.2, 27.5, 26.8, 9.8)
    m.box("Vines/arch top", "foliage_emerald", 9.0, 24.0, 6.4, 23.0, 29.2, 9.6)
    for fx, fy in ((7.0, 14.5), (14.5, 14.2), (22.5, 14.5), (10.5, 21.0), (20.5, 22.5), (16.0, 26.5)):
        m.box("Vines/blossom", "blossom_pink" if fy > 18 else "royal_violet", fx-1.2, fy-1.0, 5.6, fx+1.2, fy+1.2, 10.4)
    return m


# --- C7. ILUMINACIÓN (3) ---

def royale_grand_chandelier():
    """Gran Araña de Cristal Royale (3x3x3, light=15, animated crystal shimmer)."""
    m = _new_decor("royale_grand_chandelier", "Royale Grand Crystal Chandelier", (3, 3, 3), (1, 2, 1))
    # Ceiling rosette & suspension column in upper cell (y=32..48)
    raster_disc(m, "Top/ceiling rose", 24, 45.6, 24, 7.2, 0, 2.4, "ebony", step=1.5, solid=True)
    raster_disc(m, "Top/gold collar", 24, 43.8, 24, 5.4, 0, 1.8, "gold_filigree", step=1.5)
    m.box("Top/spine", "gold_filigree", 22.6, 25.0, 22.6, 25.4, 44.0, 25.4, solid=True)
    # 3 monumental stepped concentric crystal & gold rings!
    # Upper crown ring (radius 18)
    for x, z in ((8, 16), (8, 32), (40, 16), (40, 32), (16, 8), (32, 8), (16, 40), (32, 40)):
        ax, az = 24 + (x - 24) * 0.45, 24 + (z - 24) * 0.45
        m.box("Ring/arm", "gold_filigree", min(x, ax)-.7, 25.5, min(z, az)-.7, max(x, ax)+.7, 27.5, max(z, az)+.7)
        m.box("Ring/sconce cup", "gold_filigree", x-2.2, 24.5, z-2.2, x+2.2, 26.8, z+2.2)
        m.box("Ring/candle glow", "chandelier_crystal_glow", x-1.5, 26.8, z-1.5, x+1.5, 31.2, z+1.5)
        m.box("Ring/crystal drop", "chandelier_crystal_glow", x-1.4, 19.0, z-1.4, x+1.4, 24.5, z+1.4)
    # Upper & Mid stepped gilded drum rings
    raster_disc(m, "Tier/upper rim", 24, 24.5, 24, 15.0, 12.2, 2.6, "gold_filigree", step=2, solid=True)
    raster_disc(m, "Tier/upper crystals", 24, 18.0, 24, 13.8, 10.6, 6.5, "chandelier_crystal_glow", step=2)
    raster_disc(m, "Tier/mid rim", 24, 16.5, 24, 11.4, 8.6, 2.2, "gold_filigree", step=1.5)
    raster_disc(m, "Tier/mid crystals", 24, 10.5, 24, 9.6, 6.2, 6.0, "chandelier_crystal_glow", step=1.5)
    raster_disc(m, "Tier/lower crystals", 24, 5.2, 24, 5.8, 0, 5.4, "chandelier_crystal_glow", step=1.5)
    m.box("Tier/finial", "gold_filigree", 22.6, 1.8, 22.6, 25.4, 5.2, 25.4)
    m.anchor("light", 24, 16, 24)
    return m


def royale_wall_sconce():
    """Aplique Mural Royale (1x1x2, light=13) — dresses bare walls!"""
    m = _new_decor("royale_wall_sconce", "Royale Wall Sconce", (1, 1, 2), (0, 0, 0))
    # Backplate anchored against South wall (z=14..16), lantern projecting North (towards viewer)
    m.box("Bracket/backplate", "ebony", 5.4, 6.0, 14.4, 10.6, 23.0, 16.0, solid=True)
    m.box("Bracket/gold plaque", "gold_filigree", 6.0, 7.2, 13.8, 10.0, 21.8, 14.6)
    # Scroll cantilever arm projecting forward
    m.box("Bracket/upper arm", "gold_filigree", 6.8, 19.6, 5.6, 9.2, 21.6, 14.2, solid=True)
    m.box("Bracket/brace", "brass_dark", 7.1, 13.5, 9.8, 8.9, 19.6, 13.8)
    m.box("Bracket/chain", "brass_dark", 7.3, 16.8, 6.5, 8.7, 19.6, 7.9)
    # Suspended hexagonal-style warm glowing lantern
    lantern(m, "Lantern/housing", 8.0, 6.8, 7.2, 5.6, 10.2, "amber")
    m.box("Lantern/finial", "gold_filigree", 7.1, 4.8, 6.3, 8.9, 6.8, 8.1)
    m.anchor("light", 8, 12, 7)
    return m


def royale_elemental_lamp():
    """Columna Luminosa Elemental (1x1x3, light=14, animated crystal cap) — Sheet 5 inspiration!"""
    m = _new_decor("royale_elemental_lamp", "Royale Elemental Pillar Lamp", (1, 1, 3), (0, 0, 0))
    terraces(m, "Pillar/base", 8, 8, (
        (0, 2.0, 5.8, 5.8, "ebony"),
        (2.0, 4.0, 4.8, 4.8, "gold_filigree"),
        (4.0, 30.0, 3.0, 3.0, "mahogany_rich"),
        (30.0, 32.4, 4.4, 4.4, "gold_filigree"),
    ))
    # Hanging embroidered crimson/violet crest strips on front & back
    m.box("Pillar/banner f", "crimson_velvet", 5.8, 12.0, 4.5, 10.2, 28.0, 5.2)
    m.box("Pillar/banner b", "crimson_velvet", 5.8, 12.0, 10.8, 10.2, 28.0, 11.5)
    m.box("Pillar/emblem", "gold_filigree", 6.6, 18.0, 4.2, 9.4, 21.5, 4.7)
    # Radiant glowing crystal lantern crown (y=32.4..45.0)
    m.box("Crown/crystal", "chandelier_crystal_glow", 4.2, 32.4, 4.2, 11.8, 42.4, 11.8, solid=True)
    for cx in (4.0, 12.0):
        for cz in (4.0, 12.0):
            m.box("Crown/rib", "gold_filigree", cx-.55, 32.4, cz-.55, cx+.55, 43.0, cz+.55)
    m.box("Crown/cap", "gold_filigree", 3.6, 42.4, 3.6, 12.4, 44.0, 12.4, solid=True)
    m.box("Crown/spire", "gold_filigree", 6.2, 44.0, 6.2, 9.8, 46.8, 9.8)
    m.anchor("light", 8, 38, 8)
    return m


# --- C8. BAR Y ZONAS SOCIALES (2) ---

def royale_bar_backbar():
    """Estantería Posterior de Bar Royale (2x1x3, light=11) — replaces vanilla bookshelves behind Bar!"""
    m = _new_decor("royale_bar_backbar", "Royale Bar Back-Shelf", (2, 1, 3), (0, 0, 0))
    # Lower bar cabinet (y=0..16)
    m.box("Cabinet/kick", "ebony", 0.4, 0, 2.0, 31.6, 2.0, 15.6, solid=True)
    m.box("Cabinet/body", "mahogany_rich", 0.6, 2.0, 2.4, 31.4, 14.5, 15.4, solid=True)
    m.box("Cabinet/counter", "league_ceramic", 0.2, 14.5, 1.8, 31.8, 16.0, 15.6, solid=True)
    for px0, px1 in ((3.0, 14.2), (17.8, 29.0)):
        panel(m, "Cabinet/door", px0, px1, 3.5, 13.0, 2.5, "mahogany_rich", "gold_filigree")
    # Upper illuminated bottle showcase (y=16..45)
    m.box("Upper/backwall", "ebony", 1.0, 16.0, 11.4, 31.0, 44.0, 15.4, solid=True)
    for sx0, sx1 in ((0.6, 3.0), (15.0, 17.0), (29.0, 31.4)):
        m.box("Upper/pilaster", "mahogany_rich", sx0, 16.0, 4.0, sx1, 44.0, 15.4, solid=True)
        m.box("Upper/gold rib", "gold_filigree", sx0+.4, 16.0, 3.6, sx1-.4, 44.0, 4.2)
    # Illuminated backlit bottle mosaic panels + 3D ornamental crystal bottles!
    m.box("Upper/bottle art", "mark_ie_bar_bottles", 3.0, 17.5, 10.8, 29.0, 41.5, 11.5)
    for sy in (24.5, 33.5):
        m.box("Upper/shelf", "gold_filigree", 3.0, sy, 5.2, 29.0, sy+1.2, 11.2, solid=True)
    # 3D sculpted glowing decorative bottles sitting on the shelves
    bottle_mats = ("crystal_flame_glow", "crystal_nature_glow", "crystal_astral_glow", "crystal_tide_glow")
    for idx, bx in enumerate((6.0, 11.0, 21.0, 26.0)):
        m.box("Bottles/body low", bottle_mats[idx], bx-1.1, 16.0, 6.6, bx+1.1, 21.8, 8.8)
        m.box("Bottles/neck low", "gold_filigree", bx-.55, 21.8, 7.1, bx+.55, 23.4, 8.3)
        m.box("Bottles/body mid", bottle_mats[(idx+2)%4], bx-1.1, 25.7, 6.6, bx+1.1, 31.2, 8.8)
        m.box("Bottles/neck mid", "gold_filigree", bx-.55, 31.2, 7.1, bx+.55, 32.8, 8.3)
    # Crown valance with warm under-light
    m.box("Crown/light bar", "amber", 3.0, 41.8, 5.0, 29.0, 43.2, 9.6)
    m.box("Crown/entablature", "mahogany_rich", 0.2, 43.2, 2.8, 31.8, 46.2, 15.6, solid=True)
    m.box("Crown/gold cap", "gold_filigree", 0.6, 46.2, 3.2, 31.4, 47.6, 15.2)
    m.anchor("light", 16, 40, 6)
    return m


def royale_bar_high_table():
    """Mesa Alta de Bar Royale (1x1x2) — tall cocktail standing table with tray & goblets."""
    m = _new_decor("royale_bar_high_table", "Royale Bar High Table", (1, 1, 2), (0, 0, 0))
    terraces(m, "Stand/pedestal", 8, 8, (
        (0, 1.4, 5.4, 5.4, "ebony"),
        (1.4, 2.8, 4.4, 4.4, "gold_filigree"),
        (2.8, 17.5, 1.6, 1.6, "mahogany_rich"),
        (17.5, 19.0, 3.4, 3.4, "gold_filigree"),
    ))
    # Brass circular footrest ring
    frame(m, "Stand/footrest", "gold_filigree", 3.4, 5.4, 3.4, 12.6, 12.6, 1.0, 0.9)
    # Elevated cocktail tabletop (y=19..21.2)
    m.box("Top/walnut x", "mahogany_rich", 0.8, 19.0, 2.8, 15.2, 20.4, 13.2, solid=True)
    m.box("Top/walnut z", "mahogany_rich", 2.8, 19.0, 0.8, 13.2, 20.4, 15.2, solid=True)
    m.box("Top/gold rim", "gold_filigree", 1.6, 20.4, 1.6, 14.4, 21.0, 14.4)
    m.box("Top/marble", "league_ceramic", 2.4, 21.0, 2.4, 13.6, 21.5, 13.6, solid=True)
    # Ornamental serving tray & 2 decorative crystal goblets (no consumable mechanics)
    m.box("Decor/tray", "gold_filigree", 4.4, 21.5, 4.4, 11.6, 22.0, 11.6)
    for gx, gz, gmat in ((6.2, 7.6, "crystal_flame_glow"), (9.8, 8.4, "crystal_astral_glow")):
        m.box("Decor/goblet foot", "gold_filigree", gx-.8, 22.0, gz-.8, gx+.8, 22.6, gz+.8)
        m.box("Decor/goblet stem", "gold_filigree", gx-.3, 22.6, gz-.3, gx+.3, 24.4, gz+.3)
        m.box("Decor/goblet cup", gmat, gx-.95, 24.4, gz-.95, gx+.95, 26.6, gz+.95)
    return m


# --- C9. DECORACIÓN ARQUITECTÓNICA (2) ---

def royale_wall_banner():
    """Tapiz Mural Royale (1x1x2) — dresses upper walls cleanly!"""
    m = _new_decor("royale_wall_banner", "Royale Wall Tapestry Banner", (1, 1, 2), (0, 0, 0))
    # Mounted against South wall (z=14..16), facing North
    m.box("Mount/rod", "gold_filigree", 1.0, 28.4, 13.4, 15.0, 30.2, 15.4, solid=True)
    for ex in (0.8, 15.2):
        m.box("Mount/finial", "gold_filigree", ex-.8, 28.0, 13.0, ex+.8, 30.6, 15.6)
    m.box("Mount/bracket l", "ebony", 2.6, 27.6, 14.8, 4.2, 31.0, 16.0)
    m.box("Mount/bracket r", "ebony", 11.8, 27.6, 14.8, 13.4, 31.0, 16.0)
    m.box("Tapestry/cloth", "mark_ie_wall_banner", 2.0, 2.0, 13.6, 14.0, 28.6, 14.8, solid=True)
    return m


def royale_accent_fountain():
    """Fuente Ornamental de Salón (2x2x2, light=10, animated water) — auxiliary lounge fountain."""
    m = _new_decor("royale_accent_fountain", "Royale Accent Fountain", (2, 2, 2), (0, 0, 0))
    # Octagonal stepped marble & brushed-gold basin
    m.box("Basin/plinth x", "ebony", 1.0, 0, 5.0, 31.0, 2.0, 27.0, solid=True)
    m.box("Basin/plinth z", "ebony", 5.0, 0, 1.0, 27.0, 2.0, 31.0, solid=True)
    m.box("Basin/plinth mid", "ebony", 3.0, 0, 3.0, 29.0, 2.0, 29.0, solid=True)
    frame(m, "Basin/curb marble", "league_ceramic", 2.0, 2.0, 2.0, 30.0, 30.0, 3.0, 6.2)
    frame(m, "Basin/curb gold", "gold_filigree", 1.8, 8.2, 1.8, 30.2, 30.2, 3.2, 1.2)
    # Glowing animated water pool
    m.box("Water/pool", "fountain_water_glow", 4.8, 2.2, 4.8, 27.2, 7.6, 27.2, solid=True)
    # Central tiered fountain spout & luminous crystal finial
    terraces(m, "Spout/tier", 16, 16, (
        (2.0, 13.0, 4.2, 4.2, "league_ceramic"),
        (13.0, 14.6, 5.6, 5.6, "gold_filigree"),
        (14.6, 18.0, 5.0, 5.0, "league_ceramic"),
        (18.0, 19.4, 3.2, 3.2, "gold_filigree"),
    ))
    m.box("Spout/upper water", "fountain_water_glow", 11.8, 17.2, 11.8, 20.2, 18.6, 20.2)
    # Four cascading water curtains
    for fx, fz in ((16, 11.2), (16, 20.8), (11.2, 16), (20.8, 16)):
        m.box("Water/cascade", "fountain_water_glow", fx-1.2, 7.6, fz-1.2, fx+1.2, 17.6, fz+1.2)
    # Crowning astral crystal prism
    m.box("Spout/crystal", "crystal_astral_glow", 13.8, 19.4, 13.8, 18.2, 28.6, 18.2, solid=True)
    m.box("Spout/crystal side1", "crystal_tide_glow", 12.2, 19.4, 14.4, 14.2, 24.8, 17.6)
    m.box("Spout/crystal side2", "crystal_tide_glow", 17.8, 19.4, 14.4, 19.8, 24.8, 17.6)
    m.anchor("light", 16, 22, 16)
    return m


# --- C10. PIEZAS EXCLUSIVAS DE CASINOMON ROYALE (2) ---

def royale_grand_clock():
    """Reloj Monumental Royale (1x1x3, cutout glass, light=8)."""
    m = _new_decor("royale_grand_clock", "Royale Monumental Clock", (1, 1, 3), (0, 0, 0))
    # Stepped base plinth
    terraces(m, "Clock/base", 8, 8, (
        (0, 2.2, 6.4, 5.8, "ebony"),
        (2.2, 3.8, 5.6, 5.2, "gold_filigree"),
        (3.8, 12.0, 5.0, 4.6, "mahogany_rich"),
        (12.0, 13.4, 5.6, 5.0, "gold_filigree"),
    ))
    # Tall pendulum trunk with cutout glass front & golden swinging-look bob
    m.box("Clock/trunk back", "mahogany_rich", 3.6, 13.4, 8.8, 12.4, 30.0, 12.4, solid=True)
    for sx0, sx1 in ((3.6, 5.2), (10.8, 12.4)):
        m.box("Clock/trunk side", "mahogany_rich", sx0, 13.4, 4.0, sx1, 30.0, 9.2, solid=True)
    m.box("Clock/pendulum rod", "gold_filigree", 7.6, 17.5, 6.4, 8.4, 29.0, 7.2)
    m.box("Clock/pendulum bob", "gold_filigree", 6.2, 15.2, 6.0, 9.8, 18.4, 7.6)
    m.box("Clock/glass door", "glass", 5.2, 13.8, 4.2, 10.8, 29.6, 4.6)
    # Illuminated Art Déco dial hood (y=30..42)
    m.box("Hood/box", "mahogany_rich", 2.4, 30.0, 3.4, 13.6, 41.6, 12.8, solid=True)
    m.box("Hood/gold bezel", "gold_filigree", 2.0, 30.2, 2.8, 14.0, 41.2, 4.0)
    m.box("Hood/clock face", "mark_ie_clock_face", 3.4, 31.4, 2.5, 12.6, 40.4, 3.1)
    # Monumental tiered crown pediment
    m.box("Crown/cornice", "ebony", 1.8, 41.6, 2.8, 14.2, 43.4, 13.2, solid=True)
    m.box("Crown/arch", "gold_filigree", 3.6, 43.4, 3.8, 12.4, 45.6, 12.2)
    m.box("Crown/finial", "gold_filigree", 6.6, 45.6, 6.4, 9.4, 47.8, 9.6)
    m.anchor("light", 8, 36, 4)
    return m


def royale_crown_monument():
    """Monumento de la Corona y Cápsula Ceremonial (2x2x3, light=14, animated shimmer)."""
    m = _new_decor("royale_crown_monument", "Casinomon Royale Crown Monument", (2, 2, 3), (0, 0, 0))
    # Monumental stepped ceremonial marble, obsidian & gold dais (y=0..16)
    terraces(m, "Monument/dais", 16, 16, (
        (0, 2.2, 14.2, 14.2, "ebony"),
        (2.2, 4.2, 12.6, 12.6, "gold_filigree"),
        (4.2, 11.4, 10.4, 10.4, "league_ceramic"),
        (11.4, 13.4, 11.6, 11.6, "gold_filigree"),
        (13.4, 15.6, 9.4, 9.4, "crimson_velvet"),
    ))
    # 4 corner ceremonial brass obelisk posts
    for cx in (6.5, 25.5):
        for cz in (6.5, 25.5):
            m.box("Monument/corner post", "gold_filigree", cx-1.4, 4.2, cz-1.4, cx+1.4, 16.5, cz+1.4, solid=True)
            m.box("Monument/corner orb", "chandelier_crystal_glow", cx-1.0, 16.5, cz-1.0, cx+1.0, 18.6, cz+1.0)
    # Sculpted Royal Crown ring encircling the ceremonial capsule prism (y=15.6..25)
    raster_disc(m, "Crown/band", 16, 15.6, 16, 8.6, 6.2, 3.6, "gold_filigree", step=1.5, solid=True)
    for px, pz in ((16, 8.2), (16, 23.8), (8.2, 16), (23.8, 16), (10.4, 10.4), (21.6, 10.4), (10.4, 21.6), (21.6, 21.6)):
        m.box("Crown/spire", "gold_filigree", px-1.2, 19.2, pz-1.2, px+1.2, 24.4, pz+1.2)
        m.box("Crown/gem", "crimson_lacquer" if (px == 16 or pz == 16) else "royal_violet",
              px-.8, 20.6, pz-.8, px+.8, 22.8, pz+.8)
    # Central abstract ceremonial capsule orb hovering on gilded axis rings (y=21..44)
    m.box("Capsule/axis stem", "gold_filigree", 14.4, 15.6, 14.4, 17.6, 22.0, 17.6, solid=True)
    m.box("Capsule/lower half", "league_ceramic", 10.6, 22.0, 10.6, 21.4, 28.4, 21.4, solid=True)
    m.box("Capsule/equator band", "ebony", 10.0, 28.4, 10.0, 22.0, 30.8, 22.0, solid=True)
    m.box("Capsule/upper half", "crimson_lacquer", 10.6, 30.8, 10.6, 21.4, 37.2, 21.4, solid=True)
    m.box("Capsule/cap top", "crimson_lacquer", 12.2, 37.2, 12.2, 19.8, 39.2, 19.8)
    # Luminous equatorial seal buttons (front & back)
    for bz in (9.5, 21.6):
        m.box("Capsule/button rim", "gold_filigree", 13.8, 27.6, bz, 18.2, 31.6, bz+.9)
        m.box("Capsule/button core", "chandelier_crystal_glow", 14.6, 28.4, bz-.2 if bz < 16 else bz+.2,
              17.4, 30.8, bz+.9 if bz < 16 else bz+1.1)
    # Halo gold meridian arch crowning the monument
    for ax in (8.0, 24.0):
        m.box("Halo/side", "gold_filigree", ax-.8, 24.4, 15.0, ax+.8, 41.2, 17.0)
    m.box("Halo/top", "gold_filigree", 8.0, 40.6, 15.0, 24.0, 42.4, 17.0)
    m.box("Halo/star", "chandelier_crystal_glow", 14.2, 42.4, 14.2, 17.8, 46.8, 17.8)
    m.anchor("light", 16, 34, 16)
    return m


# Ordered registry of all 30 new furniture assemblies with metadata
EXPANSION_CATALOG = [
    # (builder_fn, family, sound_type, light_level, en_name, es_es_name, es_mx_name, recipe_pattern, recipe_key)
    (royale_lounge_armchair, "C1 Lounge", "WOOD", 0,
     "Royale Executive Armchair", "Sillón Ejecutivo Royale", "Sillón Ejecutivo Royale",
     ["WGW", "RRR", "P P"], {"W": "minecraft:dark_oak_planks", "G": "minecraft:gold_ingot", "R": "minecraft:red_wool", "P": "minecraft:polished_blackstone"}),
    (royale_loveseat, "C1 Lounge", "WOOD", 0,
     "Royale Velvet Loveseat", "Sofá Royale de Dos Plazas", "Sofá Royale de Dos Plazas",
     ["GRG", "RRR", "P P"], {"G": "minecraft:gold_ingot", "R": "minecraft:red_wool", "P": "minecraft:dark_oak_planks"}),
    (royale_ottoman_bench, "C1 Lounge", "WOOL", 0,
     "Royale Tufted Ottoman Bench", "Banco Tapizado Royale", "Banca Tapizada Royale",
     ["   ", "RPR", "G G"], {"R": "minecraft:red_wool", "P": "minecraft:purple_wool", "G": "minecraft:gold_ingot"}),
    (royale_coffee_table, "C1 Lounge", "WOOD", 0,
     "Royale Lounge Coffee Table", "Mesa Baja de Salón Royale", "Mesa de Centro Royale",
     ["QQQ", "GPG", "W W"], {"Q": "minecraft:smooth_quartz", "G": "minecraft:gold_ingot", "P": "minecraft:purple_carpet", "W": "minecraft:dark_oak_planks"}),
    (royale_bistro_table, "C1 Lounge", "WOOD", 8,
     "Royale Bistro Table", "Mesa Circular Bistró Royale", "Mesa Circular Bistró Royale",
     ["QLQ", " G ", " W "], {"Q": "minecraft:smooth_quartz", "L": "minecraft:lantern", "G": "minecraft:gold_ingot", "W": "minecraft:dark_oak_planks"}),

    (royale_velvet_stanchion, "C2 Reception", "METAL", 0,
     "Royale Velvet Rope Stanchion", "Poste con Cuerda de Terciopelo", "Poste con Cuerda de Terciopelo",
     [" G ", "RGR", " B "], {"G": "minecraft:gold_ingot", "R": "minecraft:red_wool", "B": "minecraft:polished_blackstone"}),
    (royale_zone_directory, "C2 Reception", "WOOD", 10,
     "Royale Casino Directory", "Directorio de Zonas Royale", "Directorio de Zonas Royale",
     ["GLG", "WMW", "BGB"], {"G": "minecraft:gold_ingot", "L": "minecraft:glowstone_dust", "W": "minecraft:dark_oak_planks", "M": "minecraft:map", "B": "minecraft:polished_blackstone"}),
    (royale_lectern_welcome, "C2 Reception", "WOOD", 6,
     "Royale Welcome Lectern", "Atril de Bienvenida Royale", "Atril de Bienvenida Royale",
     ["GBG", " W ", " R "], {"G": "minecraft:gold_ingot", "B": "minecraft:book", "W": "minecraft:dark_oak_planks", "R": "minecraft:red_carpet"}),

    (royale_vip_booth, "C3 VIP", "WOOL", 0,
     "Royale VIP Curved Booth", "Sofá Semicircular VIP", "Sofá Semicircular VIP",
     ["PGP", "RPR", "W W"], {"P": "minecraft:purple_wool", "G": "minecraft:gold_ingot", "R": "minecraft:red_wool", "W": "minecraft:dark_oak_planks"}),
    (royale_vip_table, "C3 VIP", "WOOD", 10,
     "Royale VIP Conversation Table", "Mesa Privada VIP de Conversación", "Mesa Privada VIP de Conversación",
     ["GPG", "WLW", " B "], {"G": "minecraft:gold_ingot", "P": "minecraft:purple_wool", "W": "minecraft:dark_oak_planks", "L": "minecraft:lantern", "B": "minecraft:polished_blackstone"}),
    (royale_vip_standard, "C3 VIP", "WOOL", 0,
     "Royale Standing Banner", "Estandarte de Pie Royale", "Estandarte de Pie Royale",
     ["GGG", " P ", " Q "], {"G": "minecraft:gold_ingot", "P": "minecraft:purple_banner", "Q": "minecraft:smooth_quartz"}),

    (royale_trophy_vitrine, "C4 Display", "GLASS", 10,
     "Royale Trophy Vitrine", "Vitrina Vertical de Trofeo", "Vitrina Vertical de Trofeo",
     ["AGA", "AGA", "WBG"], {"A": "minecraft:glass", "G": "minecraft:gold_ingot", "W": "minecraft:dark_oak_planks", "B": "minecraft:polished_blackstone"}),
    (royale_trophy_shelf, "C4 Display", "WOOD", 6,
     "Royale Trophy Bookcase", "Estantería de Trofeos Royale", "Estantería de Trofeos Royale",
     ["WGW", "WKW", "WGW"], {"W": "minecraft:dark_oak_planks", "G": "minecraft:gold_ingot", "K": "minecraft:bookshelf"}),
    (royale_medal_display, "C4 Display", "WOOD", 0,
     "Royale Medal Display", "Panel Ornamental de Medallas", "Panel Ornamental de Medallas",
     ["GGG", "WPW", "W W"], {"G": "minecraft:gold_nugget", "W": "minecraft:dark_oak_planks", "P": "minecraft:purple_wool"}),

    (royale_sculpture_flame, "C5 Sculptures", "STONE", 12,
     "Elemental Sculpture: Flame", "Escultura Elemental: Llama", "Escultura Elemental: Llama",
     [" B ", " G ", "QMQ"], {"B": "minecraft:blaze_powder", "G": "minecraft:gold_ingot", "Q": "minecraft:smooth_quartz", "M": "minecraft:polished_blackstone"}),
    (royale_sculpture_tide, "C5 Sculptures", "STONE", 10,
     "Elemental Sculpture: Tide", "Escultura Elemental: Marea", "Escultura Elemental: Marea",
     [" C ", " G ", "QMQ"], {"C": "minecraft:prismarine_crystals", "G": "minecraft:gold_ingot", "Q": "minecraft:smooth_quartz", "M": "minecraft:polished_blackstone"}),
    (royale_sculpture_astral, "C5 Sculptures", "STONE", 12,
     "Elemental Sculpture: Astral Prism", "Escultura Elemental: Energía Astral", "Escultura Elemental: Energía Astral",
     [" A ", " G ", "QMQ"], {"A": "minecraft:amethyst_shard", "G": "minecraft:gold_ingot", "Q": "minecraft:smooth_quartz", "M": "minecraft:polished_blackstone"}),
    (royale_sculpture_nature, "C5 Sculptures", "STONE", 8,
     "Elemental Sculpture: Nature", "Escultura Elemental: Naturaleza", "Escultura Elemental: Naturaleza",
     [" E ", " G ", "QMQ"], {"E": "minecraft:emerald", "G": "minecraft:gold_ingot", "Q": "minecraft:smooth_quartz", "M": "minecraft:polished_blackstone"}),

    (royale_blossom_tree, "C6 Greenery", "WOOD", 6,
     "Royale Blossom Indoor Tree", "Árbol Ornamental de Interior", "Árbol Ornamental de Interior",
     ["CCC", " W ", "QGQ"], {"C": "minecraft:cherry_leaves", "W": "minecraft:dark_oak_log", "Q": "minecraft:smooth_quartz", "G": "minecraft:gold_ingot"}),
    (royale_planter_bench, "C6 Greenery", "WOOD", 0,
     "Royale Planter Bench", "Jardinera con Asiento Integrado", "Jardinera con Banca Integrada",
     ["AAA", "QRQ", "QGQ"], {"A": "minecraft:flowering_azalea_leaves", "Q": "minecraft:smooth_quartz", "R": "minecraft:red_wool", "G": "minecraft:gold_ingot"}),
    (royale_planter_divider, "C6 Greenery", "WOOD", 0,
     "Royale Botanical Trellis Divider", "Separador Vegetal Ornamental", "Separador Vegetal Ornamental",
     ["AGA", "WVW", "GGG"], {"A": "minecraft:azalea_leaves", "G": "minecraft:gold_ingot", "W": "minecraft:dark_oak_planks", "V": "minecraft:vine"}),

    (royale_grand_chandelier, "C7 Lighting", "METAL", 15,
     "Royale Grand Crystal Chandelier", "Gran Araña de Cristal Royale", "Gran Candil de Cristal Royale",
     ["GCG", "LLL", "GLG"], {"G": "minecraft:gold_ingot", "C": "minecraft:chain", "L": "minecraft:lantern"}),
    (royale_wall_sconce, "C7 Lighting", "METAL", 13,
     "Royale Wall Sconce", "Aplique Mural Royale", "Aplique Mural Royale",
     [" GG", " BL", "   "], {"G": "minecraft:gold_ingot", "B": "minecraft:polished_blackstone", "L": "minecraft:lantern"}),
    (royale_elemental_lamp, "C7 Lighting", "METAL", 14,
     "Royale Elemental Pillar Lamp", "Columna Luminosa Elemental", "Columna Luminosa Elemental",
     ["GLG", "WRW", " B "], {"G": "minecraft:gold_ingot", "L": "minecraft:ochre_froglight", "W": "minecraft:dark_oak_planks", "R": "minecraft:red_banner", "B": "minecraft:polished_blackstone"}),

    (royale_bar_backbar, "C8 Bar", "WOOD", 11,
     "Royale Bar Back-Shelf", "Estantería Posterior de Bar", "Estantería Posterior de Bar",
     ["WGW", "BBB", "WQW"], {"W": "minecraft:dark_oak_planks", "G": "minecraft:gold_ingot", "B": "minecraft:glass_bottle", "Q": "minecraft:smooth_quartz"}),
    (royale_bar_high_table, "C8 Bar", "WOOD", 0,
     "Royale Bar High Table", "Mesa Alta de Bar Royale", "Mesa Alta de Bar Royale",
     ["QBQ", " W ", " G "], {"Q": "minecraft:smooth_quartz", "B": "minecraft:glass_bottle", "W": "minecraft:dark_oak_planks", "G": "minecraft:gold_ingot"}),

    (royale_wall_banner, "C9 Architecture", "WOOL", 0,
     "Royale Wall Tapestry Banner", "Tapiz Mural Royale", "Tapiz Mural Royale",
     ["GGG", " R ", " P "], {"G": "minecraft:gold_ingot", "R": "minecraft:red_banner", "P": "minecraft:purple_dye"}),
    (royale_accent_fountain, "C9 Architecture", "STONE", 10,
     "Royale Accent Fountain", "Fuente Ornamental de Salón", "Fuente Ornamental de Salón",
     ["QAW", "QGQ", "QQQ"], {"Q": "minecraft:smooth_quartz", "A": "minecraft:amethyst_shard", "W": "minecraft:water_bucket", "G": "minecraft:gold_ingot"}),

    (royale_grand_clock, "C10 Signature", "WOOD", 8,
     "Royale Monumental Clock", "Reloj Monumental Royale", "Reloj Monumental Royale",
     ["WGW", "WCW", "WKW"], {"W": "minecraft:dark_oak_planks", "G": "minecraft:gold_ingot", "C": "minecraft:clock", "K": "minecraft:glass"}),
    (royale_crown_monument, "C10 Signature", "METAL", 14,
     "Casinomon Royale Crown Monument", "Monumento de la Corona Royale", "Monumento de la Corona Royale",
     ["GRG", "GOG", "QBQ"], {"G": "minecraft:gold_block", "R": "minecraft:red_concrete", "O": "minecraft:ochre_froglight", "Q": "minecraft:smooth_quartz", "B": "minecraft:polished_blackstone"}),
]


# ==============================================================================
# 3. UV, EXPORT, BLOCKBENCH .BBMODEL, LOOT TABLE, RECIPE & REGISTRY CSV
# ==============================================================================

def expansion_uv(cube, low, high, face, cell=None):
    u0, v0, u1, v1 = face_bounds(low, high, face)
    if cube.material in GRAPHIC_MATERIALS or cube.material == "mark_v4_crest":
        is_front = face in ("north", "south")
        is_top = face in ("up", "down")
        front_mark = cube.material in FRONT_GRAPHIC_MATERIALS or cube.material == "mark_v4_crest"
        if (front_mark and is_front) or ((not front_mark) and is_top):
            a, b, c, d = face_bounds(cube.low, cube.high, face)
            span_u = max(1e-4, c - a)
            span_v = max(1e-4, d - b)
            return [snap(16 * (n - m) / s) for n, m, s in zip((u0, v0, u1, v1), (a, b, a, b), (span_u, span_v, span_u, span_v))]
    u, v = u0 % 16, v0 % 16
    if cell is None and (u + u1 - u0 > 16 or v + v1 - v0 > 16):
        return [0, 0, 16, 16]
    return list(map(snap, (u, v, min(16, u + u1 - u0), min(16, v + v1 - v0))))


def export_expansion_cells(cubes):
    clipped = defaultdict(dict)
    for c in cubes:
        for cell in tiles(c.low, c.high):
            clipped[cell]
    for cube, face, axis, sign, lo, hi in visible_faces(cubes):
        for cell in tiles(lo, hi):
            face_plane = (hi if sign > 0 else lo)[axis]
            if math.floor((face_plane - (0.00001 if sign > 0 else 0)) / PIXELS) != cell[axis]:
                continue
            low, high = local_bounds(replace(cube, low=lo, high=hi), cell)
            shift = tuple(v * PIXELS for v in cell)
            absolute = (tuple(snap(x + y) for x, y in zip(low, shift)),
                        tuple(snap(x + y) for x, y in zip(high, shift)))
            key = (cube.name, cube.material, low, high)
            if key not in clipped[cell]:
                element = {"name": cube.name, "from": low, "to": high, "faces": {}}
                if cube.material in EMISSIVE_MATERIALS:
                    element["shade"] = False
                clipped[cell][key] = element
            clipped[cell][key]["faces"][face] = {
                "uv": expansion_uv(cube, *absolute, face, cell),
                "texture": "#" + cube.material,
            }
    return {cell: list(group.values()) for cell, group in clipped.items()}


def doc_json(elements, *, display=None):
    colors = sorted({f["texture"][1:] for e in elements for f in e["faces"].values()})
    res = {
        "parent": "minecraft:block/block",
        "ambientocclusion": False,
        "textures": {"particle": material_ref("walnut"), **{k: material_ref(k) for k in colors}},
        "elements": elements,
    }
    if display is not None:
        res["display"] = display
    return res


def build_bbmodel(m):
    material_keys = sorted({box.material for box in m.boxes})
    textures, indices = project_textures(m.key, {"particle": material_ref("walnut"),
                                                 **{k: material_ref(k) for k in material_keys}})
    cubes, groups, outliner = [], [], []
    holder = str(uuid5(NAMESPACE_URL, f"{NS}/{MODEL}/{m.key}/assembly/Static"))
    groups.append({"name": "Static", "uuid": holder, "origin": [0, 0, 0], "rotation": [0, 0, 0]})
    node = {"uuid": holder, "isOpen": True, "children": []}
    outliner.append(node)
    sections = {}
    for c in m.boxes:
        section = c.name.split("/")[0]
        if section not in sections:
            part_uuid = str(uuid5(NAMESPACE_URL, f"{NS}/{MODEL}/{m.key}/assembly/Static/{section}"))
            groups.append({"name": section, "uuid": part_uuid, "origin": [0, 0, 0], "rotation": [0, 0, 0]})
            sections[section] = {"uuid": part_uuid, "isOpen": False, "children": []}
            node["children"].append(sections[section])
        source = {
            "name": c.name, "from": c.low, "to": c.high,
            "faces": {face: {"uv": expansion_uv(c, c.low, c.high, face), "texture": "#" + c.material}
                      for face, _, _ in DIRECTIONS},
        }
        cube = project_cube(m.key, len(cubes), source, indices)
        cube["origin"] = [0, 0, 0]
        sections[section]["children"].append(cube["uuid"])
        cubes.append(cube)
    return {
        "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
        "name": m.key, "resolution": {"width": 32, "height": 32},
        "elements": cubes, "groups": groups, "outliner": outliner,
        "textures": textures, "animations": [],
    }


def export_all_textures():
    tex_dir = ASSETS / f"textures/block/{MODEL}/materials"
    tex_dir.mkdir(parents=True, exist_ok=True)
    # 1. Static new 32x32 materials (don't clobber existing calibrated Phase 7 textures unless new!)
    for key, (hex_col, kind) in NEW_STATIC_MATERIALS.items():
        path = tex_dir / f"{key}.png"
        if key in ("crimson_velvet", "royal_violet", "plum_velvet", "mahogany_rich",
                   "blossom_pink", "blossom_light", "foliage_emerald", "foliage_deep", "smoked_glass") or not path.exists():
            make_32_material(key, hex_col, kind).save(path)
    # 2. Animated 32x128 flipbook textures + .png.mcmeta
    for key, (cm, ch, cl) in ANIMATED_MATERIALS.items():
        im, meta = make_animated_flipbook(key, cm, ch, cl)
        im.save(tex_dir / f"{key}.png")
        write_json(tex_dir / f"{key}.png.mcmeta", meta)
    # 3. Graphic plaques (64x64 / 96x64 / 32x64)
    for key in sorted(GRAPHIC_MATERIALS):
        make_graphic_texture(key).save(tex_dir / f"{key}.png")
    print(f"Exported new interior expansion materials, {len(ANIMATED_MATERIALS)} animated flipbooks, and {len(GRAPHIC_MATERIALS)} plaques.")


def export_single_furniture(entry, evidence_bb_dir: Path, *, models_only=False):
    builder, family, sound, light_level, en_name, es_es, es_mx, pattern, rkey = entry
    m = add_assembly_relief(builder(), visible_faces)
    static = list(m.boxes)
    baked = export_expansion_cells(static)
    solid_map = collisions(static)
    assert m.root in baked, f"{m.key}: root {m.root} not in occupied cells {sorted(baked)}"

    # Determine which part gets the light hint (cell containing anchor "light", or root)
    light_cell = None
    if light_level > 0:
        if "light" in m.anchors:
            ax, ay, az = m.anchors["light"]
            cand = (int(ax // 16), int(ay // 16), int(az // 16))
            light_cell = cand if cand in baked else m.root
        else:
            light_cell = m.root

    variants = {}
    registry = f"{NS}:{m.registry}"
    model_key = f"{MODEL}/{m.registry}"
    target = ASSETS / "models/block" / model_key
    parts = []
    total_elements = 0
    for cell, elements in sorted(baked.items()):
        part = part_id(cell)
        model_ref = f"{NS}:block/{model_key}/{part}"
        json_file(target / f"{part}.json", doc_json(elements))
        total_elements += len(elements)
        for direction, y in FACING.items():
            variants[f"facing={direction},part={part}"] = {"model": model_ref, **({"y": y} if y else {})}
            if len(baked) == 1:
                variants[f"facing={direction},part=unused"] = {"model": model_ref, **({"y": y} if y else {})}
        parts.append({
            "part": part,
            "xyz": list(cell),
            "role": "root" if cell == m.root else "part",
            "model": model_ref,
            "collision_voxels": solid_map.get(cell, []),
            "light_hint": light_level if cell == light_cell else 0,
        })

    reg_name = f"{m.registry}.json"
    json_file(ASSETS / "blockstates" / reg_name, {"variants": variants})
    json_file(ASSETS / "models/item" / reg_name, item_document(m))

    # Editable Blockbench .bbmodel (both canonical art/grand_v3/blockbench & evidence/sources)
    bb = build_bbmodel(m)
    json_file(ART / "blockbench" / f"{m.key}.bbmodel", bb)
    if not models_only:
        evidence_bb_dir.mkdir(parents=True, exist_ok=True)
        json_file(evidence_bb_dir / f"{m.key}.bbmodel", bb)

    # Runtime manifest JSON
    is_cutout = any(c.material in ("glass", "smoked_glass") for c in static)
    manifest = {
        "schema": 1,
        "game_id": None,
        "class": "furniture",
        "name": m.title,
        "registry_status": "interior_expansion_v1.0.0",
        "legacy_ids": [],
        "block_id": registry,
        "item_id": registry,
        "root_part": part_id(m.root),
        "root_xyz": list(m.root),
        "render_layer": "cutout" if is_cutout else "solid",
        "width_depth_height": list(m.dims),
        "source": f"art/grand_v3/blockbench/{m.key}.bbmodel",
        "language_key": f"block.{NS}.{m.registry}",
        "parts": parts,
        "anchors_xyz_voxels": m.anchors,
        "seats": m.seats,
        "motion": {},
        "rotation": {},
    }
    for direction, degrees in FACING.items():
        names = list(FACING)
        rotated_seats = [
            {
                "offset": offset(s["cell"], m.root, direction),
                "facing": names[(names.index(s["facing"]) + degrees // 90) % 4],
                "mount": to_root(s["mount"], m.root, direction),
            }
            for s in m.seats
        ]
        manifest["rotation"][direction] = {
            "model_y": degrees,
            "offsets": {part_id(cell): offset(cell, m.root, direction) for cell in sorted(baked)},
            "seats": rotated_seats,
            "anchors": {k: to_root(p, m.root, direction) for k, p in m.anchors.items()},
            "pivots": {},
        }
    manifest_path = RUNTIME_MANIFESTS / f"{m.key}.json"
    if models_only:
        before = json.loads(manifest_path.read_text(encoding="utf-8"))
        assert json.loads(json.dumps(manifest)) == before, (m.key, "changed runtime manifest")
        return
    json_file(manifest_path, manifest)
    json_file(ART / "manifests" / f"{m.key}.json", manifest)

    # Loot table (single drop on root part ONLY — zero multiblock duplication!)
    loot = {
        "type": "minecraft:block",
        "pools": [
            {
                "rolls": 1,
                "entries": [
                    {
                        "type": "minecraft:item",
                        "name": registry,
                        "conditions": [
                            {
                                "condition": "minecraft:block_state_property",
                                "block": registry,
                                "properties": {"part": part_id(m.root)},
                            }
                        ],
                    }
                ],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }
        ],
    }
    write_json(ROOT / f"src/main/resources/data/{NS}/loot_table/blocks/{m.key}.json", loot)

    # Shaped crafting recipe
    recipe = {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": pattern,
        "key": {k: {"item": v} for k, v in rkey.items()},
        "result": {"id": registry, "count": 1},
    }
    write_json(ROOT / f"src/main/resources/data/{NS}/recipe/{m.key}.json", recipe)

    return {
        "id": registry,
        "key": m.key,
        "family": family,
        "dims": f"{m.dims[0]}x{m.dims[1]}x{m.dims[2]}",
        "parts": len(parts),
        "cuboids": len(static),
        "baked_elements": total_elements,
        "textures": ";".join(sorted({c.material for c in static})),
        "seats": len(m.seats),
        "light": light_level,
        "render_layer": manifest["render_layer"],
        "source": manifest["source"],
        "en_us": en_name,
        "es_es": es_es,
        "es_mx": es_mx,
    }


def update_lang_files(rows):
    for locale_key in ("en_us", "es_es", "es_mx"):
        path = ASSETS / f"lang/{locale_key}.json"
        data = json.loads(path.read_text(encoding="utf-8"))
        for row in rows:
            data[f"block.{NS}.{row['key']}"] = row[locale_key]
        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Updated en_us, es_es, es_mx with {len(rows)} furniture translations.")


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--models-only", action="store_true", help="Export current visual assets only.")
    args = parser.parse_args()
    export_all_textures()
    evidence_bb_dir = ROOT / "docs/evidence/v1.0.0-interior-expansion/sources/blockbench"
    rows = []
    for entry in EXPANSION_CATALOG:
        row = export_single_furniture(entry, evidence_bb_dir, models_only=args.models_only)
        if args.models_only:
            continue
        rows.append(row)
        print(f"  {row['key']:28} {row['family']:14} {row['dims']:6} parts={row['parts']:2} cuboids={row['cuboids']:3} baked={row['baked_elements']:3} seats={row['seats']} light={row['light']:2}")
    if args.models_only:
        print(f"Exported {len(EXPANSION_CATALOG)} interior model sets.")
        return
    update_lang_files(rows)
    print(f"Successfully exported {len(rows)} new Casinomon Royale furniture assemblies.")


if __name__ == "__main__":
    main()
