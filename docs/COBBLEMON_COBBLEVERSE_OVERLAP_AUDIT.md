# Auditoría Comparativa de Contenido — Casinomon Royale vs Cobblemon & COBBLEVERSE 1.0.0

**Fecha:** 2026-12-09  
**Rama:** `design/v1.0.0-interior-expansion` (base `release/v1.0.0`, commit `6463c41`)  
**Entorno auditado (solo lectura):**
- `Casinomon Royale 1.0.0` (repositorio actual `~/Proyectos/Minecraft/Cobble-Royale`)
- `Cobblemon 1.8.4+1.21.1` (`Cobblemon-fabric-1.8.4+1.21.1.jar`, 524 blockstates, 1.177 item models)
- `CobbleDollars 2.0.0+Beta-5.1+1.21.1` (`CobbleDollars-fabric-2.0.0+Beta-5.1+1.21.1.jar`)
- Perfil instalado `COBBLEVERSE - Pokemon Adventure [Cobblemon] 1.0.0` (`189` mods instalados en Modrinth App, inspeccionado en modo estrictamente de solo lectura)

---

## 1. Inventario Existente en Casinomon Royale (`release/v1.0.0`)

### 1.1 Juegos funcionales (intocables — 17 motores, 0 modificaciones)
- **5 Juegos Clásicos (compactos + Grand V3):** `slots`, `blackjack`, `poker`, `european_roulette`, `american_roulette` (+ `european_roulette_grand`, `american_roulette_grand`, `slots_grand`, `blackjack_grand`, `poker_grand`, `european_roulette_grand_v3`, `american_roulette_grand_v3`).
- **12 Minijuegos Grand V3:** `coin_flip_grand`, `hilo_grand`, `chuck_a_luck_grand`, `red_dog_grand`, `fan_tan_grand`, `andar_bahar_grand`, `boule_grand`, `stud_grand`, `mines_grand`, `limbo_grand`, `crash_grand`, `omaha_grand`.

### 1.2 Mobiliario existente reutilizable (20 bloques)
- **6 bloques decorativos individuales (`CasinoDecorBlock`, 0 BE):**
  `velvet_chair` (asiento), `high_back_chair` (asiento), `dealer_stool` (asiento), `art_deco_lamp` (luz 14), `casino_counter`, `royale_automaton`.
