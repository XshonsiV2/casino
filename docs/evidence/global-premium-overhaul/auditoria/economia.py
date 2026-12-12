#!/usr/bin/env python3
"""Calcula probabilidades de cápsulas y escenarios reproducibles, sin leer saldos de jugadores."""

import argparse
import csv
import hashlib
import io
import json
import math
import random
import re
import statistics
import subprocess
from zipfile import ZipFile
from collections import Counter, defaultdict
from fractions import Fraction
from pathlib import Path

BASE = "ef339e0909003aa59362a2b6457f9cfaea0c0a89"
QUEST = "0fa045b0577842fe3750790a0cd3caf7eb6a4f48"
MERCHANTS = "src/main/resources/data/cobbleroyale/merchants/"
QUESTS = "src/main/resources/assets/cobbleverse_challenges/catalog.json"
SEED = 1729
DAYS = 180
PLAYERS = 400
BETS = 12
WAGER = 100
ANCHOR = {"common": 25_000, "legendary": 3_500_000}
PROVISIONAL = {"common": 25_000, "uncommon": 52_000, "rare": 85_000, "bonus": 72_000,
               "ultrarare": 265_000, "legendary": 850_000}
SUGGESTED_STOCK = {"common": 6, "uncommon": 4, "rare": 3, "bonus": 2,
                   "ultrarare": 1, "legendary": 1}
SHINY = {"default": Fraction(1, 2048), "boosted": Fraction(1, 512), "yes": Fraction(1)}


def show(ref, path, repo="."):
    return subprocess.check_output(["git", "-C", str(repo), "show", f"{ref}:{path}"], text=True)


def records(ref, path, repo="."):
    return json.loads(show(ref, path, repo))


