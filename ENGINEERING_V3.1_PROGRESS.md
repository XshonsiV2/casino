# ENGINEERING V3.1 PROGRESS — Cobble Royale Grand V3.1 Hardening

**Branch:** `engineering/grand-v3.1-hardening`  
**Base:** `origin/integration/grand-v3` (`febd359519c1925b2ebb500e4abaa5443749aae0`)  
**Execution Policy:** Zero Minecraft runtime execution (`runClient`, `runServer`, `runGameTest` strictly NOT RUN). All verification via standalone JUnit, compilation, `verifyReleaseJar`, and static Python/Java auditors. All commits tagged `[skip ci]`.

---

## Phase Checklist

| Phase | Scope | Status | Notes |
|---|---|---|---|
| **A. Contracts & Security** | `V3.1_VISUAL_CONTRACT.md`, `GrandVisualState`, Mines privacy, V3.1 session-bound networking (`sessionId`, rate limits, dimension checks), `GrandClientBridge` sync, 17-game visual projection audit | **IN PROGRESS** | Publishing visual contract & DTO early for Codex |
| **B. Multiblock Integrity** | `AbstractGrandMultiblock`, `GrandMultiblockCleanupLedger` (chunk-load orphan reconciliation, zero tick scans, no-delete-new-assembly guard), survival rollback refund, seat deduplication, self-healing orphan clicks | **PENDING** | |
| **C. Atomic Structure Placement & Worldgen** | `GrandStructurePlacer` 5-phase pipeline (Preflight / Inspect / Preparation / Execution checking `placeInWorld()` / Verification / Rollback), destructive confirmation & existing-build protection, full 13-NBT audit test, `v3NaturalGenerationEnabled` honest worldgen architecture (disabled by default) | **PENDING** | |
| **D. Persistence, Economy & Optimization** | CobbleDollars isolation & Grand Classic parity audit, `CasinoJournal` safe compaction design/implementation, admin command permission & audit hardening, idle-session & collection optimization | **PENDING** | |
| **E. Test Suite** | Expand JUnit suite (233 baseline + comprehensive V3.1 hardening, privacy, rollback, chunk cleanup, stale-session, NBT, visual contract fixture tests) | **PENDING** | |
| **F. Documentation** | Update `README.md`, `CHANGELOG.md`, `docs/release/MODRINTH.md`, `docs/release/CURSEFORGE.md`, config/commands/contracts docs | **PENDING** | |
| **G. Handoff & Delivery** | Write `ENGINEERING_V3.1_HANDOFF.md`, run `--dry-run` + `test compileGametestJava verifyReleaseJar -x runGameTest`, push `engineering/grand-v3.1-hardening` with `[skip ci]` | **PENDING** | |
