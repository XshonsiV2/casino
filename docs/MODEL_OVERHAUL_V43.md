# Cobble Royale V4.3 — Phase 7 3D Model, Furniture & Texture Overhaul (7E–7H)

## 1. Scope & Architecture-Freeze Guarantee

All **31 Grand assemblies** (17 games + 14 furniture families), **5 compact classic variants**, and **6 Art Déco decor blocks** were visually overhauled while preserving **100% frozen structural contracts**:

- `git diff src/main/resources/data/cobbleroyale/grand_v3/manifests/` → **0 bytes changed** across all 31 manifests.
- `git diff src/main/resources/data/cobbleroyale/structure/` → **0 bytes changed** across all 13 NBT templates.
- Exact part counts, bounding dimensions, seat coordinates, and motion rig pivots remain unchanged across Palace (197 anchors) and Salon (79 anchors).

---

## 2. 31 Grand Models — Pipeline & Material Transformation

Upgraded `tools/grand_v33_regional.py`, `tools/grand_v4_models.py`, and `tools/grand_v4_textures.py` and executed `python3 tools/generate_grand_v3.py` to regenerate all Minecraft JSON models, material PNGs, and all **31 editable Blockbench projects** (`art/grand_v3/blockbench/*.bbmodel`):

- **10 New Dedicated Luxury Materials (`textures/block/grand_v3/materials/`):**
  `gold_filigree.png`, `crimson_lacquer.png`, `ultra_obsidian.png`, `psychic_glow.png`, `magenta_glow.png`, `teak_wood.png`, `emerald_baize.png`, `royal_navy_baize.png`, `jade_lacquer.png`, `fire_glow.png` — plus full palette recalibration of all 26 existing regional materials.
- **Signature 3D Model Redesigns (within frozen footprints):**
  - **Pokédex Royale Slots:** Crimson lacquer cabinet, brushed gold fluted Art Déco cheeks, amber backlit marquee, and crimson/obsidian/ivory Poké Ball crown crest.
  - **Luxury Trainer Club Blackjack:** Noble mahogany sculpted piers, gold corbels, emerald club baize, and warm Art Déco dealer sconce crest (replacing the legacy olive/pink bush).
  - **Poké Ball Euro Roulette vs Ultra Ball US Roulette:** Visually distinct from 20+ blocks away — crimson/ivory Poké Ball cylindrical drum & emerald baize vs obsidian-black & radiant gold Ultra Ball chevron housing.
  - **Psychic Energy Reactor Limbo:** Obsidian & brushed gold archway framing a glowing psychic violet/magenta halo ring (eliminating the legacy oxidized green-bronze bell).
  - **Celestial Flight Simulator Crash:** Starlit midnight-indigo octagonal blast pad, gold/psychic gantry rails, magenta telemetry screen, and red/ivory/gold Poké-Orb celestial spacecraft.
  - **Underground Crystal Mines:** Obsidian plum vault with amethyst spires topped with glowing cyan crystal gems.
  - **14 Grand Furniture Families (Concept Sheet 2):**
    - `royale_settee`: Mahogany frame, brushed gold apron & armrests, plush Crimson Royal Velvet cushions.
    - `royale_chandelier`: Brushed gold Art Déco arms with glowing warm amber & opal crystal pendants.
    - `royale_floor_lamp`: Obsidian & brushed gold pedestal with twin warm amber/opal lanterns.
    - `royale_carpet`: Crimson Royal Velvet double gold-framed rug with central Poké Ball medallion (`mark_v4_route.png`).
    - `royale_vitrine`: Mahogany & brushed gold trophy display showcasing **Poké Ball, Ultra Ball, and Master Ball** collectibles on crimson velvet plinths.
    - `royale_column`: Fluted ivory marble shaft with subtle gold vertical inlay (`mark_v4_fluting.png`) and gold bands.
    - `royale_screen`: Mahogany & gold lattice partition featuring Crimson/Gold Poké Ball crests (`mark_v4_crest.png`).
    - `royale_reception`, `royale_automaton_grand`, `royale_table_perch`, `royale_sign_*`: Harmonized in Crimson Velvet, Midnight Navy, Ivory Marble, and Brushed Gold with crisp Poké Ball / Cards / Arcade icons.

---

## 3. 5 Compact Classic Variants & Decor Harmonization

Updated `tools/casino_pixel_art.py` and regenerated all 33 compact/decor block models and textures via `python3 tools/generate_casino_assets.py`:

- Upgraded mahogany (`shell`), crimson lacquer (`lacquer`), midnight obsidian (`ebony`), brushed gold (`brass`/`gold`), emerald/navy/burgundy felts, crimson-gold Poké Ball `card_back.png`, and `slots_marquee.png`.
- All 5 compact variants (`slots`, `blackjack`, `poker`, `european_roulette`, `american_roulette`) now blend seamlessly beside Grand assemblies (`compare_05_compacts_3d.png`).

---

## 4. Blender Cycles & In-Game RTX 5060 Verification

- **Blender 5.3.0 Studio Catalog:** Generated `art/grand_v3/studio/grand-v3.1.blend` and rendered the 1600×1160 Cycles orthographic plate (`docs/evidence/v43-phase7/blender_catalog_v43.png`) in 9.2s — confirming clean silhouettes, zero inverted normals, and cohesive Art Déco luxury readability across all 31 Grand models.
- **In-Game RTX 5060 Plates:** `docs/evidence/v43-phase7/comparisons/compare_01_classics_3d.png` through `compare_05_compacts_3d.png` plus full Palace & Salon walkthrough captures under `docs/evidence/v43-phase7/venues/`.
