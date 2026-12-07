# Mapa de los 17 motores

Base `21059b9bb58e6cd3d77acef81933c041a6e7232b` de la fase 2C. Graphify localizó sesiones, motores, RNG, evaluadores y handlers. Se cotejaron los símbolos con Serena y los registros de producción. Los clásicos se registran como `GameKind`. Los otros doce se asocian a `MinigameId` en `V3MinigameBootstrap`.

## Rutas compartidas

- **Clásicos.** `CasinoBlockEntity` y `CasinoNetworking` delegan en `TableSession`. El servidor valida jugador, asiento, alcance y revisión. `TableSession` controla `LOBBY → BETTING → FUNDING → PLAYING → SAVING → ANIMATING → SHOWING` según el juego y publica `TableVisualSnapshot` y el estado visual Grand. El resultado del motor se fija antes de animar. La sesión conserva la economía y reglas de la ronda iniciada.
- **Grand.** `MinigameBlockEntity` y `MinigameNetworking` delegan en `MinigameSession`. La sesión liga las acciones a ID de sesión, juego y revisión. El handler implementa las fases a través de `MinigameSessionContext`, y la capa de liquidación agrega los estados de financiación y guardado. Los handlers construyen `MinigameProjection`. `MinigameSnapshotPayload` y `MinigameEconomySnapshotPayload` conservan la separación público/privado. El bloque visual recibe los datos necesarios para la animación.
- **Economía.** Las dos sesiones usan `CasinoEconomy → CasinoJournal` para reservas, resultados y reembolsos. La práctica se liquida en memoria. Grand puede exigir consentimiento de grupo para confirmar los participantes y el importe. `RngService` provee draws acotados, `Deck` baraja cartas y `PokerHandRank` comparte la evaluación de cinco cartas entre Hold’em, Stud y Omaha. [Integridad](../ECONOMY_INTEGRITY_V43.md) · [Grafo](GRAPHIFY_SUMMARY.md)

## Motores, pruebas y contratos

Las clases mencionadas de motores y handlers se ubican en `src/main/java/com/xshonsi/cobbleroyale/game`. Los clásicos usan el handler de sesión indicado arriba. Los contratos visuales de la tabla corresponden a campos que la animación recibe de la sesión o proyección.

| N.º | Juego | Motor y reglas | Controlador y transiciones propias | Prueba del motor o contrato visual |
| ---: | --- | --- | --- | --- |
| 01 | Slots | `SlotGame`, `SlotRules`, `SlotPayline` | `TableSession` apuesta, financia y calcula la cuadrícula antes de mostrar | `SlotGameTest`; cuadrícula, líneas y premio |
| 02 | Blackjack | `BlackjackRound`, `Deck`, reglas de mesa | `TableSession` turnos, financiación adicional y resultado del crupier | `BlackjackRoundTest`; manos, mano activa y carta oculta |
| 03 | Ruleta europea | `RouletteGame`, `RouletteRules`, `RouletteLayout`, `Bet` | `TableSession` y `RouletteBetLedger` apuestan, cierran, liquidan y registran historia | `EuropeanRouletteAuditTest`; casilla, fichas y rueda |
| 04 | Ruleta americana | Motor compartido con rueda de 38, geometría y reglas de doble cero | `TableSession` y `RouletteBetLedger` conservan el ID 37 de 00 | `AmericanRouletteAuditTest`; historial 0/00 en codec |
| 05 | Texas Hold’em | `HoldemRound`, `Deck`, `PokerHandRank` | `TableSession` ciegas, calles, turnos, abandono y showdown | `HoldemRoundTest` y `PokerHandRankTest`; cartas públicas y mano del destinatario |
| 06 | Coin Flip | `CoinFlipRound` | `CoinFlipHandler` cara/sello, tirada y revelado | `CoinFlipTest`; cara visible al revelarse |
| 07 | Hi-Lo | `HiLoRound`, `Deck` | `HiLoHandler` inicial, elección, carta siguiente y cobro | `HiLoTest`; carta actual, historial y escalera |
| 08 | Chuck-a-Luck | `ChuckALuckRound` | `ChuckALuckHandler` selección por asiento, tirada y liquidación | `ChuckALuckTest`; dados y aciertos individuales |
| 09 | Red Dog | `RedDogRound`, `Deck` | `RedDogHandler` muestra extremos, recibe decisión y revela la tercera | `RedDogTest`; extremos, intervalo y tercera carta |
| 10 | Fan-Tan | `FanTanRound` | `FanTanHandler` selección, cuenta y resto | `FanTanTest`; cuenta visible y sector final |
| 11 | Andar Bahar | `AndarBaharRound`, `Deck` | `AndarBaharHandler` carta objetivo, selección y alternancia de bandejas | `AndarBaharTest`; cartas ya repartidas por bandeja |
| 12 | Boule | `BouleRound`, `BouleSector` | `BouleHandler` sector, giro y revelado | `BouleTest`; posición de bola e historial |
| 13 | Caribbean Stud | `StudRound`, `PokerHandRank` | `StudHandler` reparto, decisión, calificación y resolución | `StudTest`; mano propia, muestra del crupier y revelado |
| 14 | Mines | `MinesRound` | `MinesHandler` activa, revela, cobra o pierde | `MinesTest`; celdas visibles y derrota |
| 15 | Limbo | `LimboRound` | `LimboHandler` objetivo, vuelo del dial y resultado | `LimboTest`; objetivo y multiplicador revelado |
| 16 | Crash | `CrashRound` | `CrashHandler` lobby, vuelo, retiros, choque y final | `CrashTest`; multiplicador visible, choque oculto durante vuelo |
| 17 | Omaha | `OmahaRound`, `OmahaHandEvaluator`, `PokerHandRank` | `OmahaHandler` modos, calles, bots, retiro y liquidación | `OmahaTest`; cuatro privadas, comunitarias y showdown |

Las dependencias de callbacks, registro Fabric y funciones de proyección se cotejaron en código. El grafo no prueba privacidad, retorno matemático ni comportamiento de red.
