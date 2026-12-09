# Grafo de Cobble Royale V4.3

## Certificación final de lanzamiento `4.3.0`, fase 8

Base auditada `725027e` (`design/v4.3-art-overhaul`) y código certificado en `41be6acdc487afd832b237c8fe580351b122f3da` (`release/v4.3`). La actualización incremental (`graphify update .`) sobre el índice local produjo **5.582 nodos, 21.117 aristas y 152 comunidades**. El [subgrafo final de certificación de lanzamiento](release-v43-graph.json) conserva **1.442 nodos y 3.849 aristas** usando exclusivamente rutas relativas al repositorio, incluyendo el commit analizado (`41be6acdc487afd832b237c8fe580351b122f3da`), enlaces explícitos `REVIEWED_SOURCE` hacia `fabric.mod.json`, traducciones (`en_us`/`es_es`/`es_mx`), los 31 manifiestos Grand congelados, las 13 plantillas NBT, los 5 datapacks de worldgen 1.21.1 y las 15 pistas `.ogg` originales, junto con las limitaciones documentadas. Exportable con `python3 tools/release_v43_graph.py`. [Certificación final](../RELEASE_CERTIFICATION_V43.md) · [Auditoría final](../FINAL_CODE_AUDIT_V43.md) · [Matriz QA](../FINAL_QA_MATRIX_V43.csv)

| Dominio certificado | Componentes y pruebas |
| --- | --- |
| Release, config y compatibilidad | `CobbleRoyale`, `CasinoConfig`, `CobbleDollarsAdapter`, `fabric.mod.json`, `ReleaseMetadataAndVersionTest`, `CasinoConfigTest`, `CobbleDollarsCompatibilityTest`. |
| Economía, diario y recuperación física | `CasinoEconomy`, `CasinoJournal`, `PlayerCheckpoint`, `PlayerWitness`, `PlayerStatistics`, `PhysicalCrashRecoveryCertificationTest`, `RealV42MigrationCertificationTest`, `CasinoProcessRecoveryTest`, `CasinoJournalStorageFaultTest`. |
| Sesiones, 17 motores, privacidad y HUD | `TableSession`, `MinigameSession`, `TableSnapshotBuilder`, `GrandPresentationAdapter`, `GrandTableScreen`, `CasinoTableScreen`, `TableUiState`, `GrandVisualState`, `BlackjackRound`, `HoldemRound`, `OmahaRound`, `MinesHandler`, `CrashHandler`, `EconomicHudAndPrivacyTest`, `AuditHardeningRegressionTest`, `GrandFundedValidationGameTest`. |
| Arquitectura congelada y worldgen | `GrandStructurePlacer`, `GrandWorldgen`, `GrandWorldgenPlanner`, `GrandCasinoStructure`, `GrandAssemblyCatalog`, `GrandAssemblySpec`, `CasinoEffects`. |

## Rediseño visual AAA y dirección de arte Pokémon, fase 7

Base `3581f65` (punta aprobada y congelada de `engineering/v4.3-architectural-redesign`) y código verificado en `46ac15f` (`design/v4.3-art-overhaul`). La actualización incremental (`graphify update .`) sobre el índice local produjo **5.431 nodos, 20.545 aristas y 159 comunidades**. El [subgrafo de dirección de arte y UI](art-overhaul-v43-graph.json) conserva **809 nodos y 1.959 aristas** usando exclusivamente rutas relativas al repositorio, incluyendo el commit analizado (`46ac15f773`), enlaces explícitos `REVIEWED_SOURCE` hacia los atlas GUI, materiales Grand, modelos 3D, 31 proyectos `.bbmodel`, 15 sonidos sintetizados `.ogg` y los 31 manifiestos congelados (7A), junto con las limitaciones documentadas. Exportable con `python3 tools/art_overhaul_v43_graph.py`. [Dirección de arte](../ART_DIRECTION_V43.md) · [UI/UX](../UI_UX_V43_REPORT.md) · [Modelos 3D](../MODEL_OVERHAUL_V43.md) · [Animación y VFX](../ANIMATION_V43_REPORT.md) · [Sonido](../SOUND_DESIGN_V43.md)

