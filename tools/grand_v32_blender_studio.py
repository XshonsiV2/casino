"""Export a Blender studio from the active Java models and render with Cycles.

Run with system `python3 tools/grand_v32_blender_studio.py ...`. The driver invokes
headless Blender and composes labeled inspection boards with Pillow.
"""

from argparse import ArgumentParser
from pathlib import Path
import json
import math
import subprocess
import sys
import tempfile

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from grand_v3_mesh import ROOT, ASSET, MANIFEST, assembly, human, read  # noqa: E402

DEST_BLEND = ROOT / "art/grand_v3/studio/grand-v3.2.blend"
QA_ROOT = ROOT / "art/runtime_qa/grand_v3.2"

FAMILIES = {
    "Royal Classics": {"slots", "blackjack", "poker", "european_roulette", "american_roulette"},
    "Mechanical Instruments": {"coin_flip", "chuck_a_luck", "boule"},
    "Royal Card Chambers": {"hilo", "red_dog", "andar_bahar", "fan_tan", "stud", "omaha"},
    "Astral Engineering": {"limbo", "crash"},
    "Emerald Vault": {"mines"},
    "Palace Furnishings": {
        "royale_reception", "royale_chandelier", "royale_automaton_grand", "royale_settee",
        "royale_screen", "royale_column", "royale_floor_lamp", "royale_vitrine",
        "royale_carpet", "royale_sign_royale", "royale_sign_classic",
        "royale_sign_cards", "royale_sign_mechanisms", "royale_table_perch",
    },
}

SCALE_COLORS = {
    "scale:skin": (0.83, 0.65, 0.50, 1.0),
    "scale:hair": (0.22, 0.16, 0.15, 1.0),
    "scale:jacket": (0.45, 0.51, 0.55, 1.0),
    "scale:trousers": (0.24, 0.30, 0.39, 1.0),
}


def family_of(key):
    for fam, members in FAMILIES.items():
        if key in members:
            return fam
    return "Palace Furnishings"


