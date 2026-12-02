"""Rebuild Cobble Royale's original block models, textures, and placement drops."""

import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = ROOT / 'assets/cobbleroyale'
DATA = ROOT / 'data/cobbleroyale'
NAMESPACE = 'cobbleroyale'
GAMES = ('slots', 'blackjack', 'european_roulette', 'american_roulette', 'poker')
FACES = ('down', 'up', 'north', 'south', 'west', 'east')

DARK = '#1a1521'
PLUM = '#2b2030'
GOLD = '#bb8b47'
HIGHLIGHT = '#efd38d'
GREEN = '#27694f'
CREAM = '#fff2cb'
RED = '#b63c43'

EUROPEAN = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23,
            10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26]
AMERICAN = [0, 28, 9, 26, 30, 11, 7, 20, 32, 17, 5, 22, 34, 15, 3, 24, 36, 13, 1,
            37, 27, 10, 25, 29, 12, 8, 19, 31, 18, 6, 21, 33, 16, 4, 23, 35, 14, 2]
RED_POCKETS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}
DIGITS = ('111101101101111', '010110010010111', '111001111100111', '111001111001111',
          '101101111001001', '111100111001111', '111100111101111', '111001001001001',
          '111101111101111', '111101111001111')


def write_json(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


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


def materials():
    palettes = {
        'shell': (DARK, '#282130', '#221a28'),
        'lacquer': ('#431f32', '#552739', '#622e41'),
        'steel': ('#273b48', '#314854', '#385260'),
        'brass': (GOLD, '#cf9d56', '#e2b976'),
        'cushion': ('#452a2f', '#572e3c', '#653443'),
        'lamp': ('#94323c', '#ad434b', '#ca6561'),
    }
    for name, (base, shade, shine) in palettes.items():
        image = Image.new('RGB', (16, 16), base)
        draw = ImageDraw.Draw(image)
        for y in range(16):
            for x in range(16):
                if (x * 3 + y * 5 + x * y) % 19 == 0:
                    draw.point((x, y), fill=shade)
        if name in ('shell', 'lacquer', 'steel', 'brass'):
            draw.line((0, 0, 15, 0), fill=shine)
        if name in ('cushion', 'brass'):
            draw.line((0, 15, 15, 15), fill=shade)
        save_texture(image, f'block/{name}')


def artwork():
    marquee = Image.new('RGB', (32, 16), DARK)
    draw = ImageDraw.Draw(marquee)
    draw.rectangle((1, 1, 30, 14), outline=GOLD)
    for x in (10, 14, 18):
        pixel_digit(draw, '9', x + 1, 6, 1, '#9e523b')
        pixel_digit(draw, '9', x, 5, 1, HIGHLIGHT)
    draw.point((5, 7), fill=CREAM)
    draw.point((26, 7), fill=CREAM)
    save_texture(marquee, 'block/slots_marquee')

    panel = Image.new('RGB', (32, 16), PLUM)
    draw = ImageDraw.Draw(panel)
    draw.rectangle((1, 1, 30, 14), outline=GOLD)
    draw.rectangle((7, 4, 16, 11), fill=DARK, outline='#75534f')
    draw.line((9, 7, 14, 7), fill='#407971')
    draw.line((9, 9, 13, 9), fill='#53aa89')
    draw.ellipse((21, 5, 25, 10), fill=RED, outline=HIGHLIGHT)
    draw.point((23, 6), fill=CREAM)
    save_texture(panel, 'block/slots_console')

    for game in GAMES[1:]:
        base = {'blackjack': GREEN, 'poker': '#22575a',
                'european_roulette': '#1b5943', 'american_roulette': '#324554'}[game]
        image = Image.new('RGB', (32, 32), base)
        draw = ImageDraw.Draw(image)
        for y in range(1, 31):
            for x in range(1, 31):
                if (x * 3 + y * 5 + x * y) % 23 == 0:
                    draw.point((x, y), fill='#3a7968')
        draw.rectangle((1, 1, 30, 30), outline=GOLD)
        if game == 'blackjack':
            draw.arc((5, 4, 26, 26), 0, 180, fill=HIGHLIGHT)
            for x, y in ((6, 20), (13, 25), (20, 25), (25, 20)):
                draw.rectangle((x, y, x + 2, y + 3), outline='#b8b386')
        elif game == 'poker':
            for x in range(6, 26, 4):
                draw.rectangle((x, 13, x + 2, 18), outline='#9cb68c')
            draw.line((5, 23, 26, 23), fill=HIGHLIGHT)
            for x in range(4, 30, 6):
                draw.point((x, 26), fill=CREAM)
        else:
            draw.ellipse((4, 4, 27, 27), outline=HIGHLIGHT)
            draw.line((2, 16, 4, 16), fill=CREAM)
            draw.line((27, 16, 29, 16), fill=CREAM)
        save_texture(image, f'block/{game}_felt')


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


def part(start, end, material, **face_material):
    return {'from': list(start), 'to': list(end), 'faces': {
        face: {'uv': [0, 0, 16, 16], 'texture': '#' + face_material.get(face, material)}
        for face in FACES
    }}


def slot_model():
    elements = [
        part((2, 0, 2), (14, 1, 14), 'brass'),
        part((2, 1, 3), (14, 7, 14), 'shell', north='console'),
        part((2, 7, 2), (14, 7.5, 14), 'brass'),
        part((2, 7.5, 3), (14, 12, 14), 'shell'),
        part((2, 12, 2), (14, 14, 14), 'lacquer', north='marquee'),
        part((2, 14, 2), (14, 14.5, 14), 'brass'),
        part((2, 7.5, 1), (3.3, 12, 3), 'brass'),
        part((12.7, 7.5, 1), (14, 12, 3), 'brass'),
        part((3.3, 7.5, 1), (12.7, 8.2, 3), 'brass'),
        part((3.3, 11.5, 1), (12.7, 12, 3), 'brass'),
        part((1.15, 5.5, 8), (2, 11, 9.5), 'lacquer'),
        part((0.8, 10.5, 7.5), (2, 12, 10), 'lamp'),
        part((14, 3, 3.5), (14.4, 7, 12), 'steel'),
        part((1.6, 3, 3.5), (2, 5, 12), 'steel'),
    ]
    return elements, {'marquee': 'slots_marquee', 'console': 'slots_console'}


def table_model(game):
    shell, pad = {'blackjack': ('lacquer', 'cushion'), 'poker': ('steel', 'shell'),
                  'european_roulette': ('shell', 'lacquer'), 'american_roulette': ('steel', 'cushion')}[game]
    elements = [part((3, 0, 3), (13, 1, 13), 'brass'), part((4, 1, 4), (12, 2, 12), shell)]
    if 'roulette' in game:
        elements += [part((6, 2, 6), (10, 9.5, 10), shell),
                     part((5, 2, 5), (11, 3, 11), 'brass'),
                     part((5, 8.5, 5), (11, 9.5, 11), 'brass')]
    else:
        for x in (3.5, 10.5):
            for z in (4, 10):
                elements.append(part((x, 2, z), (x + 2, 9.5, z + 2), shell))
    elements += [
        part((1.5, 9.5, 1.5), (14.5, 10.2, 14.5), 'brass'),
        part((.75, 10.2, 2.25), (15.25, 11.65, 13.75), pad),
        part((2.25, 10.2, .75), (13.75, 11.65, 15.25), pad),
        part((2, 11.65, 2), (14, 12, 14), shell, up='felt'),
        part((4, 10.35, .65), (12, 11.25, .75), 'brass'),
        part((7, 10.65, .55), (9, 11.45, .65), 'lamp'),
    ]
    return elements, {'felt': f'{game}_felt'}


def models_and_data():
    all_materials = ('shell', 'lacquer', 'steel', 'brass', 'cushion', 'lamp')
    for game in GAMES:
        model = f'{NAMESPACE}:block/{game}'
        elements, bespoke = slot_model() if game == 'slots' else table_model(game)
        materials_used = {face['texture'][1:] for element in elements for face in element['faces'].values()}
        textures = {name: f'{NAMESPACE}:block/{name}' for name in all_materials if name in materials_used}
        textures.update({name: f'{NAMESPACE}:block/{texture}' for name, texture in bespoke.items()})
        textures['particle'] = f'{NAMESPACE}:block/shell'
        write_json(ASSETS / f'models/block/{game}.json',
                   {'parent': 'minecraft:block/block', 'textures': textures, 'elements': elements})
        write_json(ASSETS / f'models/item/{game}.json', {'parent': model})
        write_json(ASSETS / f'blockstates/{game}.json', {'variants': {
            f'facing={face}': {'model': model, **({'y': angle} if angle else {})}
            for face, angle in (('north', 0), ('east', 90), ('south', 180), ('west', 270))
        }})
        item = f'{NAMESPACE}:{game}'
        write_json(DATA / f'loot_table/blocks/{game}.json', {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': item}],
            'conditions': [{'condition': 'minecraft:survives_explosion'}],
        }]})
        material, centerpiece = {
            'slots': ('minecraft:redstone', 'minecraft:dropper'),
            'blackjack': ('minecraft:paper', 'minecraft:bookshelf'),
            'european_roulette': ('minecraft:green_dye', 'minecraft:compass'),
            'american_roulette': ('minecraft:red_dye', 'minecraft:compass'),
            'poker': ('minecraft:paper', 'minecraft:lectern'),
        }[game]
        write_json(DATA / f'recipe/{game}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc',
            'pattern': ['GAG', 'ACA', 'OWO'], 'key': {
                'G': {'item': 'minecraft:gold_ingot'}, 'A': {'item': material},
                'C': {'item': centerpiece}, 'O': {'item': 'minecraft:obsidian'},
                'W': {'item': 'minecraft:green_wool'},
            }, 'result': {'id': item, 'count': 1}})

    grand_table_parts = ('wheel_fl', 'wheel_fr', 'wheel_bl', 'wheel_br',
                         'felt_f1', 'felt_f2', 'felt_f3', 'felt_b1', 'felt_b2', 'felt_b3')
    grand_stool_parts = ('stool_0', 'stool_1', 'stool_2', 'stool_3', 'stool_4', 'stool_5')
    for variant, shell, pad, felt, dye, compact_id in (
        ('european_roulette_grand', 'shell', 'lacquer', 'european_roulette_felt',
         'minecraft:green_wool', f'{NAMESPACE}:european_roulette'),
        ('american_roulette_grand', 'steel', 'cushion', 'american_roulette_felt',
         'minecraft:red_wool', f'{NAMESPACE}:american_roulette'),
    ):
        table_elements = [
            part((1, 0, 1), (15, 1, 15), 'brass'),
            part((2, 1, 2), (14, 9.5, 14), shell),
            part((0, 9.5, 0), (16, 10.5, 16), 'brass'),
            part((0, 10.5, 0), (16, 12.2, 16), pad),
            part((0, 12.2, 0), (16, 12.5, 16), shell, up='felt'),
        ]
        stool_elements = [
            part((4.5, 0, 4.5), (11.5, 1, 11.5), 'brass'),
            part((7, 1, 7), (9, 6.5, 9), 'steel'),
            part((5.5, 3, 5.5), (10.5, 3.6, 10.5), 'brass'),
            part((3.5, 6.5, 3.5), (12.5, 7.2, 12.5), 'brass'),
            part((3.2, 7.2, 3.2), (12.8, 8.5, 12.8), pad),
        ]
        table_textures = {
            'shell': f'{NAMESPACE}:block/shell', 'steel': f'{NAMESPACE}:block/steel',
            'lacquer': f'{NAMESPACE}:block/lacquer', 'cushion': f'{NAMESPACE}:block/cushion',
            'brass': f'{NAMESPACE}:block/brass', 'felt': f'{NAMESPACE}:block/{felt}',
            'particle': f'{NAMESPACE}:block/{shell}',
        }
        write_json(ASSETS / f'models/block/{variant}_table.json',
                   {'parent': 'minecraft:block/block', 'textures': table_textures, 'elements': table_elements})
        write_json(ASSETS / f'models/block/{variant}_stool.json',
                   {'parent': 'minecraft:block/block', 'textures': {
                       'brass': f'{NAMESPACE}:block/brass', 'steel': f'{NAMESPACE}:block/steel',
                       'lacquer': f'{NAMESPACE}:block/lacquer', 'cushion': f'{NAMESPACE}:block/cushion',
                       'particle': f'{NAMESPACE}:block/{pad}',
                   }, 'elements': stool_elements})
        write_json(ASSETS / f'models/item/{variant}.json', {'parent': f'{NAMESPACE}:block/{variant}_table'})
        variants = {}
        for face, angle in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
            for p in grand_table_parts:
                variants[f'facing={face},part={p}'] = {
                    'model': f'{NAMESPACE}:block/{variant}_table', **({'y': angle} if angle else {})
                }
            for p in grand_stool_parts:
                variants[f'facing={face},part={p}'] = {
                    'model': f'{NAMESPACE}:block/{variant}_stool', **({'y': angle} if angle else {})
                }
        write_json(ASSETS / f'blockstates/{variant}.json', {'variants': variants})
        write_json(DATA / f'loot_table/blocks/{variant}.json', {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'{NAMESPACE}:{variant}', 'conditions': [{
                'condition': 'minecraft:block_state_property', 'block': f'{NAMESPACE}:{variant}',
                'properties': {'part': 'wheel_fl'},
            }]}], 'conditions': [{'condition': 'minecraft:survives_explosion'}],
        }]})
        write_json(DATA / f'recipe/{variant}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc',
            'pattern': ['GWG', 'WRW', 'OLO'], 'key': {
                'G': {'item': 'minecraft:gold_block'}, 'W': {'item': dye}, 'R': {'item': compact_id},
                'O': {'item': 'minecraft:obsidian'}, 'L': {'item': 'minecraft:redstone_lamp'},
            }, 'result': {'id': f'{NAMESPACE}:{variant}', 'count': 1}})


