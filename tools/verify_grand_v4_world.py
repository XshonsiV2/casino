"""Compare the two V4 QA venues with their templates after the disposable world saves."""

from argparse import ArgumentParser
from functools import lru_cache
from io import BytesIO
import json
from pathlib import Path
import struct
import zlib

from grand_v3_mesh import ROOT, nbt_building
from grand_v3_nbt import COMPOUND, Reader

VENUES = {
    "salon_royale": (110, -60, 0),
    "grand_royale_palace": (210, -60, 0),
}


@lru_cache(maxsize=128)
def chunk(region, x, z):
    path = region / f"r.{x // 32}.{z // 32}.mca"
    slot = (x % 32 + 32 * (z % 32)) * 4
    with path.open("rb") as handle:
        handle.seek(slot)
        location = handle.read(4)
        sector = int.from_bytes(location[:3], "big")
        if sector < 2:
            raise ValueError(f"unsaved chunk at {x}, {z}")
        handle.seek(sector * 4096)
        size, codec = struct.unpack(">IB", handle.read(5))
        if codec != 2 or size > location[3] * 4096 - 4:
            raise ValueError(f"unexpected region record at {x}, {z}")
        payload = zlib.decompress(handle.read(size - 1))
    reader = Reader(BytesIO(payload))
    assert reader.number(">B") == COMPOUND
    reader.string()
    data = reader.value(COMPOUND, 0)
    assert data["DataVersion"] == 3955
    assert (data["xPos"], data["zPos"]) == (x, z)
    return {section["Y"]: section["block_states"] for section in data["sections"] if "block_states" in section}


def state_at(region, x, y, z):
    state = chunk(region, x // 16, z // 16).get(y // 16)
    if not state:
        return {"Name": "minecraft:air"}
    palette = state["palette"]
    if len(palette) == 1:
        return palette[0]
    bits = max(4, (len(palette) - 1).bit_length())
    per_long = 64 // bits
    offset = (y % 16) * 256 + (z % 16) * 16 + x % 16
    return palette[(state["data"][offset // per_long] >> ((offset % per_long) * bits)) & ((1 << bits) - 1)]


def compare(region, key, origin):
    descriptor, expected = nbt_building(ROOT, key)
    differences = []
    mod_blocks = 0
    for local, block in expected.items():
        coords = tuple(v + o for v, o in zip(local, origin))
        saved = state_at(region, *coords)
        if block["Name"].startswith("cobbleroyale:"):
            mod_blocks += 1
        # Templates may omit default vanilla properties that the saved chunk has filled in.
        if saved["Name"] != block["Name"] or any(
            saved.get("Properties", {}).get(name) != value for name, value in block.get("Properties", {}).items()
        ):
            differences.append({"position": coords, "expected": block, "saved": saved})
    return {"template_blocks": len(expected), "registered_parts": mod_blocks,
            "anchors": len(descriptor["placements"]), "differences": differences}


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("world", type=Path)
    parser.add_argument("report", type=Path)
    args = parser.parse_args()
    region = args.world / "region"
    report = {key: compare(region, key, origin) for key, origin in VENUES.items()}
    args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    for key, result in report.items():
        print(f"{key}: {result['template_blocks']:,} blocks, {len(result['differences'])} differences")
    if any(result["differences"] for result in report.values()):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
