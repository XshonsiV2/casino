#!/usr/bin/env python3
"""Generate original 32x32 pixel-art textures and item models for Casinomon Royale Merchants."""
from __future__ import annotations

import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

WT = Path("/home/xshonsi/.codex/worktrees/merchant-completion/Cobble-Royale")
ASSETS = WT / "src/main/resources/assets/cobbleroyale"
ITEM_TEX = ASSETS / "textures/item"
GUI_TEX = ASSETS / "textures/gui/merchant"
ITEM_MODELS = ASSETS / "models/item"
EV_SHEET = WT / "docs/evidence/v1.0.0-merchant-completion/screenshots/v4_art_items_contact_sheet.png"

ITEM_TEX.mkdir(parents=True, exist_ok=True)
GUI_TEX.mkdir(parents=True, exist_ok=True)
ITEM_MODELS.mkdir(parents=True, exist_ok=True)
EV_SHEET.parent.mkdir(parents=True, exist_ok=True)


def clamp(v: int) -> int:
    return max(0, min(255, int(v)))


def shade(rgb: tuple[int, int, int], factor: float, alpha: int = 255) -> tuple[int, int, int, int]:
    return (clamp(rgb[0] * factor), clamp(rgb[1] * factor), clamp(rgb[2] * factor), alpha)


def mix(c1: tuple[int, int, int], c2: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return (
        clamp(c1[0] * (1 - t) + c2[0] * t),
        clamp(c1[1] * (1 - t) + c2[1] * t),
        clamp(c1[2] * (1 - t) + c2[2] * t),
    )


def write_item_model(item_id: str) -> None:
    model = {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"cobbleroyale:item/{item_id}"},
    }
    (ITEM_MODELS / f"{item_id}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")


def draw_capsule(
    top_rgb: tuple[int, int, int],
    bot_rgb: tuple[int, int, int],
    band_rgb: tuple[int, int, int],
    core_rgb: tuple[int, int, int],
    style: str,
) -> Image.Image:
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = im.load()
    cx, cy, r = 15.5, 16.5, 11.2
    gold_hi = (255, 228, 132)
    gold_mid = (218, 174, 68)
    gold_dk = (128, 88, 28)
    outline = (26, 18, 30, 255)

    for y in range(32):
        for x in range(32):
            dx = x - cx
            dy = y - cy
            d = math.hypot(dx, dy)
            if d > r + 1.15:
                continue
            if d > r:
                px[x, y] = outline
                continue

            # Spherical light direction from top-left
            nx = dx / r
            ny = dy / r
            nz = math.sqrt(max(0.0, 1.0 - nx * nx - ny * ny))
            lit = 0.52 + 0.58 * max(0.0, (-0.42 * nx - 0.52 * ny + 0.74 * nz))
            spec = max(0.0, (-0.48 * nx - 0.58 * ny + 0.66 * nz)) ** 9

            if abs(dy) <= 1.7:
                col = mix(band_rgb, gold_hi, 0.25 if dy < 0 else 0.0)
                if abs(dy) > 1.25:
                    col = mix(col, (30, 20, 32), 0.55)
            elif dy < 0:
                col = top_rgb
                if style == "uncommon" and abs(dx) > 4.2 and dy < -2.2 and dy > -8.0 and abs(abs(dx) - (6.8 - abs(dy + 4.5) * 0.45)) < 1.65:
                    col = (214, 52, 68)
                elif style == "rare" and (abs(dx) < 2.1 and dy < -2.5 or (abs(dy + 6.5) < 1.5 and abs(dx) < 6.8)):
                    col = gold_mid
                elif style == "ultrarare":
                    if math.hypot(abs(dx) - 6.2, dy + 5.6) < 2.6:
                        col = (214, 96, 178)
                    elif abs(dx) < 1.3 and dy < -3.0 and dy > -8.0:
                        col = gold_hi
                    elif abs(abs(dx) - 2.6) < 1.0 and dy < -3.0 and dy > -7.5:
                        col = gold_hi
                elif style == "legendary":
                    if abs(dx) < 1.3 and dy < -2.5 or abs(dy + 5.8) < 1.1 and abs(dx) < 6.5:
                        col = gold_hi
                elif style == "bonus":
                    if abs(dy + 2.5) < 1.1:
                        col = (205, 42, 62)
            else:
                col = bot_rgb
                if style == "legendary" and abs(dx) < 1.2 and dy > 3.5:
                    col = gold_mid

            col = mix(col, (255, 250, 236), min(0.7, spec * 0.85))
            px[x, y] = shade(col, lit)

    # Central ornate Royale clasp & glowing core
    for y in range(11, 23):
        for x in range(10, 22):
            d = math.hypot(x - cx, y - cy)
            if 3.4 <= d <= 4.6:
                px[x, y] = outline
            elif 2.3 <= d < 3.4:
                f = 1.12 if (y < cy and x < cx) else 0.85
                px[x, y] = shade(gold_mid, f)
            elif d < 2.3:
                f = 1.25 if (x <= cx and y <= cy) else 0.92
                px[x, y] = shade(core_rgb, f)
    px[14, 15] = (255, 255, 255, 255)

    # Top Royale crown finial for all capsules (larger for ultrarare/legendary)
    crown_h = 4 if style in ("ultrarare", "legendary") else 3
    draw = ImageDraw.Draw(im)
    if crown_h == 4:
        pts = [(11, 6), (11, 2), (13, 4), (15, 1), (16, 1), (18, 4), (20, 2), (20, 6)]
        draw.polygon(pts, fill=gold_mid + (255,), outline=outline)
        px[15, 2] = (255, 248, 192, 255)
        px[16, 2] = (255, 248, 192, 255)
        px[15, 4] = core_rgb + (255,)
        px[16, 4] = core_rgb + (255,)
    else:
        draw.rectangle([13, 3, 18, 5], fill=gold_mid + (255,), outline=outline)
        px[15, 4] = gold_hi + (255,)
        px[16, 4] = gold_hi + (255,)
    return im


