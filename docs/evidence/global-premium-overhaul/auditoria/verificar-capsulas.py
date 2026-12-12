#!/usr/bin/env python3
"""Contrasta los precios activos, la selección diaria y las probabilidades de referencia."""

import argparse
import csv
import json
import re
from fractions import Fraction
from pathlib import Path

CASINO = Path("src/main/java/com/xshonsi/cobbleroyale/merchant")
THEME = Path("src/main/resources/data/cobbleroyale/merchants")


def main(repo, audit):
    reference = json.loads((audit / "escenarios-economicos.json").read_text())
    data = json.loads((repo / THEME / "exclusive_offers.json").read_text())
    rows = {r["variant"]: r for r in data["entries"] if r["role"] == "mr_lucky"}
    prices = {pool: row["priceCd"] for pool, row in rows.items()}
    stocks = {pool: row["maxStock"] for pool, row in rows.items()}
    assert prices == reference["precio_provisional_cd"]
    assert stocks == {key: value["stock_base_por_ciclo"] for key, value in reference["capsulas"].items()}

    config = (repo / CASINO / "MerchantConfig.java").read_text()
    market = (repo / CASINO / "MerchantMarket.java").read_text()
    value = re.search(r"DEFAULT_INTERVAL_SECONDS = ([\d_]+);", config)
    maximum = re.search(r"MAX_OFFERS = (\d+);", market)
    assert int(value[1].replace("_", "")) == 86_400 and int(maximum[1]) == 6
    weights = {key: int(weight) for key, weight in re.findall(r'weights\.put\("(\w+)", (\d+)\);', config)}
    assert weights == {"EPIC": 12, "LEGENDARY": 2, "EXCLUSIVE": 4}
    assert "specials.stream().min(" in market and "? 4 : 1;" in market

    special = {key: row["weight"] * weights[row["rarity"]]
               for key, row in rows.items() if row["rarity"] in weights}
    ordinary = {key: row for key, row in rows.items() if key not in special}
    assert len(ordinary) == 3 and len(special) == 3
    full_sell_through = sum(row["priceCd"] * row["maxStock"] for row in ordinary.values())

    # Exponential races use rate=offer_weight*rarity_weight. Multiply the last shown
    # candidate's draw by four, equivalent to dividing its rate by four.
    total = sum(special.values())
    initial = {key: Fraction(weight, total) for key, weight in special.items()}
    raw_stationary = {key: weight * (total - Fraction(3, 4) * weight) for key, weight in special.items()}
    stationary = {key: weight / sum(raw_stationary.values()) for key, weight in raw_stationary.items()}
    for candidate in special:
        probability_after_one_roll = sum(
            stationary[previous] * Fraction(special[candidate],
                4 if previous == candidate else 1) / (total - Fraction(3, 4) * special[previous])
            for previous in special)
        assert probability_after_one_roll == stationary[candidate]

    with (audit / "probabilidades-capsulas.csv").open(encoding="utf-8", newline="") as csv_file:
        csv_rows = list(csv.DictReader(csv_file))
    with (audit / "probabilidades-resultados-agrupados.csv").open(encoding="utf-8", newline="") as csv_file:
        grouped = list(csv.DictReader(csv_file))
    for key, value in reference["capsulas"].items():
        pool = [row for row in csv_rows if row["pool"] == key]
        combined = [row for row in grouped if row["pool"] == key]
        assert len(pool) == value["entradas_validas"]
        assert sum(int(row["peso"]) for row in pool) == value["peso_total"]
        assert sum(Fraction(row["probabilidad_exacta"]) for row in pool) == 1
        assert sum(Fraction(row["probabilidad_exacta"]) for row in combined) == 1
    assert len(csv_rows) == 268 and len(grouped) == 266

    output = {
        "duracion_segundos": 86400, "tope_ofertas_por_npc": 6,
        "precios_verificados": prices, "stock_activo_default": stocks, "pesos_de_rareza": weights,
        "mr_lucky": {
            "capsulas_ordinarias": list(ordinary),
            "plazas_especiales": 1,
            "probabilidad_aparicion_especial_sin_historial": {
                key: str(value) for key, value in initial.items()},
            "probabilidad_aparicion_especial_estacionaria_sin_cambios": {
                key: str(value) for key, value in stationary.items()},
            "techo_ingreso_bruto_diario_cd_por_candidato_especial": {
                key: full_sell_through + prices[key] * stocks[key] for key in special},
        },
        "probabilidades": {"entradas_cobblemon_validas": len(csv_rows),
                           "resultados_agrupados_equivalentes": len(grouped),
                           "suma_por_pool": "1"},
    }
    (audit / "validacion-capsulas.json").write_text(json.dumps(output, ensure_ascii=False, indent=2) + "\n")
    print("Verificados seis precios, seis stocks, techo diario y sumas de probabilidad exactas.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=Path.cwd())
    parser.add_argument("--audit", type=Path, default=Path(__file__).resolve().parent)
    options = parser.parse_args()
    main(options.repo, options.audit)
