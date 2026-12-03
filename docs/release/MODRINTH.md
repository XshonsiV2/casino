# Cobble Royale Casino

**Bring an Art Deco casino floor to your Cobblemon world — powered 100% by virtual CobbleDollars.**

Cobble Royale Casino is a Fabric entertainment mod for **Minecraft 1.21.1** adding five physical, animated, server-authoritative casino games and a full suite of matching Art Deco furniture blocks crafted specifically for Cobblemon servers and singleplayer worlds.

> **Virtual Economy Only:** All wagers and payouts use in-game virtual CobbleDollars (or zero-cost Practice mode). There is no real-money integration or monetization of any kind.

---

## Included Games

- **5-Line Slot Machine (`3×3`)** — Physical cabinet with interactive pull lever, illuminated payline rails, server-synchronized paytable, and smooth 3D reel animations.
- **Blackjack** — 6-deck shoe, dealer stands on soft 17, `3:2` natural Blackjack, Hit, Stand, Double Down, Split (side-by-side split hands with active-hand indicator), and clear Win / Push / Return / Dealer Wins outcomes.
- **Texas Hold'em Poker** — Adaptive oval table supporting **vs AI** (5 distinct `CobbleBot` profiles: Beginner, Tight, Balanced, Wild, Advanced), **1v1**, and **Open Table** (up to 9 players), with dealer button, blinds, live pot, and strict server-enforced hole-card privacy.
- **European Roulette (`0`) & American Roulette (`0`, `00`)** — Full clickable inside & outside betting layouts (`157` / `158` canonical bets), fullscreen zoomed wheel spin without UI overlap, 7 chip denominations (`10` to `10M`), Undo / Clear / Repeat / Double, 12-spin history bar, plus **5×2 Grand Roulette multiblock tables** with integrated stools and live 3D chips.

## Art Deco Furniture & Decor

Every piece is built to match the tables with original pixel art textures, accurate rotated hitboxes, and zero block-entity tick overhead:
- **Velvet Casino Chair**, **High-Back Velvet Chair**, and **Dealer's Chair** (all sittable)
- **Art Deco Casino Lamp** (emits warm light level 14)
- **Casino Reception Counter**
- **Cobble Royale Automaton**

## Security, Persistence & Performance

- **Server-Authoritative & Crash-Safe:** All RNG, payouts, and CobbleDollars transfers run strictly on the server with an atomic transaction journal and durable player checkpoints (`INSTANT` ~1–2 ticks by default, or `STRICT` vanilla-save mode).
- **Anti-Exploit Protections:** Prevents currency duplication, packet replay, spam bursts, double seating across tables, piston corruption of multiblock tables, out-of-turn actions, out-of-range packets, and hole-card leaks.
- **Persistent Practice Mode:** Toggle free practice mode directly on any table (persists across chunk reloads and restarts) or enforce server-wide `demoOnlyMode`.
- **Optimized for Servers & Shaders:** Verified at `p95 = 0.10 ms` MSPT up to 250 tables (`0 GC`) and `p95 = 1.17 ms` under 12 simultaneous active multi-game tables (`20.00 TPS`), with zero-allocation 3D renderer caches and tested alongside **Sodium** and **Iris**.
- **Languages:** English (`en_us`), Spanish — Spain (`es_es`), Spanish — Mexico (`es_mx`).

---

## Dependencies

- **Minecraft:** `1.21.1`
- **Java:** `21+`
- **Fabric Loader:** `>= 0.17.2`
- **Fabric API**
- **Cobblemon:** `>= 1.8.0`
- **CobbleDollars** (tested with `2.0.0+Beta-5.1` and `2.0.0+Beta-6.1`)

## Quick Installation

1. Install **Fabric Loader** (`>= 0.17.2`) for **Minecraft 1.21.1** with **Java 21**.
2. Drop `cobble-royale-casino`, **Fabric API**, **Cobblemon**, and **CobbleDollars** into `mods/` on both client and server.
3. Launch to generate `config/cobbleroyale.json` (ready to play out of the box with `INSTANT` durable settlement).
4. Craft any table or furniture block (or pick them from the **Cobble Royale Casino** creative tab), right-click to join, and play!

## Commands

- `/casino balance` — Check your exact CobbleDollars balance.
- `/casino stats` — View recorded rounds, total wagered, and total paid.
- `/casino admin status` *(OP 2)* — Inspect live economy, settlement mode, AI profile, and disabled games.
- `/casino admin diagnostics` *(OP 2)* — Read-only operational diagnostics for tables, seats, viewers, economy, and journal state.
- `/casino admin recover` *(OP 2)* — Safely reset stuck sessions and refund uncommitted rounds through the journal.
- `/casino admin reload` *(OP 2)* — Hot-reload `config/cobbleroyale.json`.
