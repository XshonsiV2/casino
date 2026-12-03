"""Create offline orthographic, three-quarter, and plan plates from the authored geometry."""

from functools import lru_cache
from itertools import product

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from generate_grand_v3 import ART, catalog, material_ref, rgb
from casino_world_art import texture_path
from grand_v3_geometry import DIRECTIONS

BG="#1b191e"
CELL="#27232a"
BORDER="#483727"
IVORY="#f2dfb8"
BRASS="#daa954"
VIEWS={
    "Tres cuartos":((-1,.75,-1.25),None),
    "Frente":((0,0,-1),None),
    "Perfil":((1,0,0),None),
    "Planta":((0,1,0),(1,0,0)),
}


def font(size,bold=False):
    name="DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"
    try:
        return ImageFont.truetype(name,size)
    except OSError:
        return ImageFont.load_default(size)


@lru_cache
def sprite(material):
    path=texture_path(material_ref(material))
    with Image.open(path) as source:
        return np.asarray(source.convert("RGBA"))


def projection(look,right):
    view=np.asarray(look,dtype=float)
    view/=np.linalg.norm(view)
    u=np.asarray(right,dtype=float) if right is not None else np.cross((0,1,0),view)
    u/=np.linalg.norm(u)
    v=np.cross(view,u)
    return view,u,-v


def material_coordinates(cube,face,xyz):
    x,y,z=np.moveaxis(xyz,-1,0)
    u,v={"down":(x,-z),"up":(x,z),"north":(-x,-y),"south":(x,-y),
         "west":(z,-y),"east":(-z,-y)}[face]
    if cube.material.startswith("mark_"):
        from casino_world_art import bounds
        a,b,c,d=bounds(cube.low,cube.high,face)
        return (u-a)*16/(c-a),(v-b)*16/(d-b)
    return u,v


def viewport(model,camera,right, image_size):
    width,height=image_size
    look,u,v=projection(camera,right)
    cubes=[b for b in model.boxes if not b.bone or model.motions[b.bone].preview]
    minimum=[min(c.low[a] for c in cubes) for a in range(3)]
    maximum=[max(c.high[a] for c in cubes) for a in range(3)]
    corners=np.array(list(product(*zip(minimum,maximum))))
    bounds=corners @ np.stack((u,v)).T
    lo,hi=bounds.min(axis=0),bounds.max(axis=0)
    scale=min((width-21)/max(1,hi[0]-lo[0]),(height-16)/max(1,hi[1]-lo[1]))
    offset=np.array((width/2,height/2))-(lo+hi)*scale/2
    axes=np.eye(3)
    inverses=[np.linalg.inv(np.stack((u,v,e))) if abs(look[i])>1e-8 else None for i,e in enumerate(axes)]
    depth=np.full((height,width),-np.inf)
    pixels=np.zeros((height,width,4),dtype=np.uint8)
    for index,cube in enumerate(cubes):
        for face,axis,sign in DIRECTIONS:
            if look[axis]*sign<=1e-8:
                continue
            plane=(cube.high if sign>0 else cube.low)[axis]
            ranges=[(a,b) if i!=axis else (plane,) for i,(a,b) in enumerate(zip(cube.low,cube.high))]
            vertices=np.array(list(product(*ranges))) @ np.stack((u,v)).T * scale + offset
            x0,y0=vertices.min(axis=0).astype(int)
            x1,y1=np.ceil(vertices.max(axis=0)).astype(int)
            if x0>=x1 or y0>=y1:
                continue
            sy,sx=np.mgrid[y0:y1,x0:x1]
            xyz=np.stack(((sx+.5-offset[0])/scale,(sy+.5-offset[1])/scale,np.full_like(sx,plane,dtype=float)),
                         axis=-1) @ inverses[axis].T
            visible=np.logical_and(xyz>=np.asarray(cube.low)-1e-7,
                                   xyz<=np.asarray(cube.high)+1e-7).all(axis=-1)
            zbuf=depth[y0:y1,x0:x1]
            score=xyz @ look+index*1e-6
            visible &= score>zbuf
            if not visible.any():
                continue
            tu,tv=material_coordinates(cube,face,xyz)
            texture_map=sprite(cube.material)
            tx=np.floor(tu*(texture_map.shape[1]/16)).astype(int) % texture_map.shape[1]
            ty=np.floor(tv*(texture_map.shape[0]/16)).astype(int) % texture_map.shape[0]
            colors=texture_map[ty,tx].copy()
            light={"north":.88,"south":.77,"east":.77,"west":.71,"up":1.06,"down":.54}[face]
            if cube.material not in ("amber","mint","glass"):
                colors[:,:,:3]=np.clip(colors[:,:,:3]*light,0,255).astype(np.uint8)
            visible &= colors[:,:,3]>0
            zbuf[visible]=score[visible]
            pixels[y0:y1,x0:x1][visible]=colors[visible]
    return Image.fromarray(pixels,"RGBA")


