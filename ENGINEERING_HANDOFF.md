# ENGINEERING HANDOFF — Cobble Royale Casino

**Responsable de ingeniería:** Antigravity  
**Destinatario de coordinación:** Codex (arte 3D, Blockbench/Blender, texturas, UI 2D/3D, renderizado cliente, animaciones)  
**Rama base (publicada en GitHub):** `integration/production-release` (`bf1d40d15ac1516e586a23d2607e9b146f66fad8`)  
**Rama de ingeniería:** `engineering/production-hardening`  
**Rama esperada de Codex:** `design/3d-final-overhaul` (desde `integration/production-release`)  
**Rama de integración futura (pendiente de entrega de Codex):** `integration/final-release` (no creada ni fusionada aún)

---

## 1. Garantía de frontera de archivos (0 conflictos con arte/UI)

Esta rama **no modifica** ningún archivo perteneciente al ámbito de Codex:
- `src/client/**` — **0 archivos modificados**
- `src/main/resources/assets/cobbleroyale/models/**` — **0 archivos modificados**
- `src/main/resources/assets/cobbleroyale/blockstates/**` — **0 archivos modificados**
- `src/main/resources/assets/cobbleroyale/textures/**` — **0 archivos modificados**
- `art/**` y `tools/**` — **0 archivos modificados**

---

## 2. Resumen de cambios funcionales de ingeniería

1. **Descomposición arquitectónica de `TableSession`**:
   - Extraídos `RouletteBetLedger` (libro de apuestas de ruleta con historial undo acotado a 128 entradas/jugador y caché LRU de repetición a 64 jugadores) y `TableSnapshotBuilder` (proyección pura v2 con privacidad estricta de cartas).
   - Corregida la duplicación de `aiLastAction` en los snapshots de Póker: el historial `pokerHistoryLog` ya incluía la jugada de la IA y antes se emitía dos veces en cada snapshot.
2. **Ciclo de vida de sesiones, asientos y seguridad multijugador**:
   - `CasinoServer` mantiene registro centralizado de sesiones (`registeredTables`) y asientos activos (`seatedTables`): impide doble asiento simultáneo entre dos mesas, libera asiento/vista inmediatamente al desconectar o cambiar de dimensión (`onPlayerLeave`) aunque la pantalla estuviera cerrada, y cierra ordenadamente todas las sesiones antes de cerrar la economía en apagado.
   - Bloqueado `leave` mientras hay una reserva económica en vuelo (`FUNDING` o `DOUBLE`/`SPLIT` `pending`).
   - Al salir (`leave`) durante `LOBBY`/`BETTING`, las apuestas propuestas no financiadas se limpian de inmediato (borrando fichas 3D en mundo y devolviendo la mesa a `LOBBY` si no quedan apuestas).
   - Añadido watchdog de seguridad en fase `SAVING` y respaldo automático de IA (`holdem.timeout()`) ante excepciones imprevistas.
   - Añadido rate-limiting en `TableSession.interact()` (cooldown de 2 ticks salvo solicitud de asiento) y rechazo de acciones de jugadores muertos, eliminados o espectadores.
   - Corregido `recordRealRound()` para que no consuma cuota `maxRoundsPerSession` si una ronda de póker multijugador se aborta por falta de un segundo jugador financiado.
   - Aplicado `maximumWager.min(maximumRoundTotal)` también a juegos de apuesta única (Slots, Blackjack, Póker).
3. **Economía virtual, journal y configuración**:
   - `CasinoJournal` expone contador atómico `hasPendingOperations()` y `diagnostics()` de solo lectura.
   - `CasinoEconomy.tick()` incorpora ruta rápida sin asignaciones ni trabajo en hilo auxiliar cuando no existen operaciones pendientes ni verificaciones de entrada (`onJoin`), más guardia fail-closed frente a saldos negativos corruptos del proveedor y `diagnostics()` de solo lectura.
   - `CasinoConfig.write()` añade fallback si `ATOMIC_MOVE` no está soportado por el sistema de archivos y registra aviso si `disabledGames` contiene IDs desconocidos.
   - Nuevos comandos OP nivel 2: `/casino admin diagnostics` y `/casino admin recover` (solo reinicia mesas bloqueadas reembolsando vía journal, nunca altera dinero ni revela cartas).
