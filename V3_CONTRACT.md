# COBBLE ROYALE GRAND V3 — SHARED CONTRACT (ANTIGRAVITY ↔ CODEX)

> Este documento conserva el contrato original de práctica V3. La práctica actual usa el protocolo V3.1 con versión de trama 4. En V4.1, las rondas financiadas se gestionan por configuración y reciben el canal adicional de instantáneas `minigame_economy_snapshot_v41`. [Contrato económico V4.1](ECONOMY_V41_REPORT.md).

**Contract Schema Version:** `3` (`PROTOCOL_VERSION_V3 = 3`)  
**Namespace:** `cobbleroyale`  
**Mod Version:** `0.1.0-alpha` (unchanged until owner authorization)  
**Engineering Branch:** `engineering/grand-v3-games`  
**Base Commit SHA:** `bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4` (`origin/engineering/production-hardening`)  
**Protocol Compatibility:** Strictly **additive**. Protocol v2 (`table_action_v2`, `table_snapshot_v2`, `table_visual_snapshot_v2`, `table_notice_v2`) and all 5 original CobbleDollars games (`slots`, `blackjack`, `european_roulette`, `american_roulette`, `poker`) plus `european_roulette_grand`, `american_roulette_grand`, and the 6 decorative blocks remain **100% unchanged**.

---

## 1. Scope & Free-Points Guarantee

All 12 V3 games are **Minecraft entertainment minigames using free, bounded, non-transferable, non-purchasable, non-redeemable session points**:
- Zero connection to CobbleDollars, `CasinoEconomy`, `CasinoJournal`, or external payments.
- Session points cap: `MAX_SESSION_POINTS = 10_000` per player per table session; reset when leaving the table, disconnecting, or restarting the server.
- No adaptive probabilities, no loss-chasing bonuses, no autoplay/autocashout, no real-money multipliers, no commercial casino trademarks.
- Server is strictly authoritative for RNG, phases, turns, ticks, validation, privacy, and scoring. Client art/UI consumes only authorized public/private snapshot fields.

---

## 2. Ratified Registry Catalog (12 V3 Minigames)

All IDs use namespace `cobbleroyale`. Every Grand V3 multiblock has:
- **Root controller block & item:** `cobbleroyale:<game_id>_grand` (only block holding `MinigameBlockEntity` and server/client ticker; blockstate has 4 horizontal `facing` values).
- **Secondary part block (no item, no BlockEntity, no ticker):** `cobbleroyale:<game_id>_grand_part` (properties: `facing`, `ox` `0..W-1`, `oy` `0..H-1`, `oz` `0..D-1`; `PushReaction.BLOCK`).
- **World coordinate convention (identical to `GrandRoulettePart.localToWorld`):**
  - Local `(lx, ly, lz)` with `lx ∈ [0, W-1]` (left→right facing table), `ly ∈ [0, H-1]` (bottom→top), `lz ∈ [0, D-1]` (front→back).
  - Root controller sits at local `(0, 0, 0)`.
  - World offset from root for `facing`:
    - `NORTH` (0°): `(-lx, +ly, +lz)`
    - `EAST` (90° CW): `(-lz, +ly, -lx)`
    - `SOUTH` (180°): `(+lx, +ly, -lz)`
    - `WEST` (270° CW): `(+lz, +ly, +lx)`