def draw_badge_frame(bg_rgb: tuple[int, int, int], rim_rgb: tuple[int, int, int] = (224, 178, 72)) -> Image.Image:
    """Luxury octagonal gilded Casinomon Royale medallion base."""
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = im.load()
    cx, cy = 15.5, 16.0
    outline = (24, 16, 28, 255)
    for y in range(32):
        for x in range(32):
            dx = abs(x - cx)
            dy = abs(y - cy)
            # Rounded octagon distance
            oct_d = max(dx, dy, (dx + dy) * 0.72)
            if oct_d > 13.8:
                continue
            if oct_d > 12.6:
                px[x, y] = outline
            elif oct_d > 10.6:
                # Beveled gold rim
                bevel = 1.18 if (x + y < 31) else 0.76
                px[x, y] = shade(rim_rgb, bevel)
            elif oct_d > 9.9:
                px[x, y] = outline
            else:
                # Velvet radial gradient
                radial = 1.08 - 0.34 * (math.hypot(dx, dy) / 10.5)
                px[x, y] = shade(bg_rgb, radial)
    # Top miniature Royale crown stud
    draw = ImageDraw.Draw(im)
    draw.polygon([(12, 4), (12, 1), (14, 3), (16, 1), (18, 3), (19, 1), (19, 4)],
                 fill=(238, 196, 86, 255), outline=outline)
    return im


def draw_contract_card(accent_rgb: tuple[int, int, int]) -> Image.Image:
    """Ornate Royale velvet & gold charter card for Direct Featured Pokemon contracts."""
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(im)
    outline = (22, 14, 26, 255)
    gold = (228, 184, 78, 255)
    gold_hi = (255, 228, 142, 255)
    gold_dk = (146, 102, 34, 255)
    # Outer card body
    draw.rectangle([3, 2, 28, 29], fill=gold, outline=outline)
    draw.rectangle([4, 3, 27, 28], fill=(32, 22, 40, 255), outline=gold_dk)
    # Inner velvet portrait well
    draw.rectangle([6, 5, 25, 23], fill=shade(accent_rgb, 0.42), outline=gold)
    draw.line([4, 3, 27, 3], fill=gold_hi)
    draw.line([4, 3, 4, 28], fill=gold_hi)
    # Footer gold ribbon + crimson wax Poke-seal
    draw.rectangle([6, 25, 20, 26], fill=(238, 214, 152, 255))
    draw.ellipse([21, 22, 27, 28], fill=(198, 42, 60, 255), outline=outline)
    draw.line([22, 25, 26, 25], fill=(26, 18, 30, 255))
    im.putpixel((24, 25), (255, 240, 200, 255))
    return im


