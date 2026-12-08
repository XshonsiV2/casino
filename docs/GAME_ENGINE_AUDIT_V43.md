# Auditoría de motores V4.3

Base de la fase 3 `21059b9`. Las pruebas de motores, protocolo, guardado y servidor verifican fronteras distintas. La matriz indica los límites por juego. [Mapa](architecture/GAME_ENGINE_MAP_V43.md) · [Matriz](GAME_TEST_MATRIX_V43.csv) · [Reglas](GAME_RULES_V43.md) · [Laboratorio](GAME_MATH_V43.md)

## 3A · clásicos

### 01 · Slots

Se inspeccionaron `SlotGame`, `SlotRules`, `SlotResult`, el resultado autoritativo en `TableSession`, el estado visual y su consumo en pantalla y gabinete. El cliente reconstruía triples a partir de la cuadrícula y podía iluminar una línea inactiva, omitir un par pagado o mostrar como ganadora una combinación con pago cero. El servidor incluye ahora la máscara de las líneas liquidadas y la señal de tres nueves dorados en una línea pagada. La cuadrícula, las reglas de pago y el codec conservan su formato. Un estado antiguo sin máscara conserva su interpretación visual anterior. El fixture determinista de una línea activa comprueba la diferencia entre un par pagado y un triple dorado inactivo. El GameTest coteja máscara y contador al liquidar. La inspección gráfica del gabinete no se ejecutó.

### 02 · Blackjack

Se inspeccionaron `BlackjackRound`, `Deck`, `ScriptedDeck`, la reserva adicional en `TableSession.play/fund` y la proyección del crupier. El test previo de agotamiento podía finalizar sin cruzar el límite del zapato. La nueva secuencia reparte 54 cartas con un mazo configurado y exige dos barajados completos. El fixture de seis mazos recorre límites 312 a 2 y comprueba seis copias de cada carta. Las pruebas scriptadas distinguen 17 duro y suave, múltiples ases, push, manos hermanas tras split, timeout, límites, reserva adicional y carta oculta. El motor no requiere cambios. El GameTest existente financia una apuesta inicial y llega a liquidación. La interacción de split y double financiados en Minecraft queda cubierta por separado en motor y diario, sin un nuevo recorrido integral de jugador que ejecute ambas acciones seguidas.

### 03 · ruleta europea

Se inspeccionaron `RouletteGame`, `RouletteLayout`, `Bet`, `Pocket`, `RouletteBetLedger`, el cierre en `TableSession` y `TableVisualSnapshot`. Las reglas geométricas, el catálogo y los pagos coinciden con el contrato. El resultado lo elige el servidor y el mismo ID se usa para reparto de premios, historia y animación. `EuropeanRouletteAuditTest` recorre los 37 índices y liquida tres jugadores con apuestas simultáneas, superposición de apuestas y cero. `RouletteGameTest` enumera las 157 apuestas y todos los resultados. No se reprodujo un defecto de motor. La verificación visual de un cliente nuevo queda fuera de este recorrido sin interfaz gráfica.

### 04 · ruleta americana

La variante usa 38 casillas. `Pocket.DOUBLE_ZERO` representa `00` con ID 37. La prueba `AmericanRouletteAuditTest` liquida apuestas distintas para 0 y 00, verifica que ambas pierden una apuesta par y conserva `[00, 0, 36]` tras codificar y decodificar el historial. `RouletteGameTest` enumera las 158 apuestas y sus pagos, y verifica la geometría distinta de la europea. No se reprodujo un defecto de motor. La prueba del codec verifica el dato visual y el GameTest de ronda verifica el flujo servidor, sin una nueva inspección de rueda en cliente.

### 05 · Texas Hold’em

Se inspeccionaron `HoldemRound`, `PokerHandRank`, las rutas de asientos, ciegas, apertura y proyección en `TableSession`, y la separación de cartas en el payload. El oráculo anterior escogía la mejor mano de cinco llamando al propio evaluador que intentaba comprobar. Se sustituyó por una evaluación independiente basada en multiplicidades y desempates. Las pruebas cubren 300 manos con conservación, nueve plazas, reanudación de subida por all-ins cortos acumulados y pozos con aportes de retirados. El payout final es correcto en el retiro de todos contra una subida sin igualar. El API de presentación de pozos agrupa ese exceso en ese desenlace y separa el retorno en showdown. No se encontró un consumidor de producción de esa distinción. La evidencia con servidor cubre 1v1 y desconexión. Queda sin probar una mesa abierta de nueve jugadores con clientes reales y reconexiones.

