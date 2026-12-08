# Traspaso V4.3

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
