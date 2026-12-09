"""Blender 5.3 headless 6-angle renderer for all 30 new Casinomon Royale furniture assets.

Run inside Blender:
  blender --background --python tools/render_interior_expansion_blender.py
Then run with system python3 to stitch crisp labeled 6-view sheets & C1-C10 family gallery:
  python3 tools/render_interior_expansion_blender.py --stitch
"""

from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parents[1]
ASSET = Path("src/main/resources/assets/cobbleroyale")
MANIFEST = Path("src/main/resources/data/cobbleroyale/grand_v3/manifests")
RAW_DIR = ROOT / "build/tmp_interior_renders"
OUT_DIR = ROOT / "docs/evidence/v1.0.0-interior-expansion/renders"
BLEND_OUT = ROOT / "docs/evidence/v1.0.0-interior-expansion/sources/interior_expansion_catalog.blend"

ANIMATED = {
    "crystal_flame_glow", "crystal_tide_glow", "crystal_astral_glow",
    "crystal_nature_glow", "fountain_water_glow", "chandelier_crystal_glow",
}
EMISSIVE = {
    "amber", "mint", "opal", "ore_crystal", "psychic_glow", "magenta_glow", *ANIMATED,
}
ITEMS = [
    ("royale_lounge_armchair", "C1 Lounge", "Sillón Ejecutivo Royale"),
    ("royale_loveseat", "C1 Lounge", "Sofá Royale de Dos Plazas"),
    ("royale_ottoman_bench", "C1 Lounge", "Banco Tapizado Royale"),
    ("royale_coffee_table", "C1 Lounge", "Mesa Baja de Salón Royale"),
    ("royale_bistro_table", "C1 Lounge", "Mesa Circular Bistró Royale"),
    ("royale_velvet_stanchion", "C2 Reception", "Poste con Cuerda de Terciopelo"),
    ("royale_zone_directory", "C2 Reception", "Directorio de Zonas Royale"),
    ("royale_lectern_welcome", "C2 Reception", "Atril de Bienvenida Royale"),
    ("royale_vip_booth", "C3 VIP", "Sofá Semicircular VIP"),
    ("royale_vip_table", "C3 VIP", "Mesa Privada VIP de Conversación"),
    ("royale_vip_standard", "C3 VIP", "Estandarte de Pie Royale"),
    ("royale_trophy_vitrine", "C4 Display", "Vitrina Vertical de Trofeo"),
    ("royale_trophy_shelf", "C4 Display", "Estantería de Trofeos Royale"),
    ("royale_medal_display", "C4 Display", "Panel Ornamental de Medallas"),
    ("royale_sculpture_flame", "C5 Sculptures", "Escultura Elemental: Llama"),
    ("royale_sculpture_tide", "C5 Sculptures", "Escultura Elemental: Marea"),
    ("royale_sculpture_astral", "C5 Sculptures", "Escultura Elemental: Energía Astral"),
    ("royale_sculpture_nature", "C5 Sculptures", "Escultura Elemental: Naturaleza"),
    ("royale_blossom_tree", "C6 Greenery", "Árbol Ornamental de Interior"),
    ("royale_planter_bench", "C6 Greenery", "Jardinera con Asiento Integrado"),
    ("royale_planter_divider", "C6 Greenery", "Separador Vegetal Ornamental"),
    ("royale_grand_chandelier", "C7 Lighting", "Gran Araña de Cristal Royale"),
    ("royale_wall_sconce", "C7 Lighting", "Aplique Mural Royale"),
    ("royale_elemental_lamp", "C7 Lighting", "Columna Luminosa Elemental"),
    ("royale_bar_backbar", "C8 Bar", "Estantería Posterior de Bar"),
    ("royale_bar_high_table", "C8 Bar", "Mesa Alta de Bar Royale"),
    ("royale_wall_banner", "C9 Architecture", "Tapiz Mural Royale"),
    ("royale_accent_fountain", "C9 Architecture", "Fuente Ornamental de Salón"),
    ("royale_grand_clock", "C10 Signature", "Reloj Monumental Royale"),
    ("royale_crown_monument", "C10 Signature", "Monumento de la Corona Royale"),
]