def draw_pokemon_portrait(im: Image.Image, species: str, ox: int = 0, oy: int = 0) -> None:
    """Draw unmistakable, cleanly shaded pixel-art portrait of each iconic Pokemon."""
    d = ImageDraw.Draw(im)
    blk = (24, 18, 28, 255)
    wht = (248, 246, 242, 255)

    def e(x0, y0, x1, y1, fill, outline=blk):
        d.ellipse([x0 + ox, y0 + oy, x1 + ox, y1 + oy], fill=fill, outline=outline)

    def r(x0, y0, x1, y1, fill, outline=blk):
        d.rectangle([x0 + ox, y0 + oy, x1 + ox, y1 + oy], fill=fill, outline=outline)

    def poly(pts, fill, outline=blk):
        d.polygon([(x + ox, y + oy) for x, y in pts], fill=fill, outline=outline)

    def p(x, y, col):
        im.putpixel((x + ox, y + oy), col)

    if species == "eevee":
        brn = (176, 118, 66, 255)
        brn_dk = (122, 76, 38, 255)
        crm = (244, 226, 184, 255)
        crm_sh = (212, 186, 138, 255)
        # Tall fox ears
        poly([(10, 14), (7, 6), (11, 7), (14, 12)], brn)
        poly([(9, 12), (8, 8), (11, 9)], brn_dk, None)
        poly([(21, 14), (24, 6), (20, 7), (17, 12)], brn)
        poly([(22, 12), (23, 8), (20, 9)], brn_dk, None)
        # Fluffy cream neck mane
        e(9, 18, 22, 24, crm)
        poly([(10, 21), (13, 24), (16, 22), (19, 24), (21, 21)], crm_sh, None)
        # Rounded head
        e(10, 11, 21, 20, brn)
        p(13, 12, (206, 148, 92, 255))
        p(14, 12, (206, 148, 92, 255))
        # Expressive eyes & nose
        r(12, 14, 13, 16, blk, None)
        r(18, 14, 19, 16, blk, None)
        p(12, 14, wht)
        p(18, 14, wht)
        p(15, 17, blk)
        p(16, 17, blk)

    elif species == "dratini":
        blu = (108, 166, 232, 255)
        blu_hi = (154, 204, 252, 255)
        blu_dk = (66, 112, 182, 255)
        # Coiled body
        e(8, 18, 23, 24, blu)
        e(11, 20, 20, 23, wht, None)
        # White wing-ears
        poly([(10, 13), (6, 10), (7, 15), (10, 16)], wht)
        poly([(21, 13), (25, 10), (24, 15), (21, 16)], wht)
        # Head
        e(10, 9, 21, 19, blu)
        p(13, 10, blu_hi)
        # Forehead white gem
        r(15, 11, 16, 12, wht, None)
        # Round white snout
        e(12, 15, 19, 20, wht)
        # Eyes
        r(12, 13, 13, 14, (54, 34, 86, 255), None)
        r(18, 13, 19, 14, (54, 34, 86, 255), None)
        p(12, 13, wht)
        p(18, 13, wht)
        p(10, 21, blu_dk)

    elif species == "scyther":
        grn = (82, 184, 86, 255)
        grn_hi = (132, 224, 124, 255)
        slv = (232, 238, 244, 255)
        slv_sh = (168, 182, 196, 255)
        # Twin curved silver scythes framing portrait
        poly([(6, 18), (8, 9), (11, 11), (9, 21)], slv)
        poly([(25, 18), (23, 9), (20, 11), (22, 21)], slv)
        d.line([(8 + ox, 12 + oy), (8 + ox, 19 + oy)], fill=slv_sh)
        d.line([(23 + ox, 12 + oy), (23 + ox, 19 + oy)], fill=slv_sh)
        # Triple head crest
        poly([(15, 11), (13, 6), (16, 9), (18, 6), (17, 11)], grn)
        # Angular green dragon-mantis head
        poly([(11, 12), (16, 10), (21, 12), (19, 21), (16, 23), (13, 21)], grn)
        p(15, 12, grn_hi)
        p(16, 12, grn_hi)
        # Fierce golden eyes
        r(12, 15, 14, 16, (250, 216, 72, 255), None)
        r(17, 15, 19, 16, (250, 216, 72, 255), None)
        p(13, 15, blk)
        p(18, 15, blk)

    elif species == "rotom":
        org = (242, 128, 48, 255)
        org_hi = (255, 178, 96, 255)
        cyn = (92, 226, 248, 255)
        cyn_hi = (188, 248, 255, 255)
        # Crackling electric cyan zigzag arms
        poly([(6, 15), (9, 12), (10, 15), (7, 19), (11, 17)], cyn)
        poly([(25, 15), (22, 12), (21, 15), (24, 19), (20, 17)], cyn)
        # Cyan glow halo
        e(10, 10, 21, 22, cyn, None)
        # Orange plasma spire & body
        poly([(14, 12), (16, 6), (18, 12)], org)
        e(11, 11, 20, 21, org)
        p(14, 12, org_hi)
        # Signature blue-rimmed eyes & grin
        r(13, 14, 14, 16, cyn_hi, None)
        r(17, 14, 18, 16, cyn_hi, None)
        p(13, 15, (32, 64, 138, 255))
        p(18, 15, (32, 64, 138, 255))
        d.line([(14 + ox, 18 + oy), (17 + ox, 18 + oy)], fill=wht)

    elif species == "ditto":
        pnk = (212, 142, 216, 255)
        pnk_hi = (240, 188, 244, 255)
        pnk_sh = (164, 96, 172, 255)
        # Iconic wavy blob silhouette
        poly([(8, 21), (8, 15), (10, 11), (13, 12), (16, 9), (19, 12), (22, 11), (24, 16), (23, 21), (19, 23), (12, 23)], pnk)
        d.line([(11 + ox, 21 + oy), (20 + ox, 21 + oy)], fill=pnk_sh)
        p(11, 13, pnk_hi)
        p(12, 13, pnk_hi)
        p(15, 11, pnk_hi)
        # Iconic dot eyes & wide smile
        p(13, 15, blk)
        p(18, 15, blk)
        d.line([(12 + ox, 17 + oy), (19 + ox, 17 + oy)], fill=blk)
        p(11, 16, blk)
        p(20, 16, blk)

    elif species == "porygon":
        pnk = (232, 108, 134, 255)
        pnk_hi = (252, 156, 174, 255)
        cyn = (86, 198, 216, 255)
        cyn_sh = (48, 142, 166, 255)
        # Geometric polygonal body (cyan chest + pink head + polygonal beak)
        poly([(9, 17), (14, 15), (22, 17), (20, 23), (11, 23)], cyn)
        poly([(10, 17), (13, 22), (11, 22)], cyn_sh, None)
        poly([(10, 10), (18, 8), (22, 12), (19, 17), (11, 16)], pnk)
        poly([(11, 10), (17, 9), (17, 12), (12, 12)], pnk_hi, None)
        # Pointed cyan polygonal beak
        poly([(19, 12), (25, 14), (20, 16)], cyn)
        # Geometric hexagonal eye
        r(15, 12, 17, 14, wht, blk)
        p(16, 13, blk)

    elif species == "litwick":
        wax = (242, 240, 246, 255)
        wax_sh = (194, 190, 212, 255)
        flm = (138, 112, 242, 255)
        flm_in = (198, 186, 255, 255)
        # Violet ghost flame
        poly([(13, 13), (15, 6), (17, 9), (19, 7), (18, 13)], flm)
        r(15, 9, 16, 12, flm_in, None)
        # Melted wax body
        r(10, 13, 21, 23, wax)
        poly([(10, 13), (12, 17), (14, 14), (17, 18), (21, 14), (21, 13)], wax_sh, None)
        # Single bright glowing yellow eye
        r(16, 17, 18, 19, (250, 214, 58, 255), blk)

    elif species == "staryu":
        brz = (196, 142, 72, 255)
        brz_hi = (232, 186, 104, 255)
        gld = (242, 206, 92, 255)
        rby = (224, 42, 62, 255)
        # 5-pointed star
        pts = []
        for i in range(10):
            ang = math.radians(-90 + i * 36)
            rad = 9.0 if i % 2 == 0 else 4.0
            pts.append((round(15.5 + math.cos(ang) * rad), round(16.0 + math.sin(ang) * rad)))
        poly(pts, brz)
        p(15, 10, brz_hi)
        p(16, 10, brz_hi)
        # Gold center bezel + ruby core
        e(12, 13, 19, 20, gld)
        e(14, 15, 17, 18, rby, None)
        p(15, 15, (255, 172, 182, 255))

    elif species == "bellsprout":
        yel = (238, 208, 72, 255)
        yel_sh = (196, 158, 42, 255)
        grn = (76, 176, 72, 255)
        pnk = (226, 108, 136, 255)
        # Leaves & stem
        poly([(14, 18), (8, 15), (9, 20), (14, 21)], grn)
        poly([(17, 18), (23, 15), (22, 20), (17, 21)], grn)
        r(15, 16, 16, 23, (148, 112, 62, 255))
        # Golden bell head
        e(10, 8, 20, 17, yel)
        e(17, 11, 22, 15, pnk)
        p(14, 12, blk)
        p(15, 12, blk)
        p(12, 15, yel_sh)

    elif species == "tyrogue":
        skn = (208, 172, 184, 255)
        skn_hi = (234, 204, 214, 255)
        brn = (138, 92, 64, 255)
        # Triple spiky hair crest
        poly([(11, 11), (10, 6), (13, 9), (16, 6), (18, 9), (21, 6), (20, 11)], skn)
        # Head & martial collar
        e(10, 10, 21, 19, skn)
        p(13, 11, skn_hi)
        r(11, 19, 20, 23, brn)
        r(13, 20, 18, 21, (238, 196, 78, 255), None)
        # Fierce determined eyes
        r(12, 13, 14, 15, wht, blk)
        r(17, 13, 19, 15, wht, blk)
        p(13, 14, (192, 48, 56, 255))
        p(18, 14, (192, 48, 56, 255))


