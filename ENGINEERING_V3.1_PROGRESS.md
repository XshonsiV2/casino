# ENGINEERING V3.1 PROGRESS — Cobble Royale Grand V3.1 Hardening

**Branch:** `engineering/grand-v3.1-hardening`  
**Base:** `origin/integration/grand-v3` (`febd359519c1925b2ebb500e4abaa5443749aae0`)  
**Execution Policy:** Zero Minecraft runtime execution (`runClient`, `runServer`, `runGameTest` strictly NOT RUN). All verification via standalone JUnit, compilation, `verifyReleaseJar`, and static Python/Java auditors. All commits tagged `[skip ci]`.

---

## Phase Checklist

| Phase | Scope | Status | Evidence |
|---|---|---|---|
| **A. Contracts & Security** | `V3.1_VISUAL_CONTRACT.md`, `GrandVisualState` v2, Mines 5-boundary privacy, V3.1 `sessionId`-bound networking (`PROTOCOL_VERSION_V3 = 4`), global rate limiter, `GrandClientBridge` lock, all 17 games visual sync | **DONE** | Commits `5295ef9`, `d3da567`; published early for Codex |
| **B. Multiblock Integrity** | `GrandMultiblockCleanupLedger` (`SavedData`, `CHUNK_LOAD` only, bounded 4096, replacement-safe), survival rollback refund, `onRemove` state-overwrite cleanup, orphan self-healing, seat deduplication | **DONE** | Commit `afdbc9e` |
| **C. Atomic Structure Placement & Worldgen** | 5-phase recoverable `GrandStructurePlacer` (Preflight / Snapshot / checked `placeInWorld()` / 249-anchor Verify / full NBT Rollback), `/casino admin structure inspect\|place\|confirm`, configurable admin OP levels, `GrandWorldgenPlanner` (disabled by default) | **DONE** | Commit `4ed935a` |
| **D. Persistence, Economy & Optimization** | Crash-safe atomic `CasinoJournal.compactIfSafe()` + `/casino admin compact`, interrupted `.compact.tmp` recovery, zero-allocation `MinigameSession` hot paths, strict V3 CobbleDollars isolation audit | **DONE** | Commit `7ba7ad2` |
| **E. Test Suite** | 4 new V3.1 JUnit suites (`GrandVisualContractAndPrivacyTest`, `GrandMultiblockCleanupLedgerTest`, `GrandStructurePlacerAndWorldgenTest`, `CasinoJournalCompactionAndEconomyHardeningTest`) | **DONE** | **42 suites, 253 tests, 0 failures, 0 errors** |
| **F. Documentation** | Updated `README.md`, `CHANGELOG.md`, `docs/release/MODRINTH.md`, `docs/release/CURSEFORGE.md`, `ENGINEERING_V3.1_HANDOFF.md` | **DONE** | Honest validation separation (`PASS` vs `NOT RUN`) |
| **G. Handoff & Delivery** | Final commit + push `engineering/grand-v3.1-hardening` (`[skip ci]`), verified JAR & SHA-256, zero prohibited CI runs | **DONE** | Ready for Codex integration in `integration/grand-v3.1` |
