"""Draw the physical collection's original pixel materials and printed layouts."""

from math import cos, pi, sin
from random import Random

from PIL import Image, ImageDraw

from casino_world_art import ART, ASSETS, GRAND_BOARD, GRAND_PAINT, read_roulette_layouts

BRASS = '#c9973a'
GOLD = '#f5d06a'
IVORY = '#f8f2e4'
INK = '#0e1022'
JADE = '#155c3e'
WINE = '#821d33'
GRAIN = {'shell': ('#4d221c', '#632e26', '#381612', '#7a3c30'),
         'lacquer': ('#8a1a2c', '#a82438', '#61101f', '#c9344a'),
         'ebony': ('#141628', '#1e223d', '#0b0d1a', '#2c3154')}
DIGITS = ('111101101101111', '010110010010111', '111001111100111', '111001111001111',
          '101101111001001', '111100111001111', '111100111101111', '111001001001001',
          '111101111101111', '111101111001111')
GLYPHS = dict(zip('0123456789', DIGITS, strict=True)) | {
    'A': '010101111101101', 'B': '110101110101110', 'C': '111100100100111',
    'D': '110101101101110', 'E': '111100110100111', 'F': '111100110100100',
    'G': '111100101101111', 'H': '101101111101101', 'I': '111010010010111',
    'J': '001001001101111', 'K': '101101110101101', 'L': '100100100100111',
    'M': '101111111101101', 'N': '101111111111101', 'O': '111101101101111',
    'P': '110101110100100', 'Q': '111101101111001', 'R': '110101110101101',
    'S': '111100111001111', 'T': '111010010010010', 'U': '101101101101111',
    'V': '101101101101010', 'W': '101101111111101', 'X': '101101010101101',
    'Y': '101101010010010', 'Z': '111001010100111', ' ': '0'*15,
    ':': '000010000010000', '-': '000000111000000',
}
POCKET_COLORS = {'RED': '#b52436', 'BLACK': '#161824', 'GREEN': '#166c45'}
OUTSIDE_LABELS = {
    'RED': 'RED', 'BLACK': 'BLACK', 'ODD': 'ODD', 'EVEN': 'EVEN', 'LOW': '1-18', 'HIGH': '19-36',
    'FIRST_DOZEN': '1ST 12', 'SECOND_DOZEN': '2ND 12', 'THIRD_DOZEN': '3RD 12',
    'FIRST_COLUMN': '2:1', 'SECOND_COLUMN': '2:1', 'THIRD_COLUMN': '2:1',
}


def texture(image, path, *, concept=False):
    directory = ART / 'textures-source' if concept else ASSETS / 'textures'
    out = directory / (path + '.png')
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out, optimize=True)


def letter_width(label, size):
    return (4 * len(label) - 1) * size


def text(draw, label, x, y, size=1, color=IVORY):
    for i, char in enumerate(label):
        for j, bit in enumerate(GLYPHS[char]):
            if bit == '1':
                u, v = x + (i*4 + j % 3)*size, y + j//3*size
                draw.rectangle((u, v, u+size-1, v+size-1), fill=color)


def centered(draw, label, x, y, size=1, color=IVORY):
    text(draw, label, round(x - letter_width(label, size)/2), round(y-2.5*size), size, color)


def diamond(draw, x, y, rx, ry, color, outline=None):
    draw.polygon(((x-rx, y), (x, y-ry), (x+rx, y), (x, y+ry)), fill=color, outline=outline)


def linen(width, height, palette):
    base, shade, glint = palette
    image = Image.new('RGB', (width, height), base)
    pixels = image.load()
    for y in range(height):
        for x in range(width):
            value = (x*29 + y*13 + (x^y)*17 + x*y*3) % 101
            if value < 9:
                pixels[x, y] = shade
            elif value < 14:
                pixels[x, y] = glint
    return image


FELT_JADE = ((20, 86, 58), (15, 70, 47), (28, 104, 70))
FELT_TEAL = ((22, 34, 74), (16, 25, 58), (32, 48, 96))
FELT_WINE = ((106, 24, 44), (84, 17, 35), (128, 34, 56))


def woods():
    for index, (name, (base, warm, dark, shine)) in enumerate(GRAIN.items()):
        bitmap = Image.new('RGB', (32, 32), base)
        draw = ImageDraw.Draw(bitmap)
        random = Random(394+index)
        for y in range(1, 32):
            for _ in range(2):
                x = random.randrange(32)
                span = random.randrange(4, 18)
                for dx in range(span):
                    draw.point(((x+dx) % 32, y), fill=(warm, dark, shine)[(y + x) % 3])
        for x, y in ((6, 12), (20, 25)):
            draw.line(((x-4, y), (x-2, y-1), (x+3, y-1), (x+5, y)), fill=dark)
            draw.line((x-2, y+1, x+2, y+1), fill=warm)
        texture(bitmap, 'block/'+name)


