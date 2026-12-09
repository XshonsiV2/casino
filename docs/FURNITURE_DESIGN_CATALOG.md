# Dirección Artística y Catálogo de Mobiliario Original — Casinomon Royale (Interior Expansion)

**Rama:** `design/v1.0.0-interior-expansion` (sobre `release/v1.0.0` `6463c41`)  
**Filosofía:** Arquitectura y mobiliario de casino de lujo neoclásico y Art Déco diseñado específicamente para el universo Cobblemon, sin duplicar mecánicas ni contenido de Cobblemon/COBBLEVERSE y manteniendo **0 BlockEntities y 0 tickers** en todo el mobiliario decorativo.

---

## 1. Dirección Artística (Fase B)

### 1.1 Paleta Oficial de Materiales
| Material | Hex base | Uso principal | Resolución / Acabado |
| --- | --- | --- | --- |
| **Nogal oscuro / Ébano** (`walnut`, `ebony`, `mahogany_rich`) | `#3D2318`, `#1C1922`, `#562A1F` | Estructuras, marcos, patas torneadas, respaldos, bar y estanterías | 16×16 / 32×32 veta fina pixel art |
| **Oro envejecido y Latón** (`gold_filigree`, `brass`, `brass_dark`, `copper`) | `#E5BF5E`, `#BA9458`, `#7F5E38`, `#B06C4C` | Molduras, pies metálicos, candelabros, postes, coronas, filigranas | Satinado direccional sin saturación plana |
| **Mármol marfil y Pizarra** (`marble`, `league_ceramic`, `obsidian`) | `#EFE6D8`, `#CFC7B9`, `#1E2028` | Encimeras, pedestales, columnas, fuentes, zócalos | Veteado Carrara suave y piedra pulida |
| **Terciopelo granate** (`crimson_velvet`, `oxblood`) | `#881C2E`, `#5A1120` | Sofás lounge, sillones, bancos, alfombras, cuerdas de terciopelo, tapices | Trama textil con sombras capitoné |
| **Tapizado violeta real** (`royal_violet`, `plum_velvet`) | `#5B2D82`, `#3A1B56` | Zonas VIP, banquetas semicirculares, tapices VIP, expositores de medallas | Contraste noble con oro y mármol |
| **Cristal ahumado y vitrina** (`glass`, `smoked_glass`) | `#9AC2BE`, `#49435E` | Vitrinas de trofeos, separadores, puertas de reloj | Cutout limpio sin z-fighting ni cruces |
| **Iluminación cálida y cristales** (`amber`, `opal`, `crystal_astral_glow`, `crystal_flame_glow`, `crystal_tide_glow`, `crystal_nature_glow`, `fountain_water_glow`) | `#FFD57A`, `#F6E8C6`, `#B57BFF`, `#FF7A38`, `#56D4FF`, `#5BE07A` | Arañas, apliques, lámparas elementales, esculturas, agua luminosa | Flipbook `.png.mcmeta` suave e interpolado (0 CPU Java, 0 red) |
| **Vegetación ornamental** (`blossom_pink`, `foliage_emerald`, `foliage_deep`) | `#E87CA6`, `#387D42`, `#23542C` | Árboles interiores de cerezo, jardineras con asiento, separadores vegetales | Textura orgánica en capas pixel art |

### 1.2 Reglas de Composición Interior
1. **Jerarquía de escalas (Grande / Mediano / Pequeño):** Cada sala combina piezas ancla (mesas funcionales, sofás VIP, arañas de cristal, árboles interiores), piezas medias (sillones, vitrinas, esculturas, paneles de medallas, estanterías) y acentos (apliques murales, tapices, mesas auxiliares, postes con cuerdas).
2. **Circulación protegida:** Pasillos principales ≥ 3 bloques, pasillos secundarios ≥ 2 bloques, 100 % de sillas y mesas accesibles por BFS y holgura perimetral Fase 4 intacta.
3. **Nada de cajas genéricas con bordes dorados:** Cada mueble tiene silueta propia (brazos moldeados, patas torneadas, copas, arcos, escalonamientos, siluetas elementales orgánicas en vóxeles).
4. **Claridad funcional:** Ninguna pieza decorativa imita una mesa de juego funcional ni finge menús de economía, comercio, curación, almacenamiento o misiones.

