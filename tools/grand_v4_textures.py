"""Original pixel art for the Liga workshop and its wayfinding system."""

from PIL import Image, ImageDraw

SIGNS = {
    "royale": ("ROYALE", "#294a43", "#9bdec9",
               ((8, 2), (10, 7), (15, 9), (10, 11), (8, 16), (6, 11), (1, 9), (6, 7))),
    "cards": ("CARDS", "#342741", "#f0cee8",
              ((2, 5), (8, 3), (9, 5), (14, 5), (14, 15), (7, 15), (7, 13), (4, 14))),
    "classic": ("CLASSICS", "#283b4a", "#aeeced",
                ((4, 3), (13, 3), (13, 6), (12, 6), (12, 10), (14, 12), (14, 15), (3, 15), (3, 6))),
    "mechanisms": ("LAB", "#43362d", "#ffdbab",
                   ((10, 2), (3, 10), (7, 10), (5, 16), (14, 7), (10, 7))),
}


def compass(draw, x, y, radius, ink):
    draw.polygon(((x, y-radius), (x+2, y-2), (x+radius, y), (x+2, y+2),
                  (x, y+radius), (x-2, y+2), (x-radius, y), (x-2, y-2)), fill=ink)


def route():
    image = Image.new("RGB", (48, 48), "#214e49")
    draw = ImageDraw.Draw(image)
    draw.rectangle((1, 1, 46, 46), outline="#376d60")
    draw.rectangle((3, 3, 44, 44), outline="#699989")
    draw.line((0, 24, 47, 24), fill="#214e49", width=5)
    draw.line((24, 0, 24, 47), fill="#214e49", width=5)
    for x, y in ((8, 8), (39, 8), (8, 39), (39, 39)):
        draw.rectangle((x-2, y-2, x+2, y+2), outline="#728c70")
    draw.line((0, 24, 47, 24), fill="#acc1a1")
    draw.line((24, 0, 24, 47), fill="#acc1a1")
    draw.polygon(((24, 10), (37, 24), (24, 37), (10, 24)), fill="#133b3b", outline="#9fac8e")
    compass(draw, 24, 24, 10, "#e7c890")
    draw.rectangle((23, 23, 25, 25), fill="#97605c")
    return image


def sign_texture(key, pixel_word):
    text, background, accent, icon = SIGNS[key]
    image = Image.new("RGB", (96, 32), background)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 95, 31), outline="#18252f")
    draw.line((2, 2, 93, 2), fill=accent, width=2)
    draw.line((2, 29, 93, 29), fill=accent)
    draw.rectangle((4, 6, 26, 25), fill="#171f28")
    draw.polygon([(x+7, y+7) for x, y in icon], fill=accent)
    if key == "cards":
        draw.line((17, 13, 17, 19), fill=background)
        draw.line((18, 12, 20, 12), fill=background)
    if key == "classic":
        draw.rectangle((12, 12, 17, 15), fill=background)
    pixel_word(draw, text, 30+(64-(len(text)*8-2))//2, 11, "#fff3de", 2)
    if key == "cards":
        draw.line((81, 22, 88, 22, 85, 19), fill=accent, width=1)
        draw.line((88, 22, 85, 25), fill=accent)
    return image


def workshop_texture(key, pixel_word):
    if key.startswith("mark_sign_"):
        return sign_texture(key.removeprefix("mark_sign_"), pixel_word)
    if key == "mark_v4_route":
        return route()
    if key == "mark_v4_fluting":
        image = Image.new("RGB", (16, 16), "#e5dcd0")
        draw = ImageDraw.Draw(image)
        for x in (1, 6, 11):
            draw.line((x, 0, x, 15), fill="#a3a6a1")
            draw.line((x+1, 0, x+1, 15), fill="#f4eadd")
        return image
    if key == "mark_v4_crest":
        image = Image.new("RGB", (16, 16), "#214f56")
        draw = ImageDraw.Draw(image)
        draw.rectangle((0, 0, 15, 15), outline="#839c9b")
        compass(draw, 8, 8, 5, "#e1ce9e")
        return image
    return None
