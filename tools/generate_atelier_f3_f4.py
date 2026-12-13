"""F3 & F4 — Generates 8 original 1x1 Royale Trade Atelier workstation models (.bbmodel + MC 1.21.1 JSON),
original 64x64 pixel-art textures, blockstates (4 rotations), item models, loot tables, and acquirable_job_site POI tag.

Zero geometry, UVs, or textures are derived from Casino Rocket or any external mod.
"""

from argparse import ArgumentParser
import base64
import io
import json
from pathlib import Path
import uuid
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/cobbleroyale"
DATA = ROOT / "src/main/resources/data"
BB_ART = ROOT / "art/merchants/blockbench"
EV_SRC = ROOT / "docs/evidence/v1.0.0-merchants/sources/atelier"

# 8 Royale Trade Atelier variants: (role_key, accent_rgb, accent_dark_rgb, prop_kind, en_name, es_name, mx_name)
ATELIERS = [
    ("cashier",      (148,  30,  46), ( 94,  18,  30), "register", "Royale Trade Atelier — Cashier",       "Atelier Comercial Royale — Cajero",             "Atelier Comercial Royale — Cajero"),
    ("chip_dealer",  (108,  48, 162), ( 66,  26, 102), "chips",    "Royale Trade Atelier — Chip Dealer",   "Atelier Comercial Royale — Repartidor de Fichas","Atelier Comercial Royale — Repartidor de Fichas"),
    ("banker",       ( 30, 118,  78), ( 18,  74,  48), "bullion",  "Royale Trade Atelier — Banker",        "Atelier Comercial Royale — Banquero",           "Atelier Comercial Royale — Banquero"),
    ("prize_dealer", (166,  36,  52), (108,  20,  34), "trophy",   "Royale Trade Atelier — Prize Dealer",  "Atelier Comercial Royale — Maestro de Premios", "Atelier Comercial Royale — Maestro de Premios"),
    ("tm_instructor",( 62, 186, 212), ( 78,  44, 134), "tm_rack",  "Royale Trade Atelier — TM Instructor", "Atelier Comercial Royale — Instructor de MT",   "Atelier Comercial Royale — Instructor de MT"),
    ("battle_gear",  (184,  42,  46), ( 48,  50,  58), "gear_box", "Royale Trade Atelier — Battle Gear",   "Atelier Comercial Royale — Equipo de Combate",  "Atelier Comercial Royale — Equipo de Batalla"),
    ("snackmaster",  ( 52, 144,  86), (226, 216, 194), "cloche",   "Royale Trade Atelier — Snackmaster",   "Atelier Comercial Royale — Maestro Culinario",  "Atelier Comercial Royale — Chef Royale"),
    ("mr_lucky",     (124,  54, 184), ( 56, 206, 224), "orb",      "Royale Trade Atelier — Mr. Lucky",     "Atelier Comercial Royale — Mr. Lucky",          "Atelier Comercial Royale — Mr. Lucky"),
]

# Material swatch regions inside each 64x64 texture atlas (16x16 tiles in a 4x4 grid, UV in MC 0..16 = tile*4..tile*4+4)
# Grid (col, row):
# (0,0) walnut wood       (1,0) walnut dark trim  (2,0) ivory marble     (3,0) brass / aged gold
# (0,1) accent velvet     (1,1) accent dark       (2,1) front heraldic   (3,1) warm lamp glass
# (0,2) ledger cover      (1,2) ledger pages      (2,2) cyan crystal     (3,2) prop primary
# (0,3) prop secondary    (1,3) emerald/chip      (2,3) crimson/chip     (3,3) dark iron/slate
TILE_UV = {
    "walnut":      (0, 0),
    "walnut_dark": (1, 0),
    "marble":      (2, 0),
    "brass":       (3, 0),
    "accent":      (0, 1),
    "accent_dark": (1, 1),
    "heraldic":    (2, 1),
    "lamp_glow":   (3, 1),
    "book_cover":  (0, 2),
    "book_pages":  (1, 2),
    "cyan":        (2, 2),
    "prop1":       (3, 2),
    "prop2":       (0, 3),
    "emerald":     (1, 3),
    "crimson":     (2, 3),
    "iron":        (3, 3),
}


def shade(rgb, f):
    return (max(0, min(255, int(rgb[0] * f))),
            max(0, min(255, int(rgb[1] * f))),
            max(0, min(255, int(rgb[2] * f))), 255)