| Ruta | Componentes y recursos |
| --- | --- |
| Sistema UI y temas | `RoyalePalette`, `GameTheme`, `RoyaleChrome`, `RoyaleButton`, `CardRenderer`, `CasinoTableScreen`, `GrandLayout`, `GrandTableScreen`, `GrandPresentationAdapter` y atlas 2D (`textures/gui/`). |
| Modelos 3D y texturas | `GrandAssemblyCatalog`, `GrandAssemblySpec`, 31 modelos Grand, 31 proyectos editables (`art/grand_v3/blockbench/*.bbmodel`), catálogo Blender Cycles (`art/grand_v3/studio/grand-v3.1.blend`), 5 variantes compactas y 6 bloques decorativos. |
| Animaciones, VFX y sonido | `GrandAssemblyRenderer`, `ReelAnimation`, `CasinoEffects`, `MinigameBlockEntity`, `sounds.json` y 15 pistas `.ogg` originales (`assets/cobbleroyale/sounds/`). |
| Verificación | `ArtOverhaulPhase7Test`, `UiOverhaulLayoutTest`, `ArtShowcaseQaClient` (`src/qa`, excluido del JAR de release) y galerías BEFORE/AFTER/Palace/Salón en RTX 5060. |

## Generación natural y motor de estructuras, fase 6

Base `77a1d2a` (punta de `engineering/v4.3-performance`) y código verificado en `93a311d` (`engineering/v4.3-worldgen`). La actualización incremental (`graphify update .`) sobre el índice local generó **5.301 nodos, 20.208 aristas y 152 comunidades**. El [subgrafo de worldgen y estructuras](worldgen-v43-graph.json) conserva **897 nodos y 2.525 aristas** usando únicamente rutas relativas al repositorio, incluyendo el commit analizado (`93a311dc2818d92b2debdcc7ac99a4f1167df2e3`), enlaces explícitos `REVIEWED_SOURCE` hacia plantillas NBT, manifiestos Grand y datapacks de worldgen 1.21.1, y las limitaciones documentadas del análisis estático. Exportable con `python3 tools/worldgen_v43_graph.py`. [Informe de worldgen](../WORLDGEN_V43_REPORT.md) · [Motor de estructuras](../STRUCTURE_ENGINE_V43.md) · [Rollback transaccional](../STRUCTURE_ROLLBACK_V43.md)

| Ruta | Componentes y recursos |
| --- | --- |
| Colocación y rollback | `GrandStructurePlacer`, `CompactVolumeSnapshot`, `GrandStructureCatalog`, `GrandAssemblyCatalog`, `GrandAssemblySpec`, `AbstractGrandMultiblock`, `GrandMultiblockCleanupLedger` y las 13 plantillas NBT (`data/cobbleroyale/structure/`). |
| Generación natural 1.21.1 | `GrandWorldgen`, `GrandWorldgenPlanner`, `GrandWorldgenRuntime`, `GrandCasinoStructure`, `GrandCasinoStructurePiece`, `GrandCasinoStructurePlacement`, `CasinoConfig.WorldgenSettings` y los JSON de `worldgen/structure`, `worldgen/structure_set` y `tags/worldgen/biome/has_structure`. |
| Autoridad económica y comandos | `CobbleRoyale` (`/casino admin structure inspect|place|remove|status`), `ConfirmationActor`, `CasinoServer`, `CasinoEconomy`, `CasinoBlockEntity`, `MinigameBlockEntity`, `TableSession` y `MinigameSession` (bloqueo de sesiones activas y liquidaciones pendientes). |
| Verificación | `GrandStructureTransactionalTest`, `GrandWorldgenDeterminismAndConfigTest`, `GrandWorldgenAndRollbackGameTest` y `WorldgenQaClient` (`src/qa`, excluido del JAR de release). |

