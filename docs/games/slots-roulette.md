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

| Apuesta | Casillas cubiertas | Devolución |
| --- | ---: | ---: |
| Número exacto | 1 | ×36 |
| Rojo o negro | 18 | ×2 |
| Par o impar | 18 | ×2 |
| Bajos (1–18) o altos (19–36) | 18 | ×2 |
| Primera, segunda o tercera docena | 12 | ×3 |
| Primera, segunda o tercera columna | 12 | ×3 |

Con los pagos iniciales, todas las apuestas de la tabla tienen la misma
ventaja teórica de la casa dentro de cada variante. La ventaja es
`1/37` en la europea (≈ 2,70 %) y `2/38` en la americana (≈ 5,26 %).
Las reglas iniciales liquidan íntegramente una apuesta exterior perdida en
`0` o `00`.

Los identificadores del motor para números son `0` a `36` y `00`. Las
apuestas exteriores usan `red`, `black`, `odd`, `even`, `low`, `high`,
`first_dozen`, `second_dozen`, `third_dozen`, `first_column`,
`second_column` y `third_column`. El motor comprueba si el objetivo y el
resultado existen en la variante seleccionada.
