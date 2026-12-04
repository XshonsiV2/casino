"""Make dimensioned inspection plates from the Java models and active structure NBT."""

from argparse import ArgumentParser
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from grand_v3_classics import roulette_pockets
from grand_v3_expansion import boule_pockets
from grand_v3_mesh import ROOT, ASSET, MANIFEST, Mesh, assembly, building_mesh, human, nbt_building, read

OUT = ROOT / "art/grand_v3/plates/v3.1"
PAPER, PANEL, EDGE, INK, MUTED, GOLD = "#15191f", "#202730", "#605247", "#f6ead1", "#c3b7a8", "#d6b079"
TINT = {
    "polished_deepslate": "3d434a", "dark_oak_planks": "654732", "smooth_stone": "a9a8a1",
    "light_gray_terracotta": "a2988f", "red_terracotta": "833c3b", "cyan_terracotta": "34595b",
    "green_terracotta": "586344", "smooth_quartz": "dcd2c2", "polished_blackstone": "36323b",
    "waxed_cut_copper": "b47d59", "ochre_froglight": "f3d1a0", "orange_stained_glass": "b7793e",
    "brown_stained_glass": "624c49", "tinted_glass": "343e4c", "moss_block": "616d4c",
    "azalea_leaves": "415942", "water": "597888", "deepslate_tiles": "383d48",
    "dark_oak_stairs": "62442d", "polished_diorite_stairs": "b9b3ac",
    "chain": "735f52", "polished_blackstone_wall": "403745",
    "scale:skin": "d4a580", "scale:hair": "372926", "scale:jacket": "72828d", "scale:trousers": "3d4c63",
}
VIEWS = (
    ("Isométrica", (-1,1,-1), None),
    ("Frente", (0,0,-1), None),
    ("Perfil", (1,0,0), None),
    ("Planta", (0,1,0), (1,0,0)),
)


@lru_cache(maxsize=None)
def font(size, face="body"):
    family={"title":"DejaVuSerif.ttf", "strong":"DejaVuSans-Bold.ttf", "body":"DejaVuSans.ttf"}[face]
    return ImageFont.truetype(family,size)


@lru_cache(maxsize=None)
def texture(root, material):
    namespace,path = material.split(":",1)
    if namespace == "cobbleroyale":
        with Image.open(root / ASSET / "textures" / (path+".png")) as image:
            return np.asarray(image.convert("RGBA"))
    color = TINT[material] if namespace == "scale" else TINT[path]
    rgba = bytes.fromhex(color) + bytes((255,))
    return np.frombuffer(rgba,dtype=np.uint8).reshape((1,1,4))


def camera(look, horizontal):
    look = np.array(look, dtype=np.float32)
    look /= np.linalg.norm(look)
    right = np.array(horizontal,dtype=np.float32) if horizontal else np.cross(
            np.array((0,1,0),dtype=np.float32),look)
    right /= np.linalg.norm(right)
    return np.stack((right, np.cross(right,look), look), axis=1)


