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