El AST estático no resuelve los codecs DFU/Minecraft entre registros Java y los JSON de datapack ni los callbacks de ciclo de vida de Fabric; esos tramos se verificaron mediante JUnit, GameTests en Beta 5.1/6.1 y el cliente real RTX 5060.

## Rendimiento, fase 5

La actualización incremental del índice de fase 4 produjo 4.972 nodos, 18.772 aristas y 140 comunidades. El subgrafo de rendimiento conserva 1.825 nodos y 5.205 relaciones, con rutas relativas y enlaces explícitos a familias de recursos. Serena se usó para localizar las entradas de tick de las sesiones y el punto de renderizado Grand. La configuración Gradle se revisó directamente, porque el extractor parcial omitió símbolos del archivo. [Subgrafo](performance-v43-graph.json) · [Informe de rendimiento](../PERFORMANCE_V43_REPORT.md)

| Ruta | Componentes |
| --- | --- |
| Tick y sesiones | `CobbleRoyale`, `CasinoServer`, block entities Classic y Grand, `TableSession`, `MinigameSession` y los handlers. |
| Geometría y animación | `GrandAssemblyCatalog`, `GrandAssemblySpec`, `GrandVisualState`, `GrandAssemblyRenderer`, `CasinoTableRenderer`, rigs por recurso, trackers por entidad y modelos y atlas del catálogo. |
| Red, economía y persistencia | Payloads Classic y Grand, proyección por destinatario, `CasinoEconomy`, worker de checkpoints y worker de `CasinoJournal`. |
| IA y estructura | `ProfilePokerAgent`, `BoundedOmahaAgent`, evaluadores, `GrandStructurePlacer` y plantillas NBT. |

La centralidad se usa para navegar el código. El coste de ejecución se deriva de las capturas JFR y los laboratorios. El grafo se puede exportar con `python3 tools/performance_v43_graph.py` tras una actualización local.

## Almacenamiento y recuperación, fase 2B

Se analizó la base `bb73efb38af7341e931fa1be06be5246d6cc2a74` y el código verificado en `685cb3d26f9b8591e3d4cf7d420e983a969b5026`. Graphify reutilizó el índice local y actualizó código con `graphify update .`. El último análisis de esta fase produjo 4.623 nodos, 17.285 aristas y 136 comunidades. El [subgrafo JSON](journal-v43-graph.json) incluye 432 nodos y 1.160 aristas relativas al diario, sin rutas absolutas. El índice local completo se mantiene en `graphify-out/graph.json` y su informe en `graphify-out/GRAPH_REPORT.md`.

| Ruta | Componentes y dependencias |
| --- | --- |
| Peticiones y liquidación | `TableSession` y `MinigameSession` usan `CasinoServer` para localizar la economía. `CasinoEconomy` traduce reservas, resultados, devoluciones, confirmaciones y consultas al worker de `CasinoJournal`. |
| Persistencia | `CasinoJournal` posee el archivo, los bloqueos y el estado reproducido. `JournalCheckpoint` segmenta y verifica el conjunto, ambos usan `JournalFrames` para el encuadre CRC32C. `PlayerStatistics` acumula importes exactos. |
| Saldo y testigos | `CasinoEconomy` usa `CobbleDollarsAdapter` en el hilo servidor. `ServerPlayerWitnessMixin` persiste `PlayerWitness`. `PlayerListSaveMixin` y `MinecraftServerSaveMixin` exponen los guardados de jugador y propietario. |
| Confirmación | `PlayerCheckpoint` verifica tipo, testigo, saldo e identidad del archivo, fuerza archivo y directorio, y devuelve el control a `CasinoEconomy` para confirmar en el diario. |
| Verificación | Los tests de compatibilidad y fallos y `tools/JournalScale.java` atraviesan la API del diario. Los GameTests de economía y mesas cubren el tramo Minecraft. |

