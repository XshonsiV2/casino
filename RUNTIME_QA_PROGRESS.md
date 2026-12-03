# COBBLE ROYALE GRAND V3.2 — RUNTIME QA & PRODUCTION PROGRESS

- **Branch**: `fix/grand-v3.2-runtime-qa` (created from `integration/grand-v3.1` @ `2342d53`)
- **Current Phase**: **ALL PHASES A–I COMPLETE — VERIFIED & PACKAGED FOR RELEASE**

---

## Phases G–I — Live Minecraft 1.21.1 QA, Benchmarks, Release Package & Docs (COMPLETE)

1. **Live Minecraft 1.21.1 Runtime QA (`-PenableQaClient=true runQaClient`, OpenGL GPU, 60 mods)**:
   - Loaded Minecraft `1.21.1`, Fabric `0.20.1`, Cobblemon `1.8.4`, CobbleDollars `2.0.0+Beta-5.1`, Cobble Royale `0.1.0-alpha` on AMD Radeon (`radeonsi`, `1280×720`).
   - Caught and fixed real runtime resource warning `royale_table_perch#part=unused` (added `part=unused` mapping to generator & `royale_table_perch.json`), achieving **0 warnings and 0 errors** from `cobbleroyale` in `latest.log`.
   - Caught and polished Crash dynamic auto-scaling Y-axis (`1x / 1.5x / 2x / 3x / 5x / 10x / 20x / 60x`), removed subtle curve tip plateau during interpolation, and locked hero multiplier / curve tip / footer readout 1:1 (`x1.55` == `Flight altitude: 1.55 · Tick: 12`).
   - Captured & visually verified all **15 live in-game screenshots** in `art/runtime_qa/grand_v3.2/08_ingame/` (gallery day/night, heroes, 4 facings N/E/S/W, inventory/hotbar/hand, live Crash ascent + live manual eject + live mid-air 3D rocket at `14.80x`, live Slots Grand CobbleDollars `5K` balance, and live placement + interiors of `salon_royale` in `344 ms` and `grand_royale_palace` in `281 ms`).
2. **Controlled Performance Benchmarks & Sodium/Iris Audit (`10_performance/PERFORMANCE_BENCHMARK_V3.2.md`)**:
   - **Client GPU**: `1,445.9 FPS` empty baseline; `268.6 FPS` (`p95 = 5.61 ms`) all 35 Grand V3.2 assemblies in one frustum; `557.9 FPS` (`p95 = 3.08 ms`) `salon_royale`; `404.5 FPS` (`p95 = 4.54 ms`) `grand_royale_palace`.
   - **Headless Dedicated Server (`-PcasinoBenchmark=true runGameTest`, 33/33 PASS)**: `< 0.01 ms/tick` idle delta for 128 tables (`0` GC); `p50 = 0.7742 ms`, `p95 = 2.8448 ms` for 12 active tables + 12 players (`20.00 TPS`); `p50 = 0.0971 ms`, `p95 = 0.1189 ms` at 250 tables (`20.00 TPS`, `0` GC).
   - **Sodium / Iris**: Render pipeline static/runtime audit `PASS`; live execution with external Sodium/Iris JARs documented honestly as `NOT RUN`.
3. **Final Verification Suite, Docs & Release Package**:
   - `verify_casino_art.py` PASS · `verify_grand_v3.py` PASS · `VerifyGrandVisualPose` PASS · `VerifyGrandLayout` PASS · **261/261 JUnit PASS** (44 suites) · **30/30 GameTests PASS** · `verifyReleaseJar` PASS (`SHA-256 1766e983573e53f887d2067891193ecf0bc4b3a03fe1b8b4af82c94002014392`, zero `qa/`/`gametest/`/`.blend`/`.bbmodel` leaks).
   - Authored `RUNTIME_QA_REPORT.md`, `GALERIA_V3.2.md`, `MANUAL_QA_V3.2.md`, `INSTALACION.md`, updated `CHANGELOG.md`, and assembled complete release package at `~/Descargas/Cobble-Royale-Grand-V3.2/`.

---

