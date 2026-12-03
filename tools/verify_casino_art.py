"""Check production bounds, UVs, texture references and grand-table joins."""

from argparse import ArgumentParser
from math import isclose
import json
import struct
import subprocess

try:
    from PIL import Image
except ImportError:
    Image = None

from casino_world_art import (ASSETS, CASINO, DECOR, FACING, FACES, GRAND_PAINT, ROOT, TABLE_TILES,
                              TALL_DECOR, model_set, texture_path, uv_for)


def read(relative):
    return json.loads((ASSETS / relative).read_text(encoding='utf-8'))


def verify_png(path):
    if Image is not None:
        with Image.open(path) as image:
            assert image.format == 'PNG', path
            image.verify()
            return image.size
    data = path.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n' and data[12:16] == b'IHDR', path
    return struct.unpack('>II', data[16:24])


def verify_model(model, name, *, block):
    sizes = {}
    for key, resource in model['textures'].items():
        path = texture_path(resource)
        assert path.is_relative_to(ASSETS), f'Production model {name} references non-asset texture {resource}'
        sizes[key] = verify_png(path)
    faces_total = 0
    for element in model['elements']:
        low, high = element['from'], element['to']
        minimum, maximum = (0, 16) if (block and name not in TALL_DECOR) else (-16, 32)
        assert all(minimum <= a <= b <= maximum for a, b in zip(low, high, strict=True)), (name, element['name'])
        assert element['faces'].keys() <= set(FACES), name
        for direction, face in element['faces'].items():
            assert face['texture'].startswith('#') and face['texture'][1:] in sizes, (name, direction)
            u0, v0, u1, v1 = face['uv']
            assert 0 <= u0 < u1 <= 16 and 0 <= v0 < v1 <= 16, (name, direction, face['uv'])
        faces_total += len(element['faces'])
    return len(model['elements']), faces_total


def rotate(x, z, facing):
    return {'north': (x, z), 'east': (-z, x), 'south': (-x, -z), 'west': (z, -x)}[facing]


def verify_grand(name, blocks):
    states = read(f'blockstates/{name}.json')['variants']
    assert len(states) == 64
    for facing, degrees in FACING.items():
        cells = set()
        for part, (lx, lz) in TABLE_TILES.items():
            file = f'{name}_table' if part == 'wheel_fl' else f'{name}_table_{part}'
            state = states[f'facing={facing},part={part}']
            assert state == ({'model': f'cobbleroyale:block/{file}', 'y': degrees} if degrees
                             else {'model': f'cobbleroyale:block/{file}'})
            x, z = rotate(-lx, lz, facing)
            assert (x, z) not in cells
            cells.add((x, z))
            for e in blocks[file]['elements']:
                top = e['faces'].get('up')
                if top is None or not top['texture'].endswith('_grand_felt'):
                    continue
                a, b = e['from'], e['to']
                world_uv = uv_for((a[0]-16*lx, a[2]+16*lz, b[0]-16*lx, b[2]+16*lz), GRAND_PAINT)
                assert all(isclose(p, q, abs_tol=1e-6) for p, q in zip(top['uv'], world_uv, strict=True)), (file, e)
        for seat in range(6):
            state = states[f'facing={facing},part=stool_{seat}']
            assert state['model'] == f'cobbleroyale:block/{name}_stool' and state.get('y', 0) == degrees


def baseline_counts(ref):
    counts = {}
    for name in CASINO + ('european_roulette_grand_table', 'european_roulette_grand_stool'):
        model = json.loads(subprocess.check_output(['git', 'show', f'{ref}:{ASSETS.relative_to(ROOT)}/models/block/{name}.json'], cwd=ROOT))
        counts[name] = (len(model['elements']), sum(len(e['faces']) for e in model['elements']))
    return counts


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('--baseline', help='Optional Git revision for the static geometry comparison')
    args = parser.parse_args()
    authored, authored_items, _ = model_set()
    counts = {}
    blocks = {}
    for name, planned in authored.items():
        model = read(f'models/block/{name}.json')
        assert model == planned.document(), f'Regenerate block {name}'
        blocks[name] = model
        counts[name] = verify_model(model, name, block=True)
    for name in authored_items:
        item = read(f'models/item/{name}.json')
        assert set(item['display']) == {'gui', 'ground', 'fixed', 'thirdperson_righthand', 'thirdperson_lefthand',
                                        'firstperson_righthand', 'firstperson_lefthand'}
        if 'elements' in item:
            verify_model(item, name, block=False)
        else:
            assert item['parent'] == f'cobbleroyale:block/{name}'
    for variant in ('european_roulette_grand', 'american_roulette_grand'):
        verify_grand(variant, blocks)
    for name in CASINO + DECOR:
        states = read(f'blockstates/{name}.json')['variants']
        assert [states[f'facing={side}'].get('y', 0) for side in FACING] == list(FACING.values())
        assert all(state['model'] == f'cobbleroyale:block/{name}' for state in states.values())
    for key in ('european_roulette_grand', 'american_roulette_grand'):
        cells = [value for name, value in counts.items() if name.startswith(key+'_table')]
        counts[key] = tuple(sum(c) for c in zip(*cells, strict=True))
    before = baseline_counts(args.baseline) if args.baseline else {}
    output = CASINO + ('european_roulette_grand', 'american_roulette_grand', 'european_roulette_grand_stool') + DECOR
    print('Modelo | Cuboides anteriores / actuales | Caras anteriores / actuales')
    for key in output:
        previous = before.get(key)
        if key.endswith('_grand') and before:
            previous = tuple(10*c for c in before['european_roulette_grand_table'])
        old_parts, old_faces = previous or ('—', '—')
        parts, faces = counts[key]
        print(f'{key} | {old_parts} / {parts} | {old_faces} / {faces}')
    total_states = len(CASINO + DECOR) * 4 + 2 * 64
    print(f'{len(blocks)} modelos de bloque, {len(authored_items)} inventarios, {total_states} estados de bloque')
    if (ROOT / 'art/grand_v3/manifests').is_dir():
        from verify_grand_v3 import verify as verify_grand_v3
        verify_grand_v3()


if __name__ == '__main__':
    main()
