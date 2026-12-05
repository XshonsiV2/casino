# Economía virtual V4.1

CobbleDollars mantiene el saldo persistente. Cada mundo utiliza una instancia de `CasinoEconomy`, su diario y el testigo del guardado del jugador. El saldo usa `BigInteger` en reservas, retornos, devoluciones y estadísticas.

## Modalidades

Los cinco clásicos conservan el importe que elige el jugador y los controles de práctica existentes. Los doce juegos adicionales arrancan en práctica al actualizar una configuración anterior. Los administradores habilitan CobbleDollars por juego mediante `minigameWagers`. El cliente muestra el coste por ronda antes de la acción que autoriza la reserva. El modo de demostración fuerza práctica. Un proveedor indisponible bloquea las rondas configuradas para CobbleDollars y muestra el estado en la mesa.

Los puntos de práctica se limitan a 10.000 por jugador y sesión. Al abandonar se eliminan. La migración de configuración incorpora un mapa vacío y no registra operación económica alguna. Toda la moneda se limita a los saldos virtuales dentro de Minecraft.

## Flujo persistente

1. El controlador valida la acción y elige los participantes. En reservas de varias personas, las selecciones o el embarque autorizan el coste propio. Stud y Omaha esperan que cada asiento confirme el mismo importe, grupo y modo durante 200 ticks.
2. La sesión congela configuración e importe. El servicio crea identificadores de reserva y valida el saldo gastable en el hilo del servidor. El diario registra la intención antes del débito.
3. El saldo y su testigo se capturan juntos en el guardado del jugador. La reserva se confirma tras verificar y forzar la escritura del archivo. Un lote incompleto se devuelve antes de que inicie el resultado. Andar Bahar puede presentar la carta pública de referencia durante la selección.
4. El motor calcula el retorno a partir de las reglas del juego. La sesión acepta un retorno por participante y registra el resultado y los créditos en el diario antes de presentar el resultado terminal. El importe mostrado en pantalla es bruto. El saldo cambia después de que el servicio aplique el crédito.
5. Un cierre de mesa con ronda abierta solicita devolución. La reapertura del diario devuelve las rondas sin resultado comprometido. Los créditos a jugadores ausentes esperan su reingreso. El testigo permite reconocer una operación aplicada antes de un reinicio. Una discrepancia entre testigo y diario pausa la liquidación.

Las apuestas canceladas antes del inicio se devuelven. Abandonar una ronda financiada después de la primera revelación aplica las reglas del juego. Hi-Lo, Red Dog y Mines liquidan una salida sin decisión final como pérdida de la entrada. Los jugadores no eyectados en Crash no cobran. Omaha usa sus reglas de turno y pila final. Se preservan créditos ya comprometidos al destruir o descargar una mesa.

## Retorno bruto por juego

| Juego | Regla financiada |
| --- | --- |
| Coin Flip | 2× al acertar |
| Hi-Lo | Se acumulan las probabilidades condicionales de acierto calculadas con los rangos ya expuestos. Los empates mantienen el retorno. El fallo liquida 0. El cierre sin aciertos devuelve la entrada. El retorno tras aciertos aplica 0,97 a la cuota y tiene tope de 100× antes del ajuste |
| Chuck-a-Luck | 0×, 2×, 3× o 4× según las coincidencias |
| Red Dog | Los empates devuelven la entrada. Trío 2×. Acierto dentro del intervalo devuelve `12.125 / hueco` en milésimas. Fuera del intervalo o pasar devuelve 0 |
| Fan-Tan | 4× al acertar |
| Andar Bahar | 1,9× por el lado correcto. Un mazo agotado devuelve la entrada |
| Boule | 9× al acertar un número y 2× al acertar una zona |
| Stud | 2× al ganar y 1× con empate o crupier sin calificar. Retirarse o perder devuelve 0 |
| Mines | 0,97 dividido por la probabilidad de todos los descubrimientos seguros, con tope de 100×. Una mina devuelve 0 |
| Limbo | 0,97 veces el objetivo al acertar, redondeado hacia abajo en milésimas |
| Crash | La eyección manual usa el tiempo confirmado y la distribución real de los 1.000 sorteos. Retorno de 0,97 dividido por la probabilidad de seguir en vuelo, con tope de 100× |
| Omaha | Retorno proporcional a la pila final de 1.000 fichas iniciales. La entrada se configura en múltiplos de 1.000 para convertir sin redondeo. La mesa contra IA usa la pila virtual del bot y emite créditos sólo a participantes humanos |

La fórmula de liquidación general es `entrada × retorno_en_milésimas ÷ 1000`, redondeada hacia abajo. El esquema de almacenamiento y los identificadores de mundos y bloques se conservan.


## Evidencia

- PASS. Los doce controladores tienen una prueba parametrizada que demora el inicio, valida una liquidación acotada por participante y conserva el contador de práctica aislado.
- PASS. La ejecución financiada de Coin Flip comprobó el saldo desde la GUI hasta el diario y el archivo de jugador. La entrada de 25 desde 10.000 produjo un retorno de 50 y un saldo guardado de 10.025. La repetición del candidato confirmó la pérdida en el guardado de 9.975 desde 10.000. Se incluyen los archivos sintéticos para verificar ambos saldos.
- PASS. GameTests en ambas versiones de CobbleDollars verificaron reserva, liquidación, insuficiencia, confirmación y lectura del guardado. JUnit comprobó recuperación de proceso.
- PASS. Diez partidas de los cinco clásicos, Grand y compactas, verificaron `saldo inicial − apuesta + retorno = saldo final`. `qa/classic-wallet-checks.json` conserva las cantidades de cada partida.
- PARTIAL. La prueba financiada en cliente se concentra en Coin Flip. Las demás rutas financiadas y la concurrencia real se indican en la matriz.
