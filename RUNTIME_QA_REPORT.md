# COBBLE ROYALE GRAND V3.2 — RUNTIME QA & PRODUCTION REPORT

- **Rama de trabajo:** `fix/grand-v3.2-runtime-qa` (creada desde `integration/grand-v3.1` sin sobrescribir ramas anteriores)
- **Artefacto compilado:** `cobble-royale-casino-0.1.0-alpha.jar` (`3.0 MB`)
- **SHA-256 verificado:** `1766e983573e53f887d2067891193ecf0bc4b3a03fe1b8b4af82c94002014392`
- **Entorno real verificado:** Minecraft Java Edition `1.21.1` · Fabric Loader `0.20.1` · Fabric API `0.116.18+1.21.1` · Java `21.0.13.1` · Cobblemon `1.8.4+1.21.1` · CobbleDollars `2.0.0+Beta-5.1+1.21.1` · AMD Radeon (`radeonsi`, OpenGL 4.6)

---

## 1. Matriz de estado honesta (`PASS / FIXED / FAIL / NOT RUN / PARTIAL`)

| Área / Requisito | Estado | Evidencia verificable |
|---|---|---|
| Arranque real de cliente Minecraft 1.21.1 (`runQaClient`, 60 mods) | **PASS** | `0` advertencias ni errores de `cobbleroyale` en `logs/latest.log`; 35 montajes cargados y renderizados en GPU real. |
| Problema del propietario: Crash — animación del multiplicador ascendente y progreso | **FIXED** | Telemetría confirmada a 10 Hz (`EVENT_FLIGHT_TICK`) sin incrementar `revision` (cero carreras con `Stop`), gráfico autoescalable logarítmico 100 % sincronizado entre insignia, curva y pie, y cohete 3D elevado sobre la torre verificado en vivo (`08_crash_ui_live_ascent.png`, `09_crash_ui_live_ejected.png`, `10_crash_3d_rocket_live_flight.png`). |
| Problema del propietario: CobbleDollars en juegos clásicos vs. puntos gratuitos en 12 minijuegos | **FIXED** | Refresco deduplicado cada 20 ticks en `LOBBY` + actualización instantánea tras pago en `TableSession`; etiquetas explícitas `Saldo · CD` / `Balance · CD` en los 5 clásicos y cápsula `Puntos gratis` / `Free points` con tooltip explicativo en los 12 minijuegos Grand V3. Verificado en vivo con saldo real `5K` CobbleDollars (`11_classic_slots_cobbledollars_ui.png`). |
| Problema del propietario: animaciones e interfaces equivalentes en los 17 juegos | **FIXED** | Reescritura completa de los 58 grupos animados en `GrandAssemblyRenderer` (25 tapas + gemas en `Mines` con privacidad estricta de minas, `Limbo`, `Fan-Tan`, `Chuck-a-Luck`, `Coin Flip`, 7 mesas de cartas y ruletas); etiqueta abreviada `Comunitarias`/`Community` en Omaha; `VerifyGrandVisualPose` (336 sectores) + `VerifyGrandLayout` (336 configuraciones) `PASS`. |
| Advertencia real de blockstate en arranque (`royale_table_perch#part=unused`) | **FIXED** | Detectada al inspeccionar el log real de Minecraft 1.21.1; añadidas variantes `part=unused` en `generate_grand_v3.py` y `royale_table_perch.json` logrando `0` avisos de carga del mod. |
| Fallo base heredado de GameTest (`corruptNbtBoundsAreSanitizedOnLoad`) | **FIXED** | Acotación explícita de `visualPhase` a `[0..2]` al cargar NBT en `CasinoBlockEntity`. |
| Calidad 3D, texturas, materiales y crítica artística independiente (31 montajes) | **FIXED / PASS** | 26 texturas 16×16 + 4 carteles esmaltados 96×32 rehechos; 31 montajes esculpidos conservando contratos exactos (`797` piezas estáticas, `58` grupos animados, `175` piezas móviles, `88.499` quads). Crítica independiente (`INDEPENDENT_ART_CRITIQUE_V3.2.md`): Ronda 1 `7.4/10` (`NEEDS_POLISH`, 15 hallazgos geométricos/UV) → Ronda 2 **`8.6/10` (`PASS`)**, `0` Z-fighting coplanar, `0` flotaciones estructurales. |
| Recetas de crafteo en Supervivencia para los 14 muebles Grand V3 | **FIXED / PASS** | 14 recetas únicas y equilibradas en `data/cobbleroyale/recipe/royale_*.json`, validadas por `GrandFurnitureRecipesTest` y `verifyReleaseJar`. |
| Colocación en vivo de edificios NBT (`salon_royale` y `grand_royale_palace`) | **PASS** | `salon_royale` (`48×56×23`, 4 segmentos, 69 anclajes) colocado en `344 ms`; `grand_royale_palace` (`96×96×28`, 9 segmentos, 180 anclajes) colocado en `281 ms`. Exteriores e interiores verificados en vivo (`12..15_*.png`). |
| Batería JUnit (`./gradlew test`) | **PASS** | **261 / 261** pruebas aprobadas en **44** suites (`0` fallos, `0` errores, `0` omitidas). |
| Fabric GameTests en servidor real (`./gradlew runGameTest`) | **PASS** | **30 / 30** aprobados en `4.016 s` (**33 / 33** con `-PcasinoBenchmark=true` en `5.840 s`), incluyendo multijugador (`e2e_poker_mp`, `harden_disconnect_poker`, `harden_double_seat`) y privacidad de `Mines`. |
| Benchmarks controlados (Cliente GPU + Servidor dedicado) | **PASS** | Cliente: `268.6 FPS` (35 montajes juntos), `557.9 FPS` (`salon_royale`), `404.5 FPS` (`grand_royale_palace`). Servidor: `20.00 TPS`, `p95 = 0.1189 ms` con `250` mesas (`0` GC) y `p95 = 2.8448 ms` con `12` mesas + `12` jugadores activos. |
| Empaquetado final y limpieza del JAR (`verifyReleaseJar`) | **PASS** | `cobble-royale-casino-0.1.0-alpha.jar` verificado con `0` archivos `.blend`, `.bbmodel`, `gametest/`, `qa/` o renders incluidos. |
| Compatibilidad de código con Sodium / Iris (`GrandAssemblyRenderer` + `BlockRenderLayerMap`) | **PASS** | Usa `Sheets.cutoutBlockSheet()` y `ModelBlockRenderer.renderModel(...)` estándar sin mutaciones OpenGL directas ni shaders propios. |
| Prueba en vivo dentro de Minecraft con JARs de Sodium 0.6 + Iris 1.8 instalados | **NOT RUN** | Los JARs de Sodium e Iris no forman parte del repositorio ni de la caché Gradle local; no se descargaron mods externos no autorizados. Incluido como chequeo rápido en `MANUAL_QA_V3.2.md`. |
| Generación natural de estructuras (`v3NaturalGenerationEnabled`) | **NOT RUN** | Desactivada por defecto (`false`) por diseño de seguridad; arquitectura `GrandWorldgenPlanner` preservada sin cambios de riesgo. |

