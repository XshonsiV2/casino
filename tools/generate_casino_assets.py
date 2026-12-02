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
    emblem(draw, 12, 4, RED, HIGHLIGHT)
    for x in (4, 7, 10, 21, 24, 27):
        draw.line((x, 7, x, 8), fill=HIGHLIGHT)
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


def atlas():
    image = Image.new('RGBA', (128, 64))
    draw = ImageDraw.Draw(image)
    # Each eight-pixel square is one reel symbol. Keep this order in sync with the renderer.
    emblem(draw, 0, 0, RED, GOLD)
    emblem(draw, 8, 0, '#479ab0', '#83c8ce')
    emblem(draw, 16, 0, '#a37842', HIGHLIGHT)
    draw.polygon([(27, 1), (28, 0), (30, 1), (30, 4), (28, 7), (25, 6), (24, 3)], fill='#d45e63')
    draw.line((27, 2, 29, 0), fill='#78ba7b')
    draw.point((26, 3), fill='#ffb3a0')
    draw.polygon([(36, 0), (37, 2), (39, 3), (37, 4), (36, 7), (34, 4), (32, 3), (35, 2)], fill=HIGHLIGHT)
    draw.point((36, 3), fill=CREAM)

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
    draw.ellipse((center - 14, center - 14, center + 14, center + 14), fill=GOLD, outline=HIGHLIGHT, width=2)
    draw.ellipse((center - 6, center - 6, center + 6, center + 6), fill=CREAM)
    save_texture(image, f'entity/{game}_wheel')


if __name__ == '__main__':
    materials()
    artwork()
    icon()
    models_and_data()
    atlas()
    wheel('european_roulette', EUROPEAN)
    wheel('american_roulette', AMERICAN)