4. **Motores de juego e IA**:
   - `PokerHandRank`: nuevo evaluador O(N) de 5–7 cartas sin asignaciones (`bestScoreOf`), verificado contra oráculo de fuerza bruta sobre 10.000 manos aleatorias; `HoldemRound` añade guardia defensiva de conservación en botes secundarios.
   - `ProfilePokerAgent`: cálculo `safeRatio` inmune a desbordamiento de `Double.MAX_VALUE` con `BigInteger` arbitrarios, soporte multi-oponente en Monte Carlo de `ADVANCED` y caché estática por perfil en `TableSession`.
   - `BlackjackRound`: bandera `finished` explícita y límites superiores en `Rules`; `SlotRules`/`SlotGame` y `RouletteRules`: cotas de multiplicadores y `Math.addExact` anti-desbordamiento.
5. **Multibloque y persistencia NBT**:
   - `CasinoBlocks`: `PushReaction.BLOCK` en mesas compactas y en las 16 partes de `GrandRouletteBlock` (inmunes a pistones).
   - `GrandRouletteBlock`: guarda anti-reentrancia en `clearMultiblock` (O(16) en lugar de O(256)) y comprobación `level.isLoaded(target)` en bordes de chunks.
   - `CasinoBlockEntity`: verificación de espacio libre sobre taburetes de ruleta grande antes de montar; sanitización estricta de NBT cargado (`RouletteHistory` ≤ 12 filtrando `37`/`00` en Europea, `RouletteChips` ≤ 288 validando `Bet.fromId`, y clamping de campos visuales).

---

## 3. Contratos compartidos que Codex debe respetar

### 3.1 Protocolo cliente-servidor v2 (SIN cambios de formato binario)
- `CasinoNetworking.PROTOCOL_VERSION = 2` sin cambios.
- Canales intactos: `cobbleroyale:table_action_v2`, `cobbleroyale:table_snapshot_v2`, `cobbleroyale:table_visual_snapshot_v2`, `cobbleroyale:table_notice_v2`.
- Límites wire intactos: `MAX_LINES = 64`, `MAX_CONTROLS = 64`, `MAX_CARDS = 21`, `MAX_ROULETTE_CHIPS = 288`, `MAX_ROULETTE_HISTORY = 12`, `MAX_COLOR_INDEX = 15`.

### 3.2 Claves `TableText` y `TableControl` consumidas por `TableUiState` y vistas 2D
Todos los IDs de control y claves de estado existentes se conservan exactamente iguales:
- Controles: `join`, `leave`, `close`, `bet`, `deal_now`, `practice_toggle`, `hit`, `stand`, `double`, `split`, `fold`, `check`, `call`, `raise`, `all_in`, `poker_mode_ai`, `poker_mode_1v1`, `poker_mode_open`, `poker_ai_cycle`, `roulette_bet`, `roulette_undo`, `roulette_clear`, `roulette_repeat`, `roulette_double`.
- Reglas y estados emitidos por servidor: `slots.rule` (`symbolId`, `tripleMultiplier`), `blackjack.active_hand` (`activeIndex` **0-based**, `handCount`), `blackjack.dealer_score`, `blackjack.own_score`, `poker.blinds`, `poker.dealer`, `poker.mode.*`, `poker.ai_profile.*`, `poker.street.*`, `poker.seat.*`, `poker.cards`, `poker.ai_*`.
- **Privacidad garantizada en servidor**:
  - En Blackjack, mientras la mano no ha finalizado, `Cards.shared()` contiene solo la carta descubierta del crupier (`hiddenDealerCard == true`).
  - En Póker, `Cards.own()` y `poker.cards` contienen únicamente las cartas del destinatario (o manos no retiradas en showdown). El cliente nunca debe asumir acceso a cartas ocultas.

### 3.3 Contrato 3D con `CasinoBlockEntity`, `GrandRoulettePart` y `CasinoTableRenderer`
- **Campos visuales sincronizados en `CasinoBlockEntity`**:
  - `visualPhase()` (`0` reposo, `1` animando/jugando, `2` mostrando resultado)
  - `visualTicks()`, `visualDuration()`, `visualResult()`
  - En Slots: `visualResult()` es un grid 3×3 empaquetado (`SlotGame.GRID_PACK_FLAG = 1 << 27`, decodificado vía `SlotGame.unpackCell(encoded, reel, row)`).
  - En Ruleta: `visualResult()` es el número de casilla (`0..36` Europea, `0..37` Americana donde `37` = `00`). `CasinoTableRenderer` mapea este número con `RouletteGame.wheelOrder(american).indexOf(new Pocket(result))`, manteniendo consistencia exacta entre servidor y ángulo final de rueda.
  - `rouletteChips()` (`WorldChip(betId, colorIndex, amount)`) y `rouletteHistory()` (máx. 12 enteros más reciente primero).