- **14 familias Grand V3 (`GrandFurnitureBlock`, 0 BE, 0 tickers):**
  `royale_reception`, `royale_settee` (3 asientos), `royale_screen`, `royale_column`, `royale_chandelier`, `royale_floor_lamp`, `royale_vitrine`, `royale_carpet`, `royale_automaton_grand`, `royale_table_perch` (asiento vinculado a mesas), `royale_sign_royale`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`.

---

## 2. Inventario de Cobblemon y Mods Relevantes en COBBLEVERSE 1.0.0

| Mod en COBBLEVERSE 1.0.0 | Blockstates | Contenido relevante detectado | Solapamiento / Riesgo |
| --- | ---: | --- | --- |
| `Cobblemon-fabric-1.8.4+1.21.1.jar` | 524 | `healing_machine`, `pc`, `pasture`, `fossil_analyzer`, `display_case`, `disc_shelf`, `apricorn_chair/bench/table/coffee_table/drawer/kitchen_counter/shelf`, `potted_*_berry/mint/apricorn_sapling`, `campfire_pot_*` | **ALTO** si se añaden curadores, PCs, pasturas, muebles de madera genérica de apricorn o macetas de bayas. |
| `CobbleFurnies-fabric-1.2.jar` | 371 | Sillas, sillones, sofás, taburetes, mesas, gabinetes de cocina, cortinas, lámparas simples, alfombras de lana Poké en 16 colores, `bonsai_plant` | **MEDIO-ALTO** para muebles residenciales genéricos por color/madera. Casinomon debe usar exclusivamente diseño Art Déco / Neoclásico Royale de lujo. |
| `Luckys-Cozyhome-Refurnished-1.1.20.jar` | 277 | Sillas, sofás rústicos, encimeras de cocina con fregadero, escritorios, relojes rústicos por madera, fuentes de piedra simples | **MEDIO** si se hiciera mobiliario doméstico rústico. El reloj y fuente de Casinomon deben ser piezas ornamentales Art Déco / cristal exclusivas del casino. |
| `handcrafted-fabric-1.21.1-4.0.3.jar` | 267 | Bancos, mesas de comedor, estantes, trofeos de mobs vanilla (`creeper_trophy`, `bear_trophy`, `blaze_trophy`), macetas esmaltadas | **MEDIO** en muebles rústicos de madera. Los trofeos de Casinomon son copas y medallas de campeonato Royale, no cabezas de mobs. |
| `beautify-3.7.0-fabric+1.21.1.jar` | 60 | Persianas, celosías simples de madera, marcos de fotos, macetas colgantes, candelabros de hierro | **BAJO-MEDIO** en celosías simples; Casinomon crea separadores Art Déco de latón dorado y nogal. |
| `pokeblocks-1.4.0-1.21.1.jar` | 313 | Bloques temáticos, `pokedoll_spheal`, `gigantic_pokedoll_*`, `pokemon_trophy` | **ALTO** si se crearan peluches o estatuas de Pokémon existentes. Prohibido crear entidades/estatuas de especies reales. |
| `cobbledgacha-fabric-1.21.1-3.0.3.jar` | 20 | `gacha_machine` .. `gacha_machine_20` | **ALTO** — Descartar completamente el "Dispensador de Premios (Gacha)" de la lámina de referencia 1. |
| `Cobbreeding-fabric-2.4.1.jar` | 2 | `pasture` (crianza e incubación de huevos) | **ALTO** — Descartar completamente la "Incubadora de huevos" de la lámina de referencia 4. |
| `TradingPost-v21.1.1-1.21.1-Fabric.jar` | 1 | `trading_post` | **ALTO** — Descartar completamente "Intercambio de Objetos" de la lámina 1. |
| `CobbleverseBadges-1.3.jar` | 0 (40 ítems) | Medallas de gimnasio reales del modpack | **MEDIO** — El panel de medallas de Casinomon muestra únicamente medallas ficticias/abstractas ornamentales de Casinomon Royale (no duplica ítems ni gimnasios). |
| `LegendaryMonuments-Cobbleverse.jar` | 47 | Altares de legendarios, cristales de distorsión, `pokemon_trial_spawner` | **BAJO** — Las esculturas elementales de Casinomon son esculturas de galería abstractas sobre pedestal de mármol y latón, sin mecánicas de invocación. |
| `casinorocket-1.0.0.jar` | N/A | Mecánicas externas de casino Rocket | **ALTO** — No añadir máquinas de juego decorativas ni nuevas economías. |
| `chipped` / `rechiseled` / `Carved Wood` | 10.931 | Bloques constructivos y variantes de piedra/madera | **SIN CONFLICTO** — Casinomon no añade bloques de construcción genéricos; solo mobiliario de lujo autosuficiente (sin dependencias nuevas). |

---

## 3. Decisiones sobre Elementos de las Imágenes de Referencia (Descartes y Sustituciones)

| Elemento en bocetos de referencia | Decisión | Motivo y sustitución aplicada |
| --- | --- | --- |
| **Estación de Curación / Centro de Bienestar** (Lámina 1) | **DESCARTADO** | Duplica `cobblemon:healing_machine`. No se implementa. |
| **Caja de Almacenamiento / PC** (Lámina 1) | **DESCARTADO** | Duplica `cobblemon:pc` y `sophisticatedstorage`. No se implementa. |
| **Intercambio de Objetos** (Lámina 1) | **DESCARTADO** | Duplica `TradingPost` / intercambio Cobblemon. No se implementa. |
| **Misiones Diarias (Daily Quest)** (Lámina 1) | **PROHIBIDO** | Restricción absoluta del encargo: no tocar Daily Quest. |
| **Dispensador de Premios (Gacha) / Canje de Recompensas** (Lámina 1) | **DESCARTADO** | Duplica `cobbledgacha` y tiendas/economías redundantes. |
| **Máquina de Slots Clásica / Arcade / Mesas de Cartas, Ruleta o Dados Decorativas** (Láminas 1, 4, 5) | **DESCARTADO** | Casinomon Royale ya dispone de 17 motores de juego funcionales. Prohibido crear mesas de juego falsas que confundan al jugador. |
| **Kiosco de Estadísticas / Encuesta / Terminal de Entrenador** (Láminas 1, 3) | **SUSTITUIDO** | Sustituido por `royale_zone_directory` (Directorio arquitectónico estático de salas) y `royale_lectern_welcome` (Atril de bienvenida sin UI falsa). |
| **Incubadora de Huevos Ornamental** (Lámina 4) | **DESCARTADO Y SUSTITUIDO** | Evita cualquier solapamiento con `Cobbreeding` e incubación. Sustituido por `royale_sculpture_astral` (Escultura de Energía Astral en jaula de latón) y `royale_crown_monument`. |
| **Vitrina de Criaturas / Estatuas de Pokémon encerrados** (Láminas 3, 4, 5) | **DESCARTADO Y SUSTITUIDO** | Prohibido encerrar criaturas vivas o duplicar modelos Pokémon. Sustituido por `royale_trophy_vitrine` (copa dorada), `royale_vitrine` (existente) y las 4 esculturas elementales abstractas (`flame`, `tide`, `astral`, `nature`). |
| **Fuente Monumental Central (reemplazo)** (Lámina 2) | **CONSERVADA INTACTA** | La fuente Poké Ball central existente en ambos casinos se mantiene intacta; solo se añade decoración perimetral y `royale_accent_fountain` como fuente auxiliar de salón. |
| **Acceso VIP de pago / suscripción** (Lámina 1) | **SOLO ESTÉTICO** | Identidad puramente visual mediante `royale_vip_booth`, `royale_vip_table`, `royale_vip_standard` y `royale_velvet_stanchion`, sin permisos ni cobros. |
| **Bar con bebidas consumibles** (Lámina 5) | **SOLO DECORATIVO** | `royale_bar_backbar` y `royale_bar_high_table` exhiben botellas de cristal y copas ornamentales sin efectos, ítems consumibles ni comercio. |

---

## 4. Conclusión de Independencia y Originalidad

Ninguno de los 30 nuevos muebles de Casinomon Royale duplica funcionalidades de Cobblemon, CobbleDollars ni de los 189 mods de COBBLEVERSE 1.0.0. Toda la expansión utiliza exclusivamente recursos propios bajo el namespace `cobbleroyale`, sin añadir ninguna dependencia nueva en `fabric.mod.json`, y con estética unificada de casino de lujo neoclásico/Art Déco (nogal oscuro, oro envejecido, latón, mármol, terciopelo granate y violeta real, cristal iluminado y vegetación ornamental).