| Phase | `game_id` | Design Name | Root Block / Item ID | Part Block ID | Footprint `W×D×H` | Max Seats | Anchor / Pivot (local) | Seat Local Anchors `(lx, ly, lz)` | Primary Texture Dir |
|---|---|---|---|---|---|---|---|---|---|
| A | `coin_flip` | Coin Flip · Royal Mint | `cobbleroyale:coin_flip_grand` | `cobbleroyale:coin_flip_grand_part` | `4×3×4` | 1 | `(0,0,0)` / `(2.0, 0.0, 1.5)` | `(1.5, 0.0, -0.8)` | `textures/block/v3/coin_flip/` |
| A | `hilo` | Hi-Lo · Crown Duel | `cobbleroyale:hilo_grand` | `cobbleroyale:hilo_grand_part` | `4×3×2` | 1 | `(0,0,0)` / `(2.0, 0.0, 1.5)` | `(1.5, 0.0, -0.8)` | `textures/block/v3/hilo/` |
| A | `chuck_a_luck` | Chuck-a-Luck · Golden Cage | `cobbleroyale:chuck_a_luck_grand` | `cobbleroyale:chuck_a_luck_grand_part` | `5×3×4` | 4 | `(0,0,0)` / `(2.5, 0.0, 1.5)` | `(0.5,0,-0.8), (1.8,0,-0.8), (3.2,0,-0.8), (4.5,0,-0.8)` | `textures/block/v3/chuck_a_luck/` |
| A | `red_dog` | Red Dog · Scarlet Hound | `cobbleroyale:red_dog_grand` | `cobbleroyale:red_dog_grand_part` | `5×3×2` | 1 | `(0,0,0)` / `(2.5, 0.0, 1.5)` | `(2.0, 0.0, -0.8)` | `textures/block/v3/red_dog/` |
| B | `fan_tan` | Fan-Tan · Jade Chamber | `cobbleroyale:fan_tan_grand` | `cobbleroyale:fan_tan_grand_part` | `5×3×2` | 4 | `(0,0,0)` / `(2.5, 0.0, 1.5)` | `(0.5,0,-0.8), (1.8,0,-0.8), (3.2,0,-0.8), (4.5,0,-0.8)` | `textures/block/v3/fan_tan/` |
| B | `andar_bahar` | Andar Bahar · Twin Palaces | `cobbleroyale:andar_bahar_grand` | `cobbleroyale:andar_bahar_grand_part` | `6×3×2` | 4 | `(0,0,0)` / `(3.0, 0.0, 1.5)` | `(0.8,0,-0.8), (2.2,0,-0.8), (3.8,0,-0.8), (5.2,0,-0.8)` | `textures/block/v3/andar_bahar/` |
| B | `boule` | Boule · Nine Crowns | `cobbleroyale:boule_grand` | `cobbleroyale:boule_grand_part` | `6×5×3` | 6 | `(0,0,0)` / `(3.0, 0.0, 2.5)` | `(0.5,0,-0.8), (1.7,0,-0.8), (2.9,0,-0.8), (4.1,0,-0.8), (5.3,0,-0.8), (6.4,0,1.5)` | `textures/block/v3/boule/` |
| B | `stud` | Sovereign Court · Five-Card Stud | `cobbleroyale:stud_grand` | `cobbleroyale:stud_grand_part` | `6×3×2` | 4 | `(0,0,0)` / `(3.0, 0.0, 1.5)` | `(0.8,0,-0.8), (2.2,0,-0.8), (3.8,0,-0.8), (5.2,0,-0.8)` | `textures/block/v3/stud/` |
| C | `mines` | Mines · Emerald Vault | `cobbleroyale:mines_grand` | `cobbleroyale:mines_grand_part` | `5×5×2` | 1 | `(0,0,0)` / `(2.5, 0.0, 2.5)` | `(2.0, 0.0, -0.8)` | `textures/block/v3/mines/` |
| C | `limbo` | Limbo · Astral Observatory | `cobbleroyale:limbo_grand` | `cobbleroyale:limbo_grand_part` | `5×3×4` | 1 | `(0,0,0)` / `(2.5, 0.0, 1.5)` | `(2.0, 0.0, -0.8)` | `textures/block/v3/limbo/` |
| C | `crash` | Crash · Royale Launch | `cobbleroyale:crash_grand` | `cobbleroyale:crash_grand_part` | `7×4×5` | 6 | `(0,0,0)` / `(3.5, 0.0, 2.0)` | `(0.6,0,-0.8), (1.8,0,-0.8), (3.0,0,-0.8), (4.2,0,-0.8), (5.4,0,-0.8), (6.4,0,-0.8)` | `textures/block/v3/crash/` |
| C | `omaha` | Omaha · Imperial Table | `cobbleroyale:omaha_grand` | `cobbleroyale:omaha_grand_part` | `7×4×2` | 6 | `(0,0,0)` / `(3.5, 0.0, 2.0)` | `(0.6,0,-0.8), (2.2,0,-0.8), (4.8,0,-0.8), (6.4,0,-0.8), (6.4,0,2.2), (0.6,0,2.2)` | `textures/block/v3/omaha/` |