def model_plate(name,title,models):
    w,img_w,img_h=1200,272,113
    row=153
    starts=(32,324,616,908)
    canvas=Image.new("RGB",(w,101+row*len(models)+22),BG)
    d=ImageDraw.Draw(canvas)
    d.text((32,18),title,font=font(24,True),fill=IVORY)
    d.text((33,52),"Geometría del modelo exportado · pose de referencia",font=font(13),fill="#b49d82")
    for i,(label,_) in enumerate(VIEWS.items()):
        d.text((starts[i],79),label,font=font(12,True),fill=BRASS)
    for i,m in enumerate(models):
        y=101+i*row
        d.text((32,y),m.title,font=font(14,True),fill=IVORY)
        dim=" × ".join(map(str,m.dims))
        d.text((312,y+1),f"{dim} bloques",font=font(12),fill="#b49d82",anchor="ra")
        for x,(look,right) in zip(starts,VIEWS.values()):
            d.rounded_rectangle((x,y+20,x+img_w,y+20+img_h),radius=3,fill=CELL,outline=BORDER)
            art=viewport(m,look,right,(img_w-2,img_h-2))
            canvas.paste(art,(x+1,y+21),art)
    path=ART / "plates" / (name+".webp")
    path.parent.mkdir(parents=True,exist_ok=True)
    canvas.save(path,quality=89,method=6)


def floor_plan(building,upper):
    width,_,depth=building.size
    unit=6 if width<60 else 4
    game_tints={"classic":"#19664e","cards":"#5b3552","mechanisms":"#2d5268",
                "floor":"#255c4c","gallery":"#634052"}
    decoration="#7a5f46"
    w=width*unit+32
    h=depth*unit+84
    canvas=Image.new("RGB",(w*2+10,h),BG)
    d=ImageDraw.Draw(canvas)
    for index,level in enumerate((1,upper)):
        dx=16+(w+10)*index
        d.text((dx,14),"Planta baja" if index==0 else "Galería superior",font=font(17,True),fill=IVORY)
        d.text((dx,40),f"{width} × {depth} bloques",font=font(11),fill=BRASS)
        for x,z in product(range(width),range(depth)):
            floor=building.blocks.get((x,level-1,z))
            if floor is None:
                continue
            mid=building.blocks.get((x,level,z),"")
            owner=building.owners.get((x,level,z),"")
            if "/" in owner and owner.startswith("gallery/") and "runner" in owner:
                fill="#593b49"
            elif "/seat-" in owner:
                fill="#c79a62"
            elif owner:
                fill=decoration
            elif mid:
                fill="#a09078"
            elif floor.endswith("terracotta"):
                fill="#403a3d"
            elif floor.endswith("planks"):
                fill="#514034"
            else:
                fill="#322b33"
            rx,rz=dx+x*unit,60+z*unit
            d.rectangle((rx,rz,rx+unit-1,rz+unit-1),fill=fill)
        for placement in building.placements:
            key=placement["id"]
            if building.manifests[key]["class"]!="game" or placement["bounding_box"][0][1]!=level:
                continue
            a,b=placement["bounding_box"]
            area=(dx+a[0]*unit,60+a[2]*unit,dx+(b[0]+1)*unit-1,60+(b[2]+1)*unit-1)
            color=game_tints[placement["label"].split("/")[0]]
            d.rectangle(area,fill=color,outline="#ccaa6b")
            tag={"chuck_a_luck":"CL","european_roulette":"EU","american_roulette":"US",
                 "andar_bahar":"AB","coin_flip":"CF","blackjack":"BJ"}.get(key,key[:2].upper())
            d.text(((area[0]+area[2])/2,(area[1]+area[3])/2),tag,font=font(9,True),fill=IVORY,anchor="mm")
        for label, (x,y,z) in building.waypoints.items():
            if y==level:
                rx,rz=dx+x*unit,60+z*unit
                d.ellipse((rx-2,rz-2,rx+2,rz+2),fill="#e6c881")
    d.text((16,h-18),"Mesas y mecanismos • asientos • nodos verificados",font=font(10),fill="#b49d82")
    p=ART / "structures" / (building.name+"-planta.webp")
    canvas.save(p,quality=92,method=6)


def main():
    from grand_v3_structures import medium, palace, read_manifests
    models=catalog()
    model_plate("01-clasicos","Grand V3 · Salones clásicos",models[:5])
    model_plate("02-mesas","Grand V3 · Cartas y tableros",
                [m for m in models[5:] if m.key in {"hilo","red_dog","fan_tan","andar_bahar","stud","mines","omaha"}])
    model_plate("03-mecanismos","Grand V3 · Galería de mecanismos",
                [m for m in models[5:] if m.key in {"coin_flip","chuck_a_luck","boule","limbo","crash"}])
    model_plate("04-mobiliario","Grand V3 · Suite de mobiliario",
                [m for m in models if m.category=="furniture" and not m.key.startswith("royale_sign")])
    manifests=read_manifests()
    floor_plan(palace(manifests),10)
    floor_plan(medium(manifests),9)


if __name__=="__main__":
    main()
