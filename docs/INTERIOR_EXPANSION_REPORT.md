# Casinomon Royale — Informe Ejecutivo de Expansión Interior y Mobiliario Premium (`v1.0.0`)

**Rama de entrega:** `design/v1.0.0-interior-expansion` (creada desde `release/v1.0.0`, commit base `6463c41`)  
**Versión comercial:** `1.0.0` (conservada sin incremento; artefacto oficial `dist/v1.0.0/` intacto)  
**Artefacto de pruebas:** `dist/testing/casinomon-royale-1.0.0-interior-expansion-test.jar`  
**SHA-256:** `5af2acdc2d7b565130f0ffec18ad725ff21f250aef08eb72b1a0d803400397f1`

---

## 1. Resumen Cuantitativo de la Expansión

| Indicador | Resultado real verificado |
|---|---:|
| **Nuevos modelos originales de mobiliario (C1–C10)** | **30** bloques multibloque/1×1 (`0` BlockEntities) |
| **Modelos de mobiliario existentes reutilizados** | **14 / 14** (`0` eliminados) |
| **Total de ensamblajes Grand registrados** | **61** (`17` juegos + `14` mobiliario original + `30` expansión) |
| **Texturas y gráficos nuevos** | **6** flipbooks animados `.png.mcmeta` (`32×128`), texturas base `32×32`, **8** placas `64×64`/`96×64` |
| **Duplicaciones con Cobblemon / COBBLEVERSE descartadas** | **18** categorías funcionales/decorativas (curación, PC, incubadoras, Pokédex, gacha, intercambio, criaturas vivas encerradas, bebidas consumibles, paywalls VIP, mesas falsas) |
| **Grand Royale Palace (`96×28×96`)** | `197 → 372` anclajes (`+191` piezas nuevas cubriendo `30/30` modelos, `153` reutilizadas, `28` juegos intactos) |
| **Salon Royale (`48×23×56`)** | `79 → 136` anclajes (`+60` piezas nuevas cubriendo `24/30` modelos boutique, `61` reutilizadas, `15` juegos intactos) |
| **Zonas vacías identificadas y transformadas** | **14** en Grand Royale Palace y **9** en Salon Royale (recepción, salas de espera, periferia de plaza, alas VIP, contrabarra del bar, bóveda VIP, pasillos, oficinas y paredes superiores) |
| **Fuentes editables entregadas** | **30** `.bbmodel` (en `art/grand_v3/blockbench/` y `docs/evidence/.../sources/blockbench/`) + `interior_expansion_catalog.blend` |

---

## 2. Preservación de Invariantes (Restricciones Absolutas)

- **Economía y Juegos intactos:** Cero cambios en los 17 motores de juego, RTP, probabilidades, Daily Quest, integración CobbleDollars, `minigameWagers` por defecto, saldos, estadísticas o diarios económicos.
- **Arquitectura exterior e identidad conservadas:** Fachadas exteriores, dimensiones (`96×28×96` y `48×23×56`), cúpulas acristaladas, fuentes Poké Ball centrales y todos los identificadores persistentes previos permanecen intactos.
- **Mundos existentes protegidos:** Las 13 plantillas NBT actualizadas (`DataVersion 3955`) se aplican únicamente a nuevas colocaciones y generaciones; no se sobrescribe ni migra destructivamente ningún casino ya existente en mundos de jugadores.

---

## 3. Control Visual Independiente (Fase M)

Durante la inspección crítica de las capturas reales AFTER en Minecraft 1.21.1 se detectaron y corrigieron **3 defectos reales**:
1. **Aplique/estandarte flotante sobre ventanas de cristal en la Bóveda VIP:** Se endureció `try_place_wall_decor()` en `tools/grand_v43_redesign.py` para exigir respaldo sólido opaco detrás de cada anclaje mural (`0` decoraciones sobre cristal o aire en ambos edificios).
2. **Asimetría de contrabarra en Palace y Salon:** Se sustituyeron las filas impares por una composición centrada con `royale_trophy_vitrine` detrás del barman flanqueada simétricamente por `royale_bar_backbar` (`3+3` en Palace, `2+2` en Salon), eliminando por completo las librerías vanilla.
3. **Postes con cuerda de terciopelo desconectados en el lobby del Palace:** Se reubicaron adyacentes (`x=37..40` y `x=56..59`) para formar cordones carmesí continuos flanqueando el acceso central.

