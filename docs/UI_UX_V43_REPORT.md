# Cobble Royale V4.3 — Phase 7 UI/UX Overhaul Report (7D & 7N)

## 1. Visual Audit Findings (BEFORE State)

Inspection of all 17 live RTX 5060 BEFORE UI screenshots (`docs/evidence/v43-phase7/before/ui_*.png`) identified concrete UX and visual defects:

1. **Duplicate Primary Action Button:** `CasinoTableScreen` rendered `"Take a seat"` simultaneously in both the top header bar and the bottom/side action strip on Slots, Blackjack, and Texas Hold'em.
2. **Muted Slate-Teal Chrome:** `RoyalePalette` defined `ANTIQUE_GOLD` as desaturated teal (`0xFF799DA4`) and `CHARCOAL` as cold slate (`0xFF253846`), stripping luxury contrast across every screen.
3. **Low-Contrast Specialty Screens:** Limbo rendered a muddy brown Target box (`0xFF624724`) with small label text; Crash lacked celestial identity; Mines tiles used flat gray padlocks on slate.
4. **Legacy Titles & Atlases:** All 12 Grand tables used legacy "Liga workshop" titles (e.g., `Limbo · Bronze Observatory`, `Crash · Flight Research`), teal `instruments.png` (`#abd4d5`), and green-backed cards instead of Crimson Velvet & Gold Poké Ball cards.

---

## 2. Implemented UI Design System Overhaul

- **Master Chrome & Palette (`RoyalePalette.java`, `RoyaleChrome.java`, `GameTheme.java`):**
  - Double-beveled Art Déco gold frames with stepped 4-corner filigree diamonds and deep Midnight Navy / Obsidian Plum gradients.
  - Distinct per-game visual signatures for all 5 classic tables (with `EUROPEAN_ROULETTE` crimson/emerald/gold clearly differentiated from `AMERICAN_ROULETTE` Ultra Ball obsidian-black/gold) and all 12 Grand tables (`GrandLayout.java`).
- **Semantic Button Hierarchy (`RoyaleButton.java`, `GrandTableScreen.java`, `CasinoTableScreen.java`):**
  - Removed duplicate `"Take a seat"` button in `CasinoTableScreen` header for non-roulette games.
  - Added dynamic semantic button styling in `GrandTableScreen.applyActionStyle`: Gold primary CTA (`Launch` / `Play` / `Start` / `Confirm`), Emerald positive/cashout (`Stop` / `Higher` / `Call` / `Inside`), Royal Purple wager/raise (`+ Target` / `Raise` / `Andar`), Crimson negative/fold (`- Target` / `Lower` / `Bahar` / `Fold` / `Outside`), and recessed Obsidian (`Leave seat` / `Back`).
- **Custom Game Visual Upgrades:**
  - **Pokédex Royale Slots:** Regenerated `marquee.png` (crimson-gold Poké Ball crest), `felt_slots.png`, and `slot_symbols.png` (Poké Ball, Great Ball, Ultra Ball, Golden Berry, Jackpot Star).
  - **Cards (`cards.png`, `CardRenderer.java`):** Crimson Velvet + Brushed Gold Poké Ball card backs; recessed obsidian velvet empty card slots with gold Art Déco corner pips.
  - **Limbo (`GrandTableScreen.java`):** Deep royal plum target tile with bright gold double border and scaled `2.2x` luminous gold `×2.00` readout, plus glowing violet-gold slider track & golden thumb.
  - **Crash (`GrandTableScreen.java`):** Starlit midnight-plum chart well, magenta-to-gold gradient flight curve, and glowing Poké-Orb beacon at the confirmed curve tip.
  - **Mines (`GrandTableScreen.java`, `instruments.png`):** Amethyst-indigo vault grid with gold/cyan locks, glowing cyan diamond gems, and high-contrast crimson hazard triangles.
- **Bilingual EN / ES (`es_es`, `es_mx`) Localization:** Updated all 12 Grand game titles to their Phase 7 Pokémon identities while preserving 100% of existing keys and adding all 8 new sound subtitles.

---

## 3. Independent Critique & 7N Refinement Pass

During live RTX 5060 review of the first AFTER capture, four defects were detected and resolved before the final capture:

1. **Legacy Generator Overwrite:** `tools/generate_casino_assets.py` ran after `tools/generate_ui_atlases.py` and overwrote `textures/gui/marquee.png` and `felt_*.png`. Fixed by re-running `tools/generate_ui_atlases.py` as the final 2D GUI atlas step (confirmed in `compare_ui_slots.png` and `compare_ui_american_roulette.png`).
2. **Limbo `SELECTED` Tile Contrast:** The first pass blended gold into the tile fill (`0xFF9C763E`), reducing legibility of gold `×2.00` text. Refined to `RoyalePalette.PLUM_PANEL` (`0xFF1F1736`) with a bright gold double-bevel frame (`compare_ui_limbo.png`).
3. **Blackjack Empty Card Slot Blend:** Increased recessed slot alpha (`185/255` Obsidian) with crisp gold corner filigree so slots read as recessed velvet wells rather than olive-brown rectangles (`compare_ui_blackjack.png`).
4. **QA Tutorial Toast & Comparison Typography:** Cleared `TutorialSteps.NONE` in `ArtShowcaseQaClient` and upgraded `tools/build_phase7_comparisons.py` to `DejaVuSans-Bold.ttf` for clean Unicode Spanish/French accents (`Pokédex`, `Art Déco`).
5. **CobbleDollars Integration on All 12 Grand Tables (Removal of `Free points`):** Enabled `CasinoConfig.DEFAULT_MINIGAME_WAGERS` (`100 CD` across 11 Grand games, `1,000 CD` buy-in on Omaha), removed the legacy `"Free points"` badge and `"Ready for a free round"` copy from `GrandTableScreen`, `GrandPresentationAdapter`, and EN/ES locales, and replaced them with a gold-trimmed Obsidian header pill (`Balance: 10,000 CD` with `RoyaleIcons.BALANCE`) and gold footer readout (`Wager: 100 CD` / `Wager: 1,000 CD`). Verified live across all 17 UIs on RTX 5060.

---

## 4. Automated & Multi-Resolution Verification

- `UiOverhaulLayoutTest`: verifies non-overlapping layouts across `854×480`, `1280×720`, `1920×1080`, `2560×1440`, and `3440×1440` across GUI scales Auto / 1 / 2 / 3 / 4, exact PNG dimensions for all 12 GUI atlases, and exact Phase 7 palette tokens.
- `TablePanelLayoutTest`, `GrandPresentationAdapterTest`, `GrandV3IntegrationAuditTest`, `ArtOverhaulPhase7Test`: all PASS.
- Live RTX 5060 BEFORE/AFTER comparison plates: `docs/evidence/v43-phase7/comparisons/compare_ui_*.png`.
