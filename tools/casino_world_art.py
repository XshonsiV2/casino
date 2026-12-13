"""Author the North-facing Java block models and their studio/Blockbench counterparts."""

from dataclasses import dataclass, field
from pathlib import Path
import json
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/cobbleroyale'
ART = ROOT / 'art'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
FACE_AXIS = {'down': (1, 0), 'up': (1, 1), 'north': (2, 0), 'south': (2, 1),
             'west': (0, 0), 'east': (0, 1)}
FACING = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
CASINO = ('slots', 'blackjack', 'poker', 'european_roulette', 'american_roulette')
DECOR = (
    'velvet_chair',
    'high_back_chair',
    'dealer_stool',
    'art_deco_lamp',
    'casino_counter',
    'royale_automaton',
)
TALL_DECOR = {'high_back_chair', 'royale_automaton'}
TABLE_TILES = {
    'wheel_fl': (0, 0), 'wheel_fr': (1, 0), 'wheel_bl': (0, 1), 'wheel_br': (1, 1),
    'felt_f1': (2, 0), 'felt_f2': (3, 0), 'felt_f3': (4, 0),
    'felt_b1': (2, 1), 'felt_b2': (3, 1), 'felt_b3': (4, 1),
}
GRAND_FELT_Y = 12.5
GRAND_PAINT = (-64, 0, 16, 32)
GRAND_BOARD = (-1.12, -3.88, 1.84, .16)  # x(left/right), z(top/bottom), in blocks
PIVOTS = {
    'lever': (1.04, 5.76, 9.28),
    'reel_01': (11.6, 9.2, 3.1), 'reel_02': (7.96, 9.2, 3.1), 'reel_03': (4.32, 9.2, 3.1),
    'head': (8, 18, 8), 'torso': (8, 9.15, 8), 'arm_left': (4.35, 16.45, 8), 'arm_right': (11.65, 16.45, 8),
}


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def read_roulette_layouts():
    layouts = {}
    with tempfile.TemporaryDirectory(prefix='casino-layout-') as classes:
        subprocess.run(['javac', '--release', '21', '-sourcepath', str(ROOT / 'src/main/java'),
                        '-d', classes, str(ROOT / 'tools/CasinoArtLayout.java')], check=True)
        source = subprocess.check_output(['java', '-cp', classes, 'CasinoArtLayout'], text=True)
    for line in source.splitlines():
        kind, *values = line.split()
        if not values:
            layout = layouts.setdefault(kind, {'wheel': [], 'inside': [], 'outside': []})
        elif kind == 'wheel':
            layout[kind].append(tuple(values))
        else:
            layout[kind].append((*values[:2], tuple(map(float, values[2:]))))
    return layouts


def bounds(start, end, side):
    x0, y0, z0 = start
    x1, y1, z1 = end
    return {'down': (x0, -z1, x1, -z0), 'up': (x0, z0, x1, z1),
            'north': (-x1, -y1, -x0, -y0), 'south': (x0, -y1, x1, -y0),
            'west': (z0, -y1, z1, -y0), 'east': (-z1, -y1, -z0, -y0)}[side]


def uv_for(rect, frame):
    a, b, c, d = frame
    return [16 * (v - low) / span for v, low, span in zip(rect, (a, b, a, b), (c-a, d-b, c-a, d-b), strict=True)]


def stable(points):
    return [round(point, 6) for point in points]


