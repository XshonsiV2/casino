# Rediseño de Distribución Arquitectónica · Cobble Royale V4.3

**Rama:** `engineering/v4.3-architectural-redesign` (sobre `87e6fe2` de `engineering/v4.3-worldgen`, sin fusionar en `main`)  
**Stack verificado:** Minecraft `1.21.1`, Java `21`, Fabric Loader `0.20.1`, Fabric API `0.116.18+1.21.1`, Cobblemon `1.8.4`, CobbleDollars Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`), GPU **NVIDIA GeForce RTX 5060**.  
**Generación natural por defecto:** Permanece desactivada (`v3NaturalGenerationEnabled = false`).

---

## 1. Visión arquitectónica y correspondencia con los bocetos

Ambos casinos fueron reconstruidos desde cero sobre una planta monumental unificada de doble altura, inspirada directamente en los dos bocetos arquitectónicos de referencia (planta simétrica de lujo para **Grand Royale Palace** y perspectiva isométrica de `48 × 56` para **Salon Royale**), eliminando el antiguo entrepiso oscuro y las mesas dispersas para lograr una estética de **establecimiento Pokémon de lujo neoclásico**:

- **Fachada monumental y pórtico de llegada:** Cuarzo liso, calcita y pilastras acanaladas sobre zócalo de pizarra profunda pulida, rematados por un **medallón frontal esculpido en forma de Poké Ball** con marco dorado y estandartes colgantes laterales.
- **Vestíbulo y recepción:** Alfombra carmesí continua hacia un mostrador curvo unificado (`royale_reception` + `cobbleroyale:casino_counter`), emblema Poké Ball incrustado en el suelo, autómata conserje, postes de fila y dos **salas de espera simétricas** (sofás enfrentados, sillones, mesas auxiliares, vitrinas, lámparas Art Déco y salidas de emergencia).
- **Plaza central con Poké Ball monumental:** Rotonda circular pavimentada en cuarzo, calcita y oro coronada por una **fuente escultórica 3D en forma de Poké Ball** con estanque iluminado, 4 jardineras diagonales con azaleas en flor, 4 columnas monumentales, bancos perimetrales y una **cúpula acristalada octogonal** superior que baña la plaza de luz natural.
- **Circulación continua en bucle:** Paseos amplios (`4–6` bloques) que rodean la plaza central y conectan mediante columnatas abiertas con arcos (nunca muros opacos) hacia todas las salas temáticas, la barra y las salidas de emergencia.
- **Barra en herradura y salón social:** Mostrador curvo `cobbleroyale:casino_counter` rodeado de taburetes sentables (`dealer_stool`), contrabarra iluminada con vitrinas, autómata barman, marquesina suspendida con cadenas y faroles colgantes y mesas bistró con sillas de terciopelo (`velvet_chair`).
- **Servicios traseros integrados:** Pasillo de servicio con salidas de emergencia, baños diferenciados, almacén, zona de personal y oficina administrativa (compactados en un núcleo de servicios en Salón Royale).

---

## 2. Distribución a escala de bloques y auditoría geométrica

| Edificio | Dimensiones (`X×Y×Z`) | Segmentos NBT | Bloques NBT | Voladizos fuera de `y=0` | Anclajes Grand | Mesas de juego (BE) | Celdas transitables (BFS) |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| **Grand Royale Palace** | `96×28×96` | `9` (`DataVersion 3955`) | `34.945` | `0` | **`197`** | **`28`** (`17/17` juegos) | `6.815` |
| **Salon Royale** | `48×23×56` | `4` (`DataVersion 3955`) | `10.304` | `0` | **`79`** | **`15`** (`8/8` juegos previos) | `1.790` |

### 2.1 Zonificación de Grand Royale Palace (`96 × 28 × 96`)
- **Centro-Sur (`z=10..24`):** Recepción unificada + Salas de Espera Oeste/Este + salidas de emergencia SO y SE.
- **Centro (`z=25..57`):** Plaza Circular con Fuente Poké Ball 3D (`(48, 1..10, 41)`) y cúpula acristalada (`y=16..26`).
- **Ala Oeste — 3 salas temáticas enmarcadas (`x=5..30`):**
  1. **Juegos rápidos (`z=26..42`, suelo ámbar/cobre):** `coin_flip`, `chuck_a_luck`, `fan_tan`, `andar_bahar` y `boule`.
  2. **Juegos de cartas (`z=44..60`, suelo zafiro/oro):** `blackjack`, `stud` (Caribbean Stud), `red_dog` y `hilo`.
  3. **Sala VIP de Póker (`z=62..78`, suelo esmeralda/oro):** `poker` (Texas Hold'em) y `omaha`.
- **Ala Este — 3 salas temáticas enmarcadas (`x=65..90`):**
  1. **Galería de Slots (`z=26..42`, suelo púrpura/oro):** **12 máquinas `slots`** en dos bancos espalda con espalda divididos por espina iluminada con lámparas Art Déco.
  2. **Juegos especiales (`z=44..60`, suelo cian/oro):** `mines`, `crash` y `limbo`, con sofá espectador.
  3. **Sala de Ruletas (`z=62..78`, suelo carmesí/oro):** `european_roulette` y `american_roulette`.
- **Centro-Norte (`z=58..78`):** Barra en herradura con `14` taburetes, `4` mesas bistró (4 sillas cada una) y `2` sofás lounge.
- **Espina trasera (`z=79..90`):** Baños H/M, pasillo de servicio con salidas Oeste y Este, almacén, zona de personal, oficina administrativa y bóveda VIP privada.

**Holgura verificada de asientos perimetrales de Fase 4 (Palace):**
- `fast/chuck-a-luck`: **`19 / 20`** libres (requiere `3`)
- `fast/fan-tan`: **`17 / 20`** libres (requiere `1`)
- `fast/boule`: **`22 / 26`** libres (requiere `2`)
- `specials/crash`: **`25 / 26`** libres (requiere `5`)

### 2.2 Zonificación de Salon Royale (`48 × 23 × 56`)
- **Frente (`z=8..16`):** Recepción + salida #1 (Oeste), alfombra carmesí central y Sala de Espera + salida #3 (Este).
- **Centro (`z=17..37`):** Plaza Circular con Fuente Poké Ball 3D (`(24, 1..7, 26)`), 4 columnas, 4 jardineras y cúpula acristalada (`y=11..22`).
- **Ala Oeste (`x=3..15`):** Salón de Cartas con `blackjack`, `andar_bahar`, `red_dog` y `hilo`.
- **Ala Este (`x=32..44`):** **8 máquinas `slots`** en dos bancos enfrentados con pasillo central + bahía rápida/especial con `coin_flip` y `mines`.
- **Franja trasera (`z=38..52`):** Núcleo compacto de baños/servicio (Oeste), **Barra en herradura y salón bistró** (Centro) y **Salón VIP de Ruleta Europea** + salida #2 (Este).

---

## 3. Evidencia visual en Minecraft 1.21.1 (RTX 5060) y refinamientos aplicados

La comparación directa de la primera pasada en la **RTX 5060** frente a los bocetos permitió detectar y corregir seis detalles visuales antes de la captura final:
1. Proporción de mesas bistró (`dark_oak_fence` + `white_carpet` frente a los antiguos bloques sólidos).
2. Silueta redondeada de la Poké Ball 3D central y medallones frontales (sin recorte de cornisa en Salón Royale).
3. Cúpula acristalada elevada sobre la cubierta exterior de Salón Royale.
4. Mostrador de recepción continuo en Palace y marquesina del bar colgada hacia el techo mediante cadenas con faroles colgantes.
5. Pilastras neoclásicas, zócalos de madera, apliques cálidos y montantes acristalados dorados cerrando el dintel sobre las puertas traseras.

### Planos y capturas RTX 5060 archivadas (`docs/evidence/v43-redesign/`)
- **Planos superiores a escala de bloques:** [palace_blueprint_topdown.png](evidence/v43-redesign/palace_blueprint_topdown.png) · [salon_blueprint_topdown.png](evidence/v43-redesign/salon_blueprint_topdown.png)
- **Grand Royale Palace — Exteriores y cortes arquitectónicos:** [palace_exterior_front.png](evidence/v43-redesign/palace_exterior_front.png) · [palace_exterior_isometric.png](evidence/v43-redesign/palace_exterior_isometric.png) · [palace_topdown_cutaway.png](evidence/v43-redesign/palace_topdown_cutaway.png) · [palace_isometric_cutaway.png](evidence/v43-redesign/palace_isometric_cutaway.png)
- **Grand Royale Palace — Interiores por zona:** [palace_interior_lobby_plaza.png](evidence/v43-redesign/palace_interior_lobby_plaza.png) · [palace_interior_plaza_fountain.png](evidence/v43-redesign/palace_interior_plaza_fountain.png) · [palace_interior_bar_lounge.png](evidence/v43-redesign/palace_interior_bar_lounge.png) · [palace_zone_poker_cards.png](evidence/v43-redesign/palace_zone_poker_cards.png) · [palace_zone_slots_roulette.png](evidence/v43-redesign/palace_zone_slots_roulette.png) · [palace_zone_roulette_hall.png](evidence/v43-redesign/palace_zone_roulette_hall.png) · [palace_zone_fast_games.png](evidence/v43-redesign/palace_zone_fast_games.png)
- **Salon Royale — Exteriores, interiores y cortes:** [salon_exterior_front.png](evidence/v43-redesign/salon_exterior_front.png) · [salon_exterior_isometric.png](evidence/v43-redesign/salon_exterior_isometric.png) · [salon_interior_entrance_plaza.png](evidence/v43-redesign/salon_interior_entrance_plaza.png) · [salon_interior_bar_vip.png](evidence/v43-redesign/salon_interior_bar_vip.png) · [salon_topdown_cutaway.png](evidence/v43-redesign/salon_topdown_cutaway.png) · [salon_isometric_cutaway.png](evidence/v43-redesign/salon_isometric_cutaway.png)
- **Generación natural Overworld (semilla `20260403`, RTX 5060):** [worldgen_client_qa_v43.json](evidence/v43-redesign/natural/worldgen_client_qa_v43.json) · [palace_natural_exterior.png](evidence/v43-redesign/natural/palace_natural_exterior.png) · [palace_natural_interior.png](evidence/v43-redesign/natural/palace_natural_interior.png) · [salon_natural_exterior.png](evidence/v43-redesign/natural/salon_natural_exterior.png) · [salon_natural_interior.png](evidence/v43-redesign/natural/salon_natural_interior.png)

---

## 4. Verificación integral (Java 21, copia aislada `/tmp/cobble-royale-p6-iso`)

| Validación | Resultado | Evidencia |
| --- | --- | --- |
| **JUnit completo** | **PASS (`490 / 490`)** | `0` fallos, `0` errores, `0` omitidas; 13 NBT SHA-256 verificados, `0` voladizos, `17/17` juegos Palace, `8/8` juegos Salón, `14/14` muebles |
| **GameTests · Beta 5.1 (`cqsHXSXe`)** | **PASS (`79 / 79`)** | Colocación Palace `85,26 ms` (`33,21 MB`), Salón `73,59 ms` (`10,59 MB`); rollback 100 % exacto; Overworld lab idéntico |
| **GameTests · Beta 6.1 (`NQdxKsW7`)** | **PASS (`79 / 79`)** | Colocación Palace `87,67 ms` (`32,40 MB`), Salón `75,64 ms` (`10,38 MB`); rollback 100 % exacto |
| **Generación natural RTX 5060** | **PASS** | Palace `-21264, 67, -13504` (`197/197` anclajes, `28/28` mesas BE) y Salón `1280, 66, 8368` (`79/79` anclajes, `15/15` mesas BE), jugables y persistentes tras reabrir |
| **`verifyReleaseJar`** | **PASS** | `cobble-royale-casino-4.2.0.jar`, SHA-256 `6cc27ba56aeed4bee989805bf5537e1b8f8ed47b398a43568193f48aa8fe2ba8`, clases `qa` excluidas |
