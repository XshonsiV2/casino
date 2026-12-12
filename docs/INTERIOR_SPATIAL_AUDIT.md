# Auditoría Espacial Real — Grand Royale Palace & Salon Royale

> Documento histórico de la expansión interior. La [reconstrucción de los edificios](VENUE_RECONSTRUCTION.md) documenta las plantillas activas y la validación de esta rama.

**Fecha:** 2026-12-09  
**Rama:** `design/v1.0.0-interior-expansion` (comparado contra `release/v1.0.0` `6463c41`)  
**Método:** Inspección directa del código fuente (`tools/grand_v43_redesign.py`), las 13 plantillas NBT (`DataVersion 3955`), ambos manifiestos de estructura y capturas reales en Minecraft 1.21.1 (RTX 5060, `1900×1032`, 27 ángulos).

---

## 1. Verificación de Métricas Base (`release/v1.0.0` BEFORE)

| Estructura | Dimensiones (`X×Y×Z`) | Plantillas NBT | Bloques NBT | Anclajes Grand | Mesas de Juego (BE) | Tipos de Juego | Celdas Transitables (BFS) |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| **Grand Royale Palace (BEFORE)** | `96 × 28 × 96` | 9 | `34.945` | `197` | `28` | `17 / 17` | `6.815` |
| **Salon Royale (BEFORE)** | `48 × 23 × 56` | 4 | `10.304` | `79` | `15` | `8 / 8` | `1.790` |

Todos los datos declarados en la especificación (`96×28×96`, 197 anclajes, 28 mesas, 17 juegos; `48×23×56`, 79 anclajes, 15 mesas, 8 juegos) se confirmaron 100 % exactos contra los archivos actuales del repositorio.

---

## 2. Diagnóstico Sala por Sala (BEFORE vs AFTER)

### 2.1 Grand Royale Palace (`96 × 28 × 96`)

| Zona | Coordenadas (`X, Z`) | Área (`b²`) | Ocupación BEFORE (`y=1`) | Decoración Mural BEFORE (`y=3..7`) | Deficiencias detectadas en BEFORE | Transformación aplicada en AFTER |
| --- | --- | ---: | ---: | ---: | --- | --- |
| **Vestíbulo y Recepción** | `x=32..63, z=10..24` | 480 | 9,8 % (`433` libres) | 12 | Gran vacío lateral junto al mostrador; fila improvisada con `gold_block + end_rod + chain`; sin directorio de salas ni asientos de espera; árboles vanilla en maceta | 6 `royale_velvet_stanchion`, 2 `royale_zone_directory`, 2 `royale_lectern_welcome`, 2 `royale_grand_clock`, 2 `royale_ottoman_bench`, 2 `royale_vip_standard`, 2 `royale_blossom_tree`, `royale_grand_chandelier` y tapices/apliques murales |
| **Salas de Espera Oeste y Este** | `x=5..30` / `65..90`, `z=10..24` | 390 c/u | 9,5 % (`353` libres) | 2 c/u | Suelos rojos enormes casi vacíos; mesa de centro con `dark_oak_slab`; mesa bistró de valla+alfombra; paredes altas totalmente desnudas | `royale_coffee_table`, `royale_bistro_table`, parejas de `royale_lounge_armchair`, 2 `royale_accent_fountain`, `royale_trophy_shelf`, `royale_medal_display`, 4 esculturas elementales, `royale_blossom_tree`, `royale_grand_chandelier`, apliques y tapices |
| **Plaza Central (Fuente intacta)** | `x=32..63, z=25..57` | 1.056 | 14,5 % (`903` libres) | 48 | Perímetro muy vacío en esquinas diagonales; 4 arañas pequeñas respecto a la doble altura | Fuente Poké Ball y cúpula **100 % intactas**; 4 `royale_planter_bench`, 4 esculturas elementales cardinales, 4 `royale_elemental_lamp` y 4 `royale_grand_chandelier` sin obstruir pasillos de 4–6 bloques |
| **Ala Oeste: Juegos Rápidos** | `x=5..30, z=26..42` | 442 | 24,4 % | 34 | Paredes y esquinas vacías tras las mesas rápidas | `royale_planter_divider`, `royale_ottoman_bench`, `royale_trophy_vitrine`, 2 `royale_elemental_lamp`, apliques y tapices (holgura Fase 4 100 % intacta) |
| **Ala Oeste: Juegos de Cartas** | `x=5..30, z=44..60` | 442 | 19,0 % | 2 | Pared trasera y esquinas sin identidad ni asientos de descanso | 2 `royale_lounge_armchair`, 2 `royale_sculpture_tide`, `royale_medal_display`, `royale_trophy_vitrine`, apliques y tapices |
| **Ala Oeste: Sala VIP Póker** | `x=5..30, z=62..78` | 442 | 14,7 % (`377` libres) | 8 | Espacio muerto extenso detrás de Hold'em y Omaha; carecía de identidad VIP lujosa | `royale_vip_booth` + `royale_vip_table`, `royale_crown_monument`, `royale_trophy_shelf`, `royale_medal_display`, `royale_grand_clock`, 2 `royale_vip_standard`, `royale_lectern_welcome`, `royale_trophy_vitrine`, 2 `royale_grand_chandelier`, tapices y apliques |
| **Ala Este: Galería de Slots** | `x=65..90, z=26..42` | 442 | 19,5 % | 52 | Extremos de pasillos monótonos sin zonas de descanso ni trofeos | 2 `royale_elemental_lamp`, 2 `royale_trophy_vitrine`, `royale_ottoman_bench`, `royale_sculpture_astral`, apliques y tapices |
| **Ala Este: Juegos Especiales** | `x=65..90, z=44..60` | 442 | 17,9 % | 46 | Muros y rincones vacíos | `royale_planter_divider`, 2 `royale_lounge_armchair`, `royale_sculpture_astral`, `royale_sculpture_tide`, `royale_trophy_vitrine`, apliques y tapices (perímetro 360° de Crash 25/26 intacto) |
| **Ala Este: Sala VIP Ruletas** | `x=65..90, z=62..78` | 442 | 16,7 % (`368` libres) | 8 | Suelo carmesí muy despoblado y paredes desnudas | Simetría VIP completa: `royale_vip_booth`, `royale_vip_table`, `royale_crown_monument`, `royale_trophy_shelf`, `royale_medal_display`, `royale_grand_clock`, 2 `royale_vip_standard`, `royale_lectern_welcome`, 2 `royale_grand_chandelier`, apliques y tapices |
| **Gran Bar y Salón Social** | `x=32..63, z=58..78` | 672 | 15,9 % (`565` libres) | 6 | **Defecto crítico:** contrabarra construida con librerías vanilla (`bookshelf`); mesas bistró de `dark_oak_fence + white_carpet`; laterales vacíos | 6 `royale_bar_backbar` iluminados con botellas cristalinas, 4 `royale_bistro_table`, 4 `royale_bar_high_table`, 2 `royale_loveseat`, 2 `royale_planter_divider`, `royale_blossom_tree`, `royale_grand_chandelier`, apliques y tapices |
| **Servicios, Oficina y Bóveda VIP** | `x=5..90, z=80..90` | 734 | 1,1 % – 17,5 % | 0 | Pasillo de servicio vacío; librerías vanilla en oficina; bóveda VIP casi desnuda | `royale_trophy_shelf`, `royale_grand_clock`, `royale_medal_display`, `royale_bistro_table` (personal), `royale_vip_booth` + `royale_crown_monument` + 2 `royale_trophy_vitrine` (bóveda VIP) y apliques en pasillo |