---

## 2. Causa raíz y solución de cada problema reportado por el propietario

### 2.1 Crash: multiplicador ascendente y progreso visual
- **Causa raíz detectada en V3.1:**
  1. `CrashHandler` sólo emitía paquetes al cambiar de fase (`start`, `stop`, `crash`), nunca durante el vuelo; el cliente quedaba congelado en `1.00x` hasta terminar la ronda.
  2. El gráfico en `GrandTableScreen` usaba una escala fija de `1x..60x`, haciendo que los vuelos habituales (`1.0x..3.0x`) quedaran aplastados en los 4 píxeles inferiores del cuadro.
  3. Durante la interpolación entre ticks, la curva usaba `confirmedElapsedTicks` en lugar de los ticks correspondientes a `displayAlt`, creando un pequeño tramo plano al final de la punta y una diferencia momentánea entre la insignia y el pie.
  4. `GrandAssemblyRenderer` solo animaba un subconjunto de piezas y no desplazaba el cohete logarítmicamente a lo largo de toda la torre.
- **Solución implementada y verificada:**
  - `MinigameHandler.onTelemetryTick` + `CrashHandler` + `MinigameSession.publishTelemetry` emiten cada 2 ticks (10 Hz) `GrandVisualState.EVENT_FLIGHT_TICK` con `current_altitude_basis` y `elapsed_ticks` **sin incrementar `revision`** (garantizando que pulsar `Stop`/`Eject` nunca sufra rechazo por carrera de revisión) y **sin exponer jamás `crash_tick`** antes del choque.
  - `GrandTableScreen.drawCrashGraph` aplica autoescala dinámica vertical logarítmica (`1x`, `1.5x`, `2x`, `3x`, `5x`, `10x`, `20x`, `60x`), rellena el área bajo la curva, dibuja línea punteada verde al confirmar eyección manual y sincroniza 1:1 insignia, punta de la curva y pie (`Flight altitude: 1.55 · Tick: 12` = `x1.55`).
  - `GrandVisualPose.rocketTravelVoxels()` eleva suavemente el cohete 3D por la guía vertical de la torre y retrae la pasarela umbilical (`10_crash_3d_rocket_live_flight.png`).
  - Regresiones cubiertas por `CrashTest`, `GrandV32RuntimeRegressionTest`, `CasinoGrandV3GameTest` y captura en vivo en Minecraft 1.21.1.

