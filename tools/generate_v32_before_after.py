"""Generate V3.1 -> V3.2 Before/After comparison plates and V3.2 31-asset catalog sheet."""

from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFont

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from grand_v3_mesh import ROOT, MANIFEST, assembly, read  # noqa: E402
from grand_v3_render import VIEWS, viewport, canvas, pane  # noqa: E402

QA_ROOT = ROOT / "art/runtime_qa/grand_v3.2"


def load_font(size, bold=False, serif=False):
    name = "DejaVuSerif-Bold.ttf" if serif else ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf")
    for base in ("/usr/share/fonts/TTF", "/usr/share/fonts/truetype/dejavu", "/usr/share/fonts/dejavu"):
        p = Path(base) / name
        if p.exists():
            return ImageFont.truetype(str(p), size)
    return ImageFont.load_default()


def crop_v31_iso(key):
    p = QA_ROOT / f"00_baseline/{key}.png"
    if not p.exists():
        return None
    im = Image.open(p).convert("RGB")
    # V3.1 individual plate isometric pane: (28, 112, 751, 682)
    return im.crop((32, 138, 748, 678))


def crop_v32_iso(key):
    p = QA_ROOT / f"03_models/{key}_studio.png"
    if not p.exists():
        return None
    im = Image.open(p).convert("RGB")
    # V3.2 Blender studio isometric pane: (26, 124, 706, 580)
    return im.crop((28, 126, 704, 578))


def build_before_after_sheet(pairs, title, out_path):
    cols = 2
    rows = (len(pairs) + cols - 1) // cols
    cell_w, cell_h = 760, 260
    W = 26 * 2 + cols * cell_w + (cols - 1) * 28
    H = 112 + rows * (cell_h + 18) + 20
    board = Image.new("RGB", (W, H), "#10161D")
    draw = ImageDraw.Draw(board)
    f_title = load_font(28, serif=True)
    f_sub = load_font(13)
    f_h = load_font(14, bold=True)
    f_tag = load_font(12, bold=True)

    draw.line((26, 18, W - 26, 18), fill="#C9A25E", width=2)
    draw.text((26, 28), title, fill="#F4E7CC", font=f_title)
    draw.text(
        (26, 66),
        "COMPARATIVA OFFLINE ANTES (V3.1 placa base) VS. DESPUÉS (V3.2 render Blender 5.3.0 Cycles) — NO ES CAPTURA IN-GAME",
        fill="#B6BCC4", font=f_sub,
    )

    for idx, (key, heading, note) in enumerate(pairs):
        r, c = divmod(idx, cols)
        x = 26 + c * (cell_w + 28)
        y = 104 + r * (cell_h + 18)
        draw.rounded_rectangle((x, y, x + cell_w, y + cell_h), radius=8, fill="#161C25", outline="#5B4D3E", width=1)
        draw.text((x + 12, y + 8), heading, fill="#DFBE77", font=f_h)
        draw.text((x + 12, y + 26), note, fill="#AAB4C0", font=load_font(11))

        img_old = crop_v31_iso(key)
        img_new = crop_v32_iso(key)
        if img_old is None:
            # fallback for assets without baseline individual plate (e.g. omaha)
            old_w = Image.open(QA_ROOT / "00_baseline/coleccion.png").convert("RGB")
            img_old = old_w.crop((0, 0, 340, 200))
        if img_new is None:
            mesh = assembly(ROOT, key)
            img_new = viewport(ROOT, mesh, (360, 205), *VIEWS[0][1:]).convert("RGB")

        pw, ph = 358, 204
        for side_i, (im, tag, col_b) in enumerate(((img_old, "ANTES · V3.1", "#9C7B63"), (img_new, "DESPUÉS · V3.2 (Blender)", "#5FB892"))):
            px = x + 12 + side_i * (pw + 18)
            py = y + 46
            fitted = im.resize((pw, ph), Image.Resampling.LANCZOS)
            board.paste(fitted, (px, py))
            draw.rectangle((px, py, px + pw, py + ph), outline=col_b, width=2)
            draw.rectangle((px + 2, py + 2, px + 168, py + 22), fill="#0D1117")
            draw.text((px + 8, py + 5), tag, fill=col_b, font=f_tag)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    board.save(out_path, format="PNG", optimize=True)
    print(f"Wrote before/after plate: {out_path}")


