"""Generate A/B inspection renders from the V3.3 and V4 runtime assets."""

from argparse import ArgumentParser
from pathlib import Path

import numpy as np
from PIL import Image

import grand_v3_render as renderer
import grand_v33_evidence as sheets
from grand_v3_mesh import MANIFEST, ROOT, Mesh, assembly, block_model, building_mesh, read, rotation, sample

renderer.TINT.update({
    "waxed_weathered_cut_copper": "318083",
    "orange_stained_glass": "d3985b",
    "purple_stained_glass": "8b78a6",
})
BUILDINGS = {
    "grand_royale_palace": (9, 20),
    "salon_royale": (8, 19),
}


def silhouette(baseline, key, output):
    pair = [(root, assembly(root, key)) for root in (baseline, ROOT)]
    framing = Mesh.join(mesh for _, mesh in pair)
    tile = (255, 196)
    board, draw = sheets.board(key, "Misma cámara y material neutro · Identidad por volumen", 2, 4, tile)
    for i, view in enumerate((0, 2, 4, 6)):
        name, look, right = sheets.VIEWS[view]
        for j, (root, mesh) in enumerate(pair):
            art = renderer.viewport(root, mesh, (tile[0], tile[1] - 18), look, right, framing, monochrome=True)
            sheets.panel(board, draw, (i % 2) * 2 + j, i // 2, tile, f"{name} · {'AB'[j]}", art)
    renderer.save(board, output / "siluetas" / f"{key}.webp")


def buildings(baseline, key, levels, output):
    views = (
        ("Acceso", (-.75, .57, -1), None),
        ("Norte", (0, 0, -1), None),
        ("Este", (1, 0, 0), None),
        ("Sur", (0, 0, 1), None),
        ("Oeste", (-1, 0, 0), None),
        ("Cubierta", (0, 1, 0), (1, 0, 0)),
        ("Planta baja", (-.82, 1.42, -1), None),
        ("Galería", (.8, 1.42, -1), None),
    )
    tile = (410, 258)
    board, draw = sheets.board(key, "Segmentos NBT activos · Paleta vanilla aproximada", 4, 4, tile)
    roots = (baseline, ROOT)
    shells = [building_mesh(root, key)[1] for root in roots]
    for i, (name, look, right) in enumerate(views):
        meshes = [building_mesh(root, key, levels[i-6])[1] for root in roots] if i >= 6 else shells
        framing = Mesh.join(meshes)
        for j, root in enumerate(roots):
            art = renderer.viewport(root, meshes[j], (tile[0], tile[1] - 18), look, right, framing)
            sheets.panel(board, draw, (i % 2) * 2 + j, i // 2, tile, f"{name} · {'AB'[j]}", art)
    renderer.save(board, output / "buildings" / f"{key}.webp")
    renderer.plan(key, (1, 10 if key == "grand_royale_palace" else 9))


def catalogue(keys, output):
    tile = (282, 200)
    image, draw = sheets.board("Cobble Royale V4", "31 ensamblajes · Mallas Java de la rama V4", 8, 4, tile)
    for i, key in enumerate(keys):
        with Image.open(output / "studio" / f"{key}.webp") as art:
            art = art.convert("RGBA")
            art.thumbnail((tile[0], tile[1] - 18), Image.Resampling.LANCZOS)
            sheets.panel(image, draw, i % 4, i // 4, tile, key.replace("_", " "), art)
    renderer.save(image, output / "studio" / "collection.webp")


def motion_groups(output):
    """Show each isolated motion group at its source position and one authored key pose."""
    tracks = [
        (manifest.stem, name, data)
        for manifest in sorted((ROOT / MANIFEST).glob("*.json"))
        for name, data in read(manifest)["motion"].items()
    ]
    for start in range(0, len(tracks), 20):
        batch = tracks[start:start + 20]
        tile = (168, 116)
        board, draw = sheets.board(
            f"Grupos de movimiento {start + 1}–{start + len(batch)}",
            "Mallas exportadas aisladas · Reposo y keyframe/pose de estudio",
            (len(batch) + 2) // 3, 6, tile,
        )
        for i, (key, name, data) in enumerate(batch):
            pieces = Mesh.join(
                block_model(ROOT, part["model"]).transformed(offset=np.asarray(part["xyz"]) * 16)
                for part in data["pieces"]
            )
            # Select the largest authored deviation to make small moving parts legible.
            candidates = [point[0] for point in data["keyframes"]]
            candidates += [point[0] for point in data.get("translation_keyframes", ())]
            t = max(candidates, key=lambda x: (
                np.linalg.norm(sample(data["keyframes"], x)) +
                np.linalg.norm(sample(data.get("translation_keyframes", ()), x))
            ), default=0.0)
            primary = sample(data["keyframes"], t)
            if data["channel"] == "position":
                turn, shift = np.zeros(3), primary
            else:
                turn, shift = primary, sample(data.get("translation_keyframes", ()), t)
            pose = pieces.transformed(rotation(*turn), data["pivot_xyz_voxels"], shift)
            frame = Mesh.join((pieces, pose))
            for j, mesh in enumerate((pieces, pose)):
                art = renderer.viewport(ROOT, mesh, (tile[0], tile[1]-18), (-1, .75, -1), framing=frame)
                title = f"{key.replace('_', ' ')} · {name}" if j == 0 else f"t = {t:g}"
                sheets.panel(board, draw, (i % 3)*2+j, i // 3, tile, title, art)
        renderer.save(board, output / "motion" / f"grupos-{start // 20 + 1}.webp")


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--section", choices=("models", "structures", "poses", "all"), default="all")
    args = parser.parse_args()
    baseline, output = args.baseline.resolve(), args.output.resolve()
    sheets.OUT = output
    renderer.OUT = output / "motion"
    if args.section in ("all", "models"):
        keys = [path.stem for path in sorted((ROOT / MANIFEST).glob("*.json"))]
        for key in keys:
            sheets.model_pair(baseline, key)
            silhouette(baseline, key, output)
            print(f"Modelo · {key}", flush=True)
        catalogue(keys, output)
    if args.section in ("all", "structures"):
        for key, levels in BUILDINGS.items():
            buildings(baseline, key, levels, output)
            print(f"Edificio · {key}", flush=True)
    if args.section in ("all", "poses"):
        renderer.poses()
        motion_groups(output)


if __name__ == "__main__":
    main()
