# Traspaso V4.3

La [auditoría de dificultad y economía](ECONOMY_DIFFICULTY.md) documenta los pagos vigentes, los controles de financiación y la comparativa posterior a la certificación histórica.

## Lanzamiento oficial · Casinomon Royale `1.0.0` (`release/v1.0.0`)

- **Base:** Rebranding comercial oficial sobre la punta certificada `f7ba8cf` de `release/v4.3` sin cambios de arquitectura, modelos, mecánicas, probabilidades ni economía.
- **Identidad y versión:** `Casinomon Royale` **`1.0.0`** (`casinomon-royale-1.0.0.jar`, `id="cobbleroyale"` preservado para compatibilidad 100 % con mundos, saldos, estadísticas, diarios `CROYALE2`, `config/cobbleroyale.json` y comandos `/casino`; nombres `Grand Royale Palace` y `Salon Royale` preservados).
- **Verificación (`Java 21`, copia aislada):** **522 / 522 JUnit PASS** (`66` suites), **82 / 82 GameTests Beta 5.1 PASS** (`27,89 s`), **82 / 82 GameTests Beta 6.1 PASS** (`27,99 s`), **`verifyReleaseJar` PASS** y reproducibilidad bit a bit confirmada en 2 compilaciones limpias independientes (`3.070.216` bytes, SHA-256 `929dcfa794c6c1cc2ce2a1f61b5afde082adacf770d61696124a2b8dda60f98c`, `dist/v1.0.0/casinomon-royale-1.0.0.jar`).
- **Documentos oficiales 1.0.0:** [Certificación 1.0.0](RELEASE_CERTIFICATION_V1.0.0.md) · [Instalación 1.0.0](INSTALLATION_V1.0.0.md) · [Notas 1.0.0](../RELEASE_NOTES_V1.0.0.md) · [Modrinth](release/MODRINTH.md) · [CurseForge](release/CURSEFORGE.md)

## Fase 8 · certificación final de lanzamiento `4.3.0` (`STABLE READY`)

- **Rama:** `release/v4.3` sobre la base auditada `725027e8ccf108a247088dc544fe9f0dba864a89` (`design/v4.3-art-overhaul`).
- **Commit de código certificado:** `41be6ac` (precedido por `6e31ac6` para `AUDIT-01..04` y `10d4892` para P0/P2/P3 + crash/migration labs).
- **Auditoría obligatoria (`6e31ac6`):**
  - **AUDIT-01:** Versión `4.3.0` unificada en `gradle.properties`, `fabric.mod.json`, artefacto `cobble-royale-casino-4.3.0.jar`, `verifyReleaseJar`, log de arranque (`CobbleRoyale.modVersion()`) y prueba automática de versión + escaneo bytecode común/servidor (`ReleaseMetadataAndVersionTest`: `126` clases comunes/servidor con `0` referencias cliente).
  - **AUDIT-02:** `CasinoConfig` distingue `minigameWagers` ausente (aplica defaults adaptados a límites), `{}` explícito (respeta práctica) y `null`/malformados (fail-closed) (`CasinoConfigTest`).
  - **AUDIT-03:** `fabric.mod.json` restringe `cobbledollars` a `>=2.0.0 <3.0.0`; `CobbleDollarsAdapter` valida versión (`Beta-5.1+`, `Beta-6.x`, `2.x`) y contrato ABI fail-closed (`Availability.PROVIDER_INCOMPATIBLE`, `CobbleDollarsCompatibilityTest`).
  - **AUDIT-04:** HUD económico autoritativo de 10 estados, `0` restos de `"Free points"` en las `435` claves EN/ES_ES/ES_MX y aislamiento estricto de saldos privados respecto a espectadores (`EconomicHudAndPrivacyTest`, `TranslationParityTest`).
- **Auditoría profunda de economía, 17 motores, privacidad y recuperación (`10d4892`, `41be6ac`):**
  - Corregidos **2 P0** (NPE/evasión de forfeit al desmontar `Shift` en `Hi-Lo`/`Mines`/`Red Dog` financiados; exploit de reembolso total al abandonar Blackjack durante `DOUBLE`/`SPLIT`), **4 P1** (`ConcurrentModificationException` en `CasinoEconomy.close()` + REV-01 tri-estado `PlayerCheckpoint` + REV-02 confirmación real `STRICT` + REV-03 guarda FIFO en `journal.snapshot()`), **3 P2** (multiplicador `payout_permille` en Crash financiado, adaptación `defaultMinigameWagersForJson()` a cotas personalizadas, retención en `reservations` hasta cancelar) y **6 P3** (carrera `BusyException`, efecto choque Crash, invariante carta oculta Blackjack en `GrandVisualState`, recorte de badges largos, `crash.result` en `SHOWING` y validación `Beta-N[.M[.P]]`/rechazo `Alpha`).
  - **Recuperación física (`SIGKILL`):** `PhysicalCrashRecoveryCertificationTest` + `CasinoProcessRecoveryTest` + `CasinoJournalStorageFaultTest` (`26/26 PASS`).
  - **Migración real V4.2→V4.3:** `RealV42MigrationCertificationTest` (`5/5 PASS`, preserva config `{}`, `CROYALE1` → `CROYALE2`, `.dat` witness, NBT e IDs).
  - **Congelación Fase 7:** `1.338/1.338` recursos verificados por SHA-256 contra `725027e8cc` (`0` discrepancias).
