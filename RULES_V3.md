# RULES_V3.md — Cobble Royale Grand V3 Design Decisions & Test Matrix

Los importes financiados vigentes y las fórmulas de las 17 mesas están en la [auditoría de dificultad y economía](docs/ECONOMY_DIFFICULTY.md).

> Estas reglas describen las rondas de práctica. Las reglas de financiación y los retornos brutos V4.1 se documentan por separado. [Contrato económico V4.1](ECONOMY_V41_REPORT.md).

These 12 minigames are **entertainment rule variants** designed for Minecraft with **free, bounded, non-transferable, non-redeemable session points**. They are NOT real-money casino rule certifications and do NOT connect to CobbleDollars or `CasinoEconomy`.

References consulted for traditional rule structures (without copying commercial paytables or trademarks):
- Red Dog (banking card game): https://www.pagat.com/banking/reddog.html
- Andar Bahar (classic two-wing matching game): https://wizardofodds.com/games/andar-bahar/
- Traditional card/table catalog: https://www.pagat.com/alpha/

---

## Universal Invariants
1. **Free points only:** `sessionPoints ∈ [0, 10_000]`, reset on seat leave, disconnect, or server restart. Zero `CasinoEconomy` / `CasinoJournal` calls.
2. **Authoritative server:** RNG (`RngService`, injectable), clock (`LongSupplier`, injectable), validation, turn order, and privacy enforced strictly server-side.
3. **No secrets leaked:** Hidden deck cards, unrevealed mines, dealer hole cards, opponents' Omaha cards, Fan-Tan raw bead count, and Crash future crash tick are NEVER serialized to clients before authorized reveal.
4. **No double results:** Terminal rounds reject further gameplay mutations idempotently.

---

## Phase A

### 1. Coin Flip (`coin_flip`)
- **Variant:** Single-toss two-sided mint (`crown` / `crest`), uniform 50/50 via `rng.nextInt(2)`.
- **Rules:** One explicit `flip` action resolves one round. No auto-chaining.
- **Points:** Match `+10`, miss `0`.
- **Tests:** Both sides win/loss, invalid side rejection, duplicate/post-finish idempotency, cancellation.

### 2. Hi-Lo (`hilo`)
- **Variant:** Single 52-card server deck, **Ace-High** (`2 < 3 < ... < K < A`, values `2..14`).
- **Rules:** `start_round` reveals 1 `currentCard`. Each step requires explicit `guess(higher|lower)` or `finish_round`.
  - Strict higher/lower wins `+10` flat round points (capped at `200`, no exponential multipliers).
  - **Tie (equal rank):** Neutral push (`0` delta), round continues with `currentCard = nextCard`.
  - Wrong guess: Round ends (`miss`), awards `0` additional points (prior secured step points are forfeited on bust, or player can stop early via `finish_round` to lock them in — specifically: `finish_round` locks accumulated safe steps; `miss` ends with `0` round points; `deck_exhausted` locks accumulated safe steps).
- **Tests:** Ace-high comparisons (`K < A`, `2 < A`), tie push continuation, deck exhaustion at 0 remaining, voluntary finish, miss reset, privacy (next card never in snapshot).

### 3. Chuck-a-Luck (`chuck_a_luck`)
- **Variant:** Three independent fair d6 (`rng.nextInt(6) + 1`), target number `1..6`, 1–4 seats.
- **Points:** `0` matches → `0`, `1` match → `+10`, `2` matches → `+25`, `3` matches → `+50`.
- **Tests:** 0/1/2/3 match counts, invalid numbers (`0`, `7`, `-1`, `"abc"`), deterministic RNG reproducibility, multi-seat resolution, cancellation.

### 4. Red Dog (`red_dog`)
- **Variant:** Banking Red Dog (Pagat), single 52-card deck, **Ace-High** (`2..14`).
- **Rules:** Deal 2 boundary cards (`low <= high`):
  - **Equal ranks (pair):** Explicit `draw_third`; 3rd card matching rank scores `+50` (`pair_triple`), otherwise push `0` (`pair_push`).
  - **Consecutive ranks (`high - low == 1`):** Immediate push `0` (`consecutive_push`).
  - **Spread (`high - low - 1 ∈ [1, 11]`):** Player chooses `draw_third` or `pass` (`0`). Strictly between (`low < third < high`) wins: spread 1 → `+40`, spread 2 → `+30`, spread 3 → `+20`, spread ≥ 4 → `+10`. Outside or equal to boundary → `0`.
