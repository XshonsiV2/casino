"""Read exported Grand Java models and NBT for offline inspection."""

from dataclasses import dataclass
from functools import lru_cache
from itertools import product
from pathlib import Path
import json
import math

import numpy as np

from grand_v3_nbt import unpack_file

ROOT = Path(__file__).resolve().parents[1]
ASSET = Path("src/main/resources/assets/cobbleroyale")
MANIFEST = Path("src/main/resources/data/cobbleroyale/grand_v3/manifests")
MATERIAL = "cobbleroyale:block/grand_v3/materials/"
SIDES = ("north", "south", "west", "east", "up", "down")
OFFSETS = dict(zip(SIDES, ((0,0,-1), (0,0,1), (-1,0,0), (1,0,0), (0,1,0), (0,-1,0))))
DIRECTIONS = {"north": 0, "east": -90, "south": 180, "west": 90}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def face_vertices(lo, hi, side):
    x0,y0,z0 = lo
    x1,y1,z1 = hi
    return {
        "north": ((x1,y1,z0), (x0,y1,z0), (x0,y0,z0), (x1,y0,z0)),
        "south": ((x0,y1,z1), (x1,y1,z1), (x1,y0,z1), (x0,y0,z1)),
        "west": ((x0,y1,z0), (x0,y1,z1), (x0,y0,z1), (x0,y0,z0)),
        "east": ((x1,y1,z1), (x1,y1,z0), (x1,y0,z0), (x1,y0,z1)),
        "up": ((x0,y1,z0), (x1,y1,z0), (x1,y1,z1), (x0,y1,z1)),
        "down": ((x0,y0,z1), (x1,y0,z1), (x1,y0,z0), (x0,y0,z0)),
    }[side]


def rotation(rx=0, ry=0, rz=0):
    a,b,c = np.radians((rx,ry,rz))
    sx,sy,sz = np.sin((a,b,c))
    cx,cy,cz = np.cos((a,b,c))
    x = np.array(((1,0,0),(0,cx,-sx),(0,sx,cx)))
    y = np.array(((cy,0,sy),(0,1,0),(-sy,0,cy)))
    z = np.array(((cz,-sz,0),(sz,cz,0),(0,0,1)))
    return (y @ x @ z).astype(np.float32)


@dataclass(frozen=True)
class Mesh:
    positions: np.ndarray
    uv: np.ndarray
    materials: tuple
    shaded: np.ndarray

    def transformed(self, turn=None, pivot=(0,0,0), offset=(0,0,0)):
        positions = self.positions
        if turn is not None:
            p = np.asarray(pivot, dtype=np.float32)
            positions = (positions - p) @ turn.T + p
        return Mesh(positions + np.asarray(offset, dtype=np.float32), self.uv, self.materials, self.shaded)

    @classmethod
    def from_faces(cls, faces):
        if not faces:
            return cls(np.empty((0,4,3),np.float32), np.empty((0,4,2),np.float32), (), np.empty(0,bool))
        positions, uv, materials, shaded = zip(*faces)
        return cls(np.asarray(positions, dtype=np.float32), np.asarray(uv, dtype=np.float32),
                   materials, np.asarray(shaded, dtype=bool))

    @classmethod
    def join(cls, meshes):
        meshes = [mesh for mesh in meshes if mesh.materials]
        if not meshes:
            return cls.from_faces([])
        return cls(np.concatenate([m.positions for m in meshes]),
                   np.concatenate([m.uv for m in meshes]),
                   tuple(mat for m in meshes for mat in m.materials),
                   np.concatenate([m.shaded for m in meshes]))


def rectangle_uv(rect):
    u0,v0,u1,v1 = rect
    return ((u0,v0), (u1,v0), (u1,v1), (u0,v1))


def box_faces(lo, hi, material, only=SIDES):
    return [(face_vertices(lo, hi, side), rectangle_uv((0,0,16,16)), material, True) for side in only]