# ---------------------------------------------------------------------------
# BLENDER WORKER MODE (executes inside `blender --background --python ...`)
# ---------------------------------------------------------------------------
def blender_worker(argv):
    import bpy
    import numpy as np
    from mathutils import Vector

    parser = ArgumentParser()
    parser.add_argument("--worker-mode", required=True, choices=("turnaround", "materials", "save_blend", "hero_shot"))
    parser.add_argument("--work-dir", type=Path)
    parser.add_argument("--keys", nargs="*", default=[])
    parser.add_argument("--samples", type=int, default=18)
    parser.add_argument("--scenario", default="idle")
    parser.add_argument("--variant", default="0")
    parser.add_argument("--out-file", type=Path)
    parser.add_argument("--root-dir", type=Path, default=ROOT)
    parser.add_argument("--tag", default="V3.2")
    args = parser.parse_args(argv)

    variant = args.variant
    if "," in variant:
        variant = tuple(int(x) for x in variant.split(","))
    elif variant.isdigit():
        variant = int(variant)

    def build_material(ref, root_dir):
        key_name = f"{root_dir.name}::{ref}"
        existing = bpy.data.materials.get(key_name)
        if existing:
            return existing
        mat = bpy.data.materials.new(key_name)
        mat.use_nodes = True
        nodes = mat.node_tree.nodes
        links = mat.node_tree.links
        bsdf = nodes.get("Principled BSDF")
        if ref.startswith("scale:"):
            bsdf.inputs["Base Color"].default_value = SCALE_COLORS.get(ref, (0.5, 0.5, 0.5, 1.0))
            bsdf.inputs["Roughness"].default_value = 0.85
            return mat
        label = ref.rsplit("/", 1)[-1]
        rel_path = ref.split(":", 1)[1]
        img_path = root_dir / ASSET / "textures" / (rel_path + ".png")
        image = bpy.data.images.load(str(img_path), check_existing=True)
        image.pack()
        tex = nodes.new("ShaderNodeTexImage")
        tex.image = image
        tex.interpolation = "Closest"
        tex.extension = "EXTEND"
        links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
        if label in {"brass", "brass_dark", "gold", "copper", "nickel"}:
            bsdf.inputs["Metallic"].default_value = 0.62
            bsdf.inputs["Roughness"].default_value = 0.36 if label in {"gold", "nickel"} else 0.44
        elif label in {"marble", "porphyry", "obsidian", "jade", "ruby", "lapis"}:
            bsdf.inputs["Roughness"].default_value = 0.46
        elif label in {"felt", "lake", "burgundy", "oxblood"}:
            bsdf.inputs["Roughness"].default_value = 0.92
        else:
            bsdf.inputs["Roughness"].default_value = 0.72
        if label in {"amber", "mint", "opal"}:
            links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
            bsdf.inputs["Emission Strength"].default_value = 0.9
        if label == "glass":
            links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
            bsdf.inputs["Roughness"].default_value = 0.12
        return mat

    def mesh_to_blender(mesh_data, name, collection, center_xy=(0.0, 0.0), offset=(0.0, 0.0, 0.0), root_dir=ROOT):
        verts = np.empty((len(mesh_data.positions) * 4, 3), dtype=np.float32)
        flat = mesh_data.positions.reshape(-1, 3) / 16.0
        verts[:, 0] = flat[:, 0] - center_xy[0]
        verts[:, 1] = -flat[:, 2] + center_xy[1]
        verts[:, 2] = flat[:, 1]
        bm = bpy.data.meshes.new(name)
        faces = np.arange(len(verts), dtype=np.int32).reshape((-1, 4))
        bm.from_pydata(verts.tolist(), [], faces.tolist())
        obj = bpy.data.objects.new(name, bm)
        collection.objects.link(obj)
        obj.location = offset
        mats = dict.fromkeys(mesh_data.materials)
        for i, ref in enumerate(mats):
            bm.materials.append(build_material(ref, root_dir))
            mats[ref] = i
        indices = np.asarray([mats[ref] for ref in mesh_data.materials], dtype=np.int32)
        bm.polygons.foreach_set("material_index", indices)
        uv_layer = bm.uv_layers.new(name="Java UV")
        mapped = mesh_data.uv.copy().reshape(-1, 2) / 16.0
        mapped[:, 1] = 1.0 - mapped[:, 1]
        uv_layer.uv.foreach_set("vector", mapped.ravel())
        bm.update()
        return obj

    def add_area_light(name, loc, energy, color, size, target):
        light_data = bpy.data.lights.new(name, "AREA")
        light_data.color = color
        light_data.energy = energy
        light_data.shape = "DISK"
        light_data.size = size
        obj = bpy.data.objects.new(name, light_data)
        bpy.context.scene.collection.objects.link(obj)
        obj.location = loc
        obj.rotation_euler = (Vector(target) - obj.location).to_track_quat("-Z", "Y").to_euler()
        return obj

    def setup_scene(samples):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.context.preferences.filepaths.save_version = 0
        scene = bpy.context.scene
        scene.render.engine = "CYCLES"
        scene.cycles.device = "CPU"
        scene.cycles.samples = samples
        scene.cycles.use_denoising = getattr(bpy.app.build_options, "cycles_oidn", False)
        scene.cycles.max_bounces = 6
        scene.cycles.diffuse_bounces = 3
        scene.cycles.glossy_bounces = 3
        scene.cycles.transparent_max_bounces = 16
        scene.render.image_settings.file_format = "PNG"
        scene.render.image_settings.color_mode = "RGB"
        scene.view_settings.view_transform = "Standard"
        scene.view_settings.look = "None"
        scene.world = bpy.data.worlds.new("StudioWorld")
        scene.world.use_nodes = True
        bg = scene.world.node_tree.nodes.get("Background")
        bg.inputs[0].default_value = (0.09, 0.11, 0.145, 1.0)
        bg.inputs[1].default_value = 0.85
        bpy.ops.mesh.primitive_plane_add(size=100, location=(0, 0, -0.004))
        floor = bpy.context.active_object
        floor.name = "StudioFloor"
        fmat = bpy.data.materials.new("StudioFloorMat")
        fmat.use_nodes = True
        fbsdf = fmat.node_tree.nodes.get("Principled BSDF")
        fbsdf.inputs["Base Color"].default_value = (0.11, 0.13, 0.165, 1.0)
        fbsdf.inputs["Roughness"].default_value = 0.88
        floor.data.materials.append(fmat)
        return scene

    def aim_camera(cam_obj, cam_data, loc, target, ortho_scale=None, lens=42):
        cam_obj.location = Vector(loc)
        direction = Vector(target) - cam_obj.location
        cam_obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()
        if ortho_scale is not None:
            cam_data.type = "ORTHO"
            cam_data.ortho_scale = ortho_scale
        else:
            cam_data.type = "PERSP"
            cam_data.lens = lens
        cam_data.clip_start = 0.05
        cam_data.clip_end = 250.0

    if args.worker_mode == "materials":
        from grand_v3_geometry import MATERIALS
        scene = setup_scene(args.samples)
        keys = list(MATERIALS.keys())
        cols = 6
        for idx, mkey in enumerate(keys):
            r, c = divmod(idx, cols)
            bpy.ops.mesh.primitive_cube_add(size=0.82, location=((c - 2.5) * 1.35, -r * 1.35, 0.41))
            cube = bpy.context.active_object
            cube.name = mkey
            cube.rotation_euler = (0.0, 0.0, math.radians(24))
            # Map full [0,1]x[0,1] texture onto every cube face so 16x16 texels render faithfully
            uv_layer = cube.data.uv_layers.active.data
            quad_uv = ((0.0, 0.0), (1.0, 0.0), (1.0, 1.0), (0.0, 1.0))
            for poly in cube.data.polygons:
                for li, loop_idx in enumerate(poly.loop_indices):
                    uv_layer[loop_idx].uv = quad_uv[li % 4]
            cube.data.materials.append(build_material(f"cobbleroyale:block/grand_v3/materials/{mkey}", args.root_dir))
        add_area_light("Key", (-6, 8, 9), 1800, (1.0, 0.94, 0.85), 6, (0, -2.5, 0.4))
        add_area_light("Fill", (7, 5, 7), 1000, (0.80, 0.90, 1.0), 7, (0, -2.5, 0.4))
        cam_data = bpy.data.cameras.new("MatCam")
        cam_obj = bpy.data.objects.new("MatCam", cam_data)
        scene.collection.objects.link(cam_obj)
        scene.camera = cam_obj
        aim_camera(cam_obj, cam_data, (0.0, 5.2, 8.2), (0.0, -2.4, 0.2), ortho_scale=9.2)
        scene.render.resolution_x = 1200
        scene.render.resolution_y = 840
        scene.render.filepath = str(args.out_file)
        bpy.ops.render.render(write_still=True)

    elif args.worker_mode in ("turnaround", "hero_shot"):
        for key in args.keys:
            doc = read(args.root_dir / MANIFEST / (key + ".json"))
            w, d, h = doc["width_depth_height"]
            src_mesh = assembly(args.root_dir, key, args.scenario, variant)
            scene = setup_scene(args.samples)
            col = bpy.data.collections.new("Asset")
            scene.collection.children.link(col)
            center_xy = (w / 2.0, d / 2.0)
            mesh_to_blender(src_mesh, doc["name"], col, center_xy=center_xy, root_dir=args.root_dir)
            scale_obj = mesh_to_blender(
                human(), "PlayerScale18", col,
                center_xy=(0.375, 0.4375),
                offset=(w / 2.0 + 0.65, d / 2.0 - 0.1, 0.0),
                root_dir=args.root_dir,
            )
            radius = max(w, d, h)
            target = Vector((0.0, 0.0, h * 0.48))
            scale_e = max(1.0, radius * radius / 9.0)
            add_area_light("Key", (-radius * 2.2, radius * 2.4, radius * 2.6 + 2.0), 480 * scale_e, (1.0, 0.92, 0.82), radius * 1.4, target)
            add_area_light("Fill", (radius * 2.6, radius * 1.8, radius * 1.8 + 1.5), 270 * scale_e, (0.78, 0.89, 1.0), radius * 1.8, target)
            add_area_light("Rim", (radius * 0.6, -radius * 2.8, radius * 2.2 + 1.5), 300 * scale_e, (1.0, 0.90, 0.76), radius * 1.3, target)
            cam_data = bpy.data.cameras.new("StudioCam")
            cam_obj = bpy.data.objects.new("StudioCam", cam_data)
            scene.collection.objects.link(cam_obj)
            scene.camera = cam_obj

            def fit_ortho(span_h, span_v, rw, rh, pad=1.22):
                aspect = rw / float(rh)
                return max(span_h * pad, span_v * pad * aspect)

            span_xy = math.hypot(w + 1.1, d)
            iso_v = h * 0.86 + (w + d) * 0.34
            iso_scale = fit_ortho(span_xy * 0.95, iso_v, 680, 480, pad=1.18)
            front_scale = fit_ortho(w, h, 370, 250, pad=1.24)
            side_scale = fit_ortho(d, h, 370, 250, pad=1.24)
            top_scale = fit_ortho(w, d, 370, 250, pad=1.24)
            pov_dist = max(2.4, max(w, h) * 0.72)

            if args.worker_mode == "hero_shot":
                views = [
                    ("iso", (760, 560), True, (-radius * 2.1, radius * 2.35, radius * 1.85 + h * 0.35),
                     (0.32, 0.0, h * 0.46), fit_ortho(span_xy * 0.95, iso_v, 760, 560, pad=1.18), None),
                ]
            else:
                views = [
                    ("iso", (680, 480), True, (-radius * 2.1, radius * 2.35, radius * 1.85 + h * 0.35),
                     (0.32, 0.0, h * 0.46), iso_scale, None),
                    ("pov", (460, 320), False, (0.0, d / 2.0 + pov_dist, 1.62),
                     (0.0, 0.0, min(max(1.1, h * 0.46), 2.35)), None, 28),
                    ("front", (370, 250), False, (0.0, radius * 3.0, h * 0.49), (0.0, 0.0, h * 0.49), front_scale, None),
                    ("back", (370, 250), False, (0.0, -radius * 3.0, h * 0.49), (0.0, 0.0, h * 0.49), front_scale, None),
                    ("left", (370, 250), False, (-radius * 3.0, 0.0, h * 0.49), (0.0, 0.0, h * 0.49), side_scale, None),
                    ("right", (370, 250), False, (radius * 3.0, 0.0, h * 0.49), (0.0, 0.0, h * 0.49), side_scale, None),
                    ("top", (370, 250), False, (0.0, -0.001, radius * 3.2 + h), (0.0, 0.0, h * 0.4), top_scale, None),
                ]

            kdir = args.work_dir / key
            kdir.mkdir(parents=True, exist_ok=True)
            for vid, (rw, rh), show_human, loc, tgt, oscale, lens in views:
                scale_obj.hide_render = not show_human
                scene.render.resolution_x = rw
                scene.render.resolution_y = rh
                aim_camera(cam_obj, cam_data, loc, tgt, ortho_scale=oscale, lens=lens or 42)
                scene.render.filepath = str(kdir / f"{vid}.png")
                bpy.ops.render.render(write_still=True)

    elif args.worker_mode == "save_blend":
        scene = setup_scene(24)
        scene.name = f"Grand Royale {args.tag}"
        groups = {fam: bpy.data.collections.new(fam) for fam in FAMILIES}
        for col in groups.values():
            scene.collection.children.link(col)
        order = sorted(p.stem for p in (args.root_dir / MANIFEST).glob("*.json"))
        fam_order = list(FAMILIES.keys())
        order.sort(key=lambda k: (fam_order.index(family_of(k)), k))
        for idx, key in enumerate(order):
            row, col_i = divmod(idx, 6)
            doc = read(args.root_dir / MANIFEST / (key + ".json"))
            w, d, _ = doc["width_depth_height"]
            src_mesh = assembly(args.root_dir, key)
            obj = mesh_to_blender(
                src_mesh, doc["name"], groups[family_of(key)],
                center_xy=(w / 2.0, d / 2.0),
                offset=((col_i - 2.5) * 9.5, -row * 7.5, 0.0),
                root_dir=args.root_dir,
            )
            obj["java_manifest"] = str(MANIFEST / (key + ".json"))
            obj["blockbench_source"] = doc["source"]
            obj["family"] = family_of(key)

        cam_data = bpy.data.cameras.new(f"Catálogo isométrico {args.tag}")
        cam_obj = bpy.data.objects.new(cam_data.name, cam_data)
        scene.collection.objects.link(cam_obj)
        scene.render.resolution_x = 1400
        scene.render.resolution_y = 900
        scene.view_settings.exposure = 0.35
        bpy.data.objects["StudioFloor"].scale = (2.2, 2.2, 1)
        bpy.context.view_layer.update()
        points = [
            obj.matrix_world @ Vector(point)
            for collection in groups.values() for obj in collection.objects for point in obj.bound_box
        ]
        target = sum(points, Vector((0, 0, 0))) / len(points)
        aim_camera(cam_obj, cam_data, target + Vector((11, 45, 67)), target, ortho_scale=1)
        basis = cam_obj.rotation_euler.to_matrix()
        projected = [basis.transposed() @ (point - target) for point in points]
        x0, x1 = min(p.x for p in projected), max(p.x for p in projected)
        y0, y1 = min(p.y for p in projected), max(p.y for p in projected)
        cam_obj.location += basis @ Vector(((x0+x1)/2, (y0+y1)/2, 0))
        aspect = scene.render.resolution_x / scene.render.resolution_y
        cam_data.ortho_scale = 1.12 * max(x1-x0, (y1-y0)*aspect)
        scene.camera = cam_obj
        add_area_light("Luz principal", (-27, 16, 43), 16400, (1.0, 0.96, 0.90), 35, target)
        add_area_light("Luz de relleno", (28, -14, 36), 10700, (0.85, 0.93, 1.0), 32, target)
        scene["source"] = f"Grand Royale {args.tag} baked Java assets at 1:1. Editable voxel sources in art/grand_v3/blockbench/."
        out_blend = args.out_file or DEST_BLEND
        out_blend.parent.mkdir(parents=True, exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=str(out_blend), compress=True)
        print(f"Saved Blender {args.tag} studio scene: {out_blend}")


