# Cobble Royale Casino

**Cobble Royale Casino** brings a complete Art Deco casino experience to **Minecraft 1.21.1 (Fabric)** using **Cobblemon** and virtual **CobbleDollars**. Place physical animated tables, slot machines, multiblock grand roulette tables, and matching casino furniture anywhere in your world or multiplayer server.

*Virtual entertainment only: all wagers and payouts use in-game CobbleDollars (or zero-cost Practice mode) with no connection to real money.*

## Games Included

* **5-Line Slot Machine (3×3):** Animated cabinet with clickable pull lever, glowing payline indicators, and server-authoritative paytable.
* **Blackjack:** Classic 6-deck rules, dealer stands on soft 17, 3:2 natural Blackjack, Hit, Stand, Double, and Split (side-by-side hands).
* **Texas Hold'em Poker:** Play solo vs AI (`CobbleBot` with 5 difficulty profiles), 1v1 duels, or open multiplayer tables up to 9 seats with strict server-side card privacy.
* **European Roulette (0) & American Roulette (0 & 00):** Compact 1-block tables and grand 5×2 multiblock tables with integrated stools, live 3D chips, full clickable inside/outside betting boards, and 12-result history displays.

## Placeable Art Deco Furniture

* **Velvet Casino Chair**, **High-Back Velvet Chair**, and **Dealer's Chair** — Sittable seating matching the casino tables.
* **Art Deco Casino Lamp** — Warm casino lighting (light level 14).
* **Casino Reception Counter** & **Cobble Royale Automaton** — Decorative builds with zero tick overhead.

## Key Technical Highlights

* **Crash-Safe Virtual Economy:** Atomic journal + durable player checkpoints (`INSTANT` mode by default, ~1–2 ticks; optional `STRICT` mode) protect against CobbleDollars duplication or loss.
* **Full Multiplayer Safety:** Rate limiting, revision checks, cross-table double-seat prevention, piston protection on multiblock tables, out-of-turn rejection, range checks, admin diagnostics/recovery, and safe refunds if a table is broken or a player disconnects.
* **Persistent Practice Mode:** Toggle free demo play per table (saved across restarts) or globally via `config/cobbleroyale.json`.
* **Performance & Mod Compatibility:** Benchmarked up to 250 tables (`p95 = 0.10 ms`, `0 GC`) and active multi-game server load (`20.00 TPS`), with **Sodium** and **Iris** visual compatibility.
* **Localization:** English (`en_us`), Spanish (Spain `es_es`), and Spanish (Mexico `es_mx`).

## Required Dependencies

* **Minecraft 1.21.1** & **Java 21**
* **Fabric Loader** `>= 0.17.2`
* **Fabric API**
* **Cobblemon** `>= 1.8.0`
* **CobbleDollars** (verified on `2.0.0+Beta-5.1` and `2.0.0+Beta-6.1`)

## Installation

1. Install Fabric Loader (`>= 0.17.2`) for Minecraft 1.21.1 on Java 21.
2. Add **Cobble Royale Casino**, **Fabric API**, **Cobblemon**, and **CobbleDollars** to both the client and server `mods/` folders.
3. Start the game to auto-generate `config/cobbleroyale.json` and craft tables or access them from the **Cobble Royale Casino** creative tab.