def simple_materials():
    woods()
    ramps = {
        'brass': ('#966637', '#ce9e56', '#82582e', '#e9c283'),
        'steel': ('#566363', '#819092', '#3c4949', '#b4bbaf'),
        'ivory': ('#d2b78d', '#ecd4a8', '#aa906c', '#f9e5ba'),
        'lamp': ('#a24045', '#d36355', '#732e33', '#f39170'),
        'light': ('#7ccd9c', '#a0ebbb', '#468672', '#ddfbcf'),
        'glass': ('#263635', '#445a50', '#20292b', '#577062'),
        'leather': ('#654149', '#755059', '#4d3037', '#a4776e'),
    }
    for name, (base, shine, low, highlight) in ramps.items():
        image = Image.new('RGB', (16, 16), base)
        draw = ImageDraw.Draw(image)
        draw.line((0, 0, 15, 0), fill=highlight)
        draw.line((0, 1, 15, 1), fill=shine)
        draw.line((0, 15, 15, 15), fill=low)
        draw.line((2, 11, 13, 11), fill=low)
        for x, y in ((2, 5), (5, 9), (7, 6), (13, 12), (11, 4)):
            draw.point((x, y), fill=shine)
        texture(image, 'block/'+name)
    sets = {'cushion': FELT_JADE, 'cushion_wine': FELT_WINE}
    for name, palette in sets.items():
        image = linen(32, 32, palette)
        draw = ImageDraw.Draw(image)
        draw.line((0, 1, 31, 1), fill=palette[2])
        draw.line((0, 14, 31, 14), fill=palette[1])
        for x in range(1, 32, 4):
            draw.line((x, 15, x+1, 15), fill=BRASS)
        texture(image, 'block/'+name)
    for name, palette in (('stool_green', FELT_JADE), ('stool_wine', FELT_WINE)):
        image = linen(32, 32, palette)
        draw = ImageDraw.Draw(image)
        draw.ellipse((4, 4, 27, 27), outline=palette[1], width=1)
        for i in range(16):
            angle = i * pi / 8
            draw.point((round(15.5 + 11.5*cos(angle)), round(15.5 + 11.5*sin(angle))), fill=BRASS)
        diamond(draw, 15.5, 15.5, 4, 3, palette[1], BRASS)
        texture(image, 'block/'+name)


def ornament():
    panel = Image.new('RGB', (32, 32), '#3f2822')
    d = ImageDraw.Draw(panel)
    d.rectangle((1, 1, 30, 30), outline='#71492e')
    d.rectangle((3, 3, 28, 28), outline=BRASS)
    for i, color in ((0, '#805433'), (3, BRASS), (6, GOLD)):
        d.line(((6+i, 6), (6+i, 12), (15, 21-i), (25-i, 12), (25-i, 6)), fill=color)
        d.line(((6+i, 25), (6+i, 22), (15, 13+i), (25-i, 22), (25-i, 25)), fill=color)
    diamond(d, 15, 16, 4, 4, JADE, GOLD)
    for x, y in ((2, 2), (29, 2), (2, 29), (29, 29)):
        d.point((x, y), fill=IVORY)
    texture(panel, 'block/marquetry')

    panel = Image.new('RGB', (64, 16), '#422a26')
    d = ImageDraw.Draw(panel)
    for x in range(0, 64, 8):
        diamond(d, x, 7, 4, 4, '#58372c', BRASS)
        diamond(d, x, 7, 1, 1, GOLD)
    d.line((0, 1, 63, 1), fill='#714b32')
    d.line((0, 14, 63, 14), fill='#714b32')
    texture(panel, 'block/frieze')

    panel = Image.new('RGB', (32, 16), '#2c2221')
    d = ImageDraw.Draw(panel)
    d.rectangle((0, 0, 31, 15), outline='#76614c')
    for y in (3, 6, 9, 12):
        d.line((5, y, 26, y), fill='#16191a')
        d.line((5, y+1, 26, y+1), fill='#66564d')
    texture(panel, 'block/vent')

    panel = Image.new('RGB', (32, 32), '#f8f2e4')
    d = ImageDraw.Draw(panel)
    d.rectangle((2, 2, 29, 29), fill='#78182c', outline=GOLD, width=2)
    d.rectangle((5, 5, 26, 26), outline=BRASS)
    d.ellipse((9, 9, 22, 22), fill='#111428', outline=GOLD)
    d.pieslice((10, 10, 21, 21), 180, 360, fill='#d62c3e')
    d.pieslice((10, 10, 21, 21), 0, 180, fill='#f8f2e4')
    d.rectangle((10, 15, 21, 16), fill='#111428')
    d.ellipse((14, 14, 17, 17), fill=GOLD)
    texture(panel, 'block/card_back')

    panel = Image.new('RGB', (32, 16), '#221c1b')
    d = ImageDraw.Draw(panel)
    d.rectangle((0, 0, 31, 15), outline=GOLD)
    for x, color in ((4, '#ae5644'), (10, '#d6be86'), (16, '#468270'), (22, '#863952'), (28, '#bb953f')):
        d.rectangle((x-2, 3, x+1, 12), fill='#332729')
        for y in (4, 7, 10):
            d.line((x-2, y, x+1, y), fill=color)
    texture(panel, 'block/chip_tray')

    panel = Image.new('RGB', (32, 16), '#242c29')
    d = ImageDraw.Draw(panel)
    d.rectangle((0, 0, 31, 15), outline='#504f40')
    for x in (2, 29):
        d.point((x, 2), fill=GOLD)
        d.point((x, 13), fill=BRASS)
    texture(panel, 'block/history')


