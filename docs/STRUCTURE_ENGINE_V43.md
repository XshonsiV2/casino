# Auditoría del Motor de Estructuras · Cobble Royale V4.3 (Fase 6A)

Este documento resume la auditoría exhaustiva de las estructuras Grand (`grand_royale_palace` y `salon_royale`), sus 13 plantillas NBT, sus 249 anclajes históricos, sus 31 ensamblajes Grand, la distribución de los 17 juegos, los 14 muebles, las plazas exteriores introducidas en la Fase 4 y la compatibilidad de rotaciones y simetrías sobre Minecraft 1.21.1.

## 1. Inventario verificado del catálogo y plantillas NBT

Las 13 plantillas en `src/main/resources/data/cobbleroyale/structure/` fueron auditadas directamente contra `GrandStructureCatalog` y `GrandAssemblyCatalog`:

| Estructura | Dimensiones (`X×Y×Z`) | Volumen (posiciones) | Segmentos NBT (`32×Y×32` max) | Bloques en NBT | Bloques `minecraft:air` en NBT | Columnas de suelo `y=0` | Bloques de agua internos | Anclajes totales | Mesas de juego | Anclajes de mobiliario |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `grand_royale_palace` | `96×28×96` | `258.048` | `9` (`seg_0_0`..`seg_2_2`) | `49.868` | `0` | `8.740` | `16` (fuentes frontales) | `180` | `19` (17/17 juegos) | `161` (14/14 tipos) |
| `salon_royale` | `48×23×56` | `61.824` | `4` (`seg_0_0`..`seg_1_1`) | `16.277` | `0` | `2.530` | `0` | `69` | `9` (8 juegos) | `60` (14/14 tipos) |
| **Total** | — | **319.872** | **13** (`DataVersion 3955`) | **66.145** | **0** | **11.270** | **16** | **249** | **28** | **221** |

Hallazgos estructurales clave verificados en el catálogo actual:

1. **Coincidencia exacta de volúmenes históricos:** `grand_royale_palace` mantiene exactamente `258.048` posiciones (`96×28×96`) y `salon_royale` exactamente `61.824` posiciones (`48×23×56`), ambos por debajo del techo administrativo por defecto `GrandStructurePlacer.DEFAULT_MAX_VOLUME = 300.000`.
2. **Plantillas sin aire (`0` bloques `minecraft:air`):** Ninguna de las 13 plantillas NBT almacena aire para el interior del edificio. En consecuencia, tanto la colocación administrativa (`GrandStructurePlacer`) como la generación natural (`GrandCasinoStructurePiece`) deben despejar el interior del edificio antes de colocar los segmentos.
3. **Ausencia de voladizos fuera de la huella `y=0`:** En ambos edificios todas las columnas que contienen bloques en `y > 0` pertenecen estrictamente al conjunto de columnas con suelo en `y=0` (`0` columnas en voladizo fuera de las `8.740` del Palace y las `2.530` del Salón). Esto permitió implementar despeje y cimentación perimetral estrictamente acotados a `floorFootprint` en worldgen sin generar cajas rectangulares artificiales ni arrasar terreno exterior a las esquinas redondeadas.
4. **Entidades preempaquetadas en NBT:** `0` entidades guardadas dentro de las plantillas NBT; todos los asientos se instancian dinámicamente bajo demanda al sentarse un jugador (`SeatEntity` / `MinigameBlockEntity.mount()`).
5. **Integridad de manifiestos:** Los 31 manifiestos de ensamblajes Grand en `src/main/resources/data/cobbleroyale/grand_v3/manifests/` coinciden al 100 % en partes, raíces, facings y bloques registrados con los 249 anclajes de ambos edificios.

## 2. Cobertura de los 17 juegos, 14 muebles y accesibilidad

### 2.1 Distribución de juegos

- **Grand Royale Palace (`19` mesas, cobertura completa `17/17` juegos):**
  - **5 clásicos:** Blackjack, Ruleta europea, Ruleta americana, Texas Hold'em y Tragaperras (con mesas adicionales para los juegos de mayor afluencia).
  - **12 Grand V3:** Omaha, Caribbean Stud, Hi-Lo, Red Dog, Boule, Chuck-a-Luck, Fan-Tan, Crash, Mines, Limbo, Coin Flip y Andar Bahar.
- **Salon Royale (`9` mesas, `8` juegos de salón íntimo):** Blackjack, Ruleta europea, Texas Hold'em, Tragaperras, Hi-Lo, Red Dog, Boule y Coin Flip, junto con los `14/14` tipos de mobiliario Grand (`60` anclajes de mobiliario).

### 2.2 Accesibilidad peatonal (BFS), entradas y salidas

