# Cobble Royale V4.3 — Fase 2A: Integridad Económica

**Fecha:** 7 de diciembre de 2026  
**Rama:** `engineering/v4.3-economy-integrity` (base `e96b2f8`, `engineering/v4.2-production-ready`)  
**Entorno verificado:** Minecraft 1.21.1 · Java 21 (`java-21-openjdk`) · Fabric Loader 0.20.1 · Fabric API 0.116.18+1.21.1 · Cobblemon 1.8.4 (`PdOzYHKU`) · CobbleDollars Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`)

---

## 1. Alcance y método

Auditoría, corrección y verificación automatizada de la integridad transaccional de los 17 juegos (5 clásicos y 12 minijuegos Grand V3) sobre la cadena completa:

`TableSession` / `MinigameSession` / `GroupWagerConsent` → `CasinoServer` → `CasinoEconomy` → `CasinoJournal` → `CobbleDollarsAdapter` → `PlayerWitness` / `ServerPlayerWitnessMixin` → `PlayerCheckpoint` (`<uuid>.dat` y `level.dat`).

Se ejecutaron pruebas unitarias, pruebas basadas en propiedades (fuzzing con semilla determinista), inyección de fallos, pruebas de recuperación tras procesos interrumpidos y GameTests dedicados de Fabric en una copia aislada del repositorio sin modificar modelos 3D, interfaces, reglas/probabilidades, compactación del diario (Fase 2B) ni Daily Quest.

---

## 2. Reconstrucción del ciclo de vida transaccional

```text
[Autorización]
  1. Controlador de sesión (TableSession / MinigameSession) congela reglas, importe y participantes.
     En juegos grupales (Stud, Omaha), GroupWagerConsent exige consentimiento explícito de cada asiento
     sobre exactamente (participantes, importe, modo) dentro de 200 ticks.
  2. CasinoEconomy.reserve(round, request, player, amount) valida disponibilidad, saldo no negativo,
     ausencia de reembolso activo para la ronda y presencia real del jugador en PlayerList.
  3. CasinoJournal.prepareReservation escribe y hace fsync de una trama CRC32C (Event.RESERVE) con
     ID de operación monotónico y estado PENDING antes de mutar CobbleDollars.

[Aplicación y durabilidad del débito]
  4. En el hilo de servidor, CasinoEconomy.applyOperation valida saldo >= importe y cotas (<= 8192 bits):
     - Marca testigo en memoria ambiguous=true (evita partición en guardados).
     - Escribe nuevo saldo mediante CobbleDollarsAdapter.writeBalance y verifica lectura exacta.
     - Marca testigo en memoria (journalId, opId, ambiguous=false).
     - En modo INSTANT solicita guardado inmediato (PlayerListSaveMixin + level.dat si es propietario integrado).
     - En modo STRICT espera el guardado vanilla.
  5. En checkpointWorker, PlayerCheckpoint.isDurable (y isOwnerDurable para propietario integrado)
     relee el NBT comprimido, verifica coincidencia exacta del testigo y saldo CobbleDollars válido,
     ejecuta channel.force(true) y fsync del directorio padre, verificando identidad estable de archivo.
  6. Solo tras durabilidad confirmada, CasinoJournal.confirm(opId) persiste Event.CONFIRM y suma la
     apuesta en round.reservations. Si el saldo era insuficiente o la ronda cerró antes de mutar,
     CasinoJournal.cancelReservation(opId) persiste Event.CANCEL.

[Liquidación o reembolso (exclusión mutua estricta)]
  7a. Ronda completada: CasinoJournal.commitResult(round, outcome, payouts) exige round.status == OPEN,
      pendingReservations == 0 y destinatarios incluidos en round.reservations. Registra Event.RESULT,
      actualiza PlayerStatistics (solo rondas comprometidas) y encola Event/Kind.CREDIT en orden
      determinista (TreeMap). Reintentos idénticos por SHA-256 son idempotentes; cualquier mutación
      o REFUND posterior es rechazado.
  7b. Ronda cancelada / interrumpida / reinicio inesperado: CasinoJournal.refund(round) (y auto-refund
      de rondas OPEN en CasinoJournal.open) transiciona round.status = REFUNDED, emite Kind.CREDIT por
      cada reserva ya confirmada y, si una reserva previa aún estaba PENDING pero demuestra durabilidad
      en disco al reconectar, finishReservation emite su crédito de devolución exactamente una vez.
      Nunca modifica PlayerStatistics.

