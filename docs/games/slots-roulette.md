# Tragamonedas y ruletas

Los motores de estos juegos reciben un generador de números uniformes y
producen resultados en el servidor. Todo pago se expresa como un
`BigInteger` con la devolución bruta. Por ejemplo, apostar 10 y recibir
20 devuelve los 10 apostados más 10 de ganancia. Las tablas siguientes
describen los valores iniciales de las reglas configurables.

El límite por defecto (`maximumWager`) es `10.000.000` CobbleDollars. En ruleta
el límite se aplica tanto a cada apuesta individual como a la suma de las
apuestas del jugador en la ronda (`maximumRoundTotal`, por defecto igual a
`maximumWager`). En tragamonedas, blackjack y póker el límite se aplica a cada
apuesta o mano. Un pleno de ruleta con el máximo paga `36 × 10.000.000 = 360.000.000`.

## Tragamonedas

La línea central consta de tres carretes con sorteos independientes.
Tres símbolos iguales pagan el multiplicador de la tabla. Una pareja,
en cualquier posición, devuelve la apuesta. Tres símbolos diferentes
pagan cero. El peso de cada símbolo determina su probabilidad en cada
carrete.

| Símbolo | Clave de configuración | Peso | Devolución por triple |
| --- | --- | ---: | ---: |
| Brote | `POKE_BALL` | 38 | ×4 |
| Gota | `GREAT_BALL` | 25 | ×5 |
| Brasa | `ULTRA_BALL` | 17 | ×10 |
| Baya | `BERRY` | 15 | ×14 |
| 9 dorado | `STAR` | 5 | ×50 |

Tres nueves dorados forman el `999` de la marquesina. Las claves de la tabla
permiten reutilizar la configuración de pesos y pagos de versiones anteriores.

Con estos pesos, el retorno teórico al jugador es **94,5913 %**, incluida la
devolución de las parejas. Por cada peso normalizado (p) y multiplicador de
triple (m), la contribución al retorno es (p^3m + 3p^2(1-p)). La suma
exacta se comprueba enumerando las 125 combinaciones de símbolos y
ponderándolas por el producto de sus pesos.

`SlotRules` valida que cada símbolo tenga peso y pago definidos, que los
valores sean no negativos y que la suma de pesos sea positiva y admita un
sorteo entero acotado. Un peso de cero retira el símbolo de los sorteos.

## Ruletas europea y americana

Cada casilla de la rueda tiene la misma probabilidad. La ruleta europea
contiene 37 casillas, del 0 al 36. La americana tiene 38 e incorpora el
`00` como casilla distinta del `0`. Ambas respetan la secuencia de su rueda
física. Las casillas verdes se pueden elegir como apuesta directa y
pierden en todas las apuestas exteriores.

| Apuesta | Tipo | Casillas cubiertas | Devolución total | Pago neto |
| --- | --- | ---: | ---: | ---: |
| Pleno (`straight:17`) | `STRAIGHT` | 1 | ×36 | 35 a 1 |
| Caballo (`split:17-20`) | `SPLIT` | 2 | ×18 | 17 a 1 |
| Calle (`street:16`) | `STREET` | 3 | ×12 | 11 a 1 |
| Trío de cero (`trio:0-1-2`, `trio:0-2-3`, am. `trio:0-00-2`) | `TRIO` | 3 | ×12 | 11 a 1 |
| Cuadro (`corner:17-18-20-21`) | `CORNER` | 4 | ×9 | 8 a 1 |
| Primeros cuatro europea (`firstfour:0-1-2-3`) | `FIRST_FOUR` | 4 | ×9 | 8 a 1 |
| Seisena (`sixline:16`) | `SIX_LINE` | 6 | ×6 | 5 a 1 |
| Docena o columna (`outside:first_dozen`, `outside:first_column`) | `OUTSIDE` | 12 | ×3 | 2 a 1 |
| Rojo, negro, par, impar, 1–18, 19–36 (`outside:red`, …) | `OUTSIDE` | 18 | ×2 | 1 a 1 |

Con los pagos estándar, **todas** las apuestas válidas (157 en la europea y 158
en la americana) satisfacen `casillas × devolución_total = 36`, de modo que el
retorno teórico es exactamente `36/37` (97,30 %, ventaja `2,70 %`) en la europea
y `36/38` (94,74 %, ventaja `5,26 %`) en la americana. La apuesta «basket»
(`0-00-1-2-3`) permanece desactivada.

En la disposición estándar del paño americano, `00` ocupa la mitad superior
junto a `3` y `2`, y `0` ocupa la mitad inferior junto a `2` y `1`; ambos
comparten frontera entre sí, lo que genera geométricamente los caballos `0-00`,
`0-1`, `0-2`, `00-2` y `00-3` y el trío `0-00-2`. Todas las apuestas usan
identificadores canónicos ordenados (`0 < 00 < 1 < … < 36`) y `Bet.fromId`
rechaza cualquier formato no canónico o no adyacente.