def cabinet_panels():
    image = Image.new('RGB', (64, 32), '#141026')
    d = ImageDraw.Draw(image)
    d.rectangle((1, 1, 62, 30), outline=BRASS)
    d.rectangle((3, 3, 60, 28), outline=GOLD)
    for x in (8, 55):
        d.ellipse((x - 3, 12, x + 3, 18), fill='#d62c3e', outline=GOLD)
        d.pieslice((x - 3, 12, x + 3, 18), 0, 180, fill=IVORY)
        d.line((x - 3, 15, x + 3, 15), fill=INK)
    for i in (-1, 0, 1):
        diamond(d, 31.5+i*5, 24-abs(i)*2, 2, 1, GOLD)
    centered(d, 'COBBLE', 32, 9, color=IVORY)
    centered(d, 'ROYALE', 32, 17, color=GOLD)
    texture(image, 'block/slots_marquee')

    image = Image.new('RGB', (64, 32), '#432d28')
    d = ImageDraw.Draw(image)
    d.rectangle((1, 2, 62, 29), outline=BRASS)
    d.line((3, 4, 60, 4), fill='#74503b')
    d.rectangle((15, 11, 48, 23), fill='#302522', outline=GOLD)
    d.rectangle((16, 13, 47, 21), fill='#241a19')
    for x in (7, 56):
        diamond(d, x, 16, 3, 6, '#614532', BRASS)
    d.line(((20, 8), (24, 5), (39, 5), (43, 8)), fill='#b19855')
    d.line(((20, 26), (24, 29), (39, 29), (43, 26)), fill='#b19855')
    for x in (3, 60):
        d.point((x, 6), fill=GOLD)
        d.point((x, 26), fill=GOLD)
    texture(image, 'block/slots_console')

    image = Image.new('RGB', (32, 16), '#233a34')
    d = ImageDraw.Draw(image)
    d.rectangle((0, 0, 31, 15), outline=BRASS)
    centered(d, 'BET', 9, 8, color=GOLD)
    for x in (19, 23, 27):
        d.line((x, 8, x+1, 8), fill='#95d9a8')
    texture(image, 'block/slots_bet')

    source = Image.open(ASSETS / 'textures/gui/slot_symbols.png').convert('RGBA')
    for reel in range(3):
        image = Image.new('RGBA', (32, 64))
        for row in range(3):
            index = (reel + row - 1) % 5
            symbol = source.crop((index*24, 0, index*24+24, 24))
            symbol = symbol.resize((16, 19), Image.Resampling.NEAREST)
            image.alpha_composite(symbol, (8, 1 + row*21))
        # The Java inventory models are baked without a Block Entity Renderer.
        ground = Image.new('RGBA', image.size, '#263635')
        ground.alpha_composite(image)
        texture(ground.convert('RGB'), f'block/reel_rest_{reel+1}')


