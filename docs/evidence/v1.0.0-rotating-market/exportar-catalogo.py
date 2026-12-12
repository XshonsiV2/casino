#!/usr/bin/env python3
"""Export the complete Merchant V5 catalog and check its vendor exclusivity matrix."""

from collections import Counter
import csv
import gzip
import json
from pathlib import Path


CATALOGS = ('exclusive_offers.json', 'rotating_native_offers.json', 'rotating_royale_offers.json')
ROLES = ('cashier', 'chip_dealer', 'banker', 'prize_dealer', 'tm_instructor', 'battle_gear', 'snackmaster', 'mr_lucky')
AUDIT_SCOPE = 'Perfil Cobbleverse auditado. No incluye tiendas privadas ni configuraciones de otras partidas.'
SOURCE_SALES = '../v1.0.0-merchant-specialties/tiendas-cobbleverse.json.gz'
REGISTRY_SOURCE = '../v1.0.0-merchant-specialties/registro-cobbleverse.txt.gz'


def read_json(path):
    return json.loads(path.read_text())


def export_csv(path, rows):
    with path.open('w', newline='') as handle:
        writer = csv.DictWriter(handle, fieldnames=rows[0], lineterminator='\n')
        writer.writeheader()
        writer.writerows(rows)


def effective_product(offer):
    item = offer['rewardItemId']
    variant = offer['variant']
    if offer['tradeClass'] == 'CD_FOR_TM':
        move = variant.split(':')[-1]
        aliases = (item, f'{item}#{move}', f'{item}#{variant}', *(f'tmcraft:{kind}_{move}' for kind in ('tm', 'tr', 'hm')))
        return f'{item}#{variant}', aliases
    if offer['tradeClass'] == 'DIRECT_TRADE_POKEMON':
        return f'pokemon-contract:{variant}', (item,)
    if offer['tradeClass'] == 'GACHA_POKEMON':
        return item, (item,)
    return item, (item,)


def source_for(offer, catalog_path, native_audit, royale_audit, assets):
    key = offer['offerId']
    namespace, item = offer['rewardItemId'].split(':')
    if key in native_audit:
        return f'{offer["dependency"]}!{native_audit[key]["registrySource"]}'
    if namespace == 'cobbleroyale':
        model = assets / 'models/item' / f'{item}.json'
        assert model.is_file(), (key, model)
        if key in royale_audit:
            return royale_audit[key]['source']
        return f'src/main/resources/assets/cobbleroyale/models/item/{item}.json'
    if offer['tradeClass'] == 'CD_FOR_TM':
        return f'Cobblemon!data/cobblemon/tms/{offer["variant"].split(":")[-1]}.json'
    if catalog_path == CATALOGS[0]:
        return REGISTRY_SOURCE
    raise ValueError(f'No registry source for {key}')


def main():
    evidence = Path(__file__).resolve().parent
    resource_root = evidence.parents[2] / 'src/main/resources'
    resources = resource_root / 'data/cobbleroyale/merchants'
    assets = resource_root / 'assets/cobbleroyale'
    with gzip.open(evidence / SOURCE_SALES, 'rt') as handle:
        stores = json.load(handle)
    with gzip.open(evidence / REGISTRY_SOURCE, 'rt') as handle:
        registry = set(handle.read().splitlines())
    with (evidence / 'catalogo-nativo.csv').open(newline='') as handle:
        native_audit = {row['offerId']: row for row in csv.DictReader(handle)}
    with (evidence / 'royale/matriz-exclusividad-royale.csv').open(newline='') as handle:
        royale_audit = {row['offerId']: row for row in csv.DictReader(handle)}
    all_offers = [(path, row) for path in CATALOGS for row in read_json(resources / path)['entries']]
    all_offers.sort(key=lambda result: (ROLES.index(result[1]['role']), result[1]['priceCd'], result[1]['offerId']))
    catalog, matrix, seen_ids, seen_product = [], [], set(), set()
    by_role, optional = Counter(), Counter()
    for catalog_path, offer in all_offers:
        key = offer['offerId']
        item_id = offer['rewardItemId']
        product, aliases = effective_product(offer)
        if key in seen_ids or product in seen_product:
            raise ValueError(f'Duplicate identity: {key} {product}')
        seen_ids.add(key)
        seen_product.add(product)
        if not item_id.startswith('cobbleroyale:') and item_id not in registry:
            raise ValueError(f'Unregistered item: {key} {item_id}')
        if any(alias in stores['vendor_products'] for alias in aliases):
            raise ValueError(f'Existing seller: {key} {aliases}')
        source = source_for(offer, catalog_path, native_audit, royale_audit, assets)
        quantity, price, stock, weight = (offer[field] for field in ('quantity', 'priceCd', 'maxStock', 'weight'))
        assert all(n > 0 for n in (quantity, price, stock, weight)), offer
        buyback = stores['buyback'].get(item_id, 0)
        assert buyback * quantity < price, (key, buyback)
        row = dict(idOferta=key, comerciante=offer['role'], clase=offer['tradeClass'], articulo=item_id,
                   variante=offer['variant'], productoEfectivo=product, dependencia=offer['dependency'],
                   rareza=offer['rarity'], precioCD=price, cantidad=quantity, stockPorCiclo=stock,
                   pesoSeleccion=weight, fuenteCatalogo=catalog_path, fuenteRegistro=source,
                   recompraExternaUnitariaCD=buyback, justificacion=offer['notes'])
        catalog.append(row)
        exclusions = 'Ausente en las 716 ventas examinadas'
        if offer['tradeClass'] == 'DIRECT_TRADE_POKEMON':
            exclusions += ' y sin marcador de venta directa de Pokémon en 6.212 NBT y 182 documentos'
        matrix.append(dict(idOferta=key, comerciante=offer['role'], productoEfectivo=product,
                           clavesVerificadas=' | '.join(aliases), fuenteRegistro=source,
                           fuenteVentas=SOURCE_SALES, resultado=exclusions,
                           recompraExternaUnitariaCD=buyback, alcance=AUDIT_SCOPE))
        by_role[row['comerciante']] += 1
        if row['dependencia'] not in ('minecraft', 'cobbleroyale', 'cobblemon'):
            optional[row['dependencia']] += 1
    export_csv(evidence / 'catalogo-completo.csv', catalog)
    export_csv(evidence / 'matriz-exclusividad.csv', matrix)
    manifest = dict(version=5, total=len(catalog), base=len(catalog) - sum(optional.values()),
                    porRol=dict(by_role), porDependenciaOpcional=dict(optional), alcance=AUDIT_SCOPE, ofertas=catalog)
    (evidence / 'catalogo-completo.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n')
    print(json.dumps({key: value for key, value in manifest.items() if key != 'ofertas'}, ensure_ascii=False))


if __name__ == '__main__':
    main()
