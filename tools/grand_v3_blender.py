"""Assemble an editable Blender catalogue from the baked Grand V3.1 models."""

from pathlib import Path
import sys

import bpy
import numpy as np
from mathutils import Vector

sys.path.insert(0,str(Path(__file__).resolve().parent))
from grand_v3_mesh import ROOT, ASSET, MANIFEST, assembly, read  # noqa: E402

DEST=ROOT/"art/grand_v3/studio/grand-v3.1.blend"
GROUPS=("Clásicos","Mesas y cartas","Mecanismos","Mobiliario")
CLASSIC={"slots","blackjack","poker","european_roulette","american_roulette"}
CARDS={"hilo","red_dog","andar_bahar","stud","omaha"}


def material(ref):
    label=ref.rsplit("/",1)[-1]
    existing=bpy.data.materials.get(label)
    if existing:
        return existing
    target=bpy.data.materials.new(label)
    target.use_nodes=True
    nodes=target.node_tree.nodes
    links=target.node_tree.links
    shader=nodes.get("Principled BSDF")
    path=ref.split(":",1)[1]
    image=bpy.data.images.load(str(ROOT/ASSET/"textures"/(path+".png")),check_existing=True)
    image.pack()
    color=nodes.new("ShaderNodeTexImage")
    color.image=image
    color.interpolation="Closest"
    color.extension="EXTEND"
    links.new(color.outputs["Color"],shader.inputs["Base Color"])
    if label in {"brass","brass_dark","gold","copper","nickel"}:
        shader.inputs["Metallic"].default_value=.54
        shader.inputs["Roughness"].default_value=.49
    else:
        shader.inputs["Roughness"].default_value=.8
    if label in {"amber","mint","opal"}:
        links.new(color.outputs["Color"],shader.inputs["Emission Color"])
        shader.inputs["Emission Strength"].default_value=.3
    if label=="glass":
        links.new(color.outputs["Alpha"],shader.inputs["Alpha"])
    return target


def object_mesh(key, collection, offset):
    source=assembly(ROOT,key)
    doc=read(ROOT/MANIFEST/(key+".json"))
    verts=source.positions[..., (0,2,1)].reshape(-1,3)/16
    verts[:,0]-=doc["width_depth_height"][0]/2
    verts[:,1]-=doc["width_depth_height"][1]/2
    mesh=bpy.data.meshes.new(key)
    faces=np.arange(len(verts),dtype=np.int32).reshape((-1,4))
    mesh.from_pydata(verts.tolist(),[],faces.tolist())
    obj=bpy.data.objects.new(doc["name"],mesh)
    collection.objects.link(obj)
    obj.location=offset
    obj["java_manifest"]=str(MANIFEST/(key+".json"))
    obj["blockbench_source"]=doc["source"]
    mats=dict.fromkeys(source.materials)
    for i,ref in enumerate(mats):
        mesh.materials.append(material(ref))
        mats[ref]=i
    indices=np.asarray([mats[ref] for ref in source.materials],dtype=np.int32)
    mesh.polygons.foreach_set("material_index",indices)
    uv=mesh.uv_layers.new(name="Java UV")
    mapped=source.uv.copy().reshape(-1,2)/16
    mapped[:,1]=1-mapped[:,1]
    uv.uv.foreach_set("vector",mapped.ravel())
    mesh.update()
    return obj


def light(name,loc,energy,color,size,point):
    source=bpy.data.lights.new(name,"AREA")
    source.color=color
    source.energy=energy
    source.shape="DISK"
    source.size=size
    obj=bpy.data.objects.new(name,source)
    bpy.context.scene.collection.objects.link(obj)
    obj.location=loc
    obj.rotation_euler=(Vector(point)-obj.location).to_track_quat("-Z","Y").to_euler()


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.context.preferences.filepaths.save_version=0
    scene=bpy.context.scene
    scene.name="Grand Royale V3.1"
    troupes={group:bpy.data.collections.new(group) for group in GROUPS}
    for collection in troupes.values():
        scene.collection.children.link(collection)
    order=sorted(p.stem for p in (ROOT/MANIFEST).glob("*.json"))
    def family(key):
        if key.startswith("royale_"):
            return GROUPS[3]
        if key in CLASSIC:
            return GROUPS[0]
        if key in CARDS:
            return GROUPS[1]
        return GROUPS[2]
    order.sort(key=lambda key:GROUPS.index(family(key)))
    for index,key in enumerate(order):
        row,col=divmod(index,6)
        object_mesh(key,troupes[family(key)],((col-2.5)*9.4,row*7,0))
    camera_data=bpy.data.cameras.new("Catálogo isométrico")
    camera=bpy.data.objects.new(camera_data.name,camera_data)
    scene.collection.objects.link(camera)
    camera.location=(29,-45,69)
    target=Vector((0,17,0))
    camera.rotation_euler=(target-camera.location).to_track_quat("-Z","Y").to_euler()
    camera_data.type="ORTHO"
    camera_data.ortho_scale=68
    camera_data.clip_end=250
    scene.camera=camera
    scene.world=bpy.data.worlds.new("Estudio")
    scene.world.use_nodes=True
    scene.world.node_tree.nodes.get("Background").inputs[0].default_value=(.17,.20,.27,1)
    scene.world.node_tree.nodes.get("Background").inputs[1].default_value=.7
    light("Luz principal",(-21,-12,31),4100,(1,.84,.69),22,target)
    light("Luz de relleno",(26,12,30),2900,(.69,.85,1),24,target)
    scene.render.engine="CYCLES"
    scene.cycles.samples=20
    scene.render.resolution_x=1600
    scene.render.resolution_y=1160
    scene.render.resolution_percentage=100
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type=="VIEW_3D":
                space=area.spaces.active
                space.shading.color_type="MATERIAL"
                space.region_3d.view_rotation=camera.rotation_euler.to_quaternion()
                space.region_3d.view_perspective="ORTHO"
                space.region_3d.view_location=target
                space.region_3d.view_distance=69
    scene["source"]="Baked Java assets, block scale 1:1. Individual editable voxel sources in art/grand_v3/blockbench."
    DEST.parent.mkdir(parents=True,exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(DEST),compress=True)


if __name__=="__main__":
    main()
