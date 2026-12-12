#!/usr/bin/env python3
"""Rebuild the original pin artwork and audited Royale catalogue from the editable motif drawings."""
import argparse
import csv
import gzip
import json
import re
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageColor, ImageDraw, ImageFilter, ImageFont

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
RESOURCES = ROOT / 'src/main/resources'
ASSETS = RESOURCES / 'assets/cobbleroyale'
MERCHANTS = RESOURCES / 'data/cobbleroyale/merchants'
PREVIOUS_AUDIT = HERE.parent.parent / 'v1.0.0-merchant-specialties'
LOCALES = ('en_us', 'es_es', 'es_mx')
GRADES = {
    'COMMON': (18, 24), 'UNCOMMON': (10, 16), 'RARE': (6, 10),
    'EPIC': (3, 6), 'LEGENDARY': (2, 3), 'EXCLUSIVE': (1, 2),
}


def source_rows(name):
    return (line.split('|') for line in (HERE / name).read_text(encoding='utf-8').splitlines()
            if line and not line.startswith('#'))


def engrave(palette, layers):
    """Add a two-tone die-cut brass edge to each original, full-size enamel drawing."""
    color = [ImageColor.getrgb('#' + entry) + (255,) for entry in palette.split(',')]
    enamel = Image.new('RGBA', (32, 32))
    draw = ImageDraw.Draw(enamel)
    for layer in layers.split(';'):
        brush, *coordinates = layer.split()
        brush_type, color_index = brush[0], int(brush[1:])
        coordinates = [int(point) + 1 for point in coordinates]
        if brush_type == 'e':
            draw.ellipse(coordinates, fill=color[color_index])
        elif brush_type == 'r':
            draw.rectangle(coordinates, fill=color[color_index])
        elif brush_type == 'p':
            draw.polygon(coordinates, fill=color[color_index])
        elif brush_type == 'l':
            draw.line(coordinates, fill=color[color_index], width=2)
        else:
            raise ValueError(f'Unsupported pin brush {brush_type}')
    silhouette = enamel.getchannel('A')
    border = silhouette.filter(ImageFilter.MaxFilter(5))
    bevel = silhouette.filter(ImageFilter.MaxFilter(3))
    pin = Image.new('RGBA', enamel.size)
    for y in range(32):
        for x in range(32):
            if not border.getpixel((x, y)):
                continue
            highlighted = bool(x < 31 and y < 31 and silhouette.getpixel((x + 1, y + 1)))
            edge = (250, 222, 152, 255) if highlighted else (173, 111, 66, 255)
            pin.putpixel((x, y), edge if bevel.getpixel((x, y)) else (62, 42, 60, 255))
    return Image.alpha_composite(pin, enamel)


def offer(role, suffix, product, rarity, price, stock, weight, note):
    return dict(sourceRowIndex=0, offerId=f'{role}_{suffix}', role=role, tradeClass='CD_FOR_ITEM',
                rewardItemId=f'cobbleroyale:{product}', variant='', quantity=1, priceCd=price,
                maxStock=stock, dependency='cobbleroyale', rarity=rarity, weight=weight, notes=note)


def resolved_geometry(path):
    model = json.loads(path.read_text(encoding='utf-8'))
    while 'elements' not in model and model.get('parent', '').startswith('cobbleroyale:'):
        parent = model['parent'].removeprefix('cobbleroyale:')
        model = json.loads((ASSETS / f'models/{parent}.json').read_text(encoding='utf-8'))
    if not model.get('elements'):
        raise ValueError(f'Missing 3D geometry: {path}')
    for texture in model.get('textures', {}).values():
        if texture.startswith('cobbleroyale:'):
            spritesheet = ASSETS / f'textures/{texture.removeprefix("cobbleroyale:")}.png'
            if not spritesheet.is_file():
                raise ValueError(f'Missing 3D texture: {spritesheet}')
    return tuple(sorted((tuple(cube['from']), tuple(cube['to']), tuple(sorted(cube['faces'])))
                        for cube in model['elements']))