# ---------------------------------------------------------------------------
# DRIVER MODE (executes under system `python3`, uses Pillow for boards)
# ---------------------------------------------------------------------------
def load_font(size, bold=False, serif=False):
    from PIL import ImageFont
    name = "DejaVuSerif-Bold.ttf" if serif else ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf")
    for base in ("/usr/share/fonts/TTF", "/usr/share/fonts/truetype/dejavu", "/usr/share/fonts/dejavu"):
        p = Path(base) / name
        if p.exists():
            return ImageFont.truetype(str(p), size)
    return ImageFont.load_default()


def invoke_blender(*worker_args):
    cmd = ["blender", "--background", "--python", str(Path(__file__).resolve()), "--", *map(str, worker_args)]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        print(res.stdout[-2000:])
        print(res.stderr[-2000:], file=sys.stderr)
        raise SystemExit(res.returncode)


def compose_turnaround(key, raw_dir, out_path, tag_label, scenario, variant, root_dir=ROOT):
    from PIL import Image, ImageDraw
    doc = read(root_dir / MANIFEST / (key + ".json"))
    w, d, h = doc["width_depth_height"]
    captions = {
        "iso": "Isométrica 3/4 + escala jugador (1,8 bl.)",
        "pov": "Cámara jugador (POV ojos y=1,62)",
        "top": "Planta superior",
        "front": "Frente (Norte)",
        "back": "Posterior (Sur)",
        "left": "Perfil izquierdo (Oeste)",
        "right": "Perfil derecho (Este)",
    }
    board = Image.new("RGB", (1600, 882), "#11161D")
    draw = ImageDraw.Draw(board)
    f_title = load_font(30, serif=True)
    f_sub = load_font(14)
    f_lbl = load_font(13, bold=True)
    draw.line((24, 18, 1576, 18), fill="#C9A25E", width=2)
    draw.text((26, 28), f"{doc['name']}  ·  {tag_label}", fill="#F4E7CC", font=f_title)
    draw.text(
        (26, 66),
        f"ID: {key}  |  Familia: {family_of(key)}  |  {w}×{d}×{h} bloques  |  {len(doc['parts'])} celdas  |  {len(doc['motion'])} grupos animados  |  RENDER OFFLINE BLENDER 5.3.0 CYCLES (NO IN-GAME)",
        fill="#B6BCC4", font=f_sub,
    )

    def place(vid, x, y):
        img = Image.open(raw_dir / f"{vid}.png").convert("RGB")
        iw, ih = img.size
        draw.rounded_rectangle((x - 2, y - 2, x + iw + 1, y + ih + 1), radius=6, outline="#5C4D3E", width=2)
        board.paste(img, (x, y))
        draw.rectangle((x, y, x + iw, y + 24), fill="#0D1117")
        draw.text((x + 10, y + 5), captions[vid], fill="#DFBE77", font=f_lbl)

    place("iso", 26, 100)
    place("pov", 726, 100)
    place("top", 1204, 100)
    draw.rounded_rectangle((726, 438, 1574, 580), radius=6, fill="#171D26", outline="#443B32", width=1)
    draw.text((742, 450), "Resumen técnico del ensamblaje", fill="#DFBE77", font=f_lbl)
    draw.text((742, 474), f"Block ID: {doc['block_id']}   ·   Render layer: {doc['render_layer']}", fill="#E2DDD4", font=f_sub)
    draw.text((742, 496), f"Asientos: {len(doc['seats'])}   ·   Anclas: {len(doc['anchors_xyz_voxels'])}   ·   Fuente Blockbench: {doc['source']}", fill="#E2DDD4", font=f_sub)
    draw.text((742, 518), f"Pivotes animados: {', '.join(sorted(doc['motion'].keys())[:8]) or 'Ninguno (estático)'}", fill="#B6BCC4", font=f_sub)
    draw.text((742, 540), f"Escenario: {scenario} (variante {variant})   ·   Iluminación neutra estudio 3 puntos", fill="#8F9BA8", font=f_sub)
    place("front", 26, 604)
    place("back", 418, 604)
    place("left", 810, 604)
    place("right", 1202, 604)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    board.save(out_path, format="PNG", optimize=True)
    print(f"Composed studio turnaround: {out_path}")


