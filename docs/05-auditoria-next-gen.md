# Auditoría Técnica — Cobble Royale Casino (Next Generation Update · Fase 0)

**Rama de trabajo:** `feat/next-gen-update` (desde `main` `210d28f`)  
**Fecha de auditoría:** 2 de diciembre de 2026  
**Entorno verificado:** Linux x86_64, 12 CPUs, Eclipse Temurin Java 21.0.13.1+2-LTS, Minecraft 1.21.1, Fabric Loader 0.20.1, Fabric API 0.116.18+1.21.1, Cobblemon 1.8.4, CobbleDollars Beta-5.1 y Beta-6.1, `python3`, `ffmpeg`.  
**Limitaciones reales del entorno:** `blender` y `PIL` (`Pillow`) no están instalados en el sistema; no se ejecutan renders de Blender ni regeneración de PNG por Pillow sin dichas dependencias. Los mods externos Sodium, Iris, Lithium, FerriteCore e ImmediatelyFast no forman parte del entorno Gradle actual y no se declaran verificados en ejecución.

---

## 1. Línea base de pruebas y rendimiento (antes de cambios)

### Pruebas automatizadas
- `./gradlew clean build`: **PASS** (JUnit 5 + 8/8 GameTests + `verifyReleaseJar`).
- `./gradlew runGameTest -Pcobbledollars_release=NQdxKsW7` (CobbleDollars Beta-6.1): **PASS** (8/8 GameTests).
- `./gradlew --console=plain -PcasinoBenchmark runGameTest`: **PASS** (9/9 GameTests, 1 200 ticks medidos).

### Medición base de servidor (`CasinoIdleBenchmark`, 128 mesas inactivas, 0 GC)

| Par | Escenario | p50 MSPT | p95 MSPT | p99 MSPT | Máximo MSPT | Heap MiB | GC |
| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | Base (cuarzo) | 0,1368 | 0,2806 | 0,4081 | 1,0128 | 2034 | 0 |
| 1 | 128 mesas | 0,1460 | 0,2440 | 0,2841 | 0,4008 | 2042 | 0 |
| 2 | 128 mesas | 0,1303 | 0,2071 | 0,2333 | 0,2579 | 2046 | 0 |
| 2 | Base (cuarzo) | 0,0802 | 0,1565 | 0,1897 | 1,1989 | 2054 | 0 |
| 3 | Base (cuarzo) | 0,0781 | 0,1068 | 0,1377 | 0,1644 | 2062 | 0 |
| 3 | 128 mesas | 0,0808 | 0,1128 | 0,1438 | 0,2050 | 2066 | 0 |

---

## 2. Inventario de estado real por subsistema

| Subsistema | Estado real | Evidencia en código |
| --- | --- | --- |
| Motor de ruleta (`RouletteGame`, `RouletteLayout`, `RouletteBoardGeometry`) | Completo y verificado | 157 apuestas europeas / 158 americanas, invariante 36/37 y 36/38 en `RouletteGameTest`. Falta simulador estadístico educativo y comparador EU vs US. |
| Motor de blackjack (`BlackjackRound`) | Completo y verificado | 6 mazos, crupier planta en 17 blando, 3:2, hit/stand/double/split, `BigInteger`. Falta modo educativo sin saldo y FSM de crupier. |
| Motor de tragamonedas (`SlotGame`, `SlotPayline`, `SlotRules`) | Implementado 5 líneas (95,691 % RTP) | `SlotGameTest` verifica las 5 líneas y el empaquetado 3×3 en 27 bits. Documentación antigua en `docs/games/` sigue describiendo 1 línea (94,5913 %). Falta modo demostración sin saldo. |
| Motor de póker (`HoldemRound`, `PokerHandRank`, `HoldemAi`) | Parcial para IA y práctica | `HoldemRound` y `PokerHandRank` son sólidos; `HoldemAi` (168 LOC) es una única heurística sin perfiles, sin estados explícitos, sin explicaciones post-mano y sin modo entrenamiento sin CobbleDollars. |
| Economía y persistencia (`CasinoEconomy`, `CasinoJournal`, `CobbleDollarsAdapter`) | Completo y robusto | Journal con CRC + `fsync`, marcador NBT `PlayerWitness`, `BigInteger`, modo `INSTANT` y `STRICT` (ADR-007). Faltan controles admin por juego, modo solo-demo y límites de sesión. |
| Interfaz (`CasinoTableScreen.java` — 1 364 LOC) | Funcional pero monolítica | Concentra estado, parseo, diseño, widgets, teclado/ratón, red y render en una sola clase. Falta separación en Design System reutilizable y opción explícita de movimiento reducido. |
| Renderizado 3D (`CasinoTableRenderer.java` — 563 LOC) | Funcional con asignaciones por cuadro | Crea `new Pocket(...)`, `Bet.straight(...)` y `Mesh` cada frame; mascota básica sin FSM de personaje; ruleta americana poco diferenciada de europea en materiales. |
| Audio (`CasinoEffects.java`, `sounds.json`, `tools/generate_casino_sounds.py`) | Básico (4 sonidos) | Solo `slots_turn`, `wheel_turn`, `cards_deal`, `round_end`; sin clic UI, fichas, volteo de carta, ni volumen/silencio independiente del mod. |
| Benchmarks (`CasinoIdleBenchmark.java`) | Solo 128 mesas inactivas | No cubre 1/16/64/128 mesas, mesas activas, espectadores, ni coste de decisión de agentes IA. |

---

## 3. Problemas identificados, prioridades, soluciones, riesgos y pruebas

