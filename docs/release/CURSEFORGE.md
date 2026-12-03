# Cobble Royale Casino (Grand V3.1)

**Cobble Royale Casino** brings 17 physical, server-authoritative games, 31 monumental Art Deco multiblock assemblies, and 2 segmented casino buildings to **Minecraft 1.21.1 (Fabric)** with **Cobblemon** and **CobbleDollars**.

*Virtual entertainment only: the 5 classic games use virtual CobbleDollars (or zero-cost Practice mode), while the 12 Grand V3 minigames use free, bounded, non-purchasable, non-transferable session points completely isolated from CobbleDollars.*

## 17 Games Included

* **5 Classic CobbleDollars Games (Compact & Grand V3 Models):**
  * **5-Line Slot Machine (3×3)** — Interactive cabinet with server-authoritative paytable and 3-reel stops.
  * **Blackjack** — 6-deck shoe, dealer stands on soft 17, 3:2 natural Blackjack, Hit, Stand, Double, and Split.
  * **Texas Hold'em Poker** — Solo vs AI (`CobbleBot` with 5 profiles), 1v1 duels, or open multiplayer tables up to 9 seats with strict server-side hole-card privacy.
  * **European Roulette (0) & American Roulette (0 & 00)** — Full clickable inside/outside betting layouts, explicit `0` vs `00` distinction, and 12-result history.
* **12 Grand V3 Free-Points Minigames (Dedicated `GrandTableScreen` Interfaces):**
  * **Coin Flip**, **Hi-Lo**, **Chuck-a-Luck**, **Red Dog**, **Fan-Tan**, **Andar Bahar**, **Boule**, **Five-Card Stud**, **Mines**, **Limbo**, **Crash**, and **Omaha** (exact 2+3 hand evaluator and bounded AI).

## 31 Grand Multiblock Models & 2 Segmented Buildings

* **31 Grand V3 Multiblocks:** 17 monumental game tables/machines + 14 zero-BlockEntity Art Deco furniture assemblies (chandeliers, columns, carpets, settees, perches, vitrines, reception, screens, signs, floor lamps, automaton), plus the 6 classic Art Deco decor blocks.
* **2 Segmented Buildings (13 NBT Templates, DataVersion 3955):**
  * **Grand Royale Palace** (96×96×28, 9 segments, 180 furnished anchors)
  * **Salón Royale** (48×56×23, 4 segments, 69 furnished anchors)
* **Safe Administrative Placement:** Inspect footprints non-destructively, protect existing builds/containers/entities with confirmation tokens, verify every segment placement and anchor, and roll back blocks + NBT automatically if any segment fails.
* **Natural Worldgen:** Disabled by default (`v3NaturalGenerationEnabled = false`); pending live in-game Minecraft 1.21.1 validation.

## Technical & Safety Highlights

* **Crash-Safe Virtual Economy:** Atomic journal + durable player checkpoints (`INSTANT` or `STRICT`) + safe atomic journal compaction (`/casino admin compact`) that never runs while operations are pending.
* **Hardened Multiplayer & World Integrity:** Session-bound V3.1 networking (`sessionId`), per-player global rate limits, strict Mines/Omaha/Stud/Crash privacy, piston-immutable multiblocks, and persistent chunk-load orphan cleanup with zero per-tick world scans.
* **Localization:** English (`en_us`), Spanish (Spain `es_es`), and Spanish (Mexico `es_mx`).
* **Validation Note:** V3.1 engineering hardening is verified by standalone JUnit, compilation, and static NBT/manifest checks; live in-game validation (GameTests, runtime benchmarks, and V3.1 shader checks) is reserved for owner testing.

## Required Dependencies

* **Minecraft 1.21.1** & **Java 21+**
* **Fabric Loader** `>= 0.17.2`
* **Fabric API**
* **Cobblemon** `>= 1.8.0`
* **CobbleDollars** (for the 5 classic games)
