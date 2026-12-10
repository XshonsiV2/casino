# Casinomon Royale — Merchant Expansion V4.1 Complete Edition (`ENTREGA_V4.md`)

- **Rama aislada:** `engineering/v1.0.0-merchant-completion` (base `9f0f13d6658291c72b92975ae0396d4e33cfd964`)
- **JAR de pruebas separado:** `/home/xshonsi/Proyectos/Minecraft/Cobble-Royale/dist/testing/casinomon-royale-1.0.0-merchant-completion-v4-test.jar`
- **SHA-256 del JAR:** `80067bdea5bdb8cedd8b32e371ef1a88f049d6082aab1506d40d2385d0a17de9` (`0` clases de test/QA/JUnit)
- **Alcance congelado preservado:** `0` cambios a los 17 motores, RTP/probabilidades, Daily Quest, mobiliario aprobado, plantillas Palace/Salon, worldgen ni `dist/v1.0.0/`.

---

## 1. Los 8 Comerciantes Completamente Activos por Defecto (0 Comerciantes Vacíos)

Con autorización explícita del propietario, **`cdPurchasesEnabled = true`** y **`pokemonRewardsEnabled = true`** vienen activos por defecto (con migración automática `schemaVersion 1 -> 2` para mundos existentes y posibilidad de desactivar en `config/cobbleroyale_merchants.json`). Cero ciclos de arbitraje verificados en todo el catálogo (`161` ofertas totales):

| # | Comerciante | Especialidad | Ofertas Activas en Base (Cobblemon) | Bonus con Mods Opcionales |
|---:|---|---|---:|---|
| 1 | **Royale Cashier** | Entrenamiento y Botiquín | **10** (`Exp. Candy XS/S/M`, `Potion`..`Max Potion`, `Revive`, `Max Revive`, `Ether`) | — |
| 2 | **Royale Chip Dealer** | Poké Balls de Captura | **10** (`Poké`..`Quick Ball`, precios exactos de tienda CobbleDollars Beta 5.1/6.1) | — |
| 3 | **Royale Banker** | Alto Nivel, Vitaminas y Mentas | **14** (`Exp. Candy L/XL`, `Rare Candy`, `Exp. Share`, 6 Vitaminas EV, 4 Mentas) | — |
| 4 | **Royale Prize Dealer** | Fósiles, Pins Coleccionables y Pokémon Directos | **24** (5 Fósiles CD + 3 trueques + **10 Pins esmaltados pixel-art** + **6 Contratos Pokémon directos**: `Eevee`, `Scyther`, `Dratini`, `Rotom`, `Ditto`, `Porygon`) | — |
| 5 | **Royale TM Instructor** | Evolución, Habilidades y MT | **10** (8 Piedras Evolutivas + `Ability Capsule` + `Ability Patch`) | **+14 MT** con `tmcraft` (con iconos de disco MT pixel art si falta) |
| 6 | **Royale Battle Gear** | Equipables Competitivos | **30** (27 objetos competitivos/boost CD + 3 trueques 1-vía) | — |
| 7 | **Royale Snackmaster** | Café Royale y Gastronomía | **8** (`Berry Juice`, `Moomoo Milk`, `Rage Candy Bar`, `Lava Cookie`, `Sweet Heart`, 3 bayas) | **+23 platos** con `cobblecuisine` (con iconos de curry/sándwich/postre si falta) |
| 8 | **Royale Mr. Lucky** | Balls Especiales y Cápsulas Pokémon | **18** (12 Balls especiales incl. `Beast`/`Master` + **6 Cápsulas Pokémon Gacha**: `Common 5k`, `Bonus 25k`, `Uncommon 35k`, `Rare 150k`, `Ultra Rare 750k`, `Legendary 2.5M`) | — |

---

## 2. 27 Texturas Pixel Art Originales `32×32` + Vitrina 3D Cobblemon en Vivo

- **6 Cápsulas Pokémon Royale (`royale_capsule_{common,uncommon,rare,ultrarare,legendary,bonus}`):** diseño esférico sombreado con aros de latón, corona Royale y brillo foil en `ultrarare` / `legendary`.
- **10 Pins Esmaltados con Retrato del Pokémon (`royale_pin_{litwick,staryu,bellsprout,tyrogue,scyther,eevee,dratini,rotom,ditto,porygon}`):** medallón octagonal dorado con retrato pixel-art reconocible de cada especie.
- **6 Contratos Pokémon Directos (`royale_contract_{eevee,scyther,dratini,rotom,ditto,porygon}`):** carta de terciopelo y oro con sello Poké carmesí y retrato pixel-art del Pokémon en el ítem.
- **5 Iconos GUI de respaldo (`textures/gui/merchant/icon_{tm_attack,tm_status,curry,sandwich,dessert}.png`):** sustituyen cualquier ícono genérico cuando falta `tmcraft` o `cobblecuisine`.
- **Vitrina 3D en `RoyaleMerchantScreen`:** muestra en vivo el modelo 3D rotatorio de Cobblemon (`drawProfilePokemon`) para los 6 Contratos directos, los 10 Pins Pokémon y un carrusel animado con las especies reales validadas de cada uno de los 6 pools (`268` especies válidas; `alolan_pikachu` y `netherite_gholdengo` excluidos).
- Hoja de contacto visual 4×: `screenshots/v4_art_items_contact_sheet.png`.

---

## 3. Seguridad Económica, Entrega Pokémon Durable y Pruebas Verificadas

- **Solución durable para compras Pokémon (`RoyalePokemonCapsuleItem`):** tanto las 6 Cápsulas Gacha como los 6 Contratos directos se pre-sortean en servidor y se entregan como ítems sellados a través del **mismo protocolo de 2 fases verificado en los 3 escenarios reales de `SIGKILL`** (`CasinoEconomy.reserve` -> `CasinoJournal.commitResult` -> `MerchantItemDelivery` + `MerchantItemReceiptMixin` con `fsync` en `playerdata/<uuid>.dat`). Al hacer **clic derecho**, se reclaman de forma idempotente (`cobbleroyale_merchant_op_id`) al equipo o PC nativo de Cobblemon (con partículas, sonido y protección si equipo+PC están llenos).
- **Regresión y pruebas reales (100% PASS):**
  - **542 / 542 JUnit PASS** (incl. harness OS `SIGKILL` y validador de 22 ítems + 5 iconos GUI `32×32` + traducciones EN/ES_ES/ES_MX).
  - **94 / 94 GameTests PASS** en CobbleDollars **Beta 5.1 base**.
  - **94 / 94 GameTests PASS** en CobbleDollars **Beta 5.1 + `tmcraft 1.4.19+1.8.4` + `cobblecuisine 2.2.0-alpha1`**.
  - **94 / 94 GameTests PASS** en CobbleDollars **Beta 6.1**.
  - **`verifyReleaseJar` PASS** (`0` clases de test/QA; valida los 22 modelos/texturas nuevos + 5 iconos GUI).
  - **3 `SIGKILL` reales (`kill -9` vía JDWP)** en servidor dedicado (`crash_evidence/01..03-{before,after}.json`) + **sesión real con 2 clientes gráficos simultáneos** (`screenshots/multiplayer/`).
  - **Capturas reales `1280×720` V4.1 (`avg 954.76 FPS | p99 2.53 ms | MSPT 3.0`)** en `screenshots/v4_ui/`.
