"""Rebuild Cobble Royale's original GUI and physical art assets."""

from pathlib import Path

from PIL import Image, ImageDraw

from casino_pixel_art import draw_world_textures
from casino_world_art import write_production_models

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = ROOT / 'assets/cobbleroyale'
DARK = '#1a1521'
PLUM = '#2b2030'
GOLD = '#bb8b47'
HIGHLIGHT = '#efd38d'
GREEN = '#27694f'
CREAM = '#fff2cb'
RED = '#b63c43'

DIGITS = ('111101101101111', '010110010010111', '111001111100111', '111001111001111',
          '101101111001001', '111100111001111', '111100111101111', '111001001001001',
          '111101111101111', '111101111001111')


def save_texture(image, path):
    target = ASSETS / f'textures/{path}.png'
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target, optimize=True)


def emblem(draw, x, y, shell=RED, rim=GOLD):
    draw.polygon([(x + 2, y), (x + 5, y), (x + 7, y + 2), (x + 7, y + 5),
                  (x + 5, y + 7), (x + 2, y + 7), (x, y + 5), (x, y + 2)], fill=rim)
    draw.rectangle((x + 2, y + 1, x + 5, y + 2), fill=shell)
    draw.rectangle((x + 1, y + 3, x + 6, y + 4), fill=DARK)
    draw.rectangle((x + 2, y + 5, x + 5, y + 6), fill=PLUM)
    draw.rectangle((x + 3, y + 3, x + 4, y + 4), fill=CREAM)