def viewport(root, mesh, size, look, horizontal=None, framing=None, *, monochrome=False):
    width,height = size
    basis = camera(look,horizontal)
    view = mesh.positions @ basis
    fit = view if framing is None else framing.positions @ basis
    margin = 16
    low,high = fit[:, :, :2].min(axis=(0,1)), fit[:, :, :2].max(axis=(0,1))
    zoom = min((width-margin*2)/max(1,high[0]-low[0]), (height-margin*2)/max(1,high[1]-low[1]))
    screen = view[..., :2] * zoom + np.array((width/2,height/2),dtype=np.float32) - (low+high)*zoom/2
    u = screen[:,1]-screen[:,0]
    v = screen[:,3]-screen[:,0]
    det = u[:,0]*v[:,1]-u[:,1]*v[:,0]
    front = np.where(det > 1e-5)[0]
    if len(front) == 0:
        return Image.new("RGBA", size)
    normals = -np.cross(mesh.positions[:,1]-mesh.positions[:,0], mesh.positions[:,3]-mesh.positions[:,0])
    normals /= np.maximum(1e-12,np.linalg.norm(normals,axis=1,keepdims=True))
    strength = .68 + .39*np.maximum(0,normals @ np.array((-.38,.79,-.48))) \
                   + .15*np.maximum(0,normals @ np.array((.82,.43,-.33)))
    strength = np.where(mesh.shaded, strength, 1)
    mins = np.floor(screen.min(axis=1)).astype(int).clip(0, (width,height))
    maxs = np.ceil(screen.max(axis=1)).astype(int).clip(0, (width,height))
    # Depth test in view space. Transparent cutout pixels never modify depth.
    depth = np.full((height,width), -np.inf, dtype=np.float32)
    pixels = np.zeros((height,width,4),dtype=np.uint8)
    for j in front:
        x0,y0 = mins[j]
        x1,y1 = maxs[j]
        if x1<=x0 or y1<=y0:
            continue
        cy,cx = np.ogrid[y0:y1,x0:x1]
        dx = cx+.5-screen[j,0,0]
        dy = cy+.5-screen[j,0,1]
        a = (dx*v[j,1]-dy*v[j,0])/det[j]
        b = (u[j,0]*dy-u[j,1]*dx)/det[j]
        inside = (a>=0) & (a<=1) & (b>=0) & (b<=1)
        if not inside.any():
            continue
        z = view[j,0,2]+a*(view[j,1,2]-view[j,0,2])+b*(view[j,3,2]-view[j,0,2])
        local_depth = depth[y0:y1,x0:x1]
        inside &= z > local_depth
        if not inside.any():
            continue
        tex = texture(root,mesh.materials[j])
        aa, bb = a[inside], b[inside]
        uv = mesh.uv[j,0]+aa[:,None]*(mesh.uv[j,1]-mesh.uv[j,0])+bb[:,None]*(mesh.uv[j,3]-mesh.uv[j,0])
        ui = (uv[:,0]*tex.shape[1]/16).astype(int).clip(0,tex.shape[1]-1)
        vi = (uv[:,1]*tex.shape[0]/16).astype(int).clip(0,tex.shape[0]-1)
        layers = tex[vi,ui]
        keep = layers[:,3]>=128
        indices = np.nonzero(inside)
        yy,xx = indices[0][keep],indices[1][keep]
        local_depth[yy,xx] = z[yy,xx]
        base = 192 if monochrome else layers[keep,:3]
        rgb = np.rint(base*strength[j]).clip(0,255).astype(np.uint8)
        pixels[y0+yy,x0+xx,:3] = rgb
        pixels[y0+yy,x0+xx,3] = 255
    return Image.fromarray(pixels,"RGBA")


def canvas(size, title, sub):
    board=Image.new("RGB", size, PAPER)
    draw=ImageDraw.Draw(board)
    draw.line((26,22,size[0]-26,22),fill=GOLD,width=2)
    draw.text((27,34),title,fill=INK,font=font(31,"title"))
    draw.text((29,75),sub,fill=MUTED,font=font(13))
    return board,draw


def pane(board, draw, xy, size, art, label=None):
    x,y=xy
    w,h=size
    draw.rounded_rectangle((x,y,x+w-1,y+h-1),radius=8,fill=PANEL,outline=EDGE,width=1)
    board.paste(art,(x,y),art)
    if label:
        draw.text((x+12,y+10),label,fill=GOLD,font=font(13,"strong"))


def deck(mesh, at=None):
    lo = mesh.positions.min(axis=(0,1))
    hi = mesh.positions.max(axis=(0,1))
    offset = (hi[0]+3,0,lo[2]+4) if at is None else at
    return Mesh.join((mesh,human().transformed(offset=offset)))


def save(board, path):
    path.parent.mkdir(parents=True,exist_ok=True)
    board.save(path,format="WEBP",quality=91,method=5)


def individual(keys):
    for key in keys:
        doc=read(ROOT/MANIFEST/(key+".json"))
        mesh=assembly(ROOT,key)
        width,depth,height=doc["width_depth_height"]
        board,draw=canvas((1160,710),doc["name"],
                f"{width} × {depth} × {height} bloques  ·  Modelo Java  ·  Pose neutra  ·  Figura de escala de 1,8 bloques")
        primary = deck(mesh)
        art=viewport(ROOT,primary,(723,570),*VIEWS[0][1:])
        pane(board,draw,(28,112),(723,570),art,"Isométrica a escala")
        for i,(name,look,right) in enumerate(VIEWS[1:]):
            art=viewport(ROOT,mesh,(356,180),look,right)
            pane(board,draw,(776,112+195*i),(356,180),art,name)
        save(board, OUT/"modelos"/(key+".webp"))