**BlockEntity Type:** `cobbleroyale:minigame_table` (`MinigameBlockEntity`, bound ONLY to the 12 `<game_id>_grand` root blocks).  
**Legacy Catalog Preserved:** `slots`, `blackjack`, `european_roulette`, `american_roulette`, `poker`, `european_roulette_grand`, `american_roulette_grand`, plus the 6 decor blocks (`velvet_chair`, `high_back_chair`, `dealer_stool`, `art_deco_lamp`, `casino_counter`, `royale_automaton`).

---

## 3. Versioned Additive Network Protocol (v3)

**No enum ordinals are transmitted on the wire.** All identifiers, phases, action names, input types, and card codes are explicit bounded ASCII strings.

### 3.1 Channels
- **C2S Action:** `cobbleroyale:minigame_action_v3` (`MinigameActionPayload`)
- **S2C Snapshot:** `cobbleroyale:minigame_snapshot_v3` (`MinigameSnapshotPayload`)
- **S2C Notice:** `cobbleroyale:minigame_notice_v3` (`MinigameNoticePayload`)

Every v3 packet begins with `protocolVersion` (VarInt = `3`). Decoding any version `!= 3` throws `IllegalArgumentException` and incompatible clients receive a clear translated message (`casino.cobbleroyale.protocol.incompatible`).

### 3.2 Wire Limits (Strictly Enforced in Constructors & Codecs)
| Field | Limit | Pattern / Constraint |
|---|---|---|
| `gameId`, `phase`, `actionId`, `inputType`, `fieldKey` | `<= 40` chars | `[a-z0-9_]+` |
| `sessionId`, `roundId` | `<= 40` chars | UUID string or empty `""` |
| `option` / `fieldValue` | `<= 192` chars | Safe printable ASCII/UTF-8 (option: `[a-zA-Z0-9_.:-]*`, `<= 64` chars) |
| `publicFields` / `privateFields` | `<= 48` entries each | Ordered key-value string map |
| `publicCards` / `privateCards` | `<= 24` cards each | Canonical 2–3 char codes (`2C`..`AS`, `10H`) |
| `controls` | `<= 32` entries | `MinigameControl(actionId, labelKey, inputType, optionHint)` |
| `lines` | `<= 48` entries | `TableText` (reused localized text wire type) |
| `revision` | `>= 0` (VarLong) | Monotonic per table session |

### 3.3 Standard Phases (String IDs)
- `lobby`: Table open, waiting for seat/action.
- `staging`: Multi-seat selection or countdown before lock (`chuck_a_luck`, `fan_tan`, `andar_bahar`, `boule`, `crash`, `omaha`).
- `playing`: Round active (player decisions, stepped reveal, flight, or multi-street play).
- `showing`: Authorized final outcome displayed before returning to `lobby`.