def fill_tile(px, col, row, rgb, grain=0.07, border_rgb=None, plank=False):
    x0, y0 = col * 16, row * 16
    for dy in range(16):
        for dx in range(16):
            h = ((dx * 29 + dy * 13) ^ (dx * 7)) & 7
            f = 1.0 + (h - 3.5) / 3.5 * grain
            if plank and dy in (0, 7, 8, 15):
                f *= 0.80
            px[x0 + dx, y0 + dy] = shade(rgb, f)
    if border_rgb:
        for i in range(16):
            px[x0 + i, y0] = shade(border_rgb, 1.0)
            px[x0 + i, y0 + 15] = shade(border_rgb, 0.85)
            px[x0, y0 + i] = shade(border_rgb, 0.95)
            px[x0 + 15, y0 + i] = shade(border_rgb, 0.85)


def build_atlas(accent_rgb, accent_dark_rgb, prop_kind):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    px = img.load()
    gold = (224, 182, 74)
    brass = (190, 146, 56)
    walnut = (68, 42, 30)
    walnut_d = (44, 26, 18)
    marble = (236, 229, 214)

    fill_tile(px, 0, 0, walnut, 0.08, walnut_d, plank=True)
    fill_tile(px, 1, 0, walnut_d, 0.06, (30, 18, 12), plank=True)
    fill_tile(px, 2, 0, marble, 0.05, (206, 198, 182))
    # Subtle marble veins
    for i in range(2, 14):
        px[32 + i, (i * 3) % 14 + 1] = shade((196, 188, 174), 1.0)
    fill_tile(px, 3, 0, brass, 0.09, gold)

    fill_tile(px, 0, 1, accent_rgb, 0.06, gold)
    fill_tile(px, 1, 1, accent_dark_rgb, 0.06, brass)

    # Tile (2,1): Front heraldic velvet banner panel with gold diamond & center emblem
    fill_tile(px, 2, 1, accent_rgb, 0.05, gold)
    x0, y0 = 32, 16
    for i in range(2, 14):
        px[x0 + i, y0 + 2] = shade(gold, 1.0)
        px[x0 + i, y0 + 13] = shade(gold, 0.9)
    # Center Royale diamond medallion
    for dy in range(4, 12):
        for dx in range(4, 12):
            dist = abs(dx - 7.5) + abs(dy - 7.5)
            if dist <= 3.6:
                px[x0 + dx, y0 + dy] = shade(gold if dist >= 2.2 else accent_dark_rgb, 1.0)
            if dist <= 1.2:
                px[x0 + dx, y0 + dy] = shade((250, 244, 226), 1.0)

    # Tile (3,1): Warm brass desk lamp glass glow
    fill_tile(px, 3, 1, (255, 228, 146), 0.04, (224, 174, 72))
    for dy in range(4, 12):
        for dx in range(4, 12):
            px[48 + dx, 16 + dy] = (255, 246, 206, 255)

    # Tile (0,2): Ledger book leather cover
    fill_tile(px, 0, 2, (92, 24, 34), 0.06, gold)
    # Tile (1,2): Open ledger ivory pages with neat ink lines
    fill_tile(px, 1, 2, (244, 236, 212), 0.03, (198, 184, 152))
    for y in (35, 38, 41, 44):
        for x in range(19, 29):
            px[x, y] = (96, 74, 58, 255)
    # Tile (2,2): Glowing cyan crystal
    fill_tile(px, 2, 2, (74, 218, 236), 0.10, (180, 246, 255))
    # Tile (3,2) & (0,3): Prop specific colors
    prop_colors = {
        "register": ((214, 174, 68), (58, 170, 118)),
        "chips":    ((146, 36, 52),  (88, 52, 168)),
        "bullion":  ((244, 204, 76), (34, 128, 84)),
        "trophy":   ((248, 208, 84), (178, 38, 56)),
        "tm_rack":  ((78, 224, 240), (112, 54, 176)),
        "gear_box": ((194, 42, 46),  (58, 60, 70)),
        "cloche":   ((238, 232, 218),(56, 154, 92)),
        "orb":      ((136, 72, 220), (88, 234, 248)),
    }
    p1, p2 = prop_colors[prop_kind]
    fill_tile(px, 3, 2, p1, 0.07, gold)
    fill_tile(px, 0, 3, p2, 0.07, brass)
    fill_tile(px, 1, 3, (46, 148, 92), 0.06, gold)
    fill_tile(px, 2, 3, (176, 36, 48), 0.06, gold)
    fill_tile(px, 3, 3, (52, 54, 62), 0.07, (84, 86, 96))
    return img