@dataclass
class Model:
    name: str
    particle: str = 'shell'
    elements: list = field(default_factory=list)

    def box(self, group, name, start, end, material, *, top=None, front=None, top_frame=None,
            sides=FACES, unshaded=False):
        if any(a > b for a, b in zip(start, end, strict=True)):
            raise ValueError(f'{self.name}/{name}: invalid bounds {start} {end}')
        sprites = {'up': top or material, 'north': front or material}
        faces = {}
        for side in sides:
            texture = sprites.get(side, material)
            plane = bounds(start, end, side)
            u0, v0, u1, v1 = plane
            if side == 'up' and top_frame is not None:
                uv = uv_for(plane, top_frame)
            elif texture == 'frieze' and side in ('north', 'south', 'west', 'east'):
                # Keep the pattern continuous when a long apron is cut into tiles.
                u = u0 % 16
                uv = [u, 0, min(16, u + u1 - u0), 16] if u + u1 - u0 <= 16 else [0, 0, 16, 16]
            elif texture in ('shell', 'lacquer', 'steel', 'cushion', 'cushion_wine', 'ebony'):
                uv = [0, 0, min(16, u1 - u0), min(16, v1 - v0)]
            else:
                uv = [0, 0, 16, 16]
            faces[side] = {'uv': stable(uv), 'texture': '#' + texture}
        self.elements.append({'name': f'{group}/{name}', 'from': stable(start), 'to': stable(end),
                              **({'shade': False} if unshaded else {}), 'faces': faces})

    def without_hidden(self):
        """Remove faces completely covered by neighbors within this opaque assembly."""
        for element in self.elements:
            start, end = element['from'], element['to']
            for side, (axis, end_index) in FACE_AXIS.items():
                if side not in element['faces']:
                    continue
                position = (start, end)[end_index][axis]
                axes = [value for value in range(3) if value != axis]
                for other in self.elements:
                    if element is other:
                        continue
                    lo, hi = other['from'], other['to']
                    beyond = hi[axis] > position if end_index else lo[axis] < position
                    if (beyond and lo[axis] <= position <= hi[axis]
                            and all(lo[i] <= start[i] and end[i] <= hi[i] for i in axes)):
                        del element['faces'][side]
                        break
        self.elements = [element for element in self.elements if element['faces']]
        return self

    def document(self, display=None):
        keys = sorted({face['texture'][1:] for element in self.elements for face in element['faces'].values()})
        textures = {key: 'cobbleroyale:block/' + key for key in keys}
        textures['particle'] = 'cobbleroyale:block/' + self.particle
        return {'parent': 'minecraft:block/block', 'textures': textures,
                **({'display': display} if display else {}), 'elements': self.elements}


def sliced_face(element, side, low, high):
    original = element['faces'][side]
    before = bounds(element['from'], element['to'], side)
    after = bounds(low, high, side)
    fractions = uv_for(after, before)
    u0, v0, u1, v1 = original['uv']
    uv = [start + (end - start) * fraction / 16
          for start, end, fraction in zip((u0, v0, u0, v0), (u1, v1, u1, v1), fractions, strict=True)]
    return {**original, 'uv': stable(uv)}


def tile(model, name, lx, lz):
    """Cut a continuous model at part boundaries, without generating faces at the cuts."""
    part = Model(name, model.particle)
    x, z = -16 * lx, 16 * lz
    for element in model.elements:
        start, end = element['from'], element['to']
        low = [max(start[0], x), start[1], max(start[2], z)]
        high = [min(end[0], x+16), end[1], min(end[2], z+16)]
        if any(a >= b for a, b in zip(low, high, strict=True)):
            continue
        faces = {side: sliced_face(element, side, low, high) for side, (axis, edge) in FACE_AXIS.items()
                 if side in element['faces'] and (low, high)[edge][axis] == (start, end)[edge][axis]}
        if faces:
            part.elements.append({**element, 'from': stable((low[0]-x, low[1], low[2]-z)),
                                  'to': stable((high[0]-x, high[1], high[2]-z)), 'faces': faces})
    return part


# Each band defines the silhouette visible from above. Coordinates are in Java model units.
BLACKJACK = ((5, .75, 11, 2.1), (3.15, 2.1, 12.85, 3.7), (1.65, 3.7, 14.35, 6),
             (.85, 6, 15.15, 15.15))
POKER = ((5.1, 1, 10.9, 2.05), (3, 2.05, 13, 3.25), (1.65, 3.25, 14.35, 5.2),
         (.85, 5.2, 15.15, 10.8), (1.65, 10.8, 14.35, 12.75), (3, 12.75, 13, 13.95),
         (5.1, 13.95, 10.9, 15))
ROULETTE = ((2, .6, 14, 1.5), (.65, 1.5, 15.35, 14.35), (1.85, 14.35, 14.15, 15.55))
GRAND = ((-62.35, 0, 14.35, 1.65), (-64, 1.65, 16, 30.35), (-62.35, 30.35, 14.35, 32))


def layer(model, group, bands, bottom, height, material, **surfaces):
    for i, (x0, z0, x1, z1) in enumerate(bands, 1):
        model.box(group, f'course_{i:02}', (x0, bottom, z0), (x1, height, z1), material, **surfaces)