- **Grand Royale Palace:** Entrada frontal centrada en el plano `z=0` (`[48, 1, 0]` en coordenadas locales sin rotar). La búsqueda BFS desde la entrada alcanza `19/19` mesas de juego sin bloqueos de colisión.
- **Salon Royale:** Entrada frontal centrada en `z=0` (`[24, 1, 0]` local). La búsqueda BFS desde la entrada alcanza `9/9` mesas de juego sin obstrucciones.
- **Verificación en cliente real (Fase 6L):** En mundo natural Overworld con rotaciones reales (`COUNTERCLOCKWISE_90` para Palace y `CLOCKWISE_90` para Salón), el frente de entrada quedó completamente despejado (`entrance_clear = true`), con `164` colisiones raíz no vacías en Palace (`180/180` anclajes íntegros, `19/19` BlockEntities de juego) y `65` colisiones raíz no vacías en Salón (`69/69` anclajes íntegros, `9/9` BlockEntities de juego).

### 2.3 Inspección específica de las plazas exteriores de Fase 4

La Fase 4 resolvió el desbordamiento de asientos en cuatro juegos Grand asignando las plazas adicionales en el perímetro exterior libre del multibloque rotado (`MinigameBlockEntity.mount()`). La auditoría en el Palace confirmó holgura abundante alrededor de las cuatro mesas:

| Juego (Fase 4) | Capacidad total | Plazas en manifiesto | Plazas exteriores necesarias | Posiciones perimetrales libres en Palace | Estado |
| --- | ---: | ---: | ---: | ---: | --- |
| **Boule** | 6 | 4 | 2 | `18 / 22` libres | **PASS** |
| **Chuck-a-Luck** | 4 | 1 | 3 | `15 / 16` libres | **PASS** |
| **Fan-Tan** | 4 | 3 | 1 | `13 / 16` libres | **PASS** |
| **Crash** | 6 | 1 | 5 | `21 / 22` libres | **PASS** |

No se detectó ningún conflicto de asiento (`0` fallos de holgura en manifiestos ni en perímetro).

## 3. Fronteras de segmentos, chunks y multibloques

El análisis geométrico identificó los multibloques que cruzan fronteras internas de plantilla (`32×32`) y fronteras de chunk (`16×16`):

- **Grand Royale Palace:** `4` multibloques cruzan fronteras de segmento `32×32` (`european_roulette`, `fan_tan` y `2` alfombras) y `13` cruzan fronteras de chunk `16×16`.
- **Salon Royale:** `3` multibloques cruzan fronteras de segmento `32×32` (`blackjack`, `hilo` y `royale_automaton_grand`) y `6` cruzan fronteras de chunk `16×16`.

Consecuencia para el motor:
- Durante **colocación administrativa** (`GrandStructurePlacer`), los bloques de segmentos se escriben con `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SUPPRESS_DROPS` y la eliminación previa usa `AbstractGrandMultiblock.runWhileClearing(...)`, evitando que la colocación parcial de una parte destruya la raíz ubicada en el segmento vecino.
- Durante **generación natural** (`GrandCasinoStructurePiece`), cada pieza aplica únicamente los bloques contenidos en el `BoundingBox` del chunk en construcción (`chunkBox`), sin acceder nunca a chunks vecinos. Cada parte del multibloque almacena su posición/offset relativo a la raíz en el bloque NBT; cuando los chunks adyacentes completan su `postProcess`, el multibloque completo queda íntegro y funcional sin necesidad de cargas recursivas (verificado en Fase 6H y 6L con `180/180` y `69/69` anclajes intactos en chunks naturales).

## 4. Compatibilidad de rotaciones y política de simetría (`Mirror`)

- **Rotaciones (`Rotation.NONE`, `CLOCKWISE_90`, `CLOCKWISE_180`, `COUNTERCLOCKWISE_90`):** Se comprobaron los **31 ensamblajes Grand** frente a las 4 rotaciones cardinales de Minecraft (`GrandAssemblySpec` + `BlockState.rotate(rotation)`): **`0` desajustes** de facing, offsets de partes, cajas de colisión ni asientos.
- **Espejado (`Mirror`):** Los multibloques asimétricos (mesas con offsets no simétricos y orientaciones acopladas a manifiestos) **no son invariantes bajo `Mirror.LEFT_RIGHT` ni `Mirror.FRONT_BACK`**. Por ello, tanto `GrandStructurePlacer` como `GrandCasinoStructure` y `GrandCasinoStructurePiece` imponen estrictamente `Mirror.NONE` en todo el ciclo de vida.

## 5. Sin rediseño estético

Se preservaron intactos todos los modelos 3D, texturas, distribución arquitectónica y los 17 juegos y 14 muebles de ambos casinos.