---

## 2. Resumen de Inventario: Existente Reutilizado vs Nuevo

- **Reutilizado intacto:** 14 familias Grand V3 (`royale_reception`, `royale_settee`, `royale_screen`, `royale_column`, `royale_chandelier`, `royale_floor_lamp`, `royale_vitrine`, `royale_carpet`, `royale_automaton_grand`, `royale_table_perch`, `royale_sign_royale`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`) + 6 bloques individuales (`velvet_chair`, `high_back_chair`, `dealer_stool`, `art_deco_lamp`, `casino_counter`, `royale_automaton`).
- **Nuevas piezas originales añadidas:** **30 bloques `GrandFurnitureBlock`** (0 BlockEntities, 0 tickers), distribuidos en las 10 familias C1–C10.

---

## 3. Catálogo Detallado de las 30 Nuevas Piezas (Fase C)

| # | Familia | ID (`cobbleroyale:*`) | Nombre ES | Dim (`X×Z×Y`) | Asientos | Luz | Capa | Animación `.mcmeta` | Función real y uso previsto |
|---:|---|---|---|---:|---:|---:|---|---|---|
| 1 | C1 Lounge | `royale_lounge_armchair` | Sillón Ejecutivo Royale | `1×1×2` | 1 | 0 | solid | No | Asiento individual de respaldo alto para lounges y zonas VIP |
| 2 | C1 Lounge | `royale_loveseat` | Sofá Royale de Dos Plazas | `2×2×2` | 2 | 0 | solid | No | Sofá compacto de 2 plazas para Salon Royale y rincones del Palace |
| 3 | C1 Lounge | `royale_ottoman_bench` | Banco Tapizado Royale | `2×1×1` | 2 | 0 | solid | No | Banco bajo de doble cara para galería, plaza y pasillos sin tapar vistas |
| 4 | C1 Lounge | `royale_coffee_table` | Mesa Baja de Salón Royale | `2×1×1` | 0 | 0 | solid | No | Sustituye slabs vanilla en lounges; nogal, mármol, bandeja ornamental |
| 5 | C1 Lounge | `royale_bistro_table` | Mesa Circular Bistró Royale | `1×1×1` | 0 | 8 | solid | No | Sustituye valla+alfombra vanilla en bar y lounges; lámpara central cálida |
| 6 | C2 Recepción | `royale_velvet_stanchion` | Poste con Cuerda de Terciopelo | `1×1×2` | 0 | 0 | solid | No | Sustituye gold_block+end_rod en colas de recepción y accesos VIP |
| 7 | C2 Recepción | `royale_zone_directory` | Directorio de Zonas Royale | `2×1×3` | 0 | 10 | solid | No | Panel arquitectónico estático con mapa/zonas del casino en vestíbulo |
| 8 | C2 Recepción | `royale_lectern_welcome` | Atril de Bienvenida Royale | `1×1×2` | 0 | 6 | solid | No | Atril ceremonial de nogal y oro en accesos de salones y recepción |
| 9 | C3 VIP | `royale_vip_booth` | Sofá Semicircular VIP | `3×2×2` | 3 | 0 | solid | No | Banqueta curva violeta/granate para rincones VIP de Póker, Ruleta y Bóveda |
| 10 | C3 VIP | `royale_vip_table` | Mesa Privada VIP de Conversación | `2×2×1` | 0 | 10 | solid | No | Mesa octogonal social con escudo Royale y farol central (no es mesa de juego) |
| 11 | C3 VIP | `royale_vip_standard` | Estandarte de Pie Royale | `1×1×3` | 0 | 0 | solid | No | Estandarte vertical sobre pedestal de mármol y asta dorada para portales VIP |
| 12 | C4 Expositores | `royale_trophy_vitrine` | Vitrina Vertical de Trofeo | `1×1×3` | 0 | 10 | cutout | No | Vitrina vertical acristalada con Copa Royale dorada iluminada |
| 13 | C4 Expositores | `royale_trophy_shelf` | Estantería de Trofeos Royale | `2×1×3` | 0 | 6 | solid | No | Estantería arqueada con copas, libros y minerales (sustituye librerías vanilla) |
| 14 | C4 Expositores | `royale_medal_display` | Panel Ornamental de Medallas | `2×1×2` | 0 | 0 | solid | No | Expositor mural/pedestal con 3 medallas ficticias originales Casinomon |
| 15 | C5 Esculturas | `royale_sculpture_flame` | Escultura Elemental: Llama | `1×1×2` | 0 | 12 | solid | Sí (brillo suave) | Escultura abstracta de llama espiral sobre pedestal de mármol y latón |
| 16 | C5 Esculturas | `royale_sculpture_tide` | Escultura Elemental: Marea | `1×1×2` | 0 | 10 | solid | Sí (brillo suave) | Escultura abstracta de ola cristalina para galerías y plaza |
| 17 | C5 Esculturas | `royale_sculpture_astral` | Escultura Elemental: Energía Astral | `1×1×2` | 0 | 12 | solid | Sí (brillo suave) | Prisma amatista abstracto en astrolabio de latón (sustituye incubadora) |
| 18 | C5 Esculturas | `royale_sculpture_nature` | Escultura Elemental: Naturaleza | `1×1×2` | 0 | 8 | solid | Sí (brillo suave) | Espira foliar abstracta en esmeralda y oro sobre mármol |
| 19 | C6 Vegetación | `royale_blossom_tree` | Árbol Ornamental de Interior | `1×1×3` | 0 | 6 | solid | No | Cerezo ornamental en jardinera iluminada de mármol y oro |
| 20 | C6 Vegetación | `royale_planter_bench` | Jardinera con Asiento Integrado | `2×1×2` | 2 | 0 | solid | No | Banco de terciopelo integrado en jardinera de mármol y flores |
| 21 | C6 Vegetación | `royale_planter_divider` | Separador Vegetal Ornamental | `2×1×2` | 0 | 0 | solid | No | Jardinera de nogal con celosía de latón y enredaderas en flor |
| 22 | C7 Iluminación | `royale_grand_chandelier` | Gran Araña de Cristal Royale | `3×3×3` | 0 | 15 | solid | Sí (destello cálido) | Araña monumental de múltiples niveles de latón y cristal ámbar |
| 23 | C7 Iluminación | `royale_wall_sconce` | Aplique Mural Royale | `1×1×2` | 0 | 13 | solid | No | Farol de pared en ménsula dorada para vestir muros altos |
| 24 | C7 Iluminación | `royale_elemental_lamp` | Columna Luminosa Elemental | `1×1×3` | 0 | 14 | solid | Sí (destello cálido) | Farol obelisco de nogal, latón y corona cristalina con banderín |
| 25 | C8 Bar | `royale_bar_backbar` | Estantería Posterior de Bar | `2×1×3` | 0 | 11 | solid | No | Contrabarra iluminada con botellas cristalinas decorativas (sin consumibles) |
| 26 | C8 Bar | `royale_bar_high_table` | Mesa Alta de Bar Royale | `1×1×2` | 0 | 0 | solid | No | Mesa alta de cóctel con reposapiés dorado, bandeja y copas ornamentales |
| 27 | C9 Arquitectura | `royale_wall_banner` | Tapiz Mural Royale | `1×1×2` | 0 | 0 | solid | No | Tapiz mural carmesí/violeta con insignia dorada para paredes altas |
| 28 | C9 Arquitectura | `royale_accent_fountain` | Fuente Ornamental de Salón | `2×2×2` | 0 | 10 | solid | Sí (agua luminosa) | Fuente escalonada de mármol, oro y cristal para salones (mantiene fuente central intacta) |
| 29 | C10 Exclusivo | `royale_grand_clock` | Reloj Monumental Royale | `1×1×3` | 0 | 8 | cutout | No | Reloj de péndulo Art Déco con esfera iluminada e insignia Casinomon |
| 30 | C10 Exclusivo | `royale_crown_monument` | Monumento de la Corona Royale | `2×2×3` | 0 | 14 | solid | Sí (destello cálido) | Pieza insignia de Casinomon Royale: corona dorada y cápsula ceremonial abstracta |