def check_external_recipes(profile: Path, products: set[str]):
    recipe_name = re.compile(r'^data/[^/]+/recipes?/.+\.json$')
    item_id = re.compile(rb'cobbleroyale:[a-z0-9_]+')
    ids = {product.encode() for product in products}
    archives = sorted((profile / 'mods').glob('*.jar')) + sorted((profile / 'datapacks').glob('*.zip'))
    recipes = 0
    for archive in archives:
        with ZipFile(archive) as jar:
            for name in jar.namelist():
                if recipe_name.fullmatch(name):
                    recipes += 1
                    hits = ids.intersection(item_id.findall(jar.read(name)))
                    if hits:
                        raise ValueError(f'External recipe uses Royale product {hits}: {archive.name}!{name}')
    print(f'{recipes} third-party recipes checked for literal Royale IDs in {len(archives)} archives')


def generate(cobblemon: Path, cobbleverse: Path | None):
    with ZipFile(cobblemon) as jar:
        species_sources = {Path(entry).stem: entry for entry in jar.namelist()
                           if entry.startswith('data/cobblemon/species/generation') and entry.endswith('.json')}
        species_names = {locale: json.loads(jar.read(f'assets/cobblemon/lang/{locale}.json')) for locale in LOCALES}
    with gzip.open(PREVIOUS_AUDIT / 'tiendas-cobbleverse.json.gz', 'rt') as file:
        shops = json.load(file)
    with gzip.open(PREVIOUS_AUDIT / 'registro-cobbleverse.txt.gz', 'rt') as file:
        pack_items = set(file.read().splitlines())
    base = json.loads((MERCHANTS / 'exclusive_offers.json').read_text(encoding='utf-8'))['entries']
    nonexclusive = set(shops['vendor_products']) | {row['rewardItemId'] for row in base}
    external_buyback = set(shops['buyback'])
    languages = [json.loads((ASSETS / f'lang/{locale}.json').read_text(encoding='utf-8')) for locale in LOCALES]
    new, audit, pins = [], [], []
    shapes = set()
    furniture_models = set()
    existing = set(nonexclusive)

    def record(row, source, availability):
        product = row['rewardItemId']
        if product in existing or product in external_buyback:
            raise ValueError(f'Duplicate product or external trade/rebuy: {product}')
        existing.add(product)
        new.append(row)
        audit.append({**row, 'source': source, 'packRegistry': availability,
                      'externalSales': 0, 'externalBuybacks': 0})

    for species, rarity, price, series, palette, layers in source_rows('pins.txt'):
        species_entry = species_sources[species]
        species_key = f'cobblemon.species.{species}.name'
        if not all(species_key in species_names[locale] for locale in ('en_us', 'es_es')):
            raise ValueError(f'Missing Cobblemon translation: {species}')
        product = f'royale_pin_{species}'
        stock, weight = GRADES[rarity]
        image = engrave(palette, layers)
        silhouette = image.getchannel('A')
        cropped = silhouette.crop(silhouette.getbbox())
        shape = (cropped.size, sha256(cropped.tobytes()).digest())
        if shape in shapes:
            raise ValueError(f'Duplicate pin outline: {species}')
        shapes.add(shape)
        image.save(ASSETS / f'textures/item/{product}.png', optimize=True)
        definition = {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'cobbleroyale:item/{product}'}}
        (ASSETS / f'models/item/{product}.json').write_text(json.dumps(definition, indent=2) + '\n', encoding='utf-8')
        pins.append((species_names['en_us'][species_key], image))
        record(offer('cashier', f'pin_{species}', product, rarity, int(price), stock, weight,
                     f'{series}. Dibujo original de esmalte; precio de colección, sin uso para combate ni conversión.'),
               species_entry + f' | {product}.png y RoyalePinSeries.java', 'original Royale')

    for row in base:
        if row['role'] == 'chip_dealer':
            key = row['rewardItemId'].removeprefix('cobbleroyale:')
            furniture_models.add(resolved_geometry(ASSETS / f'models/item/{key}.json'))
    for key, rarity, price, stock, weight, note in source_rows('furniture.txt'):
        model = ASSETS / f'models/item/{key}.json'
        blockstate = ASSETS / f'blockstates/{key}.json'
        if not blockstate.is_file():
            raise ValueError(f'Missing 3D blockstate: {key}')
        geometry = resolved_geometry(model)
        if geometry in furniture_models:
            raise ValueError(f'Duplicate 3D geometry: {key}')
        furniture_models.add(geometry)
        if not all(f'block.cobbleroyale.{key}' in language for language in languages):
            raise ValueError(f'Missing furniture locale entry: {key}')
        manifest = RESOURCES / f'data/cobbleroyale/grand_v3/manifests/{key}.json'
        if manifest.is_file():
            spec = json.loads(manifest.read_text(encoding='utf-8'))
            if spec['block_id'].removeprefix('cobbleroyale:') != key or spec['class'] != 'furniture':
                raise ValueError(f'Mismatched furniture block ID or class: {key}')
        elif key not in {'art_deco_lamp', 'velvet_chair', 'high_back_chair'}:
            raise ValueError(f'Furniture without registered décor provenance: {key}')
        record(offer('chip_dealer', key.removeprefix('royale_'), key, rarity, int(price), int(stock), int(weight), note),
               f'{model.relative_to(ROOT)} | {manifest.name if manifest.is_file() else "CasinoDecorBlock.DecorKind"}',
               'presente' if f'cobbleroyale:{key}' in pack_items else 'registro estático de Royale')

    products = {row['rewardItemId'] for row in new}
    recipes = {}
    for path in (RESOURCES / 'data/cobbleroyale/recipe').glob('*.json'):
        recipe = json.loads(path.read_text(encoding='utf-8'))
        result = recipe.pop('result', {})
        product = result.get('id') if isinstance(result, dict) else result
        if product in products:
            recipes[product] = f'{path.name} ×{result.get("count", 1)}' if isinstance(result, dict) else path.name
        inputs = set(re.findall(r'"(cobbleroyale:[a-z0-9_]+)"', json.dumps(recipe)))
        if not products.isdisjoint(inputs):
            raise ValueError(f'Royale recipe consumes catalog products: {path.name}')
    for row in audit:
        row['royaleRecipeOutput'] = recipes.get(row['rewardItemId'], '')
        row['royaleRecipeInput'] = 0
    if cobbleverse is not None:
        check_external_recipes(cobbleverse, products)

    rows = ['    ' + json.dumps(row, ensure_ascii=False) for row in new]
    (MERCHANTS / 'rotating_royale_offers.json').write_text(
        '{\n  "entries": [\n' + ',\n'.join(rows) + '\n  ]\n}\n', encoding='utf-8')
    with (HERE / 'matriz-exclusividad-royale.csv').open('w', newline='', encoding='utf-8') as file:
        writer = csv.DictWriter(file, fieldnames=audit[0], lineterminator='\n')
        writer.writeheader()
        writer.writerows(audit)

    page = Image.new('RGB', (960, ((len(pins) + 9) // 10) * 83 + 54), '#231b31')
    painter = ImageDraw.Draw(page)
    font = ImageFont.load_default(11)
    painter.text((14, 14), 'CASINOMON ROYALE | NUEVA GALERÍA DE PINES', fill='#efcf92', font=font)
    for index, (name, image) in enumerate(pins):
        x, y = index % 10 * 96, index // 10 * 83 + 37
        painter.rounded_rectangle((x + 4, y, x + 91, y + 77), 4, fill='#352641', outline='#59405c')
        icon = image.resize((52, 52), Image.Resampling.NEAREST)
        page.paste(icon, (x + 22, y + 5), icon)
        painter.text((x + 48, y + 64), name, fill='#fae9cd', font=font, anchor='mm')
    page.save(HERE / 'galeria-original.webp', quality=94)
    print(f'{len(pins)} species verified against {cobblemon.name}; {len(new) - len(pins)} furniture models; zero matches in {len(shops["vendor_products"])} external sale SKUs')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cobblemon', type=Path, help='Verified Cobblemon Fabric 1.8.4 JAR')
    parser.add_argument('--cobbleverse', type=Path, help='Optionally check named recipe IDs in an installed profile')
    args = parser.parse_args()
    generate(args.cobblemon, args.cobbleverse)
