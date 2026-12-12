#!/usr/bin/env python3
"""Exporta un inventario estático y reproducible de una revisión ya registrada por Git."""

import argparse
import csv
import gzip
import hashlib
import io
import json
import re
import struct
import subprocess
from collections import Counter
from pathlib import Path
from xml.sax.saxutils import escape

BASE = "ef339e0909003aa59362a2b6457f9cfaea0c0a89"
NAMESPACE = "src/main/resources/"
STRUCTURES = "data/cobbleroyale/grand_v3/structures/"
GAMES = {
    "slots": "Tragamonedas", "blackjack": "Blackjack", "european_roulette": "Ruleta europea",
    "american_roulette": "Ruleta americana", "poker": "Texas Hold’em", "coin_flip": "Cara o sello",
    "hilo": "Hi-Lo", "chuck_a_luck": "Chuck-a-Luck", "red_dog": "Red Dog", "fan_tan": "Fan-Tan",
    "andar_bahar": "Andar Bahar", "boule": "Boule", "stud": "Caribbean Stud", "mines": "Minas",
    "limbo": "Limbo", "crash": "Crash", "omaha": "Omaha",
}
PREFIXES = {
    "src/main/java/": "java_servidor_comun", "src/client/java/": "java_cliente",
    "src/test/java/": "junit", "src/gametest/java/": "gametest", "src/qa/java/": "cliente_qa",
}


def git(*args):
    return subprocess.check_output(["git", *args])


def files_at(revision):
    listing = git("ls-tree", "-r", "-z", revision, "--", "src", "gradle", "build.gradle",
                  "gradle.properties", "settings.gradle", ".github/workflows")
    entries = []
    for line in listing.rstrip(b"\x00").split(b"\x00"):
        if not line:
            continue
        info, path = line.split(b"\t", 1)
        _, kind, blob = info.decode().split()
        if kind == "blob":
            entries.append((path.decode(), blob))
    raw = io.BytesIO(subprocess.run(["git", "cat-file", "--batch"],
        input=("\n".join(blob for _, blob in entries) + "\n").encode(), capture_output=True, check=True).stdout)
    for path, identifier in entries:
        oid, kind, length = raw.readline().strip().decode().split()
        assert oid == identifier and kind == "blob"
        data = raw.read(int(length))
        assert raw.read(1) == b"\n"
        yield path, identifier, data


def classify(path):
    for prefix, category in PREFIXES.items():
        if path.startswith(prefix):
            return category
    if path.startswith("src/test/resources/"):
        return "fixture"
    if path.startswith("src/qa/resources/"):
        return "recurso_qa"
    if path.startswith("src/gametest/resources/"):
        return "recurso_gametest"
    loc = path.removeprefix(NAMESPACE)
    if path.startswith(NAMESPACE):
        if "/lang/" in loc:
            return "traduccion"
        if "/models/" in loc:
            return "modelo"
        if "/textures/" in loc:
            return "textura"
        if "/blockstates/" in loc:
            return "estado_bloque"
        if loc.endswith(".nbt"):
            return "plantilla_nbt"
        if "/sounds" in loc:
            return "sonido"
        if "/loot_table/" in loc:
            return "botin"
        if "/recipe/" in loc:
            return "receta"
        if "/merchants/" in loc:
            return "catalogo_comercial"
        if "/worldgen/" in loc:
            return "generacion"
        if "/grand_v3/" in loc:
            return "ensamblaje"
        return "otro_recurso"
    return "compilacion_config_ci"


def nbt(blob):
    stream = io.BytesIO(gzip.decompress(blob) if blob.startswith(b"\x1f\x8b") else blob)

    def unpack(fmt):
        return struct.unpack(">" + fmt, stream.read(struct.calcsize(">" + fmt)))[0]

    def text():
        return stream.read(unpack("H")).decode(errors="replace")

    def compound(kind):
        scalars = {1: "b", 2: "h", 3: "i", 4: "q", 5: "f", 6: "d"}
        if kind in scalars:
            return unpack(scalars[kind])
        if kind == 8:
            return text()
        if kind == 9:
            entry = unpack("b")
            return [compound(entry) for _ in range(unpack("i"))]
        if kind == 10:
            result = {}
            while field := unpack("b"):
                key = text()
                result[key] = compound(field)
            return result
        if kind in (7, 11, 12):
            return stream.read(unpack("i") * {7: 1, 11: 4, 12: 8}[kind])
        raise ValueError(f"Unknown NBT kind {kind}")

    assert unpack("b") == 10
    text()
    output = compound(10)
    assert stream.read(1) == b""
    return output