def rim(model, profile, y0, y1, mat, width=.8):
    """Carve the inner opening from the stepped profile so the cloth sits below the rail."""
    for i, (x0, z0, x1, z1) in enumerate(profile):
        start = z0 + width if i == 0 else z0
        end = z1 - width if i == len(profile)-1 else z1
        strips = [('west', x0, start, x0+width, end), ('east', x1-width, start, x1, end)]
        if i == 0:
            strips.append(('front', x0, z0, x1, start))
        if i == len(profile)-1:
            strips.append(('back', x0, end, x1, z1))
        for side, left, near, right, far in strips:
            model.box('rail', f'{side}_{i+1}', (left, y0, near), (right, y1, far), mat)


def cabinet(ornamental=False):
    model = Model('slots_ornamental' if ornamental else 'slots', 'lacquer')
    b = model.box
    b('base', 'toe_kick', (1.55, 0, 2.25), (14.45, .58, 14.35), 'ebony')
    b('base', 'brass_shoe', (1.29, .58, 1.86), (14.71, 1.05, 14.56), 'brass')
    b('base', 'plinth_molding', (1.73, 1.05, 2.27), (14.27, 1.65, 14.15), 'lacquer')
    b('cabinet', 'paneled_case', (2, 1.65, 4.2), (14, 12.15, 13.92), 'lacquer', front='glass')
    b('cabinet', 'rear_vent', (3.2, 4.75, 13.92), (12.8, 9.25, 14.03), 'vent')
    b('cabinet', 'lower_front', (2.02, 1.65, 2.87), (13.98, 5.12, 4.2), 'shell', front='slots_console')
    for direction, start, end in (('right', 1.82, 2), ('left', 14, 14.18)):
        b('cabinet', f'{direction}_inlay', (start, 2.08, 5.2), (end, 10.94, 12.98), 'marquetry')
    b('tray', 'drawer_bottom', (3.95, 2.03, 1.52), (12.05, 2.27, 2.85), 'brass')
    b('tray', 'drawer_lip', (3.88, 2.27, 1.49), (12.12, 2.5, 1.77), 'steel')
    for x in (3.88, 11.83):
        b('tray', f'drawer_cheek_{x}', (x, 2.27, 1.78), (x+.29, 2.56, 2.85), 'brass')
    b('buttons', 'brass_desk_edge', (1.88, 5.02, 1.69), (14.12, 5.32, 4.22), 'brass')
    b('buttons', 'control_deck', (2.06, 5.32, 1.79), (13.94, 5.8, 4.25), 'lacquer')
    b('buttons', 'bet_readout', (7.34, 5.8, 2.05), (12.06, 5.98, 3.84), 'slots_bet')
    b('buttons', 'spin_bezel', (3.4, 5.8, 2), (5.78, 6.01, 3.86), 'brass')
    b('buttons', 'spin_button', (3.59, 6.01, 2.19), (5.59, 6.15, 3.67), 'lamp')
    b('frame', 'lower_reel_sill', (2.17, 6.53, 2.02), (13.83, 7.02, 4.2), 'brass')
    b('frame', 'upper_reel_sill', (2.17, 11.4, 2.02), (13.83, 11.68, 4.2), 'brass')
    for i, (x0, x1) in enumerate(((2.17, 2.75), (5.89, 6.39), (9.53, 10.03), (13.17, 13.83)), 1):
        b('frame', f'mullion_{i}', (x0, 7.02, 2.02), (x1, 11.4, 4.2), 'brass')
    for i in range(3):
        x = 2.75 + (2-i) * 3.64
        b('frame', f'glazed_recess_{i+1:02}', (x, 7.02, 3.1), (x+3.14, 11.4, 4.2), 'glass')
    b('marquee', 'enamel_header', (1.81, 11.68, 2.17), (14.19, 14.2, 14.1), 'ebony', front='slots_marquee')
    b('marquee', 'crown_molding', (1.46, 14.2, 2.03), (14.54, 14.57, 14.27), 'brass')
    b('marquee', 'crown_setback', (2.32, 14.57, 2.62), (13.68, 15.13, 13.73), 'lacquer')
    b('marquee', 'crest', (5.74, 15.13, 3.56), (10.26, 15.86, 12.55), 'brass')
    for x in (2.02, 13.14):
        b('crown', 'pilaster shoe', (x, 11.91, 1.72), (x+.84, 12.25, 2.17), 'steel')
        b('crown', 'light pipe', (x+.17, 12.25, 1.82), (x+.67, 13.70, 2.17), 'light')
        b('crown', 'pilaster cap', (x, 13.70, 1.72), (x+.84, 14.11, 2.17), 'brass')
    b('lever_mount', 'fulcrum', (1.04, 5.05, 8.62), (2.06, 6.47, 9.94), 'brass')
    if ornamental:
        for x in (2.23, 12.7):
            b('marquee', f'crest_column_{x}', (x, 14.55, 2.43), (x+1.04, 15.76, 12.85), 'marquetry')
            b('cabinet', f'fluted_column_{x}', (x, 1.67, 2.08), (x+1.05, 5, 2.85), 'brass')
    return model.without_hidden()