def theoretical():
    expected_slots = 5 * sum(Fraction(w, 100)**3 * p for w, p in zip((35,26,18,16,5), (2,3,4,6,40)))
    expected_chuck = Fraction(2*75+3*15+4, 216)
    assert expected_slots == Fraction(95691, 100000)
    assert expected_chuck == Fraction(199, 216)
    bounds = {
        "slots_5_lineas_sin_pares": expected_slots, "european_roulette_exterior": Fraction(36,37),
        "american_roulette_exterior": Fraction(36,38), "coin_flip": Fraction(1),
        "chuck_a_luck": expected_chuck, "fan_tan": Fraction(1),
        "boule_numero": Fraction(1), "boule_exterior": Fraction(8,9),
        "andar_bahar_elegido_antes_del_joker": Fraction(19,20),
    }
    targets = (105, 200, 1000, 10_000)
    for target in targets:
        hits=1_000_000//target
        bounds[f"limbo_{target/100:.2f}"] = Fraction(min(10_000,hits),10_000) * Fraction(target*97//10,1000)
    for elapsed in (0, 20, 40, 80, 200, 399):
        survivors=sum(elapsed < min(400,10+12_000//(roll+25)) for roll in range(1,1001))
        gross=Fraction(min(100_000,970_000//survivors),1000) if survivors else 0
        bounds[f"crash_tick_{elapsed}"] = Fraction(survivors,1000)*gross
    for hazards,reveals in ((1,1),(3,4),(5,5),(10,10)):
        outcomes=math.comb(25,reveals)
        survivors=math.comb(25-hazards,reveals)
        bounds[f"mines_{hazards}_{reveals}"] = Fraction(survivors,outcomes)*Fraction(min(100_000,970*outcomes//survivors),1000)
    return bounds


def quest_pools(repo, quest_rev):
    doc=records(quest_rev,QUESTS,repo)
    assert doc["rotation_mode"]=="difficulty"
    groups=defaultdict(list)
    for quest in doc["challenges"]:
        period=quest["period"]
        slot=quest.get("rotation_slot") or 0
        groups[period,slot].append((int(quest["rewards"].get("cobble_dollars",0)),int(quest["weight"])))
    trainers=show(quest_rev,"src/main/java/com/cobbleverse/challenges/TrainerProgress.java",repo)
    milestones=[(int(lvl),int(amount.replace("_",""))) for lvl,amount in
          re.findall(r"new Milestone\((\d+), ([\d_]+),", trainers)]
    assert len(milestones)==10
    return doc,dict(groups),milestones


def weighted_summary(pools):
    return {f"{period.lower()}-{slot}": {
          "definiciones":len(choices),
          "min_cd":min(v for v,_ in choices),
          "max_cd":max(v for v,_ in choices),
          "media_cd":float(Fraction(sum(v*w for v,w in choices),sum(w for _,w in choices)))
        } for (period,slot),choices in sorted(pools.items()) if choices}


def selection_income(groups, rng, claim_rate):
    claimed=0
    for choices in groups:
        v=rng.choices(choices, weights=[weight for _,weight in choices])[0][0]
        claimed+=v if rng.random() < claim_rate else 0
    return claimed


def affordability(pools, prices):
    daily=[pools["DAILY",n] for n in (1,2,3,0)]
    weekly=[pools["WEEKLY",n] for n in (1,2,3,4,0)]
    result={}
    for index, rate in enumerate((0.25,0.60,1.0)):
        rng=random.Random(SEED+index)
        terminals, spent, rewards, wages=[],[],[],[]
        first=defaultdict(list)
        for _ in range(PLAYERS):
            wallet=quest_income=stake_total=payout_total=0
            reached=set()
            for day in range(1,DAYS+1):
                earned=selection_income(daily,rng,rate)
                if day%7==0:
                    earned+=selection_income(weekly,rng,rate)
                quest_income+=earned
                wallet+=earned
                for _ in range(BETS):
                    game=rng.randrange(4)
                    if wallet<WAGER:
                        continue
                    payout=round_example(rng,game)
                    stake_total+=WAGER
                    payout_total+=payout
                    wallet+=payout-WAGER
                for name,price in prices.items():
                    if name not in reached and wallet>=price:
                        reached.add(name)
                        first[name].append(day)
            terminals.append(wallet)
            spent.append(stake_total)
            rewards.append(payout_total)
            wages.append(quest_income)
        result[str(rate)]={
            "al_dia_180_saldo_mediano":statistics.median(terminals),
            "ingreso_quest_promedio_cd":round(statistics.mean(wages),2),
            "apuestas_promedio_cd":round(statistics.mean(spent),2),
            "retorno_promedio_cd":round(statistics.mean(rewards),2),
            "umbrales":{name:{"precio_cd":price,"jugadores":len(first[name]),
                "dia_mediano_entre_quienes_llegaron":statistics.median(first[name]) if first[name] else None}
                for name,price in prices.items()},
        }
    return result


def species_index(jar):
    with ZipFile(jar) as mod:
        return {Path(name).stem: json.loads(mod.read(name)).get("labels", [])
                for name in mod.namelist()
                if name.startswith("data/cobblemon/species/") and name.endswith(".json")}


def base_species(identifier):
    key = re.sub(r"^(alolan|galarian|hisuian|paldean)_", "", identifier)
    return re.sub(r"_(m|f)$", "", key)


def run(args):
    args.output.mkdir(parents=True,exist_ok=True)
    raw=records(args.revision,MERCHANTS+"pokemon_rewards_defaults.json")["entries"]
    sales=records(args.revision,MERCHANTS+"exclusive_offers.json")["entries"]
    capsules={item["variant"]:item for item in sales if item["role"]=="mr_lucky"}
    rejected=list(csv.DictReader(io.StringIO(show(BASE,
        "docs/evidence/v1.0.0-merchants/pokemon_validation/pokemon_rejected.csv"))))
    assert len(raw)==270 and len(rejected)==2
    reference={(int(r["row_index"]),r["raw_pokemon_id"],int(r["weight"])) for r in rejected}
    g=defaultdict(list)
    for row in raw:
        if (row["rowIndex"],row["pokemonId"],row["weight"]) not in reference:
            g[row["pool"]].append(row)
    assert sum(map(len,g.values()))==268 and g.keys()==capsules.keys()
    odds = []
    by_tier = {}
    registry = species_index(args.cobblemon_jar)
    aggregate = Counter()
    for pool,c in capsules.items():
        rows=g[pool]
        den=sum(r["weight"] for r in rows)
        shiny=sum(r["weight"]*SHINY[r["shinyMode"]] for r in rows)/den
        by_tier[pool]={"oferta":c["offerId"],"precio_base_cd":c["priceCd"],"stock_base_por_ciclo":c["maxStock"],
                "entradas_validas":len(rows),"peso_total":den,"nivel_min":min(r["level"] for r in rows),
                "nivel_max":max(r["level"] for r in rows),"iv_min":min(r["ivsPerStat"] for r in rows),
                "iv_max":max(r["ivsPerStat"] for r in rows),"shiny_total_exacto":str(shiny),
                "shiny_total_pct":float(shiny*100)}
        labels = {label: sum(row["weight"] for row in rows
                             if label in registry.get(base_species(row["pokemonId"]), ()))
                  for label in ("legendary", "mythical", "ultra_beast", "paradox")}
        by_tier[pool]["prob_etiquetas_cobblemon"] = {
            name: {"peso": numerator, "fraccion": str(Fraction(numerator,den)),
                   "porcentaje": round(100*numerator/den, 6)}
            for name,numerator in labels.items()
        }
        by_tier[pool]["id_base_sin_etiquetas_disponibles"]=[row["pokemonId"] for row in rows
              if base_species(row["pokemonId"]) not in registry]
        for row in rows:
            key=(pool,row["pokemonId"],row["level"],row["ivsPerStat"],row["shinyMode"],den)
            aggregate[key] += row["weight"]
            p=Fraction(row["weight"],den)
            p_shiny=p*SHINY[row["shinyMode"]]
            odds.append((pool,row["rowIndex"],row["pokemonId"],row["level"],row["ivsPerStat"],
                row["shinyMode"],row["weight"],den,str(p),f"{p*100:.8f}",str(p_shiny),
                (c["priceCd"]*p.denominator+p.numerator-1)//p.numerator))
    with (args.output/"probabilidades-capsulas.csv").open("w",encoding="utf-8",newline="") as target:
        writer=csv.writer(target,lineterminator="\n")
        writer.writerow(("pool","fila","id_y_forma","nivel","iv_por_stat","modo_shiny","peso","peso_total_valido",
            "probabilidad_exacta","probabilidad_pct","probabilidad_conjunta_shiny","gasto_esperado_base_cd_techo"))
        writer.writerows(odds)
    with (args.output/"probabilidades-resultados-agrupados.csv").open("w",encoding="utf-8",newline="") as target:
        writer=csv.writer(target,lineterminator="\n")
        writer.writerow(("pool","id_y_forma","nivel","iv_por_stat","modo_shiny","peso_agregado","peso_total_valido",
            "probabilidad_exacta","probabilidad_pct"))
        for (pool,form,level,iv,shiny,den),num in aggregate.items():
            odds_for_outcome=Fraction(num,den)
            writer.writerow((pool,form,level,iv,shiny,num,den,str(odds_for_outcome),f"{odds_for_outcome*100:.8f}"))
    doc,pools,milestones=quest_pools(args.daily_quest,args.quest_revision)
    probabilities=theoretical()
    prices = {f"{tier}_base": offer["priceCd"] for tier, offer in capsules.items()}
    prices.update({f"{tier}_ancla": price for tier, price in ANCHOR.items()})
    prices.update({f"{tier}_provisional": price for tier, price in PROVISIONAL.items()})
    summary={
        "revision_casino":args.revision,
        "cobblemon_jar":args.cobblemon_jar.name,
        "cobblemon_jar_sha256":hashlib.sha256(args.cobblemon_jar.read_bytes()).hexdigest(),
        "revision_referencia_daily_quest":args.quest_revision,
        "catalogo_daily_quest":{"version":doc["catalog_version"],"definiciones":len(doc["challenges"]),
            "hitos_unicos_cd":sum(price for _,price in milestones),"hitos":milestones,"slots":weighted_summary(pools)},
        "capsulas":by_tier,
        "cd_max_si_se_agotan_las_seis_por_ciclo_base":sum(c["priceCd"]*c["maxStock"] for c in capsules.values()),
        "precio_provisional_cd": PROVISIONAL,
        "stock_sugerido_por_ciclo_disponible": SUGGESTED_STOCK,
        "cd_max_provisional_si_se_agotan_las_seis": sum(PROVISIONAL[k]*SUGGESTED_STOCK[k] for k in PROVISIONAL),
        "retorno_de_juegos_en_escenarios_definidos":{game:{"exacto":str(v),"porcentaje":round(float(v)*100,6)}
                 for game,v in probabilities.items()},
        "supuestos_simulacion":{"semilla":SEED,"dias":DAYS,"jugadores_por_escenario":PLAYERS,
            "rondas_dia_max":BETS,"importe_ronda_cd":WAGER,
            "juegos_equiprobables":["slots","ruleta europea exterior","Chuck-a-Luck","cara o sello"],
            "no_incluye":["hitos","premios de terceros","comercio","bancos","inactividad","stock",
                           "capacidad Pokémon","gastos en cápsulas","actividad observada de jugadores"]},
        "capacidad_de_compra":affordability(pools,prices),
    }
    (args.output/"escenarios-economicos.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(f"{len(odds)} resultados válidos en {len(by_tier)} cápsulas; {PLAYERS*3} trayectorias sintéticas de {DAYS} días")


def round_example(rng, game):
    if game==0:
        grid=rng.choices(range(5),weights=(35,26,18,16,5),k=9)
        lines=((0,1,2),(3,4,5),(6,7,8),(0,4,8),(2,4,6))
        return WAGER * sum((2,3,4,6,40)[grid[a]] for a,b,c in lines if grid[a]==grid[b]==grid[c])
    if game==1:
        return 2*WAGER if rng.randrange(37)<18 else 0
    if game==2:
        hits=sum(rng.randrange(6)==0 for _ in range(3))
        return WAGER*(hits+1) if hits else 0
    return 2*WAGER*rng.randrange(2)


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--revision",default=BASE)
    parser.add_argument("--daily-quest",type=Path,required=True)
    parser.add_argument("--cobblemon-jar",type=Path,required=True)
    parser.add_argument("--quest-revision",default=QUEST)
    parser.add_argument("--output",type=Path,default=Path(__file__).resolve().parent)
    run(parser.parse_args())
