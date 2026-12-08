# Cobble Royale V4.3 — Phase 7 Animation & Elemental VFX Report (7I & 7J)

## 1. Animation Engineering Principles

Every 3D motion group (`GrandAssemblyRenderer.java`, 58 groups across 17 Grand games) and 2D UI reel/card animation (`ReelAnimation.java`, `CardRenderer.java`, `UiMotion.java`) obeys strict multiplayer and fairness invariants:

1. **Authoritative Server State Only:** No animation invents future outcomes or fake near-misses. Crash altitude remains strictly bounded inside `[prevConfirmed, confirmed]`; Mines hazards remain closed unless `state.isShowing()`; Slots reels land on exact server-packed symbols (`offset == 0.0F`).
2. **Non-Restart Invariance:** `MotionTracker.observe(state, nowNanos)` tracks authoritative `visualSequence`, preventing animations from restarting on repeated snapshots.
3. **Zero Per-Frame Heap Allocation:** Reuses static render-thread `Quaternionf` / `Vector3f` scratch fields introduced in Phase 5, preserving low GC pressure.

---

## 2. Phase 7 Motion Upgrades (`GrandAssemblyRenderer.java`)

| Game / Mechanism | Phase 7 Upgrade | Mathematical Curve |
|---|---|---|
| **Coin Flip (`COIN`)** | Vertical launch hop (`+0.24` blocks peak) + 3-turn spin with damped landing settle onto exact `side_code` | `anticipationArc(settle)` + `easeOutBackDamped(settle)` |
| **Chuck-a-Luck (`DIE`)** | Independent staggered landing per die (`0.00 / 0.09 / 0.18` phase offsets) + subtle vertical bounce settle | `anticipationArc(stagger)` + `easeOutBackDamped(stagger)` |
| **Slots (`REEL`, `LEVER`)** | Staggered 3-reel deceleration (`0.76 + reel * 0.12`) + damped lever pull settle | `easeOutCubic` + `easeOutBackDamped` |
| **Roulette & Boule (`ROULETTE_BALL`, `BOULE_BALL`, `ROTOR`)** | Smooth rotor deceleration + damped vertical micro-bounce settle into exact authoritative pocket | `easeOutCubic` + `sin(eased * PI) * (1 - eased) * 0.42 / 16` |
| **Limbo (`POINTER`)** | Crisp damped magnetic needle sweep onto authoritative `result_basis` | `easeOutBackDamped(settle)` |
| **Crash (`ROCKET`)** | Smooth aerodynamic banking micro-sway strictly during `STATE_PLAYING`, locking cleanly in `STATE_SHOWING` | `sin(t * 6.5) * 2.2°` (zero altitude extrapolation) |

---

## 3. Bounded Elemental Pokémon VFX (`CasinoEffects.java` & `MinigameBlockEntity.java`)

All world particles fire strictly on server-side authoritative state transitions (`CasinoEffects.play` and `CasinoEffects.playGrandTransition`), guaranteeing **zero idle particle spam** across all 28 Palace tables and 15 Salon tables:

| Games | Active / Reveal Particle Motif | Max Burst | Idle Cost |
|---|---|---|---|
| **Slots, Chuck-a-Luck** | `ELECTRIC_SPARK` (launch/spin), `WAX_ON` (win/settle) | 5–6 particles | 0 |
| **Red Dog, Fan-Tan, Crash** | `FLAME` (launch/deal), `FIREWORK` (cashout), `SMOKE` (bust) | 6 particles | 0 |
| **Limbo, Omaha, Andar Bahar** | `WITCH` / `ENCHANT` (psychic glow pulse) | 6 particles | 0 |
| **Mines** | `GLOW` (safe crystal gem revealed), `SMOKE` (hazard) | 6–7 particles | 0 |
| **Roulette (EU/US), Boule** | `GLOW` (spin), `END_ROD` (pocket land) | 5–6 particles | 0 |
| **Blackjack, Poker, Stud, Hi-Lo, Coin Flip** | `WAX_ON` / `ENCHANT` (deal & reveal glint) | 5–6 particles | 0 |

---

## 4. Verification

- `ArtOverhaulPhase7Test.animationCurvesAreDeterministicBoundedAndExactAtEndpoints()` — PASS.
- `ArtOverhaulPhase7Test.reelAnimationLandsExactlyOnAuthoritativeSymbolsWithoutDrift()` — PASS.
- `ReelAnimationTest` & `GrandVisual*Test` — PASS.