def legs(model, locations, wood):
    for i, (x, z) in enumerate(locations, 1):
        group = f'legs/leg_{i}'
        model.box(group, 'shoe', (x-1.31, 0, z-1.28), (x+1.31, .52, z+1.28), 'brass')
        model.box(group, 'taper', (x-.83, .52, z-.83), (x+.83, 5.9, z+.83), wood)
        model.box(group, 'shoulder', (x-1.13, 5.9, z-1.1), (x+1.13, 9.8, z+1.1), wood)
        model.box(group, 'collar', (x-1.27, 8.65, z-1.24), (x+1.27, 9.16, z+1.24), 'brass')
        model.box(group, 'ferrule', (x-.96, 1.18, z-.96), (x+.96, 1.52, z+.96), 'steel')


def cards_table(poker):
    name = 'poker' if poker else 'blackjack'
    profile = POKER if poker else BLACKJACK
    wood = 'shell' if poker else 'lacquer'
    model = Model(name, wood)
    locations = ((4, 4.7), (12, 4.7), (4, 11.1), (12, 11.1))
    legs(model, locations, wood)
    layer(model, 'apron', profile, 9.6, 10, 'brass')
    layer(model, 'apron', profile, 10, 11.51, wood)
    layer(model, 'apron', profile, 11.51, 11.72, 'brass')
    layer(model, 'cloth', profile, 11.72, 12, wood, top=name + '_felt', top_frame=(0, 0, 16, 16))
    rim(model, profile, 12, 12.48, 'cushion' if poker else 'leather', width=.92)
    front = profile[0][1]
    model.box('apron', 'cast lip', (5.55, 10.30, front-.35), (10.45, 11.18, front), 'brass')
    model.box('apron', 'enameled cartouche', (6.02, 10.50, front-.54), (9.98, 10.98, front-.35),
              'cushion' if poker else 'lacquer')
    if poker:
        model.box('props', 'brass_center_tray', (6.12, 12, 10.22), (9.88, 12.29, 11.45), 'brass', top='chip_tray')
    else:
        model.box('props', 'dealer_chip_rack', (4.35, 12, 12.28), (9.37, 12.45, 13.63), 'ebony', top='chip_tray')
    model.box('props', 'deck', (11.1, 12, 12.1), (12.2, 12.38, 13.63), 'ivory', top='card_back')
    return model.without_hidden()


def circle(cx, cz, radius, *, small=False):
    edges = (-1, -.6, .6, 1) if small else (-1, -.87, -.68, -.42, .42, .68, .87, 1)
    widths = (.6, 1, .6) if small else (.39, .64, .83, 1, .83, .64, .39)
    return tuple((cx - w * radius, cz + a * radius, cx + w * radius, cz + b * radius)
                 for a, b, w in zip(edges[:-1], edges[1:], widths, strict=True))


def bowl(model, cx, cz, radius, y, american):
    metal = 'steel' if american else 'brass'
    layer(model, 'wheel_cradle', circle(cx, cz, radius), y, y+.45, 'lacquer')
    layer(model, 'wheel_cradle', circle(cx, cz, radius*.985), y+.45, y+.64, metal)
    layer(model, 'wheel_cradle', circle(cx, cz, radius*.96), y+.64, y+1.04, 'shell',
          top='wheel_rim_us' if american else 'wheel_rim_eu',
          top_frame=(cx-radius, cz-radius, cx+radius, cz+radius))