## 3B · motores rápidos

### 06 · Coin Flip

Se cotejaron `CoinFlipRound`, `CoinFlipHandler`, la operación `afterFunding` y el dato de revelado. Las cuatro combinaciones de elección y resultado consumen una sola extracción tras financiar, liquidan una vez y publican el resultado coherente. El fixture comprueba que no hay tirada prematura ni una segunda liquidación. No requirió cambios de producción. La evidencia actual usa el contexto de handler, no una partida financiada con cliente gráfico.

### 07 · Hi-Lo

`HiLoRound` y `HiLoHandler` conservan el zapato restante, reconocen empates y limitan escalera y retorno. Se enumeraron las 2.652 comparaciones ordenadas de dos cartas por dirección. Una secuencia ganadora hasta agotar el zapato verifica los topes de práctica y retorno, cobro simple, empate sin pérdida de escalera, privacidad de cartas futuras y timeout de presentación. No se reprodujo un defecto de motor.

### 08 · Chuck-a-Luck

Se cotejaron `ChuckALuckRound` y `ChuckALuckHandler` con los pagos por número de coincidencias. El público veía una derrota individual de cero coincidencias aunque careciera de selección, incluso si todos los participantes ganaban. Sólo un participante con resultado recibe sus coincidencias, puntos y texto de liquidación. Se verificaron las 216 tiradas ordenadas para cada cara elegida y una sola liquidación por tirada. Las pruebas cotejan la privacidad durante la selección y los dados compartidos después del resultado.

### 09 · Red Dog

Se inspeccionaron `RedDogRound` y `RedDogHandler` contra el contrato de decisiones. Una acción directa de pasar podía completar con cero una apertura con rango igual, aunque el juego sólo ofrecía extraer la tercera carta para ese caso. El motor ahora valida esa obligación. La prueba reproduce el rechazo sin liquidar la ronda, verifica el dueño de la decisión y el límite temporal del revelado, y enumera todos los triples ordenados para cotejar cada desenlace.

### 10 · Fan-Tan

`FanTanRound` transforma el conteo de 20 a 47 cuentas en un sector de 1 a 4. `FanTanHandler` decide cuándo financiar y revelar y proyecta el remanente. La enumeración cubre los 28 conteos y coteja las cuatro liquidaciones posibles por conteo. El fixture de cuatro asientos confirma que el espectador no recibe las elecciones privadas, que el conteo oculto no cruza el contrato visual y que el reparto se aplica una vez por asiento.

### 11 · Andar Bahar

Se inspeccionaron `AndarBaharRound`, `AndarBaharHandler` y la proyección de bandejas de `GrandPresentationAdapter`. Con repartos largos, la pantalla llenaba los espacios con las primeras cartas de la ventana, dejando fuera la coincidencia más reciente. El adaptador toma las últimas ocho cartas reveladas y conserva la paridad de bandejas tras recortar. Los fixtures verifican las 49 posibles posiciones de la primera coincidencia para cada palo, premios de cuatro asientos, separación de cartas futuras y tarjetas visibles en un reparto largo. El cambio mantiene la distribución, los pagos, el protocolo y la disposición de la pantalla.

### 12 · Boule

Se inspeccionaron `BouleSector`, `BouleRound`, `BouleHandler` y la publicación de número, índice, color e historial. La prueba recorre 135 combinaciones de sector y zona y coteja conjuntos ganadores independientes. Un fixture de tres participantes comprueba multiplicadores por jugador, selección propia, ausencia de resultado antes de cerrar y retención exacta de 12 resultados tras 14 rondas. Otro fixture abandona durante staging y comprueba el cierre exacto al tick 200 y la vuelta al lobby sin premio para el retirado. No se reprodujo un defecto del motor. El recorrido de servidor con proveedor real para este juego se limita a la cobertura de contratos compartidos y pruebas históricas, sin nuevo cliente gráfico.