- **Verificación integral final (`41be6ac`, Java 21, copia aislada):**
  - **JUnit:** **522 / 522 PASS** (`66` suites, `0` fallos).
  - **GameTests Beta 5.1 (`cqsHXSXe`):** **82 / 82 PASS**.
  - **GameTests Beta 6.1 (`NQdxKsW7`):** **82 / 82 PASS** (`28,63 s`).
  - **Cliente físico RTX 5060 (Minecraft 1.21.1 Fabric, sin Prism Launcher):** `art_showcase` **`207,4 FPS`** promedio / **`87,2 FPS`** 1% low (`1.867` frames, 23 capturas) + `full_playthrough` **`17/17` juegos en vivo con CobbleDollars (`0` defectos)** + persistencia tras reinicio (`balance=9441`, `witness_operation=30`).
  - **Benchmarks servidor (20 mesas activas):** `INSTANT` `p50=1,20 ms` / `p95=4,06 ms` / `p99=43,93 ms` / TPS `20,00`; `STRICT` `p50=1,29 ms` / `p95=16,42 ms` / `p99=48,47 ms` / TPS `20,00`.
  - **Artefacto final reproducible (`verifyReleaseJar` PASS en 2 compilaciones limpias independientes):**
    - Ruta de distribución: `dist/v4.3.0/cobble-royale-casino-4.3.0.jar`
    - Tamaño: **`3.068.894` bytes** (`2,93 MiB`)
    - SHA-256: **`e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d`**
- **Documentos y grafo final:** [Certificación](RELEASE_CERTIFICATION_V43.md) · [Auditoría final](FINAL_CODE_AUDIT_V43.md) · [Cobertura](FINAL_AUDIT_COVERAGE_V43.csv) · [Matriz QA](FINAL_QA_MATRIX_V43.csv) · [Migración](MIGRATION_V43.md) · [Compatibilidad](COMPATIBILITY_V43.md) · [Limitaciones](KNOWN_ISSUES_V43.md) · [Instalación](INSTALLATION_V43.md) · [Changelog](../CHANGELOG_V43.md) · [Notas de lanzamiento](../RELEASE_NOTES_V43.md) · [Subgrafo final](architecture/release-v43-graph.json)

## Fase 7 · rediseño visual AAA y dirección de arte Pokémon