### 2.2 CobbleDollars vs. puntos gratuitos de sesión (auditoría económica completa)
- **Estado arquitectónico verificado:**
  - **5 juegos clásicos (compactos + Grand V3):** `slots` / `slots_grand`, `blackjack` / `blackjack_grand`, `poker` / `poker_grand`, `european_roulette` / `european_roulette_grand` / `european_roulette_grand_v3`, `american_roulette` / `american_roulette_grand` / `american_roulette_grand_v3` → conectados directamente a **CobbleDollars** reales mediante `CasinoBlockEntity → TableSession → CasinoEconomy → CobbleDollarsProvider` (con opción de modo Práctica).
  - **12 minijuegos Grand V3:** `coin_flip_grand`, `hilo_grand`, `chuck_a_luck_grand`, `red_dog_grand`, `fan_tan_grand`, `andar_bahar_grand`, `boule_grand`, `stud_grand`, `mines_grand`, `limbo_grand`, `crash_grand`, `omaha_grand` → aislados intencionalmente en **puntos gratuitos de sesión (`0..10.000`)** mediante `MinigameBlockEntity → MinigameSession` (no comprables, no transferibles, no canjeables, sin tocar `CasinoEconomy` ni `CasinoJournal`).
- **Correcciones aplicadas en V3.2:**
  1. `TableSession` ahora refresca el saldo de CobbleDollars cada 20 ticks en `LOBBY` (deduplicado: solo envía snapshot si el saldo cambió externamente, p. ej. por comandos o ventas Cobblemon) y notifica de inmediato al liquidar un premio.
  2. Los 5 juegos clásicos muestran explícitamente `Saldo · CD` (`es_es`/`es_mx`) / `Balance · CD` (`en_us`) junto al indicador `Real $` / `Práctica`.
  3. Los 12 minijuegos Grand V3 muestran en la cabecera una cápsula dorada `Puntos gratis` / `Free points` con tooltip explicativo aclarando que son puntos gratuitos de sesión independientes de CobbleDollars.
- **Decisión abierta para el propietario:** Se preservó el aislamiento estricto de los 12 minijuegos Grand V3 conforme al contrato `V3_CONTRACT.md` y a las reglas del proyecto. Si en una versión futura (V3.3+) deseas habilitar apuestas opcionales en CobbleDollars para alguno de los 12 minijuegos Grand V3 mediante configuración del servidor, se requiere autorización explícita del propietario para modificar el contrato económico.

