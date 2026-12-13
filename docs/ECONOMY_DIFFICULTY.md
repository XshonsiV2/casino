# Dificultad y economía de las 17 mesas

Comparación contra `f4e61d9`, punta de `main` en GitHub al comenzar. La rama histórica `engineering/v4.2-production-ready` ya no figuraba en el remoto. El servidor usa únicamente CobbleDollars para las mesas financiadas. El modo de práctica contra la IA usa puntos de sesión.

## Retorno antes y después

Cada fila ejecutó un millón de rondas del motor Java. Son **19 millones de rondas** de 17 juegos, con dos variantes de Boule y dos de Andar Bahar. Los escenarios comparables reutilizan sorteos para ambos planes de pago. Los importes base se simularon con 1.000 CD. El CSV contiene semillas, intervalos individuales del 95 % y desviación estándar del resultado neto en unidades de apuesta base. [Resultados reproducibles](benchmarks/casino-difficulty-rtp.csv)

| Juego | Escenario | Teórico antes | Observado antes | Teórico después | Observado después | Ventaja teórica después |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Slots | 5 líneas | 95,691 % | 95,641 % | 95,691 % | 95,641 % | 4,309 % |
| Ruleta europea | Rojo | 97,297 % | 97,516 % | 97,297 % | 97,516 % | 2,703 % |
| Ruleta americana | Rojo | 94,737 % | 94,826 % | 94,737 % | 94,826 % | 5,263 % |
| Coin Flip | Una cara | 100,000 % | 100,071 % | 98,000 % | 98,070 % | 2,000 % |
| Fan-Tan | Un sector | 100,000 % | 100,193 % | 96,250 % | 96,436 % | 3,750 % |
| Boule | Pleno | 100,000 % | 100,643 % | 88,889 % | 89,461 % | 11,111 % |
| Boule | Exterior | 88,889 % | 88,950 % | 88,889 % | 88,950 % | 11,111 % |
| Andar Bahar | Primera bandeja | 97,851 % | 97,815 % | 95,276 % | 95,241 % | 4,724 % |
| Andar Bahar | Segunda bandeja | 92,149 % | 92,166 % | 96,999 % | 97,017 % | 3,001 % |
| Chuck-a-Luck | Una cara | 92,130 % | 92,282 % | 92,130 % | 92,282 % | 7,870 % |
| Hi-Lo | Cobro en el primer acierto | 96,972 % | 96,889 % | 96,972 % | 96,889 % | 3,028 % |
| Red Dog | Apuesta base antes, subida selectiva después | 97,836 % | 97,919 % | 97,328 % | 97,399 % | 2,672 % |
| Mines | 5 minas, cobro tras 3 aciertos | 96,999 % | 96,950 % | 96,999 % | 96,950 % | 3,001 % |
| Limbo | Objetivo 2× | 97,000 % | 96,948 % | 97,000 % | 96,948 % | 3,000 % |
| Crash | Cobro en el tick 52 | 96,977 % | 97,101 % | 96,977 % | 97,101 % | 3,023 % |
| Texas Hold’em | Dos personas, pasan o igualan, sobre la compra de fichas | 100,000 % | 100,000 % | 99,950 % | 99,950 % | 0,050 % |
| Omaha | Dos personas, pasan o igualan, sobre la compra de fichas | 100,000 % | 100,000 % | 99,900 % | 99,900 % | 0,100 % |
| Blackjack | Zapato fresco, retorno por apuesta inicial | 99,597 % | 99,671 % | 99,597 % | 99,671 % | 0,403 % |
| Caribbean Stud | Jugar siempre antes, pareja o mejor después | 75,428 % | 75,539 % | 97,262 % | 97,431 % | 2,738 % |

El RTP usa premios brutos divididos por el dinero efectivamente apostado. La reserva que se devuelve por no subir queda fuera de ese denominador en Red Dog y Stud. El diario conserva el débito total, incluido lo reservado, y el crédito total, incluida la devolución. Así se mantiene la reconciliación sin migrar el archivo ni reinterpretar estadísticas existentes.

