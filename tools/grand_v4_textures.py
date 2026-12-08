"""Original Phase 7 Art Déco Pokémon Luxury pixel art for carpets, fluted marble, crests, and wayfinding signs."""

from PIL import Image, ImageDraw

SIGNS = {
    "royale": ("ROYALE", "#5e1426", "#f5cf68", "pokeball"),
    "cards": ("CARDS", "#371958", "#f5cf68", "cards"),
    "classic": ("CLASSICS", "#141f46", "#f5cf68", "pokeball"),
    "mechanisms": ("ARCADE", "#1b143b", "#5ce1ff", "bolt"),
}


def pokeball_medallion(draw, cx, cy, r):
    draw.ellipse((cx - r - 2, cy - r - 2, cx + r + 2, cy + r + 2), fill="#e6be5c", outline="#1a0810")
    draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill="#111428")
    draw.pieslice((cx - r + 1, cy - r + 1, cx + r - 1, cy + r - 1), 180, 360, fill="#d62c3e")
    draw.pieslice((cx - r + 1, cy - r + 1, cx + r - 1, cy + r - 1), 0, 180, fill="#f4ede0")
    draw.rectangle((cx - r + 1, cy - 1, cx + r - 1, cy + 1), fill="#111428")
    draw.ellipse((cx - 3, cy - 3, cx + 3, cy + 3), fill="#111428", outline="#f5cf68")
    draw.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill="#fff8e8")


def route():
    """Concept Sheet 2 Item 12: Crimson Velvet Grand Carpet with Brushed Gold Frame & Poké Ball Medallion."""
    image = Image.new("RGB", (48, 48), "#7c182c")
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 47, 47), outline="#2a0a14")
    draw.rectangle((1, 1, 46, 46), outline="#c9973a")
    draw.rectangle((2, 2, 45, 45), outline="#f5cf68")
    draw.rectangle((4, 4, 43, 43), outline="#4d0d1c")
    draw.rectangle((5, 5, 42, 42), outline="#d9ab4c")
    # Art Déco corner filigree chevrons
    for x, y in ((7, 7), (38, 7), (7, 38), (38, 38)):
        draw.rectangle((x, y, x + 2, y + 2), fill="#f5cf68")
    # Subtle velvet weave dots
    for y in range(8, 40, 4):
        for x in range(8, 40, 4):
            draw.point((x, y), fill="#641122")
    # Gold cardinal rays behind central Poké Ball
    draw.line((8, 24, 39, 24), fill="#b8842c", width=1)
    draw.line((24, 8, 24, 39), fill="#b8842c", width=1)
    pokeball_medallion(draw, 24, 24, 10)
    return image


def sign_texture(key, pixel_word):
    text, background, accent, icon = SIGNS[key]
    image = Image.new("RGB", (96, 32), background)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 95, 31), outline="#0b0d1a")
    draw.rectangle((1, 1, 94, 30), outline="#c9973a")
    draw.line((2, 2, 93, 2), fill=accent, width=2)
    draw.line((2, 29, 93, 29), fill=accent)
    draw.rectangle((4, 5, 26, 26), fill="#0e1022", outline="#c9973a")
    if icon == "pokeball":
        pokeball_medallion(draw, 15, 16, 7)
    elif icon == "cards":
        draw.rectangle((8, 8, 17, 20), fill="#f8f2e4", outline="#f5cf68")
        draw.rectangle((13, 11, 22, 23), fill="#d62c3e", outline="#f5cf68")
        draw.polygon(((17, 14), (20, 17), (17, 20), (14, 17)), fill="#f8f2e4")
    else:
        draw.polygon(((17, 7), (10, 16), (15, 16), (13, 24), (21, 14), (16, 14)), fill=accent)
    pixel_word(draw, text, 30 + (64 - (len(text) * 8 - 2)) // 2, 11, "#f8f2e4", 2)
    return image


def workshop_texture(key, pixel_word):
    if key.startswith("mark_sign_"):
        return sign_texture(key.removeprefix("mark_sign_"), pixel_word)
    if key == "mark_v4_route":
        return route()
    if key == "mark_v4_fluting":
        # Concept Sheet 2 Item 9: Ivory Marble Fluted Column with subtle brushed gold inlay
        image = Image.new("RGB", (16, 16), "#f0e7d8")
        draw = ImageDraw.Draw(image)
        for x in (1, 6, 11):
            draw.line((x, 0, x, 15), fill="#c7baa4")
            draw.line((x + 1, 0, x + 1, 15), fill="#faf5ec")
        draw.line((8, 0, 8, 15), fill="#d9ab4c")
        return image
    if key == "mark_v4_crest":
        # Concept Sheet 2 Item 11: Crimson & Gold Art Déco Poké Emblem Crest
        image = Image.new("RGB", (16, 16), "#6b1528")
        draw = ImageDraw.Draw(image)
        draw.rectangle((0, 0, 15, 15), outline="#e6be5c")
        draw.rectangle((1, 1, 14, 14), outline="#9c6f26")
        draw.ellipse((3, 3, 12, 12), fill="#111428", outline="#f5cf68")
        draw.pieslice((4, 4, 11, 11), 180, 360, fill="#d62c3e")
        draw.pieslice((4, 4, 11, 11), 0, 180, fill="#f4ede0")
        draw.line((4, 8, 11, 8), fill="#111428")
        draw.point((8, 8), fill="#f5cf68")
        return image
    return None
