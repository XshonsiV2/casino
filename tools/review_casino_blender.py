"""Create a textured, editable studio scene of the shipped Java block geometry."""

import argparse
from collections import defaultdict
import itertools
from pathlib import Path
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, str(Path(__file__).resolve().parent))
from casino_world_art import CASINO, PIVOTS, model_set, texture_path

FACE_CORNERS = {
    'down': ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)),
    'up': ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)),
    'north': ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)),
    'south': ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
    'west': ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)),
    'east': ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
}
CAMERA_DIRECTIONS = {
    'front': (0, 1, .29), 'profile': (1, 0, .22), 'back': (0, -1, .24),
    'perspective': (.33, 1, .72), 'top': (0, .001, 1),
}


def collection(name, parent):
    group = bpy.data.collections.new(name)
    parent.children.link(group)
    return group


def material(resource):
    cached = bpy.data.materials.get(resource)
    if cached:
        return cached
    image = bpy.data.images.load(str(texture_path(resource)), check_existing=True)
    image.pack()
    surface = bpy.data.materials.new(resource)
    surface.use_nodes = True
    texture = surface.node_tree.nodes.new('ShaderNodeTexImage')
    texture.image = image
    texture.interpolation = 'Closest'
    shader = surface.node_tree.nodes.get('Principled BSDF')
    shader.inputs['Roughness'].default_value = .84
    if resource.endswith(('/brass', '/steel')):
        shader.inputs['Metallic'].default_value = .32
        shader.inputs['Roughness'].default_value = .53
    if resource.endswith('/lacquer'):
        shader.inputs['Coat Weight'].default_value = .18
    surface.node_tree.links.new(texture.outputs['Color'], shader.inputs['Base Color'])
    if resource.endswith('_rotor'):
        surface.node_tree.links.new(texture.outputs['Alpha'], shader.inputs['Alpha'])
    if resource.endswith('/light'):
        surface.node_tree.links.new(texture.outputs['Color'], shader.inputs['Emission Color'])
        shader.inputs['Emission Strength'].default_value = .32
    return surface


def point(coords):
    x, y, z = coords
    return Vector((x / 16 - .5, .5 - z / 16, y / 16))


def mesh_object(name, elements, textures, parent, location, hinge):
    vertices, faces, face_materials, face_uvs = [], [], [], []
    origin = point(hinge)
    for part in elements:
        bounds = list(zip(part['from'], part['to'], strict=True))
        vertex_indices = {}
        for side, face in part['faces'].items():
            indices = []
            for corner in FACE_CORNERS[side]:
                coords = tuple(bounds[axis][end] for axis, end in enumerate(corner))
                if coords not in vertex_indices:
                    vertex_indices[coords] = len(vertices)
                    vertices.append(point(coords) - origin)
                indices.append(vertex_indices[coords])
            faces.append(indices)
            resource = textures[face['texture'].removeprefix('#')]
            face_materials.append(material(resource))
            u0, v0, u1, v1 = face['uv']
            if not (0 <= u0 < u1 <= 16 and 0 <= v0 < v1 <= 16):
                raise ValueError(f"{name}/{part['name']}: invalid {side} UV {face['uv']}")
            face_uvs.append(((u0, v0), (u0, v1), (u1, v1), (u1, v0)))
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(vertices, [], faces)
    if mesh.validate():
        raise ValueError(f'{name}: Blender had to correct imported geometry')
    mesh.update()
    if any(face.area <= 0 for face in mesh.polygons):
        raise ValueError(f'{name}: zero-area face')
    uv_layer = mesh.uv_layers.new(name='Minecraft atlas coordinates')
    indices = {}
    for polygon, surface, uv in zip(mesh.polygons, face_materials, face_uvs, strict=True):
        if surface.name not in indices:
            indices[surface.name] = len(mesh.materials)
            mesh.materials.append(surface)
        polygon.material_index = indices[surface.name]
        for loop, (u, v) in zip(polygon.loop_indices, uv, strict=True):
            uv_layer.uv[loop].vector = (u / 16, 1 - v / 16)
    obj = bpy.data.objects.new(name, mesh)
    parent.objects.link(obj)
    obj.location = Vector(location) + origin
    obj['minecraft_cuboids'] = len(elements)
    return obj


def add_model(model, parent, location=(0, 0, 0)):
    source = model.document()
    sections = defaultdict(list)
    for element in source['elements']:
        section = element['name'].rsplit('/', 1)[0]
        sections[section].append(element)
    group = collection(model.name, parent)
    for name, elements in sections.items():
        pivot = PIVOTS.get(name, (8, 0, 8))
        if name == 'rotor':
            pivot = (0, 13.58, 16) if model.name.endswith('_grand') else (8, 13.08, 9.34)
        mesh_object(name.replace('/', ' · '), elements, source['textures'], group, location, pivot)
    print(f'{model.name}: {len(model.elements)} cuboids, {sum(len(e["faces"]) for e in model.elements)} faces')
    return group