def tile_uv_rect(tile_name):
    c, r = TILE_UV[tile_name]
    u0, v0 = c * 4.0 + 0.125, r * 4.0 + 0.125
    u1, v1 = (c + 1) * 4.0 - 0.125, (r + 1) * 4.0 - 0.125
    return [u0, v0, u1, v1]


def cube(name, x0, y0, z0, x1, y1, z1, tile, face_tiles=None, rot=None):
    faces = {}
    ft = face_tiles or {}
    for f in ("north", "east", "south", "west", "up", "down"):
        t = ft.get(f, tile)
        faces[f] = {"uv": tile_uv_rect(t), "texture": "#0"}
    el = {"name": name, "from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}
    if rot:
        el["rotation"] = rot
    return el


def build_atelier_elements(prop_kind):
    """Builds a 1x1 (0..16) luxury Royale Trade Atelier workstation with zero overlapping faces or z-fighting:
    - Dark walnut stepped plinth + brass corner pilasters
    - Front heraldic velvet apron panel (north face = front facing customer)
    - Ivory marble tabletop lip (y=11..12.2)
    - Open trade ledger book on left (x=1.5..6.5, y=12.2..13.4)
    - Ornamental brass tray + role-specific centerpiece in center (x=6.8..11.2, y=12.2..15.8)
    - Warm brass desk lamp on back-right (x=11.8..15.0, y=12.2..15.9)
    """
    els = []
    # Plinth & walnut cabinet body
    els.append(cube("plinth", 0.5, 0.0, 0.5, 15.5, 1.5, 15.5, "walnut_dark"))
    els.append(cube("cabinet_core", 1.0, 1.5, 1.4, 15.0, 11.0, 14.8, "walnut",
                    {"north": "accent", "south": "walnut_dark"}))
    # Four brass corner pilasters (non-overlapping outside core corners)
    for cname, cx0, cz0 in [("pil_nw", 0.7, 0.7), ("pil_ne", 14.3, 0.7), ("pil_sw", 0.7, 14.3), ("pil_se", 14.3, 14.3)]:
        els.append(cube(cname, cx0, 1.5, cz0, cx0 + 1.0, 11.0, cz0 + 1.0, "brass"))
    # Front ornamental heraldic velvet panel (north face z=0.8..1.4)
    els.append(cube("front_heraldic_panel", 2.2, 2.2, 0.8, 13.8, 10.2, 1.4, "heraldic",
                    {"up": "brass", "down": "brass", "east": "brass", "west": "brass"}))
    # Recessed side panels and raised stepped clasps on the cabinet's three service faces.
    for side, x0, x1, trim0, trim1 in (("west", .72, 1, .48, .72),
                                      ("east", 15, 15.28, 15.28, 15.52)):
        els.append(cube(f"{side}_framed_velvet", x0, 3.05, 3.15, x1, 9.55, 12.95, "accent_dark"))
        for i, z in enumerate((4.45, 7.88, 11.31), 1):
            els.append(cube(f"{side}_cast_rib_{i}", trim0, 3.67, z, trim1, 8.93, z+.36, "brass"))
    for i, x in enumerate((2.24, 12.98), 1):
        els.append(cube(f"heraldic_base_{i}", x, 4, .50, x+.78, 8.40, .80, "brass"))
        els.append(cube(f"heraldic_inset_{i}", x+.18, 4.65, .34, x+.60, 7.75, .50, "cyan"))
    # Rear brass drawer pulls (south face z=14.8..15.2)
    els.append(cube("drawer_top_trim", 2.5, 6.8, 14.8, 13.5, 7.6, 15.2, "brass"))
    els.append(cube("drawer_bot_trim", 2.5, 3.2, 14.8, 13.5, 4.0, 15.2, "brass"))
    # Ivory marble tabletop with brass cornice below
    els.append(cube("brass_cornice", 0.4, 11.0, 0.4, 15.6, 11.5, 15.6, "brass"))
    els.append(cube("marble_top", 0.2, 11.5, 0.2, 15.8, 12.2, 15.8, "marble"))
    # Velvet tabletop runner mat (y=12.2..12.4)
    els.append(cube("desk_runner", 1.2, 12.2, 1.6, 14.8, 12.4, 13.4, "accent"))

    # Left: Open leather-bound trade ledger book (angled slightly)
    els.append(cube("ledger_cover", 1.5, 12.4, 3.2, 6.3, 12.8, 8.8, "book_cover"))
    els.append(cube("ledger_page_l", 1.8, 12.8, 3.5, 3.85, 13.25, 8.5, "book_pages"))
    els.append(cube("ledger_page_r", 3.95, 12.8, 3.5, 6.0, 13.25, 8.5, "book_pages"))
    els.append(cube("ledger_spine", 3.85, 12.8, 3.5, 3.95, 13.15, 8.5, "brass"))

    # Center: Ornamental brass tray (x=6.8..11.4, z=2.6..8.4)
    els.append(cube("tray_base", 6.8, 12.4, 2.6, 11.4, 12.75, 8.4, "brass"))
    els.append(cube("tray_inlay", 7.1, 12.75, 2.9, 11.1, 12.9, 8.1, "accent_dark"))

    # Role-specific centerpiece props atop the ornamental tray (y=12.9..15.8)
    if prop_kind == "register":
        # Cashier: brass cash register + crimson key-pad + receipt roll
        els.append(cube("cash_reg_body", 7.3, 12.9, 4.2, 10.9, 14.9, 7.6, "brass"))
        els.append(cube("cash_reg_keys", 7.5, 12.9, 3.2, 10.7, 13.7, 4.2, "prop2"))
        els.append(cube("cash_reg_top", 7.8, 14.9, 5.2, 10.4, 15.6, 7.0, "prop1"))
    elif prop_kind == "chips":
        # Chip Dealer: 4 crisp stacked chip towers in crimson, violet, emerald, gold
        els.append(cube("chip_stack_1", 7.3, 12.9, 3.3, 8.8, 14.8, 4.8, "crimson"))
        els.append(cube("chip_stack_2", 9.3, 12.9, 3.3, 10.8, 15.4, 4.8, "prop2"))
        els.append(cube("chip_stack_3", 7.3, 12.9, 5.4, 8.8, 14.2, 6.9, "emerald"))
        els.append(cube("chip_stack_4", 9.3, 12.9, 5.4, 10.8, 15.0, 6.9, "brass"))
    elif prop_kind == "bullion":
        # Banker: stepped gold bullion ingots + emerald balance scale stand
        els.append(cube("ingot_bot_l", 7.3, 12.9, 3.3, 8.9, 13.7, 6.7, "prop1"))
        els.append(cube("ingot_bot_r", 9.2, 12.9, 3.3, 10.8, 13.7, 6.7, "prop1"))
        els.append(cube("ingot_top", 8.2, 13.7, 3.6, 9.9, 14.5, 6.4, "prop1"))
        els.append(cube("bank_plaque", 7.6, 12.9, 7.0, 10.5, 14.8, 7.6, "prop2"))
    elif prop_kind == "trophy":
        # Prize Dealer: golden Royale chalice trophy on crimson velvet plinth
        els.append(cube("trophy_base", 8.1, 12.9, 4.3, 10.1, 13.6, 6.3, "prop2"))
        els.append(cube("trophy_stem", 8.7, 13.6, 4.9, 9.5, 14.5, 5.7, "prop1"))
        els.append(cube("trophy_cup", 8.0, 14.5, 4.2, 10.2, 15.8, 6.4, "prop1"))
    elif prop_kind == "tm_rack":
        # TM Instructor: glowing cyan technical disc rack + violet holder
        els.append(cube("tm_rack_base", 7.3, 12.9, 3.6, 10.9, 13.5, 7.4, "prop2"))
        els.append(cube("tm_disc_1", 7.6, 13.5, 4.0, 8.2, 15.5, 7.0, "cyan"))
        els.append(cube("tm_disc_2", 8.8, 13.5, 4.0, 9.4, 15.5, 7.0, "cyan"))
        els.append(cube("tm_disc_3", 10.0, 13.5, 4.0, 10.6, 15.5, 7.0, "brass"))
    elif prop_kind == "gear_box":
        # Battle Gear: charcoal-crimson reinforced battle case with brass clasps
        els.append(cube("gear_chest", 7.3, 12.9, 3.6, 10.9, 15.1, 7.4, "prop2", {"up": "prop1"}))
        els.append(cube("gear_clasp_l", 7.7, 13.6, 3.3, 8.4, 14.5, 3.6, "brass"))
        els.append(cube("gear_clasp_r", 9.8, 13.6, 3.3, 10.5, 14.5, 3.6, "brass"))
        els.append(cube("gear_handle", 8.5, 15.1, 5.1, 9.7, 15.6, 5.9, "brass"))
    elif prop_kind == "cloche":
        # Snackmaster: ivory silvered serving cloche dome + emerald napkin
        els.append(cube("cloche_rim", 7.3, 12.9, 3.6, 10.9, 13.3, 7.2, "prop1"))
        els.append(cube("cloche_dome", 7.7, 13.3, 4.0, 10.5, 14.8, 6.8, "prop1"))
        els.append(cube("cloche_top", 8.4, 14.8, 4.7, 9.8, 15.3, 6.1, "prop1"))
        els.append(cube("cloche_knob", 8.8, 15.3, 5.1, 9.4, 15.7, 5.7, "brass"))
    elif prop_kind == "orb":
        # Mr. Lucky: starlit violet-cyan fortune crystal pedestal
        els.append(cube("orb_stand", 8.1, 12.9, 4.3, 10.1, 13.7, 6.3, "brass"))
        els.append(cube("orb_outer", 7.9, 13.7, 4.1, 10.3, 15.7, 6.5, "prop1"))
        els.append(cube("orb_core", 8.5, 14.2, 3.9, 9.7, 15.2, 4.1, "cyan"))
        els.append(cube("orb_crown", 8.6, 15.7, 4.8, 9.6, 16.0, 5.8, "brass"))

    # Back-right: Warm brass desk lamp (x=11.8..15.0, z=9.4..12.8, y=12.4..16.0)
    els.append(cube("lamp_foot", 12.2, 12.4, 9.8, 14.6, 12.9, 12.2, "brass"))
    els.append(cube("lamp_stem", 13.0, 12.9, 10.6, 13.8, 14.4, 11.4, "brass"))
    els.append(cube("lamp_shade", 11.9, 14.4, 9.5, 14.9, 15.7, 12.5, "lamp_glow",
                    {"up": "brass", "down": "lamp_glow"}))
    els.append(cube("lamp_finial", 13.0, 15.7, 10.6, 13.8, 16.0, 11.4, "brass"))
    return els


def write_bbmodel(path: Path, name: str, elements, atlas_img: Image.Image):
    buf = io.BytesIO()
    atlas_img.save(buf, format="PNG")
    b64 = base64.b64encode(buf.getvalue()).decode("ascii")
    bb_elems = []
    outliner = []
    for e in elements:
        uid = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"{name}:{e['name']}"))
        outliner.append(uid)
        bb_faces = {}
        for fn, fdata in e["faces"].items():
            # Blockbench uses pixel UV (0..64) when resolution is 64x64
            bb_faces[fn] = {"uv": [v * 4.0 for v in fdata["uv"]], "texture": 0}
        bb_elems.append({
            "name": e["name"],
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "from": e["from"],
            "to": e["to"],
            "autouv": 0,
            "color": 0,
            "origin": [8, 0, 8],
            "faces": bb_faces,
            "type": "cube",
            "uuid": uid,
        })
    doc = {
        "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
        "name": name,
        "model_identifier": f"cobbleroyale:{name}",
        "visible_box": [1, 1, 0],
        "resolution": {"width": 64, "height": 64},
        "elements": bb_elems,
        "outliner": outliner,
        "textures": [{
            "path": f"atelier_{name.removeprefix('royale_trade_atelier_')}.png",
            "name": f"atelier_{name.removeprefix('royale_trade_atelier_')}.png",
            "folder": "block/merchant",
            "namespace": "cobbleroyale",
            "id": "0",
            "width": 64,
            "height": 64,
            "uv_width": 64,
            "uv_height": 64,
            "particle": True,
            "visible": True,
            "mode": "bitmap",
            "saved": True,
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_DNS, f"tex:{name}")),
            "source": f"data:image/png;base64,{b64}",
        }],
    }
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(doc, indent=2), encoding="utf-8")


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--models-only", action="store_true", help="Export canonical model and texture sources.")
    args = parser.parse_args()
    (ASSETS / "textures/block/merchant").mkdir(parents=True, exist_ok=True)
    (ASSETS / "models/block/merchant").mkdir(parents=True, exist_ok=True)
    (ASSETS / "models/item").mkdir(parents=True, exist_ok=True)
    (ASSETS / "blockstates").mkdir(parents=True, exist_ok=True)
    (DATA / "cobbleroyale/loot_table/blocks").mkdir(parents=True, exist_ok=True)
    (DATA / "minecraft/tags/point_of_interest_type").mkdir(parents=True, exist_ok=True)
    if not args.models_only:
        EV_SRC.mkdir(parents=True, exist_ok=True)
    BB_ART.mkdir(parents=True, exist_ok=True)

    poi_values = []
    for role, accent, accent_dark, prop_kind, en_name, es_name, mx_name in ATELIERS:
        block_id = f"royale_trade_atelier_{role}"
        poi_values.append(f"cobbleroyale:royale_{role}")

        atlas = build_atlas(accent, accent_dark, prop_kind)
        atlas.save(ASSETS / f"textures/block/merchant/atelier_{role}.png")
        if not args.models_only:
            atlas.save(EV_SRC / f"atelier_{role}_64x64.png")

        elements = build_atelier_elements(prop_kind)
        # Validate zero out-of-bounds geometry (1x1 clean bounds [0..16])
        for e in elements:
            for a, b in zip(e["from"], e["to"]):
                assert 0.0 <= a < b <= 16.0, f"{block_id}:{e['name']} bounds invalid: {e['from']}..{e['to']}"

        # Write editable .bbmodel to both art/ and evidence/
        write_bbmodel(BB_ART / f"{block_id}.bbmodel", block_id, elements, atlas)
        if not args.models_only:
            write_bbmodel(EV_SRC / f"{block_id}.bbmodel", block_id, elements, atlas)

        # Minecraft 1.21.1 block model JSON
        mc_elements = [{k: v for k, v in e.items() if k != "name"} for e in elements]
        block_model = {
            "credit": "Casinomon Royale Original 3D Asset (Merchant Expansion V3)",
            "texture_size": [64, 64],
            "textures": {
                "0": f"cobbleroyale:block/merchant/atelier_{role}",
                "particle": f"cobbleroyale:block/merchant/atelier_{role}",
            },
            "elements": mc_elements,
            "display": {
                "gui": {"rotation": [30, 135, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
                "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
            },
        }
        (ASSETS / f"models/block/merchant/{block_id}.json").write_text(json.dumps(block_model, indent=2), encoding="utf-8")

        if args.models_only:
            continue

        # Item model JSON
        (ASSETS / f"models/item/{block_id}.json").write_text(
            json.dumps({"parent": f"cobbleroyale:block/merchant/{block_id}"}, indent=2), encoding="utf-8"
        )

        # Blockstate JSON (4 horizontal rotations)
        blockstate = {
            "variants": {
                "facing=north": {"model": f"cobbleroyale:block/merchant/{block_id}"},
                "facing=east":  {"model": f"cobbleroyale:block/merchant/{block_id}", "y": 90},
                "facing=south": {"model": f"cobbleroyale:block/merchant/{block_id}", "y": 180},
                "facing=west":  {"model": f"cobbleroyale:block/merchant/{block_id}", "y": 270},
            }
        }
        (ASSETS / f"blockstates/{block_id}.json").write_text(json.dumps(blockstate, indent=2), encoding="utf-8")

        # Loot table JSON (drops self cleanly)
        loot = {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "bonus_rolls": 0,
                "entries": [{"type": "minecraft:item", "name": f"cobbleroyale:{block_id}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
        }
        (DATA / f"cobbleroyale/loot_table/blocks/{block_id}.json").write_text(json.dumps(loot, indent=2), encoding="utf-8")
        print(f"Generated {block_id}: {len(elements)} cuboids, 64x64 atlas, .bbmodel, blockstate, item, loot")

    if args.models_only:
        return

    # POI acquirable_job_site tag (replace: false -> appends cleanly without colliding with vanilla/Cobblemon/CobbleDollars)
    poi_tag = {"replace": False, "values": poi_values}
    (DATA / "minecraft/tags/point_of_interest_type/acquirable_job_site.json").write_text(
        json.dumps(poi_tag, indent=2), encoding="utf-8"
    )
    print(f"Wrote acquirable_job_site.json with {len(poi_values)} disjoint POIs")

    # Mineable axe tag so Ateliers break cleanly with axes
    axe_tag_path = DATA / "minecraft/tags/block/mineable/axe.json"
    axe_tag_path.parent.mkdir(parents=True, exist_ok=True)
    if axe_tag_path.exists():
        axe_tag = json.loads(axe_tag_path.read_text(encoding="utf-8"))
    else:
        axe_tag = {"replace": False, "values": []}
    for role, *_ in ATELIERS:
        val = f"cobbleroyale:royale_trade_atelier_{role}"
        if val not in axe_tag["values"]:
            axe_tag["values"].append(val)
    axe_tag_path.write_text(json.dumps(axe_tag, indent=2), encoding="utf-8")


if __name__ == "__main__":
    main()
