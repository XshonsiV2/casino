#!/usr/bin/env python3
"""Build seven Java merchant folios without changing their original cover artwork."""
import base64
import json
import uuid
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[2] / "src/main/resources/assets/cobbleroyale"
MODEL = ASSETS / "models/item"
TEXTURE = ASSETS / "textures/item"
SOURCES = HERE / "blockbench"
ORIGINALS = ("royale_species_contract", *(f"royale_contract_{name}" for name in
             ("eevee", "scyther", "dratini", "rotom", "ditto", "porygon")))
FACE = ("north", "east", "south", "west", "up", "down")
NAMESPACE = uuid.UUID("244b5677-2772-4e9d-a848-0d74f42bb405")
VIEWS = {
    "gui": {"rotation": [18, 206, -3], "scale": [.94, .94, .94]},
    "fixed": {"rotation": [0, 180, 0], "scale": [.91, .91, .91]},
    "ground": {"rotation": [0, 180, 0], "translation": [0, 2.15, 0], "scale": [.48, .48, .48]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 6, 0], "scale": [.61, .61, .61]},
    "firstperson_righthand": {"rotation": [5, 169, -10], "translation": [0, 1.6, 0], "scale": [.71, .71, .71]},
    "firstperson_lefthand": {"rotation": [5, 169, -10], "translation": [0, 1.6, 0], "scale": [.71, .71, .71]},
    "thirdperson_righthand": {"rotation": [55, 190, 1], "translation": [0, 1.7, .5], "scale": [.57, .57, .57]},
    "thirdperson_lefthand": {"rotation": [55, 190, 1], "translation": [0, 1.7, .5], "scale": [.57, .57, .57]},
}
UV_TILES = {"cover": 0, "velvet": 1, "paper": 2, "metal": 3, "spine": 4, "wax": 5, "cover_back": 6}
COLORS = [
    ("#28253b", "#404059", "#5d547b", "#8e79a0"),
    ("#20172d", "#35233d", "#524358", "#965c7c"),
    ("#82736b", "#c0ab88", "#e5ce9c", "#fff0c8"),
    ("#68414a", "#a06543", "#e7b363", "#fff0b7"),
    ("#32203a", "#52364c", "#87556a", "#c69e99"),
    ("#672344", "#954d78", "#bd7fa8", "#f7adc7"),
    ("#201a34", "#332b4b", "#594c68", "#ac8b7a"),
]


def identify(name):
    return str(uuid.uuid5(NAMESPACE, name))


