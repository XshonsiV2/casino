# Gate F0 — Auditoría de Fuentes, Inventario, Semántica Económica y Decisiones D1–D6

**Rama de trabajo:** `design/v1.0.0-merchant-expansion`  
**Commit base verificado:** `efba316ba809f8ae2746043f688e252fbb135899` (`release/v1.0.0`)  
**Ancestros verificados:** incluye `6463c41` (corrección CobbleDollars default funding + migración) **y** `efba316` (expansión interior y 30 muebles premium).  
**Mappings reales del proyecto:** `loom.officialMojangMappings()` (Minecraft `1.21.1`, Fabric Loader `0.20.1`, Fabric API `0.116.18+1.21.1`, Java 21).  
**Tareas Gradle verificadas (`BEFORE/gradle_tasks.txt`):** `test`, `runGameTest`, `verifyReleaseJar`, `build`, `remapJar`, `runClient`, `runServer`, `runQaClient`.

---

## 1. Transparencia sobre Fuentes Binarias (Paquete Artístico Original)

- **Paquete adjunto en esta sesión:** `Casinomon_Royale_Merchants_V3_Reconstruido.zip` (SHA-256 `aa79b1b80db41092256e119ce3948ebd7b6c105e00bdc92eba2263ee5471cf9c`), que contiene la especificación V3, la revisión V3, el informe de auditoría artística y la especificación V2 original.
- **Binarios no presentes en disco:** Tal como advierte el propio documento reconstruido (`INFORME_REVISION_V3.md` línea 61), las 6 láminas conceptuales PNG (`02_bocetos/`), los 8 overlays prototipo (`03_skins/`), el prototipo `.bbmodel` (`04_mesa_trabajo/`) y los CSV del ZIP `Casinomon_Royale_Comerciantes_Concept_Pack_v1.zip` (`6d2c0db2...`) **no existen en el filesystem local**. Se declara explícitamente para no falsificar completitud sobre binarios ausentes.
- **Referente funcional recuperado estáticamente (0 ejecución, 0 copia de código/assets):** Se inspeccionó estáticamente mediante `javap` el archivo `casinorocket-1.0.0.jar` (`c54e6fefc9210dd3bd31c535acfcfa6aba5df06bf50a79f573be2ff2a5d09b65`), reconstruyendo con precisión de bytecode los 3 CSV exactos en `reference_audit/`:
  - `roles_profesiones.csv`: **8 / 8 roles** (`cashier`, `chip_dealer`, `banker`, `prize_dealer`, `tm_instructor`, `battle_gear`, `snackmaster`, `mr_lucky`).
  - `trades_exactos_defaults.csv`: **131 filas exactas** (`battle_gear` 27, `snackmaster` 23, `mr_lucky` 18, `prize_dealer` 15, `banker` 14, `tm_instructor` 14, `cashier` 10, `chip_dealer` 10).
  - `pokemon_rewards_defaults.csv`: **270 / 270 filas exactas** (`common` 45, `uncommon` 41, `rare` 47, `ultrarare` 45, `legendary` 49, `bonus` 43; `175` `default` [1/2048], `90` `boosted` [1/512], `5` `yes` [garantizado]; ningún pool `event` inventado).

---

## 2. Baseline BEFORE Verificado (`BEFORE/baseline_tests.txt`)

- **JUnit (Java 21 aislado sobre `efba316`):** `533 / 533 PASS` (`0` fallos, `0` errores, `0` omitidas, `70` suites).
- **GameTests CobbleDollars Beta 5.1 (`cqsHXSXe`):** `87 / 87 PASS`.
- **GameTests CobbleDollars Beta 6.1 (`NQdxKsW7`):** `87 / 87 PASS`.
- **`verifyReleaseJar`:** `PASS`.

---

## 3. Auditoría de Conflictos / Duplicaciones con Cobblemon, CobbleDollars y COBBLEVERSE

| Mod / Ecosistema | POIs / Profesiones detectadas | Estaciones que NO duplicamos |
|---|---|---|
| **Cobblemon `1.8.4`** | `cobblemon:nurse` (Healing Machine) | `cobblemon:healing_machine`, `cobblemon:pc`, `cobblemon:display_case`, `cobblemon:pasture` |
| **CobbleDollars `2.0.0+Beta-5.1/6.1`** | `cobbledollars:cobble_merchant` | No reutilizamos `cobble_merchant` ni `cobblemon:display_case` |
| **Casino Rocket (referente)** | `casinorocket:casino_worker` (`chip_table_poi`) + 7× `cobbledollars:cobble_merchant` | No copiamos fichas (`*_chip`), billetes (`bill_*`), pines (`*_pin`), monedas gacha ni máquinas gachapon (`62` ítems propietarios no se duplican como segunda moneda) |
| **Dependencias opcionales reales del catálogo** | `tmcraft` (`14` TMs en `tm_instructor`), `cobblecuisine` (`23` comidas en `snackmaster`) | Detectadas en runtime con `FabricLoader.getInstance().isModLoaded(...)`; nunca añadidas a `depends` |

---

## 4. Semántica Real Comprobada de `CasinoEconomy` (CONGELADO — Gate Duro F5/F6)

Inspección directa de `src/main/java/com/xshonsi/cobbleroyale/service/economy/CasinoEconomy.java` (líneas 246–771) sin modificar ninguna línea congelada:

