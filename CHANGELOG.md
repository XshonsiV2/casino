# Cambios

## 1.0.1 — Generación en el Overworld

- Grand Royale Palace y Salon Royale se generan por defecto en chunks nuevos y aptos del Overworld cuando el mundo admite estructuras.
- Se conserva el valor guardado de `v3NaturalGenerationEnabled`. Si vienes de 1.0.0 y está en `false`, cámbialo a `true` en `config/cobbleroyale.json` y reinicia. Consulta los [comandos de búsqueda](INSTALACION.md#comprobar-la-generación).

## 1.0.0 — Casinomon Royale (Lanzamiento oficial)

- **Identidad comercial oficial:** Rebranding definitivo a **Casinomon Royale `1.0.0`** (`casinomon-royale-1.0.0.jar`), con nuevo icono oficial Art Déco Pokémon Luxury (corona real sobre medallón Poké Ball de ficha de casino), metadatos Fabric, traducciones sincronizadas (`en_us`, `es_es`, `es_mx`), mensajes de servidor/bienvenida y fichas bilingües de Modrinth y CurseForge.
- **Compatibilidad total preservada:** Mantiene intactos el identificador interno `cobbleroyale`, los paquetes Java, los registros de bloques/ítems/entidades, las claves NBT, `config/cobbleroyale.json`, el diario económico `CROYALE2`, los comandos `/casino` y los nombres de los dos casinos (**Grand Royale Palace** y **Salon Royale**).
- **Base técnica certificada (heredada íntegramente del cierre V4.3.0):**
  - 17 juegos autorizados en servidor financiados con CobbleDollars (y práctica opcional), 31 modelos 3D Grand, 14 familias de mobiliario, 5 mesas compactas, 17 interfaces renovadas y 15 pistas `.ogg` originales.
  - Generación natural nativa 1.21.1 para Grand Royale Palace (`197` anclajes, `28` mesas) y Salon Royale (`79` anclajes, `15` mesas), desactivada por defecto (`v3NaturalGenerationEnabled: false`), y motor transaccional de estructuras con rollback completo.
  - Compatibilidad certificada con **CobbleDollars Beta 5.1 y Beta 6.1** (`>=2.0.0 <3.0.0`), validación ABI fail-closed, HUD económico autoritativo de 10 estados, recuperación física certificada ante `SIGKILL` y migración verificada desde mundos anteriores.
  - Detalle histórico de desarrollo y auditoría conservado en [`CHANGELOG_V43.md`](CHANGELOG_V43.md), [`docs/RELEASE_CERTIFICATION_V1.0.0.md`](docs/RELEASE_CERTIFICATION_V1.0.0.md) y [`docs/FINAL_CODE_AUDIT_V43.md`](docs/FINAL_CODE_AUDIT_V43.md).

## 4.2.0

- Bloqueo estable del diario, rechazo de cabeceras incompletas y diagnóstico de almacenamiento durante una pausa.
- Verificación del testigo del propietario del mundo integrado y protección de saldos guardados inválidos.
- Validación de la conexión activa, manejo de desconexión y diagnóstico de la cola y del tiempo de guardado inmediato.
- Ensayos de interrupción antes de registrar la reserva y antes de publicar el archivo de jugador.
- Arnés para recorridos financiados con reinicio de mundo, dos clientes Fabric y resistencia de diario. [Verificación V4.2](ENGINEERING_V42_REPORT.md)

## 4.1.0-rc.1

- Modo optativo de CobbleDollars en los doce juegos Grand adicionales mediante el diario compartido. La práctica conserva sus puntos temporales.
- Confirmación de entrada por participante en Stud y Omaha, y recepción de apuestas sólo con clientes capaces de mostrar la denominación y el coste.
- Compactación del diario con ambos canales bloqueados y reintento de devoluciones ante saturación.
- Proyecciones privadas condicionadas al asiento. Las eyecciones de Crash con la revisión de la misma ronda se resuelven en el orden del servidor.
- QA de cliente por grupos, rondas compactas completas en el arnés y pruebas parametrizadas de financiación para cada motor.
- Paquete Fabric V4.1 para Minecraft 1.21.1. [Resultados y pendientes](ENGINEERING_V41_REPORT.md)

## Historial

### Cobble Royale Grand V3.2 — Runtime QA, Correcciones en Vivo y Dirección Artística (`fix/grand-v3.2-runtime-qa`)

- **Crash — telemetría en vivo, gráfico autoescalable y cohete 3D (`CrashHandler`, `MinigameSession`, `GrandPresentationAdapter`, `GrandTableScreen`, `GrandAssemblyRenderer`)**:
  - Emisión confirmada de telemetría a 10 Hz (`GrandVisualState.EVENT_FLIGHT_TICK`) durante el vuelo sin incrementar `revision` (evitando rechazos por carrera al pulsar `Eject`/`Stop`) y sin filtrar nunca `crash_tick`.
  - Gráfico logarítmico con autoescala vertical dinámica (`1x`, `1.5x`, `2x`, `3x`, `5x`, `10x`, `20x`, `60x`), curva suave sincronizada 1:1 entre insignia, punta y pie (`Flight altitude`), área sombreada y línea verde punteada al confirmar eyección manual.
  - Elevación logarítmica completa del cohete 3D sobre la torre y retracción umbilical verificadas en vivo en Minecraft 1.21.1.
- **CobbleDollars y claridad económica (`TableSession`, `CasinoTableScreen`, `GrandTableScreen`, `lang/*.json`)**:
  - Refresco deduplicado de saldo CobbleDollars cada 20 ticks en `LOBBY` + refresco inmediato tras liquidar premios en los 5 juegos clásicos.
  - Etiquetas explícitas `Saldo · CD` / `Balance · CD` en los 5 juegos clásicos y cápsula dorada `Puntos gratis` / `Free points` con tooltip explicativo en los 12 minijuegos Grand V3, preservando el aislamiento estricto de `V3_CONTRACT.md`.
- **Animaciones 3D, renderizador y estabilidad en tiempo de ejecución**:
  - Reescritura completa de `GrandAssemblyRenderer` cubriendo los **17 juegos y 58 grupos animados** (`Mines` con 25 tapas + gemas respetando privacidad de minas, `Limbo`, `Fan-Tan`, `Chuck-a-Luck`, `Coin Flip`, 7 mesas de cartas y ruletas) con `Sheets.cutoutBlockSheet()` y caché de `BakedModel`.
  - Corrección del fallo base de GameTest `corruptNbtBoundsAreSanitizedOnLoad` acotando `visualPhase` a `[0..2]` en `CasinoBlockEntity`.
  - Eliminación de la advertencia real de arranque `royale_table_perch#part=unused` añadiendo variantes explícitas `part=unused` en el generador y en `royale_table_perch.json` (**0 advertencias y 0 errores** de `cobbleroyale` en `latest.log`).
  - Etiqueta abreviada `Comunitarias` / `Community` en `Omaha` evitando recortes en pantallas compactas.
- **Reconstrucción artística 3D, materiales y auditoría independiente (`INDEPENDENT_ART_CRITIQUE_V3.2.md`)**:
  - Renovación de las 26 texturas 16×16 y los 4 carteles esmaltados 96×32 bajo la dirección *Grand Royale — Art Déco Industrial de Lujo* en 6 familias visuales.
  - Esculpido y refinamiento de los **31 montajes Grand** (`797` piezas estáticas, `58` grupos animados, `175` piezas móviles, `88.499` quads) resolviendo los 15 defectos geométricos/UV de Ronda 1 (entre ellos Z-fighting en `royale_vitrine`, contacto mano-bandeja en `royale_automaton_grand`, husillo en `coin_flip`, eje con muñones en `chuck_a_luck`, collares en `royale_chandelier`, numerales derechos en ruletas/boule y eliminación de 2 JSON huérfanos en `limbo_grand`). Crítica independiente Ronda 2: **`8.6/10` (`PASS`)**, `0` Z-fighting, `0` flotaciones.
  - Añadidas **14 recetas de crafteo en Supervivencia** para los 14 muebles decorativos Grand V3 (`data/cobbleroyale/recipe/royale_*.json`), validadas por `GrandFurnitureRecipesTest` y `verifyReleaseJar`.
- **Verificación real en vivo en Minecraft 1.21.1, benchmarks y documentación**:
  - Ejecución en vivo en Minecraft `1.21.1` con Fabric `0.20.1`, Cobblemon `1.8.4` y CobbleDollars `2.0.0+Beta-5.1` (`15` capturas reales verificadas, colocación en vivo de `salon_royale` en `344 ms` y `grand_royale_palace` en `281 ms`).
  - Benchmarks controlados: Cliente GPU `268.6 FPS` (35 montajes juntos) / `404.5 FPS` (`grand_royale_palace`); Servidor dedicado `20.00 TPS` constantes hasta `250` mesas (`p95 = 0.1189 ms`, `0` GC).
  - Batería completa aprobada: **261/261 JUnit** (`44` suites), **30/30 GameTests** (`33/33` con benchmarks), `VerifyGrandVisualPose`, `VerifyGrandLayout`, `verify_casino_art.py`, `verify_grand_v3.py` y `verifyReleaseJar`.
  - Añadidos `RUNTIME_QA_REPORT.md`, `GALERIA_V3.2.md`, `MANUAL_QA_V3.2.md` e `INSTALACION.md`.

### Cobble Royale Grand V3.1 — Integración final y Quality Gate (`integration/grand-v3.1`)

- **Integración completa de arte y perfección UI (`design/grand-v3.1-perfection`)**: 31 diseños Grand revisados, 58 rigs de movimiento, 13 plantillas NBT actualizadas (59.870 bloques, 249 anclajes amueblados, DataVersion 3955), 39 láminas WebP offline y catálogo Blender verificados con `verify_grand_v31.py` (incluyendo validación contra blockstates vanilla 1.21.1), `VerifyGrandVisualPose` y `VerifyGrandLayout` (336 configuraciones de interfaz).
- **Correcciones del Quality Gate final**:
  - **P0 — Arranque de `royale_table_perch` (`GrandPartProperty`)**: añadido valor centinela inerte para ensamblajes de 1 sola pieza (`StateDefinition.Builder` de Minecraft 1.21.1 exige `>= 2` valores por propiedad) con respaldo defensivo en `GrandAssemblySpec`, manteniendo intactos los blockstates, loot tables y los 13 NBT.
  - **P0 — Preservación del bit 27 en `GrandVisualState.readFromTag()`**: eliminado el recorte superior a `100_000_000` sobre `VisualResult`, evitando la corrupción de `SlotGame.GRID_PACK_FLAG` (`1 << 27 = 134.217.728`) y garantizando la visualización exacta de los 9 símbolos confirmados en Slots y `slots_grand`.
  - **P1 — Prevención de bloqueos de interfaz (`GrandClientBridge`, `GrandPresentationAdapter`, `MinigameSession`)**: preservación de `base.authorizedControls()` para paginación en Boule y Omaha durante espera; los avisos transitorios del servidor ya no cambian la conexión a `ERROR` ni deshabilitan los controles; verificación previa de `ClientPlayNetworking.canSend`, resincronización en cooldown/acciones redundantes y temporizador de seguridad de 4 s para impedir estados pendientes infinitos.
  - **P1 — Rollback integral con entidades en `GrandStructurePlacer` Fase E**: captura y restauración de entidades no-jugador en la huella, purga de entidades recién generadas durante colocaciones fallidas y limpieza preventiva de contenedores (`Clearable.tryClear`) antes de revertir bloques para evitar duplicación de objetos.
  - **Sincronía Crash en mundo 3D (`GrandAssemblyRenderer`)**: soporte de altitud confirmada en vuelo (fase `2`) y parada por eyección total (`aux = 1`) en fase `3`.
- **Documentación de entrega y QA**: añadidos `MANUAL_QA_V3.1.md` y `docs/v3.1/GALERIA_V3.1.md`; batería JUnit ampliada a **257 pruebas** en 42 suites (0 fallos).

### Cobble Royale Grand V3.1 — Production Hardening (`engineering/grand-v3.1-hardening`)

- **Contrato visual versionado V3.1 y sincronización de los 17 juegos (`V3.1_VISUAL_CONTRACT.md`)**:
  - Nuevo DTO inmutable y versionado `GrandVisualState` (`CONTRACT_VERSION = 2`) integrado en `MinigameBlockEntity` y `CasinoBlockEntity` de forma aditiva y retrocompatible con `VisualPhase`/`VisualTicks`/`VisualDuration`/`VisualResult`/`VisualAux`.
  - Secuencia monotónica `VisualSequence` que garantiza re-disparo de animaciones incluso en resultados consecutivos idénticos.
  - Emisión de datos visuales exactos y públicos en los 17 juegos (paradas de carretes en Slots, `0` vs `00` explícito en Ruleta Americana, caras de dados `die_1..3` en Chuck-a-Luck, ala `last_dealt_side` y `first_visible_side` en Andar Bahar, sectores/índice en Boule, bitmask `revealed_safe_mask` de 25 bits en Mines, resultado confirmado en Limbo, curva sin crash point oculto en Crash, cartas públicas exclusivamente en Blackjack/Póker/Stud/Omaha/Hi-Lo/Red Dog).
  - Fixtures compartidos con Codex en `docs/v3.1/fixtures/visual_states.json` y `docs/v3.1/fixtures/session_lifecycle.json`.
- **Privacidad estricta de Mines y seguridad de red V3.1**:
  - Privacidad en cinco fronteras para `Mines`: `revealed_hazard_mask = 0` y `triggered_hazard_index = -1` forzados por invariante fuera de `showing`; cancelación/desconexión sin revelar minas ocultas; separación entre participante activo (`own_active`, `own_last_revealed`) y espectadores sin controles.
  - Protocolo V3.1 (`PROTOCOL_VERSION_V3 = 4`) con vinculación estricta por `sessionId` en `MinigameActionPayload` y `MinigameNoticePayload`, impidiendo que paquetes antiguos de una sesión cerrada afecten a una nueva sesión en la misma posición.
  - Limitador global de acciones por jugador acotado en `CasinoServer`, validación explícita de dimensión y alcance, y bloqueo de envíos duplicados pendientes en `GrandClientBridge`.
- **Integridad multibloque y reconciliación de chunks descargados**:
  - Nuevo `GrandMultiblockCleanupLedger` persistido por dimensión (`SavedData`, acotado a 4096 entradas) conectado únicamente a `ServerChunkEvents.CHUNK_LOAD` (sin escaneos por tick ni carga forzada de chunks) para limpiar piezas huérfanas de `AbstractGrandMultiblock` y `GrandRouletteBlock` cuando vuelvan a cargarse, protegiendo siempre montajes nuevos colocados en el mismo lugar.
  - Reembolso del ítem en supervivencia si falla la colocación de partes secundarias, limpieza ante sobreescritura in-place de `facing`/`part`, auto-sanación de piezas huérfanas al interactuar y prevención de entidades `CasinoSeat` duplicadas.
- **Colocación recuperable de edificios en 5 fases y worldgen honesto**:
  - Reescritura completa de `GrandStructurePlacer` en 5 fases (`Preflight` -> `Preparación con snapshot de bloques y NBT` -> `Ejecución verificando cada booleano de StructureTemplate.placeInWorld() y excepciones` -> `Post-verificación de los 249 anclajes de manifiesto` -> `Rollback completo ante fallo`).
  - Protección de construcciones, contenedores y entidades existentes mediante `/casino admin structure inspect`, token de confirmación temporal en `/casino admin structure confirm <token>`, permisos configurables (`adminPermissionLevel`, `structureAdminPermissionLevel`) y límite de volumen (`maxStructurePlacementVolume`).
  - Planificador determinista `GrandWorldgenPlanner` para `v3NaturalGenerationEnabled` (desactivado por defecto `false`), documentado honestamente como arquitectura lista offline pendiente de validación dentro de Minecraft 1.21.1.
- **Mantenimiento seguro del journal y pruebas**:
  - Compactación atómica segura `CasinoJournal.compactIfSafe()` + `/casino admin compact`, rechazada incondicionalmente si existen rondas abiertas u operaciones pendientes, con recuperación limpia ante `.compact.tmp` interrumpidos.
  - Batería JUnit independiente ampliada de 233 a **253 pruebas** (incluyendo auditoría profunda de las 13 plantillas NBT DataVersion 3955, rollback de `GrandStructurePlacer`, reconciliación de chunks, compactación del journal, aislamiento económico V3 y fixtures del contrato visual).

### Endurecimiento de producción (`engineering/production-hardening`)

- **Arquitectura y sesiones de mesa**:
  - Descomposición limpia de `TableSession` extrayendo `RouletteBetLedger` (libro de apuestas de ruleta acotado e independientemente testeable) y `TableSnapshotBuilder` (proyección de snapshots v2 con privacidad estricta y corrección de duplicación en historial de acciones de IA).
  - Registro centralizado de mesas y asientos en `CasinoServer`: impide doble asiento simultáneo entre dos mesas, desconecta y desasienta inmediatamente al salir o cambiar de dimensión (aunque la interfaz esté cerrada) y cierra limpiamente todas las sesiones antes de cerrar la economía.
  - Cancelación inmediata de apuestas propuestas al abandonar la mesa en `LOBBY`/`BETTING` (limpiando fichas 3D y volviendo a `LOBBY`), bloqueo de salida durante reservas `FUNDING`/`pending`, watchdog de recuperación en `SAVING`, y corrección para no descontar cupo `maxRoundsPerSession` en rondas de póker abortadas por falta de rival.
- **Seguridad, economía, persistencia y multibloque**:
  - Límites de frecuencia aplicados a `interact()`, acciones y revisiones obsoletas; rechazo de paquetes de jugadores muertos, eliminados o espectadores; acotación estricta de memoria en `undoLogs` (máx. 128/jugador), `lastBets` (LRU 64 jugadores) y `sessionRounds` (LRU 4096 jugadores).
  - Ruta rápida sin trabajo ni asignaciones en `CasinoEconomy.tick()` cuando no hay operaciones pendientes en el journal ni verificaciones de entrada pendientes; validación defensiva ante saldos negativos del proveedor y escritura resiliente de `CasinoConfig` con fallback si `ATOMIC_MOVE` no está soportado.
  - Protección contra pistones (`PushReaction.BLOCK`) en mesas compactas y en las 16 piezas de las mesas grandes `5×2` (`GrandRouletteBlock`), limpieza multibloque sin recursión O(16) y segura en bordes de chunks (`level.isLoaded`), verificación de espacio libre sobre taburetes y sanitización estricta de NBT cargado en `CasinoBlockEntity`.
  - Nuevos comandos administrativos (OP 2): `/casino admin diagnostics` y `/casino admin recover` (con traducciones completas en `en_us`, `es_es`, `es_mx`).
- **Motores de juego e IA**:
  - Evaluador directo O(N) sin asignaciones en `PokerHandRank.bestScoreOf(...)` validado contra oráculo de fuerza bruta sobre 10.000 manos aleatorias; guardia defensiva de conservación en botes secundarios de `HoldemRound`; bandera `finished` explícita y límites de ratio en `BlackjackRound`; protección contra desbordamiento de multiplicadores en `SlotRules`/`SlotGame` y `RouletteRules`.
  - `ProfilePokerAgent`: cálculo de pot odds seguro frente a `BigInteger` arbitrariamente grandes (`safeRatio`), soporte multi-oponente en rollouts Monte Carlo de `ADVANCED`, caché estática de agentes por perfil y respaldo automático ante errores.
- **Benchmarks, pruebas y CI/CD**:
  - Ampliado `CasinoIdleBenchmark` a matriz `1 / 10 / 50 / 100 / 250` mesas (`p95 = 0,1002 ms` con 250 mesas y `0 GC`) más benchmark activo multijuego (`12` mesas + `12` jugadores concurrentes, `p95 = 1,17 ms`, `20,00 TPS`, IA `ADVANCED` en `115,8 µs` p50).
  - Cobertura ampliada a **189 pruebas JUnit** + **26 GameTests** verificados en CobbleDollars `Beta-5.1` y `Beta-6.1`, más caché de Gradle, validación de recursos y perfil `Beta-6.1` integrados en GitHub Actions.

### Integración final y preparación de producción (`integration/production-release`)

- **Integración unificada Antigravity + Codex**: fusionados el rediseño UI/UX 2D (`design/ui-overhaul`), la arquitectura IA/economía (`feat/next-gen-update`) y la colección 3D Art Déco (`design/3d-assets`) en una única rama coherente sin sobrescribir contratos cliente-servidor v2.
- **Implementación completa de los modelos 3D de Codex en Minecraft**: además de las 5 mesas compactas y las 2 mesas grandes multibloque `5×2` reconstruidas (`33` modelos de bloque, `13` ítems, `172` estados de bloque), se integran como bloques reales colocables con recetas, tablas de botín, colisiones rotadas y coste nulo de BlockEntity:
  - `velvet_chair`, `high_back_chair` y `dealer_stool` (asientos funcionales mediante `CasinoSeat` con desmontaje limpio al romper).
  - `art_deco_lamp` (iluminación cálida de nivel 14).
  - `casino_counter` y `royale_automaton` (promoviendo `tailcoat.png` y `automaton_face.png` a producción).
- **Auditoría y correcciones de interfaz y coherencia artística**:
  - Eliminación total de paneles, emisores de red, claves de idioma y clases educativas residuales (`BlackjackTutor`, `HandExplanation`, `RouletteSimulator`, `CasinoCharacterFsm`, `HoldemAi`, `TableChrome`, `TablePanelLayout` y código heredado de `TableStage`).
  - Corrección del banner de resultado en Blackjack para distinguir con precisión victoria (`WIN`), empate (`PUSH`), devolución parcial en `Split` (`RETURN`) y derrota (`DEALER WINS`).
  - Localización del prefijo de IA en Póker (`[AI]` / `[IA]`), supresión de banners antiguos de Tragamonedas durante el giro y pie de tabla de pagos 100 % fiel al servidor.
  - Unificación de la paleta de fichas 3D (`CasinoTableRenderer`) con el atlas 2D (`ChipRenderer`).
- **Seguridad económica, persistencia y estabilidad**:
  - Persistencia en NBT de `PracticeMode` y `RouletteHistory` en `CasinoBlockEntity` (`saveAdditional`/`loadAdditional`), compatible con mundos creados en `main`.
  - Validación completa de `maximumRoundTotal` y disponibilidad económica en `DOUBLE`/`SPLIT` de Blackjack; el contador `recordRealRound` solo se incrementa tras confirmar la reserva.
  - Guardado limpio durante el apagado del servidor evitando excepciones espurias al cerrar el journal.
- **Optimización verificada (1 / 10 / 50 / 100 mesas)**:
  - Guarda de inactividad inmediata en `TableSession.tick()`, eliminación de asignaciones por cuadro en `CasinoTableRenderer` y `RouletteTableView`, y omisión de `shouldRender()` en mesas de Blackjack y Póker en reposo.
  - Escalado medido en 100 mesas: p95 MSPT reducido de `0,3476 ms` a `0,1438 ms` (`-58,6 %`), máximo de `0,9699 ms` a `0,1820 ms` (`-81,2 %`), con `0 GC`.
- **Pruebas y publicación**:
  - Ampliada la cobertura a **176 pruebas JUnit** + **19 GameTests** de extremo a extremo (los 5 juegos, privacidad de cartas y turnos en Póker multijugador, rechazo por saldo insuficiente, persistencia del modo práctica, actualización desde NBT de `main`, destrucción de mesas y mobiliario decorativo) verificados en CobbleDollars `Beta-5.1` y `Beta-6.1`.
  - Añadidas descripciones listas para **Modrinth** (`docs/release/MODRINTH.md`) y **CurseForge** (`docs/release/CURSEFORGE.md`), y ampliado `verifyReleaseJar` para validar los 13 bloques y los nuevos atlas GUI.

### Master UI/UX Overhaul (`design/ui-overhaul`)

- **Design System Cobble Royale**: añadidos `RoyalePalette` (Obsidiana `#101216`, Carbón `#191C22`, Esmeralda `#103E30`/`#19533D`, Oro `#C49A52`/`#E8C77A`, Marfil `#F1E7D3`, Burdeos `#641F35`) y 5 variantes cromáticas diferenciadas en `GameTheme`.
- **Componentes, animaciones y caché de layout**: `RoyaleChrome`, `RoyaleButton` con 7 estados explícitos (`NORMAL`, `HOVER`, `PRESSED`, `SELECTED`, `DISABLED`, `WAITING`, `ERROR`), motor temporal `UiMotion` independiente de FPS con `Reduced Motion` (`M`), e invalidación por eventos mediante `LayoutCache`.
- **Atlas 2D originales (`textures/gui/`)**: generador determinista en Python (`tools/generate_ui_atlases.py`) para `ui_icons.png` (16 iconos pixel-art), `ui_chips.png` (7 fichas + Dealer `D`), `ai_avatars.png` (6 retratos), `cards.png` (reverso exclusivo Cobble Royale), `slot_symbols.png`, `marquee.png` y los 5 tapetes `felt_*.png`, sin tocar ningún recurso 3D ni renderizador de mundo reservado a Codex.
- **Cinco vistas dedicadas sin saturación educativa**: `SlotsTableView` (gabinete completo, palanca física interactiva y tabla de pagos alimentada 100% por el servidor sin `SlotRules.defaults()`), `BlackjackTableView` (mesa clásica con soporte lado a lado para manos divididas y contorno activo), `PokerTableView` (mesa ovalada dinámica de 2 a 9 participantes con avatares, bote, ciegas y botón Dealer) y `RouletteTableView` (variantes Europea y Americana diferenciadas sin solapamiento en giro).
- **Contrato servidor→cliente v2**: `TableSession` emite reglas efectivas de Slots (`slots.rule`), índice de mano activa en split (`blackjack.active_hand`) y ciegas de Póker (`poker.blinds`) dentro del protocolo v2 existente.
- **Pruebas**: ampliada la batería a 313 pruebas JUnit (`UiOverhaulLayoutTest` sobre 21 resoluciones/escalas 720p–4K, 16:10, 21:9 y compactas) + 8/8 GameTests con CobbleDollars Beta-5.1 y Beta-6.1.

### Next Generation Update (`feat/next-gen-update` · `ADR-009`)

- **Arquitectura IA modular en Java puro (`com.xshonsi.cobbleroyale.ai`)**:
  - Interfaz `PokerAgent`, cinco perfiles verificables (`BEGINNER`, `CONSERVATIVE`,
    `BALANCED`, `UNPREDICTABLE`, `ADVANCED`) en `ProfilePokerAgent` con estados
    explícitos, presupuesto de tiempo acotado, respaldo seguro y selector de
    dificultad en la mesa de póker.
  - Explicaciones educativas post-mano (`HandExplanation`), historial de jugadas,
    insignias explícitas `IA` y botón de repartidor `D` en póker.
  - Tutor educativo de Blackjack (`BlackjackTutor`) con clasificación de mano
    blanda/dura/natural, guía de reglas desplegable y consejos en modo práctica.
  - Simulador estadístico educativo y comparativa Ruleta Europea (97,30 % RTP) vs
    Americana (94,74 % RTP) en `RouletteSimulator` (sin predicción de giros).
  - Máquina de estados de personajes (`CasinoCharacterFsm`) integrada en el
    renderizador con suspensión automática en `IDLE` sin jugadores cercanos.
- **Modo práctica / demostración sin CobbleDollars**: disponible en los cinco
  juegos desde la cabecera (`Práctica` / `Saldo real`) o de forma global con
  `demoOnlyMode: true`, sin tocar `CasinoEconomy` ni `CasinoJournal`.
- **Cobble Royale Design System**: refactorización de `CasinoTableScreen` en
  `TableUiState`, `TableClientBridge` y `CasinoUiComponents`, más opción de
  movimiento reducido (`M`).
- **Audio, diferenciación visual y gobernanza administrativa (`CasinoConfig` v5)**:
  - Tres nuevos sonidos originales (`ui_click`, `chip_place`, `card_flip`) con
    `soundEnabled` y `soundVolume` configurables.
  - Identidad visual diferenciada en 3D entre Ruleta Europea (caoba/latón/esmeralda)
    y Americana (ébano/cobre dorado/azul petróleo).
  - Controles de administrador: `disabledGames`, `demoOnlyMode`,
    `maxRoundsPerSession`, `defaultPokerAiProfile` y `/casino admin status`.
- **Optimizaciones y benchmarks**: eliminación de asignaciones por cuadro en
  `CasinoTableRenderer` y por paquete en `CasinoBlockEntity`; matriz de escalado
  1/16/64/128 mesas añadida a `CasinoIdleBenchmark` (`p95 <= 0,26 ms`, 0 GC).

### Correcciones F1–F4, interfaz de referencia, slots 5 líneas y póker con IA (`ADR-008`)

- **Ruleta en pantalla completa (F1)**: al girar, el tablero se despeja por
  completo para que la rueda ampliada gire limpia en el centro del tapete sin
  solaparse con los números del paño.
- **Tragamonedas 3×3 de 5 líneas (F3)**: nuevo motor `SlotPayline` con 5 líneas
  activas (central `1`, superior/inferior `2` y diagonales `3`), `RTP` exacto
  del `95,691 %` (pagos `×2` a `×40` por línea, hasta `×200`), esquema de
  configuración `v4` con migración desde reglas antiguas de 1 línea, gabinete a
  ancho completo con rieles `3-2-1-2-3` iluminados, haces de línea ganadora,
  tabla de pagos desplegable (`Pagos`) y botón central grande **Girar**.
- **Blackjack completo e instantáneo (F2, F3)**: reparto inmediato al jugar en
  solitario (o al apostar todos los asientos, con botón `Repartir ya` en
  multijugador), sin ocultamiento de cartas al terminar la mano; nueva interfaz
  de tapete verde con pila de fichas, `Mano del crupier` y `Tu mano` con totales
  en vivo y 4+ huecos de carta, mazo, banner central `BLACKJACK` y columna fija
  de acciones (`Jugar`, `Pedir`, `Plantarse`, `Doblar`, `Dividir`).
- **Póker Texas Hold'em con IA y modo 1v1 (F4)**: nuevo motor puro `HoldemAi`
  (`CobbleBot`) con selector de modo en lobby (`vs IA` por defecto para jugar
  solo al instante, `1v1` para duelos de 2 jugadores humanos y `Mesa` para
  2–9 jugadores), filtrando el asiento virtual de IA antes del journal para
  mantener íntegras las invariantes económicas.
- Auto-asiento automático al hacer clic derecho sobre una mesa libre para
  empezar a jugar en un solo clic.

### Liquidación instantánea y primer uso (`ADR-007`)

- `CasinoConfig` sube el esquema a la versión `3`, activa `economyEnabled` por
  defecto (`true`) para instalaciones nuevas y añade `settlementMode`
  (`INSTANT` por defecto, `STRICT` como modo estricto heredado).
- Migración automática de esquemas `0`, `1` y `2` a `3`: añade
  `settlementMode: "INSTANT"` sin sobrescribir el valor explícito de
  `economyEnabled` de instalaciones existentes.
- En modo `INSTANT`, `CasinoEconomy` ejecuta el guardado individual nativo del
  jugador (y actualiza el tag de jugador de `level.dat` cuando se hospeda en
  un jugador) antes de verificar y sincronizar el checkpoint con
  `PlayerCheckpoint.isDurable` y confirmar en `CasinoJournal`, reduciendo la
  espera de confirmación de hasta ~5,7 minutos a ~1–2 ticks sin romper las
  invariantes del journal.
- `/casino admin reload` actualiza `settlementMode` en caliente y puede abrir
  la economía al pasar `economyEnabled` a `true` sin reiniciar.
- Mensajes de diagnóstico claros y localizados (`en_us`, `es_es`, `es_mx`)
  cuando la economía está desactivada en configuración, arrancando, sin
  CobbleDollars compatible o con fallo de almacenamiento/journal.

### Límite de apuesta de 10.000.000 y formato monetario

- `CasinoConfig` sube el esquema de configuración a la versión `2`, aumenta
  `maximumWager` por defecto de `100.000` a `10.000.000`, añade el campo
  opcional `maximumRoundTotal` (por defecto igual a `maximumWager`) y eleva
  `bettingTicks` por defecto de `400` a `600` (30 s).
- Migración automática desde esquema `1`: si `maximumWager` conservaba el valor
  antiguo por defecto (`100.000`), se actualiza a `10.000.000`; si el
  administrador lo personalizó, se respeta y se registra una vez en el log.
  Los tiempos `bettingTicks` ya guardados se respetan sin sobrescribirlos.
- En ruleta el límite se aplica tanto a cada apuesta individual (`maximumWager`)
  como al total del jugador en la ronda (`maximumRoundTotal`); en el resto de
  juegos se aplica a cada apuesta o mano.
- Se añade la utilidad pura `MoneyFormat` con formato compacto por idioma
  (`500`, `1K`, `2,5K`, `1M`, `10M`), formato exacto en descripciones
  emergentes y escalera de importes con botones `−` y `+`.

### Fase A · Ruleta interactiva, protocolo v2 y mesas grandes 5×2

- **Motor de ruleta**: nuevo modelo canónico de apuestas internas y externas
  (`STRAIGHT`, `SPLIT`, `STREET`, `TRIO`, `CORNER`, `FIRST_FOUR`, `SIX_LINE` y
  `OUTSIDE`) generado desde la geometría del paño (`RouletteLayout`), con 157
  apuestas válidas en ruleta europea y 158 en americana (disposición estándar
  con `00` arriba junto a `3` y `2`, `0` abajo junto a `2` y `1`, trío `0-00-2`
  y «basket» desactivado). Invariante `36/37` y `36/38` verificado por
  enumeración completa.
- **Protocolo v2 (cambio incompatible con clientes v1)**: los paquetes de mesa
  suben a protocolo v2 (`table_*_v2` con cabecera de versión); los clientes v1
  reciben un aviso localizado claro al intentar interactuar con una mesa. Se
  elimina `ControlInput.WAGER_AND_OPTION` y el campo «Casilla» en favor de las
  acciones `roulette_bet`, `roulette_undo`, `roulette_clear`, `roulette_repeat`
  y `roulette_double` con acumulación por zona y snapshot visual de fichas e
  historial de 12 salidas (`ADR-005`).
- **Interfaz de ruleta**: nueva geometría pura `RouletteBoardGeometry`, rueda
  ampliada (`≥ 45 %` de la altura útil y zoom al girar con bola visible),
  tablero clicable completo (`14×5`) con selector de 7 fichas (`10` a `10M`),
  pilas por jugador con borde de color y contador `×N`, historial de las
  últimas 12 salidas, modo automático en dos pestañas (`Mesa`/`Rueda`) en
  ventanas pequeñas, navegación por teclado (flechas, `Intro`, `1–7`, `Supr`) y
  narración localizada en `en_us`, `es_es` y `es_mx`.
- **Mesas grandes multibloque (`ADR-006`)**: nuevos bloques e ítems
  `cobbleroyale:european_roulette_grand` y `cobbleroyale:american_roulette_grand`
  (`5×2` bloques con rueda de `1,80` bloques, paño 3D con fichas sincronizadas,
  marcador luminoso, panel emisivo de historial, mascota crupier y hasta 6
  taburetes integrados). Las mesas compactas existentes se conservan sin
  cambios de ID y comparten la misma pantalla nueva.

## 0.1.0-alpha

### Interfaces con temática Cobblemon

- Las cinco pantallas usan marcos y botones en relieve. La apuesta se
  introduce arriba y el pie muestra el saldo y el último pago recibido
  durante la vista de mesa.
- La tragamonedas tiene marquesina `999`, tres carretes, palanca y sprites
  originales de Brote, Gota y Brasa. El botón **Girar** ocupa el centro
  del pie de la máquina, entre el saldo y el último pago.
- Blackjack y póker muestran cartas ilustradas sobre su propio tapete. El
  servidor decide qué caras puede ver cada jugador.
- Las ruletas muestran su rueda animada y un tablero que permite seleccionar
  el número de la apuesta directa, incluido el `00` de la americana.

### Revisión de calidad de Minecraft

- La pantalla adapta los controles al tamaño de ventana, conserva el foco al
  redimensionar y admite navegación por teclado y narración.
- Los textos de la mesa se dibujan nítidos y el resultado distingue el total
  apostado del saldo aún en custodia.
- El servidor conserva una vista de mesa por jugador, omite actualizaciones
  idénticas y libera la suscripción al cerrar la pantalla. El asiento sigue
  disponible para reabrir la vista.
- Los asientos conservan la posición del jugador a ras de suelo y se
  excluyen del registro de vehículos al guardar.
- Los carretes, la rueda y la bola frenan hacia el resultado confirmado según
  la duración de ronda sincronizada por el servidor.
- El journal limita el trabajo en cola y termina las confirmaciones aceptadas
  durante el apagado. Las pruebas de recuperación cubren cierres forzados en
  cuatro puntos de persistencia.
- Se añadió un perfil opcional para medir MSPT con 128 mesas en reposo, fuentes
  editables para Blockbench y revisión de modelos en Blender.
- La compilación verifica el JAR remapeado y genera su archivo SHA-256.
  GitHub Actions conserva ambos archivos junto con los informes de prueba.

### Alfa inicial

- Tragamonedas, blackjack, ruleta europea, ruleta americana y Texas Hold’em.
- Mesas colocables, asientos, espectadores, sonido posicional e interfaz en
  inglés, español de España y español de México.
- CobbleDollars como única moneda, con custodia recuperable y estadísticas
  derivadas del journal.

Los identificadores de bloques y entidades, los formatos de guardado y las
versiones de dependencias son compatibles con el alfa inicial.