def stitch_all():
    from PIL import Image, ImageDraw, ImageFont
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    font_path = "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
    font_hdr = ImageFont.truetype(font_path, 20) if Path(font_path).exists() else ImageFont.load_default()
    font_lbl = ImageFont.truetype(font_path, 14) if Path(font_path).exists() else ImageFont.load_default()
    font_sm = ImageFont.truetype(font_path, 12) if Path(font_path).exists() else ImageFont.load_default()
    view_labels = [
        ("1", "1. FRONT"), ("2", "2. BACK"), ("3", "3. SIDE"),
        ("4", "4. TOP"), ("5", "5. ISOMETRIC"), ("6", "6. PLAYER SCALE (1.8b)"),
    ]
    iso_thumbs = []
    for key, family, es_name in ITEMS:
        doc = json.loads((ROOT / MANIFEST / f"{key}.json").read_text(encoding="utf-8"))
        dims = doc["width_depth_height"]
        sheet = Image.new("RGB", (480 * 3, 420 * 2 + 56), (22, 18, 28))
        draw = ImageDraw.Draw(sheet)
        draw.rectangle((0, 0, 1440, 56), fill=(36, 22, 34))
        draw.line((0, 55, 1440, 55), fill=(229, 191, 94), width=2)
        draw.text((20, 16), f"CASINOMON ROYALE  |  {family}  |  {key}  —  {es_name}  ({dims[0]}x{dims[1]}x{dims[2]} blocks)",
                  fill=(248, 232, 184), font=font_hdr)
        for pi, (vid, vlabel) in enumerate(view_labels):
            pimg = Image.open(RAW_DIR / f"{key}_{vid}.png").convert("RGB")
            r, c = divmod(pi, 3)
            px, py = c * 480, 56 + r * 420
            sheet.paste(pimg, (px, py))
            draw.rectangle((px + 8, py + 8, px + 220, py + 32), fill=(18, 14, 24))
            draw.text((px + 14, py + 12), vlabel, fill=(245, 207, 104), font=font_lbl)
            draw.rectangle((px, py, px + 479, py + 419), outline=(92, 72, 48), width=1)
            if vid == "5":
                iso_thumbs.append((key, family, es_name, dims, pimg.copy()))
        sheet.save(OUT_DIR / f"{key}_6views.png")

    tw, th = 320, 290
    cols, rows = 6, 5
    gallery = Image.new("RGB", (cols * tw, rows * th + 68), (20, 16, 26))
    gdraw = ImageDraw.Draw(gallery)
    gdraw.rectangle((0, 0, cols * tw, 68), fill=(40, 20, 32))
    gdraw.line((0, 67, cols * tw, 67), fill=(229, 191, 94), width=2)
    gdraw.text((24, 20), "CASINOMON ROYALE — 30 NEW ORIGINAL LUXURY FURNITURE ASSETS (FAMILIES C1 - C10 · BLENDER 5.3 RENDERS)",
               fill=(252, 236, 188), font=font_hdr)
    for i, (key, family, es_name, dims, thumb) in enumerate(iso_thumbs):
        r, c = divmod(i, cols)
        x0, y0 = c * tw, 68 + r * th
        resized = thumb.resize((tw - 4, th - 46), Image.Resampling.LANCZOS)
        gallery.paste(resized, (x0 + 2, y0 + 2))
        gdraw.rectangle((x0, y0 + th - 44, x0 + tw - 1, y0 + th - 1), fill=(28, 22, 36))
        gdraw.text((x0 + 8, y0 + th - 40), f"{family} · {dims[0]}x{dims[1]}x{dims[2]}", fill=(229, 191, 94), font=font_sm)
        gdraw.text((x0 + 8, y0 + th - 22), key, fill=(242, 238, 230), font=font_sm)
        gdraw.rectangle((x0, y0, x0 + tw - 1, y0 + th - 1), outline=(96, 76, 48), width=1)
    gallery.save(OUT_DIR / "gallery_families_c1_c10.png")
    print(f"Stitched 30 6-view sheets + gallery_families_c1_c10.png in {OUT_DIR}")