1. **`reserve(UUID round, UUID request, ServerPlayer player, BigInteger amount)`:**
   - **NO es un bloqueo sin débito.** Graba `RESERVATION (PENDING)` en `CasinoJournal`, en el siguiente tick **debita inmediatamente** `CobbleDollars` vía `CobbleDollarsAdapter.writeBalance(player, before - amount)`, marca `PlayerWitness`, ejecuta `savePlayerCheckpoint(player)` en modo `INSTANT`, verifica `PlayerCheckpoint.isDurable(...)` en disco y confirma en `CasinoJournal` antes de completar el `CompletableFuture<Boolean>` con `true`.
   - Por tanto, cuando `reserve(...)` devuelve `true`, el débito ya está **DURABLEMENTE CONFIRMADO (`DEBIT_CONFIRMED`)**.
2. **`commitResult(UUID round, String encodedOutcome, Map<UUID, BigInteger> payouts)`:**
   - Cierra la ronda en `CasinoJournal` (`Map.of()` para compras sin payout).
3. **`refund(UUID round)`:**
   - Encola un `CREDIT` durable en `CasinoJournal` por la suma de reservas confirmadas de esa ronda; `CasinoEconomy` lo aplica automáticamente al reconectar el jugador incluso si se desconectó.
4. **Brecha comprobada que activa el Gate Duro V3 (Sección 6):**
   - `CasinoEconomy` (congelado) **no expone una API pública de consulta durable por `roundId`/`requestId`** tras un reinicio después de `SIGKILL` entre `ECONOMY_PREPARED` y `DEBIT_CONFIRMED`.
   - Además, el inventario vanilla de `ServerPlayer` y `PlayerPartyStore`/`PCStore` de Cobblemon se persisten en archivos separados de `cobbleroyale-economy.journal` y del ledger de comerciantes: no existe commit atómico cross-file ante `SIGKILL` entre `DELIVERY_ATTEMPTED` y `DELIVERY_CONFIRMED`.
   - **Consecuencia obligatoria por V3:** Implementamos el protocolo durable completo con ledger aislado (`<world>/data/cobbleroyale_merchants/operations.ndjson`), `operationId` generado en servidor, lock por jugador, `AMBIGUOUS_DEBIT` / `AMBIGUOUS_DELIVERY` / `MANUAL_REVIEW_REQUIRED` fail-closed (congelando la operación sin reembolsar ni re-entregar por inferencia), resolución admin auditada (`/casino merchant ops ...`) y harness `SIGKILL`; **PERO mantenemos `cdPurchasesEnabled = false` y `pokemonRewardsEnabled = false` por defecto** hasta aprobación explícita de balance y levantamiento del gate durable.

---

## 5. Decisiones D1–D6

| ID | Decisión | Elección aplicada | Estado |
|---|---|---|---|
| **D1** | 1 bloque vs 8 bloques | **8 bloques dedicados de la familia `Royale Trade Atelier`** (`royale_trade_atelier_<role>`), cada uno con su propio `PoiType` exclusivo en `minecraft:acquirable_job_site` y su `VillagerProfession` determinista (`cobbleroyale:royale_<role>`). **0 mixins nuevos.** | **RESUELTA (Recomendada V3)** |
| **D2** | Clasificación `ITEM_FOR_ITEM` vs `CD_FOR_ITEM` / gacha | Todas las 131 filas clasificadas fielmente (`109 CD_FOR_ITEM`, `10 ITEM_FOR_ITEM`, `6 ITEM_GACHA`, `6 GACHA_POKEMON`). Ofertas `ITEM_FOR_ITEM` seguras habilitadas con ítems reales vanilla/Cobblemon sin arbitraje; fichas/billetes/monedas gacha/pines de Casino Rocket **no** se duplican como segunda moneda. | **RESUELTA** |
| **D3** | UI comercial | Pantalla dedicada **`RoyaleMerchantScreen`** (server-authoritative con payload dedicado `cobbleroyale:merchant_*`) mostrando categoría, precio en CD o ítem, saldo real de CobbleDollars (solo lectura en servidor), disponibilidad por dependencia, stock/restock, vista previa de recompensa/pool y motivo real de bloqueo (nunca muestra bloqueadas como activas). | **RESUELTA** |
| **D4** | Recompensas Pokémon en 1.0.0 | Catálogo completo **270/270** validado contra `PokemonSpecies` + `PokemonProperties` de Cobblemon 1.8.4, propuesta aislada `config/cobbleroyale/proposals/pokemon_rewards_proposal.json`, `pokemon_rejected.csv` y entrega real Party/PC con UUID persistente + tag NBT `cobbleroyale_merchant_op_id`, con **`pokemonRewardsEnabled = false` por defecto**. | **RESUELTA (Pendiente aprobación de balance para activar)** |
| **D5** | Ledger de operaciones | Ledger aislado en `<world>/data/cobbleroyale_merchants/operations.ndjson` (escritura atómica + `fsync`), nunca tocando `CasinoJournal`. | **RESUELTA** |
| **D6** | Dependencias opcionales | `tmcraft` (`TM Instructor`) y `cobblecuisine` (`Snackmaster`) verificadas dinámicamente con `FabricLoader.isModLoaded` + validación `BuiltInRegistries.ITEM.containsKey(...)`. Nunca en `depends` (sí en `suggests`). | **RESUELTA** |
