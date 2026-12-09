# 8-of-8 Merchant Matrix (`matrix_8_of_8.md`)

| # | Role Key | Display Name | Palette Identity | Overlay Texture (`64×64`) | Workstation Block (`1×1`) | Exclusive POI & Profession | Reference / Barter Offers | Real 1.21.1 Captures (5 Angles) | Automated Verification |
|---:|---|---|---|---|---|---|---:|---|---|
| 1 | `cashier` | Royale Cashier | Burgundy + aged gold | `villager/profession/royale_cashier.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_cashier` | `poi:royale_cashier` -> `prof:royale_cashier` | 10 ref + 0 barter | `merchant_cashier_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 2 | `chip_dealer` | Royale Chip Dealer | Royal violet + brass | `villager/profession/royale_chip_dealer.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_chip_dealer` | `poi:royale_chip_dealer` -> `prof:royale_chip_dealer` | 10 ref + 0 barter | `merchant_chip_dealer_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 3 | `banker` | Royale Banker | Emerald + dark walnut | `villager/profession/royale_banker.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_banker` | `poi:royale_banker` -> `prof:royale_banker` | 14 ref + 0 barter | `merchant_banker_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 4 | `prize_dealer` | Royale Prize Dealer | Crimson-burgundy + trophy gold | `villager/profession/royale_prize_dealer.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_prize_dealer` | `poi:royale_prize_dealer` -> `prof:royale_prize_dealer` | 15 ref + 3 barter | `merchant_prize_dealer_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 5 | `tm_instructor` | Royale TM Instructor | Violet-cyan + brass | `villager/profession/royale_tm_instructor.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_tm_instructor` | `poi:royale_tm_instructor` -> `prof:royale_tm_instructor` | 14 ref + 0 barter | `merchant_tm_instructor_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 6 | `battle_gear` | Royale Battle Gear | Charcoal + battle crimson | `villager/profession/royale_battle_gear.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_battle_gear` | `poi:royale_battle_gear` -> `prof:royale_battle_gear` | 27 ref + 3 barter | `merchant_battle_gear_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 7 | `snackmaster` | Royale Snackmaster | Ivory cream + sage green | `villager/profession/royale_snackmaster.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_snackmaster` | `poi:royale_snackmaster` -> `prof:royale_snackmaster` | 23 ref + 0 barter | `merchant_snackmaster_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |
| 8 | `mr_lucky` | Royale Mr. Lucky | Deep purple + astral gold | `villager/profession/royale_mr_lucky.png` (+ zombie + `.mcmeta`) | `cobbleroyale:royale_trade_atelier_mr_lucky` | `poi:royale_mr_lucky` -> `prof:royale_mr_lucky` | 18 ref + 0 barter | `merchant_mr_lucky_{front,left,right,back,iso}.png` | Unit + GameTest (Beta 5.1 & 6.1) PASS |

## Complete In-Game Real Minecraft 1.21.1 Screenshot Inventory (51 PNGs)

- **8 Merchants × 5 Views (40 PNGs):** `screenshots/merchant_<role>_{front,left,right,back,iso}.png` + combined contact sheet `screenshots/contact_sheet_8x5_merchants.png`.
- **Merchant Lineup (2 PNGs):** `screenshots/merchants_lineup_day.png`, `screenshots/merchants_lineup_night.png`.
- **8 Royale Trade Ateliers × 4 Horizontal Rotations (4 PNGs):** `screenshots/atelier_8x4_rotations_day.png`, `screenshots/atelier_8x4_rotations_night.png`, `screenshots/atelier_closeup_west_day.png`, `screenshots/atelier_closeup_east_day.png`.
- **Biome Compatibility (1 PNG):** `screenshots/merchants_biomes_plains_desert_jungle_snow.png` (Plains, Desert, Jungle, Snow overlays).
- **Royale Merchant UI States (4 PNGs):**
  - `screenshots/ui_battle_gear_active.png` (Active green 1-way Cobblemon barters + locked CD preview)
  - `screenshots/ui_prize_dealer_active.png` (Active green 1-way Cobblemon fossil barters)
  - `screenshots/ui_tm_instructor_missing_dep.png` (Clean `LOCKED / PREVIEW` missing optional `tmcraft` state)
  - `screenshots/ui_mr_lucky_pokemon_preview.png` (Clean `LOCKED / PREVIEW` Pokémon Gacha state with `pokemonRewardsEnabled=false`)