def compact_roulette(name):
    american = name.startswith('american')
    wood, upholstery = ('lacquer', 'cushion_wine') if american else ('shell', 'cushion')
    metal = 'steel' if american else 'brass'
    model = Model(name, wood)
    model.box('pedestal', 'foot', (3, 0, 3.1), (13, .65, 12.9), 'brass')
    model.box('pedestal', 'foot_step', (3.8, .65, 4), (12.2, 1.4, 12), wood)
    model.box('pedestal', 'column', (5.2, 1.4, 5.3), (10.8, 8.1, 10.7), wood, front='marquetry')
    model.box('pedestal', 'capital', (4.48, 8.1, 4.45), (11.52, 9.55, 11.55), wood)
    model.box('pedestal', 'capital_band', (4.12, 8.6, 4.12), (11.88, 9, 11.88), metal)
    for x in (5.62, 9.9):
        model.box('pedestal', 'cast vertical fluting', (x, 2.03, 4.88), (x+.48, 7.58, 5.3), metal)
    model.box('pedestal', 'inlaid shoe', (5.07, 1.68, 5.17), (10.93, 2.03, 10.83), metal)
    layer(model, 'apron', ROULETTE, 9.5, 10.04, 'brass')
    layer(model, 'apron', ROULETTE, 10.04, 11.56, wood)
    layer(model, 'apron', ROULETTE, 11.56, 12, wood, top=name+'_felt', top_frame=(0, 0, 16, 16))
    rim(model, ROULETTE, 12, 12.38, upholstery, .72)
    bowl(model, 8, 9.34, 5.48, 12, american)
    return model.without_hidden()


def grand_roulette(name):
    american = name.startswith('american')
    wood, upholstery = ('lacquer', 'cushion_wine') if american else ('shell', 'cushion')
    metal = 'steel' if american else 'brass'
    model = Model(name + '_grand', wood)
    b = model.box
    for i, x in enumerate((0, -32.0, -55.4), 1):
        g = f'supports/pedestal_{i}'
        b(g, 'plinth', (x-6.3, 0, 8), (x+6.3, .68, 24), 'brass')
        b(g, 'walnut_foot', (x-5.7, .68, 8.6), (x+5.7, 1.65, 23.4), wood)
        b(g, 'pier', (x-4.55, 1.65, 9.8), (x+4.55, 8.55, 22.2), wood, front='marquetry')
        b(g, 'capital', (x-5.55, 8.55, 9), (x+5.55, 9.65, 23), metal)
        for rib in (-3.43, 3.43):
            b(g, 'cast vertical fluting', (x+rib-.29, 2.3, 9.23), (x+rib+.29, 8, 9.8), metal)
        b(g, 'inlaid shoe', (x-4.75, 1.85, 9.59), (x+4.75, 2.3, 22.41), metal)
    b('supports', 'recessed_stretcher', (-56, 2.6, 14.6), (4, 4.2, 17.4), wood)
    layer(model, 'apron', GRAND, 9.5, 10.04, 'brass')
    for i, (x0, z0, x1, z1) in enumerate(GRAND, 1):
        b('apron', f'bookmatched_course_{i}', (x0, 10.04, z0), (x1, 11.21, z1), wood,
          front='frieze')
    layer(model, 'apron', GRAND, 11.21, 11.46, metal)
    layer(model, 'cloth', GRAND, 11.46, GRAND_FELT_Y, wood,
          top=name+'_grand_felt', top_frame=GRAND_PAINT)
    rim(model, GRAND, GRAND_FELT_Y, 12.82, upholstery, .86)
    bowl(model, 0, 16, 15.04, GRAND_FELT_Y, american)
    # A low rear rail houses the history display and stays below a block above the floor.
    b('history', 'housing', (-25.3, 12.5, 29.55), (-1.6, 15.92, 31.8), 'ebony', front='history')
    b('history', 'crest_rail', (-25.5, 15.66, 29.42), (-1.4, 16, 31.91), metal)
    return model.without_hidden()


def stool(name, american=False):
    model = Model(name, 'cushion_wine' if american else 'cushion')
    metal = 'steel' if american else 'brass'
    layer(model, 'base', circle(8, 8, 4.25, small=True), 0, .58, 'brass')
    model.box('column', 'foot', (5.65, .58, 5.65), (10.35, 1.28, 10.35), 'shell')
    model.box('column', 'pedestal', (6.8, 1.28, 6.8), (9.2, 6.5, 9.2), 'lacquer')
    layer(model, 'footrest', circle(8, 8, 3.43, small=True), 2.46, 2.83, metal)
    model.box('column', 'pedestal collar', (6.52, 4.66, 6.52), (9.48, 5.14, 9.48), metal)
    layer(model, 'cushion', circle(8, 8, 4.64, small=True), 6.25, 6.85, 'shell')
    layer(model, 'cushion', circle(8, 8, 4.78, small=True), 6.85, 7.07, 'brass')
    layer(model, 'cushion', circle(8, 8, 4.81, small=True), 7.07, 8.22, model.particle,
          top='stool_wine' if american else 'stool_green', top_frame=(3.19, 3.19, 12.81, 12.81))
    layer(model, 'cushion', circle(8, 8, 4.45, small=True), 8.22, 8.5, model.particle,
          top='stool_wine' if american else 'stool_green', top_frame=(3.19, 3.19, 12.81, 12.81))
    return model.without_hidden()


