# Cobble Royale V4.3 — Phase 7 Original Sound Design Report (7K)

## 1. Originality & Audio Compliance

All **15 audio cues** under `src/main/resources/assets/cobbleroyale/sounds/` are **100% original additive harmonic syntheses** generated deterministically by `tools/generate_casino_sounds.py` and encoded via `ffmpeg` (`libvorbis`, `-q:a 4`, 22,050 Hz mono):

- Zero copyrighted rips, zero third-party samples, zero external audio downloads.
- Every sound event is registered in `CasinoEffects.java` (`SoundEvent.createFixedRangeEvent(id, 10)`), mapped in `src/main/resources/assets/cobbleroyale/sounds.json`, and plays on `SoundSource.BLOCKS` while respecting `CasinoConfig.soundEnabled()` and `CasinoConfig.soundVolume()`.
- Bilingual accessibility subtitles (`en_us`, `es_es`, `es_mx`) exist for all 15 cues.

---

## 2. Complete Sound Cue Catalog (15 Original `.ogg` Files)

| Sound Event ID | Status | Game / Context | Acoustic Character |
|---|---|---|---|
| `cobbleroyale:ui_click` | Refined | UI button press | Crisp twin harmonic gold click (80 ms) |
| `cobbleroyale:chip_place` | Refined | Wager / chip placement | Triple ceramic-gold casino chip clink (140 ms) |
| `cobbleroyale:cards_deal` | Refined | Blackjack, Poker, Stud, Omaha, Hi-Lo, Red Dog, Andar Bahar | Warm brushed-card triple snap (290 ms) |
| `cobbleroyale:card_flip` | Refined | Card reveal / showdown | Crisp crisp-stock card snap (120 ms) |
| `cobbleroyale:slots_turn` | Refined | Pokédex Royale Slots | Rising triple mechanical-chime spin (460 ms) |
| `cobbleroyale:wheel_turn` | Refined | Euro Roulette, US Roulette, Boule | 12-tick wooden-fret roulette deceleration (400 ms) |
| `cobbleroyale:round_end` | Refined | Classic round resolution | Warm C-major Art Déco chime cadence (680 ms) |
| `cobbleroyale:dice_roll` | **New (Phase 7)** | Chuck-a-Luck Electric Dice Chamber | 6-hit percussive ivory-on-wood tumble (360 ms) |
| `cobbleroyale:coin_flip` | **New (Phase 7)** | Coin Flip Poké Token Mint | High metallic Poké-Token ping & shimmer (340 ms) |
| `cobbleroyale:mine_gem` | **New (Phase 7)** | Mines safe crystal reveal | Crystalline C6–E6–G6 triad chime (380 ms) |
| `cobbleroyale:mine_hazard` | **New (Phase 7)** | Mines hazard / Crash bust | Low obsidian warning resonance (450 ms) |
| `cobbleroyale:crash_launch` | **New (Phase 7)** | Crash Celestial Flight launch | Ascending harmonic thrust chord (480 ms) |
| `cobbleroyale:crash_cashout` | **New (Phase 7)** | Crash victorious eject | Bright G5–B5–E6 confirmation bell (440 ms) |
| `cobbleroyale:limbo_pulse` | **New (Phase 7)** | Limbo Psychic Energy Reactor | Warm harmonic psychic swell (460 ms) |
| `cobbleroyale:win_fanfare` | **New (Phase 7)** | Grand table celebratory reveals | 5-note Art Déco brass-chime fanfare (720 ms) |

---

## 3. Automated Verification

`ArtOverhaulPhase7Test.allFifteenOriginalSynthesizedSoundsExistWithValidOggHeaderAndSubtitles()` validates that all 15 `.ogg` files exist, carry valid `OggS` binary headers, are declared in `sounds.json`, and have complete subtitles in `en_us.json`, `es_es.json`, and `es_mx.json`.
