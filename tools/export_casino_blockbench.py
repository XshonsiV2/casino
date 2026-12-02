"""Export the original casino block geometry as self-contained Blockbench projects."""

from argparse import ArgumentParser
from base64 import b64encode
import json
from pathlib import Path
import re
import struct
from uuid import NAMESPACE_URL, uuid5

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/cobbleroyale"
DIRECTIONS = ("down", "up", "north", "south", "west", "east")
TEXTURE_ID = re.compile(r"cobbleroyale:(block/[a-z0-9_]+)")


def project_uuid(model_name, entry):
    return str(uuid5(NAMESPACE_URL, f"cobbleroyale:block/{model_name}/{entry}"))


def embedded_texture(model_name, texture_id, resource, particle, resolution):
    match = TEXTURE_ID.fullmatch(resource)
    if match is None:
        raise ValueError(f"{model_name}: unsupported texture location {resource!r}")
    path = ASSETS / "textures" / (match[1] + ".png")
    bitmap = path.read_bytes()
    if len(bitmap) < 24 or bitmap[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\x0dIHDR":
        raise ValueError(f"{path}: missing PNG image header")
    width, height = struct.unpack_from(">II", bitmap, 16)
    return {
        "uuid": project_uuid(model_name, f"texture/{texture_id}"),
        "name": path.name,
        "id": texture_id,
        "folder": "block",
        "namespace": "cobbleroyale",
        "width": width,
        "height": height,
        "uv_width": resolution[0],
        "uv_height": resolution[1],
        "particle": particle,
        "internal": True,
        "visible": True,
        "saved": True,
        "source": "data:image/png;base64," + b64encode(bitmap).decode("ascii"),
    }


def blockbench_textures(model_name, source_textures, resolution):
    texture_indices = {}
    textures = []
    particle_resource = source_textures.get("particle")

    for texture_id, resource in source_textures.items():
        if texture_id == "particle":
            continue
        texture_indices[texture_id] = len(textures)
        textures.append(embedded_texture(
            model_name, texture_id, resource, particle_resource == resource, resolution
        ))

    if particle_resource:
        particle_index = next((index for index, texture in enumerate(textures) if texture["particle"]), None)
        if particle_index is None:
            particle_index = len(textures)
            textures.append(embedded_texture(model_name, "particle", particle_resource, True, resolution))
        texture_indices["particle"] = particle_index
    return textures, texture_indices


def blockbench_cube(model_name, index, source, texture_indices, resolution):
    faces = {}
    for direction in DIRECTIONS:
        face = source["faces"].get(direction)
        if face is None:
            faces[direction] = {"uv": [0, 0, 0, 0], "texture": None}
            continue
        face_texture = face["texture"]
        if not face_texture.startswith("#") or face_texture[1:] not in texture_indices:
            raise ValueError(f"{model_name}: unresolved face texture {face_texture!r}")
        if "uv" not in face:
            raise ValueError(f"{model_name}: element {index + 1} {direction} face needs explicit UV")
        faces[direction] = {
            "uv": [point * resolution[axis % 2] / 16 for axis, point in enumerate(face["uv"])],
            "texture": texture_indices[face_texture[1:]],
        }
        for key in ("rotation", "cullface"):
            if key in face:
                faces[direction][key] = face[key]
        if "tintindex" in face:
            faces[direction]["tint"] = face["tintindex"]

    cube = {
        "uuid": project_uuid(model_name, f"element/{index}"),
        "type": "cube",
        "name": source.get("name", f"Part {index + 1:02d}"),
        "from": source["from"],
        "to": source["to"],
        "origin": [0, 0, 0],
        "autouv": 0,
        "faces": faces,
    }
    for key in ("shade", "light_emission"):
        if key in source:
            cube[key] = source[key]
    if "rotation" in source:
        rotation = source["rotation"]
        axis = rotation["axis"]
        cube["origin"] = rotation["origin"]
        cube["rotation_axis"] = axis
        cube["rotation"] = [rotation["angle"] if coordinate == axis else 0 for coordinate in "xyz"]
        cube["rescale"] = rotation.get("rescale", False)
    return cube


def blockbench_project(model_path):
    name = model_path.stem
    source = json.loads(model_path.read_text(encoding="utf-8"))
    resolution = source.get("texture_size", [16, 16])
    textures, texture_indices = blockbench_textures(name, source["textures"], resolution)
    elements = [
        blockbench_cube(name, index, element, texture_indices, resolution)
        for index, element in enumerate(source["elements"])
    ]
    return {
        "meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False},
        "name": name,
        "java_block_version": "1.21.1",
        "parent": source["parent"],
        "ambientocclusion": source.get("ambientocclusion", True),
        "resolution": {"width": resolution[0], "height": resolution[1]},
        "elements": elements,
        "outliner": [cube["uuid"] for cube in elements],
        "textures": textures,
        **({"display": source["display"]} if "display" in source else {}),
    }


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("output_directory", type=Path, help="Directory to write the editable .bbmodel projects")
    args = parser.parse_args()
    args.output_directory.mkdir(parents=True, exist_ok=True)
    for model in sorted((ASSETS / "models/block").glob("*.json")):
        project = blockbench_project(model)
        target = args.output_directory / (model.stem + ".bbmodel")
        target.write_text(json.dumps(project, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(target)


if __name__ == "__main__":
    main()
