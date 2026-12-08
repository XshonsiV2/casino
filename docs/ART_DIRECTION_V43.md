# Cobble Royale V4.3 — Phase 7 Master Art Direction

- **Branch:** `design/v4.3-art-overhaul`
- **Base Commit (Architecture Freeze 7A):** `3581f65b84a74eb799953a82ec0f081ff419a160` (`engineering/v4.3-architectural-redesign`)
- **Target Stack:** Minecraft 1.21.1 · Java 21 · Fabric · Cobblemon 1.8.4 · CobbleDollars Beta 5.1 & Beta 6.1
- **Visual Reference:** Phase 7 Concept Sheets 1–4 (Art Déco × Luxury Pokémon Casino)

---

## 1. Architecture Freeze Compliance (7A)

The approved architectural layouts for **Grand Royale Palace** (`96×28×96`, 197 anchors, 28 game tables) and **Salon Royale** (`48×23×56`, 79 anchors, 15 game tables) are **100% frozen and untouched**:

- Zero NBT templates modified under `src/main/resources/data/cobbleroyale/structure/`.
- Zero manifest footprint, part offset, root part, or seat coordinate changes across all 31 files in `src/main/resources/data/cobbleroyale/grand_v3/manifests/`.
- Natural Overworld worldgen, transactional `GrandStructurePlacer` rollback, seat clearance, and multiplayer capacity remain intact.

---

## 2. Master Visual Palette (7C)

Phase 7 replaces the legacy muted slate-teal "Liga workshop" palette (`#253846`, `#799da4`, pastel pink `#eda1a7`, seafoam `#457e86`) with an unmistakable **Luxury Pokémon Art Déco** identity:

| Token | Hex (UI / 3D) | Surface Role |
|---|---|---|
| **Obsidian** | `#0B0D1A` / `#13162A` | Outer depth frame, bezels, structural plinths, card suit black ink |
| **Midnight Navy** | `#111428` / `#172046` | Primary UI chrome shells, Elite Four Hold'em, Boule arena |
| **Obsidian Plum** | `#1F1736` / `#4B2575` | Slots/Limbo/Crash/Omaha/Andar Bahar luxury velvet & psychic accents |
| **Brushed Art Déco Gold** | `#C9973A` / `#D9AB4C` | Double-beveled UI borders, 3D moldings, column bands, chandelier arms |
| **Radiant Highlight Gold** | `#F5D06A` / `#F7D168` | Active focus, primary CTAs, Poké-Token, Ultra Ball chevrons |
| **Warm Luxury Ivory** | `#F8F2E4` / `#F4EDE0` | High-legibility typography, card faces, marble columns, reception stone |
| **Poké Ball Crimson** | `#D63244` / `#C9283B` | Pokédex Slots, Poké Ball emblems, European Roulette, card red suits |
| **Crimson Royal Velvet** | `#741A32` / `#821D33` | Grand settees, carpets, bar stools, luxury card backs |
| **Noble Mahogany** | `#3A181B` / `#5B2D22` | Blackjack, Roulette, Vitrine, Partition Screens, Lounge furniture |
| **Emerald Club Baize** | `#176342` / `#156241` | Blackjack, European Roulette, Fan-Tan, Alola Stud playing surfaces |
| **Elemental Accents** | Cyan `#48C8EB`, Psychic `#D06CFF`, Magenta `#F058C8`, Fire `#FF8A3D` | Mines crystals, Chuck-a-Luck electric coils, Limbo reactor, Crash curve, Red Dog hearth |

---

## 3. Individual Art Direction — All 17 Games (7E)

| # | Game | Phase 7 Concept Identity | Distinct Visual Signature |
|---|---|---|---|
| 1 | **Slots** | Pokédex Royale Machine | Crimson lacquer body, brushed gold crown with Poké Ball crest, Poké/Great/Ultra Ball + Golden Berry + Star reels |
| 2 | **Blackjack** | Luxury Trainer Club Table | Noble mahogany piers, brushed gold moldings, emerald club baize, warm dealer sconce crest |
| 3 | **European Roulette** | Poké Ball Royal Wheel | Crimson/ivory Poké Ball drum pedestal, emerald baize, mahogany piers, single-zero crimson/gold UI |
| 4 | **American Roulette** | Ultra Ball Royal Wheel | Obsidian-black housing with bold golden Ultra Ball bands & chevrons, immediately distinct from European Roulette |
| 5 | **Texas Hold'em** | Elite Four Poker Lounge | Midnight navy & obsidian twin arches, brushed gold keystones, royal navy high-roller felt |
| 6 | **Coin Flip** | Poké Token Mint | Mahogany & gold arched press framing the spinning golden Poké-Token medallion |
| 7 | **Hi-Lo** | Trainer Card Terminal | Opposed crimson & royal navy gold-trimmed terminals with crisp Higher/Lower indicators |
| 8 | **Chuck-a-Luck** | Electric Dice Chamber | Voltaic sapphire & gold coil stanchions with glowing electric cyan bars around 3 tumbling dice |
| 9 | **Red Dog** | Fire-Type Card Table | Volcanic crimson & mahogany piers with glowing fire-ember vents and emerald card field |
| 10 | **Fan-Tan** | Johto Fortune Pavilion | Crimson lacquer & gold pagoda plinth with twin warm amber temple lanterns |
| 11 | **Andar Bahar** | Hoenn Dual Card Shrine | Contrasting Royal Amethyst (Andar) vs Crimson-Gold (Bahar) twin shrine pedestals |
| 12 | **Boule** | Elemental Sphere Arena | Obsidian & gold octagonal pedestal with electric cyan crystal points & royal navy felt |
| 13 | **Caribbean Stud** | Alola Resort Table | Warm teak wood & gold stepped piers with tropical emerald baize & gold emblem |
| 14 | **Mines** | Underground Crystal Vault | Obsidian plum vault with amethyst & glowing cyan crystal spires and amethyst-gold 5×5 UI |
| 15 | **Limbo** | Psychic Energy Reactor | Obsidian & gold archway housing a radiant psychic violet energy ring and luminous gold `×2.00` UI |
| 16 | **Crash** | Celestial Flight Simulator | Starlit indigo & gold gantry, magenta-gold telemetry curve, and Poké-Ball celestial spacecraft |
| 17 | **Omaha** | Champion's Royal Poker Table | Royal amethyst, ivory marble & radiant gold stepped champion piers |

---

## 4. Tooling & Documented Environment Constraints

- **Graphify & Serena:** Reused `graphify-out/graph.json` and exported `docs/architecture/art-overhaul-v43-graph.json`.
- **Blender 5.3.0:** Used headlessly (`/usr/local/bin/blender`) via `tools/grand_v3_blender.py` to build `art/grand_v3/studio/grand-v3.1.blend` and render the 31-model Cycles verification plate (`docs/evidence/v43-phase7/blender_catalog_v43.png`).
- **Blockbench CLI limitation:** `blockbench` desktop/CLI binary is not installed on `PATH` in this Linux environment. As a deterministic functional alternative, `tools/generate_grand_v3.py` exports all **31 editable `.bbmodel` project files** into `art/grand_v3/blockbench/` (verified by `ArtOverhaulPhase7Test.allThirtyOneEditableBlockbenchModelsExist()`).
- **FFmpeg (`libvorbis`):** Used directly by `tools/generate_casino_sounds.py` to synthesize all **15 original `.ogg` audio cues**.
- **Real Client Verification:** Executed on Minecraft 1.21.1 + Fabric + Cobblemon 1.8.4 on physical **NVIDIA RTX 5060** (BEFORE, AFTER, and Palace/Salon walkthrough galleries).
