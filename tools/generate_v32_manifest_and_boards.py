"""Generate V3.2 Asset Manifest JSON (§39) and Reference Board (§10 Gate 1)."""

from pathlib import Path
import json
import sys

from PIL import Image, ImageDraw, ImageFont

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from generate_grand_v3 import catalog  # noqa: E402
from grand_v3_geometry import MATERIALS  # noqa: E402
from grand_v3_mesh import ROOT, ASSET, MANIFEST, assembly, read  # noqa: E402

QA_ROOT = ROOT / "art/runtime_qa/grand_v3.2"

FAMILIES = {
    "Royal Classics": ["slots", "blackjack", "poker", "european_roulette", "american_roulette"],
    "Mechanical Instruments": ["coin_flip", "chuck_a_luck", "boule"],
    "Royal Card Chambers": ["hilo", "red_dog", "andar_bahar", "fan_tan", "stud", "omaha"],
    "Astral Engineering": ["limbo", "crash"],
    "Emerald Vault": ["mines"],
    "Palace Furnishings": [
        "royale_reception", "royale_chandelier", "royale_automaton_grand", "royale_settee",
        "royale_screen", "royale_column", "royale_floor_lamp", "royale_vitrine",
        "royale_carpet", "royale_sign_royale", "royale_sign_classic",
        "royale_sign_cards", "royale_sign_mechanisms", "royale_table_perch",
    ],
}

HERO_IDS = {
    "crash", "slots", "blackjack", "poker", "omaha", "european_roulette", "american_roulette",
    "mines", "limbo", "chuck_a_luck", "coin_flip", "royale_automaton_grand", "royale_vitrine",
    "royale_reception", "royale_chandelier",
}


def load_font(size, bold=False, serif=False):
    name = "DejaVuSerif-Bold.ttf" if serif else ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf")
    for base in ("/usr/share/fonts/TTF", "/usr/share/fonts/truetype/dejavu", "/usr/share/fonts/dejavu"):
        p = Path(base) / name
        if p.exists():
            return ImageFont.truetype(str(p), size)
    return ImageFont.load_default()


def family_of(key):
    for fam, members in FAMILIES.items():
        if key in members:
            return fam
    return "Palace Furnishings"


def measure_assets():
    models = {m.key: m for m in catalog()}
    entries = []
    for key in sorted(models.keys()):
        m = models[key]
        doc = read(ROOT / MANIFEST / (key + ".json"))
        mesh = assembly(ROOT, key)
        quads = int(len(mesh.materials))
        cuboids = len(m.boxes)
        entries.append({
            "id": key,
            "name": doc["name"],
            "block_id": doc["block_id"],
            "category": doc["class"],
            "family": family_of(key),
            "priority_tier": "hero" if key in HERO_IDS else "standard",
            "dimensions_blocks": doc["width_depth_height"],
            "static_parts": len(doc["parts"]),
            "motion_groups": sorted(doc["motion"].keys()),
            "seats": len(doc["seats"]),
            "render_layer": doc["render_layer"],
            "source_bbmodel": doc["source"],
            "cuboids": cuboids,
            "baked_quads_idle": quads,
        })
    return entries


def write_manifest(stage="baseline_v3.1", scores=None):
    manifest_path = QA_ROOT / "ASSET_MANIFEST_V3.2.json"
    existing = {}
    if manifest_path.exists():
        old = json.loads(manifest_path.read_text(encoding="utf-8"))
        existing = {e["id"]: e for e in old.get("assets", [])}
    entries = measure_assets()
    for e in entries:
        prev = existing.get(e["id"], {})
        if stage == "baseline_v3.1":
            e["baseline_v31_cuboids"] = e["cuboids"]
            e["baseline_v31_quads"] = e["baked_quads_idle"]
            e["status"] = "BASELINE_MEASURED"
        else:
            e["baseline_v31_cuboids"] = prev.get("baseline_v31_cuboids", e["cuboids"])
            e["baseline_v31_quads"] = prev.get("baseline_v31_quads", e["baked_quads_idle"])
            e["status"] = "V3.2_UPDATED"
        if scores and e["id"] in scores:
            e["critic_score"] = scores[e["id"]]
        elif "critic_score" in prev:
            e["critic_score"] = prev["critic_score"]
    payload = {
        "schema": "cobble_royale_grand_v3.2_asset_manifest",
        "art_direction": "GRAND ROYALE — ART DÉCO INDUSTRIAL DE LUJO",
        "stage": stage,
        "total_assets": len(entries),
        "games": sum(1 for e in entries if e["category"] == "game"),
        "furnishings": sum(1 for e in entries if e["category"] == "furniture"),
        "hero_assets": sum(1 for e in entries if e["priority_tier"] == "hero"),
        "families": {fam: len(ids) for fam, ids in FAMILIES.items()},
        "assets": entries,
    }
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    manifest_path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Wrote {manifest_path} ({len(entries)} assets, stage={stage})")