Las comunidades centrales del subgrafo se agrupan alrededor de `CasinoJournal`, `JournalCheckpoint`, `CasinoEconomy`, `TableSession`, `MinigameSession` y los testigos de jugador. No se detectaron componentes fuertemente conexos de varios métodos en las aristas de llamada exportadas. Al agrupar por archivo apareció `CasinoJournal → TableSession → CasinoServer → CasinoEconomy → CasinoJournal`. La supuesta arista que sale del diario confunde símbolos homónimos y no se confirmó con Serena ni en los imports del diario. Las llamadas reales del diario no dependen de Minecraft.

Serena localizó la llamada de producción a `compactIfSafe()` desde `CasinoEconomy.compactJournal()`, además de las referencias en JUnit. Se cotejaron los símbolos de `PlayerCheckpoint`. El AST no representa por completo callbacks de `CompletableFuture`, mixins, llamadas por reflexión ni el orden temporal o la afinidad de hilo. La confirmación del flujo asíncrono procede de las referencias de código y de las pruebas, no de las aristas inferidas. [Informe 2B](../JOURNAL_V43_REPORT.md)

## Rendimiento económico, fase 2C

Base `a9ea0af`, código optimizado `1dccc8f`. La actualización incremental del índice local produjo 4.660 nodos, 17.393 aristas y 135 comunidades. Serena ubicó `CasinoJournal/drain` en la copia aislada y localizó las llamadas a `CasinoEconomy/confirmAfterCheckpoint`. Graphify identifica `takeWork → Work.run → forceAppends` desde `drain`. Las barreras de lectura y el cierre comparten la cola del worker, como comprueban las pruebas de admisión y apagado. El análisis del AST de Gradle se degradó en una parte del archivo, por lo que las propiedades del arnés se verificaron con su ejecución. Las métricas de contención, asignaciones y forzado proceden de los experimentos y JFR. [Informe 2C](../ECONOMY_PERFORMANCE_V43.md)

## Motores de juego, fase 3

Base `21059b9` y código verificado `ff94a19`. Se reutilizó el índice de 2C. Graphify actualizó los cambios de producción y pruebas en dos pasadas incrementales. El índice local contiene 4.808 nodos, 17.947 aristas y 136 comunidades. Las consultas acotadas localizaron `MinigameSession.recordResult`, `OmahaRound.maxRaiseTo`, el adaptador de Slots, `GrandEnginePracticeGameTest` y sus referencias. Serena inspeccionó símbolos de `RouletteRules`, `MinesHandler` y el generador de GameTests `GrandEnginePracticeGameTest.grandPracticeRounds`. Se comprobó en fuentes la selección de cartas, las dependencias transitivas hacia el diario y el contrato de proyección y de sesión. Los callbacks asíncronos y el registro de Fabric se verificaron con las pruebas, porque el grafo estático puede omitir llamadas y no prueba el orden de ejecución. [Mapa de los 17 motores](GAME_ENGINE_MAP_V43.md) · [Auditoría](../GAME_ENGINE_AUDIT_V43.md)

## Seguridad multijugador y autoridad del servidor, fase 4

Base `463a0ad` y código verificado `7a6161e`. Se reutilizó el índice local (`graphify-out/graph.json`, 4.427 nodos / 16.587 aristas en el snapshot de trabajo) para extraer el [subgrafo multijugador sanitizado](multiplayer-v43-graph.json) con **1.429 nodos y 4.318 aristas** (sólo rutas relativas al repositorio, sin rutas personales ni credenciales), cubriendo fronteras de confianza, networking clásico v2 y V3.1, codecs, `CasinoServer`, `TableSession`, `MinigameSession`, `GroupWagerConsent`, `RouletteBetLedger`, BlockEntities, `GrandVisualState`, `GrandStructurePlacer`, agentes IA, economía/diario y los 12 handlers Grand. Las 1.060 aristas inferidas (`calls` y `dispatches_to` de `MinigameHandler`) se contrastaron directamente contra las referencias del código fuente y los tests de integración. [Seguridad multijugador](../MULTIPLAYER_SECURITY_V43.md) · [Autoridad de red](../NETWORK_AUTHORITY_V43.md)
