# Certificación Final de Lanzamiento — Cobble Royale V4.3.0

- **Versión entregada:** `4.3.0`
- **Veredicto del Release Gate:** **`STABLE READY`**
- **Rama de lanzamiento:** `release/v4.3`
- **Commit de código certificado:** `41be6ac` (sobre la base auditada `725027e8ccf108a247088dc544fe9f0dba864a89`)
- **Artefacto final:** `cobble-royale-casino-4.3.0.jar`
- **Ruta de distribución en el repositorio:** `dist/v4.3.0/cobble-royale-casino-4.3.0.jar`
- **Tamaño exacto:** `3.068.894` bytes (`2,93 MiB`)
- **SHA-256 (reproducible bit a bit en 2 compilaciones limpias independientes):**
  `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d`

---

## 1. Release Gate (Sección 16)

| Criterio de certificación | Clasificación | Evidencia verificada |
|---|---|---|
| Corrupción de mundos (estructuras, rollback, migración V4.2) | **PASS** | 100 % restauración en Palace (`258.048`) y Salón (`61.824`); `RealV42MigrationCertificationTest` PASS; 0 cambios destructivos en estructuras existentes. |
| Duplicación o pérdida de saldo (operación normal y `SIGKILL`) | **PASS** | 26/26 pruebas de fallos/caídas reales (`PhysicalCrashRecoveryCertificationTest` + `CasinoProcessRecoveryTest` + `CasinoJournalStorageFaultTest`); P0 Blackjack Double/Split y Mines dismount corregidos y cubiertos por GameTests reales. |
| Vulnerabilidades críticas y autoridad del servidor | **PASS** | 0 defectos P0/P1/P2 bloqueantes sin resolver tras 2 rondas de auditoría independiente; 126 clases comunes/servidor con 0 referencias a paquetes de cliente. |
| Fugas de información privada | **PASS** | Auditoría de proyectores, handlers, `GrandVisualState`, codecs, NBT, agentes IA, historial y logs; 0 fugas detectadas; HUD económico estrictamente privado por asiento. |
| Migración real desde V4.2 | **PASS** | `RealV42MigrationCertificationTest` verifica config schema-6 `{}` conservado, diario `CROYALE1` + crédito pendiente + testigo `.dat` → compactación `CROYALE2`, NBT de mesas e IDs estables. |
| Dependencias compatibles (CobbleDollars Beta 5.1 & Beta 6.1) | **PASS** | `fabric.mod.json` `>=2.0.0 <3.0.0`, validación ABI/versión en `CobbleDollarsAdapter`, **82/82 GameTests** en Beta 5.1 y **82/82 GameTests** en Beta 6.1, rechazo fail-closed de proveedores incompatibles. |
| Defectos P0 / P1 / P2 bloqueantes abiertos | **PASS** | **0 abiertos.** Se corrigieron 4 hallazgos `AUDIT-01..04`, 2 P0, 4 P1 (incl. shutdown CME + REV-01..03), 3 P2 (P2-1 + REV-04..05) y 6 P3 (P3-1..03 + REV-06..08). |
| Suite JUnit completa (Java 21, copia aislada) | **PASS** | **522 / 522 PASS** (66 suites, 0 fallos, 0 omitidas; preserva y supera las 496 previas). |
| Fabric GameTests Beta 5.1 (`cqsHXSXe`) | **PASS** | **82 / 82 PASS** (preserva y supera las 79 previas con 3 nuevas pruebas P0). |
| Fabric GameTests Beta 6.1 (`NQdxKsW7`) | **PASS** | **82 / 82 PASS** en `28,63 s`. |
| Congelación de arquitectura y dirección artística (Fase 7) | **PASS** | `1.338 / 1.338` recursos congelados verificados por SHA-256 contra `725027e8cc` (`0` discrepancias). |
| Cliente físico real Minecraft 1.21.1 en RTX 5060 | **PASS** | `art_showcase` (`207,4 FPS` promedio, `87,2 FPS` 1% low, 23 capturas) + `full_playthrough` (`17/17` juegos en vivo con CobbleDollars, `0` defectos, persistencia tras reinicio `balance=9441`, `witness_operation=30`). |
| Rendimiento servidor y fixtures (`4.3.0`) | **PASS** | `INSTANT` 20 mesas: `p50=1,20 ms`, `p95=4,06 ms`, `p99=43,93 ms`, TPS `20,00`, `gc_ms=0`. `STRICT` 20 mesas: `p50=1,29 ms`, `p95=16,42 ms`, `p99=48,47 ms`, TPS `20,00`. |
| Limpieza de producción, `verifyReleaseJar` y reproducibilidad | **PASS** | 2 compilaciones limpias independientes produjeron exactamente `3.068.894` bytes y el mismo SHA-256 `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d`; `verifyReleaseJar` PASS en ambas. |
| Perfil shaders Sodium + Iris + Complementary Reimagined | **PARTIAL** | Verificado en Fase 5 (9/9 escenas 1080p PASS en RTX 5060); no re-ejecutado en esta pasada final sobre el cliente Fabric puro (sin cambios en el pipeline de renderizado). |
| Mods/cargadores externos no soportados (NeoForge, Forge, MC != 1.21.1, economías ajenas) | **NOT RUN** | Fuera de alcance; no se declara compatibilidad. |