def metadata(path, data):
    if path.endswith((".json", ".mcmeta")):
        value = json.loads(data)
        if "/models/" in path:
            elements = value.get("elements", [])
            count = sum(len(c.get("faces", {})) for c in elements)
            return f"cubos={len(elements)};caras={count};parent={value.get('parent', '')}", value
        return f"llaves={len(value)}", value
    if path.endswith(".png"):
        assert data.startswith(b"\x89PNG\r\n\x1a\n") and data[12:16] == b"IHDR"
        return "%dx%d" % struct.unpack(">II", data[16:24]), None
    if path.endswith(".nbt"):
        tree = nbt(data)
        return "tam={};bloques={};entidades={};version={}".format("x".join(map(str, tree.get("size", []))),
                len(tree.get("blocks", [])), len(tree.get("entities", [])), tree.get("DataVersion", "")), tree
    if path.endswith(".java"):
        source = data.decode()
        declarations = re.findall(r"(?m)^\s*(?:(?:public|private|protected|static|final|abstract|sealed)\s+)*(?:class|enum|interface|record)\s+([A-Za-z0-9_]+)", source)
        return "lineas={};declaraciones={}".format(len(source.splitlines()), "|".join(declarations[:12])), None
    if path.endswith(".ogg"):
        assert data[:4] == b"OggS"
        return "contenedor=Ogg", None
    return "", None


def station_coordinates(source):
    groups = re.split(r'"(grand_royale_palace|salon_royale)", List\.of\(', source)
    for name, raw in zip(groups[1::2], groups[2::2]):
        for role, x, z, face in re.findall(
                r"new Station\(([A-Z_]+), (\d+), (\d+), Direction\.([A-Z]+),", raw):
            yield name, role.lower(), int(x), int(z), face.lower()


def table_label(part):
    for candidate in sorted(GAMES, key=len, reverse=True):
        if part == candidate + "_grand" or part == candidate:
            return GAMES[candidate]
    if part == "roulette_american_grand":
        return GAMES["american_roulette"]
    return ""


def plans(outputs, runtime, stations):
    rows = []
    for name in ("grand_royale_palace", "salon_royale"):
        meta = runtime[NAMESPACE + STRUCTURES + name + ".json"]
        x_len, height, z_len = meta["size_xyz"]
        width = 1140
        scale = min(710/x_len, 760/z_len)
        left, top = 40, 105
        height_px = max(900, int(z_len*scale+185))
        right = 830
        title = name.replace("_", " ").title()
        svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height_px}" viewBox="0 0 {width} {height_px}">',
            f'<rect width="{width}" height="{height_px}" fill="#181522"/>',
            f'<text x="40" y="50" fill="#fff1d7" font-size="31" font-family="sans-serif">{title}</text>',
            f'<text x="40" y="79" fill="#cbbcaa" font-size="15" font-family="sans-serif">{x_len} × {height} × {z_len} bloques · coordenadas locales · norte arriba</text>',
            f'<rect x="{left}" y="{top}" width="{x_len*scale:.2f}" height="{z_len*scale:.2f}" fill="#292337" stroke="#b38d50"/>']
        def coords(x,z):
            return left + x*scale, top + z*scale

        for x in range(0,x_len,8):
            cx,_ = coords(x,0)
            svg.append(f'<path d="M{cx:.1f} {top}v{z_len*scale:.1f}" stroke="#3d334d" stroke-width="1"/>')
        for z in range(0,z_len,8):
            _,cz = coords(0,z)
            svg.append(f'<path d="M{left} {cz:.1f}h{x_len*scale:.1f}" stroke="#3d334d" stroke-width="1"/>')
        for point in meta["placements"]:
            label = table_label(point["id"])
            x,y,z = point["root"]
            if label:
                rows.append([name, "mesa", point["id"], point["label"], x,y,z, point["facing"]])
                cx,cz = coords(x,z)
                svg.append(f'<circle cx="{cx:.1f}" cy="{cz:.1f}" r="4" fill="#edbd72"/>')
            elif any(token in point["label"] for token in ("reception","concierge","greeter","sign","wayfinding")):
                rows.append([name, "punto_interes", point["id"], point["label"], x,y,z, point["facing"]])
                cx,cz = coords(x,z)
                svg.append(f'<circle cx="{cx:.1f}" cy="{cz:.1f}" r="2.3" fill="#958eaa"/>')

        entry = meta.get("entry")
        if isinstance(entry, list) and len(entry) == 3:
            rows.append([name,"entrada","entrada","",*entry,""])
        for point, (x,y,z) in meta["routes"]["waypoints"].items():
            rows.append([name,"ruta",point,point,x,y,z,""])
            cx,cz=coords(x,z)
            svg.append(f'<circle cx="{cx:.1f}" cy="{cz:.1f}" r="3.4" fill="#7ee0c7"/>')
        storefronts = [station for station in stations if station[0] == name]
        assert len(storefronts)==8
        for i, ( _, seller, x, z, face) in enumerate(storefronts, 1):
            rows.append([name, "comerciante", seller, seller, x,1,z, face])
            cx,cz=coords(x,z)
            svg.append(f'<circle cx="{cx:.1f}" cy="{cz:.1f}" r="10" fill="#4d9ec0" stroke="#d9f9ff" stroke-width="1"/>')
            svg.append(f'<text x="{cx:.1f}" y="{cz+3.9:.1f}" text-anchor="middle" fill="#141a20" font-size="11" font-weight="bold" font-family="sans-serif">{i}</text>')
            svg.append(f'<text x="{right}" y="{150+26*i}" fill="#b9effe" font-size="16" font-family="sans-serif">{i}. {escape(seller.replace("_"," ").title())} ({x}, {z})</text>')
        svg += [f'<text x="{right}" y="145" fill="#fff1d7" font-size="20" font-family="sans-serif">Puestos comerciales</text>',
            f'<text x="{right}" y="420" fill="#edbd72" font-size="17" font-family="sans-serif">● Mesa de juego</text>',
            f'<text x="{right}" y="450" fill="#7ee0c7" font-size="17" font-family="sans-serif">● Hito de circulación</text>',
            f'<text x="{right}" y="480" fill="#bbb3c8" font-size="17" font-family="sans-serif">● Señal o punto de interés</text>',
            f'<text x="{right}" y="535" fill="#cbbcaa" font-size="13" font-family="sans-serif">Plano derivado de anclajes y plantillas.</text>',
            f'<text x="{right}" y="556" fill="#cbbcaa" font-size="13" font-family="sans-serif">Ver CSV para identificar cada mesa.</text>',
            "</svg>"]
        (outputs / (name + ".svg")).write_text("\n".join(svg)+"\n", encoding="utf-8")
    write_csv(outputs / "puntos-planos.csv", ("edificio","tipo","id","label","x","y","z","frente"),rows)
    return Counter((row[0], row[1]) for row in rows)


