#!/usr/bin/env python3
"""Verify shipped native offers and bound the catalog's exposure to audited buybacks."""

import argparse
from collections import Counter, defaultdict
import csv
import gzip
from hashlib import sha256
import json
from pathlib import Path
import re
from zipfile import ZipFile


POKEMON_TRADE_MARKERS = re.compile(
    rb'(givepokemon|pokegive|pokemontrade|tradepokemon|sellpokemon|buypokemon|'
    rb'pokemonoffer|offerspecies|rewardpokemon|trade_species)', re.IGNORECASE,
)


def recipe_outputs(recipe):
    outputs = recipe.get('results') or [recipe.get('result', recipe.get('output'))]
    for output in outputs:
        if isinstance(output, str):
            yield output, 1
        elif isinstance(output, dict):
            item = output.get('id') or output.get('item')
            if isinstance(item, str):
                yield item, output.get('count', 1)


def referenced_inputs(value):
    if isinstance(value, list):
        for part in value:
            yield from referenced_inputs(part)
    elif isinstance(value, dict):
        for key, part in value.items():
            if key in ('id', 'item') and isinstance(part, str):
                yield part
            elif key == 'tag' and isinstance(part, str):
                yield '#' + part
            else:
                yield from referenced_inputs(part)
    elif isinstance(value, str) and re.fullmatch(r'#?[a-z_]+:[a-z0-9_./-]+', value):
        yield value


def recipe_data(profile):
    archives = sorted((profile / 'mods').glob('*.jar')) + sorted((profile / 'datapacks').rglob('*.zip'))
    recipes, tags = [], defaultdict(set)
    count = Counter()
    pokemon_trade_markers = []
    for path in archives:
        with ZipFile(path) as archive:
            for name in archive.namelist():
                if not name.startswith('data/'):
                    continue
                is_template = name.endswith('.nbt')
                is_shop_document = name.endswith(('.mcfunction', '.json', '.js')) and re.search(
                    r'(shop|trade|npc|sell|function)', name, re.IGNORECASE,
                )
                if is_template or is_shop_document:
                    raw = archive.read(name)
                    if raw.startswith(b'\x1f\x8b'):
                        raw = gzip.decompress(raw)
                    count['nbt' if is_template else 'npcShopDocument'] += 1
                    matches = sorted({match.decode('ascii') for match in POKEMON_TRADE_MARKERS.findall(raw)})
                    if matches:
                        pokemon_trade_markers.append(dict(source=f'{path.name}!{name}', markers=matches))
                match = re.fullmatch(r'data/([^/]+)/(recipe|tags/item)/(.+)\.json', name)
                if not match:
                    continue
                namespace, kind, key = match.groups()
                count[kind] += 1
                try:
                    data = json.loads(archive.read(name))
                except (ValueError, UnicodeError):
                    count['nonstandard_json'] += 1
                    continue
                if not isinstance(data, dict):
                    continue
                if kind == 'tags/item':
                    tag = f'#{namespace}:{key}'
                    for entry in data.get('values', []):
                        tags[tag].add(entry['id'] if isinstance(entry, dict) else entry)
                else:
                    origin = f'{path.name}!{name}'
                    outputs = [(item, n) for item, n in recipe_outputs(data) if isinstance(n, int) and n > 0]
                    if not outputs:
                        continue
                    ordinary_inputs = {k: v for k, v in data.items() if k in (
                        'ingredient', 'ingredients', 'key', 'base', 'template', 'addition', 'input', 'inputs',
                    )}
                    inputs = set(referenced_inputs(ordinary_inputs))
                    recipes.append((origin, inputs, outputs))
    return archives, recipes, tags, count, pokemon_trade_markers


def expand(identifiers, tags):
    pending = set(identifiers)
    visited, items = set(), set()
    while pending:
        item = pending.pop()
        if item in visited:
            continue
        visited.add(item)
        if item.startswith('#'):
            pending.update(tags.get(item, ()))
        else:
            items.add(item)
    return items


def conversions_by_bought_item(recipes, tags, buyback):
    # Bound two crafting steps conservatively. Other ingredients are free and
    # one purchased input is assumed sufficient, even if the real recipe needs more.
    first = defaultdict(list)
    immediate = defaultdict(dict)
    for source, inputs, outputs in recipes:
        bound = sum(buyback.get(item, 0) * n for item, n in outputs)
        for item in expand(inputs, tags):
            first[item].append((source, outputs))
            if bound:
                immediate[item][source] = bound

    def audit(item, quantity):
        direct = buyback.get(item, 0) * quantity
        one = max(immediate[item].values(), default=0) * quantity
        two, path = 0, ''
        for source, outputs in first[item]:
            child = {target: max(immediate[target], key=immediate[target].get, default='') for target, _ in outputs}
            bound = quantity * sum(n * max(buyback.get(target, 0), immediate[target].get(child[target], 0))
                                   for target, n in outputs)
            if bound > two:
                two, path = bound, ' => '.join((source, *(step for step in child.values() if step)))
        return direct, one, two, path

    return audit