def card_cloths():
    # The top paints are laid out in model space (x,z), matching world card anchors.
    image = linen(64, 64, FELT_JADE)
    d = ImageDraw.Draw(image)
    d.arc((9, 8, 54, 51), 180, 360, fill=GOLD)
    d.arc((11, 10, 52, 52), 192, 348, fill='#ad9a66')
    for x, y in ((13, 18), (24, 12), (39, 12), (50, 18)):
        d.rectangle((x-2, y-3, x+2, y+3), outline='#a0ab7c')
    for x, z in ((25.45, 4.8), (33.13, 4.8), (25.45, 8.0), (33.13, 8.0)):
        px, py = round(x), round(z*4)
        d.rectangle((px, py, px+4, py+6), outline='#c0b77d')
    diamond(d, 31, 43, 7, 3, '#1e4c41', GOLD)
    d.line((7, 55, 55, 55), fill=BRASS)
    texture(image, 'block/blackjack_felt')

    image = linen(64, 64, FELT_TEAL)
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((7, 8, 56, 55), radius=15, outline='#a79963')
    d.arc((10, 11, 53, 52), 18, 162, fill='#6c8970')
    d.arc((10, 11, 53, 52), 198, 342, fill='#6c8970')
    for i in range(5):
        x = round((.253 + i*.104)*64)
        d.rectangle((x, 25, x+4, 31), outline='#b6ad74')
    for x, y in ((15, 19), (24, 13), (39, 13), (49, 19), (15, 44), (24, 50), (39, 50), (49, 44)):
        diamond(d, x, y, 2, 2, '#43665d', '#ad9c67')
    texture(image, 'block/poker_felt')


def paint_bets(surface, area, layout, *, miniature=False):
    x0, y0, x1, y1 = area
    image = Image.new('RGBA', (x1-x0+1, y1-y0+1), '#3e3128')
    d = ImageDraw.Draw(image)
    w, h = x1-x0, y1-y0
    d.rectangle((0, 0, w, h), outline=BRASS)
    for kind in ('inside', 'outside'):
        for label, color, (a, b, c, e) in layout[kind]:
            left, top, right, bottom = (round(a*(w-2))+1, round(b*(h-2))+1,
                                        round(c*(w-2))+1, round(e*(h-2))+1)
            d.rectangle((left, top, right-1, bottom-1), fill=POCKET_COLORS.get(color, '#264e40'), outline='#b99a62')
            if kind == 'outside':
                label = OUTSIDE_LABELS[label]
            if not miniature:
                size = 2 if right-left >= letter_width(label, 2)+4 else 1
                centered(d, label, (left+right-1)/2, (top+bottom)/2, size)
            elif kind == 'inside' and color == 'GREEN':
                centered(d, label, (left+right-1)/2, (top+bottom)/2, 1)
    surface.paste(image.rotate(180), (x0, y0))


def roulette_felts(name, layout):
    american = name.startswith('american')
    palette, accent = (FELT_WINE, '#b39c77') if american else (FELT_JADE, '#b89b5b')
    image = linen(128, 128, palette)
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((10, 10, 117, 116), radius=9, outline=accent)
    paint_bets(image, (14, 11, 114, 32), layout, miniature=True)
    d.line((17, 34, 111, 34), fill='#897b54')
    texture(image, f'block/{name}_felt')

    image = linen(512, 256, palette)
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((8, 7, 503, 248), radius=12, outline=accent, width=2)
    for x in (10, 501):
        for y in (10, 245):
            diamond(d, x, y, 3, 3, palette[0], accent)
    left, right, top, bottom = GRAND_BOARD
    minx, minz, maxx, maxz = GRAND_PAINT
    raw = (
        (16*right - minx)/(maxx-minx), (16*bottom-minz)/(maxz-minz),
        (16*left - minx)/(maxx-minx), (16*top-minz)/(maxz-minz),
    )
    area = tuple(round(v * (511 if i % 2 == 0 else 255)) for i, v in enumerate(raw))
    paint_bets(image, area, layout)
    texture(image, f'block/{name}_grand_felt')