def write_csv(path, columns, rows):
    with path.open("w", encoding="utf-8", newline="") as out:
        writer = csv.writer(out, lineterminator="\n")
        writer.writerow(columns)
        writer.writerows(rows)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--revision", default=BASE)
    parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parent)
    args=parser.parse_args()
    args.output.mkdir(parents=True,exist_ok=True)
    files, runtime, issues = [], {}, []
    for path, blob, data in files_at(args.revision):
        try:
            info,obj=metadata(path,data)
        except (ValueError, AssertionError, struct.error, UnicodeDecodeError) as failure:
            issues.append({"path":path,"problem":str(failure) or "firma o formato no reconocido"})
            info,obj="ERROR",None
        if obj is not None and path.startswith(NAMESPACE):
            runtime[path]=obj
        files.append((classify(path),path,len(data),blob,hashlib.sha256(data).hexdigest(),info))
    write_csv(args.output/"inventario-archivos.csv",("familia","ruta","bytes","git_blob","sha256","metadatos"),files)
    catalog=[]
    for path,value in runtime.items():
        if path.endswith(("exclusive_offers.json","rotating_native_offers.json","rotating_royale_offers.json")):
            catalog.extend(value["entries"])
    locs={code:runtime[NAMESPACE+f"assets/cobbleroyale/lang/{code}.json"] for code in ("en_us", "es_es","es_mx")}
    translations=sorted(set.union(*(set(locale) for locale in locs.values())))
    write_csv(args.output/"inventario-textos.csv",("clave",*locs),
              [(key,*(locale.get(key,"") for locale in locs.values())) for key in translations])
    station_java="src/main/java/com/xshonsi/cobbleroyale/mc/world/GrandMerchantStations.java"
    stations=list(station_coordinates(git("show",f"{args.revision}:{station_java}").decode()))
    point_counts=plans(args.output,runtime,stations)
    declared=runtime[NAMESPACE+"fabric.mod.json"]
    content={
      "revision": git("rev-parse",args.revision).decode().strip(),
      "archivos_total":len(files),"categorias":dict(sorted(Counter(f[0] for f in files).items())),
      "json_png_nbt_ogg_con_problemas":issues,
      "dependencias_declaradas":declared["depends"],"sugeridas":declared["suggests"],
      "localizacion":{name:{"claves":len(locale),"faltantes":sorted(set(translations)-set(locale))}
                      for name,locale in locs.items()},
      "ofertas":len(catalog),"roles":dict(sorted(Counter(o["role"] for o in catalog).items())),
      "dependencias_catalogo":dict(sorted(Counter(o["dependency"] for o in catalog).items())),
      "puntos_planos":{f"{name}/{category}":count for (name,category),count in sorted(point_counts.items())},
      "nbt":[{"ruta":path,"tam":v.get("size"),"bloques":len(v.get("blocks",[])),
             "entidades":[e.get("nbt",{}).get("id","desconocida") for e in v.get("entities",[])]}
             for path,v in runtime.items() if path.endswith(".nbt")],
    }
    (args.output/"inventario-resumen.json").write_text(json.dumps(content,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(f"{len(files)} archivos, {len(catalog)} ofertas, {len(translations)} claves y {len(stations)} puestos")


if __name__ == "__main__":
    main()