## 3C · motores avanzados

### 13 · Caribbean Stud

`StudRound` compara una mano de cinco cartas por asiento contra el crupier. El umbral as-rey y las decisiones de jugar o retirarse identifican la variante Caribbean Stud. El fixture de `StudHandler` muestra sólo la carta pública del crupier y la mano propia antes de decidir, verifica un jugador ganador y otro retirado, y exige una única liquidación por asiento. La práctica vigente concede 30 puntos por determinadas manos (trío o escalera) frente al +25 básico expuesto en la documentación histórica. Se preservaron ambos niveles vigentes y sus retornos financiados.

### 14 · Mines

`MinesRound` construye el tablero por Fisher–Yates. `MinesHandler` muestra sólo las celdas seguras ya reveladas durante una ronda. Las 325 configuraciones de uno y dos riesgos conservan la máscara oculta hasta terminar. Para la configuración de cinco riesgos se verificaron 20.000 tableros con semilla fija, cinco posiciones únicas por tablero y los 25 marginales. El oráculo entero independiente cotejó las 195 profundidades de cobro válidas. Se verificaron la duplicación de casillas, el tablero limpio, la máscara de estado visual, el rechazo de acciones de otro jugador y que volver a solicitar la proyección no cambia el tablero. La prueba usa un contexto de sesión. No simula una reconexión de red ni su guardado de jugador.

### 15 · Limbo

`LimboRound` usa centésimas enteras. Una entrada decimal larga, válida por longitud pero fuera de rango, podía desbordar antes de llegar a la validación. Las operaciones intermedias tienen ahora capacidad para toda la entrada aceptada por sintaxis. El servidor devuelve el error de rango previsto. Las pruebas recorren las 10.000 extracciones y los 9.896 objetivos, cotejan puntos y escala logarítmica del dial, y verifican el vencimiento de la revelación en el tick 100.

### 16 · Crash

`CrashRound` y `CrashHandler` se cotejaron con el flujo de revisiones de `MinigameSession`. El contrato inicial describía 10–400 como rango, mientras el sorteo de producción da 179 offsets distintos dentro de 21–400. Se documentó la distribución vigente. Las pruebas recorren las 1.000 extracciones, verifican ambos órdenes de callbacks en el tick de choque, tres retiros en el mismo tick y el rechazo de un retiro repetido. El estado visual mantiene oculto el punto de choque durante el vuelo. El GameTest de Grand comprueba telemetría, revisión y retiro de un jugador simulado.


### 17 · Omaha

`OmahaHandEvaluator` compara exactamente dos de cuatro cartas privadas y tres comunitarias. Se añadieron 72 comparaciones de tamaños de mesa y tablero con un oráculo de subconjuntos, y un escenario de pozos con empates, aportes de retirados y ficha impar. Otra prueba llega por acciones legales a un sub-bote sin jugadores elegibles. Al retirar la protección 2A, el fixture detecta diez fichas perdidas. La acción `all_in` podía superar el pot-limit vigente. Ahora comparte el cálculo de subida máxima y sigue permitida cuando la pila cabe, incluidos los calls cortos. La evidencia del motor y de proyecciones es determinista. La conservación de fichas de mesa se distingue de los saldos del proveedor.

## 3F · transiciones de sesión

| Estado funcional | Clásicos | Grand |
| --- | --- | --- |
| Reposo y preparación | `LOBBY`, `BETTING`, apuesta y asientos congelados para la ronda | `lobby`, `staging`, selección o consentimiento |
| Financiación | `FUNDING` inicial y reserva adicional pendiente en Blackjack | `funding`, participantes e importe fijados |
| Juego y guardado | `PLAYING`, `SAVING`, resultado del motor antes de `ANIMATING` | `playing`, `saving`, inicio y final regulados por el handler y la sesión |
| Revelado y cierre | `ANIMATING`, `SHOWING`, o cancelación y vuelta a lobby | `showing`, cancelación o timeout y vuelta a lobby |
| Recuperación | Watchdog de financiación/guardado, reembolso por diario y reapertura de OPEN | Watchdog de financiación/guardado, reembolso por diario y reapertura de OPEN |

