# Traspaso V4.3 — Fase 2A Completada (Integridad Económica)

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

## 4. Próximo paso recomendado (Fase 2B — No iniciada)

- Rediseño de la compactación escalable del diario (superando el techo de 2 MiB por trama `CHECKPOINT` conservando compatibilidad con guardados previos e idempotencia).
- Medición de p95/p99/máximos en hilo de servidor para `INSTANT` vs `STRICT` y coste/rollback de colocación de estructuras (`GrandStructurePlacer`).
- Consulta [V4.3_ROADMAP.md](V4.3_ROADMAP.md) antes de iniciar Fase 2B.