def catalog_plate(keys):
    w,cols=1448,4
    card_w,card_h=335,195
    rows=(len(keys)+cols-1)//cols
    board,draw=canvas((w,124+rows*(card_h+15)), "Grand Royale  /  Colección V3.1",
                     "31 modelos Java · 17 juegos · 14 piezas de mobiliario")
    for index,key in enumerate(keys):
        doc=read(ROOT/MANIFEST/(key+".json"))
        row,col=divmod(index,cols)
        x,y=26+col*(card_w+18),108+row*(card_h+15)
        art=viewport(ROOT,assembly(ROOT,key),(card_w,card_h-24),*VIEWS[0][1:])
        pane(board,draw,(x,y),(card_w,card_h),art)
        draw.text((x+12,y+card_h-22),doc["name"],fill=INK,font=font(13,"strong"))
    save(board,OUT/"coleccion.webp")


def comparisons(keys, baseline):
    w,cols,cell_w,cell_h=1370,3,426,190
    rows=(len(keys)+cols-1)//cols
    board,draw=canvas((w,115+rows*(cell_h+13)), "Grand V3 → Grand V3.1",
            "Geometría Java de ambas revisiones · Misma cámara y escala en cada pareja")
    for index,key in enumerate(keys):
        row,col=divmod(index,cols)
        x,y=30+col*(cell_w+15),108+row*(cell_h+13)
        doc=read(ROOT/MANIFEST/(key+".json"))
        draw.text((x+1,y),doc["name"],fill=INK,font=font(14,"strong"))
        old,new=assembly(baseline,key,"baseline"),assembly(ROOT,key)
        framing=Mesh.join((old,new))
        for i,(root,model,label) in enumerate(((baseline,old,"V3"),(ROOT,new,"V3.1"))):
            size=(207,cell_h-28)
            art=viewport(root,model,size,*VIEWS[0][1:],framing=framing)
            pane(board,draw,(x+218*i,y+23),size,art,label)
    save(board, OUT/"comparativa-v3-v31.webp")


def poses():
    euro = roulette_pockets(False)[0]
    america = roulette_pockets(True)[0]
    boule = list(boule_pockets())
    cases = (
        ("slots","motion",0,"Tracción de la palanca y carretes"),
        ("slots","result",0,"Cuadrícula 3 × 3 de ejemplo"),
        ("coin_flip","result",0,"Cara corona · código 0"),
        ("coin_flip","result",1,"Cara emblema · código 1"),
        ("european_roulette","result",euro.index(17),"Casilla 17"),
        ("american_roulette","result",america.index(37),"Casilla 00"),
        ("boule","result",boule.index(5),"Sector 5"),
        ("chuck_a_luck","result",(2,4,6),"Dados 2 · 4 · 6"),
        ("mines","authored",13,"Prueba del estudio · bisagra y gema 13"),
        ("fan_tan","result",4,"Elevación de cubierta · sin cuentas"),
        ("limbo","result",500,"Lectura autorizable de 5,00"),
        ("crash","result",2314,"Muestra final de altitud 23,14"),
        ("blackjack","author_clip",0,"Clip de estudio · carta neutra"),
        ("poker","author_clip",0,"Clip de estudio · reparto comunitario"),
        ("hilo","author_clip",0,"Clip de estudio · giro de carta"),
        ("red_dog","author_clip",0,"Clip de estudio · atriles de límites"),
        ("andar_bahar","author_clip",0,"Clip de estudio · carta neutra central"),
        ("stud","author_clip",0,"Clip de estudio · carta del crupier"),
        ("omaha","author_clip",0,"Clip de estudio · reparto comunitario"),
    )
    board,draw=canvas((1400,112+218*len(cases)), "Grand Royale  /  Poses",
            "Datos sintéticos de inspección · Estado de reposo y muestra del mecanismo · Mines se mantiene cerrado en V3")
    for i,(key,scenario,result,label) in enumerate(cases):
        y=104+i*218
        doc=read(ROOT/MANIFEST/(key+".json"))
        draw.text((30,y),doc["name"],font=font(15,"strong"),fill=INK)
        idle,action=assembly(ROOT,key),assembly(ROOT,key,scenario,result)
        framing=Mesh.join((idle,action))
        look,right = ((0,0,-1),None) if key in ("slots","coin_flip","limbo") else VIEWS[0][1:]
        for x,mesh,tag in ((30,idle,"Reposo"),(713,action,label)):
            art=viewport(ROOT,mesh,(657,181),look,right,framing=framing)
            pane(board,draw,(x,y+23),(657,181),art,tag)
    save(board, OUT/"poses.webp")