def tile(material):
    index = UV_TILES[material]
    return 3 + 16 * (index % 4), 3 + 16 * (index // 4)


def material_atlas():
    bitmap = Image.new("RGBA", (64,64))
    for material, palette in zip(UV_TILES, COLORS):
        dark, mid, light, highlight = palette
        surface = Image.new("RGB", (10,10), mid)
        brush = ImageDraw.Draw(surface)
        brush.rectangle((0,0,9,9), outline=dark)
        brush.line((1,1,8,1), fill=highlight)
        brush.line((1,2,1,8), fill=light)
        brush.line((2,8,8,8), fill=dark)
        if material == "paper":
            for y in (3,5,7):
                brush.line((1,y,8,y), fill=light if y == 5 else dark)
        elif material == "cover_back":
            brush.polygon([(5,2),(8,5),(5,8),(2,5)], outline=light)
            brush.rectangle((4,4,5,5), fill=highlight)
        else:
            brush.point((3,3), fill=highlight)
            brush.point((6,4), fill=light)
            brush.point((4,7), fill=light)
        x, y = tile(material)
        for i in range(-3,13):
            for j in range(-3,13):
                pixel = surface.getpixel((max(0,min(9,i)), max(0,min(9,j))))
                bitmap.putpixel((x+i,y+j), (*pixel,255))
    return bitmap


def face(material):
    if material == "art":
        return {"uv": [0,0,16,16], "texture": "#art"}
    x, y = tile(material)
    return {"uv": [(x+.15)/4,(y+.15)/4,(x+9.85)/4,(y+9.85)/4], "texture": "#materials"}


def geometry():
    elements = []

    def cuboid(name, low, high, material, faces=FACE, tints=None):
        individual = {side: face(tints.get(side,material) if tints else material) for side in faces}
        elements.append({"name":name, "from":list(low), "to":list(high), "faces":individual})

    cuboid("Contratapa", (3.45,2.05,8.73), (12.65,13.95,9.38), "cover",
           tints={"south":"cover_back"})
    cuboid("Cuadernillos", (3.83,2.52,7.21), (12.20,13.52,8.74), "paper")
    cuboid("Tapa", (3.49,2.17,6.49), (12.56,13.86,7.33), "cover")
    # Raised binding protects the illustrated inset and catches light in hand.
    cuboid("Filete superior", (4.06,13.42,6.34), (11.83,13.64,6.49), "metal")
    cuboid("Filete inferior", (4.06,2.39,6.34), (11.83,2.63,6.49), "metal")
    cuboid("Guarda lateral", (12.08,2.79,6.36), (12.36,13.22,6.49), "metal")
    cuboid("Retrato y sello del contrato", (4.02,2.66,6.42), (12.03,13.40,6.47), "art", ["north"])
    cuboid("Lomo encuadernado", (3.23,2.24,6.59), (4.17,13.85,9.29), "spine")
    for y in (3.26, 7.95, 12.65):
        cuboid("Nervio del lomo", (3.10,y-.22,6.57), (4.20,y+.22,9.37), "metal")
    cuboid("Placa inferior del lomo", (3.00,4.05,7.11), (3.23,4.75,8.91), "metal")
    cuboid("Placa superior del lomo", (3.00,11.14,7.11), (3.23,11.84,8.91), "metal")
    for x in (3.55,11.97):
        for y in (2.23,13.24):
            cuboid("Esquinera", (x,y,6.39), (x+.54,y+.52,7.00), "metal")
    cuboid("Correa lateral", (11.79,6.77,6.32), (12.76,8.67,9.0), "velvet")
    cuboid("Cierre del folio", (11.78,7.03,6.13), (12.83,8.41,6.55), "metal")
    cuboid("Sello lacrado", (11.96,7.22,5.99), (12.66,8.23,6.13), "wax")

    return elements


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def texture(name, id):
    disk = TEXTURE / f"{name}.png"
    image = Image.open(disk)
    return {
        "path":disk.name,"name":disk.name,"folder":"item","namespace":"cobbleroyale","id":str(id),
        "width":image.width,"height":image.height,"uv_width":64,"uv_height":64,"particle":id==0,
        "visible":True,"mode":"bitmap","saved":True,"uuid":identify(name),
        "source":"data:image/png;base64,"+base64.b64encode(disk.read_bytes()).decode("ascii"),
    }


def generate():
    atlas = "royale_folio_binding"
    material_atlas().save(TEXTURE / (atlas + ".png"), optimize=True)
    elements = geometry()
    for identifier in ORIGINALS:
        write_json(MODEL / f"{identifier}.json", {
            "ambientocclusion": False, "gui_light":"side",
            "textures":{"materials":"cobbleroyale:item/"+atlas,"art":"cobbleroyale:item/"+identifier,
                        "particle":"#materials"},"elements":elements,"display":VIEWS,
        })
        editable = []
        for index, element in enumerate(elements):
            editable.append({
                "name":element["name"],"box_uv":False,"rescale":False,"locked":False,
                "from":element["from"],"to":element["to"],"autouv":0,"color":0,"origin":[8,8,8],
                "faces":{direction:{"uv":[round(v*4,4) for v in detail["uv"]],
                                    "texture":int(detail["texture"]=="#art")}
                         for direction,detail in element["faces"].items()},
                "type":"cube","uuid":identify(f"{identifier}:{index}"),
            })
        write_json(SOURCES/(identifier+".bbmodel"),{
            "meta":{"format_version":"4.10","model_format":"java_block","box_uv":False},
            "name":identifier,"model_identifier":"cobbleroyale:item/"+identifier,"visible_box":[1,1,0],
            "resolution":{"width":64,"height":64},"elements":editable,"outliner":[e["uuid"] for e in editable],
            "textures":[texture(atlas,0),texture(identifier,1)],"display":VIEWS,
        })
    print(f"{len(ORIGINALS)} folios: {len(elements)} cubos y {sum(len(e['faces']) for e in elements)} caras por modelo")


if __name__=="__main__":
    generate()