- **Rama:** `design/v4.3-art-overhaul` sobre `3581f65` (punta congelada de `engineering/v4.3-architectural-redesign`).
- **7A · arquitectura congelada:** `0` cambios en las 13 plantillas NBT de `Grand Royale Palace` (`96×28×96`, `197` anclajes, `28` mesas) y `Salon Royale` (`48×23×56`, `79` anclajes, `15` mesas), y `0` cambios en los 31 manifiestos Grand (`src/main/resources/data/cobbleroyale/grand_v3/manifests/`).
- **7B · auditoría BEFORE en RTX 5060 (`f8e297c`):** Capturada galería base de 23 capturas reales (`docs/evidence/v43-phase7/before/`) con línea base GPU `203,1 FPS` promedio (`4,92 ms`, `p99 11,69 ms`, `85,6 FPS` 1 % low) e identificados defectos de paleta gris-turquesa, duplicidad del botón `"Take a seat"`, bajo contraste en Limbo y estética pastel de mobiliario.
- **7C–7D · sistema de diseño UI y atlas 2D (`a737809`):** Paleta maestra Art Déco Pokémon Luxury (`RoyalePalette`, `GameTheme`, `RoyaleChrome`, `RoyaleButton`, `CardRenderer`, `CasinoTableScreen`, `GrandLayout`, `GrandTableScreen`), eliminación del botón duplicado en cabecera, coloración semántica de acciones, nuevos atlas 2D (`cards.png` dorso carmesí Poké Ball, `marquee.png` Pokédex Royale, `slot_symbols.png`, `felt_*.png`, `instruments.png`, `baize.png`, `terminal_icons.png`) y títulos bilingües EN/ES para los 17 juegos.
- **7E–7H · 31 modelos Grand, 14 familias de mobiliario, 5 compactos y Blender Cycles (`c2ee664`):** Renovados los 17 juegos Grand con identidad Pokémon diferenciada (incluyendo Ruleta Europea Poké Ball vs Ruleta Americana Ultra Ball, Pokédex Royale Slots, Reactor Psíquico Limbo, Simulador Celestial Crash y Bóveda Cristalina Mines), las 14 familias de mobiliario (divanes carmesí-oro, alfombras Poké Ball, vitrinas con Poké/Ultra/Master Ball, columnas mármol-oro, arañas doradas, lámparas Art Déco) y los 5 bloques compactos. Exportados **31 `.bbmodel`** editables (`art/grand_v3/blockbench/`) y verificado el catálogo en **Blender 5.3.0 Cycles** (`docs/evidence/v43-phase7/blender_catalog_v43.png`).
- **7I–7K · animaciones, VFX elementales y sonido original (`5152a17`):** Curvas amortiguadas sin asignaciones por frame (`easeOutBackDamped`, `anticipationArc`, dados escalonados en Chuck-a-Luck, rebote de bola en Ruleta/Boule, arco en Coin Flip, balanceo acotado en Crash), partículas elementales acotadas solo en transiciones activas (`0` spam en reposo) y **15 pistas `.ogg` originales sintetizadas** con `ffmpeg/libvorbis` + subtítulos EN/ES (`ArtOverhaulPhase7Test`).
- **7L–7N · revisión RTX 5060, crítica independiente, refinamiento e integración CobbleDollars en las 12 mesas Grand:** Corregida sobrescritura de atlas 2D, contraste de Limbo `×2.00`, huecos de carta en terciopelo oscuro con filigrana dorada y limpieza de tutorial toast. Habilitados **CobbleDollars por defecto en las 12 mesas Grand** (`CasinoConfig.DEFAULT_MINIGAME_WAGERS`: `100 CD` en 11 juegos y `1.000 CD` en Omaha) y eliminado por completo el distintivo/texto `Free points` de `GrandTableScreen`/`GrandPresentationAdapter` (sustituido por píldora dorada `Balance: X CD` con icono de moneda en cabecera y `Wager: Y CD` en pie). Capturadas 23 vistas AFTER (`215,2 FPS` avg, `4,65 ms`, `p99 11,31 ms`, `88,4 FPS` 1 % low), 11 láminas comparativas BEFORE/AFTER (`docs/evidence/v43-phase7/comparisons/`) y 17 capturas de recorrido en vivo de **Grand Royale Palace** y **Salon Royale** (`docs/evidence/v43-phase7/venues/`).
- **7O · regresión final verificada (Java 21, copia aislada):** **496 / 496 JUnit** (60 suites, 0 fallos), **79 / 79 GameTests Beta 5.1 (`cqsHXSXe`, 27,68 s)**, **79 / 79 GameTests Beta 6.1 (`NQdxKsW7`, 28,12 s)** y **`verifyReleaseJar` PASS** (`cobble-royale-casino-4.2.0.jar`, SHA-256 `3892ae71ae3cce2f63d65bd551cb14e2413a347133be5a08be126cb29d398634`, sin clases `qa`).
- **Documentos y grafo:** [Dirección de arte](ART_DIRECTION_V43.md) · [UI/UX](UI_UX_V43_REPORT.md) · [Modelos 3D](MODEL_OVERHAUL_V43.md) · [Animación y VFX](ANIMATION_V43_REPORT.md) · [Sonido](SOUND_DESIGN_V43.md) · [Matriz QA](ART_QA_MATRIX_V43.csv) · [Rendimiento arte](ART_PERFORMANCE_V43.csv) · [Subgrafo](architecture/art-overhaul-v43-graph.json) · [Resumen grafo](architecture/GRAPHIFY_SUMMARY.md)

## Fase 6 · worldgen, motor de estructuras y seguridad transaccional

