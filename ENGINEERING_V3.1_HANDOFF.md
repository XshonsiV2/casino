# ENGINEERING V3.1 HANDOFF — Cobble Royale Grand V3.1 Hardening

**Engineering Owner:** Antigravity  
**Engineering Branch:** `engineering/grand-v3.1-hardening`  
**Base Branch & Commit:** `origin/integration/grand-v3` (`febd359519c1925b2ebb500e4abaa5443749aae0`)  
**Art/UI Counterpart Branch:** `design/grand-v3.1-perfection` (Codex)  
**Mod Version:** `0.1.0-alpha` (unchanged)  
**Main Branch:** Untouched  

---

## 1. Audit Findings Resolved (P0 & P1)

| Priority | Audit Finding | Root Cause Confirmed | Fix Implemented & Verified |
|---|---|---|---|
| **P0** | `GrandStructurePlacer` ignored `StructureTemplate.placeInWorld()` boolean return | Confirmed at line 67 of original `GrandStructurePlacer.java` | Rewritten into 5-phase recoverable pipeline checking every `placeInWorld()` return and exception (`GrandStructurePlacerAndWorldgenTest`) |
| **P0** | Building placement lacked demonstrated rollback | Confirmed: zero pre-mutation snapshot or restoration existed | Phase B captures full `BlockSnapshot` (BlockState + BlockEntity NBT); Phase E restores in reverse order with `UPDATE_SUPPRESS_DROPS` on segment `false`, exception, or Phase D anchor verification failure |
| **P0** | Generic visual fields insufficient to represent exact authorized outcomes across 17 games | Confirmed: Mines had no 25-lid bitmask; Andar Bahar lacked dealt-wing indicator; repeat outcomes dropped by equality guard | Published versioned `V3.1_VISUAL_CONTRACT.md` (`GrandVisualState` v2) with monotonic `VisualSequence` and typed per-game fields across all 17 games + shared fixtures |
| **P1** | `AbstractGrandMultiblock.clearAssembly` skipped unloaded chunks leaving orphans | Confirmed at line 225 (`if (!level.isLoaded(target)) continue;`) | Implemented persistent `SavedData`-backed `GrandMultiblockCleanupLedger` (bounded 4096 entries/dimension), reconciled strictly on `ServerChunkEvents.CHUNK_LOAD` (zero tick scan, zero forced chunk loads, protects new assemblies) |
| **P1** | `v3NaturalGenerationEnabled` lacked complete worldgen implementation | Confirmed: boolean existed with zero generator implementation | Kept disabled by default (`false`); built honest deterministic `GrandWorldgenPlanner` offline and classified live 1.21.1 chunk generation as **NOT RUN / pending in-game validation** |
| **P1** | README and public descriptions outdated | Confirmed: README/Modrinth/CurseForge described only 5 games | Updated `README.md`, `CHANGELOG.md`, `docs/release/MODRINTH.md`, and `docs/release/CURSEFORGE.md` accurately without attributing V2 benchmarks or unvalidated V3.1 shader claims |
| **P1** | Pre-integration test evidence insufficient to certify integrated commit | Confirmed | Expanded JUnit suite from 233 to **253 tests** (42 suites, 0 failures) covering all V3.1 hardening, privacy, rollback, NBT, chunk cleanup, compaction, and contract fixtures |

---

## 2. Protocol & Visual Contract Changes (For Codex Coordination)

- **Shared Visual Contract:** [`V3.1_VISUAL_CONTRACT.md`](V3.1_VISUAL_CONTRACT.md) (`GrandVisualState.CONTRACT_VERSION = 2`, published early on commit `5295ef9`).
- **Shared Fixtures:**
  - [`docs/v3.1/fixtures/visual_states.json`](docs/v3.1/fixtures/visual_states.json) — all 17 games' `GrandVisualState` snapshots (`slots`, `european_roulette`, `american_roulette` `0` vs `00`, `blackjack`, `poker`, `coin_flip`, `hilo`, `chuck_a_luck`, `red_dog`, `fan_tan`, `andar_bahar`, `boule`, `stud`, `mines`, `limbo`, `crash`, `omaha`).
  - [`docs/v3.1/fixtures/session_lifecycle.json`](docs/v3.1/fixtures/session_lifecycle.json) — initial lobby, pending action lock, Mines active participant vs spectator, Limbo confirmed result, cancelled Mines zero-leak, disconnect/reconnect stale-session rejection, Omaha/Stud privacy separation.
- **V3.1 Wire Protocol (`PROTOCOL_VERSION_V3 = 4`):**
  - `MinigameActionPayload`: added `String sessionId` right after `BlockPos pos`. Server rejects any action (including `close`) whose `sessionId` does not match the active `MinigameSession`.
  - `MinigameNoticePayload`: added `String sessionId` right after `BlockPos pos`.
  - `MinigameSnapshotPayload`: wire layout unchanged within `PROTOCOL_VERSION_V3 = 4`.
  - **Legacy Protocol v2 (`PROTOCOL_VERSION = 2`):** 100% unchanged.
- **Mines Five-Boundary Privacy:**
  - World `GrandVisualState`: `revealed_safe_mask` (25-bit, bit `i` → `lid_{i+1}`) while playing; `revealed_hazard_mask = 0` and `triggered_hazard_index = -1` strictly enforced outside `showing`. Cancel/leave resets to `cancelled` with zero hazard leaks.
  - Snapshot channel: active participant receives `privateFields.own_active = "true"` and `own_last_revealed`; spectators receive `own_active = "false"`, zero private fields, zero controls, and `board_mask` containing only `.` and `S` while playing.
