"""Export the casino's named assemblies and Java tiles to self-contained Blockbench files."""

from argparse import ArgumentParser
from base64 import b64encode
from pathlib import Path
import struct
from uuid import NAMESPACE_URL, uuid5

from casino_world_art import ART, FACES, PIVOTS, display, model_set, texture_path, write_json


def project_uuid(model_name, entry):
    return str(uuid5(NAMESPACE_URL, f'cobbleroyale:block/{model_name}/{entry}'))


def project_textures(name, resources):
    textures, indices = [], {}
    for key, resource in resources.items():
        if key == 'particle' and resource in (v for k, v in resources.items() if k != 'particle'):
            continue
        path = texture_path(resource)
        bitmap = path.read_bytes()
        width, height = struct.unpack_from('>II', bitmap, 16)
        indices[key] = len(textures)
        textures.append({
            'uuid': project_uuid(name, 'texture/' + key), 'name': path.name, 'id': key,
            'folder': 'block', 'namespace': 'cobbleroyale', 'width': width, 'height': height,
            'uv_width': 16, 'uv_height': 16, 'particle': resources['particle'] == resource,
            'internal': True, 'visible': True, 'saved': True,
            'source': 'data:image/png;base64,' + b64encode(bitmap).decode('ascii'),
        })
    return textures, indices


def project_cube(name, index, source, indices):
    faces = {side: {'uv': [0, 0, 0, 0], 'texture': None} for side in FACES}
    for side, face in source['faces'].items():
        faces[side] = {**face, 'texture': indices[face['texture'][1:]]}
    return {
        'uuid': project_uuid(name, f'element/{index}'), 'type': 'cube', 'name': source['name'].split('/')[-1],
        'from': source['from'], 'to': source['to'], 'origin': [0, 0, 0], 'autouv': 0, 'faces': faces,
        **({'shade': source['shade']} if 'shade' in source else {}),
    }


def blockbench_project(model, *, editable_format='java_block', present=False, project_name=None):
    name = project_name or model.name
    source = model.document()
    textures, indices = project_textures(name, source['textures'])
    cubes, groups, outliner = [], [], []
    nodes = {}
    for i, element in enumerate(source['elements']):
        cube = project_cube(name, i, element, indices)
        cubes.append(cube)
        parent = outliner
        path = []
        for group in element['name'].split('/')[:-1]:
            path.append(group)
            key = '/'.join(path)
            if key not in nodes:
                uid = project_uuid(name, f'group/{key}')
                children = []
                origin = PIVOTS.get(group, (8, 0, 8))
                if group == 'rotor':
                    origin = (0, 13.58, 16) if name.endswith('_grand') else (8, 13.08, 9.34)
                groups.append({'name': group, 'uuid': uid, 'origin': origin, 'rotation': [0, 0, 0]})
                parent.append({'uuid': uid, 'isOpen': False, 'children': children})
                nodes[key] = children
            parent = nodes[key]
        parent.append(cube['uuid'])
    return {
        'meta': {'format_version': '5.0', 'model_format': editable_format, 'box_uv': False},
        'name': name, 'java_block_version': '1.21.1', 'parent': source['parent'],
        'resolution': {'width': 16, 'height': 16}, 'elements': cubes, 'groups': groups,
        'outliner': outliner, 'textures': textures,
        **({'display': display(model.name if not model.name.endswith('_item') else model.name.removesuffix('_item'))} if present else {}),
    }


def category(name):
    if name.startswith('slots'):
        return 'slots'
    if name in ('blackjack', 'poker'):
        return name
    if name.endswith('_stool'):
        return 'furniture'
    if '_roulette' in name:
        return 'roulette'
    return 'characters' if name == 'automata_royale' else 'furniture'


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('output_directory', nargs='?', type=Path, default=ART / 'blockbench')
    directory = parser.parse_args().output_directory
    blocks, items, workshop = model_set()
    for name, model in workshop.items():
        rigged = name.startswith('slots') or '_roulette' in name and not name.endswith('_stool')
        model_format = 'free' if rigged or name == 'automata_royale' else 'java_block'
        target = directory / category(name) / (name + '.bbmodel')
        write_json(target, blockbench_project(model, editable_format=model_format, present=name in items))
        print(target)
    for name, model in items.items():
        if name in ('blackjack', 'poker'):
            continue
        name += '_item'
        target = directory / 'inventory' / (name + '.bbmodel')
        write_json(target, blockbench_project(model, present=True, project_name=name))
        print(target)
    for name, model in blocks.items():
        # The editable assembly includes the resting renderer for slots/roulette. These files are the Java exports.
        if workshop.get(name) is model:
            continue
        target = directory / category(name) / 'java' / (name + '.bbmodel')
        write_json(target, blockbench_project(model))
        print(target)


if __name__ == '__main__':
    main()
