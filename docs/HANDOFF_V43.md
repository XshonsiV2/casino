# Traspaso V4.3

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
