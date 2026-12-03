"""Export Grand V3 cuboids to bounded Java chunks, Blockbench projects and manifests."""

from argparse import ArgumentParser
from collections import defaultdict
from dataclasses import replace
from itertools import product
from math import ceil, floor, prod
from uuid import NAMESPACE_URL, uuid5
import json
import re

from PIL import Image, ImageDraw

from casino_world_art import ASSETS, ROOT, bounds as face_bounds, write_json
from export_casino_blockbench import project_cube, project_textures
from grand_v3_classics import classic_games, roulette_pockets
from grand_v3_expansion import boule_pockets, expansion_games
from grand_v3_furniture import furnishing
from grand_v3_geometry import DIRECTIONS, FACING, MATERIALS, rotate, snap

ART = ROOT / "art/grand_v3"
NS = "cobbleroyale"
MODEL = "grand_v3"
PIXELS = 16
RUNTIME_MANIFESTS = ROOT / "src/main/resources/data" / NS / MODEL / "manifests"


def catalog():
    return [*classic_games(), *expansion_games(), *furnishing()]


def json_file(path, data, *, pretty=False):
    if pretty:
        write_json(path, data)
    else:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":"))+"\n", encoding="utf-8")


def source_block(key):
    return f"{NS}:block/{MODEL}/{key}"


def material_ref(key):
    return source_block(f"materials/{key}")


def rgb(color):
    return tuple(bytes.fromhex(color))


def shade(color, light):
    return tuple(min(255, max(0, c+light)) for c in color)


DIGITS = ("111101101101111","010110010010111","111001111100111","111001111001111",
          "101101111001001","111100111001111","111100111101111","111001010010010",
          "111101111101111","111101111001111")
LETTERS = {
    **dict(zip("0123456789", DIGITS)), "A":"010101111101101", "C":"111100100100111",
    "E":"111100110100111","H":"101101111101101","I":"111010010010111",
    "L":"100100100100111","M":"101111111101101","N":"101111111111101",
    "O":"111101101101111","R":"110101110101101","S":"111100111001111",
    "D":"110101101101110","Y":"101101010010010", "B":"110101110101110",
    "G":"011100101101011", "T":"111010010010010", "U":"101101101101111",
    "F":"111100110100100", "K":"101101110101101", "P":"110101110100100",
    "W":"101101111111101",
}


def pixel_word(draw, message, x, y, color, scale=1):
    for letter in message:
        glyph = LETTERS.get(letter, "0"*15)
        for i,pixel in enumerate(glyph):
            if pixel=="1":
                dx,dy=i%3*scale, i//3*scale
                draw.rectangle((x+dx,y+dy,x+dx+scale-1,y+dy+scale-1),fill=color)
        x += 4*scale