### 3.4 Standard Session Actions (All 12 Games)
- `join`: Take a seat (server validates capacity, range, single-table seat rule).
- `leave`: Vacate seat (cancels player's uncommitted staging state; folds/forfeits active turn safely).
- `close`: Stop watching snapshot updates (revision must be in `[initialRevision, currentRevision]`).
- `cancel`: Explicitly cancel an active solo round (awards `0` points, transitions cleanly to `lobby`).
- `new_round`: Return from `showing` to `lobby` immediately (optional shortcut).

### 3.5 Per-Game Actions, Inputs & Snapshot Fields
Exact synthetic JSON examples for every game live in `docs/v3/fixtures/<game_id>.json`.

| `game_id` | Game Actions (`actionId` + `option`) | Public Snapshot Fields (`publicFields` / `publicCards`) | Private Recipient Fields (`privateFields` / `privateCards`) | Strictly Hidden Until Authorized Reveal |
|---|---|---|---|---|
| `coin_flip` | `flip` (`option`: `crown` \| `crest`) | `selected_side`, `result_side`, `outcome`, `round_points`, `session_points` | `own_points` | No future coin flip exists prior to `flip` |
| `hilo` | `start_round`, `guess` (`higher` \| `lower`), `finish_round` | `current_card`, `previous_card`, `remaining_cards`, `streak`, `last_outcome`, `round_points`, `session_points`; `publicCards=[current]` | `own_points` | Entire remaining deck order & next card |
| `chuck_a_luck` | `select_number` (`1`..`6`), `roll_now` | `dice` (`"d1,d2,d3"`), `selections`, `matches`, `round_points`, `session_points` | `own_selection`, `own_matches`, `own_points` | Dice values before lock |
| `red_dog` | `start_round`, `draw_third`, `pass` | `low_card`, `high_card`, `spread`, `third_card`, `outcome`, `round_points`; `publicCards=[low, high, (third)]` | `own_points` | 3rd card & remaining deck until `draw_third` |
| `fan_tan` | `select_sector` (`1`..`4`), `reveal_now` | `selections`, `winning_sector`, `outcome`, `round_points` | `own_sector`, `own_points` | Hidden bead count (never transmitted) & winning sector prior to lock |
| `andar_bahar` | `select_side` (`andar` \| `bahar`), `deal_now` | `joker_card`, `starting_side`, `dealt_count`, `andar_count`, `bahar_count`, `matched_side`, `outcome`; `publicCards=[joker, ...revealed]` | `own_side`, `own_points` | Unrevealed deck cards & future deal sequence |
| `boule` | `select_zone` (`number:1`..`9` \| `outside:red\|black\|odd\|even\|low\|high`), `spin_now` | `wheel_order` (`"1,4,7,2,5,8,3,6,9"`), `winning_sector`, `winning_index`, `winning_color`, `history`, `selections` | `own_zone`, `own_points` | Winning sector prior to spin lock |
| `stud` | `start_round`, `play`, `fold` | `dealer_upcard`, `dealer_qualified`, `dealer_rank`, `seat_statuses`, `outcomes`; `publicCards=[dealerUpcard]` (or all 5 at `showing`) | `own_cards_count`, `own_rank`, `own_outcome`, `own_points`; `privateCards=[5 hole cards]` | Dealer's 4 hole cards & other players' hands until authorized showdown |
| `mines` | `start_round` (`option`: hazard count `1`..`10`, default `5`), `reveal` (`option`: `0`..`24`), `finish_round` | `grid_size` (`5`), `hazard_count`, `board_mask` (25 chars: `.` hidden, `S` safe, `H` hazard only in `showing`), `safe_revealed`, `round_points`, `outcome` | `own_points` | All hazard coordinates while `phase == playing` |
| `limbo` | `launch` (`option`: target hundredths `105`..`10000`, e.g. `200` = `2.00`) | `target_basis`, `result_basis`, `outcome`, `round_points`, `session_points` | `own_points` | Result prior to `launch` |
| `crash` | `board`, `launch_now`, `stop` | `start_tick`, `server_tick`, `current_altitude_basis`, `max_ticks`, `crash_tick` (only in `showing`), `crash_altitude_basis` (only in `showing`), `riders` | `own_boarded`, `own_stopped_altitude`, `own_points` | `crash_tick` and `crash_altitude_basis` while `phase == playing` |
| `omaha` | `omaha_mode_ai`, `omaha_mode_open`, `start_round`, `fold`, `check`, `call`, `raise` (`option`: raiseTo integer), `all_in` | `mode`, `street`, `pot`, `dealer_seat`, `current_turn`, `amount_to_call`, `min_raise_to`, `seats`, `history`; `publicCards=[board 0..5]` | `own_stack`, `own_committed`, `own_best_rank`, `own_points`; `privateCards=[4 hole cards]` | Opponents' 4 hole cards (never revealed if folded) & remaining deck |

---

## 4. Visual BlockEntity Sync Contract (For Codex 3D Renderers)

`MinigameBlockEntity` synchronizes lightweight visual metadata via vanilla block-entity update tag (never per-tick packets, never private secrets):
- `GameId` (String): `MinigameId.id()`
- `VisualPhase` (Int `0..3`): `0` idle/lobby, `1` staging/active, `2` animating/revealing, `3` showing result
- `VisualTicks` (Int `0..20000`): client/server local elapsed animation ticks
- `VisualDuration` (Int `0..12000`): target animation duration in ticks
- `VisualResult` (Int): game-specific public visual code (`-1` none; CoinFlip `0=crown,1=crest`; Boule `1..9`; FanTan `1..4`; Chuck-a-Luck packed `(d1<<8)|(d2<<4)|d3`; Limbo `resultBasis`; Crash `crashAltitudeBasis` only when `VisualPhase == 3`; etc.)
- `VisualAux` (Int): optional secondary public visual parameter (e.g. Boule `sectorIndex` `0..8`, Mines `safeRevealed`, AndarBahar `winningSide`)

---

## 5. Codex Manifest & Worldgen Integration Contract

When Codex exports its art/worldgen manifest, Antigravity consumes:
1. **Multiblock manifest** (`data/cobbleroyale/v3_manifests/multiblocks.json`, optional override validated at load):
   - Verifies `game_id`, `footprint [W, D, H]`, `pivot`, `seat_anchors`, and `hitboxes` against strict bounds (`W, D <= 9`, `H <= 6`, max 180 parts).
2. **Worldgen structures** (`data/cobbleroyale/worldgen/...`):
   - Validated via `V3WorldgenValidator`: valid `cobbleroyale:*` IDs, allowed dimensions, optional config toggle (`v3WorldgenEnabled` in `CasinoConfig`, default `true`), zero orphaned structure references.

---

## 6. Translation Keys Namespace

All V3 strings live in `en_us.json`, `es_es.json`, and `es_mx.json` with strict parity (`TranslationParityTest`):
- Blocks: `block.cobbleroyale.<game_id>_grand` and `block.cobbleroyale.<game_id>_grand_part`
- Actions: `casino.cobbleroyale.v3.action.<action_id>`
- Phases: `casino.cobbleroyale.v3.phase.<phase>`
- Game labels & outcomes: `casino.cobbleroyale.v3.<game_id>.*`
- Shared notices: `casino.cobbleroyale.v3.points.*`, `casino.cobbleroyale.v3.round.*`

---

## 7. Ownership & Git Coordination

- **Antigravity (`engineering/grand-v3-games`):** Owns `src/main/java/**`, `src/test/java/**`, `src/gametest/java/**`, `V3_CONTRACT.md`, `RULES_V3.md`, `docs/v3/fixtures/**`, functional `data/cobbleroyale/loot_table/blocks/*_grand.json`, and functional translation keys in `lang/*.json`.
- **Codex (`design/3d-final-overhaul`):** Owns `src/client/java/**`, `src/main/resources/assets/cobbleroyale/{models,blockstates,textures}/**`, art tooling, UI views, and structure/worldgen assets.
- **CI Safety Note:** `.github/workflows/build.yml` runs `clean build` + `runGameTest` on every `push`. To avoid triggering unauthorized headless Minecraft runs on CI while working in parallel, commits are maintained on local branches until owner-authorized push or coordinated handoff (`git fetch` / local branch checkout in shared clone).