## Phases C–F — Art Direction, 3D Sculpting, Materials, Independent Art Critique, Furniture Recipes & UI/Anim Evidence (COMPLETE)

### Changes Applied & Verified
1. **Art Direction, Asset Briefs & Reference Board (Phase C)**:
   - Authored `art/runtime_qa/grand_v3.2/01_reference_boards/ART_DIRECTION_V3.2.md`, `reference_board_v3.2.png`, and `ASSET_MANIFEST_V3.2.json` across all 6 Art Déco families and 31 assemblies.
   - Built reproducible Blender 5.3.0 Cycles multi-angle studio pipeline (`tools/grand_v32_blender_studio.py`: 7 views including Player POV `y=1.62` + 1.8-block scale figure + neutral 3-point lighting) and exported `art/grand_v3/studio/grand-v3.2.blend`.
2. **26 Material Textures & Full 31-Asset 3D Overhaul (Phases D–E)**:
   - Rebuilt all 26 16×16 material textures in `tools/generate_grand_v3.py` & `grand_v3_geometry.py` (cabinet-grade walnut/ebony grain, Carrara organic marble veining, speckled porphyry, satin-brushed metals, micro-twill velvet/baize, backlit diffusers, clean museum glass, 96×32 crisp 2× enamel signage).
   - Upgraded all 15 Hero models + remaining 16 assemblies while preserving 100% of manifest placement contracts (`797` static parts, `58` motion groups, `13` NBT building segments / `59,870` blocks, DV `3955`).
   - Added 14 balanced, collision-free Survival crafting recipes for all Grand V3 decorative furnishings (`src/main/resources/data/cobbleroyale/recipe/royale_*.json`), verified by `GrandFurnitureRecipesTest` and `build.gradle` `verifyReleaseJar`.
3. **Independent Art Critic Loop (Agent E — Read-Only Visual & Geometric Audit)**:
   - Round 1 scored **7.4 / 10 (`NEEDS_POLISH`)**, identifying floating mechanisms (`coin_flip`, `chuck_a_luck`, `royale_automaton_grand` hands/tray, `royale_chandelier` collars, `limbo` globe/rings, `stud`/`andar_bahar` idle cards), exact Y=27 Z-fighting on `royale_vitrine`, protruding `1.10 vx` dealer drawer flaps on `blackjack`/`andar_bahar`/`hilo`, blank slot drums & upright cards, and 180°-inverted roulette/boule numerals from player seats.
   - Applied every P0/P1/P2 remediation (vertical nickel mint spindle on `coin_flip`, horizontal axle trunnions + equatorial band on `chuck_a_luck`, inward gloved tray grip on `royale_automaton_grand`, zero-overlap `royale_vitrine` glazing + clear astrolabe view, solid `royale_chandelier` collars, connected `limbo` astrolabe + luminous pointer, recessed backing aprons on semicircular tables, relief Art Déco slot symbols & royal playing-card faces, 180° upright numeral UV rotation on roulettes & boule, removed 2 orphan motion JSONs).
   - Round 2 Independent Re-Audit scored **8.6 / 10 (`PASS`)** with **0 coplanar Z-fighting across all 31 assemblies** and **0 structural floating defects** (recorded in `art/runtime_qa/grand_v3.2/INDEPENDENT_ART_CRITIQUE_V3.2.md`).
4. **UI/UX & Animation Evidence (Phase F)**:
   - Generated localized V3.2 UI sheets (`06_interfaces/interfaces_v3.2_{es_es,en_us}.png` and 4-state `crash_ui_states_v3.2.png`), 17-game animation poses (`05_animation/poses_v3.2.png`), 4-keyframe Blender Cycles Crash ascent sequence (`05_animation/crash_flight_sequence_v3.2.png`), before/after comparison sheets (`09_before_after/`), 31-asset collection sheet (`11_final_gallery/coleccion_v3.2.png`), and V3.2 building cuts/floorplans (`07_buildings/`).

---

## Phase B — Critical Fixes: Crash, Visual Sync, Economy & GameTest Regression (COMPLETE)