@lru_cache(maxsize=None)
def block_model(root, resource):
    namespace, name = resource.split(":")
    assert namespace == "cobbleroyale", resource
    model = read(root / ASSET / "models" / f"{name}.json")
    faces = []
    for item in model["elements"]:
        for side, face in item["faces"].items():
            coords = rectangle_uv(face["uv"])
            if face.get("rotation", 0):
                steps = face["rotation"]//90
                coords = coords[steps:]+coords[:steps]
            faces.append((face_vertices(item["from"], item["to"], side), coords,
                         model["textures"][face["texture"].removeprefix("#")], item.get("shade",True)))
    return Mesh.from_faces(faces)


def sample(keys, t):
    if not keys:
        return np.zeros(3)
    points = np.array(keys)
    return np.array([np.interp(t, points[:,0], points[:,axis]) for axis in (1,2,3)])


def pose_frame(key, bone, track, scenario, variant):
    turn, offset = np.zeros(3), np.zeros(3)
    if scenario == "baseline":
        return (turn, offset) if track["neutral_preview"] else None
    if bone == "revealed_gem":
        return None
    if bone.startswith("counter_group_"):
        if scenario == "result" and key == "fan_tan":
            idx = int(bone.rsplit("_", 1)[1])
            if isinstance(variant, int) and idx <= variant:
                return np.zeros(3), sample(track["keyframes"], 1.0)
        return None
    if bone.startswith("die_") or bone in ("ball", "pointer"):
        if scenario == "idle":
            return None
    if bone == "coin":
        turn[1] = 90 if scenario == "idle" else 180*variant
    elif bone == "ball":
        order = 9 if key == "boule" else (38 if key == "american_roulette" else 37)
        turn[1] = -360*variant/order
        offset = rotation(*turn) @ np.array((0,-1.1,2.63))
    elif bone == "pointer":
        turn[2] = 120-120*math.log10(variant/100)
    elif bone == "rocket" and scenario == "result":
        clamped = max(100.0, min(6100.0, float(variant)))
        offset[1] = 26.0 * math.log(clamped / 100.0) / math.log(61.0)
    elif bone.startswith("die_"):
        face = variant[int(bone[-1])-1]
        turn[0] = {3:90,4:-90,6:180}.get(face,0)
        turn[2] = {2:90,5:-90}.get(face,0)
    elif bone == f"lid_{variant}" and scenario == "authored":
        turn = sample(track["keyframes"],1)
    elif scenario == "author_clip":
        primary = sample(track["keyframes"], .55)
        if track["channel"] == "position":
            offset = primary
        else:
            turn = primary
            offset = sample(track.get("translation_keyframes"), .55)
    elif bone == "bowl_cover" and scenario == "result":
        offset = sample(track["keyframes"],1)
    elif scenario == "motion" and bone in ("reel_1", "reel_2", "reel_3", "lever"):
        turn = sample(track["keyframes"],.39)
    return turn, offset


def slot_symbols():
    cells = ((0,2,1),(3,4,0),(2,1,3))
    faces = []
    for reel in range(3):
        x = 20.7-5.4*reel
        for row in range(3):
            y = 28.55-3.18*row
            symbol = cells[reel][row]
            z = 9.84
            positions = face_vertices((x-1.344,y-1.328,z),(x+1.344,y+1.328,z), "north")
            faces.append((positions,rectangle_uv((symbol*3,0,(symbol+1)*3,12)),
                          "cobbleroyale:gui/slot_symbols",True))
    return Mesh.from_faces(faces)


@lru_cache(maxsize=None)
def assembly(root, key, scenario="idle", variant=0):
    doc = read(root / MANIFEST / (key+".json"))
    parts = [block_model(root, p["model"]).transformed(offset=np.asarray(p["xyz"])*16) for p in doc["parts"]]
    for name, track in doc["motion"].items():
        pose = pose_frame(key, name, track, scenario, variant)
        if name == "revealed_gem" and scenario == "authored":
            center = np.asarray(doc["anchors_xyz_voxels"][f"cell_{variant}"])
            pose = (np.zeros(3), center-np.asarray(track["pivot_xyz_voxels"]))
        if pose is None:
            continue
        angle,shift = pose
        moving = Mesh.join(block_model(root, p["model"]).transformed(offset=np.asarray(p["xyz"])*16)
                           for p in track["pieces"])
        parts.append(moving.transformed(rotation(*angle), track["pivot_xyz_voxels"], shift))
    if key == "slots" and scenario == "result":
        parts.append(slot_symbols())
    return Mesh.join(parts)


