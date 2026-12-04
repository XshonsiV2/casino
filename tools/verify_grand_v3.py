"""Verify the exported Grand V3 assets and staged structure templates without Minecraft."""

from argparse import ArgumentParser
from collections import Counter
from functools import lru_cache
from hashlib import sha256
from math import isfinite
from pathlib import Path
import json
import re
import struct
from zipfile import ZipFile

from grand_v3_nbt import parse_state, unpack_file

ROOT=Path(__file__).resolve().parents[1]
ART=ROOT/"art/grand_v3"
ASSETS=ROOT/"src/main/resources/assets/cobbleroyale"
ROTATIONS={"north":0,"east":90,"south":180,"west":270}
SIDES={"up","down","north","east","west","south"}
DIMS={
    "slots":(2,2,3),"blackjack":(5,3,2),"poker":(7,4,2),
    "european_roulette":(7,3,2),"american_roulette":(7,3,2),
    "coin_flip":(4,3,4),"hilo":(4,3,2),"chuck_a_luck":(5,3,4),"red_dog":(5,3,2),
    "fan_tan":(5,3,2),"andar_bahar":(6,3,2),"boule":(6,5,3),"stud":(6,3,2),
    "mines":(5,5,2),"limbo":(5,3,4),"crash":(7,4,5),"omaha":(7,4,2),
}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def sha(path):
    return sha256(path.read_bytes()).hexdigest()


def location(ref,kind,extension):
    namespace,location=ref.split(":",1)
    assert namespace=="cobbleroyale" and re.fullmatch(r"[a-z0-9_/]+",location),ref
    return ASSETS/kind/(location+extension)


@lru_cache
def png(path):
    data=path.read_bytes()
    assert len(data)>40 and data.startswith(b"\x89PNG\r\n\x1a\n") and data[12:16]==b"IHDR",path
    assert data[-12:]==b"\x00\x00\x00\x00IEND\xaeB`\x82",path
    w,h=struct.unpack_from(">II",data,16)
    assert 0<w<=256 and 0<h<=256,path
    return w,h


def shape(box,context):
    low,high=box
    assert len(low)==len(high)==3,context
    assert all(isfinite(a) and isfinite(b) and 0<=a<b<=16 for a,b in zip(low,high)),(context,box)


def model(path,allow_empty=False):
    data=read(path)
    assert data.get("parent")=="minecraft:block/block",path
    textures=data["textures"]
    assert "particle" in textures
    for resource in textures.values():
        png(location(resource,"textures",".png"))
    assert allow_empty or data["elements"],path
    quads=0
    for elem in data["elements"]:
        shape((elem["from"],elem["to"]),path)
        assert elem["faces"] and elem["faces"].keys()<=SIDES,path
        for side,face in elem["faces"].items():
            assert face["texture"].startswith("#") and face["texture"][1:] in textures,(path,side)
            a,b,c,d=face["uv"]
            assert 0<=a<c<=16 and 0<=b<d<=16,(path,elem["name"],side,face["uv"])
            quads+=1
    return quads