def chair(name, fabric, tall=False, dealer=False):
    model = Model(name, fabric)
    b = model.box
    legs(model, ((4.8, 5), (11.2, 5), (4.8, 11.6), (11.2, 11.6)), 'shell')
    # The frame and front legs have the same seat-height datum as the registered stools.
    for element in model.elements:
        for point in ('from', 'to'):
            element[point][1] = round(element[point][1] * .75, 6)
    b('seat', 'frame', (3.15, 6.95, 3.6), (12.85, 7.55, 13.12), 'lacquer')
    b('seat', 'upholstery', (3.4, 7.55, 3.8), (12.6, 8.5, 12.9), fabric)
    height = 20 if tall else 15.7
    for i, x in enumerate((3.55, 11.25), 1):
        b('back', f'upright_{i}', (x, 7.4, 11.89), (x+1.2, height-.45, 13.2), 'lacquer')
        if dealer:
            b('arms', f'armrest_{i}', (x, 10.3, 4.25), (x+1.16, 10.9, 11.89), 'brass')
            b('arms', f'post_{i}', (x, 8.5, 5.1), (x+1.16, 10.3, 6.1), 'lacquer')
    b('back', 'upholstered_panel', (4.75, 10.92, 11.78), (11.25, height-.45, 13.04), fabric)
    b('back', 'crest', (3.45, height-.45, 11.75), (12.55, height, 13.32), 'brass')
    for i, x in enumerate((5.43, 7.77, 10.11), 1):
        b('back', f'tuft_{i}', (x, height-2.4, 11.47), (x+.46, height-1.89, 11.78), 'brass')
    b('seat', 'front piping', (3.68, 7.72, 3.54), (12.32, 8.03, 3.8), 'brass')
    return model.without_hidden()


def automaton():
    model = Model('automata_royale', 'brass')
    b = model.box
    b('pedestal', 'foot', (3.5, 0, 3.5), (12.5, .74, 12.5), 'brass')
    for i, x in enumerate((5.25, 8.48), 1):
        b('legs', f'trouser_{i}', (x, .74, 6.55), (x+2.23, 9.15, 9.5), 'ebony')
        b('legs', f'spats_{i}', (x-.19, .78, 5.99), (x+2.42, 2.28, 9.64), 'lacquer')
    b('torso', 'dinner_jacket', (4.85, 9.15, 6.03), (11.15, 16.73, 10.25), 'ebony', front='tailcoat')
    b('head', 'swivel', (7, 16.73, 7), (9, 18, 9), 'steel')
    b('head', 'porcelain_mask', (5.25, 18, 5.35), (10.75, 23.48, 10.88), 'brass', front='automaton_face')
    b('head', 'cap_brim', (4.65, 23.48, 4.81), (11.35, 23.83, 11.19), 'ebony')
    b('head', 'cap_crown', (5.56, 23.83, 5.61), (10.44, 25.19, 10.39), 'lacquer')
    b('head', 'cap band', (5.49, 24.01, 5.44), (10.51, 24.37, 10.49), 'brass')
    b('head', 'cap crest', (7.48, 24.20, 5.24), (8.52, 24.93, 5.44), 'ivory')
    b('torso', 'left lapel clasp', (5.84, 13.65, 5.74), (6.52, 14.39, 6.03), 'brass')
    for group, x in (('arm_left', 2.9), ('arm_right', 11.15)):
        b(group, 'sleeve', (x, 10.25, 6.49), (x+1.95, 16.55, 9.67), 'ebony')
        b(group, 'brass_cuff', (x, 9.83, 6.49), (x+1.95, 10.25, 9.67), 'brass')
        b(group, 'glove', (x+.13, 8.58, 6.69), (x+1.82, 9.83, 9.42), 'ivory')
    return model.without_hidden()


