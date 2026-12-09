# Changelog — Cobble Royale V4.3.0

Todos los cambios verificados sobre `4.2.0` para el lanzamiento estable **`4.3.0`** (Minecraft `1.21.1`, Fabric, Java `21`, Cobblemon `1.8.4`, CobbleDollars `Beta 5.1` y `Beta 6.1`).

---

## [4.3.0] — Lanzamiento estable certificado

### Certificación final y endurecimiento (Fase 8 · `release/v4.3`)
- **Versionado y metadatos (`AUDIT-01`):** Actualizada la versión del mod a `4.3.0` en Gradle, `fabric.mod.json`, nombre de artefacto (`cobble-royale-casino-4.3.0.jar`), logs de arranque y pruebas automáticas de verificación de JAR y aislamiento de bytecode servidor.
- **Configuración segura esquema 6 (`AUDIT-02`, `REV-04`):** `CasinoConfig` distingue ahora entre `minigameWagers` ausente (inyecta defaults adaptados automáticamente a `[minimumWager, maximumWager]`), `{}` explícito (respeta modo práctica) y valores `null`/malformados (rechazo fail-closed con diagnóstico).
- **Compatibilidad estricta con CobbleDollars (`AUDIT-03`, `REV-08`):** Predicado `>=2.0.0 <3.0.0` en `fabric.mod.json` más verificación en arranque de versión (`Beta-5.1+`, `Beta-6.x`, `2.x`) y contrato ABI de `CobbleDollarsPlayer`/`PlayerWitness` (`Availability.PROVIDER_INCOMPATIBLE` fail-closed).
- **HUD económico autoritativo de 10 estados (`AUDIT-04`, `REV-06`):** Distinción explícita entre disponible, práctica, financiando, guardando, iniciando, deshabilitado, pausado, error de almacenamiento, proveedor ausente e incompatible. Eliminados por completo los restos de `"Free points"` en EN/ES_ES/ES_MX (`435` claves); saldos privados visibles únicamente para el jugador sentado; recorte seguro en cabecera para etiquetas largas.
- **Correcciones críticas de juego y economía (`P0`, `P1`, `P2`, `P3`):**
  - Corregido crash NPE y evasión de forfeit al desmontar (`Shift`) o salir de rango durante `Hi-Lo`, `Mines` y `Red Dog` financiados (`MinigameSession`).
  - Corregido exploit de reembolso completo de la ronda en Blackjack al abandonar durante `DOUBLE`/`SPLIT` (`TableSession`, `CasinoEconomy`).
  - Corregida `ConcurrentModificationException` en `CasinoEconomy.close()` al detener el servidor con reembolsos pendientes.
  - Verificación tri-estado `PlayerCheckpoint.checkOperationDurability` (`DURABLE_MATCH`/`DEFINITELY_UNAPPLIED`/`AMBIGUOUS_OR_CONFLICT`/`RETRY`) con comprobación `sameFile` (`REV-01`), confirmación real `CompletableFuture<Boolean>` + throttle 20 ticks en `STRICT` (`REV-02`), guarda FIFO sobre `journal.snapshot()` (`REV-03`) y retención segura en `reservations` hasta confirmar cancelación (`REV-05`).
  - Corregida la proyección de Crash financiado para mostrar el multiplicador real de pago CobbleDollars (`payout_permille`) durante vuelo y resultado (`P2-1`, `REV-07`).
  - Corregido el disparador de efectos/sonido de choque en `CasinoEffects` (`finish_reason=crashed`) y reforzado invariante visual de carta oculta de Blackjack en `GrandVisualState`.
- **Nuevas suites de certificación:** Recuperación física con `SIGKILL` multi-proceso (`PhysicalCrashRecoveryCertificationTest`), laboratorio real de migración V4.2→V4.3 (`RealV42MigrationCertificationTest`), `ReleaseMetadataAndVersionTest`, `CasinoConfigTest`, `CobbleDollarsCompatibilityTest`, `EconomicHudAndPrivacyTest`, `AuditHardeningRegressionTest` y 3 nuevos GameTests P0 reales (`522` JUnit + `82` GameTests por perfil).