def draw_gui_fallback(kind: str) -> Image.Image:
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    blk = (24, 18, 28, 255)
    gld = (232, 190, 82, 255)
    if kind in ("icon_tm_attack", "icon_tm_status"):
        base = (196, 54, 72, 255) if kind == "icon_tm_attack" else (72, 176, 214, 255)
        hi = (252, 138, 148, 255) if kind == "icon_tm_attack" else (158, 232, 252, 255)
        d.ellipse([4, 4, 27, 27], fill=base, outline=blk)
        d.ellipse([6, 6, 25, 25], fill=base, outline=gld)
        d.line([(9, 9), (22, 22)], fill=hi, width=2)
        d.ellipse([12, 12, 19, 19], fill=(32, 24, 40, 255), outline=gld)
        d.ellipse([14, 14, 17, 17], fill=(0, 0, 0, 0), outline=blk)
    elif kind == "icon_curry":
        d.ellipse([5, 14, 26, 26], fill=(176, 126, 52, 255), outline=blk)
        d.ellipse([6, 12, 25, 20], fill=(214, 132, 42, 255), outline=gld)
        d.ellipse([10, 14, 15, 18], fill=(242, 236, 214, 255), outline=None)
        d.ellipse([17, 14, 21, 17], fill=(82, 168, 72, 255), outline=None)
        # Steam curls
        d.line([(12, 10), (11, 7), (13, 5)], fill=(238, 234, 244, 190))
        d.line([(18, 10), (19, 7), (17, 5)], fill=(238, 234, 244, 190))
    elif kind == "icon_sandwich":
        d.polygon([(5, 18), (16, 10), (27, 18), (16, 24)], fill=(232, 188, 114, 255), outline=blk)
        d.polygon([(6, 19), (16, 24), (26, 19), (26, 22), (16, 27), (6, 22)], fill=(94, 182, 74, 255), outline=blk)
        d.line([(8, 22), (16, 26), (24, 22)], fill=(214, 62, 62, 255))
        d.line([(16, 4), (16, 14)], fill=gld, width=2)
        d.ellipse([14, 3, 18, 7], fill=(208, 46, 62, 255), outline=blk)
    else:  # icon_dessert
        d.ellipse([5, 21, 26, 27], fill=(236, 232, 242, 255), outline=blk)
        d.polygon([(9, 23), (11, 13), (20, 13), (22, 23)], fill=(248, 214, 118, 255), outline=blk)
        d.polygon([(11, 13), (20, 13), (21, 16), (10, 16)], fill=(168, 82, 34, 255), outline=blk)
        d.ellipse([14, 9, 18, 13], fill=(216, 44, 64, 255), outline=blk)
    return im