[Entrega de créditos (en línea y desconectados)]
  8. Los créditos (premios y devoluciones) nunca pueden cancelarse (Event.CANCEL rechazado en diario).
     Se aplican en orden FIFO estricto por jugador cuando el jugador está conectado (inmediatamente o al
     reconectar tras reinicio), persisten con testigo y se confirman en el diario tras durabilidad.
```

---

## 3. Auditoría de los 12 puntos obligatorios

| # | Área auditada | Resultado | Evidencia principal |
| --- | --- | --- | --- |
| 1 | Ciclo completo autorización → confirmación durable | Verificado | `CasinoReservationTest`, `CasinoProcessRecoveryTest`, `CasinoEconomyIntegrityGameTest` |
| 2 | Máquinas de estados económicas | Corregido y verificado | Defectos D1, D3, D6, D7 corregidos; tabla de verdad completa de `recoveryAction` en `EconomyNumericalAndGamesInvariantTest` |
| 3 | Idempotencia y consistencia (débitos, créditos, devoluciones) | Verificado | Fuzzing de 220 pasos con reinicios en `CasinoJournalPropertyAndFaultTest` (cada operación aplicada <= 1 vez; exclusión mutua `RESULT`/`REFUND`) |
| 4 | Concurrencia entre jugadores, mesas y operaciones | Corregido y verificado | Defecto D5 corregido; `concurrentMultiThreadSubmissionsPreserveSerialConsistency` (8 hilos × 15 rondas) y `concurrentMultiplayerRoundsAndRefundRejectionPreserveExactBalances` |
| 5 | Callbacks asíncronos, futuros, excepciones y cancelaciones | Corregido y verificado | Defectos D1, D4, D6, D7 corregidos (cierre coordinado, fail-closed en `PAUSED`, watchdogs `FUNDING`/`SAVING` en ambas sesiones) |
| 6 | Recuperación tras reinicios inesperados | Corregido y verificado | `CasinoProcessRecoveryTest` (procesos JVM terminados forzosamente), `multiReservationRoundCrashRecoveryRefundsOnlyDurableDebits`, `tornFrameBodyTruncatesSafelyWhileBitFlipFailsClosed` |
| 7 | Operaciones pendientes de jugadores desconectados | Verificado | `offlinePlayerReceivesPendingCreditExactlyOnceOnReconnectAfterRestart` (desconexión antes de crédito + reinicio + reconexión vanilla `placeNewPlayer` + idempotencia) |
| 8 | Interacción con mutaciones legítimas de CobbleDollars | Verificado | `legitimateExternalCobbleDollarsMutationsReconcileInStrictAndInstantModes` (recompensa externa durante `STRICT` antes de `saveAll` + compra externa entre débito y premio; cero pérdidas y estadísticas intactas) |
| 9 | Límites numéricos, `BigInteger` y redondeos (17 juegos) | Corregido y verificado | Defecto D8 (`OmahaRound` conservación defensiva); 30 dígitos en Slots/Ruleta/Blackjack/12 V3, 200 manos aleatorias en Hold'em y Omaha con conservación exacta, cotas 8192 bits en diario |
| 10 | Consistencia saldo / diario / estadísticas / testigos | Corregido y verificado | Defecto D2 (`joinVerificationPending`) y `PlayerWitness` malformado corregidos; invariante `delta_saldo == stats.paid - stats.wagered` comprobado en JUnit y GameTest |
| 11 | Modos de liquidación `INSTANT` y `STRICT` | Corregido y verificado | Defecto D3 (`STRICT → INSTANT` / guardado fallido transitorio); ambos modos verificados en `CasinoReservationTest` y `CasinoEconomyIntegrityGameTest` |
| 12 | Corrección de defectos reproducibles en alcance | Completado | 8 defectos confirmados y corregidos con pruebas de regresión dedicadas |

---

## 4. Defectos confirmados y corregidos

| ID | Severidad | Componente | Defecto confirmado | Corrección aplicada | Prueba de regresión |
| --- | --- | --- | --- | --- | --- |
| **D1** | Crítico | `CasinoEconomy`, `TableSession`, `MinigameSession` | `CasinoEconomy.refund()` no verificaba estado `PAUSED` (`failed == true`), permitiendo que una ronda ya completada cuya llamada a `commitResult()` fallaba por pausa escribiera `REFUND` al diario, destruyendo resultados y mutando el diario en estado pausado. | `CasinoEconomy.refund()` rechaza en `PAUSED`; `submitRefund()` detiene reintentos en `PAUSED`; `fail()` falla reembolsos en cola no activos; `TableSession.refund()` y `MinigameSession.refund()` omiten `refund()` cuando `availability == PAUSED \| CLOSED`. Las rondas `OPEN` conservan evidencia y se recuperan de forma segura al reiniciar. | `CasinoEconomyIntegrityGameTest.pausedEconomySuspendsRefundAndCommitAndImmediateReopenSucceeds` |
| **D2** | Alto | `CasinoEconomy` | `joinVerificationPending` eliminaba a los jugadores antes de que `advance(snapshot)` comprobara si estaban en `updating` o si se alcanzaba `MAX_CHECKPOINTS_IN_FLIGHT`, pudiendo omitir la verificación de testigo al reconectar cuando `hasWork == false`. | La eliminación de `joinVerificationPending` ocurre dentro de `advance()` solo cuando el jugador se procesa efectivamente; `!hasWork` salta jugadores en `updating` y `confirmAfterCheckpoint` reactiva el sondeo si el jugador tenía verificación pendiente. | `CasinoEconomyIntegrityGameTest.joinVerificationIsNotSkippedWhenPlayerIsTemporarilyUpdating` |
| **D3** | Alto | `CasinoEconomy` | En modo `INSTANT`, si el archivo del jugador aún no contenía el testigo en disco (fallo transitorio de `PlayerDataStorage.save` —que vanilla captura sin relanzar— o cambio en caliente `STRICT → INSTANT`), `RecoveryAction.CONFIRM` nunca volvía a invocar `savePlayerCheckpoint`, dejando la operación bloqueada hasta el autoguardado vanilla. | Se añade seguimiento `instantResaveNeeded` cuando `confirmAfterCheckpoint` obtiene `!durable` en modo `INSTANT` y el testigo vivo sigue activo; el siguiente `CONFIRM` vuelve a guardar el checkpoint con métricas de temporización, sin añadir escrituras en recuperaciones normales ni en modo `STRICT`. | `CasinoEconomyIntegrityGameTest.switchingStrictToInstantRecoversUncheckpointedOperationWithoutManualSave` |
| **D4** | Crítico | `CasinoEconomy` | `CasinoEconomy.close()` retornaba inmediatamente sin esperar a que `checkpointWorker` y `CasinoJournal.closeAsync()` terminaran de vaciar confirmaciones/reembolsos y liberar `.journal.lock`, exponiendo a `STORAGE_FAILED` por contención de bloqueo al reabrir mundos rápidamente. | `close()` coordina el cierre enviando `journal.closeAsync()` a través de `checkpointWorker` y esperando con límite acotado (`5 s`) la terminación ordenada de ambos ejecutores, preservando el estado de interrupción del hilo. | `CasinoEconomyIntegrityGameTest.pausedEconomySuspendsRefundAndCommitAndImmediateReopenSucceeds` (reapertura inmediata tras `close()`) |
| **D5** | Alto | `CasinoEconomy` | `reserve()` no rechazaba nuevas reservas sobre una ronda ya presente en `refunds` (`refunds.containsKey(round)`), enviando peticiones condenadas a fallar al diario. | `reserve()` devuelve `CompletableFuture.completedFuture(false)` si `refunds.containsKey(round)`. | `CasinoEconomyIntegrityGameTest.concurrentMultiplayerRoundsAndRefundRejectionPreserveExactBalances` |
| **D6** | Crítico | `MinigameSession` | Faltaba watchdog de `SAVING` y detección de economía `PAUSED`/`CLOSED` durante `FUNDING` y `SAVING`; `isStuckForDiagnostics()` retornaba siempre `false` durante `settlementPending()` impidiendo `/casino admin recover`; `tryReleaseSeat()` permitía abandonar durante `FUNDING`; `fundRound()` no bloqueaba participantes duplicados ni rondas concurrentes. | Añadidos watchdogs de `FUNDING`/`SAVING` y recuperación ante economía pausada/cerrada, soporte de `settlementPending()` en `isStuckForDiagnostics()` y `recoverIfStuck()`, bloqueo de `tryReleaseSeat()` en `FUNDING` (`wager.pending`), y validación de `roundId`/duplicados/reentrada en `fundRound()`. | `TableWatchGameTest.minigameSessionProtectsFundingSeatAndRecoversStuckSavingRound` |
| **D7** | Medio-Alto | `TableSession` | Durante `Phase.FUNDING`, `tick()` solo comprobaba desconexión (`getPlayer == null`) sin detectar cambio de dimensión/muerte/fuera de rango (`player(id) == null`) ni economía caída (`ecoDown`); `beginFunding()` no limpiaba `stakedSeats` al fallar un asiento; `finish()` no protegía contra `economy == null`. | `tick()` usa `player(entry.getKey()) == null` y `ecoDown` en `FUNDING`/`pending`; `beginFunding()` limpia `stakedSeats`; `finish()` comprueba `eco == null`. | Regresión en `CasinoEndToEndTest`, `CasinoHardeningGameTest` |
| **D8** | Medio | `CasinoJournal`, `PlayerWitness`, `OmahaRound` | `CasinoJournal.append()` escribía cabecera y cuerpo en dos llamadas separadas; `CHECKPOINT` no validaba watermarks fuera de rango (`>= nextOperation`), estadísticas negativas ni intersección entre rondas comprometidas y reembolsadas; `PlayerWitness.read()` no exigía el tag `TAG_BYTE` para `ambiguous`; `OmahaRound.settleShowdown()` descartaba `potChunk` si `eligible.isEmpty()`. | Escritura en un único `ByteBuffer` en `append()`, validación estricta de `CHECKPOINT` en `CasinoJournal.validate()`, validación estricta de tipo en `PlayerWitness.read()`, y retorno defensivo a contribuyentes en `OmahaRound.settleShowdown()` (paridad con `HoldemRound`). | `CasinoJournalPropertyAndFaultTest.rejectsMalformedCheckpointFramesFailClosed`, `EconomyNumericalAndGamesInvariantTest.playerWitnessRejectsMalformedAndTruncatedNbtTagsFailClosed`, `EconomyNumericalAndGamesInvariantTest.omahaConservesExactTokensAndConvertsWithoutRoundingLossAcross200RandomizedHands` |

---

## 5. Evidencia diferenciada por perfil de CobbleDollars

La inspección de bytecode (`javap`) confirmó que ambos perfiles implementan exactamente `fr.harmex.cobbledollars.common.utils.CobbleDollarsPlayer` (`cobbleDollars$getCobbleDollars` / `cobbleDollars$setCobbleDollars`), serializan `"CobbleDollars"` como `String` NBT vía `CompoundTagExtensionKt` y copian el saldo en `ServerPlayer.restoreFrom` (muerte/respawn y portal del End).

Todas las ejecuciones se realizaron en copia aislada (`/tmp/cobble-royale-v43-test`) con `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`:

| Perfil / Suite | Comando ejecutado | Resultado | Detalle |
| --- | --- | --- | --- |
| **JUnit (regresión completa + nuevas suites)** | `./gradlew test -x runGameTest verifyReleaseJar --no-daemon` | **PASS** | **399 pruebas**, 0 fallos, 0 errores, 0 omitidas (+14 pruebas nuevas sobre el baseline histórico de 385). |
| **CobbleDollars Beta 5.1 (`cqsHXSXe`) — GameTests** | `./gradlew runGameTest --no-daemon` | **PASS** | `cobbledollars 2.0.0+Beta-5.1+1.21.1` · **38/38 GameTests PASS** en 4.506 s (`build/run/gameTest/PdOzYHKU-cqsHXSXe/reports/results.xml`). |
| **CobbleDollars Beta 6.1 (`NQdxKsW7`) — GameTests** | `./gradlew runGameTest -Pcobbledollars_release=NQdxKsW7 --no-daemon` | **PASS** | `cobbledollars 2.0.0+Beta-6.1+1.21.1` · **38/38 GameTests PASS** en 4.234 s (`build/run/gameTest/PdOzYHKU-NQdxKsW7/reports/results.xml`). |
| **Empaquetado verificable (`verifyReleaseJar`)** | `./gradlew verifyReleaseJar --no-daemon` | **PASS** | `cobble-royale-casino-4.2.0.jar` · SHA-256 `db1774cc7f8c34069f5670df57cd8ed9bcb39faebfa0027baf90cd0e47edd2a8`. |

---

## 6. Limitaciones conocidas y elementos fuera de alcance (fases siguientes)

- **Compactación del diario (Fase 2B):** El límite actual `MAX_FRAME_SIZE = 2 MiB` en `CasinoJournal.compactIfSafe()` se mantiene intacto por restricción explícita de fase.
- **Cliente integrado real / `level.dat` en vivo:** `PlayerCheckpoint.isOwnerDurable()` está verificado en pruebas unitarias (`PlayerCheckpointTest`), pero las pruebas sin cliente (`runGameTest`) ejecutan servidor dedicado sin `IntegratedServer`. Revalidar con cliente integrado en fases posteriores si se modifica el guardado del propietario.
- **Autoridad/privacidad multijugador con múltiples clientes reales y recorridos visuales 3D/UI:** Corresponden a las fases posteriores de `docs/V4.3_ROADMAP.md`.
