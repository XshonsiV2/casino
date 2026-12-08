# Reglas de los motores V4.3

Las cantidades de esta guía son virtuales. Los premios se expresan como retorno bruto, incluida cualquier devolución de la apuesta. Las opciones configurables se fijan por ronda en la sesión del servidor.

## Ruletas

| Apuesta | Numeración | Multiplicador bruto por defecto |
| --- | --- | ---: |
| Pleno | Cada casilla disponible | 36 |
| Caballo | Dos casillas con lado compartido | 18 |
| Calle | Una de las 12 columnas de tres números del tablero | 12 |
| Trío | Europea 0-1-2 y 0-2-3. Americana 0-00-2. | 12 |
| Cuadro | Cuatro casillas numeradas adyacentes | 9 |
| Primeros cuatro | Europea 0-1-2-3 | 9 |
| Seis números | Dos calles contiguas | 6 |
| Par/impar, rojo/negro, bajo/alto | Números del 1 al 36 elegibles | 2 |
| Docena o columna | Doce números | 3 |

La variante europea tiene 37 resultados. La americana tiene 38 y admite caballos junto a 00. El cero y el doble cero son verdes y no cubren ninguna apuesta exterior. El catálogo americano no incluye la canasta de cinco números. El giro escoge una casilla con RNG acotado, el historial conserva resultados recientes y cada jugador recibe la suma de sus apuestas ganadoras.

## Blackjack

La mesa usa seis mazos por defecto, hasta siete jugadores y un máximo de cuatro manos por jugador. Los ases cuentan 11 mientras el total lo permite y pasan a 1 cuando es necesario. El crupier se planta en 17 suave por defecto y la opción de mesa permite pedir en ese caso. Un blackjack natural paga retorno bruto de apuesta más `⌊3 × apuesta / 2⌋` y empata contra otro natural. Las manos ordinarias ganan 2×, empatan 1× o pierden. Split y double requieren una reserva del importe adicional. Se admite double después de split por defecto y los ases divididos reciben una carta. El zapato se baraja de nuevo si se agota durante la mano. Las manos de los participantes son públicas según el contrato. La carta tapada del crupier se omite hasta terminar.

## Texas Hold’em

Cada jugador recibe dos cartas privadas. El servidor reparte cartas comunes en flop, turn y river. La mejor combinación de cinco entre las propias y comunes decide cada pozo. Las ciegas y el botón rotan. Igualar, retirarse, pasar o subir dependen del turno, de lo comprometido y de la última subida completa. El all-in corto puede aumentar el importe a igualar. La subida vuelve a habilitarse cuando la suma de subidas cortas satisface el mínimo para el jugador. Los jugadores retirados aportan a los pozos sin competir por ellos. Los empates reparten enteros y aplican el orden a partir del botón para los restos. La proyección anterior al showdown entrega únicamente la mano del asiento autorizado.

## Slots

El servidor toma nueve símbolos, distribuidos en tres carretes de tres filas, y fija el resultado antes de animar. Usa por defecto 35 % brote, 26 % gota, 18 % brasa, 16 % baya y 5 % nueve dorado. Hay tres horizontales y dos diagonales. La suma de los retornos de las líneas pagadas multiplica la apuesta original. Los triples pagan respectivamente 2×, 3×, 4×, 6× y 40×. Las configuraciones de una línea permiten un multiplicador de par. Se muestra jackpot si tres nueves dorados forman una línea con pago positivo.

## Boule

La rueda tiene nueve sectores en orden `1, 4, 7, 2, 5, 8, 3, 6, 9`. Cada participante elige un número o una opción exterior de color, paridad o rango. El número cinco es dorado y sólo gana una selección directa. Un acierto directo da 40 puntos de práctica o 9× de retorno bruto. Una opción exterior acertada da 15 puntos o 2×. Cada selección se liquida individualmente con el mismo sector.

## Coin Flip y Chuck-a-Luck