def lamp_and_counter():
    lamp = Model('lampara_art_deco', 'brass')
    b = lamp.box
    b('base', 'plinth', (4.6, 0, 4.6), (11.4, .75, 11.4), 'lacquer')
    b('base', 'shoe', (5.4, .75, 5.4), (10.6, 1.45, 10.6), 'brass')
    b('stem', 'shaft', (7.06, 1.45, 7.06), (8.94, 9.3, 8.94), 'steel')
    b('shade', 'rim', (3.2, 9.3, 3.2), (12.8, 9.75, 12.8), 'brass')
    b('shade', 'glazed_panels', (3.5, 9.75, 3.5), (12.5, 13.55, 12.5), 'light')
    b('shade', 'tier_1', (3.19, 13.55, 3.19), (12.81, 14, 12.81), 'brass')
    b('shade', 'tier_2', (4.05, 14, 4.05), (11.95, 14.5, 11.95), 'shell')
    b('shade', 'tier_3', (6.25, 14.5, 6.25), (9.75, 15.2, 9.75), 'brass')
    for x in (4.04, 11.41):
        for z in (3.2, 12.5):
            b('shade', 'beaded glazing mullion', (x, 9.75, z), (x+.55, 13.55, z+.3), 'brass')
    b('stem', 'column collar', (6.76, 7.22, 6.76), (9.24, 7.82, 9.24), 'brass')
    counter = Model('mostrador', 'shell')
    b = counter.box
    b('base', 'toe_kick', (1, 0, 2), (15, .75, 14), 'ebony')
    b('case', 'walnut_panels', (.7, .75, 1.7), (15.3, 11.5, 14.3), 'shell', front='marquetry')
    b('case', 'top_fascia', (.52, 11.5, 1.28), (15.48, 11.87, 14.72), 'brass')
    for x in (1.65, 13.05):
        b('case', 'keyed pilaster', (x, 1.16, 1.22), (x+1.3, 11.06, 1.7), 'lacquer')
        b('case', 'pilaster flute', (x+.43, 1.64, .98), (x+.87, 10.58, 1.22), 'brass')
    b('top', 'polished_slab', (.4, 11.87, 1.16), (15.6, 12.65, 14.84), 'lacquer')
    return lamp.without_hidden(), counter.without_hidden()


def copy_assembly(model, name):
    return Model(name, model.particle, model.elements.copy())


def slot_at_rest(model):
    rest = copy_assembly(model, model.name)
    # The neutral transform and component dimensions match CasinoTableRenderer.
    rest.box('lever', 'brass_shaft', (.704, 5.76, 8.944), (1.376, 9.6, 9.616), 'brass')
    rest.box('lever', 'lacquer_knob', (.32, 9.216, 8.512), (1.76, 10.384, 10.048), 'lamp')
    rest.box('lighting', 'marquee_lens', (6.2, 13.965, 2.155), (9.8, 14.09, 2.155), 'light',
             sides=('north',), unshaded=True)
    for i in range(3):
        x = 2.75 + (2-i) * 3.64
        rest.box(f'reel_{i+1:02}', 'symbol_strip', (x+.20, 7.06, 3.054), (x+2.94, 11.36, 3.054),
                 f'reel_rest_{i+1}', sides=('north',), unshaded=True)
    return rest


def roulette_at_rest(model, name, grand=False):
    rest = copy_assembly(model, model.name)
    if grand:
        cx, cz, y, r = 0, 16, 13.58, 14.4
        shaft, cap = .91, 1.05
    else:
        cx, cz, y, r = 8, 9.34, 13.08, 5.26
        shaft, cap = .32, .42
    rest.box('rotor', 'pocket_art', (cx-r, y, cz-r), (cx+r, y, cz+r), name+'_rotor', sides=('up',))
    rest.box('rotor', 'axle', (cx-shaft, y, cz-shaft), (cx+shaft, y+shaft, cz+shaft), 'brass')
    rest.box('rotor', 'knop', (cx-cap, y+shaft, cz-cap), (cx+cap, y+shaft+cap*.45, cz+cap), 'brass')
    return rest