def human():
    # An original 1.8-block scale reference with standard Minecraft player proportions.
    parts = [
        ((2,21,3),(10,26.25,11),"skin"), ((2,26.25,3),(10,29,11),"hair"),
        ((3.4,24.1,2.96),(4.75,24.8,3.0),"hair"), ((7.25,24.1,2.96),(8.6,24.8,3.0),"hair"),
        ((3,23,10.98),(9,26.25,11.03),"hair"),
        ((2,10,4),(10,21,10),"jacket"), ((0,10,4),(2,21,10),"jacket"),
        ((10,10,4),(12,21,10),"jacket"), ((0,9,4),(2,12,10),"skin"),
        ((10,9,4),(12,12,10),"skin"), ((2.1,0,4),(5.75,10,10),"trousers"),
        ((6.25,0,4),(9.9,10,10),"trousers"),
        ((2.1,0,3.3),(5.75,2,10.03),"hair"), ((6.25,0,3.3),(9.9,2,10.03),"hair"),
    ]
    return Mesh.from_faces([face for lo,hi,mat in parts for face in box_faces(lo,hi,"scale:"+mat)])


def nbt_building(root, key):
    directory = root / "src/main/resources/data/cobbleroyale"
    doc = read(directory / "grand_v3/structures" / (key+".json"))
    cells = {}
    for segment in doc["pieces"]:
        template = unpack_file(directory / "structure" / (segment["template"].split(":")[1]+".nbt"))
        for item in template["blocks"]:
            position = tuple(v+o for v,o in zip(item["pos"],segment["origin"]))
            cells[position] = template["palette"][item["state"]]
    return doc, cells


def vanilla_faces(coord, state, cells):
    name = state["Name"]
    props = state.get("Properties",{})
    lo = np.asarray(coord)*16
    if name.endswith("_stairs"):
        z = 0 if props.get("half") == "top" else 8
        shape = Mesh.from_faces(box_faces((0,8-z,0),(16,16-z,16),name)
                                + box_faces((0,z,8),(16,z+8,16),name))
        shape = shape.transformed(rotation(ry=DIRECTIONS[props.get("facing","south")]-180),
                                  (8,0,8), lo)
        return list(zip(shape.positions,shape.uv,shape.materials,shape.shaded))
    if name.endswith("_wall"):
        return box_faces(lo+(4,0,4),lo+(12,16,12),name)
    if name == "minecraft:chain":
        return box_faces(lo+(7,0,7),lo+(9,16,9),name)
    if name == "minecraft:water":
        return box_faces(lo,lo+(16,14,16),name,("up",))
    visible = []
    for side, direction in OFFSETS.items():
        neighbor = cells.get(tuple(v+d for v,d in zip(coord,direction)), {}).get("Name","")
        if not neighbor.startswith("minecraft:") or neighbor.endswith(("_stairs","_wall",":chain",":water")):
            visible.append(side)
    return box_faces(lo, lo+16,name,visible)


def building_mesh(root, key, cut=None):
    doc,cells = nbt_building(root,key)
    if cut is not None:
        cells = {p:s for p,s in cells.items() if p[1]<cut}
    faces = []
    for p,state in cells.items():
        if state["Name"].startswith("minecraft:"):
            faces.extend(vanilla_faces(p,state,cells))
    kits = []
    for model in doc["placements"]:
        # Furnishings use the exact part registry and orientation present in the template.
        state = cells.get(tuple(model["root"]),{})
        if not state.get("Name","").startswith("cobbleroyale:"):
            continue
        key = model["id"]
        source = read(root / MANIFEST / (key+".json"))
        root_local = np.asarray(source["root_xyz"])*16
        yaw = rotation(ry=DIRECTIONS[model["facing"]])
        offset = np.asarray(model["root"])*16 - root_local
        kit = assembly(root,key).transformed(yaw, root_local+(8,0,8), offset)
        if cut is not None:
            mask = kit.positions[:, :, 1].max(axis=1) <= cut*16
            kit = Mesh(kit.positions[mask],kit.uv[mask],
                       tuple(mat for mat,keep in zip(kit.materials,mask) if keep), kit.shaded[mask])
        kits.append(kit)
    return doc, Mesh.join([Mesh.from_faces(faces), *kits])