- **Rama:** `engineering/v4.3-worldgen` sobre `77a1d2a` (`engineering/v4.3-performance`).
- **6A · auditoría de estructuras:** Verificadas las 13 plantillas NBT (`DataVersion 3955`, `0` bloques `air`, `0` voladizos fuera de `y=0`), `258.048` posiciones del Palace (`180` anclajes, `19` mesas cubriendo `17/17` juegos, `161` muebles) y `61.824` del Salón (`69` anclajes, `9` mesas, `60` muebles). Plazas exteriores de Fase 4 verificadas con holgura (`Boule 18/22`, `Chuck-a-Luck 15/16`, `Fan-Tan 13/16`, `Crash 21/22`), `0` desajustes en los `31` ensamblajes × `4` rotaciones y `Mirror.NONE` impuesto en todo el motor. [Motor de estructuras](STRUCTURE_ENGINE_V43.md)
- **6B–6D, 6I · transaccionalidad, snapshots, rollback y administración (`482c3fa`):**
  - Reproducido por inyección de fallos y corregido el defecto de `verifyAnchor()` que escapaba sin invocar `rollbackAndFail()`. Ciclo completo `INSPECT → VALIDATE → PREPARE → SNAPSHOT → PLACE/REMOVE → VERIFY → COMMIT / ROLLBACK` con clasificación explícita `PlacementOutcome`, preservación de evidencia (`PlacementIncident` + snapshots retenidos) y marcador asesor conservador `cobbleroyale_structure_inflight.json` (sin sobrescritura automática tras caída dura).
  - `CompactVolumeSnapshot` (`short[]` con paleta `IdentityHashMap` y NBT disperso) + vía rápida `LevelChunkSection.hasOnlyAir()` redujeron colocación real en `ServerLevel` de `365,6 → 104,21 ms` en Palace (`-71,5 %`, asignaciones `-53,2 %`, heap snapshot `504 KB`) y de `283,1 → 111,44 ms` en Salón (`-60,6 %`, asignaciones `-53,3 %`, heap snapshot `121 KB`).
  - Corregido falso negativo de `Level.setBlock() == false` en bloques sin cambio y eliminación de drops/duplicación en contenedores durante despeje/rollback (`61.824/61.824` y `258.048/258.048` restaurados con cofres NBT, fluidos, entidades y preservación de jugadores).
  - Aislamiento de confirmaciones no jugador mediante `ConfirmationActor` (consola/RCON/bloques de comandos por dimensión, posición y permiso incluso a nivel 2), bloqueo estricto ante sesiones activas o liquidaciones económicas pendientes y nuevos subcomandos `/casino admin structure remove` y `/casino admin structure status`. [Rollback y seguridad](STRUCTURE_ROLLBACK_V43.md)
- **6E–6K · generación natural 1.21.1 (`31f4993`):** Integración nativa (`GrandCasinoStructure`, `GrandCasinoStructurePiece`, `GrandCasinoStructurePlacement`, `GrandWorldgen`, `GrandWorldgenRuntime` y 5 datapack JSONs). Permanece **desactivada por defecto** (`v3NaturalGenerationEnabled = false`), con `CasinoConfig.WorldgenSettings` retrocompatible (esquema 6), separación determinista inter-casino (`minInterCasinoChunks = 24`, Salón cede ante Palace), exclusión calibrada de aldeas y sets de superficie de Cobblemon 1.8.4, validación de huella completa (`0 %` agua, `>= 80 %` bioma, `>= 90 %` soporte sólido, zócalo/corte `<= 5`) y `postProcess` recortado estrictamente al chunk sin cargas recursivas.
- **6L · cliente físico RTX 5060 (`93a311d`):** Verificados Palace (`-21264, 67, -13504`, `180/180` anclajes) y Salón (`1280, 66, 8368`, `69/69` anclajes) generados naturalmente en Overworld (`seed 20260403`, sin Prism Launcher), mesas y asientos funcionales en vivo, persistencia intacta tras guardar/cerrar/reabrir y 8 capturas archivadas en `docs/evidence/v43-phase6/`.
- **6M–6N · regresión final verificada (Java 21, copia aislada):** **490 / 490 JUnit**, **79 / 79 GameTests Beta 5.1 (`cqsHXSXe`, 37,3 s)**, **79 / 79 GameTests Beta 6.1 (`NQdxKsW7`, 41,9 s)** y **`verifyReleaseJar` PASS** (`cobble-royale-casino-4.2.0.jar`, SHA-256 `d8b3c7d7bac13dcba70b7f8fd2ea6d360c6303a51f91f732b86070917111e57d`, clases `qa` excluidas).
- **Documentos y grafo:** [Informe worldgen](WORLDGEN_V43_REPORT.md) · [Motor](STRUCTURE_ENGINE_V43.md) · [Rollback](STRUCTURE_ROLLBACK_V43.md) · [Benchmarks](STRUCTURE_BENCHMARK_V43.csv) · [Matriz QA](WORLDGEN_QA_V43.csv) · [Subgrafo](architecture/worldgen-v43-graph.json) · [Resumen grafo](architecture/GRAPHIFY_SUMMARY.md) · [Administración](ADMIN_V42.md)

## Revisión de CobbleDollars en los 17 juegos