- **Tests:** Pair triple win, pair push, consecutive push (including `K-A`), boundary equality miss, strictly-between wins for every spread tier, Ace-high handling, `pass`/cancel, privacy (3rd card hidden before decision).

---

## Phase B

### 5. Fan-Tan (`fan_tan`)
- **Variant:** Bead grouping by 4s with strict uniform result in `{1, 2, 3, 4}` (remainder `0` represented as `4`).
- **Rules:** Server draws hidden bead count uniformly from `[20, 47]` (28 values = 7×4, exact 25% per sector). Players pick sector `1..4`. Raw bead count is NEVER sent to clients; only authorized `winningSector ∈ {1..4}` is revealed at settlement.
- **Points:** Exact match `+25`, miss `0`.
- **Tests:** All 4 remainders (`0 -> 4`, `1`, `2`, `3`), uniform distribution sanity check, invalid sectors (`0`, `5`), raw count absence in snapshots, cancellation.

### 6. Andar Bahar (`andar_bahar`)
- **Variant:** Single 52-card deck with reference `jokerCard`.
- **Starting side rule:** Black suit (`CLUBS`, `SPADES`) starts on `andar`; red suit (`HEARTS`, `DIAMONDS`) starts on `bahar`; strictly alternates thereafter until a card matches `jokerCard.rank()`.
- **Stepped reveal privacy:** Server reveals dealt cards progressively (`revealNext()`); snapshots ONLY contain cards already revealed (`0..revealedCount`), never future cards.
- **Deck exhaustion:** If a custom/short deck empties without a rank match, ends cleanly as `deck_exhausted` (`0` points).
- **Points:** Correct side `+15`, miss `0`.
- **Tests:** Immediate match on card 1 (both black→andar and red→bahar), late match, stepped privacy invariant, deck exhaustion, cancellation.

### 7. Boule (`boule`)
- **Variant:** Classic French Boule 9-sector wheel (`1..9`) — dedicated `BouleSector` type (NOT Roulette `Pocket`).
- **Sector map:**
  - Wheel order (`sectorIndex 0..8`): `[1, 4, 7, 2, 5, 8, 3, 6, 9]`
  - Red: `1, 3, 6, 8` | Black: `2, 4, 7, 9` | Gold (neutral): `5`
  - Odd (`impair`): `1, 3, 7, 9` | Even (`pair`): `2, 4, 6, 8`
  - Low (`manque`): `1, 2, 3, 4` | High (`passe`): `6, 7, 8, 9`
  - Sector `5` loses all outside selections (`red`, `black`, `odd`, `even`, `low`, `high`) and wins only `number:5`.
- **Points:** Straight `number:1..9` → `+40`; outside zone → `+15`.
- **Tests:** Every sector `1..9`, sector `5` neutralizing all outside zones, wheel-index ↔ sector correspondence, rejection of `0`, `10`, `37`, invalid zone strings.

### 8. Sovereign Court · Five-Card Stud (`stud`)
- **Variant:** Original 5-card vs Court/Dealer stud game (no commercial trademark). Reuses `PokerHandRank.bestScoreOf`.
- **Rules:** Each seated player gets 5 private cards; dealer gets 5 cards with 1 face-up (`dealerUpcard`). Player chooses `play` or `fold`.
  - **Dealer qualification:** Ace-King high or better (`HIGH_CARD` with top two ranks `>= [14, 13]`, or any `PAIR`+).
  - Fold → `0` pts.
  - Dealer fails to qualify → `+15` pts (`dealer_no_qualify`).
  - Dealer qualifies: Player > Dealer → `+25` base (`+40` Flush/FullHouse/Quads, `+50` Straight Flush); Tie → `0` (`push`); Loss → `0`.
- **Tests:** Qualification boundary (A-K-4-3-2 qualifies, A-Q-J-10-9 does not), all hand comparisons, ties, fold, multi-seat privacy (no opponent hands or hidden dealer cards leaked before showdown).

---

## Phase C