### 2.3 Otros juegos, renderizado 3D y calidad artesanal
- **`GrandAssemblyRenderer`**: cobertura completa de los **17 juegos y 58 grupos animados** (`Mines` con 25 tapas articuladas + `revealed_gem` sin filtrar minas ocultas, `Limbo` con puntero astronómico luminoso, `Fan-Tan` con cuentas visibles, `Chuck-a-Luck` con jaula rotatoria sobre eje con muñones, `Coin Flip` con moneda sobre husillo vertical, 7 mesas de cartas y ruletas con numerales orientados correctamente hacia los asientos del jugador).
- **Auditoría artística independiente (`INDEPENDENT_ART_CRITIQUE_V3.2.md`)**:
  - Ronda 1 detectó 15 defectos reales (entre ellos Z-fighting en `royale_vitrine` a `Y=27`, mano separada de la bandeja en `royale_automaton_grand`, moneda flotando en `coin_flip`, jaula sin eje en `chuck_a_luck`, collares desconectados en `royale_chandelier`, globo/anillos flotantes en `limbo`, numerales invertidos 180° en ruletas/boule, carretes en blanco en `slots` y 2 JSON huérfanos en `limbo_grand/motion/pointer/`).
  - Todos los hallazgos fueron corregidos en el generador reproducible (`tools/generate_grand_v3.py`, `tools/grand_v3_geometry.py`), re-renderizados en Blender Cycles 5.3.0 y aprobados en Ronda 2 con **`8.6/10` (`PASS`)**, **`0` Z-fighting** y **`0` defectos de flotación**.

---

## 3. Resumen de rendimiento medido

Detalle completo en [PERFORMANCE_BENCHMARK_V3.2.md](art/runtime_qa/grand_v3.2/10_performance/PERFORMANCE_BENCHMARK_V3.2.md).

- **Cliente GPU real (AMD Radeon Renoir iGPU, 1280×720, 60 mods):**
  - Mundo plano vacío: **1,445.9 FPS** (`p95 = 1.00 ms`)
  - Galería abierta con los **35 montajes Grand V3.2** simultáneos en pantalla (`21` BEs): **268.6 FPS** (`p95 = 5.61 ms`, `p99 = 6.56 ms`)
  - **Salón Royale** (`48×56×23`, `30` BEs): **557.9 FPS** (`p95 = 3.08 ms`, `p99 = 4.32 ms`)
  - **Grand Royale Palace** (`96×96×28`, `35` BEs): **404.5 FPS** (`p95 = 4.54 ms`, `p99 = 5.83 ms`)
- **Servidor dedicado headless (`-PcasinoBenchmark=true runGameTest`):**
  - `128` mesas inactivas vs. línea base: delta `< 0.01 ms/tick`, **20.00 TPS**, `0` GC
  - `12` mesas + `12` jugadores activos simultáneos: `p50 = 0.7742 ms`, `p95 = 2.8448 ms`, **20.00 TPS**
  - Escalado hasta `250` mesas cargadas: `p50 = 0.0971 ms`, `p95 = 0.1189 ms`, **20.00 TPS**, `0` GC

---

## 4. Auditoría de archivos y seguridad del paquete

- **JAR de distribución (`build/libs/cobble-royale-casino-0.1.0-alpha.jar`)**:
  - Verificado con `./gradlew verifyReleaseJar` + inspección `jar tf`: **0** archivos de `gametest/`, `qa/`, `.blend`, `.bbmodel`, ni capturas/renders.
  - Harness de QA en vivo (`src/qa/`) estrictamente aislado detrás de `-PenableQaClient=true` para reproducibilidad en desarrollo sin contaminar compilaciones de distribución.
- **No modificado por política:** `mod_version` se mantiene en `0.1.0-alpha`, no se tocó ningún mundo personal del propietario, no se fusionó en `main`, no se realizó `force push` y no se publicó en Modrinth ni CurseForge.