---

## 2. Resumen de Defectos Encontrados y Corregidos

### Bloque 1 — Auditoría Obligatoria (`6e31ac6`)
- **AUDIT-01:** `mod_version` corregido de `4.2.0` a `4.3.0` en `gradle.properties`, `fabric.mod.json`, validación estricta `verifyReleaseJar`, log de arranque (`CobbleRoyale.modVersion()`) y prueba automática de versión interna + escaneo bytecode servidor (`ReleaseMetadataAndVersionTest`).
- **AUDIT-02:** `CasinoConfig` distingue campo `minigameWagers` ausente (aplica defaults adaptados a límites), mapa vacío explícito `{}` (respeta modo práctica), mapas personalizados y fallo seguro en `null`/malformados (`CasinoConfigTest`).
- **AUDIT-03:** `fabric.mod.json` restringe `cobbledollars` a `>=2.0.0 <3.0.0`; `CobbleDollarsAdapter` valida versión semántica (`Beta-5.1+`, `Beta-6.x`, `2.x`, rechazando `<5.1`, `Alpha`, `1.x`, `3.x`) y contrato ABI de métodos/interfaces antes de habilitar economía (`CobbleDollarsCompatibilityTest`).
- **AUDIT-04:** HUD económico autoritativo de 10 estados en `MinigameSession`, `GrandPresentationAdapter`, `GrandTableScreen` y `CasinoTableScreen`; cero restos de `"Free points"` / textos QA en los 435 claves EN/ES_ES/ES_MX; saldos privados excluidos de espectadores (`EconomicHudAndPrivacyTest`, `TranslationParityTest`).

### Bloque 2 — Auditoría Profunda Economía, 17 Motores y Privacidad (`10d4892`)
- **P0-1 (`MinigameSession`):** Crash NPE y evasión de forfeit al desmontar (`Shift`) o alejarse en `Hi-Lo`/`Mines`/`Red Dog` financiados → corregido con `effectiveActionTicks()` + publicación inmediata tras `pruneViewers()`.
- **P0-2 (`TableSession` + `CasinoEconomy`):** Exploit de reembolso completo de la ronda en Blackjack al desconectar/desmontar durante `DOUBLE`/`SPLIT` → corregido con pre-chequeo de saldo, ejecución incondicional de `onFunded` al confirmar débito y `resolveOrCancelPendingReservation` dirigido.
- **P2-1 (`CrashHandler` + `GrandPresentationAdapter`):** Multiplicador de Crash financiado ahora muestra `payout_permille` real en lugar de altitud visual.
- **P3-1 / P3-2 / P3-3:** Carrera `BusyException` en `submitRefund`, comprobación `finish_reason=crashed` en `CasinoEffects` e invariante defensivo de 1 carta visible en `GrandVisualState` para Blackjack `STATE_PLAYING`.

### Bloque 3 — Estabilidad de Cierre y Segunda Revisión Independiente (`41be6ac`)
- **SHUTDOWN-P1 (`CasinoEconomy.close()`):** `ConcurrentModificationException` en cierre con reembolsos pendientes (detectado en vivo durante benchmark) → snapshot en `ArrayList` y limpieza previa a `completeExceptionally`.
- **REV-01 (P1):** Verificación tri-estado `PlayerCheckpoint.checkOperationDurability` (`DURABLE_MATCH`/`DEFINITELY_UNAPPLIED`/`AMBIGUOUS_OR_CONFLICT`/`RETRY`) con comprobación `sameFile` y revalidación offline antes de cancelar una reserva.
- **REV-02 (P1):** `confirmAfterCheckpoint` retorna `CompletableFuture<Boolean>`, valida `journal.identity()` + `!w.ambiguous()` y `TableSession` aplica throttle de 20 ticks en `STRICT`.
- **REV-03 (P1):** `resolveOrCancelPendingReservation` usa `journal.snapshot()` (`firstOnly=false`) con guarda FIFO para que un crédito previo nunca oculte una reserva de Blackjack.
- **REV-04 / REV-05 (P2):** Adaptación de `defaultMinigameWagersForJson()` a límites personalizados `[min, max]` y permanencia de `request` en `reservations` hasta confirmar `cancelReservation`.
- **REV-06 / REV-07 / REV-08 (P3):** Recorte seguro de badges largos en cabecera de `GrandTableScreen`, formato de `crash.result` en `SHOWING` financiado con `payout_permille`, y soporte `Beta-N[.M[.P]]` + rechazo `Alpha` en `CobbleDollarsAdapter`.