Coin Flip recibe una elección de cara o sello de un solo asiento. La tirada acierta con retorno bruto de 2× o 10 puntos de práctica y falla con cero. Chuck-a-Luck recibe una cara de dado por asiento y comparte tres dados de seis caras independientes. Las coincidencias 0, 1, 2 y 3 devuelven 0×, 2×, 3× y 4×, respectivamente. Los puntos de práctica por esos cuatro resultados son 0, 10, 25 y 50.

## Hi-Lo y Red Dog

En Hi-Lo el asiento predice si la siguiente carta del zapato es mayor o menor. Un empate conserva la escalera. Acertar agrega puntos y ajusta el retorno con la probabilidad condicionada del zapato restante. El jugador puede cobrar después de acertar. Fallar termina la ronda. El tope de práctica es 200 puntos y el multiplicador bruto máximo es 97×.

Red Dog muestra dos extremos. Rangos consecutivos empatan automáticamente. En un par se debe sacar una tercera carta. Si su rango coincide, el retorno bruto es 2×, y en otro caso se devuelve la apuesta. Con un intervalo positivo, la tercera debe quedar estrictamente entre extremos. El retorno ganador se calcula en milésimos por amplitud. Pasar con intervalo positivo termina sin premio.

## Fan-Tan y Andar Bahar

Fan-Tan elige un conteo uniforme de 20 a 47 cuentas. El resto al agrupar por cuatro determina el sector, con cero representado como cuatro. Coincidir devuelve 4× o 25 puntos de práctica. El conteo exacto permanece interno.

Andar Bahar elige una carta objetivo de un mazo. Si es negra, Andar recibe primero, y si es roja, Bahar recibe primero. La ronda alterna bandejas hasta encontrar otra carta de su rango. Una selección acertada devuelve 1,9× o 15 puntos. El motor contempla devolución si se agota un mazo incompleto sin coincidencia. En una baraja completa quedan tres coincidencias posibles tras elegir la carta objetivo.

## Mines, Limbo y Crash

Mines coloca de uno a diez riesgos en 25 celdas. En práctica, cada celda segura aporta diez puntos y completar todas las seguras aporta una bonificación de 50, con un máximo total de 250. Tocar un riesgo termina con cero y revela el tablero. El modo financiado calcula el retorno con la probabilidad de sobrevivir a las revelaciones. Sólo se puede cobrar después de una celda segura.

Limbo compara un resultado en centésimas con un objetivo de 105 a 10.000, ambos inclusivos. La igualdad gana. Los puntos de práctica dependen del objetivo y quedan entre 5 y 100. El modo financiado calcula un multiplicador entero en milésimos. El servidor elige y revela el resultado; el dial es una proyección.

Crash usa el reloj del servidor y un tiempo de choque oculto. Cuando el tick de acción coincide con el de choque, prevalece el choque. Los retiros válidos anteriores conservan su resultado y los participantes que siguen a bordo reciben cero al terminar. La telemetría toma la altura actual del servidor. La práctica y el modo financiado comparten el reloj, pero tienen escalas de retorno distintas.

## Caribbean Stud y Omaha

Caribbean Stud reparte cinco cartas a cada asiento y al crupier, que muestra una antes de decidir. Cada jugador puede retirarse o jugar. El crupier necesita al menos as-rey para calificar. Los empates y la falta de calificación devuelven 1× en el modo financiado, los ganadores devuelven 2× y retirarse o perder devuelve cero. Los puntos de práctica dependen del desenlace y la mano. La implementación otorga 30 por trío o escalera, frente a los 25 del escalón básico.

Omaha usa cuatro cartas privadas y cinco comunes. Cada evaluación elige exactamente dos privadas y tres comunes. Es pot-limit. Salir con toda la pila sólo es legal si el total cabe en el límite del bote. Los pozos incluyen aportes de retirados y se separan por nivel de compromiso. Se devuelven los aportes de un nivel sin elegibles. Los empates respetan el orden de mesa para las fichas impares. Las fichas de ronda son internas. En práctica se preserva el mínimo vigente de cinco puntos cuando hay ganancia positiva.