Blackjack se expresa por apuesta inicial y descuenta las subidas del numerador. Su referencia teórica de 99,5974 % usa estrategia dependiente de la composición. El simulador usa decisiones dependientes del total en el motor de seis mazos, por lo que la referencia y la muestra usan estrategias distintas. La configuración del servidor mantiene esas reglas de reparto. [Referencia combinatoria de Blackjack](https://wizardofodds.com/games/blackjack/appendix/9/6ds17r4/)

Hold’em y Omaha usan la compra de fichas agregada de ambos participantes. En las filas simuladas, el bote igualado representa una parte pequeña de la compra. Por eso la pérdida agregada medida es de 0,05 % y 0,10 %. El cargo directamente sobre ese bote es del 5 %, con redondeo en la unidad de ficha y tope de tres ciegas grandes por mano. Se cobra tras el flop y se excluyen las apuestas no igualadas. Una persona puede ganar a otra aunque la mesa, en conjunto, sólo redistribuya lo financiado menos la comisión.

Las frecuencias teóricas se obtienen de ruedas uniformes, pesos de símbolos, combinatoria de dados, cartas o casillas, y tablas discretas de supervivencia. Para Stud se enumeraron las 2.598.960 manos de cinco cartas y se contaron exactamente los pares disjuntos de manos con inclusión-exclusión. Dos diferencias observadas entre las filas de azar superan por poco sus intervalos individuales del 95 % con esta semilla. Esos intervalos describen cada fila por separado y no son una prueba conjunta.

## Cambios y controles económicos

- Coin Flip conserva 50 % por cara y paga 1,96×. Fan-Tan conserva 25 % por sector y paga 3,85× después de la comisión del 5 % sobre la ganancia. Boule paga 8× por pleno y 2× por exterior, ambos con la misma ventaja del 11,11 %. [Reglas de Fan-Tan](https://wizardofodds.com/games/fan-tan/) · [Reglas de Boule](https://en.wikipedia.org/wiki/Boule_%28gambling_game%29)
- Andar Bahar usa dos precios públicos porque la referencia visible indica cuál es la bandeja inicial. El premio de 1,85× corresponde a esa bandeja y el de 2× a la segunda. La frecuencia base se calcula con las 20.825 ubicaciones posibles de las tres coincidencias.
- Hi-Lo requiere un acierto antes del cobro. Antes era posible reiniciar económicamente gratis hasta ver una carta favorable. El precio de cada dirección usa el mazo pendiente, excluye empates y aplica el 97 % una vez. Mines usa probabilidad hipergeométrica. Limbo usa la distribución recíproca discreta. Crash usa la supervivencia del tick y el choque prevalece si coincide con la orden de cobro. Los topes y el redondeo hacia abajo sólo pueden reducir el valor de un cobro. Crash conserva un tramo inicial de retorno cierto del 97 %, que siempre supone una pérdida.
- Caribbean Stud reserva tres antes. Retirarse cuesta uno y devuelve dos. En juego, el ante ganador paga 1 a 1 y la subida tiene su tabla por categoría. Si el crupier no califica, se devuelve la subida. Red Dog reserva dos apuestas, usa los pagos por amplitud y deja subir una vez antes de la tercera carta. Si se mantiene la apuesta base se devuelve la reserva adicional. El servidor rechaza la subida con un par. [Reglas de Caribbean Stud](https://sdlegislature.gov/api/Rules/20%3A18%3A16%3A15.05.html) · [Reglas de Red Dog](https://www.law.cornell.edu/regulations/new-jersey/N-J-A-C-13-69F-6-5)
- Hold’em y Omaha contra IA quedan en práctica. Cobrar sobre fichas que el rival sintético no había depositado exponía el saldo a emisión repetible. Las mesas humanas conservan pozos y pozos laterales, con cargo sólo sobre aportes igualados. Romper una mesa financiada o alcanzarla con una explosión ya no cancela una liquidación activa.
- Slots y ruletas conservan los pagos estándar auditados. Un ajuste de administrador que deje un RTP de 100 % o más queda disponible en práctica. En Blackjack financiado se usan seis mazos o más, un natural de hasta 3 a 2 y una sola carta al dividir ases, salvo mesas sin división. Se conservan los ajustes guardados y la práctica los sigue usando. Los límites se aplican en el servidor. El RNG sigue separado del saldo, historial, rachas y estadísticas.

Las reglas en pantalla se abren con **?** o **F1**. Las ruletas, Slots y Blackjack muestran los parámetros de la configuración efectiva. Hi-Lo, Red Dog, Mines y Crash muestran probabilidades durante la ronda a partir de información pública. Las guías están traducidas a inglés y español.

## Verificación en Minecraft

- Java 21. **559 pruebas JUnit** y **103 GameTests por perfil**, con CobbleDollars Beta 5.1 y Beta 6.1. Los GameTests incluyen financiaciones individuales y multijugador con participantes simulados en servidor Fabric.
- **17 fichas de reglas por sesión** en el cliente a 1280 × 720 con escala configurada de 3 y español, y a 1900 × 1032 con escala configurada de 4 e inglés.
- `verifyReleaseJar` verificó el JAR local `casinomon-royale-1.0.0.jar`. SHA-256 `2b52c99876b7e5fa34089c73888a04b639a97e4103b3eb96a28358242bfb9865`.

## Reproducción

Desde una copia aislada con Java 21:

```bash
mkdir -p build/casino-return
mapfile -t pure < <(rg --files src/main/java/com/xshonsi/cobbleroyale/game |
  rg '/(common|cards|blackjack|poker|slots|roulette)/[^/]+\.java$|/(BouleSector|OmahaHandEvaluator|[A-Z][a-zA-Z]+Round)\.java$')
javac --release 21 -d build/casino-return tools/CasinoReturnLab.java tools/StudExpectedReturn.java "${pure[@]}"
java -Xmx1g -cp build/casino-return CasinoReturnLab 0xCA5120 1000000
```

Los GameTests deben ejecutarse con directorios de mundo nuevos. El entorno de prueba guarda inventarios, existencias y diarios. Reusar esos datos en una segunda campaña puede contaminar los resultados. La verificación multijugador usa participantes simulados en un servidor Fabric con CobbleDollars y revisa privacidad, consentimiento, turnos, desconexión y conservación. Las fichas se probaron en el cliente de desarrollo en mundos aislados.

```bash
./gradlew test runGameTest verifyReleaseJar
./gradlew runGameTest -Pcobbledollars_release=NQdxKsW7
./gradlew runQaClient -PenableQaClient -PqaMode=casino_rules \
  -PqaRunDir=build/run/qa-rules -PqaGalleryOut=build/qa/rules
```