- **Client Integration Files Touched (Strictly Minimal Coordinated Adaptations):**
  - `src/client/java/com/xshonsi/cobbleroyale/client/screen/grand/GrandClientBridge.java`: updated to pass `sessionId`, filter notices by `sessionId`, and enforce single in-flight `pendingRevision` submission lock.
  - `src/client/java/com/xshonsi/cobbleroyale/client/screen/grand/GrandPresentationAdapter.java`: reads `first_visible_side` for Andar Bahar truncated history tails (>23 dealt cards).
  - `src/client/java/com/xshonsi/cobbleroyale/client/render/CasinoTableRenderer.java`: `shouldRenderOffScreen` now returns `true` for `isGrandClassicV3()` as well as legacy `isGrand()`.
  - **Zero models, textures, blockstates, `GrandTableScreen`, `GrandLayout`, or `GrandAssemblyRenderer` visuals redesigned.** Codex is free to upgrade `GrandAssemblyRenderer` on `design/grand-v3.1-perfection` to read `entity.visualState()` for exact per-bone animation using `V3.1_VISUAL_CONTRACT.md`.

---

## 3. Registries, Collisions, Multiblocks & Structures

- **Registry Catalog:** Unchanged (all 31 Grand V3 assemblies + 5 compact classic blocks + 2 legacy `5×2` grand roulette blocks + 6 Art Deco decor blocks preserved with zero duplicate IDs).
- **Collisions & Orientations:** All 31 manifests verified bijective across all 4 horizontal orientations (`GrandMultiblockCleanupLedgerTest`). Zero collision shapes altered.
- **Multiblock Hardening:**
  - `GrandMultiblockCleanupLedger` (`SavedData`, max 4096 entries/dim, `ServerChunkEvents.CHUNK_LOAD` only) reconciles unloaded parts for both `AbstractGrandMultiblock` and `GrandRouletteBlock`, cancelling stale cleanups on new placement and checking intact roots before deletion.
  - Survival item refund in `AbstractGrandMultiblock.setPlacedBy` if secondary part placement fails and rolls back.
  - Cleanup triggered on in-place `facing`/`part` overwrites in `onRemove`.
  - Orphan self-healing on secondary-part interaction (`cleanupIfOrphanedRoot`).
  - Duplicate `CasinoSeat` entity prevention in `MinigameBlockEntity`, `CasinoBlockEntity`, and `GrandFurnitureBlock`.
- **13 NBT Structures (Section 13 Audit):**
  - **All 13 templates untouched** and independently verified via JUnit (`GrandStructurePlacerAndWorldgenTest`): DataVersion `3955`, exact SHA-256 checksums, zero segment overlaps, zero duplicate block positions, `0` entities, `180 + 69 = 249` Grand multiblock roots with `0` missing parts and `0` orphans.
- **Administrative Structure Commands & Permissions (`CasinoConfig`):**
  - `adminPermissionLevel` (default `2`, range `2..4`), `structureAdminPermissionLevel` (default `3`, range `2..4`), `maxStructurePlacementVolume` (default `300_000`, range `10_000..1_000_000`).
  - `/casino admin structure list | inspect | place | confirm <token>`
  - `/casino admin compact` (atomic `CasinoJournal.compactIfSafe()`, refuses if any open round or pending operation exists).

---

## 4. Verification Matrix (PASS / FAIL / NOT RUN)

| Check | Status | Evidence |
|---|---|---|
| Gradle task graph inspection (`--dry-run`) | **PASS** | Confirmed `test compileGametestJava verifyReleaseJar -x runGameTest` excludes `runClient`, `runServer`, `runGameTest` |
| `compileJava`, `compileClientJava`, `compileTestJava`, `compileGametestJava` | **PASS** | 0 compilation errors across all 4 source sets (JDK 21 Temurin) |
| Standalone JUnit suite (`./gradlew test -x runGameTest`) | **PASS** | **42 suites, 253 tests, 0 failures, 0 errors, 0 skipped** (up from 233 baseline) |
| Static art & Grand V3 verifiers (`verify_casino_art.py`, `verify_grand_v3.py`) | **PASS** | 33 legacy models, 172 blockstates; Grand V3: 17 games, 14 furnishings, 797 static parts, 58 motion groups, 13 NBT templates (60,514 blocks, DV 3955) |
| Distributable JAR verification (`remapJar` + `verifyReleaseJar`) | **PASS** | `cobble-royale-casino-0.1.0-alpha.jar` (`SHA-256: 3a359fd01ed18099381ce396dd3bcd8cae45ed9a48a1ee9fc95a918113e5349c`) |
| `runClient` / `runServer` / `runGameTest` (Beta-5.1 & Beta-6.1) | **NOT RUN** | Strictly prohibited per execution policy; reserved for owner validation |
| In-game V3.1 performance benchmarks | **NOT RUN** | Strictly prohibited per execution policy; V2 numbers are NOT attributed to V3.1 |
| Live V3.1 Sodium / Iris / shader rendering QA | **NOT RUN** | Reserved for owner validation after final Codex art integration |
| Live Minecraft 1.21.1 natural chunk worldgen | **NOT RUN** | `v3NaturalGenerationEnabled = false` by default; `GrandWorldgenPlanner` tested offline only |

---

## 5. Pending Work & Next Steps

1. Wait for Codex to publish `design/grand-v3.1-perfection` and `ART_V3.1_HANDOFF.md` (upgrading `GrandAssemblyRenderer` / UI polish to consume `GrandVisualState` v2 from `V3.1_VISUAL_CONTRACT.md`).
2. Create `integration/grand-v3.1`, merge both branches resolving any conflicts manually (never overwriting art or engineering files wholesale), re-verify static + JUnit + `verifyReleaseJar`, and deliver the final integrated JAR + SHA-256 for owner validation inside Minecraft.
