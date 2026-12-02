# Blackjack y Texas Hold’em

Los motores de cartas operan sobre un turno a la vez y usan `BigInteger` para
los importes. La sesión del servidor decide quién ocupa cada plaza, aplica el
tiempo de turno y coordina la custodia y el pago. Ambos motores reciben
`RngService` y barajan mediante Fisher–Yates. Las vistas son instantáneas
inmutables para el jugador que las solicita o para un espectador.

## Blackjack

Cada mesa tiene un crupier y hasta siete plazas, según la configuración. Se
reparten dos cartas por mano. La segunda carta del crupier se revela al resolver
la ronda. El motor acepta pedir carta o plantarse, y permite doblar o dividir
cuando lo permiten la mano y las reglas. Doblar requiere el importe de la
apuesta de la mano y da una carta adicional. Dividir requiere el mismo importe
para la mano nueva y solo se admite si ambas cartas tienen el mismo rango.

La configuración inicial usa seis mazos, hasta cuatro manos por jugador,
permite doblar tras dividir y da una sola carta a cada as dividido. Si se
agota el zapato, se baraja uno nuevo con el número configurado de mazos. El
crupier se planta en 17 blando por defecto. El as vale 11 cuando es posible
sin pasarse de 21 y vale 1 en los demás casos.

La victoria ordinaria devuelve la apuesta y su equivalente en premio. El
blackjack natural devuelve la apuesta más un beneficio de 3:2 redondeado hacia
abajo a CobbleDollars enteros. Un empate devuelve la apuesta. Un 21 tras
dividir sigue las reglas de una victoria ordinaria. Si el turno expira, el
jugador se planta en la mano activa.

## Texas Hold’em

Una mano usa un mazo de 52 cartas, de dos a nueve plazas con las reglas
iniciales y ciegas de 5 y 10. Se queman cartas antes del flop, turn y river.
Durante la mano cada jugador recibe únicamente sus propias cartas privadas.
Tras un showdown se revelan las de los jugadores que siguen en disputa.

Las compras entran a custodia antes del reparto. Las apuestas se contabilizan
dentro de esa compra. Preflop empieza el primer jugador después de la ciega
grande. En una mesa de dos plazas el botón pone la ciega pequeña y juega
primero preflop. Después, las calles empiezan a la izquierda del botón. La
acción disponible depende de la cantidad por igualar, el stack y las subidas
anteriores.

La subida se expresa como el total comprometido en la calle. La ciega grande
marca el incremento mínimo inicial. El mayor incremento completo de la calle
determina el mínimo siguiente. Un all-in por debajo del mínimo puede aumentar
la cantidad por igualar. Cada jugador que ya actuó solo puede volver a subir
si la cantidad acumulada que enfrenta desde su última acción alcanza el
incremento completo. Al vencer el turno, el jugador pasa si puede y se retira
si debe igualar una apuesta.

El showdown compara la mejor combinación de cinco entre las siete cartas
disponibles. Los pozos se forman por niveles de aporte y los jugadores
retirados pierden su elegibilidad. El exceso sin igualar regresa a quien lo
aportó. Los empates dividen cada pozo y los CobbleDollars indivisibles se
asignan por orden a la izquierda del botón. La liquidación incluye los stacks
restantes y suma la custodia inicial completa.

## Pruebas

Las pruebas JUnit verifican el pago de naturales, el 17 blando, las manos
divididas, el orden de turnos, la visibilidad de cartas, las subidas cortas,
los pozos laterales, las unidades sobrantes en un empate y la conservación
exacta de fondos con mesas y tamaños de apuesta variados.