- **Base** `b428ace47882a7627d0fd697c5c05e2a8f23a222`. Pasaron los recorridos financiados de los cinco clásicos y los doce Grand con CobbleDollars Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`). Las entradas Grand se habilitan por juego en `minigameWagers`. La prueba de configuración cubre las doce claves juntas y su desactivación en práctica. [Matriz de juegos](GAME_TEST_MATRIX_V43.csv) · [Configuración](ADMIN_V42.md)
- **Hold’em 1v1.** Se añadió una prueba de financiación parcial. Verifica que el servidor vuelva al lobby sin repartir cartas, devuelva la entrada al jugador que alcanzó a financiar y persista el saldo devuelto junto con su testigo económico.
- **Aislamiento de GameTests.** Una configuración de Omaha deliberadamente inválida mostró que el plazo externo del fixture podía impedir la limpieza y provocar un segundo fallo en Mines. Se reservó tiempo para restaurar la configuración y retirar los jugadores y la mesa. Al repetir la prueba controlada, falló únicamente la configuración intencional de Omaha. Las ejecuciones normales pasaron **73/73 GameTests por perfil**, **478/478 JUnit** y `verifyReleaseJar`.

## Fase 5 · rendimiento

- **5A · referencia.** Código de fase 4 en `2321166b4659fd07811170d01dac95e61bc951ad`. El laboratorio acelerado ejecutó por separado las seis escalas inactivas y las seis activas en cada modo económico. En la primera ejecución combinada, Blackjack financiado agotó el plazo. Los 72 GameTests de Beta 5.1 pasaron sin la carga sintética. El perfil JFR inicial señaló las uniones de formas al arrancar y el envío de vértices del renderizador Grand.
- **5B · servidor y geometría.** El coste inactivo de la referencia quedó por debajo de 1 ms de p99 para las seis escalas. Se conservó la planificación de ticks. Al cargar los 31 manifiestos, la mediana del tiempo bajó de 529,55 a 138,98 ms y la memoria asignada por catálogo de 711,3 a 174,7 MB. La prueba compara colisión y selección de las 797 partes en las cuatro orientaciones.
- **5C · economía.** Con 20 mesas activas, la referencia dio p95/p99 de 4,36/16,13 ms en `INSTANT` y 40,64/101,51 ms en `STRICT`. El laboratorio fuerza un guardado general cada 20 ticks únicamente en `STRICT`. Se conservaron el guardado y las garantías de durabilidad.
- **5D · renderizado.** En Fabric a 1920 × 1080, `drawFaces` encabezó el peso muestreado de asignaciones Grand en la referencia. Tras reutilizar las transformaciones quedó fuera de las 12 entradas superiores. Las métricas de GPU y de cola de frames variaron según la escena.
- **5E · animaciones.** El renderer Grand usa el último evento visual y el reloj de ticks por separado. Se verificaron la galería con estados de animación sintéticos, el ascenso y la salida manual del Crash y doce ciclos de interfaz en el cliente real. La galería sintética no representa 17 rondas concurrentes.
- **5F · memoria.** Las dos pasadas Fabric tienen pico RSS aproximado de 4,0 GiB. Pasaron dos recargas de recursos y el cierre y apertura de un mundo desechable. [Memoria](MEMORY_V43_REPORT.md)
- **5G · red.** Dos clientes reales ocuparon asientos simultáneos de Ruleta europea, coincidieron en el resultado y volvieron como espectadores tras reconectar. Se capturaron tiempos de tick y contadores TCP de loopback. [Dedicado](benchmarks/v43/performance/dedicated-loopback.json)
- **5H · IA.** El evaluador compartido reduce asignaciones por decisión de Omaha de 420.504 a 5.784 B. El p99 de 20 decisiones seriales bajó de 5,61 a 2,94 ms. Coincidió con el evaluador precedente en todo el espacio de manos de cinco cartas. [CSV](benchmarks/v43/performance/ai-network-fixtures.csv)
- **5I · perfiles físicos.** RTX 5060 confirmada por Minecraft y nueve escenas a 1920 × 1080 en Fabric, Sodium, Sodium + Iris sin shaders y Sodium + Iris con Complementary Reimagined r5.9.3. [Cliente](CLIENT_RENDERING_V43.md)
- **5J–K · carga y estructuras.** La escala activa llegó a 100 jugadores simulados. El rollback aislado restauró las 61.824 posiciones del Salón y las 258.048 del Palace. Las dos estructuras se colocaron también en mundos reales desechables. [Servidor](SERVER_BENCHMARK_V43.md)
  - La sesión dedicada extendida completó doce rondas con dos clientes en 3 min 18 s simultáneos y reconexión verificada. [Sesión extendida](benchmarks/v43/performance/dedicated-soak.json)
- **5L · metas.** En la última serie de 20 mesas activas, el p99 fue 5,49 ms en `INSTANT` y 101,14 ms en `STRICT`. El informe presenta los cambios de FPS por escena, el ahorro de asignaciones y el coste de guardados bajo carga.
- **5M · regresión.** Pasaron 478 JUnit y 72 GameTests con cada Beta de CobbleDollars. `verifyReleaseJar` confirmó el artefacto de producción. [Informe y pendientes](PERFORMANCE_V43_REPORT.md) · [Evidencia](benchmarks/v43/performance/regression.json)

## Fase 4 · seguridad multijugador y autoridad del servidor

- **Rama:** `engineering/v4.3-multiplayer-security` sobre `463a0adde44785b9de16886b0655acebd21e478b`.
- **Correcciones verificadas (`9b2947d`, `5466b32`):**
  - **Asientos multijugador Grand (MP-01):** `GrandAssemblySpec.seatWorldPos()` devuelve `null` fuera de rango (sin wrap modulo) y `MinigameBlockEntity.mount()` asigna plazas excedentes en el perímetro exterior libre del multibloque rotado, desbloqueando la capacidad completa en Crash (6), Boule (6), Chuck-a-Luck (4) y Fan-Tan (4).
  - **Guardas de recuperación administrativa (MP-02):** `TableSession.isStuck()` y `MinigameSession.isStuckForDiagnostics()` impiden que `/casino admin recover` reembolse rondas activas en `PLAYING` o `SHOWING` recién abandonadas antes de su liquidación natural por timeout.
  - **Concurrencia de financiación y ciclo de vida (MP-03, MP-05, MP-06):** Revalidación de participantes sentados y conectados en `TableSession.tick()`, `beginFunding()` y `fund()` (Blackjack Split/Double); registro de `AFTER_DEATH` y `AFTER_RESPAWN` en `CobbleRoyale`; guardas `isLoaded`, `hasOccupiedSeatAt` y rechazo previo `player.isSpectator()` antes de crear sesiones en BlockEntities y `GrandRouletteBlock`.
  - **Tasa, privacidad y administración (MP-04, MP-07, MP-08):** Cooldown sin exención en `interact()` y `allowPlayerAction` global en `interact()`, `/casino balance` y `/casino stats`; descarte silencioso en cooldown de `MinigameSession.onAction()`; proyección uniforme de espectador en Blackjack; `/casino admin compact` registra traza en log sin filtrar rutas al chat.
- **Pruebas añadidas (`7a6161e`):**
  - `MultiplayerSecurityAndPrivacyTest` (JUnit): privacidad por destinatario en Hold'em (9), Omaha (6), Stud (4), Blackjack (4), Mines, Crash (6), Hi-Lo y Andar Bahar + IA + codecs malformados + límites de permisos y tokens de `GrandStructurePlacer`.
  - `GrandFundedValidationGameTest` (Fabric GameTest): los **12 minijuegos Grand** financiados de extremo a extremo con CobbleDollars reales + **Blackjack Split + Double** financiado integral, verificando saldo, `.dat` + `PlayerWitness` y `PlayerStatistics`.
  - `MultiplayerSecurityGameTest` (Fabric GameTest): escenarios con `ServerPlayer` simulados para Hold'em (9+1), Omaha (6+1), Stud (4+1), Crash (6+1), Ruleta europea + americana simultáneas (4+2), red defensiva/espectadores/recovery y permisos/rate-limit de comandos.
- **Regresión final verificada (4I):** **476 / 476 JUnit** (56 suites), **72 / 72 GameTests Beta 5.1 (`cqsHXSXe`)**, **72 / 72 GameTests Beta 6.1 (`NQdxKsW7`)**, `verifyReleaseJar` **PASS** (`cobble-royale-casino-4.2.0.jar`, SHA-256 `eb81dc3efb2143422210d8d11359e8debb7ce80f36111d01e2ba727b49763587`).
- **Pendiente para Fase 5 / fuera de alcance:** **4H (cliente gráfico real)** queda documentado como `NOT RUN` (sin sesión gráfica interactiva; no se usa Prism Launcher ni mundos personales).
- **Documentos:** [Seguridad multijugador](MULTIPLAYER_SECURITY_V43.md) · [Autoridad de red](NETWORK_AUTHORITY_V43.md) · [Matriz multijugador](MULTIPLAYER_QA_V43.csv) · [Matriz 17 juegos](GAME_TEST_MATRIX_V43.csv) · [Subgrafo](architecture/multiplayer-v43-graph.json) · [Resumen grafo](architecture/GRAPHIFY_SUMMARY.md)

## Fase 3 · auditoría de motores

- **3A.** Clásicos verificados en JUnit focalizado. Slots usa las líneas pagadas para la proyección visual. Ruletas cubren todos sus resultados, Blackjack cubre un zapato agotado y Hold’em contrasta un oráculo independiente. Los GameTests finales cotejarán la integración de nuevo. [Auditoría](GAME_ENGINE_AUDIT_V43.md) · [Matriz](GAME_TEST_MATRIX_V43.csv)

- **3B.** Motores rápidos verificados en JUnit. Se corrigieron la acción de pasar ante un par en Red Dog y las proyecciones de Chuck-a-Luck y de la coincidencia tardía de Andar Bahar. El checkpoint integrado Beta 5.1 también pasó 39 GameTests, incluido el dato visual actualizado de Slots.

- **3C.** Motores avanzados verificados en JUnit. Omaha aplica el límite del bote también a `all_in` y conserva el sub-bote sin elegibles. Limbo rechaza decimales fuera de rango sin desbordar. Crash, Mines y Caribbean Stud añadieron oráculos o fixtures de límite y privacidad.

- **3D.** IA de Hold’em y Omaha verificada con entradas deterministas, visibilidad y límites de trabajo. Hold’em mide el presupuesto por tiempo transcurrido incluso al cruzar el rango de reloj. [IA](AI_OPPONENTS_V43.md)

- **3E.** Laboratorio independiente de Minecraft con censo exacto de póquer y muestras reproducibles para Mines, Limbo y Crash. Los resultados y los intervalos quedan archivados junto con las enumeraciones de motores. [Laboratorio](GAME_MATH_V43.md)

- **3F.** El GameTest que detiene el worker reproduce un resultado tardío rechazado al cerrar el minijuego. La corrección permite la devolución sin reabrir la mesa y conserva un único crédito para el resultado válido. Pasaron 40 GameTests Beta 5.1.

- **3G.** El watchdog y el reembolso comparten el mismo criterio de disponibilidad. JUnit focalizado verifica minijuegos y las garantías del diario agrupado.

- **3H.** Regresión final en Java 21 verificada en `ff94a19`. Pasaron 469 JUnit y 52 GameTests por perfil CobbleDollars, con 12 partidas Grand de práctica en cada uno y `verifyReleaseJar`. La matriz especifica la evidencia de práctica y financiación por juego. [Auditoría final](GAME_ENGINE_AUDIT_V43.md) · [Matriz](GAME_TEST_MATRIX_V43.csv) · [Mapa](architecture/GAME_ENGINE_MAP_V43.md)

## Fase 2C · rendimiento de la economía

Sobre `a9ea0af`, el worker confirma hasta 32 mutaciones contiguas con un forzado compartido. Java 21 verificó 422 pruebas JUnit, 45 GameTests en cada modo del laboratorio Beta 5.1, 39 GameTests Beta 6.1 y `verifyReleaseJar`. El diario aislado ganó 9,3× en la mediana de throughput con 20 clientes simulados. En Minecraft, el p95 de `STRICT` a 20 mesas quedó en 50,62 ms en la muestra final y no permite afirmar una mejora de ticks. [Informe 2C](ECONOMY_PERFORMANCE_V43.md)

La rama `engineering/v4.3-game-engines` parte de la punta verificada de 2C. Los experimentos reproducibles y el resumen JFR quedan enlazados en el informe.

## Fase 2B · almacenamiento y recuperación

El código verificado queda en `engineering/v4.3-journal`, sobre el checkpoint de 2A `bb73efb`. Java 21 verificó 419 pruebas JUnit, 39 GameTests con Beta 5.1, 39 con Beta 6.1 y `verifyReleaseJar`. La compactación explícita activa `CROYALE2` y preserva IDs, recibos disponibles, estadísticas y marcas. Las instalaciones V1 se leen directamente. Para usar la versión anterior después de compactar, restaura una copia coherente del mundo.

Consulta el [informe 2B](JOURNAL_V43_REPORT.md), el [formato](JOURNAL_FORMAT_V43.md), la [migración](JOURNAL_MIGRATION_V43.md) y el [grafo](architecture/GRAPHIFY_SUMMARY.md). Los CSV del arnés registran el comportamiento de un millón de rondas sintéticas y las pruebas durables aisladas.

La rama de 2C debe partir de la punta verificada de 2B. Usa sus mediciones como referencia del diario aislado y toma una línea base separada de Minecraft antes de optimizar la economía.

## Historial de la fase 2A · integridad económica

**Fecha:** 7 de diciembre de 2026  
**Rama activa:** `engineering/v4.3-economy-integrity` (creada desde `e96b2f8` / `engineering/v4.2-production-ready`)  
**Documento técnico:** [ECONOMY_INTEGRITY_V43.md](ECONOMY_INTEGRITY_V43.md)

---

## 1. Estado del repositorio al cierre de Fase 2A

- Todos los cambios de Fase 2A se han organizado en commits pequeños y descriptivos sobre `engineering/v4.3-economy-integrity` (sin fusionar en `main`).
- Se preservaron intactos en el árbol de trabajo los archivos locales previos a esta fase (`ENGINEERING_V3_HANDOFF.md`, `art/runtime_qa/grand_v3.2/10_performance/PERFORMANCE_BENCHMARK_V3.2.md`, `AGENTS.md` y los documentos base de `docs/` que ya estaban sin seguimiento antes de crear la rama).
- No se modificaron modelos 3D, interfaces, reglas/probabilidades de juego, la arquitectura de compactación del diario ni `Daily Quest`.

## 2. Resumen de cambios entregados

1. **Núcleo económico y testigos (`CasinoEconomy`, `PlayerWitness`):**
   - Suspensión real de `refund()` y detención de reintentos cuando la economía entra en `PAUSED`, preservando la evidencia del diario.
   - Verificación de `joinVerificationPending` garantizada aunque el jugador esté en `updating` o al límite de checkpoints en vuelo.
   - Recuperación automática de guardado en modo `INSTANT` (`instantResaveNeeded`) ante fallos transitorios de `PlayerDataStorage.save` o cambio en caliente `STRICT → INSTANT`.
   - Cierre coordinado en `CasinoEconomy.close()` esperando el vaciado de `checkpointWorker` y `CasinoJournal.closeAsync()` (evita contención de `.journal.lock`).
   - Rechazo preventivo en `reserve()` cuando la ronda ya tiene un reembolso en curso (`refunds.containsKey(round)`).
   - Validación estricta de `PlayerWitness.Witness.read()` exigiendo tipo compuesto y byte `ambiguous`.

2. **Diario y conservación numérica (`CasinoJournal`, `OmahaRound`):**
   - Escritura atómica en un único `ByteBuffer` por trama en `CasinoJournal.append()`.
   - Validación estricta de tramas `CHECKPOINT` en `CasinoJournal.validate()`.
   - Retorno defensivo a contribuyentes en `OmahaRound.settleShowdown()` si un sub-bote no tuviera jugadores elegibles.

3. **Sesiones de mesas y minijuegos (`MinigameSession`, `TableSession`):**
   - Watchdogs de `FUNDING` y `SAVING` + detección de economía `PAUSED`/`CLOSED` en `MinigameSession` (paridad con `TableSession`).
   - Soporte de `settlementPending()` en `MinigameSession.isStuckForDiagnostics()` y `recoverIfStuck()`.
   - Bloqueo de `tryReleaseSeat()` durante `FUNDING` en `MinigameSession` y validaciones de reentrada/duplicados en `fundRound()`.
   - Limpieza de `stakedSeats`, validación completa `player(id) == null` y `ecoDown` en `TableSession.tick()`/`FUNDING`, y guarda contra `economy == null` en `finish()`.

4. **Nuevas pruebas de regresión, propiedades e inyección de fallos:**
   - `CasinoJournalPropertyAndFaultTest` (fuzzing multi-jugador/multi-ronda con reinicios, recuperación Blackjack Split+Double, tramas truncadas/corruptas, `CHECKPOINT` malformado, saturación de cola, límites de 8192 bits, concurrencia multihilo).
   - `EconomyNumericalAndGamesInvariantTest` (tabla de verdad de `recoveryAction`, `PlayerWitness` malformado, precisión `BigInteger` 30 dígitos y redondeo en los 17 juegos, conservación de fichas en 200 manos de Hold'em y 200 de Omaha).
   - `RouletteBetLedgerTest` (consistencia aleatorizada de 250 pasos `place`/`double`/`undo`).
   - `CasinoEconomyIntegrityGameTest` + `TableWatchGameTest` (6 nuevos GameTests ejecutados contra CobbleDollars Beta 5.1 y Beta 6.1 reales).

## 3. Verificación final obtenida

- **JUnit completo (Java 21, copia aislada):** `399/399 PASS` (0 fallos, 0 errores, 0 omitidas).
- **Fabric GameTest — CobbleDollars Beta 5.1 (`cqsHXSXe`):** `38/38 PASS` (4.506 s).
- **Fabric GameTest — CobbleDollars Beta 6.1 (`NQdxKsW7`):** `38/38 PASS` (4.234 s).
- **`verifyReleaseJar`:** `PASS` (`cobble-royale-casino-4.2.0.jar`, SHA-256 `db1774cc7f8c34069f5670df57cd8ed9bcb39faebfa0027baf90cd0e47edd2a8`).

## 4. Encargo original para la fase 2B

- Rediseño de la compactación escalable del diario (superando el techo de 2 MiB por trama `CHECKPOINT` conservando compatibilidad con guardados previos e idempotencia).
- Medición de p95/p99/máximos en hilo de servidor para `INSTANT` vs `STRICT` y coste/rollback de colocación de estructuras (`GrandStructurePlacer`).
- Consulta [V4.3_ROADMAP.md](V4.3_ROADMAP.md) antes de iniciar Fase 2B.