def plan(key, levels):
    doc,cells=nbt_building(ROOT,key)
    width,_,depth=doc["size_xyz"]
    unit=7 if width<60 else 5
    w,h=width*unit,depth*unit
    board,draw=canvas((2*w+88,h+154),
            "Grand Royale Palace  /  Planos" if width>60 else "Salón Royale  /  Planos",
            f"{width} × {depth} bloques · Planta reconstruida de los segmentos NBT · Norte hacia arriba")
    scenarios=("#cc8e64","#7fac8f","#809fb6","#c285a7")
    for i,floor in enumerate(levels):
        x0,y0=29+i*(w+30),133
        draw.text((x0,106),"Planta baja" if i==0 else "Galería superior",font=font(16,"strong"),fill=INK)
        for x in range(width):
            for z in range(depth):
                base=cells.get((x,floor-1,z),{}).get("Name","")
                state=cells.get((x,floor,z),{}).get("Name","")
                mat=state if state.startswith("minecraft:") else base
                if mat.startswith("minecraft:"):
                    fill="#"+TINT[mat.split(":")[1]]
                    qx,qz=x0+x*unit,y0+z*unit
                    draw.rectangle((qx,qz,qx+unit-1,qz+unit-1),fill=fill)
        for place in doc["placements"]:
            lo,hi=place["bounding_box"]
            if lo[1] != floor:
                continue
            color=scenarios[3] if place["seats"] else scenarios[1]
            if "table_perch" in place["id"]:
                color=scenarios[0]
            draw.rectangle((x0+lo[0]*unit,y0+lo[2]*unit,
                            x0+(hi[0]+1)*unit-1,y0+(hi[2]+1)*unit-1),outline=color,width=2)
        for sx,sz,ex,ez,y in doc["routes"]["passages"]:
            if y==floor:
                draw.line((x0+(sx+.5)*unit,y0+(sz+.5)*unit,x0+(ex+.5)*unit,y0+(ez+.5)*unit),
                           fill=scenarios[2],width=2)
        draw.text((x0+7,y0+8),"N ↑",font=font(11,"strong"),fill=INK,stroke_width=2,stroke_fill=PAPER)
    save(board,OUT/"arquitectura"/(key+"-planos.webp"))


def architecture():
    for key,title,upper,cut in (("grand_royale_palace","Grand Royale Palace",10,19),
                                ("salon_royale","Salón Royale",9,18)):
        board,draw=canvas((1440,1270),title,
               "Segmentos NBT activos · Geometría Grand y materiales de bloque representados por su paleta")
        size=(1378,625)
        _,full=building_mesh(ROOT,key)
        art=viewport(ROOT,full,size,(-1,.8,-1.17))
        pane(board,draw,(31,110),size,art,"Exterior · vista desde la entrada")
        size=(680,484)
        for x,height,label in ((31,upper-1,"Corte bajo la galería"),(729,cut,"Corte bajo cubierta")):
            _,cutaway=building_mesh(ROOT,key,height)
            art=viewport(ROOT,cutaway,size,(-.85,1.5,-1))
            pane(board,draw,(x,758),size,art,label)
        save(board,OUT/"arquitectura"/(key+".webp"))
        plan(key,(1,upper))


def main():
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("section",choices=("models","poses","architecture","all"))
    parser.add_argument("--baseline",type=Path,help="Checkout of febd359, used for the paired plates")
    parser.add_argument("--model",action="append",help="Limit a model preview to an ID")
    args=parser.parse_args()
    keys=args.model or sorted(p.stem for p in (ROOT/MANIFEST).glob("*.json"))
    if args.section in ("models","all"):
        individual(keys)
        catalog_plate(keys)
        if args.baseline:
            comparisons(keys,args.baseline.resolve())
    if args.section in ("poses","all"):
        poses()
    if args.section in ("architecture","all"):
        architecture()


if __name__=="__main__":
    main()
