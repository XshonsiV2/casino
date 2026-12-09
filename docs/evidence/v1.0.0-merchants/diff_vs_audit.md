# Diff vs Functional Reference & Concept Audit (`diff_vs_audit.md`)

Every divergence from `casinorocket-1.0.0.jar` (static reference) and from the V3 reconstructed specification is documented and individually justified below.

## 1. Architecture & Workstation Registration

| Area | Reference (`casinorocket-1.0.0.jar`) | Casinomon Royale V3 Implementation | Justification |
|---|---|---|---|
| Villager professions | 2 professions (`cashier` on `chip_table`, shared `cobble_merchant` across 7 roles on `display_case`) | **8 distinct deterministic professions** (`royale_cashier` .. `royale_mr_lucky`) | Eliminates non-deterministic role assignment; guarantees 1:1 POI-to-profession binding with zero mixins. |
| Workstation blocks | `chip_table` + `display_case` (conflicts visually with Cobblemon `display_case`) | **8 original 1×1 `Royale Trade Atelier` blocks** (`royale_trade_atelier_<role>`) | Zero duplication of Cobblemon Display Case / PC / Healing Machine; 8 disjoint POIs (`acquirable_job_site.json` with `replace: false`). |
| Villager skins | Reference assets (NEVER copied) | **8 original 64×64 RGBA overlays** derived from real 1.21.1 `VillagerModel.createBodyModel()` UV map | 100% original art (`provenance.md`), verified alpha & UV bounds, zero face/nose occlusion, compatible with vanilla biomes (`plains`, `desert`, `jungle`, `snow`, etc.) and `zombie_villager`. |
| Mixins | N/A | **0 new mixins** (`cobbleroyale.mixins.json` untouched) | Preserves frozen core invariants and avoids modpack conflicts. |

## 2. Trade Catalog & Economy Isolation (131 Reference Rows + 6 Barters)

| Category | Reference Count | V3 Status | Individual Justification |
|---|---:|---|---|
| Chips (`cashier` 10), Banknotes (`banker` 14), Chip Bags (`chip_dealer` 10), Pins (`prize_dealer` 10), Gacha Coins (`mr_lucky` 8), Item Gachapons (`mr_lucky` 4) | 56 | `LOCKED_NOT_COPIED` | Proprietary second-currency/token items from Casino Rocket. V3 prohibits introducing a second currency or copying third-party items; roles, skins, POIs, and preview rows are preserved cleanly without registering fake duplicate currencies. |
| Battle Gear (`battle_gear` 27) & Fossils (`prize_dealer` 5) | 32 | `LOCKED_GATE_CD` | Valid native Cobblemon items preserved 1:1 with reference pricing proposal; gated behind `cdPurchasesEnabled=false` until durable cross-file recovery gate is approved. |
| TMs (`tm_instructor` 14) | 14 | `LOCKED_MISSING_DEP` -> `LOCKED_GATE_CD` | Optional `tmcraft` dependency; cleanly disabled when absent without crashing or adding a mandatory `depends`. |
| Cuisine (`snackmaster` 23) | 23 | `LOCKED_MISSING_DEP` -> `LOCKED_GATE_CD` | Optional `cobblecuisine` dependency; cleanly disabled when absent without crashing or adding a mandatory `depends`. |
| Pokémon Gachapon Pools (`mr_lucky` 6) | 6 | 3 `LOCKED_GATE_POKEMON` (`poke`/`great`/`ultra`), 3 `LOCKED_DISABLED_REF` (`master`/`cherish`/`premier`) | Mapped to `GACHA_POKEMON` (NEVER converted into direct sales). `master_gachapon`, `cherish_gachapon`, and `premier_gachapon` were `enableToBuy=false` in the reference and remain disabled until explicitly approved. |
| Safe 1-way Barters (`battle_gear` 3, `prize_dealer` 3) | +6 (original) | **`ACTIVE`** | Audited native `cobblemon:*` items (`sitrus_berry`, `muscle_band`, `wise_glasses`, `helix_fossil`, `dome_fossil`, `old_amber_fossil`) traded 1-way for vanilla emeralds/diamonds. Provides live verified trading while keeping CD/Pokémon hard-gated. Zero arbitrage cycles. |

## 3. Pokémon Reward Catalog (270/270 Live Cobblemon 1.8.4 Audit)

- **Total extracted:** 270/270 (`common` 45, `uncommon` 41, `rare` 47, `ultrarare` 45, `legendary` 49, `bonus` 43). Zero invented `event` pool.
- **Live validated against Cobblemon 1.8.4 `PokemonSpecies` + `PokemonProperties.parse`:**
  - **268 VALID** (species, form/aspect, level, IVs 0–31, shiny mode `default`/`boosted`/`yes`, weight > 0).
  - **2 REJECTED** (preserved in `pokemon_validation/pokemon_rejected.csv` and marked `valid: false` in `pokemon_rewards_proposal.json`, never silently deleted):
    1. Row 88 (`rare`): `alolan_pikachu` — Cobblemon 1.8.4 registers `alolan` form on `raichu`, NOT on `pikachu` (`Aspect 'alolan' does not match any registered form of cobblemon:pikachu`).
    2. Row 225 (`legendary`): `netherite_gholdengo` — Custom/non-vanilla species not registered in Cobblemon 1.8.4 (`Unknown Cobblemon species 'netherite_gholdengo'`).

## 4. Transparency Regarding Binary Concept Plates (`Casinomon_Royale_Comerciantes_Concept_Pack_v1.zip`)

- The uploaded attachment `Casinomon_Royale_Merchants_V3_Reconstruido.zip` (`SHA-256: aa79b1b8...`) contained only the reconstructed specification text/MD/PDF — **it did NOT contain** the binary PNG plates (`01..06`), overlay PNGs, or reference `.bbmodel` from `Casinomon_Royale_Comerciantes_Concept_Pack_v1.zip`.
- As recorded in `F0_AUDIT_AND_DECISIONS.md` and `out_of_scope_findings.md`, **plate-by-plate pixel comparison against those unavailable 6 binary plates is honestly marked `PARTIAL / BLOCKED ON SOURCE PACK`**, while all 8 skins and all 8 Royale Trade Ateliers were authored from scratch to satisfy the exact palette, motif, silhouette, UV, and non-duplication criteria documented in the specification.
