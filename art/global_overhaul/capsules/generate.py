#!/usr/bin/env python3
"""Generate the six Java 1.21.1 capsule models, pixel atlases and editable Blockbench sources."""
import base64
import json
import uuid
from pathlib import Path

from PIL import Image, ImageDraw, ImageColor

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
ASSETS = ROOT / "src/main/resources/assets/cobbleroyale"
SIZE = 64
DIRECTIONS = ["north", "east", "south", "west", "up", "down"]
SIDES = DIRECTIONS[:4]
NAMESPACE = uuid.UUID("5edb0576-bb83-4018-8685-e304852ee65a")

# These tiles are sampled per face. Each material has two gutters around its ten-pixel tile.
MATERIALS = [
    "shell", "lower", "belt", "trim",
    "core", "trim_top", "seam", "dome",
    "lower_end", "crystal", "latch", "hardware",
]
PALETTES = {
    "common": (
        ("#701d2c", "#c33c48", "#f56965", "#ffc09e"),
        ("#7b849a", "#c3cbd8", "#e8e7df", "#fff4d5"),
        ("#16172a", "#24293d", "#3d465c", "#73819a"),
        ("#60637a", "#a2abba", "#c7d9df", "#eefcff"),
        ("#93223a", "#ec675a", "#ffb472", "#fff1ac"),
        "disc",
    ),
    "uncommon": (
        ("#102c32", "#135e4a", "#248c65", "#78d7ac"),
        ("#3b535f", "#7293a2", "#acc7cc", "#e3f1df"),
        ("#122b36", "#21484c", "#2a6b56", "#699477"),
        ("#526d81", "#98b1c6", "#c3e2d6", "#f1ffeb"),
        ("#19564c", "#3dbb8b", "#8bf5b2", "#dbffdd"),
        "diamond",
    ),
    "rare": (
        ("#15213d", "#233f7b", "#356bc2", "#70b7ef"),
        ("#131f40", "#213661", "#324e94", "#7091d4"),
        ("#352744", "#583d43", "#9a674a", "#c28d54"),
        ("#5f3c48", "#ba7b46", "#edb85c", "#ffeb94"),
        ("#28618a", "#5abbd0", "#a4f8ed", "#f7ffe8"),
        "star",
    ),
    "bonus": (
        ("#6e4774", "#a76d9c", "#e6a3c4", "#ffcde0"),
        ("#8c729b", "#c9b3d7", "#f2dfd9", "#fffaef"),
        ("#604476", "#805680", "#c285a8", "#f1c6d2"),
        ("#8a67a3", "#d894b7", "#f9c6cf", "#fff5ed"),
        ("#6379ae", "#8ddad3", "#f8c2e0", "#ffffec"),
        "bow",
    ),
    "ultrarare": (
        ("#141627", "#262341", "#403365", "#7960a5"),
        ("#121321", "#26273b", "#393751", "#685e7c"),
        ("#181624", "#2e2442", "#4b3567", "#75558b"),
        ("#3b2b5b", "#7254a5", "#b184d7", "#ebc7f5"),
        ("#452f79", "#865ac2", "#c088ed", "#f2ceff"),
        "rune",
    ),
    "legendary": (
        ("#14121c", "#272436", "#403749", "#7b6461"),
        ("#121421", "#262532", "#3c3b49", "#625b68"),
        ("#302340", "#61432f", "#9f7039", "#daaa58"),
        ("#644033", "#b4773c", "#f6c45d", "#fff1ab"),
        ("#884333", "#ed8b39", "#ffd666", "#ffffc7"),
        "crown",
    ),
}

