# Cobble Royale Casino (Grand V3.1)

**Bring an Art Deco casino floor — 17 server-authoritative games, 31 monumental multiblock models, and 2 segmented buildings — to your Cobblemon world.**

Cobble Royale Casino is a Fabric entertainment mod for **Minecraft 1.21.1** featuring two strictly separated tiers of physical games:
- **5 Classic CobbleDollars Games** (compact & monumental Grand V3 models) backed by virtual **CobbleDollars** or free Practice mode.
- **12 Grand V3 Free-Points Minigames** using bounded, non-purchasable, non-transferable, non-redeemable session points with **zero connection** to CobbleDollars or real money.

> **Virtual Entertainment Only:** No real-money wagers, no purchasable points, no cashouts, and no dynamic house edge manipulation. All RNG, turns, privacy boundaries, and results are 100% server-authoritative.

---

## 17 Included Games

### 5 Classic Games (Virtual CobbleDollars / Practice Mode)
- **5-Line Slot Machine (`3×3`)** — Physical cabinet with pull lever, server-synchronized paytable, and exact 3-reel stops.
- **Blackjack** — 6-deck shoe, dealer stands on soft 17, `3:2` natural Blackjack, Hit, Stand, Double Down, and Split.
- **Texas Hold'em Poker** — **vs AI** (5 `CobbleBot` profiles), **1v1**, and **Open Table** up to 9 seats with strict hole-card privacy.
- **European Roulette (`0`) & American Roulette (`0` and `00`)** — Full clickable inside & outside layouts (`157` / `158` bets), explicit `0` vs `00` distinction, 12-result history, compact tables, `5×2` legacy Grand tables, and monumental Grand V3 tables.

### 12 Grand V3 Free-Points Minigames (Dedicated `GrandTableScreen` UI)
- **Coin Flip · Royal Mint**, **Hi-Lo · Crown Duel**, **Chuck-a-Luck · Golden Cage**, **Red Dog · Scarlet Hound**
- **Fan-Tan · Jade Chamber**, **Andar Bahar · Twin Palaces**, **Boule · Nine Crowns**, **Five-Card Stud · Sovereign Court**
- **Mines · Emerald Vault** (strict five-boundary board privacy), **Limbo · Astral Observatory**, **Crash · Royale Launch** (hidden crash point until resolution), **Omaha · Imperial Table** (exact 2+3 evaluator, strict 4-card privacy, bounded AI)

---

## 31 Grand Multiblock Models, Furniture & 2 Buildings

- **31 Grand V3 Multiblock Assemblies:** 17 monumental games + 14 zero-BlockEntity Art Deco furnishings (chandeliers, columns, carpets, settees, table perches, vitrines, signage, reception desk, floor lamps, screens, automaton), alongside the 6 classic Art Deco decor blocks.
- **2 Segmented Buildings (13 NBT Templates, Java 1.21.1 DataVersion 3955):**
  - **Grand Royale Palace** (`96×96×28`, 9 segments, 180 furnished anchors)
  - **Salón Royale** (`48×56×23`, 4 segments, 69 furnished anchors)
- **Safe 5-Phase Administrative Placement:** Non-destructive inspection (`/casino admin structure inspect`), protection against accidentally overwriting containers/player builds/protected entities with explicit confirmation tokens, checked `placeInWorld()` results, anchor post-verification, and full block/NBT rollback on failure.
- **Natural Worldgen:** Disabled by default (`v3NaturalGenerationEnabled = false`); site planner prepared offline pending live in-game Minecraft 1.21.1 validation.

---

## Security, Persistence & Integrity

- **Crash-Safe Virtual Economy (Classic 5 Games):** Atomic transaction journal with durable player checkpoints (`INSTANT` or `STRICT`), plus safe atomic journal compaction (`/casino admin compact`) that refuses compaction whenever open rounds or pending operations exist.
- **Session-Bound Networking & Multiblock Hardening:** Strict `sessionId` binding prevents stale packets from closed sessions from affecting reopened tables; global rate limits; piston-immune multiblocks; persistent chunk-load orphan reconciliation (`GrandMultiblockCleanupLedger`) with zero per-tick world scans.
- **Localization:** English (`en_us`), Spanish — Spain (`es_es`), Spanish — Mexico (`es_mx`).

> **Validation Status:** Grand V3.1 engineering hardening is validated via standalone JUnit, compilation, static resource/NBT audits, and JAR verification. Live in-Minecraft validation (GameTests, runtime benchmarks, natural chunk generation, and V3.1 shader compatibility with Sodium/Iris) is pending owner testing.

---

## Dependencies

- **Minecraft:** `1.21.1` · **Java:** `21+` · **Fabric Loader:** `>= 0.17.2`
- **Fabric API** · **Cobblemon:** `>= 1.8.0` · **CobbleDollars** (for the 5 classic games)

## Commands

- `/casino`, `/casino balance`, `/casino stats`
- `/casino admin status|diagnostics|recover|compact|reload` *(configurable OP level, default 2)*
- `/casino admin structure list|inspect|place|confirm` *(placement/confirmation configurable OP level, default 3)*
