# Informe de Generación Natural y Motor de Estructuras · Cobble Royale V4.3 (Fase 6)

**Rama:** `engineering/v4.3-worldgen` (base `77a1d2a` de `engineering/v4.3-performance`)  
**Stack verificado:** Minecraft `1.21.1`, Java `21`, Fabric Loader `0.20.1`, Fabric API `0.116.18+1.21.1`, Cobblemon `1.8.4`, CobbleDollars Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`), GPU física **NVIDIA GeForce RTX 5060**.  
**Estado de generación natural por defecto:** **`v3NaturalGenerationEnabled = false`** (desactivada por defecto en `config/cobbleroyale.json`).

Documentos complementarios:
- [Auditoría del motor de estructuras (6A)](STRUCTURE_ENGINE_V43.md)
- [Colocación transaccional, snapshots, rollback y seguridad administrativa (6B–6D, 6I)](STRUCTURE_ROLLBACK_V43.md)
- [Benchmarks comparativos (6C, 6M)](STRUCTURE_BENCHMARK_V43.csv)
- [Matriz QA de Fase 6 (6A–6N)](WORLDGEN_QA_V43.csv)
- [Subgrafo Graphify de Fase 6](architecture/worldgen-v43-graph.json) · [Resumen de grafos](architecture/GRAPHIFY_SUMMARY.md)

---

## 1. Arquitectura de generación natural nativa en Minecraft 1.21.1 (6E)

La generación natural no usa `GrandStructurePlacer` ni muta el mundo desde eventos de carga de chunks. Se integró íntegramente con el pipeline nativo de estructuras de Minecraft 1.21.1 (`GrandWorldgen.register()` en `CobbleRoyale.onInitialize()`):

| Registro Vanilla 1.21.1 | Identificador | Clase Java | Rol |
| --- | --- | --- | --- |
| `BuiltInRegistries.STRUCTURE_TYPE` | `cobbleroyale:grand_casino` | `GrandCasinoStructure` | Evaluación determinista de huella completa, orientación y armado de piezas |
| `BuiltInRegistries.STRUCTURE_PIECE` | `cobbleroyale:grand_casino_segment` | `GrandCasinoStructurePiece` | Colocación por chunk recortada a `chunkBox`, despeje interior y cimentación acotada |
| `BuiltInRegistries.STRUCTURE_PLACEMENT` | `cobbleroyale:grand_casino_spread` | `GrandCasinoStructurePlacement` | Extiende `RandomSpreadStructurePlacement` (compatible con `/locate structure`), separación inter-casino y exclusión de sets |

Recursos de datapack empaquetados en `src/main/resources/data/cobbleroyale/` (verificados dentro de `cobble-royale-casino-4.2.0.jar`):
- `tags/worldgen/biome/has_structure/grand_casino.json` (`plains`, `sunflower_plains`, `meadow`, `savanna`, `cherry_grove`).
- `worldgen/structure/grand_royale_palace.json` y `worldgen/structure/salon_royale.json`.
- `worldgen/structure_set/grand_royale_palace.json` y `worldgen/structure_set/salon_royale.json`.

Puente de configuración en tiempo de ejecución: `GrandWorldgenRuntime` expone la instancia `volatile CasinoConfig` cargada en `SERVER_STARTING` (antes de generar los chunks de spawn), actualizada en `/casino admin reload` y restablecida en `SERVER_STOPPED`, junto con contadores de métricas de candidatos evaluados, aceptados, motivos de rechazo y piezas procesadas.

---

## 2. Determinismo y separación entre edificios (6F)

- **Perfiles por defecto conservados:**
  - `grand_royale_palace`: `spacing = 96` chunks, `separation = 64` chunks, sal `194017213`.
  - `salon_royale`: `spacing = 72` chunks, `separation = 48` chunks, sal `194017279`.
- **Resolución de colisiones inter-casino:** `GrandWorldgenPlanner.conflictsWithPriorityProfile(...)` garantiza separación mínima de **`minInterCasinoChunks = 24` chunks** (`384` bloques) entre ambos edificios en O(1) sin requerir estado global mutable: cuando un candidato de `salon_royale` cae a menos de `24` chunks del candidato determinista de `grand_royale_palace` en la celda adyacente, el Salón cede prioridad al Palace.
- **Verificación (`GrandWorldgenDeterminismAndConfigTest`):** Se comprobaron `12.500` candidatos cruzados con semillas iguales, semillas distintas, coordenadas positivas y negativas, distintos órdenes de consulta y reinicios: `0` solapamientos y `100 %` reproducibilidad de coordenadas y rotaciones (`rotationForChunk`).

---

## 3. Idoneidad del terreno de huella completa y compatibilidad con Cobblemon 1.8.4 (6G)

`GrandCasinoStructure.findGenerationPoint(...)` evalúa toda la huella del edificio antes de emitir piezas:

1. **Pre-comprobación rápida de bioma y 5 puntos interiores:** Rechaza de forma barata candidatos fuera de los biomas permitidos o de la banda de altitud `[minY=62, maxY=128]` muestreando únicamente coordenadas garantizadas dentro de `floorFootprint` (evitando falsos rechazos en las esquinas redondeadas del Palace).
2. **Restricción absoluta de agua (`0 %` agua):** Verifica `WORLD_SURFACE_WG == OCEAN_FLOOR_WG` en toda la huella y en el corredor de entrada. Cualquier presencia de ríos, lagos u océanos rechaza el emplazamiento (`footprint_water` / `entry_water`).
3. **Bioma y exclusión de biomas prohibidos:** Exige `>= 80 %` de columnas en biomas permitidos (`plains`, `sunflower_plains`, `meadow`, `savanna`, `cherry_grove`) y `0` muestras en biomas prohibidos (océanos, ríos, pantanos, montañas extremas, badlands, etc.).
4. **Pendiente, zócalo y recorte acotados (calibrados sobre Overworld 1.21.1 real):**
   - El límite base configurado es `DEFAULT_MAX_TERRAIN_SLOPE = 6` (con holgura proporcional controlada para el Palace de `96×96`), sujeto siempre a `MAX_PLINTH_DROP = 5` bloques y `MAX_TERRAIN_CUT = 5` bloques.
   - Se evalúan las 4 rotaciones cardinales deterministas para alinear la entrada con terreno nivelado y despejado (`3` bloques de acceso frontal). Para el Palace se prueban micro-desplazamientos deterministas de hasta `±16` bloques, manteniendo la estructura a `<= 7` chunks del chunk inicial (dentro del radio nativo de `8` chunks de `STRUCTURE_REFERENCES`).
   - Se verifica cimentación sólida (`>= 90 %` de columnas con soporte sólido bajo el zócalo mediante `NoiseColumn`), evitando cavidades superficiales y casinos flotantes.
5. **Calibración de exclusión frente a aldeas y estructuras de Cobblemon 1.8.4:**
   - Durante el laboratorio Overworld se descubrió que Cobblemon 1.8.4 registra sets globales de alta densidad (`cobblemon:ruins/avoid_trial_chambers` con `spacing = 15` y `cobblemon:fishing_boats` con `spacing = 16`). Excluir indiscriminadamente todo `cobblemon:*` a radio `10` provocó `100 %` de rechazos porque `ChunkGeneratorStructureState.hasStructureChunkInRange` no filtra por bioma.
   - La exclusión se calibró específicamente a los sets de superficie compatibles con los 5 biomas objetivo:
     - Vanilla: `minecraft:villages` (`r = 8`), `minecraft:pillager_outposts` (`r = 6`), `minecraft:ruined_portals` (`r = 4`).
     - Cobblemon 1.8.4: `cobblemon:ruins/gimmi_towers` (`r = 5`), `cobblemon:habitats/habitats` (`r = 4`), `cobblemon:ruins/avoid_villages` (`r = 4`).
   - **Limitación documentada:** `hasStructureChunkInRange` detecta únicamente sets de estructuras vanilla y Cobblemon 1.8.4 registrados en el `ChunkGeneratorStructureState`; no se ha probado compatibilidad con mods externos de generación de mundo/biomas (marcada como `NOT RUN` en `WORLDGEN_QA_V43.csv`).

---

## 4. Ciclo de vida de chunks y persistencia (6H)

- **Recorte estricto por chunk:** `GrandCasinoStructurePiece.postProcess(...)` aplica solo los bloques dentro de `chunkBox` (`StructurePlaceSettings.setBoundingBox(chunkBox)` y `Mirror.NONE`). Nunca accede a chunks vecinos, eliminando cargas recursivas, deadlocks y tickets permanentes.
- **Despeje interior y zócalo acotado:** Debido a que las 13 plantillas NBT tienen `0` bloques de aire y `0` voladizos fuera de `y=0`, cada pieza despeja estrictamente las columnas contenidas en `floorFootprint` y coloca un zócalo de `POLISHED_DEEPSLATE` limitado a un máximo de `6` bloques de profundidad únicamente donde el terreno natural cae bajo el suelo del edificio.
- **Multibloques entre chunks y persistencia NBT:** `GrandCasinoStructurePiece` serializa en `addAdditionalSaveData` el ID de edificio, índice de segmento, origen global, rotación y caja delimitadora. Las sesiones económicas jamás se crean durante `postProcess`: las mesas quedan pasivas hasta que un jugador interactúa con ellas tras completarse la generación de los chunks adyacentes.

---

## 5. Configuración y semántica operativa (6J)

`CasinoConfig` mantiene el esquema `6` con compatibilidad total hacia atrás:
- Si un `config/cobbleroyale.json` existente omite el bloque `"worldgen"`, se cargan los valores por defecto validados.
- Si define sobrescrituras parciales, se fusionan sobre los valores por defecto.
- `"v3NaturalGenerationEnabled"` permanece en **`false`** por defecto.
- **Qué aplica en caliente vs qué requiere chunks nuevos / reinicio:**
  - `/casino admin reload` actualiza en caliente el interruptor maestro, `palaceEnabled`, `salonEnabled`, restricciones de `allowedBiomes` (subconjunto de los 5 biomas base) y `allowedDimensions`, afectando **únicamente a chunks nuevos**. Nunca regenera ni sobrescribe chunks ya generados.
  - Ampliar `allowedBiomes` a biomas fuera de los 5 incluidos requiere sobrescribir el tag `#cobbleroyale:has_structure/grand_casino` en un datapack y reiniciar el servidor (limitación nativa del filtro de biomas por tag de Minecraft 1.21.1, marcada `PARTIAL`).