# All inputs are expressed in Minecraft model pixels, Y up and Z north toward the button.
PROFILES = {
    "common": {
        "base": [(2.75, 4.0, 3.8, 3.8, "lower"), (4.0, 6.2, 5.0, 5.0, "lower"),
                 (6.2, 7.7, 5.6, 5.6, "lower")],
        "lid": [(8.12, 9.73, 5.6, 5.6, "shell"), (9.73, 12.0, 5.0, 5.0, "shell"),
                (12.0, 13.35, 3.65, 3.65, "shell")],
        "collar": (7.64, 8.13, 5.73, 5.73),
        "corner": 1.45,
        "button": (2.38, 7.93, 1.46),
    },
    "uncommon": {
        "base": [(2.8, 3.75, 3.95, 3.7, "trim"), (3.75, 6.0, 4.4, 4.25, "lower"),
                 (6.0, 7.75, 5.15, 4.7, "lower")],
        "lid": [(8.2, 10.15, 5.15, 4.7, "shell"), (10.15, 12.35, 4.55, 4.2, "shell"),
                (12.35, 13.05, 4.2, 3.8, "trim"), (13.05, 13.85, 3.0, 2.9, "dome")],
        "collar": (7.68, 8.21, 5.36, 4.92),
        "corner": 1.30,
        "button": (3.15, 7.91, 1.46),
    },
    "rare": {
        "base": [(2.5, 3.35, 3.9, 3.7, "trim"), (3.35, 5.95, 4.85, 4.25, "lower"),
                 (5.95, 7.75, 5.55, 4.5, "lower")],
        "lid": [(8.15, 10.0, 5.35, 4.5, "shell"), (10.0, 11.75, 4.5, 3.9, "shell"),
                (11.75, 13.1, 3.6, 3.3, "shell"), (13.1, 13.9, 2.15, 2.25, "dome")],
        "collar": (7.52, 8.22, 5.65, 4.78),
        "corner": 1.30,
        "button": (3.22, 7.96, 1.58),
    },
    "bonus": {
        "base": [(3.0, 4.45, 4.55, 3.35, "lower"), (4.45, 6.25, 5.65, 4.15, "lower"),
                 (6.25, 7.8, 6.05, 4.6, "lower")],
        "lid": [(8.3, 9.75, 6.05, 4.6, "shell"), (9.75, 11.35, 5.65, 4.15, "shell"),
                (11.35, 12.75, 4.5, 3.45, "dome")],
        "collar": (7.75, 8.35, 6.17, 4.82),
        "corner": 1.5,
        "button": (3.16, 8.00, 1.48),
    },
    "ultrarare": {
        "base": [(2.75, 3.65, 4.4, 3.55, "belt"), (3.65, 5.8, 5.0, 4.25, "lower"),
                 (5.8, 7.65, 5.7, 4.75, "lower")],
        "lid": [(8.22, 10.15, 5.65, 4.75, "shell"), (10.15, 11.7, 4.7, 3.95, "shell"),
                (11.7, 12.4, 3.45, 2.95, "dome")],
        "collar": (7.56, 8.25, 5.82, 4.95),
        "corner": 1.22,
        "button": (3.02, 7.96, 1.58),
    },
    "legendary": {
        "base": [(2.45, 3.35, 4.43, 3.85, "trim"), (3.35, 5.25, 5.0, 4.4, "lower"),
                 (5.25, 7.6, 5.9, 4.95, "lower")],
        "lid": [(8.2, 9.45, 5.85, 4.95, "shell"), (9.45, 10.75, 5.0, 4.6, "shell"),
                (10.75, 11.7, 4.35, 3.85, "dome")],
        "collar": (7.55, 8.24, 6.08, 5.12),
        "corner": 1.5,
        "button": (2.82, 7.96, 1.78),
    },
}

TRANSFORMS = {
    "gui": {"rotation": [27, 212, 0], "scale": [.93, .93, .93]},
    "fixed": {"rotation": [0, 180, 0], "scale": [.95, .95, .95]},
    "ground": {"translation": [0, 2.5, 0], "scale": [.49, .49, .49]},
    "head": {"translation": [0, 7.25, 0], "scale": [.75, .75, .75]},
    "firstperson_righthand": {"rotation": [3, 164, -12], "translation": [1.2, 2.4, -.1], "scale": [.91, .91, .91]},
    "firstperson_lefthand": {"rotation": [3, 164, -12], "translation": [1.2, 2.4, -.1], "scale": [.91, .91, .91]},
    "thirdperson_righthand": {"rotation": [64, 192, -5], "translation": [0, 2.1, .8], "scale": [.66, .66, .66]},
    "thirdperson_lefthand": {"rotation": [64, 192, -5], "translation": [0, 2.1, .8], "scale": [.66, .66, .66]},
}

