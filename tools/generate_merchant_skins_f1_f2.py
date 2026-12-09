"""F1 & F2 — Bytecode-verified Minecraft 1.21.1 Villager UV map generator and
8 original 64x64 Casinomon Royale merchant profession overlays.

Every UV rectangle below is derived directly from net.minecraft.client.model.VillagerModel.createBodyModel()
in Minecraft 1.21.1 (Official Mojang Mappings, LayerDefinition 64x64).
Zero assets or pixels are derived from Casino Rocket or any external mod.
"""

from pathlib import Path
import csv
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
EV_UV = ROOT / "docs/evidence/v1.0.0-merchants/uv"
EV_SRC = ROOT / "docs/evidence/v1.0.0-merchants/sources/skins"
TEX_VILLAGER = ROOT / "src/main/resources/assets/cobbleroyale/textures/entity/villager/profession"
TEX_ZOMBIE = ROOT / "src/main/resources/assets/cobbleroyale/textures/entity/zombie_villager/profession"

FONT_BOLD = "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
FONT_REG = "/usr/share/fonts/TTF/DejaVuSans.ttf"


def get_font(sz, bold=True):
    p = FONT_BOLD if bold else FONT_REG
    return ImageFont.truetype(p, sz) if Path(p).exists() else ImageFont.load_default()


# Exact boxes from net.minecraft.client.model.VillagerModel.createBodyModel() (1.21.1)
# Format: (part, u, v, w, h, d, allow_on_overlay)
VILLAGER_BOXES = [
    ("head",       0,  0,  8, 10,  8, False),  # Leave transparent so villager face/biome skin shows
    ("nose",      24,  0,  2,  4,  2, False),  # Leave transparent so villager nose shows
    ("hat",       32,  0,  8, 10,  8, True),   # Headwear / visors / goggles / monocles (deform 0.51)
    ("hat_rim",   30, 47, 16, 16,  1, True),   # Wide flat brim (rotated -90 deg X); active only for brimmed roles
    ("body",      16, 20,  8, 12,  6, True),   # Inner vest/shirt/torso
    ("jacket",     0, 38,  8, 20,  6, True),   # Outer coat/robe/apron extending over legs (deform 0.5)
    ("arms_upper",44, 22,  4,  8,  4, True),   # Upper crossed arms (mirrored for left)
    ("arms_mid",  40, 38,  8,  4,  4, True),   # Center folded forearm bar
    ("legs",       0, 22,  4, 12,  4, True),   # Trousers / boots (mirrored for left)
]


def box_faces(u, v, w, h, d):
    """Returns dict of face_name -> (x0, y0, x1, y1) clamped to 64x64."""
    raw = {
        "top":    (u + d,         v,     u + d + w,       v + d),
        "bottom": (u + d + w,     v,     u + d + 2 * w,   v + d),
        "right":  (u,             v + d, u + d,           v + d + h),
        "front":  (u + d,         v + d, u + d + w,       v + d + h),
        "left":   (u + d + w,     v + d, u + 2 * d + w,   v + d + h),
        "back":   (u + 2 * d + w, v + d, u + 2 * d + 2*w, v + d + h),
    }
    clamped = {}
    for k, (x0, y0, x1, y1) in raw.items():
        cx0, cy0 = max(0, x0), max(0, y0)
        cx1, cy1 = min(64, x1), min(64, y1)
        if cx1 > cx0 and cy1 > cy0:
            clamped[k] = (cx0, cy0, cx1, cy1)
    return clamped


def build_valid_overlay_mask():
    mask = [[False] * 64 for _ in range(64)]
    for part, u, v, w, h, d, allow in VILLAGER_BOXES:
        if not allow:
            continue
        for (x0, y0, x1, y1) in box_faces(u, v, w, h, d).values():
            for y in range(y0, y1):
                for x in range(x0, x1):
                    mask[y][x] = True
    # Explicitly exclude head & nose regions so no overlay pixel ever paints over the villager's face
    for part, u, v, w, h, d, allow in VILLAGER_BOXES:
        if not allow:
            for (x0, y0, x1, y1) in box_faces(u, v, w, h, d).values():
                for y in range(y0, y1):
                    for x in range(x0, x1):
                        mask[y][x] = False
    return mask