def compose_materials_sheet(raw_3d, out_path, tag_label):
    from PIL import Image, ImageDraw
    from grand_v3_geometry import MATERIALS
    keys = list(MATERIALS.keys())
    render3d = Image.open(raw_3d).convert("RGB")
    board = Image.new("RGB", (1600, 980), "#11161D")
    draw = ImageDraw.Draw(board)
    f_title = load_font(28, serif=True)
    f_sub = load_font(14)
    f_lbl = load_font(12, bold=True)
    f_tiny = load_font(10)
    draw.line((24, 18, 1576, 18), fill="#C9A25E", width=2)
    draw.text((26, 28), f"Grand Royale {tag_label}  ·  Biblioteca de Materiales y Texturas (16×16)", fill="#F4E7CC", font=f_title)
    draw.text((26, 64), "Izquierda: muestras 16×16 escaladas (nearest) en repetición 2×2  |  Derecha: respuesta PBR en Blender 5.3.0 Cycles (NO IN-GAME)", fill="#B6BCC4", font=f_sub)

    sw_size = 76
    for idx, mkey in enumerate(keys):
        r, c = divmod(idx, 4)
        x = 26 + c * 92
        y = 104 + r * 116
        p = ROOT / ASSET / f"textures/block/grand_v3/materials/{mkey}.png"
        im = Image.open(p).convert("RGBA")
        tiled = Image.new("RGBA", (32, 32), (24, 29, 38, 255))
        for tx in (0, 16):
            for ty in (0, 16):
                tiled.alpha_composite(im, (tx, ty))
        tiled = tiled.resize((sw_size, sw_size), Image.Resampling.NEAREST)
        draw.rectangle((x - 1, y - 1, x + sw_size, y + sw_size), outline="#6A5B47", width=1)
        board.paste(tiled.convert("RGB"), (x, y))
        draw.text((x, y + sw_size + 4), mkey, fill="#E2DDD4", font=f_lbl)
        kind_short = "porcel." if MATERIALS[mkey][1] == "porcelain" else MATERIALS[mkey][1]
        draw.text((x, y + sw_size + 19), f"#{MATERIALS[mkey][0]} · {kind_short}", fill="#9AA4B0", font=f_tiny)

    r3 = render3d.resize((1160, 812), Image.Resampling.LANCZOS)
    draw.rectangle((414, 102, 1576, 916), outline="#6A5B47", width=2)
    board.paste(r3, (415, 103))
    out_path.parent.mkdir(parents=True, exist_ok=True)
    board.save(out_path, format="PNG", optimize=True)
    print(f"Composed material sheet: {out_path}")