| ID | Prioridad | Problema y evidencia | Solución propuesta | Riesgo | Pruebas necesarias |
| --- | --- | --- | --- | --- | --- |
| **AUD-01** | P0 | `docs/games/slots-roulette.md` y `docs/games/balance.md` describen tragamonedas de 1 línea (94,5913 %) y espera obligatoria de 5 min, desalineados con `SlotRules` v4 y `ADR-007`. | Actualizar ambos documentos con la matemática real de 5 líneas (95,691 %), modo `INSTANT`/`STRICT`, y guía de modos de práctica. | Bajo | Revisión contra `SlotGameTest` y `CasinoConfigTest`. |
| **AUD-02** | P0 | `CasinoTableScreen.java` (1 364 LOC) acopla estado, parseo, layout, controles, entrada y red en un único archivo. | Refactorizar en Design System modular: `TableUiState`, `TableClientBridge`, `CasinoUiComponents`, `GameScreenView` + vistas/paneles especializados y preferencia de movimiento reducido. | Medio (regresión UI) | `TablePanelLayoutTest` ampliado (pequeño, 720p, 1080p, 1440p, 4K) + pruebas de `TableUiState`. |
| **AUD-03** | P0 | `HoldemAi.java` carece de perfiles diferenciables, estados explícitos, explicaciones educativas, historial reproducible y modo entrenamiento sin CobbleDollars. | Crear paquete modular `com.xshonsi.cobbleroyale.ai` en Java puro con `PokerAgent`, 5 perfiles (`BEGINNER`, `CONSERVATIVE`, `BALANCED`, `UNPREDICTABLE`, `ADVANCED`), presupuesto acotado con respaldo, explicador post-mano (`HandExplanation`), historial reproducible y modo práctica sin saldo en servidor/cliente. | Medio (invariantes de fichas) | `PokerAgentSuiteTest` (legalidad, privacidad sin cartas ocultas, reproducibilidad, conservación, diferenciación estadística, presupuesto de tiempo). |
| **AUD-04** | P1 | Faltan modos educativos/demostración sin CobbleDollars en Blackjack, Slots y Ruleta (simulador estadístico y comparador EU vs US). | Añadir `PracticeSession` / modo demo en `TableSession` (0 mutaciones de `CasinoEconomy`), guía interactiva de Blackjack (blanda/dura/ases/split), simulador estadístico puro de ruleta (`RouletteSimulator`) con comparativa EU 97,30 % vs US 94,74 %, y modo demo en tragamonedas. | Medio (aislar economía real) | Pruebas unitarias de `BlackjackTutor`, `RouletteSimulator`, y verificación de que el modo práctica nunca invoca `CasinoEconomy`. |
| **AUD-05** | P1 | Sin arquitectura de personajes/crupieres con máquina de estados finitos (`IDLE`, `LOOK_AT_PLAYER`, `INTERACT`, `EXPLAIN`, `DEAL_CARDS`, `RETURN_TO_POSITION`). | Crear `CasinoCharacterFsm` (Java puro, sin pathfinding continuo, pausado sin jugadores cercanos) integrado en `CasinoTableRenderer` (animaciones de crupier/anfitrión/operador) y guía localizada en pantalla. | Bajo | `CasinoCharacterFsmTest` (transiciones coherentes y reposo sin jugadores). |
| **AUD-06** | P1 | `CasinoTableRenderer` y `CasinoBlockEntity` realizan asignaciones evitables por frame/tick (`new Pocket`, `Bet.straight`, `stream().mapToInt`, `List.copyOf` en colecciones vacías). | Cachear `Pocket[38]`, índices de rueda y anchors `straight` en tablas estáticas; evitar streams/copias en ticks ociosos; ampliar benchmarks a 1/16/64/128 mesas + activas + IA. | Bajo | Benchmark comparativo antes/después con `-PcasinoBenchmark runGameTest` y micro-benchmark JUnit de agentes IA. |
| **AUD-07** | P1 | Controles administrativos incompletos (`CasinoConfig`): no permite desactivar juegos concretos, forzar modo solo demostración ni limitar rondas por sesión. | Añadir `disabledGames`, `demoOnlyMode`, `maxRoundsPerSession`, `pokerAiDefaultProfile` y `soundVolume`/`soundEnabled` en `CasinoConfig` (esquema v5 con migración desde v0–v4) + subcomandos `/casino admin`. | Medio (compatibilidad config) | `CasinoConfigTest` (migraciones v1/v2/v3/v4→v5), pruebas de rechazo en `TableSession` y pruebas de permisos admin. |
| **AUD-08** | P2 | Audio limitado a 4 cues; faltan sonidos de clic UI, fichas, volteo de carta y control de volumen/silencio independiente. | Ampliar `tools/generate_casino_sounds.py` con `ui_click`, `chip_place`, `card_flip`, regenerar `.ogg` con `ffmpeg`, registrar en `sounds.json` y `CasinoEffects` con volumen/activación configurable. | Bajo | `verifyReleaseJar` valida todos los `.ogg` y `sounds.json`; `TranslationParityTest` valida subtítulos en `en_us`/`es_es`/`es_mx`. |
| **AUD-09** | P2 | Identidad visual diferenciada entre Ruleta Europea y Americana y modelos Blockbench exportados sincronizados. | Diferenciar paletas de madera/latón/fieltro entre EU (caoba + esmeralda + latón) y US (ébano/nogal + burdeos/esmeralda + cobre dorado) en renderizador y UI; validar exportación `.bbmodel` con `tools/export_casino_blockbench.py`. | Bajo | Ejecución verificada de `export_casino_blockbench.py` + `CasinoWorldTest`. |