### Changes Applied & Verified
1. **Crash Live Ascending Telemetry & Non-Revision-Bumping Heartbeats (`CrashHandler`, `MinigameHandler`, `MinigameSession`, `GrandVisualState`)**:
   - Added `GrandVisualState.EVENT_FLIGHT_TICK = "flight_tick"` and `MinigameHandler.onTelemetryTick()` so `CrashHandler` emits confirmed altitude (`current_altitude_basis`), `elapsed_ticks`, `active_riders`, and `ejected_riders` every 2 server ticks (10 Hz) during active flight.
   - `MinigameSession.publishTelemetry()` broadcasts live snapshots WITHOUT incrementing `revision`, eliminating revision-race rejections when players click `Stop`/`Detener` mid-flight under latency.
   - Preserved strict privacy: `crash_tick` and `crash_altitude_basis` are NEVER included in public snapshots or visual NBT during flight.
   - Fixed `MinigameBlockEntity.updateVisual(GrandVisualState)` and `CasinoBlockEntity.updateVisual()` to preserve `state.visualTicks()` instead of zeroing it.
2. **Crash Telemetry Progress Graph & Smooth Client Interpolation (`GrandLayout`, `GrandPresentationAdapter`, `GrandClientBridge`, `GrandTableScreen`)**:
   - Expanded Crash `meter` layout into a dedicated telemetry graph stage (`~62%` stage height) below a compact live multiplier/status banner.
   - Reconstructed exact confirmed past trajectory `[0..confirmedElapsed]` without extrapolating future ticks; sub-checkpoint smoothing (`100ms`) is strictly clamped `<= confirmedAltitude` (never overtakes server authority).
   - Rendered full Art Déco telemetry canvas: logarithmic reference lines (`1x / 2x / 5x / 15x / 60x`), shaded area under curve, 2px trajectory polyline, rocket beacon tip, emerald dashed eject marker, and crimson crash state.
3. **World 3D Renderer Across All 17 Games & 58 Motion Groups (`GrandAssemblyRenderer`, `GrandVisualPose`, `CasinoRenderers`)**:
   - Rewrote `GrandAssemblyRenderer` to consume typed `GrandVisualState` v2 with per-entity `MotionTracker` (cleared on resource reload), `Sheets.cutoutBlockSheet()`, and max-of-root-and-above lightmap (Sodium/Iris compatible, eliminates dark moving parts atop solid tables).
   - Fixed Crash 3D rocket multiplayer gate (removed `aux == 0 || aux == 1`), added logarithmic `rocketTravelVoxels()` (`0..26` voxels) so `1.00x–5.00x` ascends unmistakably.
   - Animated all previously static motion groups: Mines `lid_1..lid_25` + `revealed_gem` instancing (double-enforcing hazard privacy until `SHOWING`), Fan-Tan `counter_group_1..4` matching `winning_sector`, Limbo smooth dial sweep with sequence retriggering, and animated card deals across all 7 card games (`blackjack`, `poker`, `omaha`, `hilo`, `red_dog`, `andar_bahar`, `stud`).
   - Registered `RenderType.cutout()` for all cutout Grand assemblies (both furniture and games).
4. **Baseline GameTest Regression (`CasinoBlockEntity`)**:
   - Clamped `visualPhase` to `[0..2]` on `CasinoBlockEntity.loadAdditional()` and `updateVisual()`, resolving baseline `CasinoHardeningGameTest.corruptNbtBoundsAreSanitizedOnLoad`.
5. **CobbleDollars Audit & Currency UX (`TableSession`, `GrandTableScreen`, `lang/{en_us,es_es,es_mx}.json`, `tools/generate_grand_v3_ui.py`)**:
   - Confirmed intentional architecture: 5 classic games (compact + Grand V3) use CobbleDollars; 12 V3 minigames use isolated free session points (non-purchasable, non-transferable, non-redeemable).
   - Added 20-tick deduplicated balance refresh for open `LOBBY` viewers and immediate `economy().tick()` nudge on `applyRoundResult()`.
   - Added explicit `Balance · CD` / `Saldo · CD` labels on classic tables and a right-aligned `Free points` / `Puntos gratis` badge + hover tooltip on all 12 free-points tables. Shortened `screen.cobbleroyale.grand.community` to `Community` / `Comunitarias` to eliminate Omaha header truncation.