### Dirección de arte AAA y renovación visual Pokémon (Fase 7)
- **Sistema de diseño UI Art Déco Pokémon Luxury:** Rediseñadas las 17 interfaces y las 5 variantes compactas (`RoyalePalette`, `GameTheme`, `RoyaleChrome`, `RoyaleButton`, `CardRenderer`, `GrandTableScreen`, `CasinoTableScreen`) con atlas 2D originales y títulos bilingües EN/ES.
- **31 modelos 3D Grand, 14 familias de mobiliario y 5 compactos:** Identidad Pokémon diferenciada para los 17 juegos (Ruleta Europea Poké Ball vs Ruleta Americana Ultra Ball, Pokédex Royale Slots, Reactor Psíquico Limbo, Simulador Celestial Crash, Bóveda Cristalina Mines, etc.), con **31 `.bbmodel`** editables y validación en Blender 5.3.0 Cycles.
- **Animaciones, VFX y audio original:** Curvas de animación amortiguadas sin asignaciones por frame, partículas elementales acotadas solo en mesas activas y **15 pistas de sonido `.ogg` originales** con subtítulos EN/ES.
- **CobbleDollars por defecto en los 17 juegos:** Activadas entradas predeterminadas en las 12 mesas Grand (`100 CD` en 11 juegos, `1.000 CD` en Omaha) junto a los 5 clásicos.

### Rediseño arquitectónico interior (Fase 6.5)
- **Grand Royale Palace (`96×28×96`, `197` anclajes, `28` mesas)** y **Salon Royale (`48×23×56`, `79` anclajes, `15` mesas):** Reorganizados en zonas temáticas simétricas (recepción monumental, plaza central con fuente Poké Ball, salón de póker, ruletas, cartas, juegos rápidos, arcade, barras y salones VIP) preservando `13` plantillas NBT compatibles con Minecraft 1.21.1.

### Generación natural, motor de estructuras y rollback transaccional (Fase 6)
- **Generación natural nativa 1.21.1:** Integración completa de `Grand Royale Palace` y `Salon Royale` con registros/sets/biomas 1.21.1, separación inter-casino determinista, exclusión de aldeas y estructuras de superficie de Cobblemon 1.8.4 y validación de huella completa. Permanece **desactivada por defecto** (`v3NaturalGenerationEnabled: false`).
- **Motor de estructuras endurecido:** Ciclo transaccional completo con `CompactVolumeSnapshot` (`-71,5 %` tiempo en Palace, `-60,6 %` en Salón), rollback exacto de bloques/NBT/inventarios/entidades sin duplicaciones y aislamiento por actor en confirmaciones administrativas (`ConfirmationActor`, `/casino admin structure remove|status`).

### Rendimiento, seguridad multijugador, motores y diario económico (Fases 2–5)
- **Economía y diario `CROYALE2`:** Compactación atómica segura con checkpoints segmentados CRC32C, agrupación de `fsync` en worker dedicado (9,3× throughput aislado), preservación de testigos y estadísticas ante reinicios y suspensión limpia en `PAUSED`.
- **Seguridad multijugador y privacidad:** Privacidad estricta de manos ocultas/minas/punto de choque, capacidad completa de asientos en mesas grandes (`Crash` 6, `Boule` 6, `Chuck-a-Luck` 4, `Fan-Tan` 4), límite de tasa global y protección de rondas activas en `/casino admin recover`.
- **Optimización:** Carga de manifiestos `-73,8 %`, asignaciones de IA Omaha `420 KB → 5,8 KB` por decisión, renderizado Grand optimizado sin asignaciones de matriz por cara (`207,4 FPS` promedio en RTX 5060).
