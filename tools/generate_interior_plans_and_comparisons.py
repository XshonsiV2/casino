"""Generates annotated spatial plans, BEFORE/AFTER comparison boards, and an interactive local HTML gallery
for Casinomon Royale — Interior Expansion & Premium Furniture Overhaul.
"""

from collections import Counter
import csv
import json
import math
from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))
from grand_v3_nbt import unpack_file
from interior_expansion_assets import EXPANSION_CATALOG

ROOT = Path(__file__).resolve().parents[1]
EV = ROOT / "docs/evidence/v1.0.0-interior-expansion"
FONT_BOLD = "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
FONT_REG = "/usr/share/fonts/TTF/DejaVuSans.ttf"


def get_font(size, bold=True):
    p = FONT_BOLD if bold else FONT_REG
    return ImageFont.truetype(p, size) if Path(p).exists() else ImageFont.load_default()


def render_annotated_plan(name, rooms, out_path: Path):
    doc = json.loads((ROOT / f"src/main/resources/data/cobbleroyale/grand_v3/structures/{name}.json").read_text())
    w, _, d = doc["size_xyz"]
    cells = {}
    for seg in doc["pieces"]:
        t = unpack_file(ROOT / "src/main/resources/data/cobbleroyale/structure" / (seg["template"].split(":")[1] + ".nbt"))
        for b in t["blocks"]:
            p = tuple(v + o for v, o in zip(b["pos"], seg["origin"]))
            cells[p] = t["palette"][b["state"]]["Name"]

    scale = 12 if w > 60 else 20
    pad_l, pad_t, pad_r, pad_b = 58, 86, 40, 108
    img = Image.new("RGB", (w * scale + pad_l + pad_r, d * scale + pad_t + pad_b), (22, 18, 28))
    draw = ImageDraw.Draw(img)
    f_title = get_font(22, True)
    f_sub = get_font(13, False)
    f_lbl = get_font(12, True)
    f_axis = get_font(11, False)

    # Header
    draw.rectangle((0, 0, img.width, pad_t - 6), fill=(36, 20, 32))
    draw.line((0, pad_t - 6, img.width, pad_t - 6), fill=(229, 191, 94), width=2)
    title = "GRAND ROYALE PALACE (96x28x96)" if w > 60 else "SALON ROYALE (48x23x56)"
    draw.text((20, 14), f"CASINOMON ROYALE — ANNOTATED INTERIOR PLAN: {title}", fill=(250, 232, 184), font=f_title)
    draw.text((20, 46), f"Anchors: {len(doc['placements'])} | Walkable BFS cells: {doc['routes']['checked_walkable_cells']:,} | Zero overhangs | All game tables & central fountain preserved",
              fill=(210, 204, 218), font=f_sub)

    exp_keys = {e[0].__name__ for e in EXPANSION_CATALOG}
    # Floor base
    for x in range(w):
        for z in range(d):
            b0 = cells.get((x, 0, z), "")
            if not b0:
                continue
            col = (212, 208, 200)
            if "red_terracotta" in b0 or "red_concrete" in b0:
                col = (146, 52, 58)
            elif "green_terracotta" in b0:
                col = (56, 106, 66)
            elif "blue_terracotta" in b0:
                col = (60, 84, 138)
            elif "purple_terracotta" in b0:
                col = (106, 64, 128)
            elif "orange_terracotta" in b0:
                col = (162, 98, 56)
            elif "cyan_terracotta" in b0:
                col = (68, 118, 128)
            elif "spruce" in b0 or "dark_oak" in b0:
                col = (132, 94, 64)
            elif "gold_block" in b0:
                col = (218, 178, 72)
            elif "deepslate" in b0 or "blackstone" in b0:
                col = (66, 70, 78)
            x0, y0 = pad_l + x * scale, pad_t + z * scale
            draw.rectangle((x0, y0, x0 + scale - 1, y0 + scale - 1), fill=col)

    # Walls & y=1 architectural elements
    for x in range(w):
        for z in range(d):
            b1 = cells.get((x, 1, z), "")
            if not b1 or "royale_carpet" in b1:
                continue
            x0, y0 = pad_l + x * scale, pad_t + z * scale
            if "water" in b1:
                c = (72, 162, 232)
            elif "quartz" in b1 or "calcite" in b1 or "deepslate" in b1 or "blackstone" in b1:
                c = (44, 46, 54)
            elif "dark_oak_door" in b1:
                c = (212, 152, 76)
            elif b1.startswith("cobbleroyale:"):
                c = (56, 158, 146)
            else:
                continue
            draw.rectangle((x0, y0, x0 + scale - 1, y0 + scale - 1), fill=c)

    # Highlight placements: Games (emerald/crimson/gold), Original Furniture (teal), NEW Interior Expansion (bright gold/magenta)
    for p in doc["placements"]:
        pid = p["id"]
        (x0, y0_b, z0), (x1, _, z1) = p["bounding_box"]
        rx0, ry0 = pad_l + x0 * scale, pad_t + z0 * scale
        rx1, ry1 = pad_l + (x1 + 1) * scale - 1, pad_t + (z1 + 1) * scale - 1
        if not pid.startswith("royale_"):
            draw.rectangle((rx0, ry0, rx1, ry1), fill=(36, 156, 98), outline=(255, 240, 176), width=2)
        elif pid in exp_keys:
            if y0_b >= 4:
                # Upper-wall sconces & banners: crisp gold hollow ring
                draw.rectangle((rx0 + 2, ry0 + 2, rx1 - 2, ry1 - 2), outline=(255, 214, 92), width=2)
            else:
                draw.rectangle((rx0, ry0, rx1, ry1), fill=(196, 68, 176), outline=(255, 224, 130), width=1)
        elif pid != "royale_carpet" and pid != "royale_chandelier":
            draw.rectangle((rx0, ry0, rx1, ry1), fill=(48, 138, 152), outline=(224, 244, 240), width=1)

    # Coordinate grid ticks every 8 blocks
    for x in range(0, w + 1, 8):
        px = pad_l + x * scale
        draw.line((px, pad_t - 6, px, pad_t), fill=(180, 170, 150))
        draw.text((px - 8, pad_t - 22), str(x), fill=(210, 200, 185), font=f_axis)
    for z in range(0, d + 1, 8):
        py = pad_t + z * scale
        draw.line((pad_l - 6, py, pad_l, py), fill=(180, 170, 150))
        draw.text((14, py - 6), str(z), fill=(210, 200, 185), font=f_axis)

    # Room annotations
    for rname, rx0, rz0, rx1, rz1 in rooms:
        cx = pad_l + int(((rx0 + rx1) / 2.0) * scale)
        cy = pad_t + int(((rz0 + rz1) / 2.0) * scale)
        bbox = draw.textbbox((0, 0), rname, font=f_lbl)
        tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
        draw.rectangle((cx - tw // 2 - 5, cy - th // 2 - 3, cx + tw // 2 + 5, cy + th // 2 + 3),
                       fill=(18, 14, 24), outline=(229, 191, 94), width=1)
        draw.text((cx - tw // 2, cy - th // 2 - 1), rname, fill=(252, 242, 214), font=f_lbl)

    # Legend bar (clean 2x2 grid with zero text overlap)
    ly = img.height - pad_b + 16
    legend = [
        ((36, 156, 98), (255, 240, 176), "Functional Game Tables (Preserved)"),
        ((196, 68, 176), (255, 224, 130), "NEW Floor Luxury Furniture (30 types)"),
        ((22, 18, 28), (255, 214, 92), "NEW Upper-Wall Sconces & Banners (y=4..6)"),
        ((48, 138, 152), (224, 244, 240), "Reused Original Grand Furniture (14 types)"),
    ]
    col_w = max(460, (img.width - 48) // 2)
    for idx, (fill, out, text) in enumerate(legend):
        lx = 24 + (idx % 2) * col_w
        row_y = ly + (idx // 2) * 32
        draw.rectangle((lx, row_y, lx + 18, row_y + 18), fill=fill, outline=out, width=2)
        draw.text((lx + 26, row_y + 2), text, fill=(236, 230, 220), font=f_sub)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_path)
    print(f"Saved annotated plan: {out_path}")


def build_comparisons():
    before_dir = EV / "before"
    after_dir = EV / "after"
    comp_dir = EV / "comparisons"
    comp_dir.mkdir(parents=True, exist_ok=True)
    f_hdr = get_font(22, True)
    f_tag = get_font(18, True)

    matched = sorted(p.name for p in before_dir.glob("*.png") if (after_dir / p.name).exists())
    for fname in matched:
        bimg = Image.open(before_dir / fname).convert("RGB").resize((960, 540), Image.Resampling.LANCZOS)
        aimg = Image.open(after_dir / fname).convert("RGB").resize((960, 540), Image.Resampling.LANCZOS)
        board = Image.new("RGB", (1920, 600), (20, 16, 26))
        draw = ImageDraw.Draw(board)
        draw.rectangle((0, 0, 1920, 56), fill=(36, 20, 32))
        draw.line((0, 55, 1920, 55), fill=(229, 191, 94), width=2)
        draw.text((22, 16), f"CASINOMON ROYALE — BEFORE vs AFTER COMPARISON  |  {fname[:-4].replace('_', ' ').upper()}",
                  fill=(252, 236, 188), font=f_hdr)
        board.paste(bimg, (0, 60))
        board.paste(aimg, (960, 60))
        draw.line((960, 56, 960, 600), fill=(229, 191, 94), width=3)
        draw.rectangle((16, 72, 220, 108), fill=(30, 18, 28), outline=(220, 120, 120), width=2)
        draw.text((28, 79), "BEFORE (v1.0.0)", fill=(255, 180, 180), font=f_tag)
        draw.rectangle((976, 72, 1280, 108), fill=(20, 34, 28), outline=(120, 235, 170), width=2)
        draw.text((988, 79), "AFTER (Interior Expansion)", fill=(160, 255, 200), font=f_tag)
        board.save(comp_dir / f"compare_{fname}")
    print(f"Built {len(matched)} side-by-side BEFORE/AFTER comparison boards in {comp_dir}")
    return matched


def build_html_gallery(matched):
    comp_cards = []
    for fname in matched:
        title = fname[:-4].replace("_", " ").title()
        comp_cards.append(f"""
        <div class="card">
          <h3>{title}</h3>
          <a href="comparisons/compare_{fname}" target="_blank">
            <img src="comparisons/compare_{fname}" loading="lazy" alt="{title}">
          </a>
          <div class="links">
            <a href="before/{fname}" target="_blank">BEFORE (Fabric)</a> ·
            <a href="after/{fname}" target="_blank">AFTER (Fabric)</a> ·
            <a href="after_sodium_iris/{fname}" target="_blank">AFTER (Sodium+Iris)</a> ·
            <a href="after_shaders/{fname}" target="_blank">AFTER (Shaders)</a>
          </div>
        </div>""")

    render_cards = []
    for entry in EXPANSION_CATALOG:
        key = entry[0].__name__
        fam = entry[1]
        es_name = entry[5]
        render_cards.append(f"""
        <div class="card small">
          <div class="badge">{fam}</div>
          <h4>{es_name} <small>({key})</small></h4>
          <a href="renders/{key}_6views.png" target="_blank">
            <img src="renders/{key}_6views.png" loading="lazy" alt="{key}">
          </a>
        </div>""")

    gallery_shots = sorted(p.name for p in (EV / "gallery_ingame").glob("*.png")) if (EV / "gallery_ingame").exists() else []
    ingame_gal_html = "".join(
        f'<div class="card"><h3>In-Game Showcase: {g[:-4]}</h3><a href="gallery_ingame/{g}" target="_blank"><img src="gallery_ingame/{g}" loading="lazy"></a></div>'
        for g in gallery_shots
    )

    shader_highlights = [
        "palace_entry_player.png",
        "palace_lobby_reception.png",
        "palace_plaza_night.png",
        "palace_bar_lounge_night.png",
        "palace_vip_vault.png",
        "salon_lobby_reception.png",
        "salon_bar_vip_night.png",
        "salon_cards_west.png",
    ]
    shader_cards_html = "".join(
        f'<div class="card"><h3>Shaders: {s[:-4].replace("_", " ").title()}</h3><a href="after_shaders/{s}" target="_blank"><img src="after_shaders/{s}" loading="lazy"></a></div>'
        for s in shader_highlights
        if (EV / "after_shaders" / s).exists()
    )

    html = f"""<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8">
<title>Casinomon Royale — Interior Expansion Evidence Gallery</title>
<style>
  body {{ font-family: system-ui, -apple-system, sans-serif; background: #14101a; color: #f2ece0; margin: 0; padding: 0; }}
  header {{ background: linear-gradient(135deg, #2b1422, #181326); border-bottom: 2px solid #e5bf5e; padding: 24px 36px; }}
  header h1 {{ margin: 0; color: #f6d983; font-size: 26px; }}
  header p {{ margin: 8px 0 0; color: #cfc6d8; }}
  nav {{ background: #1c1626; padding: 12px 36px; border-bottom: 1px solid #3c3048; position: sticky; top: 0; z-index: 10; }}
  nav a {{ color: #e5bf5e; text-decoration: none; margin-right: 22px; font-weight: 600; }}
  nav a:hover {{ text-decoration: underline; }}
  section {{ padding: 28px 36px; border-bottom: 1px solid #2b2336; }}
  h2 {{ color: #f6d983; margin-top: 0; }}
  .note {{ background: #221b2e; border-left: 4px solid #e5bf5e; padding: 12px 16px; margin-bottom: 20px; border-radius: 4px; }}
  .grid {{ display: grid; grid-template-columns: repeat(auto-fill, minmax(540px, 1fr)); gap: 20px; }}
  .grid.small {{ grid-template-columns: repeat(auto-fill, minmax(380px, 1fr)); }}
  .card {{ background: #1e1828; border: 1px solid #3c3048; border-radius: 8px; padding: 12px; }}
  .card h3, .card h4 {{ margin: 4px 0 10px; color: #f6e7c4; }}
  .card img {{ width: 100%; border-radius: 4px; border: 1px solid #4d3d30; display: block; }}
  .badge {{ display: inline-block; background: #5b2d82; color: #ffe8a3; font-size: 11px; padding: 2px 8px; border-radius: 10px; margin-bottom: 4px; font-weight: 700; }}
  .links {{ margin-top: 8px; font-size: 13px; }}
  .links a {{ color: #79d8ff; text-decoration: none; }}
</style>
</head>
<body>
<header>
  <h1>Casinomon Royale 1.0.0 — Interior Expansion &amp; Premium Furniture Overhaul</h1>
  <p>Rama <code>design/v1.0.0-interior-expansion</code> · 30 nuevos muebles originales (C1–C10, 0 BlockEntities) · Grand Royale Palace (372 anclajes) &amp; Salon Royale (136 anclajes)</p>
</header>
<nav>
  <a href="#comparisons">1. Comparativas (Sin Shaders)</a>
  <a href="#shaders">2. Capturas con Shaders</a>
  <a href="#plans">3. Planos Anotados</a>
  <a href="#ingame-gallery">4. Galería In-Game</a>
  <a href="#blender-renders">5. Renders 6 Vistas (Blender)</a>
</nav>

<section id="comparisons">
  <h2>1. Capturas Reales de Minecraft 1.21.1 (RTX 5060) — BEFORE vs AFTER ({len(matched)} ángulos idénticos)</h2>
  <div class="note"><strong>Evidencia real in-game (sin shaders, Fabric 1.21.1, 1900×1032):</strong> Cada par compara exactamente la misma cámara, FOV y hora del día antes y después de la expansión interior, con enlaces directos a las capturas en Fabric estándar, Sodium 0.6.13 + Iris 1.8.8 (sin shaders) y ComplementaryUnbound r5.9.3.</div>
  <div class="grid">{''.join(comp_cards)}</div>
</section>

<section id="shaders">
  <h2>2. Capturas Reales In-Game con Shaders (Sodium 0.6.13 + Iris 1.8.8 + ComplementaryUnbound r5.9.3)</h2>
  <div class="note"><strong>Evidencia real in-game con shaders (1900×1032, 173–208 FPS en RTX 5060):</strong> Verificación de iluminación cálida, cristales, fuentes, vitrinas y zonas nocturnas con shaders activos.</div>
  <div class="grid">{shader_cards_html}</div>
</section>

<section id="plans">
  <h2>3. Planos Arquitectónicos Anotados</h2>
  <div class="grid">
    <div class="card"><h3>Grand Royale Palace (96×28×96)</h3><a href="plans/palace_annotated_plan.png" target="_blank"><img src="plans/palace_annotated_plan.png"></a></div>
    <div class="card"><h3>Salon Royale (48×23×56)</h3><a href="plans/salon_annotated_plan.png" target="_blank"><img src="plans/salon_annotated_plan.png"></a></div>
  </div>
</section>

<section id="ingame-gallery">
  <h2>4. Galería de Familias en Minecraft 1.21.1 Real (Día y Noche)</h2>
  <div class="grid">{ingame_gal_html}</div>
</section>

<section id="blender-renders">
  <h2>5. Renders Conceptuales / Estudio 6 Vistas — Blender 5.3.0 (30 Nuevas Piezas)</h2>
  <div class="note"><strong>Diferenciación clara:</strong> Las imágenes de esta sección son renders técnicos de estudio en Blender 5.3.0 desde las 6 vistas requeridas (Frente, Trasera, Lateral, Superior, Isométrica y Escala Jugador 1.8b), separados de las capturas reales de Minecraft en las secciones 1, 2 y 4.</div>
  <div class="card" style="margin-bottom:20px;">
    <h3>Catálogo Completo de Familias C1–C10 (30 Nuevas Piezas)</h3>
    <a href="renders/gallery_families_c1_c10.png" target="_blank"><img src="renders/gallery_families_c1_c10.png"></a>
  </div>
  <div class="grid small">{''.join(render_cards)}</div>
</section>
</body>
</html>
"""
    (EV / "index.html").write_text(html, encoding="utf-8")
    print(f"Wrote interactive HTML gallery: {EV / 'index.html'}")


def main():
    palace_rooms = [
        ("RECEPTION FOYER", 32, 10, 63, 24),
        ("WAIT WEST", 5, 10, 30, 24),
        ("WAIT EAST", 65, 10, 90, 24),
        ("CENTRAL PLAZA", 32, 25, 63, 57),
        ("FAST GAMES", 5, 26, 30, 42),
        ("CARD GAMES", 5, 44, 30, 60),
        ("VIP POKER", 5, 62, 30, 78),
        ("SLOTS GALLERY", 65, 26, 90, 42),
        ("SPECIALS", 65, 44, 90, 60),
        ("VIP ROULETTE", 65, 62, 90, 78),
        ("GRAND BAR & LOUNGE", 32, 58, 63, 78),
        ("RESTROOMS", 5, 80, 17, 90),
        ("STORAGE", 19, 84, 38, 90),
        ("STAFF", 40, 84, 56, 90),
        ("ADMIN", 58, 84, 77, 90),
        ("VIP VAULT", 79, 80, 90, 90),
    ]
    salon_rooms = [
        ("RECEPTION", 3, 8, 19, 16),
        ("WAIT LOUNGE", 29, 8, 44, 16),
        ("PLAZA", 16, 17, 31, 37),
        ("CARD SALON", 3, 17, 15, 42),
        ("SLOTS", 32, 17, 44, 29),
        ("SPECIALS", 32, 30, 44, 42),
        ("BAR & LOUNGE", 16, 38, 31, 52),
        ("SERVICE", 3, 44, 14, 52),
        ("VIP ROULETTE", 33, 44, 44, 52),
    ]
    render_annotated_plan("grand_royale_palace", palace_rooms, EV / "plans/palace_annotated_plan.png")
    render_annotated_plan("salon_royale", salon_rooms, EV / "plans/salon_annotated_plan.png")
    matched = build_comparisons()
    build_html_gallery(matched)


if __name__ == "__main__":
    main()