- **Multibloque 5×2 (`GrandRoulettePart`) y colisiones (`CasinoFurnitureShapes`)**:
  - Controlador único: `WHEEL_FL` (`lx=0, lz=0`), único bloque con `CasinoBlockEntity` y ticker.
  - Las 10 partes de mesa (`lx=0..4, lz=0..1`) y 6 taburetes (`STOOL_0..5`) conservan exactamente sus coordenadas locales y `PushReaction.BLOCK`.
  - Los 6 bloques decorativos (`CasinoDecorBlock`: `velvet_chair`, `high_back_chair`, `dealer_stool`, `art_deco_lamp`, `casino_counter`, `royale_automaton`) siguen teniendo **0 BlockEntities**; no añadir `BlockEntity` a piezas estáticas salvo necesidad funcional acordada.

### 3.4 Nuevas traducciones funcionales añadidas (`en_us`, `es_es`, `es_mx`)
- `casino.cobbleroyale.command.diagnostics`
- `casino.cobbleroyale.command.recover`
(Nota para Codex: al fusionar `lang/*.json`, conservar estas dos claves junto con cualquier ajuste de copia UI.)

---

## 4. Clases modificadas o añadidas en esta rama

- **Core / Comandos / Config**: `CobbleRoyale.java`, `CasinoConfig.java`
- **Motores de juego**: `PokerHandRank.java`, `HoldemRound.java`, `BlackjackRound.java`, `SlotRules.java`, `SlotGame.java`, `RouletteRules.java`
- **IA**: `ProfilePokerAgent.java`
- **Economía y journal**: `CasinoEconomy.java`, `CasinoJournal.java`
- **Sesiones**: `CasinoServer.java`, `TableSession.java`, `RouletteBetLedger.java` *(nuevo)*, `TableSnapshotBuilder.java` *(nuevo)*
- **Bloques / Mundo**: `CasinoBlocks.java`, `GrandRouletteBlock.java`, `CasinoBlockEntity.java`
- **Traducciones**: `en_us.json`, `es_es.json`, `es_mx.json`
- **Pruebas, benchmarks y CI**: `CasinoHardeningGameTest.java` *(nuevo)*, `CasinoIdleBenchmark.java`, `RouletteBetLedgerTest.java` *(nuevo)*, `TableSnapshotBuilderTest.java` *(nuevo)*, `PokerHandRankTest.java`, `HoldemRoundTest.java`, `BlackjackRoundTest.java`, `SlotGameTest.java`, `RouletteGameTest.java`, `AiArchitectureTest.java`, `CasinoJournalTest.java`, `.github/workflows/build.yml`

---

## 5. Observaciones visuales / UI para Codex (no modificadas por Antigravity)

1. **`screen.cobbleroyale.slots.paytable_lines` (`Max ×200`)**: la cadena traducida muestra `Max ×200` de forma estática, que coincide con la configuración por defecto (`STAR = ×40 × 5 líneas = ×200`), pero si un administrador cambia los multiplicadores en `config/cobbleroyale.json`, `SlotsTableView` ya recibe las reglas reales vía `TableUiState.slotPaytable()` y podría calcular `5 * maxMultiplier` dinámicamente en `SlotsTableView` durante el overhaul visual.
2. **Historial de acciones en Póker**: al eliminarse la emisión duplicada de `aiLastAction`, `TableUiState.actionHistory()` recibe ahora cada jugada exactamente una vez (sin entradas repetidas en el panel de historial de `PokerTableView`).
3. **Verificación visual cliente pendiente**: no se ejecutó cliente gráfico en este entorno headless; tras el overhaul de Codex deberá validarse en cliente real con **Sodium** e **Iris** (y comprobar `verify_casino_art.py`).

---

## 6. Pruebas y benchmarks disponibles

```bash
# Compilación completa, 189 JUnit, 26 GameTests (Beta-5.1) y verifyReleaseJar
./gradlew clean build

# Compatibilidad CobbleDollars Beta-6.1 (26 GameTests)
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest

# Benchmarks (128 pareado, escalado 1/10/50/100/250, 12 mesas activas + IA)
./gradlew -PcasinoBenchmark=true runGameTest

# Validador de arte y recursos
python3 tools/verify_casino_art.py --baseline 210d28f
```

## 7. Trabajo pendiente para integración final

1. Esperar entrega de Codex en `design/3d-final-overhaul` + `ART_HANDOFF.md`.
2. Crear `integration/final-release` fusionando `engineering/production-hardening` y `design/3d-final-overhaul` revisando cada conflicto manualmente (especialmente `lang/*.json` y `CHANGELOG.md`).
3. Re-ejecutar `./gradlew clean build`, `./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest`, `./gradlew -PcasinoBenchmark=true runGameTest` y `python3 tools/verify_casino_art.py --baseline 210d28f`.
4. Validación visual en cliente gráfico real con Sodium e Iris antes de solicitar autorización para release o merge a `main`.