---

## 6. Laboratorio automatizado Overworld (6K)

El GameTest `GrandWorldgenAndRollbackGameTest.overworldNaturalWorldgenLabValidatesDeterminismRejectionAndMetrics` genera un servidor Overworld real de Minecraft 1.21.1 sobre 5 semillas fijas (`1.210` candidatos de cuadrícula):

- **Resultados idénticos en Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`):**
  - `seeds = 5`, `candidates = 1.210`, `eval_calls = 597`
  - **Aceptados:** `1` `grand_royale_palace` + `3` `salon_royale` (`4` sitios válidos)
  - **Rechazados (`593`):** `center_biome = 495`, `footprint_slope = 51`, `footprint_water = 30`, `forbidden_biome = 5`, `footprint_altitude = 5`, `spawn_distance = 2`, `biome_ratio = 1`, `entry_biome = 1`, `entry_water = 1`.
  - Coste medio de evaluación de candidato: `24,5 ms` (`Beta 5.1`) / `31,2 ms` (`Beta 6.1`) sobre `597` llamadas (`14,8 s` / `18,8 s` totales para barrer 5 semillas completas).

---

## 7. Validación real en cliente físico RTX 5060 (6L)

Ejecutado mediante `src/qa/java/com/xshonsi/cobbleroyale/qa/WorldgenQaClient.java` (`-PqaMode=worldgen`, `sourceSet qa` excluido del JAR de release) en un mundo desechable normal de Overworld (`seed = 20260403`, sin Prism Launcher, sin tocar mundos personales), sobre **NVIDIA GeForce RTX 5060/PCIe/SSE2** (`1900×1032`):

| Edificio generado naturalmente | Coordenadas origen | Rotación | Bioma | Piezas | Tiempo `/locate` | Anclajes íntegros | Mesas BE | Entrada libre | Sesión y asiento | Tras guardar y reabrir |
| --- | --- | --- | --- | ---: | ---: | ---: | ---: | --- | --- | --- |
| **Grand Royale Palace** | `-21264, 67, -13504` | `COUNTERCLOCKWISE_90` | `minecraft:savanna` | `9 / 9` | `21.783 ms` | **`180 / 180`** | `19 / 19` | `true` | `PASS` | **`180 / 180`** |
| **Salon Royale** | `1280, 66, 8368` | `CLOCKWISE_90` | `minecraft:savanna` | `4 / 4` | `2.279 ms` | **`69 / 69`** | `9 / 9` | `true` | `PASS` | **`69 / 69`** |

Métricas registradas durante la sesión real (`docs/evidence/v43-phase6/worldgen_client_qa_v43.json`):
- `936` candidatos evaluados, `7` aceptados, `929` rechazados (`center_biome=799`, `footprint_slope=71`, `footprint_water=39`, `forbidden_biome=8`, `footprint_altitude=5`, `entry_biome=3`, `entry_water=2`, `biome_ratio=1`, `spawn_distance=1`), `51` piezas procesadas.
- Ambas estructuras generaron zócalos limpios de `POLISHED_DEEPSLATE` sobre pendientes suaves de sabana sin flotación ni paredes enterradas; una aldea de sabana visible al fondo se mantuvo limpiamente separada y los Pokémon de Cobblemon continuaron apareciendo en el exterior sin incidencias.

### Evidencia visual archivada (`docs/evidence/v43-phase6/`)
- Palace exterior natural: [palace_natural_exterior.png](evidence/v43-phase6/palace_natural_exterior.png)
- Palace entrada frontal despejada: [palace_natural_entrance.png](evidence/v43-phase6/palace_natural_entrance.png)
- Palace interior con mesas y mobiliario: [palace_natural_interior.png](evidence/v43-phase6/palace_natural_interior.png)
- Palace mesa jugable en vivo (interfaz Tragaperras): [palace_natural_gameplay_ui.png](evidence/v43-phase6/palace_natural_gameplay_ui.png)
- Palace tras guardar, cerrar y reabrir mundo: [palace_natural_after_reopen.png](evidence/v43-phase6/palace_natural_after_reopen.png)
- Salon Royale exterior natural: [salon_natural_exterior.png](evidence/v43-phase6/salon_natural_exterior.png)
- Salon Royale interior: [salon_natural_interior.png](evidence/v43-phase6/salon_natural_interior.png)
- Salon Royale tras guardar, cerrar y reabrir mundo: [salon_natural_after_reopen.png](evidence/v43-phase6/salon_natural_after_reopen.png)

---

## 8. Benchmarks de estructuras y regresión final (6M, 6N)

Resumen comparativo completo en [STRUCTURE_BENCHMARK_V43.csv](STRUCTURE_BENCHMARK_V43.csv):

- **Colocación Salon Royale (`61.824` pos):** `283,1 ms → 111,44 ms` (`Beta 5.1`, **`-60,6 %`**) / `108,47 ms` (`Beta 6.1`, **`-61,7 %`**); asignaciones `35,0–35,9 MB → 16,28–16,44 MB` (**`-53,3 %`**); heap de snapshot `121 KB`.
- **Colocación Grand Royale Palace (`258.048` pos):** `365,6 ms → 104,21 ms` (`Beta 5.1`, **`-71,5 %`**) / `107,71 ms` (`Beta 6.1`, **`-70,5 %`**); asignaciones `95,5–96,4 MB → 43,57–44,73 MB` (**`-53,2 %`**); heap de snapshot `504 KB`.
- **Rollback real completo (`ServerLevel`):** Salon `95,48 ms` (`Beta 5.1`) / `108,43 ms` (`Beta 6.1`), Palace `93,86 ms` (`Beta 5.1`) / `88,67 ms` (`Beta 6.1`), con restauración exacta `100 %` de bloques, cofres NBT, fluidos, entidades y preservación de jugadores.

### Regresión final ejecutada en copia aislada (`/tmp/cobble-royale-p6-iso`, Java 21)

| Suite / Validación | Resultado | Detalle |
| --- | --- | --- |
| **JUnit completo** | **PASS (`490 / 490`)** | `0` fallos, `0` errores, `0` omitidas (`+12` tests de Fase 6) |
| **GameTests — CobbleDollars Beta 5.1 (`cqsHXSXe`)** | **PASS (`79 / 79`)** | `37,299 s` (`+6` GameTests de worldgen/rollback real) |
| **GameTests — CobbleDollars Beta 6.1 (`NQdxKsW7`)** | **PASS (`79 / 79`)** | `41,875 s`, conteos deterministas idénticos en Overworld lab |
| **`verifyReleaseJar`** | **PASS** | `cobble-royale-casino-4.2.0.jar`, SHA-256 `d8b3c7d7bac13dcba70b7f8fd2ea6d360c6303a51f91f732b86070917111e57d` (incluye los 5 JSON de worldgen y excluye `WorldgenQaClient` / `CobbleRoyaleQaClient`) |
