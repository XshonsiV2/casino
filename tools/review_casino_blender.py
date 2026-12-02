"""Open the casino's Java block models as an editable, textured Blender scene."""

import argparse
import itertools
import json
from pathlib import Path
import sys

import bpy
from mathutils import Vector

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/cobbleroyale'
GAMES = ('slots', 'blackjack', 'european_roulette', 'american_roulette', 'poker')
FACE_CORNERS = {
    'down': ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)),
    'up': ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)),
    'north': ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)),
    'south': ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
    'west': ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)),
    'east': ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
}
CAMERA_DIRECTIONS = {
    'front': (0, 8, 2.8),
    'profile': (8, 0, 2.8),
    'back': (0, -8, 2.8),
    'perspective': (3.2, 8, 5.4),
}


def material(resource):
    cached = bpy.data.materials.get(resource)
    if cached:
        return cached
    namespace, path = resource.split(':', 1)
    if namespace != 'cobbleroyale':
        raise ValueError(f'External texture: {resource}')
    image = bpy.data.images.load(str(ASSETS / f'textures/{path}.png'), check_existing=True)
    image.pack()
    surface = bpy.data.materials.new(resource)
    surface.use_nodes = True
    texture = surface.node_tree.nodes.new('ShaderNodeTexImage')
    texture.image = image
    texture.interpolation = 'Closest'
    shader = surface.node_tree.nodes.get('Principled BSDF')
    shader.inputs['Roughness'].default_value = .82
    surface.node_tree.links.new(texture.outputs['Color'], shader.inputs['Base Color'])
    return surface


def model_object(name, collection):
    source = json.loads((ASSETS / f'models/block/{name}.json').read_text(encoding='utf-8'))
    vertices, faces, face_materials, face_uvs = [], [], [], []
    for part in source['elements']:
        if 'rotation' in part:
            raise ValueError(f'{name}: this preview supports axis-aligned cuboids')
        bounds = list(zip(part['from'], part['to'], strict=True))
        vertex_indices = {}
        for corner in itertools.product((0, 1), repeat=3):
            x, y, z = (bounds[axis][end] / 16 for axis, end in enumerate(corner))
            vertex_indices[corner] = len(vertices)
            vertices.append((x - .5, .5 - z, y))
        for side, face in part['faces'].items():
            faces.append([vertex_indices[corner] for corner in FACE_CORNERS[side]])
            resource = source['textures'][face['texture'].removeprefix('#')]
            face_materials.append(material(resource))
            u0, v0, u1, v1 = face['uv']
            rotation = face.get('rotation', 0)
            if (u0 == u1 or v0 == v1 or not all(0 <= value <= 16 for value in (u0, v0, u1, v1))
                    or rotation not in (0, 90, 180, 270)):
                raise ValueError(f'{name}: invalid Java block UV on the {side} face')
            uv = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            turns = rotation // 90
            face_uvs.append(uv[turns:] + uv[:turns])

    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(vertices, [], faces)
    if mesh.validate():
        raise ValueError(f'{name}: Blender had to correct imported geometry')
    mesh.update()
    if any(face.area <= 0 for face in mesh.polygons):
        raise ValueError(f'{name}: zero-area face')
    uv_layer = mesh.uv_layers.new(name='Minecraft texture UV')
    material_indices = {}
    for face, surface, uvs in zip(mesh.polygons, face_materials, face_uvs, strict=True):
        if surface.name not in material_indices:
            material_indices[surface.name] = len(mesh.materials)
            mesh.materials.append(surface)
        face.material_index = material_indices[surface.name]
        for index, (u, v) in zip(face.loop_indices, uvs, strict=True):
            uv_layer.uv[index].vector = (u / 16, 1 - v / 16)
    obj = bpy.data.objects.new(name, mesh)
    collection.objects.link(obj)
    obj['minecraft_model'] = f'cobbleroyale:block/{name}'
    obj['minecraft_cuboids'] = len(source['elements'])
    print(f'{name}: {len(source["elements"])} cuboids, {len(mesh.polygons)} faces, {len(mesh.materials)} materials')
    return obj


def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat('-Z', 'Y').to_euler()


def studio(scene, cameras, single_game):
    target = (0, 0, .44)
    for name, position in CAMERA_DIRECTIONS.items():
        settings = bpy.data.cameras.new(name)
        settings.type = 'ORTHO'
        settings.ortho_scale = 1.75 if single_game else 8.3
        camera = bpy.data.objects.new(name, settings)
        cameras.objects.link(camera)
        camera.location = position
        aim(camera, target)
    for name, position, energy, size, color in (
        ('Key', (-2, 4, 5), 710, 5, (1, .87, .75)),
        ('Fill', (4, -3, 4), 630, 4, (.69, .83, 1)),
    ):
        data = bpy.data.lights.new(name, 'AREA')
        data.energy, data.size, data.color = energy, size, color
        light = bpy.data.objects.new(name, data)
        cameras.objects.link(light)
        light.location = position
        aim(light, target)
    bpy.ops.mesh.primitive_plane_add(size=200, location=(0, 0, -.009))
    floor = bpy.context.object
    floor.name = 'Studio floor'
    finish = bpy.data.materials.new('Studio backdrop')
    finish.use_nodes = True
    finish.node_tree.nodes.get('Principled BSDF').inputs['Base Color'].default_value = (.037, .026, .048, 1)
    floor.data.materials.append(finish)
    scene.world = bpy.data.worlds.new('Studio ambient')
    scene.world.use_nodes = True
    scene.world.node_tree.nodes.get('Background').inputs['Color'].default_value = (.28, .24, .34, 1)
    scene.world.node_tree.nodes.get('Background').inputs['Strength'].default_value = .44


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--scene', required=True, type=Path, help='Output .blend file')
    parser.add_argument('--preview', type=Path, help='Optional render as .png')
    parser.add_argument('--game', choices=GAMES, help='Single block to study')
    parser.add_argument('--view', choices=CAMERA_DIRECTIONS, default='perspective')
    args = parser.parse_args(sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else [])
    if args.scene.suffix != '.blend' or (args.preview and args.preview.suffix != '.png'):
        parser.error('Outputs must end in .blend and .png, respectively')
    if bpy.data.filepath:
        raise ValueError('Start Blender from a new scene with --factory-startup')
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = 'Cobble Royale Casino • Java 1.21.1 block kit'
    scene.unit_settings.system = 'METRIC'
    models = bpy.data.collections.new('Minecraft assets · one meter per block')
    cameras = bpy.data.collections.new('Studio cameras and lights')
    scene.collection.children.link(models)
    scene.collection.children.link(cameras)
    games = (args.game,) if args.game else GAMES
    for index, name in enumerate(games):
        model = model_object(name, models)
        model.location.x = (index - .5 * (len(games) - 1)) * 1.45
    studio(scene, cameras, args.game is not None)
    scene.camera = cameras.objects[args.view]
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'CPU'
    scene.cycles.samples = 48
    scene.cycles.use_denoising = False
    scene.view_settings.view_transform = 'AgX'
    scene.render.resolution_x = 720 if args.game else 1440
    scene.render.resolution_y = 720 if args.game else 620
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = 'PNG'
    scene.render.filepath = str(args.preview.resolve()) if args.preview else '//preview.png'
    args.scene.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(args.scene.resolve()), compress=True)
    if args.preview:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