6. **Automated Verification (Phase B)**:
   - JUnit suite: **260 tests, 0 failures, 0 errors** (including new `CrashTest` telemetry/privacy test and `GrandV32RuntimeRegressionTest` covering telemetry curve, server clamp, eject marker, and 384 resolution/scale/game layouts).
   - Fabric GameTests: **30/30 PASS** (including baseline-repaired `corruptNbtBoundsAreSanitizedOnLoad` and new `crashFlightPublishesLiveTelemetryAndAllowsManualEjectWithoutRevisionRace`).
   - `VerifyGrandVisualPose`: **PASS** (336 wheel sectors, 8 coin faces, 24 dice orientations, 2 scales).
   - `VerifyGrandLayout`: **PASS** (336 layout configurations).
- **Environment**: Linux x86_64, OpenJDK 21 (`/usr/lib/jvm/java-21-openjdk`), Python 3.14 (Pillow 13.0, NumPy 2.5.5), Blender 5.3.0, AMD Radeon GPU (`DISPLAY=:0`), ffmpeg, ImageMagick.

---

## Phase A — Baseline Audit (COMPLETE)

### Baseline Verification Results
| Check | Status | Details |
|---|---|---|
| JUnit (`./gradlew test -x runGameTest`) | PASS | All existing JUnit suites pass (~12s) |
| GameTests (`./gradlew runGameTest`) | **FAIL (1/29)** | `CasinoHardeningGameTest.corruptNbtBoundsAreSanitizedOnLoad`: `Expected VisualPhase clamped to max 2 to be 2, but was 3` |
| `tools/verify_casino_art.py` | PASS | 33 block models, 13 inventory items, 172 blockstates |
| `tools/verify_grand_v3.py` | PASS | 17 games, 14 furnishings, 797 static parts, 58 motion groups, 74,068 quads, 13 NBT templates (59,870 blocks, DV 3955) |
| `tools/VerifyGrandVisualPose.java` | PASS | 336 wheel sectors, 8 coin faces, 24 dice orientations, 2 scales |
| `tools/VerifyGrandLayout.java` | PASS | 336 layout configurations |
| Visual baseline capture | DONE | Copied V3.1 plates to `art/runtime_qa/grand_v3.2/00_baseline/` and inspected visually |

### Reproduced & Root-Caused Defects
1. **[CRITICAL] Crash ascending multiplier frozen & progress graph missing**:
   - `CrashHandler.onTick()` returns `false` on every tick during `PLAYING`, sending zero updates after `beginFlight()` (`current_altitude_basis=100`).
   - `GrandPresentationAdapter.buildTiles()` & `buildMeter()` display only static `current_altitude_basis` (frozen at `x1.00`) and a single 1-sample normalized value.
   - `GrandTableScreen.drawMeter()` only renders a single 1px vertical white line — no ascending telemetry curve, scale axis, history trail, elapsed flight time, or rider eject marker.
   - `GrandClientBridge.onClientTick()` performs no smooth sub-checkpoint visual interpolation between confirmed server updates.
2. **[CRITICAL] Crash 3D rocket frozen / broken for multiplayer**:
   - `GrandAssemblyRenderer.applyMotion()` (`Mode.ROCKET`) checks `(aux == 0 || aux == 1)`, which fails whenever 2–6 riders board (`aux = active_riders`).
   - `result` remains `100` throughout active flight so `altitudeTravel(100, 6100) == 0`.
   - `GrandVisualPose.altitudeTravel()` uses a linear curve over `[100..6100]`, making typical flights (`1.00x–5.00x`) move < 1.7 voxels.
   - `MinigameBlockEntity.updateVisual(GrandVisualState)` overwrites `visualTicks` to `0`, discarding `state.visualTicks()`.