def rotation(x,z,degrees):
    return ((x,z),(-z,x),(-x,-z),(z,-x))[degrees//90]


def rotate_offset(offset,angle):
    x,y,z=offset
    a,b=rotation(x,z,angle)
    return [a,y,b]


def root_point(point,root,angle):
    x,y,z=(pos-base*16 for pos,base in zip(point,root))
    a,b=rotation(x-8,z-8,angle)
    return [round(a+8,4),round(y,4),round(b+8,4)]


def bbox(parts):
    return [[f(coords) for coords in zip(*parts)] for f in (min,max)]


def studio(m):
    source=read(ROOT/m["source"])
    assert source["meta"]["model_format"]=="free" and source["elements"],m["source"]
    names={g["uuid"]:g for g in source["groups"]}
    cubes={e["uuid"] for e in source["elements"]}
    assert len(cubes)==len(source["elements"]) and len(names)==len(source["groups"]),m["source"]

    def traverse(tree):
        for node in tree:
            if isinstance(node,str):
                assert node in cubes,(m["source"],node)
                yield node
            else:
                assert node["uuid"] in names,(m["source"],node["uuid"])
                yield from traverse(node["children"])
    assert Counter(traverse(source["outliner"]))==Counter(cubes),m["source"]
    assert {a["name"] for a in source["animations"]}==m["motion"].keys()
    for clip in source["animations"]:
        motion=m["motion"][clip["name"]]
        (group,animator),=clip["animators"].items()
        assert names[group]["origin"]==motion["pivot_xyz_voxels"] and names[group]["name"]==clip["name"]
        points=Counter((f["channel"],f["time"]) for f in animator["keyframes"])
        expected=Counter((motion["channel"],k[0]) for k in motion["keyframes"])
        expected.update(("position",k[0]) for k in motion.get("translation_keyframes",[]))
        assert points==expected,(m["source"],clip["name"])


def verify_assets(manifests):
    assert {k for k,m in manifests.items() if m["class"]=="game"}==DIMS.keys()
    quads=0
    for name,m in manifests.items():
        assert m["schema"]==1 and m["registry_status"]=="pending_shared_contract",name
        width,depth,height=m["width_depth_height"]
        if name in DIMS:
            assert (width,depth,height)==DIMS[name],name
        assert m["item_id"]==m["block_id"],name
        root=m["root_xyz"]
        parts={part["part"]:part for part in m["parts"]}
        cells={tuple(part["xyz"]) for part in parts.values()}
        assert len(cells)==len(parts)==len(m["parts"]),name
        assert len(cells)>1 or name=="royale_table_perch",name
        assert [part["part"] for part in parts.values() if part["role"]=="root"]==[m["root_part"]],name
        assert parts[m["root_part"]]["xyz"]==root,name
        assert bbox(cells)==[[0,0,0],[width-1,height-1,depth-1]],name
        registry=m["block_id"].split(":")[1]
        states=read(ASSETS/"blockstates"/(registry+".json"))["variants"]
        expected_part_states=len(parts)+1 if len(parts)==1 else len(parts)
        assert len(states)==4*expected_part_states,name
        quads+=model(ASSETS/"models/item"/(registry+".json"))
        assert set(m["rotation"])==ROTATIONS.keys()
        for facing,angle in ROTATIONS.items():
            turns=m["rotation"][facing]
            assert turns["model_y"]==angle and len(turns["offsets"])==len(parts)
            assert len(turns["seats"])==len(m["seats"])
            assert turns["anchors"]=={
                key:root_point(pos,root,angle) for key,pos in m["anchors_xyz_voxels"].items()}
            assert turns["pivots"]=={key:root_point(motion["pivot_xyz_voxels"],root,angle)
                                     for key,motion in m["motion"].items()}
            for part in parts.values():
                part_id=part["part"]
                local=part["xyz"]
                assert part_id=="p_"+"_".join(map(str,local)),(name,part_id)
                assert all(0<=a<b for a,b in zip(local,(width,height,depth)))
                assert turns["offsets"][part_id]==rotate_offset([a-b for a,b in zip(local,root)],angle)
                target=states[f"facing={facing},part={part_id}"]
                assert target["model"]==part["model"] and target.get("y",0)==angle,(name,part_id,facing)
            for seat,rotated in zip(m["seats"],turns["seats"]):
                relative=[a-b for a,b in zip(seat["cell"],root)]
                assert rotated["offset"]==rotate_offset(relative,angle),(name,seat)
                assert rotated["mount"]==root_point(seat["mount"],root,angle),(name,seat)
                assert rotated["facing"]==tuple(ROTATIONS)[
                    (tuple(ROTATIONS).index(seat["facing"])+angle//90)%4]
                if name in DIMS:
                    assert tuple(seat["cell"]) not in cells,(name,seat)
        for part in parts.values():
            quads+=model(location(part["model"],"models",".json"),allow_empty=True)
            for volume in part["collision_voxels"]:
                shape(volume,(name,part["part"]))
        for bone,track in m["motion"].items():
            assert track["pieces"] and track["trigger"] and track["binding"],(name,bone)
            assert all(0<=p<=limit*16 for p,limit in zip(track["pivot_xyz_voxels"],(width,height,depth)))
            for frames in (track["keyframes"],track.get("translation_keyframes")):
                if frames:
                    assert frames[0][0]==0 and frames[-1][0]==1
                    assert len({key[0] for key in frames})==len(frames)
                    assert frames==sorted(frames)
            for piece in track["pieces"]:
                assert all(0<=a<b for a,b in zip(piece["xyz"],(width,height,depth)))
                quads+=model(location(piece["model"],"models",".json"),allow_empty=True)
        studio(m)
    for locale in ("en_us","es_es","es_mx"):
        strings=read(ASSETS/"lang"/(locale+".json"))
        assert all(strings[m["language_key"]] for m in manifests.values())
        assert all(strings[f"screen.cobbleroyale.grand.{game}"] for game in DIMS if game not in
                   ("slots","blackjack","poker","american_roulette","european_roulette"))
        assert strings["screen.cobbleroyale.slots.paytable_lines"].count("%s")==1
    assert png(ASSETS/"textures/gui/grand_v3/instruments.png")==(128,48)
    assert png(ASSETS/"textures/gui/grand_v3/baize.png")==(256,192)
    assert png(ASSETS/"textures/gui/grand_v3/terminal_icons.png")==(128,48)
    return quads


def verify_structures(manifests,vanilla_zip=None):
    directory=ART/"structures"
    active_dir=ROOT/"src/main/resources/data/cobbleroyale/structure"
    assert (active_dir/"grand_v3").is_dir(),"Activated structure templates must exist in data/cobbleroyale/structure/grand_v3"
    blocks_total=templates=0
    for descriptor in ("grand_royale_palace","salon_royale"):
        doc=read(directory/(descriptor+".json"))
        collection=directory/"staging/data/cobbleroyale/structure"
        w,h,d=doc["size_xyz"]
        assert doc["data_version"]==3955
        cells={}
        for piece in doc["pieces"]:
            rel_nbt=piece["template"].split(":")[1]+".nbt"
            path=collection/rel_nbt
            active_path=active_dir/rel_nbt
            assert sha(path)==piece["sha256"],path
            assert active_path.exists() and sha(active_path)==piece["sha256"],active_path
            nbt=unpack_file(path)
            assert nbt["DataVersion"]==doc["data_version"] and not nbt["entities"],path
            size=nbt["size"]
            assert size==piece["size"] and all(1<=n<=48 for n in size)
            assert len(nbt["blocks"])==piece["blocks"] and len(nbt["palette"])>0
            for entry in nbt["blocks"]:
                assert set(entry)=={"pos","state"},(path,entry)
                assert 0<=entry["state"]<len(nbt["palette"])
                assert all(0<=p<bound for p,bound in zip(entry["pos"],size))
                coord=tuple(p+offset for p,offset in zip(entry["pos"],piece["origin"]))
                assert all(0<=p<bound for p,bound in zip(coord,(w,h,d))) and coord not in cells,(path,coord)
                cells[coord]=nbt["palette"][entry["state"]]
            templates+=1
        states=Counter()
        for item in cells.values():
            key,props=item["Name"],item.get("Properties",{})
            value=key+("["+",".join(f"{k}={v}" for k,v in sorted(props.items()))+"]" if props else "")
            states[value]+=1
        assert states==doc["palette"],descriptor
        if vanilla_zip is not None:
            for key in states:
                name,props=parse_state(key)
                if name.startswith("minecraft:"):
                    validate_vanilla(vanilla_zip,name,props)
        played=set()
        occupied=set()
        placements={p["label"]:p for p in doc["placements"]}
        assert len(placements)==len(doc["placements"]),descriptor
        for p in placements.values():
            asset=manifests[p["id"]]
            facing=p["facing"]
            mapping=asset["rotation"][facing]["offsets"]
            assert p["parts"].keys()==mapping.keys(),(descriptor,p["label"])
            if asset["class"]=="game":
                played.add(p["id"])
            for key,coord in p["parts"].items():
                pos=tuple(coord)
                want=[a+b for a,b in zip(p["root"],mapping[key])]
                assert coord==want and pos not in occupied,(descriptor,p["label"],pos)
                assert cells[pos]=={"Name":asset["block_id"],"Properties":{"facing":facing,"part":key}}
                occupied.add(pos)
            assert p["parts"][asset["root_part"]]==p["root"]
            assert p["bounding_box"]==bbox(p["parts"].values())
            for seat in p["seats"]:
                index=seat["seat_index"]
                expected=asset["rotation"][facing]["seats"][index]["offset"]
                assert seat["position"]==[a+b for a,b in zip(p["root"],expected)]
                assert placements[seat["perch"]]["id"]=="royale_table_perch"
                assert placements[seat["perch"]]["root"]==seat["position"]
        assert occupied=={k for k,v in cells.items() if v["Name"].startswith("cobbleroyale:")}
        if descriptor=="grand_royale_palace":
            assert played==DIMS.keys(),descriptor
        else:
            assert len(played)>=6,descriptor
        if doc["import"]:
            original=directory/"source/sofia-applied-arts.schem"
            assert sha(original)==doc["import"]["sha256"]
            assert doc["import"]["occupied_bays_after_entrance"]>=1000
            assert (directory/"source/LICENSE-MIT.txt").exists()
        blocks_total+=len(cells)
    return templates,blocks_total


def validate_vanilla(vanilla_zip,name,props):
    target=f"assets/minecraft/blockstates/{name.split(':')[1]}.json"
    with vanilla_zip.open(target) as file:
        states=json.load(file)
    if props and "variants" in states:
        assert any(all(props.get(k)==v for pair in variant.split(",") if pair
                       for k,v in [pair.split("=",1)]) for variant in states["variants"]),(name,props)


def verify(vanilla_zip=None):
    manifests={p.stem:read(p) for p in (ART/"manifests").glob("*.json")}
    quads=verify_assets(manifests)
    templates,blocks=verify_structures(manifests,vanilla_zip)
    static=sum(len(m["parts"]) for m in manifests.values())
    rigs=sum(len(m["motion"]) for m in manifests.values())
    print(f"Grand V3: {len(DIMS)} games, {len(manifests)-len(DIMS)} furnishings, {static} static parts, "
          f"{rigs} motion groups, {quads:,} quads including inventory and motion.")
    print(f"Grand V3: {templates} staged templates, {blocks:,} blocks, version 3955.")


def main():
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--vanilla-jar",type=Path,help="Optional Java 1.21.1 asset and state cross-check")
    args=parser.parse_args()
    if args.vanilla_jar:
        with ZipFile(args.vanilla_jar) as assets:
            assert json.loads(assets.read("version.json"))["world_version"]==3955
            verify(assets)
    else:
        verify()


if __name__=="__main__":
    main()