def add_grand(model, seat, parent, location):
    group = add_model(model, parent, location)
    stools = collection('Taburetes', group)
    offsets = [(-i, 1, 0) for i in range(5)] + [(-5, 0, 0)]
    template = add_model(seat, stools, Vector(location) + Vector(offsets[0]))
    for index, offset in enumerate(offsets[1:], 2):
        for source in template.objects:
            chair = source.copy()
            chair.name = f'{source.name} · {index:02}'
            chair.location = source.location + Vector(offset) - Vector(offsets[0])
            stools.objects.link(chair)


def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat('-Z', 'Y').to_euler()


def studio(scene, group, target, scale, wide):
    for name, direction in CAMERA_DIRECTIONS.items():
        data = bpy.data.cameras.new(name)
        data.type = 'ORTHO'
        data.ortho_scale = scale
        camera = bpy.data.objects.new('Vista '+name, data)
        group.objects.link(camera)
        camera.location = Vector(target) + Vector(direction).normalized() * 18
        aim(camera, target)
    for name, direction, energy, size, color in (
        ('Key', (-3.6, 4, 6), 1270, 5.2, (1, .87, .67)),
        ('Window', (4.2, 3.4, 4.5), 960, 5.1, (.76, .86, 1)),
        ('Rim', (0, -4, 5), 1670, 4.5, (.89, .96, 1)),
    ):
        data = bpy.data.lights.new(name, 'AREA')
        data.energy, data.size, data.color = energy * (1 if wide else .55), size, color
        light = bpy.data.objects.new(name, data)
        group.objects.link(light)
        light.location = Vector(target) + Vector(direction)
        aim(light, target)
    bpy.ops.mesh.primitive_plane_add(size=200, location=(0, 0, -.004))
    floor = bpy.context.object
    floor.name = 'Fondo de estudio'
    finish = bpy.data.materials.new('Pizarra')
    finish.use_nodes = True
    shader = finish.node_tree.nodes.get('Principled BSDF')
    shader.inputs['Base Color'].default_value = (.021, .028, .030, 1)
    shader.inputs['Roughness'].default_value = .7
    floor.data.materials.append(finish)
    for old in list(floor.users_collection):
        old.objects.unlink(floor)
    group.objects.link(floor)
    scene.world = bpy.data.worlds.new('Ambiente de estudio')
    scene.world.use_nodes = True
    background = scene.world.node_tree.nodes.get('Background')
    background.inputs['Color'].default_value = (.54, .62, .70, 1)
    background.inputs['Strength'].default_value = .31


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--scene', required=True, type=Path, help='Editable .blend output')
    parser.add_argument('--preview', type=Path, help='Optional .png render')
    parser.add_argument('--game', help='Isolate a block or prototype from the workshop')
    parser.add_argument('--view', choices=CAMERA_DIRECTIONS, default='perspective')
    parser.add_argument('--samples', type=int, default=52)
    args = parser.parse_args(sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else [])
    if args.scene.suffix != '.blend' or (args.preview and args.preview.suffix != '.png'):
        parser.error('Outputs must end in .blend and .png, respectively')
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = 'Cobble Royale · Colección Art Déco'
    scene.unit_settings.system = 'METRIC'
    stage = collection('Mobiliario de producción', scene.collection)
    lighting = collection('Estudio', scene.collection)
    _, _, assets = model_set()
    if args.game:
        if args.game not in assets:
            parser.error('Unknown model: ' + args.game)
        model = assets[args.game]
        if model.name.endswith('_grand'):
            add_grand(model, assets[model.name+'_stool'], stage, (2, -.5, 0))
            scale, target = 7.25, (-.35, -.05, .48)
        else:
            add_model(model, stage)
            scale, target = 1.85, (0, 0, .49)
    else:
        for index, name in enumerate(CASINO):
            add_model(assets[name], stage, ((index-2)*1.38, 1.36, 0))
        for x, name in ((-2.92, 'european_roulette_grand'), (3.15, 'american_roulette_grand')):
            add_grand(assets[name], assets[name+'_stool'], stage, (x+2, -1.47, 0))
        prototypes = collection('Prototipos editables', scene.collection)
        prototypes.hide_render = True
        prototypes.hide_viewport = True
        for i, (name, model) in enumerate(assets.items()):
            if name not in CASINO and not name.endswith(('_grand', '_stool')):
                add_model(model, prototypes, (i * 1.45, 4, 0))
        scale, target = 14.1, (.18, -.08, .48)
    studio(scene, lighting, target, scale, args.game is None or args.game.endswith('_grand'))
    scene.camera = lighting.objects['Vista '+args.view]
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'CPU'
    scene.cycles.samples = args.samples
    scene.cycles.use_denoising = False
    scene.view_settings.view_transform = 'AgX'
    scene.view_settings.look = 'AgX - Medium High Contrast'
    scene.view_settings.exposure = -.28
    scene.render.resolution_x = 840 if args.game else 1500
    scene.render.resolution_y = 840 if args.game else 1000
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = 'PNG'
    scene.render.filepath = '//preview.png'
    bpy.context.preferences.filepaths.save_version = 0
    args.scene.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(args.scene.resolve()), compress=True)
    if args.preview:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        scene.render.filepath = str(args.preview.resolve())
        bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
