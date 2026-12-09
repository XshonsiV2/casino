# Durable Transaction Protocol & Crash-Recovery Audit (F5 Hard Gate)

## 1. Real Semantics of Frozen Core (`CasinoEconomy.java` — UNTOUCHED)

Static inspection of the frozen core (`src/main/java/com/xshonsi/cobbleroyale/economy/CasinoEconomy.java`) proves:

1. `reserve(round, request, player, amount)` **immediately debits** CobbleDollars via `CobbleDollarsAdapter` — it is NOT a non-debiting hold.
2. Before returning `true`, `reserve(...)` records `PlayerWitness`, saves `<player>.dat`, validates `PlayerCheckpoint.isDurable`, and confirms the round in `CasinoJournal`.
3. `CasinoEconomy` does **NOT** expose a public post-restart `queryOperation(operationId)` API to verify whether a prior external debit survived or was rolled back across an abrupt process crash.
4. Player inventory (`<player>.dat`), Cobblemon Party/PC (`cobblemonplayerdata/`), and merchant stock/ledger (`data/cobbleroyale_merchants/operations.ndjson`) reside in **separate OS files with no cross-file atomic commit**.

## 2. Hard-Gate Consequence (Fail-Closed by Construction)

- Because cross-file exactly-once durability between CobbleDollars debit and Minecraft/Cobblemon reward delivery cannot be proven without modifying the frozen `CasinoEconomy` core:
  - **`cdPurchasesEnabled = false` by default** in `config/cobbleroyale_merchants.json`.
  - **`pokemonRewardsEnabled = false` by default** in `config/cobbleroyale_merchants.json`.
- Safe 1-way **`ITEM_FOR_ITEM`** barters execute synchronously on the server thread with stock & inventory verification and are enabled (`itemForItemTradesEnabled = true`). Note: per F5 rules, we do **NOT** claim crash-proof atomic durability for vanilla item-for-item inventory exchanges.

## 3. Implemented V3 Isolated Ledger & State Machine (`MerchantOperationLedger.java`)

- **Storage path:** `<world>/data/cobbleroyale_merchants/operations.ndjson` (completely isolated from `CasinoJournal`; NOT a parallel currency).
- **Durability primitives:** Write-to-temp + `FileChannel.force(true)` (fsync) + `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`. Truncated/corrupt tail lines after a crash are quarantined cleanly to `operations.corrupt.ndjson` without losing valid prior records.
- **Server-generated `operationId`:** Bound to `(playerUuid, sessionId, merchantEntityId, offerId, catalogVersion)` with client `clientNonce` correlation. Replay of an identical `(playerUuid, sessionId, offerId, clientNonce)` is rejected idempotently and survives server restart.
- **State machine:**
  - Happy path: `REQUESTED -> VALIDATED -> ECONOMY_PREPARED -> DEBIT_CONFIRMED -> DELIVERY_ATTEMPTED -> DELIVERY_CONFIRMED -> COMPLETED`.
  - Terminal / recovery states: `CANCELLED` (no debit proven), `COMPENSATION_PENDING`, `COMPENSATED`, `AMBIGUOUS_DEBIT`, `AMBIGUOUS_DELIVERY`, `MANUAL_REVIEW_REQUIRED`.
- **Fail-closed startup reconciliation (`reconcileOnStartup()`):**
  - `REQUESTED` / `VALIDATED` -> `CANCELLED` (zero external side effects occurred).
  - `ECONOMY_PREPARED` -> `AMBIGUOUS_DEBIT` (freezes the player's intent; never guesses whether debit happened).
  - `DEBIT_CONFIRMED` -> `COMPENSATION_PENDING` (debit proven, delivery not yet attempted).
  - `DELIVERY_ATTEMPTED` -> `AMBIGUOUS_DELIVERY` (freezes operation for manual audit; NEVER auto-refunds or re-delivers by inference).
  - `DELIVERY_CONFIRMED` -> `COMPLETED` (delivery already proven with durable evidence, e.g., `Pokemon.getUuid()` + `cobbleroyale_merchant_op_id` NBT tag).
- **Pre-rolled Pokémon persistence:** Before any delivery effect, the server persists `selectedPokemonPool` + `selectedPokemonId` + `selectedShiny` into the ledger tied to `operationId`, preventing crash/replay rerolls.
- **Audited Admin Resolution:** `resolveManualReview(opId, adminActor, resolutionNote, targetState)` allows OP-level audited, idempotent closure (`COMPENSATED` / `COMPLETED` / `CANCELLED`) without direct balance mutation.

## 4. Real OS `SIGKILL` Crash-Recovery Harness Verification

- **Test:** `MerchantExpansionUnitTest#sigkillSubprocessCrashRecoveryPreservesLedgerAndReconcilesFailClosed` (`PASS`).
- **Procedure:** Spawns a real child JVM subprocess (`MerchantSigkillHarness`), writes durable `DELIVERY_ATTEMPTED` and `ECONOMY_PREPARED` records plus a half-written torn JSON tail, terminates the child JVM with `Process.destroyForcibly()` (real OS `SIGKILL`), reloads the ledger from disk, and asserts:
  1. Torn tail is quarantined to `operations.corrupt.ndjson` without throwing.
  2. `ECONOMY_PREPARED` transitions strictly to `AMBIGUOUS_DEBIT` and blocks duplicate replay.
  3. `DELIVERY_ATTEMPTED` transitions strictly to `AMBIGUOUS_DELIVERY` and blocks duplicate replay.
  4. Audited admin resolution transitions `AMBIGUOUS_DELIVERY -> MANUAL_REVIEW_REQUIRED -> COMPLETED` idempotently.