def render_in_blender():
    import bpy
    import numpy as np
    from mathutils import Vector

    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from grand_v3_mesh import assembly, human, read

    RAW_DIR.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    for engine in ("BLENDER_EEVEE_NEXT", "BLENDER_EEVEE", "CYCLES"):
        try:
            scene.render.engine = engine
            break
        except Exception:
            pass
    scene.render.resolution_x = 480
    scene.render.resolution_y = 420
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"
    scene.view_settings.view_transform = "Standard"

    world = bpy.data.worlds.new("RoyaleStudio")
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs[0].default_value = (0.09, 0.08, 0.12, 1.0)
        bg.inputs[1].default_value = 0.65
    scene.world = world

    for lname, loc, energy, color, size in (
        ("KeyLight", (4.5, -5.5, 6.5), 420, (1.0, 0.94, 0.84), 4.0),
        ("FillLight", (-5.0, -3.5, 4.0), 190, (0.82, 0.88, 1.0), 5.0),
        ("RimLight", (0.0, 6.0, 5.5), 240, (1.0, 0.86, 0.68), 4.5),
    ):
        ldata = bpy.data.lights.new(lname, "AREA")
        ldata.energy = energy
        ldata.color = color
        ldata.size = size
        lobj = bpy.data.objects.new(lname, ldata)
        scene.collection.objects.link(lobj)
        lobj.location = loc
        lobj.rotation_euler = (Vector((0, 0, 1.0)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()

    bpy.ops.mesh.primitive_plane_add(size=22, location=(0, 0, -0.004))
    floor = bpy.context.active_object
    fmat = bpy.data.materials.new("StudioFloor")
    fmat.use_nodes = True
    fbsdf = fmat.node_tree.nodes.get("Principled BSDF")
    fbsdf.inputs["Base Color"].default_value = (0.14, 0.12, 0.17, 1.0)
    fbsdf.inputs["Roughness"].default_value = 0.88
    floor.data.materials.append(fmat)

    cam_data = bpy.data.cameras.new("StudioCam")
    cam = bpy.data.objects.new("StudioCam", cam_data)
    scene.collection.objects.link(cam)
    scene.camera = cam

    def get_material(ref):
        label = ref.rsplit("/", 1)[-1]
        existing = bpy.data.materials.get(label)
        if existing:
            return existing
        mat = bpy.data.materials.new(label)
        mat.use_nodes = True
        nodes = mat.node_tree.nodes
        links = mat.node_tree.links
        bsdf = nodes.get("Principled BSDF")
        if ref.startswith("scale:"):
            scale_colors = {
                "skin": (0.85, 0.70, 0.58, 1.0),
                "hair": (0.18, 0.14, 0.14, 1.0),
                "jacket": (0.28, 0.36, 0.52, 1.0),
                "trousers": (0.20, 0.22, 0.28, 1.0),
            }
            bsdf.inputs["Base Color"].default_value = scale_colors.get(label, (0.5, 0.5, 0.5, 1.0))
            bsdf.inputs["Roughness"].default_value = 0.85
            return mat
        path = ref.split(":", 1)[1]
        png_path = ROOT / ASSET / "textures" / f"{path}.png"
        img = bpy.data.images.load(str(png_path), check_existing=True)
        img.pack()
        tex = nodes.new("ShaderNodeTexImage")
        tex.image = img
        tex.interpolation = "Closest"
        tex.extension = "EXTEND"
        links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
        if label in {"brass", "brass_dark", "gold", "gold_filigree", "copper", "nickel", "amber_enamel"}:
            bsdf.inputs["Metallic"].default_value = 0.58
            bsdf.inputs["Roughness"].default_value = 0.38
        else:
            bsdf.inputs["Roughness"].default_value = 0.78
        if label in EMISSIVE:
            links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
            bsdf.inputs["Emission Strength"].default_value = 1.6
        if label in {"glass", "smoked_glass"}:
            links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
        return mat

    def build_obj(name, source, dims, loc=(0, 0, 0)):
        verts = source.positions[..., (0, 2, 1)].reshape(-1, 3) / 16.0
        # Preserve Minecraft right-handedness: map (x, y, z) -> (dims[0]/2 - x, z - dims[1]/2, y)
        verts[:, 0] = dims[0] / 2.0 - verts[:, 0]
        verts[:, 1] -= dims[1] / 2.0
        mesh = bpy.data.meshes.new(name)
        faces = np.arange(len(verts), dtype=np.int32).reshape((-1, 4))[:, ::-1]
        mesh.from_pydata(verts.tolist(), [], faces.tolist())
        obj = bpy.data.objects.new(name, mesh)
        scene.collection.objects.link(obj)
        obj.location = loc
        mats = dict.fromkeys(source.materials)
        for i, ref in enumerate(mats):
            mesh.materials.append(get_material(ref))
            mats[ref] = i
        indices = np.asarray([mats[ref] for ref in source.materials], dtype=np.int32)
        mesh.polygons.foreach_set("material_index", indices)
        uv = mesh.uv_layers.new(name="Java UV")
        mapped = source.uv.copy().reshape(-1, 2) / 16.0
        for fi, ref in enumerate(source.materials):
            lbl = ref.rsplit("/", 1)[-1]
            if lbl in ANIMATED:
                mapped[fi * 4 : fi * 4 + 4, 1] = 1.0 - mapped[fi * 4 : fi * 4 + 4, 1] / 4.0
            else:
                mapped[fi * 4 : fi * 4 + 4, 1] = 1.0 - mapped[fi * 4 : fi * 4 + 4, 1]
        mapped = mapped.reshape(-1, 4, 2)[:, ::-1, :].reshape(-1, 2)
        uv.uv.foreach_set("vector", mapped.ravel())
        mesh.update()
        return obj

    def aim(loc, target, ortho=None, lens=36):
        cam.location = loc
        cam.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
        if ortho is not None:
            cam_data.type = "ORTHO"
            cam_data.ortho_scale = ortho
        else:
            cam_data.type = "PERSP"
            cam_data.lens = lens

    player_mesh = human()
    for idx, (key, family, es_name) in enumerate(ITEMS):
        doc = read(ROOT / MANIFEST / f"{key}.json")
        dims = doc["width_depth_height"]
        src = assembly(ROOT, key)
        obj = build_obj(key, src, dims, (0, 0, 0))
        cz = dims[2] * 0.48
        span = max(dims[0], dims[1], dims[2])
        scale = span * 1.48 + 0.35
        dist = span * 2.6 + 2.5

        player_obj = build_obj("PlayerScaleRef", player_mesh, (0.75, 0.75, 1.8), (dims[0] * 0.5 + 0.85, 0.0, 0.0))
        player_obj.hide_render = True

        views = [
            ("1", (0, -dist, cz), (0, 0, cz), scale, False),
            ("2", (0, dist, cz), (0, 0, cz), scale, False),
            ("3", (dist, 0, cz), (0, 0, cz), scale, False),
            ("4", (0, -0.001, dist + dims[2]), (0, 0, cz), max(dims[0], dims[1]) * 1.55 + 0.3, False),
            ("5", (dist * 0.72, -dist * 0.72, cz + dist * 0.58), (0, 0, cz), scale * 1.12, False),
            ("6", (dims[0] * 0.3 + 0.25, -max(2.6, span * 1.65), 1.62), (0.25, 0.0, max(0.85, cz)), None, True),
        ]
        for vid, loc, tgt, ortho, show_p in views:
            player_obj.hide_render = not show_p
            aim(loc, tgt, ortho=ortho)
            scene.render.filepath = str(RAW_DIR / f"{key}_{vid}.png")
            bpy.ops.render.render(write_still=True)

        bpy.data.objects.remove(obj, do_unlink=True)
        bpy.data.objects.remove(player_obj, do_unlink=True)
        print(f"[{idx+1:02d}/{len(ITEMS)}] Rendered 6 views for {key}", flush=True)

    # Save editable .blend catalog with all 30 models laid out
    for i, (key, family, es_name) in enumerate(ITEMS):
        doc = read(ROOT / MANIFEST / f"{key}.json")
        src = assembly(ROOT, key)
        r, c = divmod(i, 6)
        build_obj(key, src, doc["width_depth_height"], ((c - 2.5) * 4.5, r * 4.5, 0))
    BLEND_OUT.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_OUT))
    print(f"Saved editable .blend: {BLEND_OUT}", flush=True)


if __name__ == "__main__":
    if "--stitch" in sys.argv:
        stitch_all()
    else:
        render_in_blender()
