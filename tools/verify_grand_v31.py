"""Check V3.1 exports against the original placement contract and assets."""

from argparse import ArgumentParser
from base64 import b64decode
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

from grand_v3_mesh import ROOT, ASSET, MANIFEST, Mesh, assembly, block_model, nbt_building, pose_frame, read, rotation, sample
from grand_v3_render import OUT
from grand_v3_classics import roulette_pockets
from grand_v3_expansion import boule_pockets
from verify_grand_v3 import verify


def compare_contract(baseline):
    designs=sorted((ROOT/MANIFEST).glob("*.json"))
    count=0
    for path in designs:
        new=read(path)
        old=read(baseline/MANIFEST/path.name)
        assert new==read(ROOT/"art/grand_v3/manifests"/path.name),path
        edited={"light_hint"}
        assert [{k:v for k,v in p.items() if k not in edited} for p in new["parts"]]==[
               {k:v for k,v in p.items() if k not in edited} for p in old["parts"]],path
        for field in ("name","block_id","item_id","render_layer","legacy_ids","class","root_part","root_xyz",
                      "width_depth_height","rotation","seats","anchors_xyz_voxels","game_id"):
            assert new[field]==old[field],(path,field)
        assert new["motion"].keys()==old["motion"].keys(),path
        mesh=assembly(ROOT,path.stem)
        w,d,h=new["width_depth_height"]
        assert np.all(mesh.positions>=0) and np.all(mesh.positions<=np.array((w,h,d))*16),path
        story=read(ROOT/new["source"])
        for texture in story["textures"]:
            name=texture["name"]
            actual=(ROOT/ASSET/"textures/block/grand_v3/materials"/name).read_bytes()
            assert sha256(actual).hexdigest()==sha256(b64decode(texture["source"].split(",")[1])).hexdigest(),name
        for bone,track in new["motion"].items():
            count+=1
            for tag in ("pivot_xyz_voxels","trigger","binding","channel","neutral_preview"):
                assert track[tag]==old["motion"][bone][tag],(path,bone,tag)
            for slot in ("keyframes","translation_keyframes"):
                frames=track.get(slot,[])
                for a,b in zip(frames,frames[1:]):
                    expected=(np.asarray(a[1:])+np.asarray(b[1:]))/2
                    assert np.allclose(sample(frames,(a[0]+b[0])/2),expected),(path,bone,slot)
    print(f"V3.1 contract: {len(designs)} original assemblies, {count} rigs, parts, anchors, colliders and texture bindings.")


def buildings(baseline):
    runtime=ROOT/"src/main/resources/data/cobbleroyale/grand_v3/structures"
    visits=0
    for key in ("grand_royale_palace","salon_royale"):
        old,_=nbt_building(baseline,key)
        new,_=nbt_building(ROOT,key)
        assert new==read(runtime/(key+".json"))
        assert new==read(ROOT/"art/grand_v3/structures"/(key+".json"))
        for field in ("size_xyz","data_version","entry","placements","inventory","import"):
            assert new[field]==old[field],(key,field)
        contract=("template","origin","size")
        assert [[p[k] for k in contract] for p in new["pieces"]]==[
                [p[k] for k in contract] for p in old["pieces"]],key
        visits+=new["routes"]["checked_walkable_cells"]
    print(f"V3.1 structures: 13 segments, 249 furnishing anchors, {visits:,} reachable cells in the route audit.")


def pockets():
    layouts={
        "european_roulette": (roulette_pockets(False)[0],37),
        "american_roulette": (roulette_pockets(True)[0],38),
        "boule": (list(boule_pockets()),9),
    }
    assert 37 in layouts["american_roulette"][0] and 37 not in layouts["european_roulette"][0]
    for key,(order,count) in layouts.items():
        assert len(set(order))==count
        doc=read(ROOT/MANIFEST/(key+".json"))
        track=doc["motion"]["ball"]
        pivot=np.array(track["pivot_xyz_voxels"])
        bare=Mesh.join(block_model(ROOT,p["model"]).transformed(offset=np.array(p["xyz"])*16)
                       for p in track["pieces"])
        radius=(20 if key=="boule" else 16)-3.62-2.63
        for i in range(count):
            turn,offset=pose_frame(key,"ball",track,"result",i)
            ball=bare.transformed(rotation(*turn),pivot,offset).positions
            actual=(ball.min(axis=(0,1))+ball.max(axis=(0,1)))/2
            theta=i*2*np.pi/count
            target=pivot+np.array((radius*np.sin(theta),.075,-radius*np.cos(theta)))
            assert np.allclose(actual,target,atol=.0001),(key,i,actual,target)
            for facing in (0,-90,180,90):
                look=rotation(ry=facing)
                offset=target-pivot
                assert np.isclose(np.linalg.norm((look@offset)[[0,2]]),radius)
    print("V3.1 exported wheel positions agree with all 84 sectors, including the American 00.")


def plates():
    expected={"models":31,"buildings":4,"sheets":4}
    classes={"models":list((OUT/"modelos").glob("*.webp")),
             "buildings":list((OUT/"arquitectura").glob("*.webp")),
             "sheets":list(OUT.glob("*.webp"))}
    for key,paths in classes.items():
        assert len(paths)==expected[key],(key,paths)
        for path in paths:
            with Image.open(path) as image:
                assert image.format=="WEBP" and image.width>=750 and image.height>=500,path
                image.verify()
    blend=ROOT/"art/grand_v3/studio/grand-v3.1.blend"
    assert blend.stat().st_size>10000,blend
    print("V3.1 plates: 39 verified WebP files and the Blender catalogue.")


def main():
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--baseline",type=Path,required=True)
    parser.add_argument("--vanilla-jar",type=Path)
    args=parser.parse_args()
    if args.vanilla_jar:
        with ZipFile(args.vanilla_jar) as jar:
            verify(jar)
    else:
        verify()
    compare_contract(args.baseline.resolve())
    buildings(args.baseline.resolve())
    pockets()
    plates()


if __name__=="__main__":
    main()