def build_reference_board():
    out = QA_ROOT / "01_reference_boards/reference_board_v3.2.png"
    board = Image.new("RGB", (1600, 1080), "#10161D")
    draw = ImageDraw.Draw(board)
    f_title = load_font(30, serif=True)
    f_h2 = load_font(17, bold=True)
    f_body = load_font(13)
    f_small = load_font(11, bold=True)

    draw.line((24, 18, 1576, 18), fill="#C3A064", width=2)
    draw.text((26, 28), "GATE 1 — TABLERO DE REFERENCIA Y DIRECCIÓN ARTÍSTICA V3.2", fill="#F4E7CC", font=f_title)
    draw.text(
        (26, 66),
        "CONCEPTO / REFERENCIA DE DIRECCIÓN ARTÍSTICA (NO ES CAPTURA IN-GAME)  ·  GRAND ROYALE — ART DÉCO INDUSTRIAL DE LUJO",
        fill="#B6BCC4", font=f_body,
    )

    # Section 1: Calibrated V3.2 Palette Strip
    draw.text((26, 102), "1. PALETA MATERIAL CALIBRADA (ARQUITECTURA, METALES, TERCIOPELOS Y LUMINARIAS)", fill="#E8D2A0", font=f_h2)
    swatches = [
        ("Obsidiana", "#181E25"), ("Ébano", "#1C1A20"), ("Nogal", "#4A2E23"), ("Nogal claro", "#66432F"),
        ("Ámbar mad.", "#8A5B3A"), ("Latón osc.", "#7E5C34"), ("Latón", "#BA9355"), ("Oro", "#DFBE77"),
        ("Cobre", "#B26E4D"), ("Níquel", "#A4AEAC"), ("Mármol", "#CFC7B9"), ("Pórfido", "#5E3F4C"),
        ("Esmeralda", "#1B5443"), ("Petróleo", "#1E4654"), ("Burdeos", "#712B42"), ("Carmesí", "#4A1F31"),
        ("Jade", "#2F7F6C"), ("Rubí", "#A33140"), ("Marfil", "#E6DAB8"), ("Ámbar luz", "#FFD08A"),
    ]
    for i, (label, hx) in enumerate(swatches):
        x = 26 + (i % 10) * 155
        y = 132 + (i // 10) * 62
        draw.rounded_rectangle((x, y, x + 145, y + 36), radius=5, fill=hx, outline="#605247", width=1)
        draw.text((x + 2, y + 40), f"{label} {hx}", fill="#D8D3C8", font=f_small)

    # Section 2: 6 Visual Families Matrix
    draw.text((26, 274), "2. SISTEMA DE IDENTIDAD POR 6 FAMILIAS VISUALES (31 ENSAMBLAJES)", fill="#E8D2A0", font=f_h2)
    fam_meta = [
        ("Royal Classics (5)", "#1B5443", "#DFBE77",
         "Nogal tallado, terciopelo esmeralda/petróleo, latón pulido y mármol.",
         "Slots · Blackjack · Hold'em · Ruleta Continental · Ruleta Libertad"),
        ("Mechanical Instruments (3)", "#7E5C34", "#B26E4D",
         "Acero oscuro, cobre/latón, engranajes, cojinetes y coronas escalonadas.",
         "Coin Flip · Chuck-a-Luck · Boule"),
        ("Royal Card Chambers (6)", "#712B42", "#DFBE77",
         "Seis mesas con silueta arquitectónica única (atriles, biombos, torres).",
         "Hi-Lo · Red Dog · Andar Bahar · Fan-Tan · Stud · Omaha"),
        ("Astral Engineering (2)", "#1E4654", "#B26E4D",
         "Azul petróleo, cobre, instrumentos astronómicos, torre reticulada y gráficas.",
         "Limbo · Crash (Royale Launch)"),
        ("Emerald Vault (1)", "#2F7F6C", "#DFBE77",
         "Obsidiana, jade, arco acorazado remachado y 25 compuertas articuladas.",
         "Mines (Bóveda Esmeralda)"),
        ("Palace Furnishings (14)", "#4A2E23", "#C3A064",
         "Gramática Art Déco compartida (sunburst, estriado, zócalos).",
         "Recepción · Araña · Autómata · Diván · Biombo · Vitrina · +8"),
    ]
    for idx, (title, bg, accent, desc, items) in enumerate(fam_meta):
        r, c = divmod(idx, 3)
        x = 26 + c * 522
        y = 304 + r * 108
        draw.rounded_rectangle((x, y, x + 506, y + 96), radius=8, fill="#171E28", outline=accent, width=2)
        draw.rectangle((x + 8, y + 10, x + 16, y + 86), fill=bg)
        draw.text((x + 26, y + 12), title, fill="#F4E7CC", font=load_font(15, bold=True))
        draw.text((x + 26, y + 36), desc, fill="#CBD2DA", font=load_font(12))
        draw.text((x + 26, y + 62), items, fill=accent, font=load_font(11, bold=True))

    # Section 3: Baseline V3.1 Visual Critique & Architectural Targets (Thumbnails from 00_baseline)
    draw.text((26, 536), "3. DIAGNÓSTICO VISUAL DIRECTO DE V3.1 Y OBJETIVOS DE ESCULTURA V3.2 (HÉROES PRIORITARIOS)", fill="#E8D2A0", font=f_h2)
    heroes = [
        ("crash", "CRASH · ROYALE LAUNCH",
         "V3.1: remate torre plano, cohete rechoncho, consola sin diales.\nV3.2: corona/grúa, cohete 4 aletas + tobera, consola instrumentada."),
        ("slots", "ROYALE THREE-REEL",
         "V3.1: laterales planos de nogal rayado, corona simple.\nV3.2: artesonado lateral, pilastras latón, cresta escalonada."),
        ("royale_automaton_grand", "ROYALE DOORMAN",
         "V3.1: torso cúbico, brazos rectos, peana simple.\nV3.2: frac entallado, engranajes, bandeja, chistera con cresta."),
        ("blackjack", "EMERALD SALON",
         "V3.1: apoyabrazos cortos, bloques blancos bajo pedestal.\nV3.2: ribete acolchado continuo, zócalo central limpio."),
        ("american_roulette", "LIBERTY WHEEL",
         "V3.1: pedestal blanco expuesto, cerca de Continental.\nV3.2: zócalo pórfido limpio, arco + torreta 0/00 en cobre."),
        ("mines", "EMERALD VAULT",
         "V3.1: barra trasera plana y simple.\nV3.2: arco de bóveda sunburst remachado y herrajes de tapa."),
    ]
    for idx, (key, title, notes) in enumerate(heroes):
        r, c = divmod(idx, 3)
        x = 26 + c * 522
        y = 568 + r * 246
        draw.rounded_rectangle((x, y, x + 506, y + 234), radius=8, fill="#161C25", outline="#5B4D3E", width=1)
        bp = QA_ROOT / f"00_baseline/{key}.png"
        if bp.exists():
            im = Image.open(bp).convert("RGB")
            # Crop the isometric hero pane from V3.1 plate (28,112 -> 751,682)
            crop = im.crop((28, 112, 751, 682)).resize((220, 174), Image.Resampling.LANCZOS)
            board.paste(crop, (x + 12, y + 48))
            draw.rectangle((x + 12, y + 48, x + 232, y + 222), outline="#4E4237", width=1)
        draw.text((x + 12, y + 12), f"{title}  (Ref. V3.1 → Objetivo V3.2)", fill="#DFBE77", font=load_font(13, bold=True))
        ny = y + 54
        for line in notes.split("\n"):
            # Simple wrap at 38 chars
            words = line.split(" ")
            cur = ""
            for w in words:
                if len(cur) + len(w) + 1 > 37:
                    draw.text((x + 244, ny), cur, fill="#D5DBE2", font=load_font(12))
                    ny += 18
                    cur = w
                else:
                    cur = (cur + " " + w).strip()
            if cur:
                draw.text((x + 244, ny), cur, fill="#D5DBE2", font=load_font(12))
                ny += 22

    out.parent.mkdir(parents=True, exist_ok=True)
    board.save(out, format="PNG", optimize=True)
    print(f"Wrote reference board: {out}")


if __name__ == "__main__":
    stage = sys.argv[1] if len(sys.argv) > 1 else "baseline_v3.1"
    write_manifest(stage=stage)
    if stage == "baseline_v3.1":
        build_reference_board()
