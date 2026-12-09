# Trades by Dependency & Compatibility Matrix (F6 / F9)

## 1. Real Dependency Classification (`fabric.mod.json`)

| Mod ID | Relationship | Role in Merchant Expansion V3 | Impact When Absent |
|---|---|---|---|
| `minecraft` `1.21.1` | Required (`depends`) | Vanilla villager, POI, items, registries | N/A |
| `fabricloader` / `fabric-api` | Required (`depends`) | Networking, POI helper, creative tab events, villager trade registration | N/A |
| `cobblemon` `1.8.4` | Required (`depends`) | Battle items, fossils, berries, `PokemonSpecies` 270/270 validation, `PartyStore`/`PCStore` delivery | N/A (already required by Casinomon Royale) |
| `cobbledollars` `2.0.0+Beta-5.1` & `2.0.0+Beta-6.1` | Optional (`suggests`, tested on both) | Server-authoritative balance display via frozen `CasinoEconomy` | Balance shows `0 CD`; CD purchases remain fail-closed (`cdPurchasesEnabled=false`) |
| `tmcraft` | Optional (`suggests`, NEVER `depends`) | 14 `tm_instructor` TM offers | Only those 14 TM rows resolve to `LOCKED_MISSING_DEP`; zero crashes, zero classload errors |
| `cobblecuisine` | Optional (`suggests`, NEVER `depends`) | 23 `snackmaster` cuisine offers | Only those 23 food rows resolve to `LOCKED_MISSING_DEP`; zero crashes, zero classload errors |
| `casinorocket` | **NOT a dependency** (reference audit only) | 56 proprietary chips/bills/pins/coins/item-gacha rows stay `LOCKED_NOT_COPIED`; 6 Pokémon Gacha pools map cleanly to `GACHA_POKEMON` (`LOCKED_GATE_POKEMON`) | Zero proprietary items copied; zero second currency introduced |

## 2. Exact Row Breakdown (131 Reference Rows + 6 Original Safe Barters = 137 Total)

| Dependency Bucket | Rows | Trade Classes | Affected Roles | Default Runtime Status (Base Profile) |
|---|---:|---|---|---|
| `casinorocket` (proprietary items/tokens) | 56 | `CD_FOR_ITEM` (52), `ITEM_GACHA` (4) | `cashier` (10), `chip_dealer` (10), `banker` (14), `prize_dealer` (10), `mr_lucky` (12) | `LOCKED_NOT_COPIED` (56) |
| `casinorocket` -> `cobblemon` Pokémon Gacha pools | 6 | `GACHA_POKEMON` (6) | `mr_lucky` (6: Poke/Great/Ultra/Master/Cherish/Premier) | `LOCKED_GATE_POKEMON` (3: `poke`/`great`/`ultra`) + `LOCKED_DISABLED_REF` (3: `master`/`cherish`/`premier`, `enableToBuy=false` in reference) |
| `cobblemon` (reference CD offers) | 32 | `CD_FOR_ITEM` (32) | `battle_gear` (27), `prize_dealer` (5 fossils) | `LOCKED_GATE_CD` (32) |
| `tmcraft` (optional) | 14 | `CD_FOR_ITEM` (14) | `tm_instructor` (14) | `LOCKED_MISSING_DEP` (14 when absent; `LOCKED_GATE_CD` when installed) |
| `cobblecuisine` (optional) | 23 | `CD_FOR_ITEM` (23) | `snackmaster` (23) | `LOCKED_MISSING_DEP` (23 when absent; `LOCKED_GATE_CD` when installed) |
| `cobblemon` (original safe 1-way barters) | 6 | `ITEM_FOR_ITEM` (6) | `battle_gear` (3), `prize_dealer` (3) | **`ACTIVE` (6)** |
| **TOTAL** | **137** | **131 reference + 6 safe barters** | **All 8/8 roles** | **`ACTIVE`: 6**, `LOCKED_NOT_COPIED`: 56, `LOCKED_MISSING_DEP`: 37, `LOCKED_GATE_CD`: 32, `LOCKED_GATE_POKEMON`: 3, `LOCKED_DISABLED_REF`: 3 |

## 3. Runtime Matrix Across Profiles & Config Flags

| Profile / Configuration | Active Offers | Missing Dep Locked | Gate Locked (CD/Pokemon) | Not Copied / Ref Disabled | Verified By |
|---|---:|---:|---:|---:|---|
| Base (Cobblemon + CobbleDollars Beta 5.1, default fail-closed config) | 6 (`ITEM_FOR_ITEM`) | 37 (`tmcraft` 14 + `cobblecuisine` 23) | 35 (`CD` 32 + `Pokemon` 3) | 59 (`56` + `3`) | `MerchantExpansionGameTest` (91/91 PASS) |
| Base (Cobblemon + CobbleDollars Beta 6.1, default fail-closed config) | 6 (`ITEM_FOR_ITEM`) | 37 | 35 | 59 | `MerchantExpansionGameTest` (91/91 PASS) |
| Simulated `+tmcraft` + `+cobblecuisine`, default fail-closed config | 6 (`ITEM_FOR_ITEM`) | 0 | 72 (`CD` 69 + `Pokemon` 3) | 59 | `MerchantExpansionUnitTest#dependencyMatrixDisablesOnlyAffectedCategories` (PASS) |
| Simulated `+tmcraft` + `+cobblecuisine` + `cdPurchasesEnabled=true` + `pokemonRewardsEnabled=true` | 78 (`6` barter + `69` CD + `3` Gacha) | 0 | 0 | 59 (`56` proprietary + `3` ref-disabled gachapons) | `MerchantExpansionUnitTest#dependencyMatrixDisablesOnlyAffectedCategories` (PASS) |

## 4. Arbitrage & Vanilla Discount Audit

- `MerchantCatalog.auditArbitrageCycles()` verifies **0 directed cycles** across all `ITEM_FOR_ITEM` trades (`minecraft:emerald -> cobblemon:*`, `minecraft:diamond -> cobblemon:*_fossil`; zero reverse buyback).
- Vanilla villager hero-of-the-village / curing discounts do **not** apply to `RoyaleMerchantScreen` trades or CD prices because `MerchantService` prices exclusively from server-authoritative `MerchantConfig` + `MerchantCatalog`.
- Vanilla `Villager.updateTrades()` offers registered on `royale_battle_gear` and `royale_prize_dealer` use `priceMultiplier = 0.0f` so vanilla reputation discounts cannot create discount-arbitrage loops.
