# Casinomon Royale — Merchant Expansion V3 — Informe Final de Entrega (F0–F9)

- **Proyecto:** `Casinomon Royale` (`mod id`: `cobbleroyale`, versión comercial congelada `1.0.0`)
- **Rama de trabajo:** `design/v1.0.0-merchant-expansion` (aislada; **no** fusionada a `release/v1.0.0` ni `main`, **sin** tag de release ni publicación automática)
- **Commit base verificado:** `efba316ba809f8ae2746043f688e252fbb135899` (contiene las correcciones de financiación de CobbleDollars `6463c41` + la expansión interior `efba316`)
- **Artefacto de pruebas separado:** `/home/xshonsi/Proyectos/Minecraft/Cobble-Royale/dist/testing/casinomon-royale-1.0.0-merchants-v3-test.jar`
- **SHA-256 del JAR de pruebas:** `1f22682b01e04320e3baa621d66b2d89b68e70f1bd4cfc9ff7d8eaf8ab25988b` (`0` clases de test/QA/JUnit dentro del JAR)

---

## 1. Matriz de Gates y Criterios (PASS / FAIL / PARTIAL / NOT RUN)

| Fase / Criterio | Estado | Evidencia Real Verificada |
|---|---|---|
| **F0 — Baseline, inventario estático y auditoría** | **PASS** | `BEFORE/baseline_tests.txt` (`533` JUnit, `87` B5.1, `87` B6.1), `reference_audit/` (`8` roles, `131` trades, `270` Pokémon), `F0_AUDIT_AND_DECISIONS.md` |
| **F0 — Paquete binario original de 6 láminas (`Concept_Pack_v1.zip`)** | **PARTIAL** | El adjunto `Casinomon_Royale_Merchants_V3_Reconstruido.zip` no incluía los binarios PNG/bbmodel originales (documentado con transparencia en `F0_AUDIT_AND_DECISIONS.md` y `diff_vs_audit.md`). Arte original diseñado desde la especificación textual V3. |
| **F1–F2 — Mapa UV real 1.21.1 + 8 skins 64×64** | **PASS** | UV derivado desde `VillagerModel.createBodyModel()` (`uv/uv_map_villager_1_21_1.png`, `uv/uv_regions.csv`), 8 overlays originales + zombie + `.mcmeta`, pruebas de alpha/UV y capturas reales en 4 biomas (`merchants_biomes_plains_desert_jungle_snow.png`). |
| **F3–F4 — 8 Royale Trade Ateliers 1×1, 8 POI disjuntos, 8 profesiones** | **PASS** | 8 bloques 1×1 con 4 rotaciones, `.bbmodel` editables (`art/merchants/blockbench/` + `sources/atelier/`), 8 POI exclusivos (`acquirable_job_site.json` con `replace: false`), 8 profesiones deterministas sin mixins nuevos, 48 claves EN/ES_ES/ES_MX, capturas día/noche y 4 rotaciones. |
| **F5 — Catálogo 131 filas + 6 trueques seguros + UI Royale** | **PASS** | `trades_implemented.csv` (`137` filas totales: `6 ACTIVE`, `56 LOCKED_NOT_COPIED`, `37 LOCKED_MISSING_DEP`, `32 LOCKED_GATE_CD`, `3 LOCKED_GATE_POKEMON`, `3 LOCKED_DISABLED_REF`), 0 ciclos de arbitraje, UI `RoyaleMerchantScreen` verificada visualmente en Minecraft 1.21.1. |
| **F5 — Hard Gate durable (`cdPurchasesEnabled` / `pokemonRewardsEnabled`)** | **PASS (Fail-Closed)** | `CasinoEconomy` intacto; ledger aislado `operations.ndjson` con fsync + `ATOMIC_MOVE`, máquina de estados V3 completa, resolución admin auditada y **harness real OS `SIGKILL` PASS**. Compras CD y Pokémon pagados permanecen desactivados por defecto (`false`) ante ausencia de commit atómico entre archivos externos. |
| **F6 — Dependencias opcionales y compatibilidad Beta 5.1 / 6.1** | **PASS** | `tmcraft` y `cobblecuisine` solo en `suggests` (nunca `depends`), degradación limpia por categoría verificada en JUnit y UI real, 91/91 GameTests PASS tanto en CobbleDollars Beta 5.1 como Beta 6.1. |
| **F7 — Catálogo 270/270 Pokémon y entrega Party/PC** | **PASS (Aislado / Gated)** | 270/270 contabilizados contra Cobblemon 1.8.4 vivo: **268 válidos + 2 rechazados** (`alolan_pikachu`, `netherite_gholdengo` en `pokemon_rejected.csv`). Entrega idempotente Party/PC con sello `cobbleroyale_merchant_op_id` + UUID persistente verificada en GameTest. `pokemonRewardsEnabled=false` por defecto. |
| **F8 — Regresión, 51 capturas reales, rendimiento y servidor dedicado** | **PASS** | `540/540` JUnit, `91/91` Beta 5.1, `91/91` Beta 6.1, `verifyReleaseJar` PASS, arranque limpio servidor dedicado (`Done (1.001s)!`), 51 PNGs reales en 1280×720 (`807.99` FPS media, `222.68` 1% low, `2.99 ms` p99, `3.83 ms` MSPT). |
| **F8 — Sesión manual multijugador con 2 clientes GUI simultáneos** | **NOT RUN** | La concurrencia de múltiples jugadores, replay, rate limit, distancia y rol se verificó automáticamente en servidor real de GameTest (`MerchantExpansionGameTest`); no se abrió sesión interactiva manual con dos ventanas GUI simultáneas. |
| **Alcance congelado preservado** | **PASS** | `0` cambios a Daily Quest, 17 motores, RTP, `CasinoEconomy`, `CobbleDollarsAdapter`, `CasinoJournal`, mixins, plantillas NBT de Palace/Salon, worldgen ni `dist/v1.0.0/`. |

