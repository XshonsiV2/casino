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

La cuadrícula visible es de **3×3** (tres carretes independientes con tres filas
visibles: superior, central e inferior) y evalúa **cinco líneas de pago**
identificadas en los rieles laterales como `3 - 2 - 1 - 2 - 3`:

- **Línea 1 (central)**: fila del medio `(0,1)-(1,1)-(2,1)`.
- **Línea 2 (horizontales exteriores)**: fila superior `(0,0)-(1,0)-(2,0)` y fila inferior `(0,2)-(1,2)-(2,2)`.
- **Línea 3 (diagonales)**: descendente `(0,0)-(1,1)-(2,2)` y ascendente `(0,2)-(1,1)-(2,0)`.

Cada línea que alinea tres símbolos iguales paga el multiplicador de la tabla
multiplicado por la apuesta total; los premios de varias líneas simultáneas se
suman (hasta `5 × 40 = ×200` en una pantalla llena de nueve 9 dorados).

| Símbolo | Clave de configuración | Peso | Devolución por triple en línea |
| --- | --- | ---: | ---: |
| Brote | `POKE_BALL` | 35 | ×2 |
| Gota | `GREAT_BALL` | 26 | ×3 |
| Brasa | `ULTRA_BALL` | 18 | ×4 |
| Baya | `BERRY` | 16 | ×6 |
| 9 dorado | `STAR` | 5 | ×40 |

Tres nueves dorados forman el `999` de la marquesina. Con estos pesos y
multiplicadores en 5 líneas (`pairMultiplier = 0`, `paylines = 5`), el retorno
teórico exacto por línea es `0,191382` y en las 5 líneas es **95,691 %**
(`956 910` por millón, ventaja de la casa `4,309 %`), verificado mediante
enumeración exhaustiva en `SlotGameTest`.

`SlotRules` conserva compatibilidad con configuraciones personalizadas de
`paylines = 1` (incluyendo `pairMultiplier >= 0`) y migra automáticamente las
reglas por defecto antiguas de 1 línea a las de 5 líneas en `CasinoConfig`.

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