---

## 4. Rendimiento y Pruebas de Regresión (Fases K y L)

### Rendimiento Real (`Ryzen 5 5600G + RTX 5060 8 GB`, `1900×1032`, `RD=12`)
- **Fabric estándar (BEFORE vs AFTER):** `palace_plaza_center` `290.64 → 278.59 FPS` (`-4.15%`, dentro del límite `≤5%`; 1% low `142.37 → 147.64` y p99 `5.15 → 5.09 ms` **mejoraron**); `palace_bar_wings` `1400.58 → 1744.24 FPS`; `salon_plaza_center` `316.46 → 390.48 FPS`. **BlockEntities activas:** `32 → 32` (`+0`).
- **Sodium 0.6.13 + Iris 1.8.8 (sin shaders):** `669.69` / `1837.88` / `744.06 FPS` (`p99 1.44–2.74 ms`, VRAM pico `1511 MiB`).
- **Sodium + Iris + ComplementaryUnbound r5.9.3 (con shaders):** `173.01` / `207.90` / `180.50 FPS` (`p99 6.75–7.20 ms`, VRAM pico `1840 MiB`).

### Suite de Regresión en Copia Aislada con Java 21
- **JUnit:** **533 / 533 PASS** (`0` fallos, `0` errores, `0` omitidas; supera referencia `≥528`).
- **GameTests (CobbleDollars Beta 5.1):** **87 / 87 PASS** (supera referencia `≥85`).
- **GameTests (CobbleDollars Beta 6.1 `NQdxKsW7`):** **87 / 87 PASS** (supera referencia `≥85`).
- **`verifyReleaseJar`:** **PASS** (verifica los 44 muebles, modelos, blockstates, loot tables, recetas únicas y traducciones EN/ES_ES/ES_MX).

---

## 5. Limitaciones y Transparencia Operativa

- **Herramientas MCP no conectadas:** Los servidores MCP de Blockbench, Blender y Serena no estaban disponibles en esta sesión. En su lugar se usaron **Blender 5.3.0 CLI**, generadores Python reproducibles con exportación `.bbmodel` nativa y **Graphify CLI**, declarándolo explícitamente.
- **Compatibilidad de Loom con Sodium 0.8.13 / Iris 1.8.14:** Los JARs del perfil COBBLEVERSE 1.0.0 requieren Loom `1.16.3`, mientras que este repositorio fija Loom `1.13.6`. El benchmark de Sodium+Iris y Shaders se realizó con `sodium-fabric-0.6.13+mc1.21.1.jar`, `iris-fabric-1.8.8+mc1.21.1.jar` y `ComplementaryUnbound_r5.9.3.zip` para no alterar las dependencias de compilación del proyecto.
- **Fallos conocidos bloqueantes:** Ninguno (`0`).

---

## 6. Índice de Documentación y Evidencias

- Galería interactiva HTML: `docs/evidence/v1.0.0-interior-expansion/index.html`
- Auditoría espacial: `docs/INTERIOR_SPATIAL_AUDIT.md`
- Auditoría Cobblemon / COBBLEVERSE: `docs/COBBLEMON_COBBLEVERSE_OVERLAP_AUDIT.md`
- Catálogo de diseño: `docs/FURNITURE_DESIGN_CATALOG.md`
- Registro técnico CSV (44 muebles): `docs/FURNITURE_MODEL_REGISTRY.csv`
- Distribución Palace: `docs/PALACE_INTERIOR_LAYOUT.md`
- Distribución Salon: `docs/SALON_INTERIOR_LAYOUT.md`
- Informe de rendimiento: `docs/INTERIOR_PERFORMANCE_REPORT.md`
- Matriz QA CSV: `docs/INTERIOR_QA_MATRIX.csv`