def load_json(path):
    return json.loads(path.read_text())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('profile', type=Path)
    args = parser.parse_args()
    evidence = Path(__file__).resolve().parent
    project = evidence.parents[2]
    previous = evidence.parent / 'v1.0.0-merchant-specialties'
    bundled = project / 'src/main/resources/data/cobbleroyale/merchants'
    with gzip.open(previous / 'registro-cobbleverse.txt.gz', 'rt') as handle:
        registry = set(handle.read().splitlines())
    with gzip.open(previous / 'tiendas-cobbleverse.json.gz', 'rt') as handle:
        shops = json.load(handle)
    sale, buyback = shops['vendor_products'], shops['buyback']
    base = load_json(bundled / 'exclusive_offers.json')['entries']
    new = load_json(bundled / 'rotating_native_offers.json')['entries']
    reward_specs = {entry['variant']: entry for entry in load_json(bundled / 'rotating_contracts.json')['entries']}
    with (evidence / 'catalogo-nativo.csv').open(newline='') as handle:
        row_sources = {row['offerId']: row for row in csv.DictReader(handle)}
    assert len(new) == len(row_sources)
    assert len({entry['offerId'] for entry in base + new}) == len(base) + len(new)
    registry_jars = {}
    for namespace, glob in (('cobblemon', 'Cobblemon-fabric-1.8.4*'), ('cobblecuisine', 'cobblecuisine-2.2.0*')):
        registry_jars[namespace] = list((args.profile / 'mods').glob(glob))[0]
    registry_sources = {}
    for namespace, path in registry_jars.items():
        with ZipFile(path) as archive:
            registry_sources[namespace] = set(archive.namelist())
    archives, recipes, tags, source_counts, trade_markers = recipe_data(args.profile)
    assert not trade_markers, f'Examine possible direct Pokémon trades: {trade_markers}'
    products = set()
    for entry in base + new:
        offer_id, item, variant = (entry[key] for key in ('offerId', 'rewardItemId', 'variant'))
        kind = entry['tradeClass']
        product = ('pokemon', variant) if kind == 'DIRECT_TRADE_POKEMON' else (
            'tm', variant) if kind == 'CD_FOR_TM' else ('item', item)
        assert product not in products and item not in sale, (offer_id, product)
        products.add(product)
        if kind == 'CD_FOR_TM':
            move = variant.removeprefix('cobblemon:')
            aliases = {f'tmcraft:{prefix}_{move}' for prefix in ('tm', 'tr', 'hm')}
            aliases.update((f'{item}#{move}', f'{item}#{variant}'))
            assert aliases.isdisjoint(sale), (offer_id, aliases.intersection(sale))
        if offer_id in row_sources:
            assert item.startswith('cobbleroyale:') or item in registry, item
            assert row_sources[offer_id]['registrySource'] in registry_sources[entry['dependency']], (offer_id, row_sources[offer_id])
            if kind == 'DIRECT_TRADE_POKEMON':
                assert 1 <= reward_specs[variant]['level'] <= 100
                assert 1 <= reward_specs[variant]['ivsPerStat'] <= 31
    audit = conversions_by_bought_item(recipes, tags, buyback)
    count = Counter()
    max_ratio, maximum = 0, {}
    fields = ['offerId', 'item', 'priceCd', 'directBuybackLotCd', 'oneStepCd', 'twoStepCd', 'twoStepSource']
    with (evidence / 'conversiones-nativas.csv').open('w', newline='') as handle:
        writer = csv.DictWriter(handle, fieldnames=fields, lineterminator='\n')
        writer.writeheader()
        for entry in base + new:
            item, quantity, price = (entry[key] for key in ('rewardItemId', 'quantity', 'priceCd'))
            direct, one, two, path = audit(item, quantity)
            count['direct'] += bool(direct)
            count['oneStep'] += bool(one)
            count['twoStep'] += bool(two)
            row = dict(zip(fields, (entry['offerId'], item, price, direct, one, two, path)))
            writer.writerow(row)
            ratio = max(direct, one, two) / price
            if ratio > max_ratio:
                max_ratio, maximum = ratio, row
            assert ratio < 1, row
    summary = dict(registry=len(registry), sales=len(sale), buybacks=len(buyback),
                   archives=len(archives), files=source_counts, indexedRecipes=len(recipes), tags=len(tags),
                   directPokemonTradeMarkers=trade_markers,
                   conversions=count, worstCaseRatio=max_ratio, worstCase=maximum,
                   jarHashes={ns: sha256(path.read_bytes()).hexdigest() for ns, path in registry_jars.items()})
    (evidence / 'balance-nativo.json').write_text(json.dumps(summary, indent=2) + '\n')
    print(json.dumps(summary, indent=2))


if __name__ == '__main__':
    main()
