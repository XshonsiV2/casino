"""Render V3.2 and V3.3 exported Java models and NBT with shared orthographic framing."""

from argparse import ArgumentParser
from pathlib import Path

from PIL import Image, ImageDraw

from grand_v3_mesh import MANIFEST, Mesh, ROOT, assembly, building_mesh
from grand_v3_render import TINT, font, save, viewport

OUT = ROOT / "art/cobblemon_v33"
BACKGROUND = "#1a2832"
EDGE = "#354d59"
INK = "#e8e1d5"
VIEWS = (
    ("Front three-quarter", (-1, 0.8, -1), None),
    ("Rear three-quarter", (1, 0.8, 1), None),
    ("Front", (0, 0, -1), None),
    ("Back", (0, 0, 1), None),
    ("West", (-1, 0, 0), None),
    ("East", (1, 0, 0), None),
    ("Overhead", (0, 1, 0), (1, 0, 0)),
    ("Low approach", (-0.08, 0.18, -1), None),
)
TINT.update({
    "waxed_oxidized_cut_copper": "548d7e", "pearlescent_froglight": "eee1ef",
    "red_concrete": "a74449", "cyan_concrete": "43848d", "cyan_stained_glass": "55909a",
    "light_blue_stained_glass": "698f9f", "spruce_planks": "755437", "calcite": "e2ded5",
    "gray_terracotta": "5f5555", "purple_terracotta": "775f78", "brown_terracotta": "7a584b",
})


def board(title, subtitle, rows, columns, tile):
    width, height = tile
    image = Image.new("RGB", (columns*(width+8)+8, 65+rows*(height+8)+8), BACKGROUND)
    draw = ImageDraw.Draw(image)
    draw.text((12, 8), title, font=font(24, "strong"), fill=INK)
    draw.text((13, 41), subtitle, font=font(12), fill="#a4beca")
    return image, draw


def panel(image, draw, column, row, tile, label, render):
    width, height = tile
    x, y = 8+column*(width+8), 65+row*(height+8)
    draw.rectangle((x, y, x+width-1, y+height-1), outline=EDGE)
    image.paste(render, (x, y+16), render)
    draw.text((x+8, y+5), label, font=font(11, "strong"), fill=INK)


def model_pair(baseline, key):
    meshes = (assembly(baseline, key), assembly(ROOT, key))
    framing = Mesh.join(meshes)
    tile = (300, 240)
    studio = []
    blind = {name: [] for name in ("A", "B")}
    for view, look, right in VIEWS:
        for side, root, mesh in zip(("A", "B"), (baseline, ROOT), meshes):
            render = viewport(root, mesh, (tile[0], tile[1]-18), look, right, framing)
            blind[side].append(render)
        studio.append(view)
    pair, draw = board(key, "Exported Minecraft Java meshes · shared camera, scale and pixel textures", 4, 4, tile)
    for index, name in enumerate(studio):
        for side, column in (("A", 0), ("B", 1)):
            panel(pair, draw, index % 2 * 2 + column, index // 2, tile,
                  name + " · " + side, blind[side][index])
    save(pair, OUT/"before_after"/(key+".webp"))
    clean = Image.new("RGB", tile, BACKGROUND)
    clean.paste(blind["B"][0], (0, 8), blind["B"][0])
    save(clean, OUT/"studio"/(key+".webp"))


def building_pair(baseline, key, interior_levels):
    tile = (425, 270)
    sheet, draw = board(key, "A/B from active structure NBT · orthographic shell and cutaways", 4, 2, tile)
    for row, (cut, focus, look) in enumerate((
        (None, "Arrival", (-.75, .58, -1)), (None, "Rear and roof", (.65, .75, 1)),
        (interior_levels[0], "Ground floor cutaway", (-.82, 1.42, -1)),
        (interior_levels[1], "Gallery cutaway", (.8, 1.42, -1)),
    )):
        meshes = [building_mesh(root, key, cut)[1] for root in (baseline, ROOT)]
        framing = Mesh.join(meshes)
        for col, (root, mesh) in enumerate(zip((baseline, ROOT), meshes)):
            render = viewport(root, mesh, (tile[0], tile[1]-18), look, framing=framing)
            panel(sheet, draw, col, row, tile, focus+" · "+"AB"[col], render)
    save(sheet, OUT/"buildings"/(key+".webp"))


def collection():
    root = OUT / "studio"
    gallery = root / "collection.webp"
    images = [root / (manifest.stem + ".webp") for manifest in sorted((ROOT/MANIFEST).glob("*.json"))]
    columns = 4
    rows = (len(images) + columns - 1) // columns
    sheet = Image.new("RGB", (1200, rows*198+46), BACKGROUND)
    draw = ImageDraw.Draw(sheet)
    draw.text((14, 12), "Cobble Royale V3.3 · Regional collection", fill=INK, font=font(21, "strong"))
    for index, path in enumerate(images):
        row, column = divmod(index, columns)
        x, y = column*300, row*198+45
        with Image.open(path) as preview:
            preview.thumbnail((289, 172))
            sheet.paste(preview, (x+(300-preview.width)//2, y))
        draw.text((x+13, y+176), path.stem.replace("_", " "), fill="#bbccd2")
    save(sheet, gallery)


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("--buildings", action="store_true")
    parser.add_argument("--model", action="append")
    parser.add_argument("--poses", action="store_true", help="Render the inspection poses instead of model pairs")
    args = parser.parse_args()
    old = args.baseline.resolve()
    if args.poses:
        import grand_v3_render as renderer
        renderer.OUT = OUT / "motion"
        renderer.poses()
    elif args.buildings:
        building_pair(old, "grand_royale_palace", (9, 20))
        building_pair(old, "salon_royale", (8, 19))
    else:
        for key in args.model or sorted(p.stem for p in (ROOT/MANIFEST).glob("*.json")):
            model_pair(old, key)
            print(key, flush=True)
        if not args.model:
            collection()


if __name__ == "__main__":
    main()