### 2.2 Salon Royale (`48 × 23 × 56`)

| Zona | Coordenadas (`X, Z`) | Área (`b²`) | Ocupación BEFORE (`y=1`) | Decoración Mural BEFORE (`y=3..7`) | Transformación Boutique Aplicada en AFTER |
| --- | --- | ---: | ---: | ---: | --- |
| **Recepción (Oeste)** | `x=3..19, z=8..16` | 153 | 11,8 % | 4 | `royale_zone_directory`, `royale_lectern_welcome`, `royale_grand_clock`, 2 `royale_velvet_stanchion`, `royale_blossom_tree`, apliques y tapices |
| **Sala de Espera (Este)** | `x=29..44, z=8..16` | 144 | 18,8 % | 1 | `royale_coffee_table` (sustituye slab vanilla), 2 `royale_lounge_armchair`, `royale_medal_display`, `royale_trophy_vitrine`, `royale_blossom_tree`, apliques y tapices |
| **Plaza Central** | `x=16..31, z=17..37` | 336 | 18,2 % | 48 | Fuente Poké Ball intacta; 4 esculturas elementales cardinales, `royale_ottoman_bench` y `royale_grand_chandelier` en vestíbulo |
| **Salón de Cartas (Oeste)** | `x=3..15, z=17..42` | 338 | 24,0 % | 5 | `royale_planter_divider`, `royale_trophy_shelf`, 2 `royale_lounge_armchair`, apliques y tapices |
| **Slots y Especiales (Este)** | `x=32..44, z=17..42` | 338 | 24,8 % | 48 | 2 `royale_elemental_lamp`, `royale_ottoman_bench`, `royale_trophy_vitrine`, apliques y tapices |
| **Bar y Salón Social** | `x=16..31, z=38..52` | 240 | 22,9 % | 4 | 4 `royale_bar_backbar` (sustituye `bookshelf`), 2 `royale_bistro_table` (sustituye valla+alfombra), 2 `royale_bar_high_table`, `royale_blossom_tree`, `royale_grand_chandelier`, apliques y tapices |
| **Salón VIP Ruleta** | `x=33..44, z=44..52` | 108 | 33,3 % | 1 | 2 `royale_vip_standard`, `royale_medal_display`, `royale_grand_chandelier`, apliques y tapices |

---

## 3. Balance de Circulación y Accesibilidad (Fase I)

- **Grand Royale Palace:** `6.694` celdas transitables BFS (frente a `6.815` en BEFORE — variación de solo `-1,8 %` pese a añadir **+170 anclajes de mobiliario de lujo**), manteniendo pasillos principales de `4–6` bloques, pasillos secundarios `≥ 2` bloques, **100 % de asientos y mesas accesibles**, y holgura perimetral Fase 4 intacta (`19/20`, `17/20`, `22/26`, `25/26`).
- **Salon Royale:** `1.760` celdas transitables BFS (frente a `1.790` en BEFORE — variación de solo `-1,7 %` pese a añadir **+58 anclajes**), manteniendo una circulación boutique holgada y sin saturación.
- **Planos anotados:** Ver [palace_annotated_plan.png](evidence/v1.0.0-interior-expansion/plans/palace_annotated_plan.png) y [salon_annotated_plan.png](evidence/v1.0.0-interior-expansion/plans/salon_annotated_plan.png).
