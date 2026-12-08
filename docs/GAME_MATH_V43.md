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

## Boule

Los nueve sectores son equiprobables. Cada número directo cubre 1/9 con retorno de 9×, para un retorno esperado de 100 %. Cada zona exterior cubre 4/9 con retorno de 2×, para un retorno esperado de 8/9. `BouleTest` verifica las 135 combinaciones y que el sector dorado pierde en las seis zonas exteriores.

## Coin Flip y Chuck-a-Luck

Una moneda uniforme tiene dos resultados y devuelve 2× en uno de ellos. El retorno esperado es 100 %. Para una cara elegida, el número de coincidencias en Chuck-a-Luck es binomial con tres dados y probabilidad 1/6 por dado. Hay 125, 75, 15 y 1 tiradas ordenadas con 0 a 3 coincidencias. El retorno bruto es `(75 × 2 + 15 × 3 + 1 × 4) / 216 = 199/216`, aproximadamente 92,1296 %. Se probaron las 1.296 combinaciones de las 216 tiradas ordenadas para cada una de las seis caras.

## Hi-Lo y Red Dog

En Hi-Lo, cada dirección produce inicialmente 1.248 aciertos, 156 empates y 1.248 fallos entre 2.652 pares ordenados de cartas. Las probabilidades de la ronda se condicionan al zapato que queda. Las pruebas cotejan las 51 decisiones ganadoras de una secuencia y los topes, aplicando el ajuste de 97 % al cobrar una vez.

En Red Dog, los 132.600 triples ordenados dan 19.200 consecutivos, 312 triples del mismo rango, 7.488 pares con devolución, 36.608 terceras dentro del intervalo y 68.992 fuera. Para amplitud positiva `s`, quedan `4s` cartas ganadoras de 50 y el bruto es `⌊12.125 / s⌋` milésimos. El retorno esperado si se extrae siempre que se permite es `405406/414375`, aproximadamente 97,8355 % antes de redondear la cantidad individual en moneda entera.

## Fan-Tan y Andar Bahar

Los 28 conteos de Fan-Tan dan siete casos por sector. Con un retorno bruto de 4×, la esperanza es 100 %. En Andar Bahar, para la primera coincidencia en posición `i` pueden colocarse las otras dos en `C(51 − i, 2)` posiciones. De los 20.825 tríos de posiciones, 10.725 favorecen la bandeja inicial y 10.100 la segunda. La ventaja de posición depende del color de la carta objetivo y cada bandeja nominal empieza con la mitad de una baraja uniforme. El multiplicador es 1,9× en ambas. La prueba enumera las posiciones sin recomendar una estrategia.

## Mines, Limbo y Crash

Con `h` riesgos y `k` casillas seguras descubiertas en Mines, la probabilidad de no haber tocado riesgo es `C(25−h,k)/C(25,k)`. La escala financiada calcula `min(100000, floor(970 × C(25,k) / C(25−h,k)))` milésimos. Se cotejan todos los pares válidos con productos descendentes de precisión arbitraria.

En Limbo se extrae `u` uniformemente entre 1 y 10.000. El resultado es `min(10000, floor(1000000/u))`. Hay `floor(1000000/T)` casos ganadores para el objetivo `T`, incluidos 9.523 para 105 y 100 para 10.000. El multiplicador bruto configurado en el handler es `floor(97 × T / 10)` milésimos antes de convertir a moneda virtual entera.

En Crash, con tirada uniforme `r` de 1 a 1.000, el tick de choque es `min(400, 10 + floor(12000/(r+25)))`. Los sobrevientes estrictos en un tick son los offsets mayores que ese tick. El bruto en milésimos es `min(100000, floor(970000/sobrevivientes))`, o cero cuando no quedan sobrevivientes. La altura se calcula con `min(10000, 100 + 5t + floor(t²/40))`. Las pruebas comparan la tabla completa de 1.000 tiradas, con 25 choques en el tick mínimo efectivo 21 y cinco en el 400.

## Caribbean Stud y Omaha

Caribbean Stud usa las categorías y desempates de la evaluación de cinco cartas. Su retorno depende de las cartas del jugador, la carta visible, la calificación del crupier y la elección de jugar. Se cotejaron manos guionizadas y la clasificación independiente del evaluador compartido. Omaha evalúa seis pares de cartas privadas y hasta diez ternas del tablero para un máximo de 60 evaluaciones por asiento. Las pruebas separan categoría y desempate de los aportes, los pozos, el redondeo en fichas enteras y el crédito externo.

## Reproducción del laboratorio Java 21

El arnés [GameMathLab.java](../tools/GameMathLab.java) ejecuta los motores puros sin iniciar Minecraft. Enumera todas las manos de cinco cartas y toma 100.000 muestras por motor para Mines, Limbo y Crash. Se usa la semilla `0x43A11CE` para cada secuencia y estimación Wilson al 95 % para cada proporción binaria individual. Los intervalos no intentan simultaneidad sobre todos los eventos. La muestra publicada coincidió con los nueve conteos exactos de póquer y el valor teórico cayó dentro de los 33 intervalos individuales. Los conteos exactos sustituyen muestras más grandes donde se puede recorrer el dominio. [CSV](benchmarks/v43/game-math.csv)

```bash
game_src=src/main/java/com/xshonsi/cobbleroyale/game
mkdir -p build/math-lab
javac --release 21 -d build/math-lab tools/GameMathLab.java \
  "$game_src/common/RngService.java" "$game_src/cards/Card.java" "$game_src/poker/PokerHandRank.java" \
  "$game_src/v3/mines/MinesRound.java" "$game_src/v3/limbo/LimboRound.java" "$game_src/v3/crash/CrashRound.java"
java -Xmx256m -cp build/math-lab GameMathLab 0x43A11CE 100000
```
