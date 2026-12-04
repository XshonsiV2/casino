"""Compare V3.3 exports with the approved V3.2 checkout and report per-asset costs."""

from argparse import ArgumentParser
from hashlib import sha256
from pathlib import Path
import json

from PIL import Image

from grand_v3_mesh import ASSET, MANIFEST, ROOT
from verify_grand_v31 import compare_contract, pockets


ART = ROOT / "art/cobblemon_v33"
STRUCTURES = Path("src/main/resources/data/cobbleroyale/grand_v3/structures")


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def costs(root, manifest):
    def mesh(resource):
        return root / ASSET / "models" / (resource.split(":", 1)[-1]+".json")

    def inspect(paths):
        quads = 0
        for path in paths:
            doc = read(path)
            quads += sum(len(el["faces"]) for el in doc["elements"])
            texture_refs.update(doc["textures"].values())
        return quads

    texture_refs = set()
    item_name = manifest["item_id"].split(":")[1]
    counts = {
        "static_quads": inspect(mesh(part["model"]) for part in manifest["parts"]),
        "motion_quads": inspect(mesh(part["model"]) for motion in manifest["motion"].values()
                                for part in motion["pieces"]),
        "item_quads": inspect([mesh("item/"+item_name)]),
        "authored_cuboids": len(read(root/manifest["source"])["elements"]),
        "motion_groups": len(manifest["motion"]),
    }
    sizes = {}
    for ref in sorted(texture_refs):
        png = root / ASSET / "textures" / (ref.split(":", 1)[-1]+".png")
        with Image.open(png) as texture:
            sizes[ref] = texture.size
    counts["texture_sizes"] = sizes
    counts["estimated_rgba_bytes"] = sum(w*h*4 for w,h in sizes.values())
    return counts


def verify_buildings(baseline):
    for key, dimensions, segments, anchors in (
        ("grand_royale_palace", [96, 28, 96], 9, 180), ("salon_royale", [48, 23, 56], 4, 69),
    ):
        old, new = [read(root/STRUCTURES/(key+".json")) for root in (baseline, ROOT)]
        for name in ("size_xyz", "data_version", "entry", "placements", "inventory"):
            assert old[name] == new[name], (key, name)
        assert new["size_xyz"] == dimensions and new["data_version"] == 3955
        assert len(new["pieces"]) == segments and len(new["placements"]) == anchors
        assert new["import"] is None
        for old_seg, new_seg in zip(old["pieces"], new["pieces"], strict=True):
            assert all(old_seg[k] == new_seg[k] for k in ("template", "origin", "size"))
            assert old_seg["sha256"] != new_seg["sha256"], new_seg["template"]
        print(f"{key}: {anchors} unchanged anchors, {segments} new segments, "
              f'{new["routes"]["checked_walkable_cells"]:,} reachable cells')


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    baseline = args.baseline.resolve()
    compare_contract(baseline)
    pockets()
    verify_buildings(baseline)
    frozen = read(ART/"baseline/manifest.json")["assets"]
    reports = {}
    for key, record in frozen.items():
        base_path = baseline/MANIFEST/(key+".json")
        new_path = ROOT/MANIFEST/(key+".json")
        assert sha256(base_path.read_bytes()).hexdigest() == record["sha256"], key
        doc = read(new_path)
        assert doc == record["contract"], key
        old, new = costs(baseline, read(base_path)), costs(ROOT, doc)
        old_quads, new_quads = [sum(counts[k] for k in ("static_quads", "motion_quads", "item_quads"))
                                for counts in (old, new)]
        quad_change = round((new_quads/old_quads - 1)*100, 2)
        texture_change = round((new["estimated_rgba_bytes"]/old["estimated_rgba_bytes"] - 1)*100, 2)
        reports[key] = {
            "baseline": old, "regional": new, "quad_change_percent": quad_change,
            "texture_change_percent": texture_change, "block_id": doc["block_id"],
            "source": doc["source"], "assembly_manifest": str(MANIFEST/(key+".json")),
            "reference_and_review": "art/cobblemon_v33/qa/asset-matrix.csv",
            "comparison": f"art/cobblemon_v33/before_after/{key}.webp",
            "regional_art_license": "MIT",
        }
        if quad_change > 20 or texture_change > 20:
            print(f"{key}: quads {quad_change:+.2f}%, texture memory estimate {texture_change:+.2f}%")
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(reports, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    print(f"{len(reports)} export contracts match the approved V3.2 baseline exactly.")


if __name__ == "__main__":
    main()