def atlas():
    image = Image.new('RGBA', (128, 64))
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 16, 11, 31), fill=CREAM)
    draw.rectangle((1, 17, 10, 30), fill='#793c50', outline=GOLD)
    emblem(draw, 2, 20, '#934453', HIGHLIGHT)
    draw.point((2, 18), fill=CREAM)
    draw.point((9, 29), fill=CREAM)

    draw.rectangle((16, 16, 31, 31), fill='#2c2132', outline=GOLD)
    draw.rectangle((18, 18, 29, 28), fill='#eacc88')
    draw.line((18, 19, 28, 19), fill=CREAM)
    draw.rectangle((20, 22, 21, 24), fill=DARK)
    draw.rectangle((26, 22, 27, 24), fill=DARK)
    draw.line((22, 26, 25, 26), fill='#9a384b')
    draw.point((19, 25), fill='#dc7768')
    draw.point((28, 25), fill='#dc7768')
    draw.line((17, 29, 30, 29), fill='#9d3851')
    draw.rectangle((120, 56, 127, 63), fill='white')
    save_texture(image, 'entity/casino_details')


def wheel(game, pockets):
    center, radius = 128, 124
    image = Image.new('RGBA', (256, 256))
    draw = ImageDraw.Draw(image)
    draw.ellipse((4, 4, 251, 251), fill='#674036', outline=HIGHLIGHT, width=3)
    draw.ellipse((14, 14, 241, 241), fill='#2b1727', outline=GOLD, width=2)
    count = len(pockets)
    for index, number in enumerate(pockets):
        angle = index * 2 * math.pi / count
        half_width = math.pi / count
        points = [(center + r * math.sin(a), center - r * math.cos(a))
                  for r, a in ((109, angle - half_width), (109, angle + half_width),
                               (77, angle + half_width), (77, angle - half_width))]
        colour = '#216c50' if number in (0, 37) else RED if number in RED_POCKETS else DARK
        draw.polygon(points, fill=colour)
        draw.line((points[0], points[3]), fill=GOLD)
        digits = '00' if number == 37 else str(number)
        x = round(center + 94 * math.sin(angle) - (len(digits) * 4 - 1) / 2)
        y = round(center - 94 * math.cos(angle) - 2)
        for offset, digit in enumerate(digits):
            for cell, bit in enumerate(DIGITS[int(digit)]):
                if bit == '1':
                    draw.point((x + offset * 4 + cell % 3, y + cell // 3), fill=CREAM)
    draw.ellipse((center - 75, center - 75, center + 75, center + 75), fill=PLUM, outline=GOLD, width=2)
    draw.ellipse((center - 53, center - 53, center + 53, center + 53), fill='#734639', outline=HIGHLIGHT, width=2)
    draw.ellipse((center - 47, center - 47, center + 47, center + 47), fill='#9b614b', outline=GOLD, width=2)
    for index in range(8):
        angle = index * math.pi / 4
        draw.line((center, center, center + 46 * math.sin(angle), center - 46 * math.cos(angle)), fill='#bc8a57', width=2)
    draw.ellipse((center - 19, center - 19, center + 19, center + 19), fill=GOLD, outline=HIGHLIGHT, width=2)
    draw.pieslice((center - 16, center - 16, center + 16, center + 16), 180, 360, fill=RED)
    draw.pieslice((center - 16, center - 16, center + 16, center + 16), 0, 180, fill=CREAM)
    draw.rectangle((center - 15, center - 2, center + 15, center + 2), fill=DARK)
    draw.ellipse((center - 5, center - 5, center + 5, center + 5), fill=CREAM, outline=DARK)
    save_texture(image, f'entity/{game}_wheel')


if __name__ == '__main__':
    materials()
    artwork()
    icon()
    models_and_data()
    atlas()
    casino_gui()
    wheel('european_roulette', EUROPEAN)
    wheel('american_roulette', AMERICAN)