def export_uv_map_and_csv():
    EV_UV.mkdir(parents=True, exist_ok=True)
    rows = []
    colors = {
        "head":       (220,  90,  90),
        "nose":       (240, 140, 110),
        "hat":        (170,  90, 235),
        "hat_rim":    (240, 196,  72),
        "body":       ( 72, 168, 224),
        "jacket":     ( 78, 206, 134),
        "arms_upper": (232, 146,  64),
        "arms_mid":   (244, 184,  88),
        "legs":       (122, 148, 236),
    }

    scale = 14
    pad_l, pad_t, pad_r, pad_b = 48, 84, 340, 48
    img = Image.new("RGB", (64 * scale + pad_l + pad_r, 64 * scale + pad_t + pad_b), (20, 16, 26))
    draw = ImageDraw.Draw(img)
    f_title = get_font(20, True)
    f_sub = get_font(12, False)
    f_lbl = get_font(11, True)

    draw.rectangle((0, 0, img.width, pad_t - 6), fill=(36, 20, 32))
    draw.line((0, pad_t - 6, img.width, pad_t - 6), fill=(229, 191, 94), width=2)
    draw.text((20, 14), "MINECRAFT 1.21.1 VILLAGER UV MAP (64x64) — DERIVED FROM VillagerModel.createBodyModel()",
              fill=(252, 236, 188), font=f_title)
    draw.text((20, 46), "Overlay path: assets/cobbleroyale/textures/entity/{villager,zombie_villager}/profession/<id>.png  |  .mcmeta: {villager:{hat:full}}",
              fill=(206, 200, 218), font=f_sub)

    # Background checker grid
    for y in range(64):
        for x in range(64):
            c = (32, 28, 38) if (x + y) % 2 == 0 else (26, 22, 32)
            draw.rectangle((pad_l + x * scale, pad_t + y * scale,
                            pad_l + (x + 1) * scale - 1, pad_t + (y + 1) * scale - 1), fill=c)

    for part, u, v, w, h, d, allow in VILLAGER_BOXES:
        col = colors[part]
        for face, (x0, y0, x1, y1) in box_faces(u, v, w, h, d).items():
            rows.append({
                "part": part,
                "face": face,
                "u0": x0, "v0": y0, "u1": x1, "v1": y1,
                "width_px": x1 - x0, "height_px": y1 - y0,
                "tex_offs_u": u, "tex_offs_v": v,
                "box_w_h_d": f"{w}x{h}x{d}",
                "overlay_allowed": "YES" if allow else "NO_KEEP_TRANSPARENT",
            })
            rx0, ry0 = pad_l + x0 * scale, pad_t + y0 * scale
            rx1, ry1 = pad_l + x1 * scale - 1, pad_t + y1 * scale - 1
            fill = tuple(int(c * (0.72 if face in ("front", "top") else 0.48)) for c in col)
            draw.rectangle((rx0, ry0, rx1, ry1), fill=fill, outline=col, width=2)
            if (x1 - x0) >= 4 and (y1 - y0) >= 4:
                draw.text((rx0 + 3, ry0 + 2), f"{part[:4]}:{face[0].upper()}", fill=(255, 255, 255), font=f_lbl)

    # Axis ticks every 8px
    for g in range(0, 65, 8):
        px = pad_l + g * scale
        py = pad_t + g * scale
        draw.text((px - 6, pad_t - 18), str(g), fill=(210, 200, 185), font=f_sub)
        draw.text((14, py - 6), str(g), fill=(210, 200, 185), font=f_sub)

    # Legend on right panel
    lx = pad_l + 64 * scale + 20
    ly = pad_t + 10
    draw.text((lx, ly), "REGIONS (VillagerModel 1.21.1)", fill=(250, 230, 175), font=get_font(14, True))
    ly += 30
    for part, u, v, w, h, d, allow in VILLAGER_BOXES:
        col = colors[part]
        draw.rectangle((lx, ly, lx + 16, ly + 16), fill=col, outline=(255, 255, 255), width=1)
        status = "Overlay OK" if allow else "TRANSPARENT (Face)"
        draw.text((lx + 24, ly), f"{part} ({u},{v}) {w}x{h}x{d}", fill=(242, 236, 224), font=f_lbl)
        draw.text((lx + 24, ly + 14), f"  -> {status}", fill=(175, 195, 185) if allow else (255, 150, 150), font=f_sub)
        ly += 42

    ly += 12
    draw.text((lx, ly), "LEVEL BADGES (Vanilla):", fill=(250, 230, 175), font=get_font(13, True))
    ly += 20
    for line in [
        "profession_level/{stone,iron,gold,",
        "emerald,diamond}.png render over",
        "lower waist; overlays preserve",
        "contrast around waist belt.",
        "",
        "HAT LAYER METADATA:",
        "hat: full in .png.mcmeta prevents",
        "biome hats clipping custom Royale",
        "headwear across plains/desert/",
        "jungle/snow/savanna/swamp/taiga.",
    ]:
        draw.text((lx, ly), line, fill=(204, 198, 214), font=f_sub)
        ly += 16

    img.save(EV_UV / "uv_map_villager_1_21_1.png")
    with (EV_UV / "uv_regions.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    print(f"Exported UV map and {len(rows)} face regions to {EV_UV}")


# --- Pixel-art helpers for 64x64 overlays ---
def shade(rgb, factor):
    return (max(0, min(255, int(rgb[0] * factor))),
            max(0, min(255, int(rgb[1] * factor))),
            max(0, min(255, int(rgb[2] * factor))), 255)


def rgba(rgb, a=255):
    return (rgb[0], rgb[1], rgb[2], a)


def fill_rect(px, x0, y0, x1, y1, color):
    for y in range(y0, y1):
        for x in range(x0, x1):
            if 0 <= x < 64 and 0 <= y < 64:
                px[x, y] = color


def fill_textured(px, x0, y0, x1, y1, base_rgb, noise_amp=0.06, stripe_y=0):
    for y in range(y0, y1):
        for x in range(x0, x1):
            if 0 <= x < 64 and 0 <= y < 64:
                h = ((x * 37 + y * 17) ^ (x * 13)) & 7
                f = 1.0 + (h - 3.5) / 3.5 * noise_amp
                if stripe_y and ((y - y0) % stripe_y == 0):
                    f *= 0.90
                px[x, y] = shade(base_rgb, f)


def paint_box_all(px, u, v, w, h, d, base_rgb, trim_rgb=None, noise=0.05):
    faces = box_faces(u, v, w, h, d)
    for fname, (x0, y0, x1, y1) in faces.items():
        mul = 1.05 if fname == "top" else (0.85 if fname == "bottom" else (0.94 if fname == "back" else 1.0))
        c = tuple(max(0, min(255, int(ch * mul))) for ch in base_rgb)
        fill_textured(px, x0, y0, x1, y1, c, noise)
        if trim_rgb and fname in ("front", "left", "right", "back"):
            fill_rect(px, x0, y1 - 1, x1, y1, rgba(trim_rgb))


def paint_hat_cap(px, crown_rgb, band_rgb, emblem_rgb, height=5, visor_rgb=None):
    """Paints a fitted cap/crown on the hat box (32,0, 8x10x8) covering top `height` px of sides."""
    # Top (40,0..48,8)
    fill_textured(px, 40, 0, 48, 8, crown_rgb, 0.05)
    # Sides: Right (32,8..40,8+h), Front (40,8..48,8+h), Left (48,8..56,8+h), Back (56,8..64,8+h)
    for sx0, sx1 in [(32, 40), (40, 48), (48, 56), (56, 64)]:
        fill_textured(px, sx0, 8, sx1, 8 + height, crown_rgb, 0.05)
        fill_rect(px, sx0, 8 + height - 1, sx1, 8 + height, rgba(band_rgb))
    # Front emblem (43..45, 9..11)
    fill_rect(px, 43, 9, 45, 11, rgba(emblem_rgb))
    if visor_rgb:
        # Crisp front brow visor across Front (40..48, 8+height..8+height+1)
        fill_rect(px, 40, 8 + height, 48, 8 + height + 1, rgba(visor_rgb))


def paint_hat_brim(px, brim_rgb, edge_rgb, accent_rgb=None):
    """Paints the 16x16 wide hat_rim (30,47, 16x16x1) with clean brass/colored edging."""
    # Upper face (31,48..47,64) and lower face (48,48..64,64)
    for bx0 in (31, 48):
        fill_textured(px, bx0, 48, bx0 + 16, 64, brim_rgb, 0.05)
        # Outer 1px border
        fill_rect(px, bx0, 48, bx0 + 16, 49, rgba(edge_rgb))
        fill_rect(px, bx0, 63, bx0 + 16, 64, rgba(edge_rgb))
        fill_rect(px, bx0, 48, bx0 + 1, 64, rgba(edge_rgb))
        fill_rect(px, bx0 + 15, 48, bx0 + 16, 64, rgba(edge_rgb))
        if accent_rgb:
            # Corner studs
            for dx, dy in [(1, 1), (14, 1), (1, 14), (14, 14)]:
                px[bx0 + dx, 48 + dy] = rgba(accent_rgb)
    # 1px rim thickness edges
    fill_rect(px, 31, 47, 63, 48, rgba(edge_rgb))
    fill_rect(px, 30, 48, 31, 64, rgba(edge_rgb))
    fill_rect(px, 47, 48, 48, 64, rgba(edge_rgb))


def paint_common_garment(px, coat_rgb, shirt_rgb, vest_rgb, trim_rgb, pants_rgb, cuff_rgb, sleeve_rgb=None):
    """Paints body (inner shirt/vest), jacket (outer luxury coat), arms, and legs cleanly."""
    sl = sleeve_rgb or coat_rgb
    # Body (16,20, 8x12x6): inner shirt + waistcoat visible at chest V-neck
    paint_box_all(px, 16, 20, 8, 12, 6, vest_rgb, trim_rgb, 0.04)
    # Shirt V-neck on body front (22..30, 26..38)
    fill_textured(px, 24, 26, 28, 31, shirt_rgb, 0.03)
    fill_rect(px, 25, 26, 27, 29, rgba(shirt_rgb))
    # Jacket (0,38, 8x20x6): outer tailored Royale coat with open front lapels revealing inner vest/tie
    paint_box_all(px, 0, 38, 8, 20, 6, coat_rgb, trim_rgb, 0.05)
    # Open center lapel cutout on jacket front (6..14, 44..64) so body vest/shirt peeks through (alpha=0!)
    fill_rect(px, 8, 44, 12, 50, (0, 0, 0, 0))
    fill_rect(px, 9, 50, 11, 53, (0, 0, 0, 0))
    # Gold/brass lapel edging along the V opening
    for y in range(44, 51):
        px[7, y] = rgba(trim_rgb)
        px[12, y] = rgba(trim_rgb)
    # Waist belt across jacket front/sides/back (y=55..57) with brass buckle
    fill_rect(px, 0, 55, 28, 57, shade(coat_rgb, 0.55))
    fill_rect(px, 9, 55, 11, 57, rgba(trim_rgb))
    # Center coat tail split at bottom (9..11, 60..64)
    fill_rect(px, 9, 60, 11, 64, (0, 0, 0, 0))
    # Arms: upper (44,22, 4x8x4) + folded center (40,38, 8x4x4)
    paint_box_all(px, 44, 22, 4, 8, 4, sl, cuff_rgb, 0.05)
    paint_box_all(px, 40, 38, 8, 4, 4, sl, trim_rgb, 0.05)
    # Decorative cuff band on folded forearm ends
    fill_rect(px, 44, 42, 46, 46, rgba(cuff_rgb))
    fill_rect(px, 50, 42, 52, 46, rgba(cuff_rgb))
    # Legs (0,22, 4x12x4): dark trousers + polished walnut/brass boots
    paint_box_all(px, 0, 22, 4, 12, 4, pants_rgb, None, 0.04)
    fill_rect(px, 0, 34, 16, 38, (46, 30, 22, 255))
    fill_rect(px, 0, 34, 16, 35, rgba(trim_rgb))


# Royale core palette
DARK_WALNUT = (56, 35, 26)
GOLD = (229, 188, 78)
BRASS = (196, 152, 62)
IVORY = (242, 234, 214)
CYAN = (72, 218, 232)
GRANATE = (138, 28, 44)
GRANATE_DEEP = (98, 18, 32)
VIOLET = (96, 46, 146)
VIOLET_DEEP = (62, 28, 98)
EMERALD = (28, 110, 74)
EMERALD_DEEP = (18, 74, 50)
CHARCOAL = (44, 46, 54)
CRIMSON = (186, 36, 44)
CREAM = (238, 229, 208)
CHEF_GREEN = (44, 134, 78)


def skin_cashier(px):
    # Granate Royale cashier tuxedo + crisp ivory shirt + brass dealer green visor
    paint_common_garment(px, GRANATE, IVORY, GRANATE_DEEP, GOLD, DARK_WALNUT, IVORY, GRANATE)
    # Crimson bow tie + gold pin on body front
    fill_rect(px, 24, 27, 28, 28, rgba(CRIMSON))
    px[25, 27] = rgba(GOLD); px[26, 27] = rgba(GOLD)
    # Gold ledger buttons down jacket front
    for y in (52, 54, 58):
        px[8, y] = rgba(GOLD); px[11, y] = rgba(GOLD)
    # Dealer visor cap (NO wide brim -> sleek visor silhouette)
    paint_hat_cap(px, GRANATE_DEEP, GOLD, GOLD, height=4, visor_rgb=(42, 164, 114))
    # Extra brass trim above visor
    fill_rect(px, 41, 11, 47, 12, rgba(GOLD))


def skin_chip_dealer(px):
    # Royal Violet croupier waistcoat + white rolled sleeves + gold arm garters + violet pillbox cap
    paint_common_garment(px, VIOLET, IVORY, VIOLET_DEEP, GOLD, CHARCOAL, GOLD, IVORY)
    # Violet-gold arm garters on upper arms
    fill_rect(px, 44, 29, 60, 31, rgba(VIOLET))
    fill_rect(px, 44, 30, 60, 31, rgba(GOLD))
    # Burgundy diagonal dealer sash on jacket front & back
    for i in range(8):
        x = 6 + i
        y = 46 + i
        if 6 <= x < 14 and 44 <= y < 60:
            px[x, y] = rgba(GRANATE)
            if y + 1 < 60:
                px[x, y + 1] = rgba(GOLD)
    # Sleek purple croupier pillbox cap with chip emblem (NO wide brim)
    paint_hat_cap(px, VIOLET_DEEP, GOLD, IVORY, height=4)
    px[44, 9] = rgba(CRIMSON); px[43, 10] = rgba(GOLD)


def skin_banker(px):
    # Deep Emerald banker tailcoat + golden pocket watch chain + brass monocle + BRIMMED TOP HAT
    paint_common_garment(px, EMERALD, IVORY, EMERALD_DEEP, GOLD, DARK_WALNUT, GOLD, EMERALD)
    # Golden pocket-watch chain curving across waist on jacket front
    for x, y in [(7, 53), (8, 54), (9, 54), (10, 54), (11, 53), (12, 52)]:
        px[x, y] = rgba(GOLD)
    # Green-gold cravat on body front
    fill_rect(px, 25, 27, 27, 30, rgba(EMERALD))
    px[25, 28] = rgba(GOLD)
    # Brass monocle over right eye on hat front (41..43, 13..15)
    for mx, my in [(41, 13), (42, 13), (41, 14), (43, 14), (42, 15)]:
        px[mx, my] = rgba(GOLD)
    px[42, 14] = (170, 232, 248, 175)  # subtle translucent glass lens
    # Tall emerald-dark top hat + WIDE BRIM (hat_rim active!)
    paint_hat_cap(px, EMERALD_DEEP, GOLD, GOLD, height=5)
    paint_hat_brim(px, EMERALD_DEEP, GOLD, BRASS)


def skin_prize_dealer(px):
    # Imperial Granate gala master coat + ivory ceremonial gloves + golden trophy sash + WIDE GALA HAT
    paint_common_garment(px, GRANATE_DEEP, IVORY, GOLD, GOLD, DARK_WALNUT, IVORY, GRANATE)
    # Ornate gold-and-ivory royal prize sash on jacket front
    for i in range(8):
        px[13 - i, 45 + i] = rgba(GOLD)
        if 46 + i < 62:
            px[13 - i, 46 + i] = rgba(IVORY)
    # Golden trophy crest emblem on back of coat (22..26, 48..54)
    fill_rect(px, 22, 48, 26, 51, rgba(GOLD))
    fill_rect(px, 23, 51, 25, 53, rgba(BRASS))
    fill_rect(px, 22, 53, 26, 54, rgba(GOLD))
    # Ceremonial white gloves on folded arms
    fill_rect(px, 44, 42, 52, 46, rgba(IVORY))
    fill_rect(px, 46, 42, 50, 46, rgba(GOLD))
    # Wide imperial gala hat (hat_rim active with crimson/gold star band!)
    paint_hat_cap(px, GRANATE, GOLD, IVORY, height=5)
    paint_hat_brim(px, GRANATE_DEEP, GOLD, IVORY)


def skin_tm_instructor(px):
    # Violet-Cyan academic scholar robe + cyan circuit-disc trim + glowing cyan scholar goggles/headband
    paint_common_garment(px, VIOLET_DEEP, IVORY, VIOLET, CYAN, CHARCOAL, CYAN, VIOLET_DEEP)
    # Glowing cyan academic stole stripes down jacket front
    fill_rect(px, 7, 44, 8, 62, rgba(CYAN))
    fill_rect(px, 12, 44, 13, 62, rgba(CYAN))
    # TM disc emblem on back of robe (22..26, 49..53)
    fill_rect(px, 22, 49, 26, 53, rgba(CYAN))
    fill_rect(px, 23, 50, 25, 52, rgba(GOLD))
    # Scholar headband + cyan-lensed goggles on hat (NO wide brim)
    paint_hat_cap(px, VIOLET_DEEP, CYAN, GOLD, height=4)
    # Cyan dual goggles on forehead (41..43, 12..14 and 45..47, 12..14)
    fill_rect(px, 41, 11, 43, 13, rgba(CYAN))
    fill_rect(px, 45, 11, 47, 13, rgba(CYAN))
    px[43, 12] = rgba(GOLD); px[44, 12] = rgba(GOLD)


def skin_battle_gear(px):
    # Charcoal-Red tactical battle trainer coat + brass shoulder pauldrons + diagonal ammo bandolier + tactical visor helm
    paint_common_garment(px, CHARCOAL, CRIMSON, DARK_WALNUT, CRIMSON, CHARCOAL, CRIMSON, CHARCOAL)
    # Brass & crimson armored pauldrons on upper arms top & shoulder
    fill_rect(px, 48, 22, 52, 26, rgba(CRIMSON))
    fill_rect(px, 44, 26, 60, 28, rgba(BRASS))
    # Diagonal tactical belt/bandolier with brass pouches across jacket front
    for i in range(8):
        px[6 + i, 45 + i] = rgba(DARK_WALNUT)
        if i % 2 == 0 and 46 + i < 62:
            px[6 + i, 46 + i] = rgba(GOLD)
    # Crimson tactical trim on coat hem & folded gauntlets
    fill_rect(px, 0, 62, 28, 64, rgba(CRIMSON))
    fill_rect(px, 44, 42, 52, 46, rgba(CHARCOAL))
    fill_rect(px, 45, 43, 51, 45, rgba(CRIMSON))
    # Tactical red-charcoal visor helmet (NO wide brim -> sharp helmet profile, eyes unobstructed!)
    paint_hat_cap(px, CHARCOAL, CRIMSON, GOLD, height=4, visor_rgb=CRIMSON)
    fill_rect(px, 42, 8, 46, 11, rgba(CRIMSON))  # center tactical crest


def skin_snackmaster(px):
    # Ivory-Cream double-breasted chef coat + emerald neckerchief + forest-green waist apron + TALL IVORY CHEF TOQUE
    paint_common_garment(px, CREAM, IVORY, CHEF_GREEN, BRASS, DARK_WALNUT, CHEF_GREEN, CREAM)
    # Double-breasted brass buttons on chef coat front
    for y in (48, 51, 54):
        px[8, y] = rgba(BRASS); px[11, y] = rgba(BRASS)
    # Forest-green chef neckerchief at collar
    fill_rect(px, 23, 26, 29, 29, rgba(CHEF_GREEN))
    fill_rect(px, 25, 29, 27, 31, rgba(CHEF_GREEN))
    # Emerald waist apron over lower jacket (y=55..64)
    fill_textured(px, 6, 55, 14, 64, CHEF_GREEN, 0.05)
    fill_rect(px, 6, 55, 14, 56, rgba(GOLD))
    # Tall fluted ivory chef's toque on hat (NO wide brim -> unmistakable chef crown!)
    paint_hat_cap(px, IVORY, CHEF_GREEN, GOLD, height=6)
    # Vertical toque pleats around hat crown
    for x in (33, 35, 37, 39, 41, 43, 45, 47, 49, 51, 53, 55, 57, 59, 61, 63):
        for y in range(8, 13):
            px[x, y] = shade(CREAM, 0.90)


def skin_mr_lucky(px):
    # Royal Violet & Cyan star-spangled showman coat + radiant star medallion + WIDE MAGICIAN HAT
    paint_common_garment(px, VIOLET, CYAN, VIOLET_DEEP, GOLD, VIOLET_DEEP, CYAN, VIOLET)
    # Gold & cyan star spangles dotted across coat front & back
    for sx, sy in [(7, 47), (12, 50), (7, 58), (12, 60), (22, 47), (25, 52), (21, 58), (26, 60)]:
        px[sx, sy] = rgba(GOLD)
        if sy + 1 < 64:
            px[sx, sy + 1] = rgba(CYAN)
    # Radiant golden star medallion on chest
    fill_rect(px, 25, 28, 27, 30, rgba(GOLD))
    px[26, 27] = rgba(CYAN); px[26, 30] = rgba(CYAN)
    # Checkered gold-violet showman cuffs on folded arms
    for x in range(44, 52):
        for y in range(42, 46):
            px[x, y] = rgba(GOLD if (x + y) % 2 == 0 else VIOLET_DEEP)
    # Tall showman hat + WIDE BRIM with cyan-gold star band!
    paint_hat_cap(px, VIOLET_DEEP, CYAN, GOLD, height=5)
    fill_rect(px, 43, 9, 45, 11, rgba(GOLD))
    px[44, 10] = rgba(CYAN)
    paint_hat_brim(px, VIOLET_DEEP, GOLD, CYAN)


ROLES = [
    ("royale_cashier",       "Cashier",       skin_cashier,      False),
    ("royale_chip_dealer",   "Chip Dealer",   skin_chip_dealer,  False),
    ("royale_banker",        "Banker",        skin_banker,       True),
    ("royale_prize_dealer",  "Prize Dealer",  skin_prize_dealer, True),
    ("royale_tm_instructor", "TM Instructor", skin_tm_instructor,False),
    ("royale_battle_gear",   "Battle Gear",   skin_battle_gear,  False),
    ("royale_snackmaster",   "Snackmaster",   skin_snackmaster,  False),
    ("royale_mr_lucky",      "Mr. Lucky",     skin_mr_lucky,     True),
]


def render_front_composite(overlay: Image.Image, biome_skin_rgb, biome_robe_rgb):
    """Synthesizes a 16x32 pixel front-view preview of the villager over a biome base for 32px legibility testing."""
    canvas = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    # Villager base head (4..12, 2..12) + eyes + nose + biome robe
    d.rectangle((4, 2, 11, 11), fill=biome_skin_rgb + (255,))
    d.rectangle((5, 6, 6, 7), fill=(48, 86, 48, 255))
    d.rectangle((9, 6, 10, 7), fill=(48, 86, 48, 255))
    d.rectangle((7, 7, 8, 10), fill=shade(biome_skin_rgb, 0.86))
    d.rectangle((4, 12, 11, 31), fill=biome_robe_rgb + (255,))

    ov = overlay.load()
    cpx = canvas.load()

    def blit(src_x, src_y, dst_x, dst_y, w, h):
        for dy in range(h):
            for dx in range(w):
                p = ov[src_x + dx, src_y + dy]
                if p[3] > 0 and 0 <= dst_x + dx < 16 and 0 <= dst_y + dy < 32:
                    if p[3] == 255:
                        cpx[dst_x + dx, dst_y + dy] = p
                    else:
                        bg = cpx[dst_x + dx, dst_y + dy]
                        a = p[3] / 255.0
                        cpx[dst_x + dx, dst_y + dy] = (
                            int(p[0]*a + bg[0]*(1-a)),
                            int(p[1]*a + bg[1]*(1-a)),
                            int(p[2]*a + bg[2]*(1-a)), 255)

    # Legs front (4..8, 26..38) -> (4..8, 20..32) and mirrored (8..12, 20..32)
    blit(4, 26, 4, 20, 4, 12)
    blit(4, 26, 8, 20, 4, 12)
    # Body front (22..30, 26..38) -> (4..12, 12..24)
    blit(22, 26, 4, 12, 8, 12)
    # Jacket front (6..14, 44..64) -> (4..12, 12..32)
    blit(6, 44, 4, 12, 8, 20)
    # Upper arms (48..52, 26..34) -> (2..6, 13..20) & (10..14, 13..20) + folded center (44..52, 42..46) -> (4..12, 17..21)
    blit(48, 26, 2, 13, 3, 7)
    blit(48, 26, 11, 13, 3, 7)
    blit(44, 42, 4, 17, 8, 4)
    # Hat front (40..48, 8..18) -> (4..12, 2..12)
    blit(40, 8, 4, 2, 8, 10)
    # Hat rim projection if present (check alpha in 31..47, 48..64)
    has_rim = any(ov[x, y][3] > 0 for y in range(48, 64) for x in range(31, 47))
    if has_rim:
        rim_col = ov[32, 49]
        edge_col = ov[31, 48]
        for x in range(1, 15):
            cpx[x, 6] = rim_col if 2 <= x <= 13 else edge_col
            cpx[x, 5] = edge_col
    return canvas


def main():
    export_uv_map_and_csv()
    valid_mask = build_valid_overlay_mask()
    TEX_VILLAGER.mkdir(parents=True, exist_ok=True)
    TEX_ZOMBIE.mkdir(parents=True, exist_ok=True)
    EV_SRC.mkdir(parents=True, exist_ok=True)

    mcmeta_content = '{\n  "villager": {\n    "hat": "full"\n  }\n}\n'
    generated = []

    for role_id, label, painter, expects_brim in ROLES:
        img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        px = img.load()
        painter(px)

        # Strict UV & Alpha gate verification: ZERO pixels outside valid overlay regions!
        illegal = []
        opaque_count = 0
        for y in range(64):
            for x in range(64):
                if px[x, y][3] > 0:
                    opaque_count += 1
                    if not valid_mask[y][x]:
                        illegal.append((x, y))
        assert not illegal, f"{role_id} has {len(illegal)} pixels outside valid 1.21.1 VillagerModel UV regions: {illegal[:10]}"
        assert opaque_count > 300, f"{role_id} has too few opaque pixels ({opaque_count})"

        # Save to villager & zombie_villager profession folders + editable source folder
        for target_dir in (TEX_VILLAGER, TEX_ZOMBIE):
            img.save(target_dir / f"{role_id}.png")
            (target_dir / f"{role_id}.png.mcmeta").write_text(mcmeta_content, encoding="utf-8")
        img.save(EV_SRC / f"{role_id}_64x64_source.png")
        generated.append((role_id, label, img, opaque_count, expects_brim))
        print(f"Generated & UV-verified {role_id}.png ({opaque_count} opaque px, brim={expects_brim})")

    # Build 8x contact sheet (zoomed 64x64 UV textures)
    cell = 256
    sheet = Image.new("RGB", (cell * 4 + 50, cell * 2 + 130), (20, 16, 26))
    sd = ImageDraw.Draw(sheet)
    sd.rectangle((0, 0, sheet.width, 60), fill=(36, 20, 32))
    sd.line((0, 59, sheet.width, 59), fill=(229, 191, 94), width=2)
    sd.text((18, 16), "CASINOMON ROYALE — 8 ORIGINAL 64x64 VILLAGER PROFESSION OVERLAYS (F2)",
            fill=(252, 236, 188), font=get_font(18, True))
    for i, (role_id, label, img, cnt, brim) in enumerate(generated):
        col, row = i % 4, i // 4
        x0 = 10 + col * (cell + 10)
        y0 = 76 + row * (cell + 26)
        # Checkerboard background for alpha visibility
        bg = Image.new("RGB", (cell, cell), (36, 32, 44))
        bd = ImageDraw.Draw(bg)
        for cy in range(0, cell, 16):
            for cx in range(0, cell, 16):
                if ((cx // 16) + (cy // 16)) % 2 == 1:
                    bd.rectangle((cx, cy, cx + 15, cy + 15), fill=(48, 44, 58))
        zoomed = img.resize((cell, cell), Image.Resampling.NEAREST)
        bg.paste(zoomed, (0, 0), zoomed)
        sheet.paste(bg, (x0, y0))
        sd.rectangle((x0, y0, x0 + cell - 1, y0 + cell - 1), outline=(229, 191, 94), width=1)
        tag = f"{label} ({'Brimmed' if brim else 'Fitted'} | {cnt}px)"
        sd.text((x0 + 4, y0 + cell + 4), tag, fill=(246, 236, 212), font=get_font(11, True))
    sheet.save(EV_UV / "skins_contact_sheet_8x.png")

    # Build 32px-height legibility & biome compatibility matrix (plains, desert, jungle, snow)
    biomes = [
        ("Plains", (184, 140, 112), (118, 84, 58)),
        ("Desert", (176, 130, 102), (206, 178, 118)),
        ("Jungle", (166, 118,  92), ( 78, 126,  64)),
        ("Snow",   (194, 152, 128), ( 94, 146, 178)),
    ]
    mat = Image.new("RGB", (980, 560), (22, 18, 28))
    md = ImageDraw.Draw(mat)
    md.rectangle((0, 0, mat.width, 58), fill=(36, 20, 32))
    md.line((0, 57, mat.width, 57), fill=(229, 191, 94), width=2)
    md.text((18, 16), "F2 LEGIBILITY (32px HEIGHT) & BIOME OVERLAY MATRIX — 8 ROLES x 4 BIOMES",
            fill=(252, 236, 188), font=get_font(17, True))

    for col, (role_id, label, img, _, _) in enumerate(generated):
        cx = 110 + col * 106
        md.text((cx, 72), label, fill=(248, 232, 184), font=get_font(11, True))
        for row, (bname, skin_rgb, robe_rgb) in enumerate(biomes):
            cy = 104 + row * 108
            if col == 0:
                md.text((16, cy + 36), bname, fill=(215, 208, 224), font=get_font(13, True))
            comp = render_front_composite(img, skin_rgb, robe_rgb)
            # 1x (32px tall) + 3x (96px tall) side-by-side
            big = comp.resize((48, 96), Image.Resampling.NEAREST)
            mat.paste(big, (cx, cy), big)
            mat.paste(comp, (cx + 56, cy + 32), comp)
            md.text((cx + 54, cy + 68), "32px", fill=(150, 145, 165), font=get_font(9, False))

    mat.save(EV_UV / "skins_legibility_32px.png")
    print(f"Saved contact sheet & 32px biome legibility matrix in {EV_UV}")


if __name__ == "__main__":
    main()