def driver_main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--turnaround", nargs="*")
    parser.add_argument("--out-dir", type=Path, default=QA_ROOT / "03_models")
    parser.add_argument("--samples", type=int, default=18)
    parser.add_argument("--tag", default="V3.2")
    parser.add_argument("--scenario", default="idle")
    parser.add_argument("--variant", default="0")
    parser.add_argument("--materials-sheet", type=Path)
    parser.add_argument("--save-blend", action="store_true")
    parser.add_argument("--blend-out", type=Path, default=DEST_BLEND)
    args = parser.parse_args()

    with tempfile.TemporaryDirectory() as tmp:
        tmp_path = Path(tmp)
        if args.materials_sheet:
            raw_mat = tmp_path / "mats3d.png"
            invoke_blender("--worker-mode", "materials", "--samples", args.samples, "--out-file", raw_mat)
            compose_materials_sheet(raw_mat, args.materials_sheet, args.tag)
        if args.turnaround:
            invoke_blender(
                "--worker-mode", "turnaround",
                "--work-dir", tmp_path,
                "--samples", args.samples,
                "--scenario", args.scenario,
                "--variant", args.variant,
                "--keys", *args.turnaround,
            )
            for key in args.turnaround:
                suffix = "" if args.scenario == "idle" else f"_{args.scenario}_{args.variant}"
                compose_turnaround(
                    key, tmp_path / key,
                    args.out_dir / f"{key}{suffix}_studio.png",
                    args.tag, args.scenario, args.variant,
                )
        if args.save_blend:
            invoke_blender("--worker-mode", "save_blend", "--tag", args.tag, "--out-file", args.blend_out)


if __name__ == "__main__":
    try:
        import bpy  # noqa: F401
        in_blender = True
    except ImportError:
        in_blender = False

    if in_blender:
        worker_argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
        blender_worker(worker_argv)
    else:
        driver_main()
