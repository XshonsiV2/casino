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
