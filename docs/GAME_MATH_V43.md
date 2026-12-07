# Laboratorio matemático V4.3

Las pruebas de enumeración y los simuladores usan configuraciones de mesa virtuales. Las distribuciones exactas se expresan como frecuencias racionales. Los resultados Monte Carlo incluyen número de ensayos, semilla, hipótesis y su intervalo cuando corresponde. Para reproducir casos de error deterministas usa los nombres de pruebas de la matriz.

## Ruletas

Por defecto, cada apuesta devuelve 36 unidades sumadas sobre una vuelta exhaustiva de una unidad apostada por casilla posible. El retorno esperado de la europea es `36/37` (97,2973 %); el de la americana es `36/38` (94,7368 %). La prueba enumera 157 × 37 y 158 × 38 combinaciones de apuesta y resultado, incluidas las variantes del área de ceros. No hace falta una simulación estadística para el retorno exacto. Los multiplicadores configurables de pleno, exteriores y grupos alteran este resultado.

## Blackjack

Desde un zapato fresco de seis mazos, un asiento recibe un natural con probabilidad marginal exacta `2 × 24 × 96 / (312 × 311)`, aproximadamente 4,75 %. El cálculo toma un as y una carta de valor diez en cualquier orden, sin reemplazo. El fixture verifica el pago, incluidos una apuesta impar que redondea hacia abajo y el push cuando ambos tienen natural. El retorno de la estrategia completa depende de las decisiones, las reglas y la composición del zapato. La fase no identifica el precio de esas dependencias con la probabilidad de natural.

## Texas Hold’em

El oráculo agrupa rangos de cinco cartas por multiplicidad, calcula secuencia y color y ordena sus desempates, después enumera combinaciones cuando la entrada tiene seis o siete cartas. `PokerHandRankTest` usa 10.000 casos con semilla 90210 y 1.999 comparaciones entre orden de registros y orden empaquetado. La auditoría aislada enumeró las 2.598.960 manos de cinco cartas. El conteo coincidió en carta alta (1.302.540), par (1.098.240), dos pares (123.552), trío (54.912), escalera (10.200), color (5.108), full (3.744), póquer (624) y escalera de color (40). La conservación multi-jugador se comprobó en 300 manos con semilla 443 y en fixtures de pozos. Las fichas internas y el crédito CobbleDollars se prueban en capas distintas.

## Slots

En una línea, la suma `∑ peso³ × multiplicador` es `85.750 + 52.728 + 23.328 + 24.576 + 5.000 = 191.382` sobre un millón de resultados ponderados. Con cinco líneas, la linealidad de la esperanza permite sumar los cinco retornos aunque las líneas compartan símbolos. El retorno bruto exacto es **95,691 %**. El conjunto histórico configurable de una línea devuelve **94,5913 %** con los multiplicadores y el par de aquel preset. Se enumeraron los tríos de símbolos y se verificó el caso en que todas las líneas pagan simultáneamente.
