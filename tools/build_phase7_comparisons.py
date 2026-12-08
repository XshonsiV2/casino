"""Build crisp side-by-side BEFORE / AFTER visual comparison plates for Phase 7."""

from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BEFORE = ROOT / "docs/evidence/v43-phase7/before"
AFTER = ROOT / "docs/evidence/v43-phase7/after"
OUT = ROOT / "docs/evidence/v43-phase7/comparisons"


def make_pair(filename: str, title: str, out_name: str, crop_box=None):
    b_path = BEFORE / filename
    a_path = AFTER / filename
    if not b_path.exists() or not a_path.exists():
        print(f"Skipping {filename} (missing pair)")
        return
    im_b = Image.open(b_path).convert("RGB")
    im_a = Image.open(a_path).convert("RGB")
    if crop_box:
        im_b = im_b.crop(crop_box)
        im_a = im_a.crop(crop_box)
    tw, th = 960, int(960 * im_b.height / im_b.width)
    im_b = im_b.resize((tw, th), Image.Resampling.LANCZOS)
    im_a = im_a.resize((tw, th), Image.Resampling.LANCZOS)

    header_h = 56
    gap = 12
    canvas = Image.new("RGB", (tw * 2 + gap * 3, th + header_h + gap), "#0b0d1a")
    draw = ImageDraw.Draw(canvas)
    draw.rectangle((0, 0, canvas.width - 1, canvas.height - 1), outline="#c9973a", width=2)
    draw.rectangle((0, 0, canvas.width, header_h), fill="#111428")
    draw.line((0, header_h, canvas.width, header_h), fill="#f5d06a", width=2)
    font_path = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
    if Path(font_path).exists():
        font = ImageFont.truetype(font_path, 22)
        small = ImageFont.truetype(font_path, 17)
    else:
        font = ImageFont.load_default(size=22)
        small = ImageFont.load_default(size=18)
    draw.text((24, 15), f"COBBLE ROYALE V4.3 PHASE 7  |  {title}", fill="#f5d06a", font=font)

    canvas.paste(im_b, (gap, header_h))
    canvas.paste(im_a, (tw + gap * 2, header_h))

    # Corner badges
    for x, label, bg in ((gap + 14, "BEFORE (V4.2 / Liga)", "#5c1a28"), (tw + gap * 2 + 14, "AFTER (V4.3 Phase 7 AAA)", "#155c3e")):
        draw.rectangle((x, header_h + 12, x + 280, header_h + 44), fill=bg, outline="#f5d06a", width=2)
        draw.text((x + 12, header_h + 18), label, fill="#f8f2e4", font=small)

    OUT.mkdir(parents=True, exist_ok=True)
    canvas.save(OUT / out_name, optimize=True)
    print(f"Wrote {OUT / out_name}")


def main():
    pairs = [
        ("01_games_classics_1_5.png", "3D Models: Classics (Slots, Blackjack, Euro & US Roulette, Hold'em)", "compare_01_classics_3d.png"),
        ("02_games_fast_6_11.png", "3D Models: Fast & Card Games (Coin Flip, Hi-Lo, Chuck-a-Luck, Red Dog, Fan-Tan, Andar Bahar)", "compare_02_fast_3d.png"),
        ("03_games_arcade_vip_12_17.png", "3D Models: Arcade & VIP (Boule, Stud, Mines, Limbo, Crash, Omaha)", "compare_03_arcade_vip_3d.png"),
        ("04_furniture_14_families.png", "3D Models: 14 Grand Furniture Families & Art Déco Decor", "compare_04_furniture_3d.png"),
        ("05_compact_5_variants.png", "3D Models: 5 Compact Classic Variants", "compare_05_compacts_3d.png"),
        ("ui_slots.png", "UI Overhaul: Pokédex Royale Slots", "compare_ui_slots.png"),
        ("ui_blackjack.png", "UI Overhaul: Luxury Trainer Club Blackjack", "compare_ui_blackjack.png"),
        ("ui_american_roulette.png", "UI Overhaul: Ultra Ball American Roulette", "compare_ui_american_roulette.png"),
        ("ui_mines.png", "UI Overhaul: Mines Underground Crystal Vault", "compare_ui_mines.png"),
        ("ui_limbo.png", "UI Overhaul: Limbo Psychic Energy Reactor", "compare_ui_limbo.png"),
        ("ui_crash.png", "UI Overhaul: Crash Celestial Flight Simulator", "compare_ui_crash.png"),
    ]
    for fn, title, out in pairs:
        make_pair(fn, title, out)


if __name__ == "__main__":
    main()