3. **[CRITICAL] Baseline GameTest failure**:
   - `CasinoBlockEntity.loadAdditional()` delegates to `GrandVisualState.readFromTag()`, clamping `VisualPhase` to `[0..3]` instead of classic `[0..2]`.
4. **[HIGH] World renderer (`GrandAssemblyRenderer`) ignores `GrandVisualState` v2 across 9 of 17 games**:
   - Mines `lid_1..lid_25` are static (`Mode.COVERED`) and `revealed_gem` returns `null` despite privacy-safe `revealed_safe_mask`/`revealed_hazard_mask` in `GrandVisualState`.
   - Fan-Tan `counter_group_1..4` return `null` (bowl visually empty on reveal).
   - Card games (`deal_card`, `community_deal`, `center_card`, `range_card_1..3`, `andar_deal`, `bahar_deal`, `dealer_reveal`) are static `Mode.COVERED`.
   - Limbo `pointer` snaps instantly without smooth dial sweep or `VisualSequence` repeat-round re-triggering.
   - `CasinoRenderers` only registers `RenderType.cutout()` for furniture, not cutout game blocks.
5. **[HIGH] CobbleDollars audit & currency UX**:
   - Confirmed intentional V3.1 architecture: 5 classic games (both compact and Grand V3 `*_grand` blocks) use CobbleDollars via `CasinoBlockEntity` -> `TableSession` -> `CasinoEconomy`; 12 V3 minigames use isolated free session points (`MinigameBlockEntity` -> `MinigameSession`, non-purchasable, non-transferable, non-redeemable).
   - Identified real UX/sync defects:
     - `GrandTableScreen` lacks an explicit header mode badge/tooltip clarifying free session points (no CobbleDollars wagered).
     - `CasinoTableScreen` currency meters omit an explicit CobbleDollars currency label/unit indicator and `TableSession` does not refresh external balance updates while idle in `LOBBY` or immediately after `commitResult` payout writes.
6. **[HIGH] 3D Modeling, Material & UI Visual Quality Audit (from direct inspection of V3.1 plates)**:
   - Flat slabs on Crash tower cap / Limbo top beam / Coin Flip crown / Vitrine roof; plain boxy sides on Slots; blocky proportions on Royale Doorman; missing padded leather rim on Hold'em & weak silhouette differentiation between Hold'em vs Omaha and Continental vs Liberty Wheel; floating white underside chunks on Blackjack & Liberty Wheel pedestals; noisy/repetitive 16×16 tiling on walnut & marble; UI layout issues (Omaha truncated `"Cartas comu..."`, narrow Andar Bahar cards, sparse Limbo boxes, bare Crash meter).

---

## Pending Phases
- **Phase B**: Fix Crash server/client/3D sync & telemetry curve, fix `GrandAssemblyRenderer` for all 17 games using `GrandVisualState` v2, fix `CasinoBlockEntity` NBT clamp, fix CobbleDollars balance refresh & currency UX clarity, add JUnit + GameTest regressions.
- **Phase C**: Formalize V3.2 Art Direction, Asset Briefs, and Reference Boards.
- **Phase D**: Upgrade Hero Assets (`crash`, `slots`, `blackjack`, `poker`, `omaha`, `european_roulette`, `american_roulette`, `mines`, `limbo`, `chuck_a_luck`, `coin_flip`, `royale_automaton_grand`, `royale_vitrine`, `royale_reception`, `royale_chandelier`) + textures.
- **Phase E**: Full 31-asset collection pass, Blender studio review loop, independent Art Critic scoring matrix, recipes for Grand V3 decorative furniture.
- **Phase F**: UI/UX refinements across all 12 Grand V3 screens + 5 classic screens & multi-resolution layout verification.
- **Phase G**: Real live Minecraft `runClient` / `runServer` / `runGameTest` showcase world (31 assemblies, day/night, 4 facings, buildings, multiplayer & Crash flight capture).
- **Phase H**: Controlled Performance Benchmarks & Sodium/Iris compatibility check.
- **Phase I**: Final release packaging to `~/Descargas/Cobble-Royale-Grand-V3.2/`, SHA-256, galleries, QA reports, git push.