def wheel(name, pockets):
    american = name.startswith('american')
    assert len(pockets) == (38 if american else 37)
    assert len({number for number, _ in pockets}) == len(pockets)
    center = 128
    image = Image.new('RGBA', (256, 256))
    d = ImageDraw.Draw(image)
    metal = '#bbb4a4' if american else GOLD
    d.ellipse((4, 4, 251, 251), fill='#50302b', outline=metal, width=3)
    d.ellipse((9, 9, 246, 246), fill='#5d4238', outline='#77594a', width=2)
    d.ellipse((14, 14, 241, 241), fill='#28222a', outline=BRASS, width=2)
    width = 2 * pi / len(pockets)
    for index, (number, color) in enumerate(pockets):
        angle = index * width
        a, b = angle-width/2, angle+width/2
        points = [(center+r*sin(t), center-r*cos(t)) for r, t in ((110, a), (110, b), (77, b), (77, a))]
        d.polygon(points, fill=POCKET_COLORS[color])
        d.line((points[0], points[3]), fill=metal, width=1)
        for r, color in ((107, '#f3d6a2'), (81, '#b38c65')):
            d.point((round(center+r*sin(angle)), round(center-r*cos(angle))), fill=color)
        centered(d, number, center + 95*sin(angle), center - 95*cos(angle), color=IVORY)
    d.ellipse((53, 53, 202, 202), fill='#372824', outline=BRASS, width=2)
    for i in range(16):
        a = i*pi/8
        contour = [(center+r*sin(t), center-r*cos(t)) for r, t in ((70, a), (52, a+.057), (31, a+.19))]
        d.line(contour, fill='#795539' if i % 2 else '#b99256', width=2)
    d.ellipse((72, 72, 183, 183), outline='#ab7d4b', width=2)
    d.ellipse((93, 93, 162, 162), fill='#49352d', outline=metal, width=2)
    for i in range(8):
        a = i*pi/4
        d.line((128, 128, 128+29*sin(a), 128-29*cos(a)), fill='#a47a49', width=2)
    d.ellipse((108, 108, 147, 147), fill='#745536', outline=metal, width=2)
    d.ellipse((118, 118, 137, 137), fill=BRASS, outline='#eddaad', width=2)
    texture(image, f'entity/{name}_wheel')
    texture(image, f'block/{name}_rotor')

    timber = '#533733' if american else '#63402e'
    frame = Image.new('RGB', (64, 64), timber)
    d = ImageDraw.Draw(frame)
    d.ellipse((0, 0, 63, 63), outline='#99724d', width=1)
    d.ellipse((2, 2, 61, 61), outline=metal, width=2)
    d.ellipse((5, 5, 58, 58), outline='#3b2724', width=1)
    d.ellipse((7, 7, 56, 56), fill='#332727', outline='#b88b50', width=1)
    for x, y in ((4, 13), (58, 13), (4, 50), (58, 50)):
        diamond(d, x, y, 1, 1, GOLD)
    texture(frame, f"block/wheel_rim_{'us' if american else 'eu'}")


def detail_atlas():
    image = Image.new('RGBA', (128, 64))
    backs = Image.open(ASSETS / 'textures/block/card_back.png').convert('RGBA')
    image.alpha_composite(backs.resize((12, 16), Image.Resampling.NEAREST), (0, 16))
    d = ImageDraw.Draw(image)
    for i in range(38):
        x, y = (i % 16)*8, 32 + (i//16)*8
        centered(d, '00' if i == 37 else str(i), x+3.5, y+4, color='#fff3da')
    d.rectangle((120, 56, 127, 63), fill='white')
    texture(image, 'entity/casino_details')


def costume():
    image = Image.new('RGB', (32, 32), '#23312c')
    d = ImageDraw.Draw(image)
    d.polygon(((7, 0), (24, 0), (18, 16), (13, 16)), fill='#dfcba1')
    d.line(((5, 0), (13, 20), (13, 31)), fill=BRASS, width=2)
    d.line(((26, 0), (18, 20), (18, 31)), fill=BRASS, width=2)
    diamond(d, 15.5, 5, 6, 2, WINE)
    for y in (18, 23, 28):
        d.point((15, y), fill=GOLD)
    d.line((22, 20, 26, 20), fill=GOLD)
    texture(image, 'block/tailcoat')

    image = Image.new('RGB', (32, 32), '#ab7950')
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((1, 1, 30, 30), radius=4, fill='#d4b183', outline=GOLD, width=2)
    d.rectangle((5, 9, 26, 18), fill='#354439', outline='#87583a')
    for x in (9, 22):
        diamond(d, x, 13, 2, 2, '#9fd9aa')
        d.point((x, 12), fill=IVORY)
        d.line((x-2, 22, x+1, 22), fill='#ad6b5b')
    d.line(((12, 24), (14, 25), (17, 25), (19, 24)), fill='#70503c')
    texture(image, 'block/automaton_face')


def draw_world_textures():
    simple_materials()
    ornament()
    cabinet_panels()
    card_cloths()
    costume()
    for name, layout in read_roulette_layouts().items():
        roulette_felts(name, layout)
        wheel(name, layout['wheel'])
    detail_atlas()