def main() -> None:
    generated: list[tuple[str, Image.Image]] = []

    capsules = [
        ("royale_capsule_common", (198, 44, 58), (238, 230, 214), (218, 174, 68), (250, 244, 224), "common"),
        ("royale_capsule_uncommon", (46, 116, 212), (236, 232, 222), (222, 178, 70), (112, 226, 248), "uncommon"),
        ("royale_capsule_rare", (46, 42, 56), (226, 220, 210), (228, 184, 74), (252, 198, 72), "rare"),
        ("royale_capsule_ultrarare", (118, 52, 168), (236, 226, 244), (234, 192, 78), (228, 132, 255), "ultrarare"),
        ("royale_capsule_legendary", (176, 24, 48), (156, 24, 44), (242, 202, 86), (255, 236, 148), "legendary"),
        ("royale_capsule_bonus", (242, 238, 232), (232, 226, 218), (206, 46, 66), (255, 116, 132), "bonus"),
    ]
    for item_id, top_c, bot_c, band_c, core_c, style in capsules:
        im = draw_capsule(top_c, bot_c, band_c, core_c, style)
        im.save(ITEM_TEX / f"{item_id}.png")
        write_item_model(item_id)
        generated.append((item_id, im))

    pins = [
        ("litwick", (74, 46, 118)),
        ("staryu", (34, 84, 136)),
        ("bellsprout", (46, 108, 62)),
        ("tyrogue", (124, 46, 56)),
        ("scyther", (32, 98, 64)),
        ("eevee", (126, 68, 44)),
        ("dratini", (42, 78, 148)),
        ("rotom", (42, 94, 128)),
        ("ditto", (102, 52, 118)),
        ("porygon", (68, 54, 112)),
    ]
    for sp, bg in pins:
        item_id = f"royale_pin_{sp}"
        im = draw_badge_frame(bg)
        draw_pokemon_portrait(im, sp, 0, 0)
        im.save(ITEM_TEX / f"{item_id}.png")
        write_item_model(item_id)
        generated.append((item_id, im))

    contracts = [
        ("eevee", (164, 96, 58)),
        ("scyther", (54, 142, 72)),
        ("dratini", (64, 116, 198)),
        ("rotom", (64, 138, 172)),
        ("ditto", (152, 82, 164)),
        ("porygon", (98, 86, 168)),
    ]
    for sp, accent in contracts:
        item_id = f"royale_contract_{sp}"
        im = draw_contract_card(accent)
        draw_pokemon_portrait(im, sp, 0, -2)
        im.save(ITEM_TEX / f"{item_id}.png")
        write_item_model(item_id)
        generated.append((item_id, im))

    gui_icons = ["icon_tm_attack", "icon_tm_status", "icon_curry", "icon_sandwich", "icon_dessert"]
    for gid in gui_icons:
        im = draw_gui_fallback(gid)
        im.save(GUI_TEX / f"{gid}.png")
        generated.append((gid, im))

    # Build 4x zoomed visual QA contact sheet
    cols = 6
    rows = math.ceil(len(generated) / cols)
    cell_w, cell_h = 160, 164
    sheet = Image.new("RGB", (cols * cell_w + 16, rows * cell_h + 44), (24, 18, 30))
    sd = ImageDraw.Draw(sheet)
    sd.text((12, 12), f"Casinomon Royale - {len(generated)} Original 32x32 Pixel-Art Merchant Textures (4x Nearest Preview)", fill=(238, 200, 96))
    for idx, (name, im) in enumerate(generated):
        r, c = divmod(idx, cols)
        x = 8 + c * cell_w
        y = 38 + r * cell_h
        sd.rectangle([x + 2, y + 2, x + cell_w - 4, y + cell_h - 4], fill=(38, 28, 46), outline=(146, 114, 58))
        zoomed = im.resize((128, 128), Image.Resampling.NEAREST)
        sheet.paste(zoomed, (x + 16, y + 8), zoomed)
        sd.text((x + 8, y + 142), name[:22], fill=(242, 232, 206))
    sheet.save(EV_SHEET)
    print(f"Generated {len(generated)} original 32x32 textures + models + contact sheet: {EV_SHEET}")


if __name__ == "__main__":
    main()