SHAPES = {
    "disc": ["..++++..", ".+oooo+.", "+oooooo+", "+ooOOoo+", "+ooOOoo+", "+oooooo+", ".+oooo+.", "..++++.."],
    "diamond": ["...++...", "..+oo+..", ".+oooo+.", "+ooOOoo+", "+ooOOoo+", ".+oooo+.", "..+oo+..", "...++..."],
    "star": ["...++...", "...oo...", ".+.oo.+.", "+ooOOoo+", ".ooOOoo.", "..+oo+..", ".+o..o+.", "........"],
    "bow": ["oo....oo", "+oo..oo+", "+ooOOoo+", ".+oOOo+.", "..++++..", "..o..o..", ".o....o.", "........"],
    "rune": ["...oo...", "..+oo+..", ".+o..o+.", "oo..o.oo", "oo.o..oo", ".+o..o+.", "..+oo+..", "...oo..."],
    "crown": ["........", "o..oo..o", "o+.oo.+o", "ooOOOOoo", ".ooOOoo.", ".oooooo.", ".++++++.", "........"],
}


def stable_id(key):
    return str(uuid.uuid5(NAMESPACE, key))


def tidy(value):
    return round(value, 4)


def tile_position(material):
    index = MATERIALS.index(material)
    return 3 + 16 * (index % 4), 3 + 16 * (index // 4)


def mix(a, b, ratio):
    left, right = (ImageColor.getrgb(value) for value in (a, b))
    return tuple(round(x * (1 - ratio) + y * ratio) for x, y in zip(left, right))


def atlas(tier):
    shell, lower, belt, trim, core, symbol = PALETTES[tier]
    colors = [shell, lower, belt, trim, core, trim, belt, shell, lower, core, trim, belt]
    image = Image.new("RGBA", (SIZE, SIZE))
    for index, (material, stops) in enumerate(zip(MATERIALS, colors)):
        shade, mid, light, flare = stops
        tile = Image.new("RGB", (10, 10), mid)
        brush = ImageDraw.Draw(tile)
        if material in {"shell", "lower", "dome", "lower_end"}:
            brush.line([(0, 0), (9, 0)], fill=light)
            brush.line([(0, 1), (0, 8)], fill=mix(mid, light, .48))
            brush.line([(0, 9), (9, 9)], fill=shade)
            brush.line([(9, 1), (9, 8)], fill=mix(mid, shade, .68))
            brush.line([(2, 1), (6, 1)], fill=mix(mid, light, .3))
            brush.point([(1, 1), (2, 1), (2, 2), (7, 2), (4, 7), (6, 7)], fill=mix(mid, light, .16))
            if material == "dome":
                for coordinate in ((3, 3), (6, 3), (3, 6), (6, 6)):
                    brush.point(coordinate, fill=mix(light, flare, .28))
                brush.rectangle((4, 4, 5, 5), fill=light)
        elif material in {"belt", "seam", "hardware"}:
            brush.line([(0, 0), (9, 0)], fill=light)
            brush.line([(0, 2), (9, 2)], fill=shade)
            brush.line([(0, 7), (9, 7)], fill=shade)
            brush.line([(0, 9), (9, 9)], fill=light)
            for x in (1, 4, 5, 8):
                brush.point((x, 5), fill=flare)
            if material == "seam":
                brush.line([(0, 4), (9, 4)], fill=shade)
        elif material in {"trim", "trim_top", "latch"}:
            brush.rectangle((0, 0, 9, 9), outline=shade)
            brush.line([(1, 1), (8, 1)], fill=flare)
            brush.line([(1, 2), (1, 8)], fill=light)
            brush.line([(2, 8), (8, 8)], fill=shade)
            brush.line([(8, 2), (8, 7)], fill=mix(mid, shade, .55))
            brush.line([(2, 3), (7, 3)], fill=light)
            if material == "latch":
                brush.rectangle((2, 3, 7, 7), fill=mix(mid, shade, .4))
                brush.line([(3, 4), (6, 4)], fill=light)
                brush.point([(2, 5), (7, 5)], fill=flare)
            if material == "trim_top":
                brush.rectangle((3, 3, 6, 6), fill=mix(mid, shade, .35))
                brush.line([(4, 4), (5, 4)], fill=flare)
        elif material in {"core", "crystal"}:
            brush.rectangle((0, 0, 9, 9), fill=shade)
            if material == "core":
                for y, row in enumerate(SHAPES[symbol], 1):
                    for x, value in enumerate(row, 1):
                        if value != ".":
                            brush.point((x, y), fill={"+": mid, "o": light, "O": flare}[value])
            else:
                brush.polygon([(4, 0), (8, 3), (9, 7),(6, 9),(1, 8),(0, 5)], fill=mid)
                brush.polygon([(4, 0), (6, 3), (5, 7), (1, 8),(0, 5)], fill=light)
                brush.line([(4, 1), (5, 3), (4, 5)], fill=flare)
                brush.point((7, 5), fill=shade)

        x, y = tile_position(material)
        # Edge extension gives nearest/mipmap samples a matching color outside the chosen UV.
        for u in range(-3, 13):
            for v in range(-3, 13):
                image.putpixel((x + u, y + v), tile.getpixel((min(max(u, 0), 9), min(max(v, 0), 9))) + (255,))
    return image


def box(group, name, low, high, material, enabled=DIRECTIONS, rotation=None, accents=None):
    faces = {}
    for direction in enabled:
        value = accents.get(direction, material) if accents else material
        x, y = tile_position(value)
        faces[direction] = {"uv": [(x + .15) / 4, (y + .15) / 4, (x + 9.85) / 4, (y + 9.85) / 4], "texture": "#shell"}
    row = {"name": name, "from": list(low), "to": list(high), "faces": faces}
    if rotation is not None:
        axis, angle, origin = rotation
        row["rotation"] = {"origin": list(origin), "axis": axis, "angle": angle}
    group.append(row)


def band(group, name, y0, y1, rx, rz, corner, material, *, upper="dome", lower="lower_end", omit=None):
    x0, x1, z0, z1 = 8 - rx, 8 + rx, 8 - rz, 8 + rz
    tints = {"up": upper, "down": lower}
    enabled = [face for face in DIRECTIONS if face != omit]
    box(group, name + " · ancho", (x0,y0,z0 + corner), (x1,y1,z1 - corner), material, enabled, accents=tints)
    box(group, name + " · frente", (x0 + corner,y0,z0), (x1 - corner,y1,z0 + corner), material,
        [face for face in enabled if face != "south"], accents=tints)
    box(group, name + " · fondo", (x0 + corner,y0,z1 - corner), (x1 - corner,y1,z1), material,
        [face for face in enabled if face != "north"], accents=tints)


def capsule(tier):
    p = PROFILES[tier]
    base, lid = [], []
    # Each lower ring lies fully under the next ring, so only the topmost cap is visible.
    for index, (y0, y1, rx, rz, surface) in enumerate(p["base"]):
        exposed = index == len(p["base"])-1
        band(base, f"Base {index + 1}", y0, y1, rx, rz, p["corner"], surface,
             upper="lower_end" if surface == "lower" else "trim_top", omit=None if exposed else "up")
    for index, (y0, y1, rx, rz, surface) in enumerate(p["lid"]):
        band(lid, f"Tapa {index + 1}", y0, y1, rx, rz, p["corner"], surface,
             upper="dome" if surface == "shell" else "trim_top", lower="seam",
             omit="down" if index else None)

    band(base, "Junta de apertura", *p["collar"], p["corner"], "seam", upper="belt", lower="belt")
    button_z, by, br = p["button"]
    box(base, "Cierre · reborde", (8-br,by-br+.1,button_z-.49), (8+br,by+br,button_z+.25), "trim")
    box(base, "Cierre · montura", (8-br+.20,by-br+.30,button_z-.73), (8+br-.20,by+br-.20,button_z-.47), "latch")
    box(base, "Cierre · botón esmaltado", (8-br+.48,by-br+.56,button_z-.91), (8+br-.48,by+br-.50,button_z-.68), "core")
    box(base, "Cierre posterior", (6.55,7.19,16-button_z-.16),(9.45,8.5,16-button_z+.56), "hardware")
    box(base, "Núcleo de apertura", (6.75,8.18,6.75),(9.25,9.22,9.25), "crystal",
        accents={"up":"core"})

    # The catches belong entirely to the base so the lid clears them when it opens.
    _, _, rx, rz = p["collar"]
    for sign in (-1, 1):
        x = 8 + sign * (rx - p["corner"] - .5)
        z = 8 - rz
        box(base, f"Remache de la junta {sign}", (x-.37, by-.56, z-.29),
            (x+.37, by+.12, z), "trim", enabled=("north", "east", "west", "up", "down"))
    if tier in ("common", "rare", "bonus"):
        y0, _, crown_x, crown_z, _ = p["lid"][-1]
        for sign in (-1, 1):
            x = 8 + sign * (crown_x - p["corner"] + .08)
            z = 8 - crown_z
            box(lid, f"Pestaña de la corona {sign}", (x-.32, y0+.04, z-.24),
                (x+.32, y0+.37, z), "trim_top", enabled=("north", "east", "west", "up", "down"))

    if tier == "uncommon":
        for sx in (-1, 1):
            x = 8 + sx*4.52
            box(lid, f"Bandolera plateada {sx}", (x-.45,8.8,6.1),(x+.45,12.2,9.9),"trim", accents={"up":"trim_top"})
            box(base, f"Placa de anclaje {sx}", (x-.62,5.2,6.5),(x+.62,7.24,9.5),"hardware")
    elif tier == "rare":
        for sx in (-1, 1):
            x = 8 + sx*4.34
            box(lid, f"Aleta de latón {sx}", (x-.43,8.73,5.31),(x+.43,11.65,10.69), "trim",
                rotation=("z", -sx*22.5, (x,9,8)))
        box(lid, "Bisel del zafiro", (5.45,12.8,6.6),(10.55,13.15,9.4), "trim_top")
    elif tier == "bonus":
        for sx in (-1, 1):
            x = 8 + sx*2.6
            box(lid, f"Lazo nacarado {sx}", (x-1.38,12.67,6.21),(x+1.38,13.8,9.79), "trim",
                rotation=("y", sx*22.5, (x,13,8)), accents={"up":"crystal"})
            box(base, f"Lente irisada {sx}", (8+sx*5.64-.43,7,7.11),(8+sx*5.64+.43,8.42,8.89), "crystal")
        box(lid, "Nudo", (7.25,12.63,7.02),(8.75,13.6,8.98), "core")
    elif tier == "ultrarare":
        for index, (x, z, length, angle) in enumerate(((5.25,7.45,2.55,-22.5),(8.15,8.0,3.1,22.5),(10.9,8.88,2.18,-22.5))):
            box(lid, f"Pie arcano {index + 1}", (x-.88,11.24,z-.82),(x+.88,12.13,z+.82), "trim_top")
            box(lid, f"Fragmento facetado {index + 1}", (x-.57,11.92,z-.52),(x+.57,11.92+length,z+.52), "crystal",
                rotation=("z", angle, (x,11.92,z)))
        for sx in (-1, 1):
            x = 8 + sx*5.3
            box(base, f"Garra de obsidiana {sx}", (x-.5,5.16,6.35),(x+.5,8.02,9.65), "belt",
                rotation=("z", -sx*22.5, (x,7.4,8)))
    elif tier == "legendary":
        box(lid, "Cámara de oro", (5.3,11.5,5.3),(10.7,12.1,10.7), "trim_top")
        box(lid, "Prisma central", (6.91,11.96,6.91),(9.09,13.8,9.09), "crystal", accents={"up":"core"})
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = 8 + sx*3.25, 8 + sz*3.25
                box(lid, f"Pilar del relicario {sx}, {sz}", (x-.47,9.38,z-.47),(x+.47,12.32,z+.47), "trim",
                    rotation=("z", -sx*22.5, (x,10.75,z)), accents={"up":"trim_top"})
            x = 8 + sx*5.3
            box(base, f"Abrazadera dorada {sx}", (x-.61,5.23,6.1),(x+.61,7.93,9.9), "trim",
                rotation=("z", -sx*22.5, (x,6.66,8)))
    return base, lid


def runtime_model(tier, geometry, *, animation_variants=False):
    name = f"royale_capsule_{tier}"
    model = {
        "ambientocclusion": False,
        "gui_light": "side",
        "textures": {"shell": f"cobbleroyale:item/{name}", "particle": "#shell"},
        "elements": geometry,
        "display": TRANSFORMS,
    }
    if animation_variants:
        model["overrides"] = [
            {"predicate": {"custom_model_data": 6101}, "model": f"cobbleroyale:item/capsule/{tier}_base"},
            {"predicate": {"custom_model_data": 6102}, "model": f"cobbleroyale:item/capsule/{tier}_lid"},
        ]
    return model


def editable_model(tier, base, lid, bitmap):
    name = f"royale_capsule_{tier}"
    elements, groups = [], []
    for label, part in [("Base, cierre y núcleo", base), ("Tapa y ornamentos", lid)]:
        ids = []
        for entry in part:
            cube_id = stable_id(f"{tier}:{label}:{entry['name']}")
            cube = {
                "name": entry["name"], "box_uv": False, "rescale": False, "locked": False,
                "from": entry["from"], "to": entry["to"], "autouv": 0, "color": 0,
                "origin": [8,8,8], "type": "cube", "uuid": cube_id,
                "faces": {face: {"uv": [tidy(value * 4) for value in spec["uv"]], "texture": 0} for face, spec in entry["faces"].items()},
            }
            if "rotation" in entry:
                rot = entry["rotation"]
                cube["rotation"] = [rot["angle"] if axis == rot["axis"] else 0 for axis in "xyz"]
                cube["origin"] = rot["origin"]
            elements.append(cube)
            ids.append(cube_id)
        groups.append({"name": label, "origin": [8,8,8], "uuid": stable_id(f"{tier}:{label}"), "children": ids,
                       "export": True, "isOpen": True})
    return {
        "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
        "name": name, "model_identifier": f"cobbleroyale:item/{name}", "visible_box": [1,1,0],
        "resolution": {"width": SIZE, "height": SIZE}, "elements": elements, "outliner": groups,
        "display": TRANSFORMS, "textures": [{
            "path": f"{name}.png", "name": f"{name}.png", "folder": "item", "namespace": "cobbleroyale",
            "id": "0", "width": SIZE, "height": SIZE, "uv_width": SIZE, "uv_height": SIZE, "particle": True,
            "visible": True, "mode": "bitmap", "saved": True, "uuid": stable_id(name),
            "source": "data:image/png;base64," + base64.b64encode(bitmap).decode("ascii"),
        }],
    }


def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def generate():
    models, textures = ASSETS / "models/item", ASSETS / "textures/item"
    for tier in PALETTES:
        basename = f"royale_capsule_{tier}"
        texture = textures / f"{basename}.png"
        atlas(tier).save(texture, optimize=True)
        base, lid = capsule(tier)
        write_json(models / f"{basename}.json", runtime_model(tier, base + lid, animation_variants=True))
        write_json(models / "capsule" / f"{tier}_base.json", runtime_model(tier, base))
        write_json(models / "capsule" / f"{tier}_lid.json", runtime_model(tier, lid))
        write_json(HERE / "blockbench" / f"{basename}.bbmodel", editable_model(tier, base, lid, texture.read_bytes()))
        quads = sum(len(row["faces"]) for row in base + lid)
        print(f"{tier:10s} {len(base + lid):2d} boxes  {quads:3d} quads")


if __name__ == "__main__":
    generate()