### 9. Mines (`mines`)
- **Variant:** `5×5` vault grid (indices `0..24`), configurable hazard count `1..10` (default `5`), solo play.
- **Rules:** Server places hidden hazards via Fisher-Yates. Player reveals single cells (`reveal` `0..24`) or stops voluntarily (`finish_round`, requires `>= 1` safe reveal).
  - Safe cell: `+10` flat points per cell (capped at `250`, no payout multipliers).
  - Last safe cell cleared (`25 - hazards`): automatic `vault_cleared` with `+50` clearance bonus (capped at `250`).
  - Hazard hit: immediate `hazard` end, `0` round points, full board revealed.
- **Tests:** Out-of-range indices (`-1`, `25`), double reveal rejection, last-safe-cell auto-clear, voluntary finish, hazard loss, strict privacy (zero hazard positions in `playing` snapshots), cancellation.

### 10. Limbo (`limbo`)
- **Variant:** Fixed-point integer hundredths (`basis`, scale `100`): target `∈ [105, 10000]` (`1.05`–`100.00`).
- **Server roll:** Uniform `u ∈ [1, 10000]`; `resultBasis = (int) Math.min(10_000L, 1_000_000L / u)`. Pure integer arithmetic (no floating-point precision drift, NaN, or Infinity).
- **Rules:** Win iff `resultBasis >= targetBasis` (exact equality wins).
- **Points:** Win → `clamp(targetBasis / 20, 5, 100)` symbolic points; miss → `0`.
- **Tests:** Exact bounds (`105`, `10000`), exact equality (`result == target`), rejection of `<105`, `>10000`, `NaN`, `Infinity`, overflow strings (`"999999999999999999999"`), non-numeric strings.

### 11. Crash (`crash`)
- **Variant:** Server-tick rocket flight (`LongSupplier` injectable clock), 1–6 riders, manual `stop` only (NO auto-cashout, NO wagers, NO client clock/FPS trust).
- **Altitude curve:** Deterministic integer hundredths from elapsed server ticks `t = nowTick - startTick`:
  `altitudeBasis(t) = min(10_000, 100 + t * 5 + (t * t) / 40)`.
- **Crash point:** Server draws hidden `crashTick ∈ [10, 400]` on launch using fair bounded RNG; never sent before crash/all-ejected.
- **Same-tick ordering:** `tick(nowTick)` crashes at `nowTick >= startTick + crashTick`. A `stop` at `nowTick >= startTick + crashTick` is rejected as crashed (`same-tick crash takes precedence`).
- **Disconnect:** Disconnected riders remain un-stopped and score `0` on crash (no auto-cashout).
- **Points:** Valid manual stop at `altBasis` → `clamp((altBasis - 100) / 10 + 5, 5, 150)`; un-stopped → `0`.
- **Tests:** Injectable clock progression, valid early stop, exact same-tick crash vs stop rejection, post-crash stop rejection, disconnect mid-flight, all-riders-ejected early reveal, privacy (no future `crashTick` in `playing` snapshot).

### 12. Omaha (`omaha`)
- **Variant:** Free-session-token Omaha (4 private hole cards + 5 community cards, **strict 2 hole + 3 board** evaluation).
- **Evaluator (`OmahaHandEvaluator`):** Evaluates all $\binom{4}{2} \times \binom{5}{3} = 60$ legal 5-card combinations via `PokerHandRank.bestScoreOf`. Explicitly rejects 1+4 or 0+5 Hold'em combinations!
- **Round structure:** Free round stack `1000` tokens per seat (non-purchasable, non-transferable, reset each round), blinds `10/20`, 4 streets (`PREFLOP`, `FLOP`, `TURN`, `RIVER`, `SHOWDOWN`), pot-limit raise cap (`pot + toCall`), side pots, split pots, `vs_ai` and `open_table` modes.
- **Points:** Net round-token profit converted to bounded session points (`clamp(netGain / 10, 0, 200)`).
- **Omaha AI (`BoundedOmahaAgent`):** Uses ONLY legal public context + own 4 hole cards; strict fixed rollout budget (`<= 48` deterministic samples), zero opponent-card peeking, zero player-exploitation profiling.
- **Tests:** Classic Omaha traps (4-flush on board + 1 suited hole card is NOT a flush; 4-straight on board + 1 hole card is NOT a straight; 3-of-a-kind in hole cannot make quads with 1 board card), ties/split pots, side pots, strict 4-card privacy, folded-hand privacy, disconnect/timeout auto-check-or-fold, bounded Omaha AI legality & determinism.