def display(name):
    grand = name.endswith('_grand')
    if name == 'royale_automaton':
        gui, ground, frame, third, first = (.50, .24, .50, .26, .38)
        gui_y = -2.5
    elif name == 'high_back_chair':
        gui, ground, frame, third, first = (.64, .30, .66, .32, .48)
        gui_y = -1.5
    else:
        gui, ground, frame, third, first = (.58, .26, .56, .28, .41) if grand else (.75, .34, .76, .35, .53)
        gui_y = -1
    return {
        'gui': {'rotation': [24, 146, 0], 'translation': [0, gui_y, 0], 'scale': [gui]*3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [ground]*3},
        'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [frame]*3},
        'thirdperson_righthand': {'rotation': [72, -142, 0], 'translation': [0, 2.1, 0], 'scale': [third]*3},
        'thirdperson_lefthand': {'rotation': [72, 142, 0], 'translation': [0, 2.1, 0], 'scale': [third]*3},
        'firstperson_righthand': {'rotation': [0, 132, 0], 'translation': [0, 0, 0], 'scale': [first]*3},
        'firstperson_lefthand': {'rotation': [0, -132, 0], 'translation': [0, 0, 0], 'scale': [first]*3},
    }


def miniature(model):
    mini = Model(model.name + '_item', model.particle)
    for element in model.elements:
        mini.elements.append({**element, 'from': mini_coords(element['from']), 'to': mini_coords(element['to'])})
    return mini


def mini_coords(point):
    x, y, z = point
    return stable((8 + (x+24)*.305, 4.9 + y*.42, 8 + (z-16)*.36))


def model_set():
    """Return production blocks, inventory models and full-sized artwork for inspection."""
    slots = cabinet()
    blocks = {m.name: m for m in (slots, cards_table(False), cards_table(True))}
    rest = {**blocks, 'slots': slot_at_rest(slots)}
    inventory = rest.copy()
    for name in CASINO[3:]:
        blocks[name] = compact_roulette(name)
        rest[name] = inventory[name] = roulette_at_rest(blocks[name], name)
        grand = grand_roulette(name)
        rest[grand.name] = roulette_at_rest(grand, name, True)
        inventory[grand.name] = miniature(rest[grand.name])
        for part, (lx, lz) in TABLE_TILES.items():
            # The original table resource remains the WHEEL_FL model for external resource packs.
            key = f'{grand.name}_table' if part == 'wheel_fl' else f'{grand.name}_table_{part}'
            blocks[key] = tile(grand, key, lx, lz)
        seat = stool(grand.name+'_stool', name.startswith('american'))
        blocks[seat.name] = rest[seat.name] = seat
    rest['slots_ornamental'] = slot_at_rest(cabinet(ornamental=True))
    lamp, counter = lamp_and_counter()
    decor_sources = (
        ('velvet_chair', chair('silla_terciopelo', 'cushion')),
        ('high_back_chair', chair('silla_respaldo_alto', 'cushion_wine', tall=True)),
        ('dealer_stool', chair('asiento_crupier', 'leather', dealer=True)),
        ('art_deco_lamp', lamp),
        ('casino_counter', counter),
        ('royale_automaton', automaton()),
    )
    for block_id, source in decor_sources:
        rest[source.name] = source
        prod = copy_assembly(source, block_id)
        blocks[block_id] = prod
        inventory[block_id] = prod
    return blocks, inventory, rest


def texture_path(resource):
    namespace, path = resource.split(':', 1)
    if namespace != 'cobbleroyale':
        raise ValueError(f'External texture {resource}')
    file = ASSETS / 'textures' / (path+'.png')
    return file if file.is_file() else ART / 'textures-source' / (path+'.png')


def write_production_models():
    blocks, items, _ = model_set()
    for name, model in blocks.items():
        write_json(ASSETS / 'models/block' / (name+'.json'), model.document())
    for name, model in items.items():
        # Reuse the baked block whenever there are no inventory-only animated pieces.
        if name in ('blackjack', 'poker') or name in DECOR:
            content = {'parent': f'cobbleroyale:block/{name}', 'display': display(name)}
        else:
            content = model.document(display(name))
        write_json(ASSETS / 'models/item' / (name+'.json'), content)
        variants = {}
        for facing, angle in FACING.items():
            rotate = {'y': angle} if angle else {}
            if name.endswith('_grand'):
                for part in TABLE_TILES:
                    key = f'{name}_table' if part == 'wheel_fl' else f'{name}_table_{part}'
                    variants[f'facing={facing},part={part}'] = {'model': f'cobbleroyale:block/{key}', **rotate}
                for seat in range(6):
                    variants[f'facing={facing},part=stool_{seat}'] = {'model': f'cobbleroyale:block/{name}_stool', **rotate}
            else:
                variants[f'facing={facing}'] = {'model': f'cobbleroyale:block/{name}', **rotate}
        write_json(ASSETS / 'blockstates' / (name+'.json'), {'variants': variants})
