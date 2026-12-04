"""Measure the same runtime assets on both sides of the V3.3 to V4 comparison."""

from argparse import ArgumentParser
from hashlib import sha256
import json
from pathlib import Path

import numpy as np

from grand_v3_mesh import MANIFEST, ROOT, assembly, nbt_building
from verify_grand_v33 import STRUCTURES, costs, read

QUAD_FIELDS = ("static_quads", "motion_quads", "item_quads")
BUILDING_KEYS = ("grand_royale_palace", "salon_royale")


def totals(records):
    unique = {}
    for record in records:
        unique.update(record["texture_sizes"])
    return {
        **{field: sum(record[field] for record in records) for field in QUAD_FIELDS},
        "quads": sum(record[field] for record in records for field in QUAD_FIELDS),
        "unique_texture_count": len(unique),
        "estimated_rgba_bytes": sum(w*h*4 for w, h in unique.values()),
        "authored_cuboids": sum(record["authored_cuboids"] for record in records),
        "motion_groups": sum(record["motion_groups"] for record in records),
    }


def measure(baseline):
    result = {"baseline": "47e423dc45539ba66da555a11afaac1dbcaa0e2c", "models": {}, "buildings": {}}
    old_assets, new_assets = [], []
    for file in sorted((baseline / MANIFEST).glob("*.json")):
        key, contract = file.stem, read(file)
        assert read(ROOT / MANIFEST / file.name) == contract, key
        old = costs(baseline, contract)
        new = costs(ROOT, contract)
        # Compare exported cuboid faces independently of all material and UV changes.
        assert not np.array_equal(assembly(baseline, key).positions, assembly(ROOT, key).positions), key
        old_assets.append(old)
        new_assets.append(new)
        result["models"][key] = {
            "source": contract["source"],
            "assembly_manifest": str(MANIFEST / file.name),
            "baseline": old,
            "candidate": new,
            "quad_delta_pct": round(100 * (sum(new[k] for k in QUAD_FIELDS) /
                                           sum(old[k] for k in QUAD_FIELDS) - 1), 2),
        }
    for key in BUILDING_KEYS:
        old, old_cells = nbt_building(baseline, key)
        new, new_cells = nbt_building(ROOT, key)
        for field in ("size_xyz", "entry", "data_version", "placements", "inventory", "routes"):
            assert old[field] == new[field], (key, field)
        old_mod_cells = {p: state for p, state in old_cells.items() if state["Name"].startswith("cobbleroyale:")}
        new_mod_cells = {p: state for p, state in new_cells.items() if state["Name"].startswith("cobbleroyale:")}
        assert old_mod_cells == new_mod_cells, key
        routes = new["routes"]["checked_walkable_cells"]
        result["buildings"][key] = {
            "manifest": str(STRUCTURES / (key + ".json")),
            "anchors": len(new["placements"]),
            "segments": len(new["pieces"]),
            "unchanged_mod_blocks": len(new_mod_cells),
            "reachable_cells": routes,
            "baseline_blocks": len(old_cells),
            "candidate_blocks": len(new_cells),
        }
    result["totals"] = {"baseline": totals(old_assets), "candidate": totals(new_assets)}
    assert len(result["models"]) == 31
    assert result["totals"]["candidate"]["quads"] <= result["totals"]["baseline"]["quads"]
    return result


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--jar", type=Path)
    args = parser.parse_args()
    result = measure(args.baseline.resolve())
    if args.jar:
        jar = args.jar.read_bytes()
        result["jar"] = {"name": args.jar.name, "bytes": len(jar), "sha256": sha256(jar).hexdigest()}
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result["totals"], indent=2))
    print("V4: 31 distinct exported geometries, all 31 contracts identical, both NBT route contracts identical.")


if __name__ == "__main__":
    main()