Las guardas de jugador, sesión y revisión rodean las acciones. Las continuaciones de `FUNDING` conservan la identidad de ronda para descartar resultados de una mesa anterior. Al abandonar durante juego o financiación, el diario conserva el orden de las reservas y compensa lo confirmado conforme a la fase. Crash mantiene la tolerancia de revisión para retiros válidos de un mismo vuelo.

Se reprodujo un fallo durante el cierre de un minijuego en `SAVING`: un `RESULT` rechazado después de cerrar dejaba abierta la ronda y la apuesta confirmada hasta reiniciar. La continuación tardía pide reembolso cuando falla el resultado aunque la mesa ya no exista. La comprobación de economía pausada o cerrada sigue protegiendo la recuperación. El fixture bloquea el worker y cierra dos sesiones antes de liberar un resultado válido y otro inválido. Verifica un crédito de premio para la primera y un crédito de devolución para la segunda, con el diario todavía abierto. Falló con el código anterior y pasó con la corrección. El resto de la suite dedicada también pasó (40/40 con Beta 5.1).

## 3G · calidad del motor

La devolución de minijuegos y el watchdog usan la misma condición de disponibilidad. Se conservaron las fronteras entre los motores puros, los handlers, el hilo servidor y el worker del diario. La comprobación independiente de categorías de cartas, permisos de subida, proyección de resultados y tiempo de IA quedó en los puntos que los producen. Los principales cambios preservan los contratos de red y los presets de reglas. Se evitó extraer una máquina común de los 17 juegos porque sus ventanas de decisión y de liquidación difieren y la auditoría no mostró un fallo que exigiera esa reescritura.

## 3H · integración dedicada

Código y fixtures verificados en `ff94a19aafcd4e83f8431487f91b0f395a47d94d`. Java 21, Minecraft 1.21.1, Fabric y Cobblemon 1.8.4. Se generaron mundos separados de QA para cada proveedor.

| Estado | Evidencia |
| --- | --- |
| PASS | JUnit completo, 469 pruebas en 55 suites, cero fallos, errores u omisiones. |
| PASS | CobbleDollars Beta 5.1 (`cqsHXSXe`), 52/52 GameTests, incluidos 12 recorridos Grand en práctica. |
| PASS | CobbleDollars Beta 6.1 (`NQdxKsW7`), 52/52 GameTests, incluidos los mismos 12 recorridos Grand. |
| PASS | `verifyReleaseJar`, `cobble-royale-casino-4.2.0.jar` con SHA-256 `befe41aedb970899cc549567148be70dd7464765c43c34646e8ca9af97002e04`. |
| PASS | Modos `STRICT` e `INSTANT`, reapertura y créditos pendientes en las pruebas compartidas de economía, y partidas financiadas representativas de los clásicos. |
| FAIL → PASS | La primera pasada del arnés nuevo dejó tres mesas fuera del interior de la estructura de prueba. Se ajustó su posición y se aisló un lote por juego. Ambas ejecuciones definitivas usaron mundos nuevos y pasaron. |
| PARTIAL | Los doce handlers Grand pasaron la financiación simulada en JUnit y la práctica con sesión real en Minecraft. La suite de proveedor real verifica el recorrido compartido, sin una partida financiada end-to-end por cada uno de los doce. |
| NOT RUN | Nuevo recorrido con clientes gráficos, pruebas de latencia de red real, inspección visual de ruedas/gabinetes y reconexión en cada juego. |

El GameTest `GrandEnginePracticeGameTest` coloca cada ensamblaje, anuncia el canal V3 en una conexión Fabric simulada, usa la interacción y acciones de la mesa y comprueba la identidad de sesión y ronda en el estado visual sincronizado. Crash usa telemetría real de ticks y salida manual en este arnés. El flujo clásico combina partidas financiadas de Slots, Blackjack, ambas ruletas y Hold’em con proyecciones, pruebas de práctica y registro de variantes. [Matriz por juego](GAME_TEST_MATRIX_V43.csv)