def build_v32_catalog_plate():
    keys = sorted(p.stem for p in (ROOT / MANIFEST).glob("*.json"))
    w, cols = 1520, 4
    card_w, card_h = 352, 204
    rows = (len(keys) + cols - 1) // cols
    board, draw = canvas(
        (w, 128 + rows * (card_h + 15)),
        "Grand Royale  /  Colección V3.2 (31 Ensamblajes)",
        "RENDER OFFLINE DE MODELOS JAVA V3.2 · 17 juegos · 14 muebles · 797 celdas · 58 grupos animados · NO ES CAPTURA IN-GAME",
    )
    f_lbl = load_font(13, bold=True)
    for index, key in enumerate(keys):
        doc = read(ROOT / MANIFEST / (key + ".json"))
        row, col = divmod(index, cols)
        x, y = 26 + col * (card_w + 18), 110 + row * (card_h + 15)
        art = viewport(ROOT, assembly(ROOT, key), (card_w, card_h - 24), *VIEWS[0][1:])
        pane(board, draw, (x, y), (card_w, card_h), art)
        dims = "×".join(map(str, doc["width_depth_height"]))
        draw.text((x + 12, y + card_h - 22), f"{doc['name']}  ({dims})", fill="#F6EAD1", font=f_lbl)
    out = QA_ROOT / "11_final_gallery/coleccion_v3.2.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    board.save(out, format="PNG", optimize=True)
    print(f"Wrote V3.2 31-asset catalog: {out}")


def main():
    batch_a = [
        ("crash", "Royale Launch (Crash)", "Soporte anclado de telemetría, corona/grúa, cohete 4 aletas + tobera, consola."),
        ("slots", "Royale Three-Reel (Slots)", "Artesonado lateral y posterior, corona escalonada con joya, rosetón de palanca."),
        ("royale_automaton_grand", "Royale Doorman", "Frac con faldones, charreteras, bandeja de latón con campana, peana mármol."),
        ("blackjack", "Emerald Salon (Blackjack)", "Ribete acolchado continuo, zócalo central limpio, pilas de fichas."),
        ("poker", "Crown Hold'em", "Reposabrazos ovalado acolchado oxblood, línea de apuesta y fichas."),
        ("european_roulette", "Continental Wheel", "Deflectores de bola en latón, galería trasera de fichas y faldón noble."),
        ("american_roulette", "Liberty Wheel", "Pedestal pórfido limpio, contrafuertes dorados y torreta trasera luminosa."),
        ("mines", "Emerald Vault (Mines)", "Arco de bóveda sunburst remachado, gema central y herrajes en 25 tapas."),
    ]
    batch_b = [
        ("limbo", "Astral Observatory (Limbo)", "Frontón con aguja astral, biseles en diales, medallón trasero y consola."),
        ("chuck_a_luck", "Golden Cage (Chuck-a-Luck)", "Frontón escalonado, engranajes expuestos en cojinetes y urnas laterales."),
        ("coin_flip", "Royal Mint (Coin Flip)", "Corona de ceca con torretas, engranajes, poleas y consola instrumentada."),
        ("royale_vitrine", "Royale Cabinet of Curiosities", "Cornisa escalonada, cristal limpio sin cruces, curiosidades y trasera."),
        ("royale_reception", "Royale Reception", "Mármol veteado limpio, reja Art Déco de atención, laterales y cajones."),
        ("royale_chandelier", "Royale Chandelier", "Brazos escalonados en doble curva, remates dorados y rosetón de techo."),
    ]
    build_before_after_sheet(batch_a, "Grand Royale V3.1 → V3.2  ·  Comparativa Héroes (1/2)", QA_ROOT / "09_before_after/before_after_heroes_1.png")
    build_before_after_sheet(batch_b, "Grand Royale V3.1 → V3.2  ·  Comparativa Héroes (2/2)", QA_ROOT / "09_before_after/before_after_heroes_2.png")
    build_v32_catalog_plate()


if __name__ == "__main__":
    main()