def enamel(key):
    signs = {
        "mark_sign_royale": ("ROYALE", "462436", "ddb879"),
        "mark_sign_classic": ("CLASSICS", "153d36", "cebb87"),
        "mark_sign_cards": ("CARDS", "54263b", "e5ac83"),
        "mark_sign_mechanisms": ("MECHANISMS", "1e3748", "c3c6b7"),
        "mark_marquee": ("ROYALE", "371e31", "f1cd89"),
        "mark_higher": ("HIGH", "163e39", "c6d7a3"),
        "mark_lower": ("LOW", "263847", "b1ccdb"),
    }
    if key not in signs:
        return None
    word, ground, rim = signs[key]
    image = Image.new("RGB", (64, 32), rgb(ground))
    draw = ImageDraw.Draw(image)
    draw.rectangle((1, 2, 62, 29), outline=rgb(rim))
    draw.rectangle((4, 4, 59, 27), outline=shade(rgb(ground), 21))
    for x in (5, 58):
        draw.polygon(((x, 10), (x+2, 15), (x, 21), (x-2, 15)), fill=rgb(rim))
    scale = 2 if len(word) <= 7 else 1
    width = (len(word)*4-1)*scale
    pixel_word(draw, word, (64-width)//2, (32-5*scale)//2, rgb("ffedc5"), scale)
    return image


def wood_light(x, y, cut):
    if cut:
        # Quartered end grain uses concentric growth rings and two broken ray flecks.
        r = max(abs(2*x-15), abs(2*y-15)) + min(abs(2*x-15), abs(2*y-15))//2
        return (0, 5, 8, -10, -6, -2)[r % 6] + (4 if x in (2, 12) and y in (3, 4, 11) else 0)
    # Periodic cathedral grain continues across the baked tile boundary.
    arch = (0,0,1,1,2,3,3,4,4,4,3,3,2,1,1,0)[x]
    ring = (y + arch + (2 if 5 <= y <= 10 else 0)) % 16
    return (1,-13,-6,3,8,4,-3,-11,-3,2,11,7,0,-5,2,4)[ring]


def texture(key):
    if key.startswith("mark_"):
        plated = enamel(key)
        if plated is not None:
            return plated
        ink = rgb("fff1ce")
        if key.startswith("mark_boule_"):
            text=key.removeprefix("mark_boule_")
            base=boule_pockets()[int(text)]
            if base=="gold":
                ink=rgb("282122")
        elif key.startswith("mark_dial_"):
            text=key.removeprefix("mark_dial_")
            image=Image.new("RGB", (32,16), rgb("353b46"))
            draw=ImageDraw.Draw(image)
            draw.rectangle((1,0,30,15), outline=rgb("806040"))
            pixel_word(draw,text,17-4*len(text),3,ink,2)
            return image
        else:
            text=key.removeprefix("mark_")
            _, reds=roulette_pockets(False)
            base="jade" if int(text)==0 else "ruby" if int(text) in reds else "obsidian"
        im=Image.new("RGB",(16,16),rgb(MATERIALS[base][0]))
        draw=ImageDraw.Draw(im)
        draw.rectangle((0, 0, 15, 15), outline=shade(rgb(MATERIALS[base][0]), -15))
        pixel_word(draw,text,(16-(4*len(text)-1)*2)//2,3,ink,2)
        return im
    color,kind=MATERIALS[key]
    color=rgb(color)
    if kind=="glass":
        im=Image.new("RGBA",(16,16))
        draw=ImageDraw.Draw(im)
        for x,y in ((4,6),(5,5),(6,4),(7,3),(10,8),(11,7),(12,6)):
            draw.point((x,y),shade(color,28 if x<8 else 2)+(255,))
        return im
    im=Image.new("RGB",(16,16))
    draw=ImageDraw.Draw(im)
    for y,x in product(range(16),repeat=2):
        if kind=="wood":
            light = wood_light(x, y, key == "walnut_end")
        elif kind=="metal":
            light=(1,5,8,13,14,11,8,3,0,-4,-8,-9,-5,-1,0,0)[y]
            light += 4 if (x,y) in ((2,4),(3,4),(10,6),(11,6),(14,13)) else 0
            if key in ("copper", "brass_dark") and (x-2*y)%16 in (2,3) and y in (10,11,12):
                draw.point((x,y), (color[0]-14, color[1]-4, color[2]+2))
                continue
        elif kind=="cloth":
            # Small woven runs sit inside larger changes in nap under the light.
            nap = (0,-2,-5,-7,-6,-3,0,3,5,7,7,5,3,2,0,0)[(x+y//4)%16]
            light=nap + (2 if (x+2*y)%4<2 else -2)
        elif kind=="light":
            rim=max(abs(2*x-15),abs(2*y-15))
            light=8 if rim<=5 else 2 if rim<=11 else -10
        elif kind=="stone":
            vein = (x+2*y + (0,1,2,1)[y//4])%16
            light = -19 if vein==3 else -10 if vein in (2,4) else 5 if vein==7 else 0
        else:
            light=(0,2,3,1,0,-2,-4,-2)[y%8]
        draw.point((x,y),shade(color,light))
    if kind=="card":
        draw.rectangle((1,1,14,14),outline=rgb("c89a4b"))
        draw.polygon(((8,3),(12,8),(8,12),(3,8)),outline=rgb("efc875"))
        draw.rectangle((7,7,8,8),fill=rgb("efc875"))
    return im


def material_files(assemblies):
    for key in sorted({box.material for m in assemblies for box in m.boxes}):
        path=ASSETS / f"textures/block/{MODEL}/materials/{key}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        texture(key).save(path)


def tiles(low, high):
    return product(*(range(floor(a/PIXELS),floor((b-.00001)/PIXELS)+1)
                     for a,b in zip(low,high)))


def intersection(a,b):
    lo=tuple(max(x,y) for x,y in zip(a[:2],b[:2]))
    hi=tuple(min(x,y) for x,y in zip(a[2:],b[2:]))
    return (*lo,*hi) if all(x<y for x,y in zip(lo,hi)) else None


def subtract(rect, mask):
    hit=intersection(rect,mask)
    if hit is None:
        return [rect]
    x0,y0,x1,y1=rect
    a,b,c,d=hit
    return [r for r in ((x0,y0,a,y1),(c,y0,x1,y1),(a,y0,c,b),(a,d,c,y1))
            if r[0]<r[2] and r[1]<r[3]]


def local_bounds(cube, cell):
    shift=tuple(v*PIXELS for v in cell)
    low=tuple(snap(max(0,p-origin)) for p,origin in zip(cube.low,shift))
    high=tuple(snap(min(PIXELS,p-origin)) for p,origin in zip(cube.high,shift))
    return low,high


def visible_faces(cubes):
    """Remove covered facets and clip partial facets before cutting through whole-block seams."""
    for i,cube in enumerate(cubes):
        for face,axis,sign in DIRECTIONS:
            along=[a for a in range(3) if a!=axis]
            plane=(cube.high if sign>0 else cube.low)[axis]
            patches=[tuple(p[a] for p in (cube.low,cube.high) for a in along)]
            for j,cover in enumerate(cubes):
                if i==j or cover.material=="glass" or not cover.low[axis]<=plane<=cover.high[axis]:
                    continue
                exterior = cover.high[axis]>plane if sign>0 else cover.low[axis]<plane
                coplanar = ((cover.high if sign>0 else cover.low)[axis]==plane and j>i)
                if exterior or coplanar:
                    mask=tuple(p[a] for p in (cover.low,cover.high) for a in along)
                    patches=[rem for patch in patches for rem in subtract(patch,mask)]
                    if not patches:
                        break
            for patch in patches:
                lo,hi=list(cube.low),list(cube.high)
                for a,p,q in zip(along,patch[:2],patch[2:]):
                    lo[a],hi[a]=p,q
                yield cube,face,axis,sign,tuple(lo),tuple(hi)


def uv(cube,low,high,face,cell=None,original=None):
    u0,v0,u1,v1=face_bounds(low,high,face)
    if cube.material.startswith("mark_") or cube.material=="card_back":
        is_front=(face=="north" or face=="south")
        is_top=(face=="down" or face=="up")
        front_mark = cube.material.startswith(("mark_sign_", "mark_dial_")) or cube.material in ("mark_marquee", "mark_higher", "mark_lower")
        full=(is_front if front_mark else is_top
              if cube.material.startswith("mark_") else
              (is_top if cube.high[1]-cube.low[1] < cube.high[2]-cube.low[2] else is_front))
        if full:
            a,b,c,d=face_bounds(*(original or (cube.low,cube.high)),face)
            return [snap(16*(n-m)/span) for n,m,span in zip((u0,v0,u1,v1),(a,b,a,b),(c-a,d-b,c-a,d-b))]
    # Global coordinates modulo the 16-voxel repeat. Tiled pieces never straddle a period.
    u,v=u0%16,v0%16
    if cell is None and (u+u1-u0>16 or v+v1-v0>16):
        return [0,0,16,16]
    return list(map(snap,(u,v,u+u1-u0,v+v1-v0)))


def doc(elements, *, display=None):
    colors=sorted({face["texture"][1:] for e in elements for face in e["faces"].values()})
    result={"parent":"minecraft:block/block", "ambientocclusion":False,
            "textures":{"particle":material_ref("walnut"),**{k:material_ref(k) for k in colors}},
            "elements":elements}
    if display is not None:
        result["display"]=display
    return result


def export_cells(cubes):
    clipped=defaultdict(dict)
    for c in cubes:
        for cell in tiles(c.low,c.high):
            clipped[cell]
    for cube,face,axis,sign,lo,hi in visible_faces(cubes):
        for cell in tiles(lo,hi):
            face_plane=(hi if sign>0 else lo)[axis]
            if floor((face_plane-(.00001 if sign>0 else 0))/PIXELS)!=cell[axis]:
                continue
            low,high=local_bounds(replace(cube,low=lo,high=hi),cell)
            shift=tuple(v*PIXELS for v in cell)
            absolute=(tuple(snap(x+y) for x,y in zip(low,shift)),tuple(snap(x+y) for x,y in zip(high,shift)))
            # A face touching the tile border is not a new cap. Only original surfaces get emitted.
            key=(cube.name,cube.material,low,high)
            if key not in clipped[cell]:
                element={"name":cube.name,"from":low,"to":high,"faces":{}}
                if cube.material in ("amber","mint","opal"):
                    element["shade"]=False
                clipped[cell][key]=element
            clipped[cell][key]["faces"][face]={"uv":uv(cube,*absolute,face,cell),"texture":"#"+cube.material}
    return {cell:list(group.values()) for cell,group in clipped.items()}


def part_id(cell):
    return "p_"+"_".join(map(str,cell))


def relative(cell, root):
    return tuple(x-y for x,y in zip(cell,root))


def to_root(point, root, facing):
    x,y,z=relative(point,tuple(v*PIXELS for v in root))
    a,b=rotate(x-8,z-8,facing)
    return [snap(a+8),snap(y),snap(b+8)]


def offset(cell,root,facing):
    x,y,z=relative(cell,root)
    a,b=rotate(x,z,facing)
    return [a,y,b]


def collisions(cubes):
    shapes=defaultdict(set)
    for cube in cubes:
        if cube.solid:
            for cell in tiles(cube.low,cube.high):
                shapes[cell].add(local_bounds(cube,cell))
    # Preserve explicit geometry, collapsing only exact duplicates.
    return {cell:sorted(value) for cell,value in shapes.items()}


def item_voxels(shell, low, step):
    cells={}
    for i,cube in enumerate(shell):
        a,b=[tuple(snap((v-origin)/step) for v,origin in zip(bound,low))
             for bound in (cube.low,cube.high)]
        for cell in product(*(range(floor(x),ceil(y)) for x,y in zip(a,b))):
            coverage=prod(min(bu,k+1)-max(al,k) for al,bu,k in zip(a,b,cell))
            # Retain enough surface continuity for thin rails, while ignoring microscopic inlays.
            if coverage<.031:
                continue
            mark=(coverage,i,cube.material)
            if cell not in cells or cells[cell]<mark:
                cells[cell]=mark
    return {cell:value[2] for cell,value in cells.items()}


def greedy_rectangles(plane):
    while plane:
        u0,v0=min(plane,key=lambda p:(p[1],p[0]))
        u1,v1=u0+1,v0+1
        while (u1,v0) in plane:
            u1+=1
        while all((u,v1) in plane for u in range(u0,u1)):
            v1+=1
        plane.difference_update(product(range(u0,u1),range(v0,v1)))
        yield (u0,v0),(u1,v1)


def inventory_elements(cells):
    planes=defaultdict(set)
    for position,mat in cells.items():
        for face,axis,sign in DIRECTIONS:
            adj=list(position)
            adj[axis]+=sign
            if tuple(adj) in cells:
                continue
            plane=position[axis]+(sign>0)
            planes[(face,axis,sign,plane,mat)].add(tuple(p for a,p in enumerate(position) if a!=axis))

    factor=14.7/28
    mid=[8-(a+b+1)*factor/2 for a,b in zip(
        map(min,zip(*cells)),map(max,zip(*cells)))]
    elements=[]
    for (face,axis,sign,plane,mat),coords in sorted(planes.items()):
        for a,b in greedy_rectangles(coords):
            low,high=list(a),list(b)
            low.insert(axis,plane-(sign>0))
            high.insert(axis,plane+(sign<0))
            elements.append({"name":mat,"from":[snap(v*factor+t) for v,t in zip(low,mid)],
                             "to":[snap(v*factor+t) for v,t in zip(high,mid)],
                             "faces":{face:{"uv":[0,0,16,16],"texture":"#"+mat}}})
    return elements


def item_document(m):
    # Greedy-merge a 28-voxel silhouette for the inventory and hand model.
    show=[c for c in m.boxes if (not c.bone or m.motions[c.bone].preview) and c.material!="glass"]
    low=[min(c.low[a] for c in show) for a in range(3)]
    high=[max(c.high[a] for c in show) for a in range(3)]
    step=max(b-a for a,b in zip(low,high))/28
    elements=inventory_elements(item_voxels(show,low,step))
    transformations={
        "gui":{"rotation":[23,211,0],"scale":[.91]*3},
        "ground":{"translation":[0,3,0],"scale":[.55]*3},
        "fixed":{"rotation":[0,180,0],"scale":[.78]*3},
        "firstperson_righthand":{"rotation":[0,207,0],"translation":[1,1,0],"scale":[.48]*3},
        "firstperson_lefthand":{"rotation":[0,153,0],"translation":[-1,1,0],"scale":[.48]*3},
        "thirdperson_righthand":{"rotation":[69,45,0],"translation":[0,2,0],"scale":[.42]*3},
        "thirdperson_lefthand":{"rotation":[69,-45,0],"translation":[0,2,0],"scale":[.42]*3},
    }
    return doc(elements,display=transformations)


def uuid(name, path):
    return str(uuid5(NAMESPACE_URL,f"{NS}/{MODEL}/{name}/{path}"))


def studio(m):
    components={None:[c for c in m.boxes if not c.bone]}
    components.update({bone:[c for c in m.boxes if c.bone==bone] for bone in m.motions})
    # Volumes remain individually editable in Blockbench. The Java writer handles clipping/culling.
    material_keys=sorted({box.material for box in m.boxes})
    textures,indices=project_textures(m.key,{"particle":material_ref("walnut"),
                                            **{k:material_ref(k) for k in material_keys}})
    cubes,groups,outliner,animations=[],[],[],[]
    for bone,boxes in components.items():
        name=bone or "Static"
        holder=uuid(m.key,f"assembly/{name}")
        motion=m.motions.get(bone)
        pivot=motion.pivot if motion else [0,0,0]
        groups.append({"name":name,"uuid":holder,"origin":pivot,"rotation":[0,0,0]})
        node={"uuid":holder,"isOpen":False,"children":[]}
        outliner.append(node)
        sections={}
        for c in boxes:
            section=c.name.split("/")[0]
            if section not in sections:
                part=uuid(m.key,f"assembly/{name}/{section}")
                groups.append({"name":section,"uuid":part,"origin":pivot,"rotation":[0,0,0]})
                sections[section]={"uuid":part,"isOpen":False,"children":[]}
                node["children"].append(sections[section])
            source={"name":c.name,"from":c.low,"to":c.high,
                    "faces":{face:{"uv":uv(c,c.low,c.high,face),"texture":"#"+c.material}
                             for face,_,_ in DIRECTIONS}}
            cube=project_cube(m.key,len(cubes),source,indices)
            cube["origin"]=pivot
            sections[section]["children"].append(cube["uuid"])
            cubes.append(cube)
        if motion:
            keyframes=[]
            for channel,points in ((motion.transform,motion.keys),("position",motion.translation)):
                for t,x,y,z in points:
                    keyframes.append({"channel":channel,"time":t,"interpolation":"linear",
                                      "uuid":uuid(m.key,f"{name}/{channel}/frame/{t}"),
                                      "data_points":[{"x":str(x),"y":str(y),"z":str(z)}]})
            animations.append({"uuid":uuid(m.key,f"{name}/clip"),"name":name,"loop":"once","length":1,
                               "animators":{holder:{"name":name,"type":"bone","keyframes":keyframes}}})
    return {"meta":{"format_version":"5.0","model_format":"free","box_uv":False},
            "name":m.key,"resolution":{"width":16,"height":16},"elements":cubes,"groups":groups,
            "outliner":outliner,"textures":textures,"animations":animations}


def export_model(m):
    static=[c for c in m.boxes if not c.bone]
    baked=export_cells(static)
    manifest_path = RUNTIME_MANIFESTS / (m.key + ".json")
    contract = json.loads(manifest_path.read_text(encoding="utf-8"))
    cells = {tuple(p["xyz"]): p for p in contract["parts"]}
    solid = {cell: part["collision_voxels"] for cell, part in cells.items()}
    assert set(baked) <= cells.keys(), (m.key, "new blockstate parts", sorted(set(baked)-cells.keys()))
    baked = {cell: baked.get(cell, []) for cell in cells}
    assert m.root in baked,(m.key,m.root)
    variants={}
    registry=f"{NS}:{m.registry}"
    model_key=f"{MODEL}/{m.registry}"
    parts=[]
    target=ASSETS / "models/block" / model_key
    for cell,elements in sorted(baked.items()):
        part=part_id(cell)
        model=f"{NS}:block/{model_key}/{part}"
        json_file(target / (part+".json"),doc(elements))
        for direction,y in FACING.items():
            variants[f"facing={direction},part={part}"]={"model":model,**({"y":y} if y else {})}
        light=any(e.get("shade") is False and e["to"][1]-e["from"][1]>=1 for e in elements)
        parts.append({"part":part,"xyz":cell,"role":"root" if cell==m.root else "part",
                      "model":model,"collision_voxels":solid.get(cell,[]),"light_hint":11 if light else 0})

    reg_name=m.registry+".json"
    json_file(ASSETS / "blockstates" / reg_name,{"variants":variants})
    json_file(ASSETS / "models/item" / reg_name,item_document(m))
    json_file(ART / "blockbench" / (m.key+".bbmodel"),studio(m))
    bones={}
    for bone,motion in m.motions.items():
        geometry=export_cells([c for c in m.boxes if c.bone==bone])
        pieces=[]
        for cell,elements in sorted(geometry.items()):
            filename=part_id(cell)+".json"
            sub=f"motion/{bone}"
            json_file(target / sub / filename,doc(elements))
            pieces.append({"model":f"{NS}:block/{model_key}/{sub}/{part_id(cell)}","xyz":cell})
        bones[bone]={"pivot_xyz_voxels":motion.pivot,"trigger":motion.gate,"binding":motion.channel,
                     "channel":motion.transform,"keyframes":motion.keys,
                     **({"translation_keyframes":motion.translation} if motion.translation else {}),
                     "neutral_preview":motion.preview,"pieces":pieces}

    manifest={"schema":1,"game_id":m.key if m.category=="game" else None,"class":m.category,"name":m.title,
              "registry_status":"pending_shared_contract","legacy_ids":[f"{NS}:{key}" for key in m.legacy],
              "block_id":registry,"item_id":registry,"root_part":part_id(m.root),"root_xyz":m.root,
              "render_layer":"cutout" if any(c.material=="glass" for c in static) else "solid",
              "width_depth_height":m.dims,"source":f"art/grand_v3/blockbench/{m.key}.bbmodel",
              "language_key":f"block.{NS}.{m.registry}","parts":parts,"anchors_xyz_voxels":m.anchors,
              "seats":m.seats,"motion":bones,"rotation":{}}
    for direction,degrees in FACING.items():
        names=list(FACING)
        rotated_seats=[{"offset":offset(s["cell"],m.root,direction),
                        "facing":names[(names.index(s["facing"])+degrees//90)%4],
                        "mount":to_root(s["mount"],m.root,direction)} for s in m.seats]
        manifest["rotation"][direction]={"model_y":degrees,
            "offsets":{part_id(cell):offset(cell,m.root,direction) for cell in sorted(baked)},
            "seats":rotated_seats,
            "anchors":{k:to_root(p,m.root,direction) for k,p in m.anchors.items()},
            "pivots":{k:to_root(b.pivot,m.root,direction) for k,b in m.motions.items()}}
    established = ("block_id", "item_id", "class", "root_part", "root_xyz", "render_layer",
                   "legacy_ids", "width_depth_height", "anchors_xyz_voxels", "seats", "rotation")
    for field in established:
        assert json.loads(json.dumps(manifest[field])) == contract[field], (m.key, field)
    assert bones.keys() == contract["motion"].keys(), (m.key, "motion groups")
    for track, previous in ((bones[name], contract["motion"][name]) for name in bones):
        for field in ("pivot_xyz_voxels", "trigger", "binding", "channel", "neutral_preview"):
            assert json.loads(json.dumps(track[field])) == previous[field], (m.key, field)
    json_file(manifest_path, manifest)
    json_file(ART / "manifests" / (m.key+".json"),manifest)
    return len(parts),sum(len(e) for e in baked.values()),len(bones)


def main():
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("ids",nargs="*",help="Work on selected game/furniture IDs. The default exports all.")
    args=parser.parse_args()
    models=catalog()
    missing=set(args.ids)-{m.key for m in models}
    if missing:
        parser.error("unknown design IDs: "+", ".join(sorted(missing)))
    models=[m for m in models if not args.ids or m.key in args.ids]
    material_files(models)
    for m in models:
        parts,elements,bones=export_model(m)
        print(f"{m.key:25} {parts:3} parts {elements:4} cuboids {bones:2} motion groups")


if __name__=="__main__":
    main()