Detalle completo por archivo y línea en [FINAL_CODE_AUDIT_V43.md](FINAL_CODE_AUDIT_V43.md) y cobertura exacta en [FINAL_AUDIT_COVERAGE_V43.csv](FINAL_AUDIT_COVERAGE_V43.csv).

---

## 3. Verificación de Reproducibilidad y Contenido del JAR (Secciones 13 y 17)

| Compilación | Directorio aislado | Java | `verifyReleaseJar` | Tamaño (bytes) | SHA-256 |
|---|---|---|---|---|---|
| Build 1 | `/tmp/cobble-royale-build-1` | OpenJDK `21.0.13.1` | **PASS** | `3.068.894` | `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d` |
| Build 2 | `/tmp/cobble-royale-build-2` | OpenJDK `21.0.13.1` | **PASS** | `3.068.894` | `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d` |
| Distribución | `dist/v4.3.0/cobble-royale-casino-4.3.0.jar` | — | Verificado `sha256sum -c` | `3.068.894` | `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d` |

Auditoría del contenido interno del JAR:
- `fabric.mod.json`: `"id": "cobbleroyale"`, `"version": "4.3.0"`, `"cobbledollars": ">=2.0.0 <3.0.0"`, `"icon": "assets/cobbleroyale/icon.png"`, `"environment": "*"`.
- `0` clases de `qa`, `gametest`, `test`, fixtures o mundos de prueba empaquetados.
- `0` credenciales, tokens, rutas personales, dumps ni logs.
- `0` referencias de bytecode a paquetes exclusivos de cliente en las `126` clases comunes/servidor (`ReleaseMetadataAndVersionTest`).
- `13` plantillas NBT, `31` manifiestos Grand, `15` archivos `.ogg` originales, `5` JSON de worldgen 1.21.1 y `3` tablas de traducción (`en_us`, `es_es`, `es_mx`, `435` claves cada una) verificados.

---

## 4. Comparativa de Rendimiento (`4.3.0` vs referencia)

| Escenario | Referencia previa | Medición `4.3.0` | Tipo de medición |
|---|---|---|---|
| RTX 5060 `art_showcase` (Fabric, 1900×1032 GUI 2) | `215,2 FPS` avg / `88,4 FPS` 1% low (Fase 7) | `207,4 FPS` avg (`4,82 ms`), `p95 5,95 ms`, `p99 11,47 ms`, `87,2 FPS` 1% low | Cliente físico real (`1.867` frames) |
| Servidor 20 mesas activas · `INSTANT` | `p99 5,49 ms` (Fase 5, 16 juegos / sin carga extendida) | `p50 1,20 ms`, `p95 4,06 ms`, `p99 43,93 ms`, TPS `20,00`, `30` saves (`1,04 ms` media), `gc_ms=0` | Jugadores simulados (`CasinoIdleBenchmark`) |
| Servidor 20 mesas activas · `STRICT` | `p99 101,14 ms` (Fase 5) | `p50 1,29 ms`, `p95 16,42 ms`, `p99 48,47 ms`, TPS `20,00`, `8` guardados vanilla (`133,96 ms` total) | Jugadores simulados (`CasinoIdleBenchmark`) |
| IA Hold’em 9 asientos (flop) | — | `36,76 µs` p50 / `132,25 µs` p99 (`20` seriales: `404,41 / 902,95 µs`) | Fixture aislado (`benchmarkCasinoFixtures`) |
| IA Omaha 6 asientos (flop) | `p99 2,94 ms` (20 seriales Fase 5) | `128,67 µs` p50 / `202,20 µs` p99 (`20` seriales: `2,50 / 2,82 ms`) | Fixture aislado (`benchmarkCasinoFixtures`) |

---

## 5. Recomendación Final

**APROBADO PARA DISTRIBUCIÓN ESTABLE (`4.3.0`).** El binario `cobble-royale-casino-4.3.0.jar` supera todos los criterios obligatorios del Release Gate sin bloqueos abiertos, mantiene retrocompatibilidad con mundos V4.2 y reproduce exactamente el mismo hash SHA-256 en compilaciones independientes. No se ha fusionado en `main` ni publicado automáticamente en plataformas externas.