def pixel_digit(draw, digit, x, y, size, color):
    for index, bit in enumerate(DIGITS[int(digit)]):
        if bit == '1':
            left, top = x + (index % 3) * size, y + (index // 3) * size
            draw.rectangle((left, top, left + size - 1, top + size - 1), fill=color)


def creature(name):
    image = Image.new('RGBA', (24, 24))
    art = ImageDraw.Draw(image)
    ink, white = '#291e37', '#fff1cf'
    if name == 'leaf':
        art.polygon([(3, 17), (1, 15), (1, 13), (3, 11), (5, 13),
                     (7, 13), (7, 7), (11, 4), (16, 4), (21, 7),
                     (22, 11), (21, 17), (18, 20), (8, 21), (6, 19)], fill=ink)
        art.polygon([(9, 8), (6, 4), (10, 5), (10, 1), (13, 3), (17, 1),
                     (16, 6), (13, 9)], fill=ink)
        art.polygon([(9, 6), (11, 6), (11, 3), (13, 5), (16, 3), (15, 6),
                     (13, 8)], fill='#89cc70')
        art.polygon([(4, 14), (7, 15), (9, 9), (12, 6), (17, 6), (20, 8),
                     (21, 12), (19, 17), (15, 19), (9, 19), (7, 17), (4, 16)], fill='#397d53')
        art.polygon([(10, 10), (12, 7), (17, 7), (19, 9), (20, 13),
                     (16, 15), (11, 15), (9, 13)], fill='#71b86c')
        art.polygon([(10, 15), (17, 15), (18, 16), (15, 18), (10, 18)], fill='#e8db96')
        art.rectangle((11, 10, 12, 12), fill=ink)
        art.rectangle((17, 10, 18, 12), fill=ink)
        art.point((11, 10), fill=white)
        art.point((17, 10), fill=white)
        art.line((10, 14, 11, 14), fill='#f49279')
        art.line((17, 14, 18, 14), fill='#f49279')
        art.point((5, 15), fill='#9ccb71')
        art.line((10, 20, 11, 20), fill='#557c4c')
        art.line((16, 20, 17, 20), fill='#557c4c')
    elif name == 'water':
        art.polygon([(3, 8), (5, 8), (8, 5), (11, 5), (13, 1), (14, 1),
                     (16, 5), (19, 6), (20, 9), (23, 9), (23, 14), (20, 17),
                     (19, 20), (16, 22), (8, 22), (5, 20), (4, 16),
                     (1, 14), (0, 10), (1, 8)], fill=ink)
        art.polygon([(2, 9), (6, 11), (9, 7), (13, 7), (14, 3), (15, 6),
                     (18, 7), (20, 11), (22, 10), (21, 14), (19, 15),
                     (17, 20), (9, 20), (6, 18), (5, 14), (2, 13)], fill='#377caa')
        art.polygon([(7, 12), (9, 8), (13, 8), (15, 6), (17, 8), (18, 11),
                     (17, 16), (14, 18), (9, 18), (7, 16)], fill='#6fcacf')
        art.polygon([(8, 15), (11, 14), (17, 14), (17, 16), (14, 18),
                     (9, 18)], fill='#d6f1da')
        art.rectangle((9, 11, 10, 13), fill=ink)
        art.rectangle((15, 11, 16, 13), fill=ink)
        art.point((9, 11), fill=white)
        art.point((15, 11), fill=white)
        art.point((5, 12), fill='#c3ffed')
        art.point((20, 12), fill='#c3ffed')
        art.line((11, 15, 13, 15), fill='#926881')
    elif name == 'fire':
        art.polygon([(3, 9), (3, 4), (4, 2), (10, 6), (13, 4), (16, 6),
                     (20, 2), (21, 4), (21, 10), (23, 14), (21, 18),
                     (17, 20), (15, 22), (8, 22), (5, 20), (2, 18), (1, 14)], fill=ink)
        art.polygon([(5, 5), (9, 8), (13, 6), (16, 8), (19, 5), (19, 10),
                     (21, 14), (19, 17), (15, 18), (14, 20), (9, 20),
                     (6, 18), (4, 16), (3, 13), (5, 10)], fill='#ad4749')
        art.polygon([(5, 11), (8, 9), (11, 10), (13, 7), (15, 10), (18, 9),
                     (20, 13), (18, 16), (14, 15), (12, 18), (9, 16),
                     (6, 17), (4, 14)], fill='#ed8256')
        art.polygon([(5, 13), (7, 12), (10, 14), (12, 16), (14, 14),
                     (17, 12), (19, 14), (17, 17), (13, 17), (11, 19),
                     (9, 17), (6, 16)], fill='#ffe6a8')
        art.rectangle((8, 12, 9, 14), fill=ink)
        art.rectangle((15, 12, 16, 14), fill=ink)
        art.point((8, 12), fill=white)
        art.point((15, 12), fill=white)
        art.line((11, 16, 12, 16), fill='#9a3d47')
    elif name == 'berry':
        art.polygon([(9, 2), (13, 4), (16, 2), (21, 2), (20, 5), (17, 7),
                     (20, 9), (22, 13), (21, 18), (17, 21), (12, 21),
                     (9, 22), (4, 21), (2, 18), (2, 14), (4, 11),
                     (8, 9), (10, 6), (8, 4)], fill=ink)
        art.polygon([(10, 4), (13, 6), (16, 4), (19, 3), (19, 5),
                     (15, 8), (12, 10), (11, 7)], fill='#71ac64')
        art.polygon([(12, 11), (15, 9), (18, 9), (20, 12), (20, 17),
                     (17, 19), (13, 19), (10, 16), (10, 13)], fill='#ad488b')
        art.polygon([(5, 13), (8, 11), (11, 12), (14, 15), (13, 19),
                     (10, 20), (6, 20), (4, 18), (3, 16)], fill='#d86594')
        art.line((6, 14, 8, 13), fill='#ffafbd')
        art.line((15, 11, 17, 11), fill='#e899bf')
        art.point((6, 17), fill='#ffbc7e')
        art.point((17, 15), fill='#ffbc7e')
    return image


def casino_gui():
    symbols = Image.new('RGBA', (128, 32))
    for index, name in enumerate(('leaf', 'water', 'fire', 'berry')):
        symbols.alpha_composite(creature(name), (24 * index, 0))
    draw = ImageDraw.Draw(symbols)
    pixel_digit(draw, '9', 104, 5, 3, '#552f41')
    pixel_digit(draw, '9', 102, 3, 3, '#9e523b')
    pixel_digit(draw, '9', 103, 3, 3, '#f6bc49')
    draw.rectangle((103, 3, 111, 3), fill='#fff0b1')
    draw.rectangle((103, 4, 103, 11), fill='#fff0b1')
    for x, y in ((99, 9), (116, 5), (116, 17), (100, 18)):
        draw.point((x, y), fill='#df963d')
    save_texture(symbols, 'gui/slot_symbols')

    marquee = Image.new('RGBA', (96, 24))
    draw = ImageDraw.Draw(marquee)
    draw.polygon([(5, 0), (90, 0), (95, 5), (95, 18), (90, 23), (5, 23), (0, 18), (0, 5)],
                 fill='#8a4f40', outline='#f1c778')
    draw.polygon([(6, 2), (89, 2), (93, 6), (93, 17), (89, 21), (6, 21), (2, 17), (2, 6)],
                 fill='#45273a', outline='#bd754a')
    draw.rectangle((27, 4, 68, 20), fill='#281f31')
    emblem(draw, 10, 8, RED, HIGHLIGHT)
    emblem(draw, 78, 8, '#336a6e', HIGHLIGHT)
    for x in (33, 44, 55):
        pixel_digit(draw, '9', x + 1, 5, 2, '#9e523b')
        pixel_digit(draw, '9', x, 4, 2, '#ffd265')
        draw.line((x, 4, x + 5, 4), fill='#fff2bf')
    for x in (5, 22, 72, 90):
        draw.point((x, 4), fill=HIGHLIGHT)
        draw.point((x, 19), fill=HIGHLIGHT)
    save_texture(marquee, 'gui/marquee')

    cards = Image.new('RGBA', (64, 48))
    draw = ImageDraw.Draw(cards)
    for x in (0, 20, 40):
        draw.polygon([(x + 2, 0), (x + 17, 0), (x + 19, 2), (x + 19, 25),
                      (x + 17, 27), (x + 2, 27), (x, 25), (x, 2)],
                     fill='#263146', outline='#142339')
    draw.rectangle((2, 2, 17, 25), fill='#f5e3bb')
    draw.rectangle((3, 3, 16, 24), fill='#fff4d7')
    draw.rectangle((22, 2, 37, 25), fill='#bf8b62')
    draw.rectangle((23, 3, 36, 24), fill='#7c354c')
    for y in range(5, 24, 2):
        for x in range(24, 36, 2):
            if (x + y) % 4:
                draw.point((x, y), fill='#a44b58')
    emblem(draw, 26, 10, '#d36e63', '#f0c07d')
    draw.rectangle((42, 2, 57, 25), fill='#152b38', outline='#59817b')
    for dx in (0, 2, 4):
        draw.line((47 + dx, 12, 47 + dx, 14), fill='#466c74')
    ink, red = '#191a2b', '#9f294b'
    draw.ellipse((2, 32, 5, 35), fill=ink)
    draw.ellipse((0, 35, 3, 38), fill=ink)
    draw.ellipse((4, 35, 7, 38), fill=ink)
    draw.rectangle((3, 36, 4, 39), fill=ink)
    draw.polygon([(11, 32), (15, 35), (12, 39), (8, 36)], fill=red)
    draw.polygon([(16, 34), (18, 32), (20, 34), (21, 32), (23, 34),
                  (22, 36), (20, 39), (17, 36)], fill=red)
    draw.polygon([(27, 32), (31, 36), (30, 38), (28, 37),
                  (28, 39), (26, 39), (26, 37), (25, 38), (24, 36)], fill=ink)
    for y, shell, shine in ((42, '#624889', '#cb9af3'), (38, '#286b62', '#84ebbe'), (34, '#a74f52', '#ffc078')):
        draw.polygon([(34, y), (41, y), (43, y + 2), (43, y + 4),
                      (41, y + 5), (34, y + 5), (32, y + 4), (32, y + 2)], fill=shell, outline=ink)
        draw.line((35, y + 1, 40, y + 1), fill=shine)
        draw.point((34, y + 3), fill=shine)
        draw.point((41, y + 3), fill=shine)
    save_texture(cards, 'gui/cards')

    for name, base, fleck, trim in (
        ('slots', '#48265b', '#58316c', '#af77d3'),
        ('blackjack', '#28664a', '#327854', '#c79c5f'),
        ('poker', '#29496e', '#34567a', '#779dc4'),
        ('european_roulette', '#255356', '#32666a', '#68a89a'),
        ('american_roulette', '#5b3053', '#6a3b61', '#bd7a9e'),
    ):
        surface = Image.new('RGB', (64, 64), base)
        draw = ImageDraw.Draw(surface)
        for y in range(2, 62, 2):
            for x in range(2, 62, 2):
                if (x * 9 + y * 7 + x * y) % 19 < 3:
                    draw.point((x, y), fill=fleck)
        draw.rectangle((1, 1, 62, 62), outline=trim)
        draw.rectangle((3, 3, 60, 60), outline=fleck)
        if name == 'slots':
            for x in (5, 51):
                draw.line((x, 16, x + 7, 8), fill=trim)
                draw.line((x, 56, x + 7, 48), fill=trim)
                draw.line((x + 2, 22, x + 5, 19), fill='#f5aa66')
                draw.line((x + 2, 45, x + 5, 42), fill='#70d6cb')
        else:
            draw.line([(5, 17), (5, 12), (12, 5), (18, 5)], fill=trim)
            draw.line([(46, 58), (51, 58), (58, 51), (58, 46)], fill=trim)
        save_texture(surface, f'gui/felt_{name}')


def icon():
    image = Image.new('RGBA', (64, 64))
    draw = ImageDraw.Draw(image)
    frame = [(12, 3), (51, 3), (60, 12), (60, 51), (51, 60), (12, 60), (3, 51), (3, 12)]
    draw.polygon(frame, fill=DARK, outline=GOLD, width=2)
    draw.line((13, 5, 50, 5), fill=HIGHLIGHT)
    draw.line((5, 13, 5, 50), fill=HIGHLIGHT)
    for y in range(9, 56, 2):
        for x in range(9, 56, 2):
            if (x - y) % 8 == 0:
                draw.point((x, y), fill=PLUM)
    draw.ellipse((11, 11, 52, 52), fill=GOLD)
    draw.ellipse((13, 13, 50, 50), fill='#423042')
    draw.pieslice((16, 16, 47, 47), 180, 360, fill=RED)
    draw.arc((17, 17, 46, 46), 205, 288, fill='#ea7d73', width=2)
    draw.pieslice((16, 16, 47, 47), 0, 180, fill='#292231')
    draw.arc((16, 16, 47, 47), 10, 155, fill='#694756', width=2)
    draw.rectangle((16, 29, 47, 34), fill=DARK)
    draw.ellipse((25, 25, 38, 38), fill=GOLD)
    draw.ellipse((27, 27, 36, 36), fill=CREAM)
    draw.point((35, 35), fill=HIGHLIGHT)
    for x, y in ((10, 10), (53, 10), (10, 53), (53, 53)):
        draw.line((x - 1, y, x + 1, y), fill=HIGHLIGHT)
        draw.line((x, y - 1, x, y + 1), fill=HIGHLIGHT)
    image.resize((128, 128), Image.Resampling.NEAREST).save(ASSETS / 'icon.png', optimize=True)



if __name__ == '__main__':
    icon()
    casino_gui()
    draw_world_textures()
    write_production_models()