---

## 2. Qué funciona de verdad hoy (en el JAR de pruebas)

1. **8 estaciones `Royale Trade Atelier` 1×1** colocables en 4 orientaciones, con colisión de mostrador, luz ambiental cálida (`10`), loot tables, minables con hacha y añadidas al creative tab existente sin tocar `CasinoBlocks.java`.
2. **8 profesiones deterministas y 8 POI disjuntos** (`royale_cashier`, `royale_chip_dealer`, `royale_banker`, `royale_prize_dealer`, `royale_tm_instructor`, `royale_battle_gear`, `royale_snackmaster`, `royale_mr_lucky`) con skins 64×64 originales (aldeano y aldeano zombi), compatibles con biomas vanilla y nombres traducidos en `en_us`, `es_es` y `es_mx`.
3. **Pantalla `RoyaleMerchantScreen`** con saldo servidor-autoritativo, pestañas por categoría, stock, vista previa clara y estados reales (`ACTIVE` vs `LOCKED / PREVIEW`).
4. **6 trueques `ITEM_FOR_ITEM` 1-vía activos y sin arbitraje** (`battle_gear`: Sitrus Berry, Muscle Band, Wise Glasses; `prize_dealer`: Helix Fossil, Dome Fossil, Old Amber Fossil) tanto desde la UI Royale como desde las ofertas vanilla de nivel 1/2 (`priceMultiplier = 0.0f`).
5. **Validador en vivo 270/270 de Cobblemon 1.8.4**, propuesta aislada `config/cobbleroyale/proposals/pokemon_rewards_proposal.json`, entrega idempotente Party/PC con sello NBT y ledger durable resistente a `SIGKILL`.
6. **Compatibilidad total** con CobbleDollars Beta 5.1 y Beta 6.1, servidor dedicado y clientes sin `tmcraft`/`cobblecuisine`.

---

## 3. Qué permanece bloqueado (y requiere aprobación explícita)

1. **Compras en CobbleDollars (`cdPurchasesEnabled = false`):** Bloqueadas por defecto por el Hard Gate F5. Activarlas requiere aceptar el flujo compensable con revisión manual ante crashes entre archivos distintos, o autorizar una futura fase que amplíe `CasinoEconomy` (congelado en esta entrega) con una consulta durable `queryOperation(operationId)`.
2. **Recompensas Pokémon pagadas (`pokemonRewardsEnabled = false`):** Bloqueadas por defecto hasta aprobación explícita de balance de la propuesta (`config/cobbleroyale/proposals/pokemon_rewards_proposal.json`, 268 válidos + 2 rechazados) y decisión sobre el Hard Gate F5.
3. **3 Gachapons deshabilitados en el referente (`master_gachapon`, `cherish_gachapon`, `premier_gachapon`):** Permanecen `LOCKED_DISABLED_REF` hasta aprobación explícita.
4. **56 filas propietarias de Casino Rocket (`chips`, `banknotes`, `pins`, `gacha coins`, `item gachapons`):** Permanecen `LOCKED_NOT_COPIED` para no introducir una segunda moneda ni duplicar activos ajenos.
5. **Comparativa píxel a píxel contra las 6 láminas binarias originales (`Concept_Pack_v1.zip`):** Pendiente únicamente si se aporta el ZIP binario original.

---

## 4. Índice de Evidencias (`docs/evidence/v1.0.0-merchants/`)

- `BEFORE/` — Baseline de tests, commit base y `./gradlew tasks --all`
- `AFTER/` — `after_tests.txt` y `dedicated_server_smoke.log`
- `F0_AUDIT_AND_DECISIONS.md` y `out_of_scope_findings.md`
- `reference_audit/` — `roles_profesiones.csv`, `trades_exactos_defaults.csv`, `pokemon_rewards_defaults.csv`
- `uv/` — `uv_map_villager_1_21_1.png`, `uv_regions.csv`, `skins_contact_sheet_8x.png`, `skins_legibility_32px.png`
- `sources/skins/` y `sources/atelier/` — PNGs 64×64 editables y 8 `.bbmodel` editables (también en `art/merchants/blockbench/`)
- `provenance.md`, `matrix_8_of_8.md`, `trades_implemented.csv`, `trades_by_dependency.md`, `diff_vs_audit.md`, `crash_recovery_report.md`
- `pokemon_validation/` — `pokemon_rejected.csv` y `pokemon_rewards_proposal.json` (270/270)
- `screenshots/` — 51 capturas reales de Minecraft 1.21.1 + `contact_sheet_8x5_merchants.png`
- `performance/merchant_qa_perf.json`
- `SHA256SUMS.txt`
