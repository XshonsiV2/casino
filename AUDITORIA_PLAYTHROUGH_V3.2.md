# Auditoría de partidas Grand V3.2

La auditoría continúa en las fases 4 a 7 desde `f3ca9a739af6cd31e907bc3526a775299ca5d495`, en `handoff/v32-full-gameplay-qa`. La fuente para el estado inicial es el [registro de partidas](art/runtime_qa/grand_v3.2/full_playthrough/playthrough_log.json), contrastado con [las 106 capturas originales](art/runtime_qa/grand_v3.2/full_playthrough/) y con [el arnés](src/qa/java/com/xshonsi/cobbleroyale/qa/GrandFullPlaythroughQa.java). Se conservaron los archivos originales íntegros.

## Fase 4 · Evidencia de Antigravity

Doce de los diecisiete juegos tienen evidencia de al menos una ronda terminada. El JSON enumera 14 rondas en esos doce juegos, incluidas tres atribuidas a Crash. En los cinco clásicos faltó la observación del estado final. Los saldos y los estados intermedios permiten inferir que hubo actividad de juego, aunque no permiten reconstruir todos los resultados ni los pagos de cada ronda.

| Juego | PNG | Estado de la evidencia original |
| --- | ---: | --- |
| [01 Slots](art/runtime_qa/grand_v3.2/full_playthrough/01_slots/) | 2 | Incompleta. Vestíbulo y tabla de pagos. Pulsación de giro por 25 CD y saldo de 9.975 al abrir Blackjack, desde 10.000. El débito es coherente con una apuesta aceptada. Faltan giro, resultado, pago y reinicio. Los números de las líneas del carrete se dibujan encima de la tabla de pagos. |
| [02 Blackjack](art/runtime_qa/grand_v3.2/full_playthrough/02_blackjack/) | 2 | Incompleta. Apuesta de 50 CD, mano del jugador de 19 y carta oculta del crupier. El arnés pulsó Stand. El siguiente saldo, 10.025, es 50 CD mayor que al iniciar Blackjack y es compatible con una victoria. Faltan descubrimiento del crupier, resultado y reinicio. |
| [03 Texas Hold’em](art/runtime_qa/grand_v3.2/full_playthrough/03_poker/) | 3 | Incompleta. Mesa contra CobbleBot, entrada 100 CD, dos cartas propias, reversos de la IA y flop de tres cartas. El saldo subió de 10.025 a 10.035 antes de la mesa siguiente. Faltan la mano final, la liquidación y el reinicio. |
| [04 Ruleta europea](art/runtime_qa/grand_v3.2/full_playthrough/04_european_roulette/) | 2 | Incompleta. Fichas de 10 CD en rojo y 17, total 20 CD y botones Deshacer, Limpiar y Doblar habilitados. El saldo siguiente siguió en 10.035. Sin captura de giro, bolsillo ganador ni historial. |
| [05 Ruleta americana](art/runtime_qa/grand_v3.2/full_playthrough/05_american_roulette/) | 2 | Incompleta. El tablero muestra 0 y 00. Negro recibió 10 CD. El arnés buscó `straight:37`, no encontró la casilla 00 y nunca envió ese clic. Sin cierre observado. El saldo transversal anterior al abono de 250 fue 10.025. |
| [06 Coin Flip](art/runtime_qa/grand_v3.2/full_playthrough/06_coin_flip/) | 4 | Completa. Crown elegido y obtenido, +10 puntos, evento 3D `flip_result` y regreso a lobby. La foto muestra la moneda sobre su eje. |
| [07 Hi-Lo](art/runtime_qa/grand_v3.2/full_playthrough/07_hilo/) | 6 | Completa. A♣, elección de bajar, 10♣ y fin voluntario con +10. La carta futura no figura en la muestra 3D activa. Se ven los mandos HIGH/LOW en el modelo. |
| [08 Chuck-a-Luck](art/runtime_qa/grand_v3.2/full_playthrough/08_chuck_a_luck/) | 4 | Completa. Elección 3, tirada 5/3/5, una coincidencia y +10. La jaula y los dados se ven en 3D. La etiqueta «Covered» se abrevia en las fichas estrechas mientras conservan el icono de candado. |
| [09 Red Dog](art/runtime_qa/grand_v3.2/full_playthrough/09_red_dog/) | 5 | Completa. Límites 2♦ y 4♥, tercera carta oculta durante la decisión y A♥ fuera del intervalo, 0 puntos. Las tres placas 3D conservan el patrón decorativo. |
| [10 Fan-Tan](art/runtime_qa/grand_v3.2/full_playthrough/10_fan_tan/) | 4 | Completa. Elección 2, sector 3, 0 puntos y reinicio. La captura 3D muestra el cuenco y las fichas sobre la mesa. |
| [11 Andar Bahar](art/runtime_qa/grand_v3.2/full_playthrough/11_andar_bahar/) | 4 | Completa. Referencia 9♠, coincidencia 9♣ a la primera carta en Andar y +15. Se ven ambas bandejas y el dispensador 3D. Ese reparto corto no aporta una secuencia alternada de varios pasos. |
| [12 Boule](art/runtime_qa/grand_v3.2/full_playthrough/12_boule/) | 5 | Completa. Avance a la segunda página de controles, apuesta gratuita en rojo, sector 2 negro y 0 puntos. El índice 3 coincide con el orden de rueda registrado. |
| [13 Caribbean Stud](art/runtime_qa/grand_v3.2/full_playthrough/13_stud/) | 5 | Completa. Cinco cartas propias, una pública del crupier antes de decidir y cinco al terminar. Crupier sin calificar, +15 y regreso al lobby. |
| [14 Mines](art/runtime_qa/grand_v3.2/full_playthrough/14_mines/) | 7 | Completa. Dos celdas seguras mostradas en GUI y 3D, tres minas reveladas en el resultado, +20 y reinicio. Las capturas activas muestran únicamente las gemas seguras. |
| [15 Limbo](art/runtime_qa/grand_v3.2/full_playthrough/15_limbo/) | 5 | Completa. Objetivo 2,00 ajustado a 3,00, resultado 2,48, 0 puntos y vuelta al lobby. El puntero 3D aparece hacia el sector bajo del dial. |
| [16 Crash](art/runtime_qa/grand_v3.2/full_playthrough/16_crash/) | 18 | Completa, con discrepancias de evidencia. Ruta A, choque a 2,40 según servidor, pero el PNG rotulado como terminal aún está en vuelo a 2,22. Ruta B, eyección a 1,41 por +9 y texto de servidor contradictorio a 7,05. Ruta C, seis frames de ascenso con oclusión parcial del cohete y una segunda copia binaria del frame a 1,86. La reapertura en vuelo se ve en la ruta D. El JSON original fija el contador en 3 sin registrar por separado todos los desenlaces. |
| [17 Omaha](art/runtime_qa/grand_v3.2/full_playthrough/17_omaha/) | 6 | Completa. Cuatro cartas privadas, flop y cinco comunitarias al final, paginación, cuatro acciones, escalera, +5 y reinicio. No aparecieron cartas privadas en la muestra del estado público del mundo. |

Las 21 imágenes complementarias incluyen cinco aperturas de los compactos y 16 vistas transversales. La panorámica de la plaza suma una captura. Las vistas de orientación muestran las instalaciones; los extremos de algunas filas quedan cortados, así que no prueban legibilidad desde cada asiento. Las cuatro vistas a escala 3 conservan los controles principales. En Hold’em se abrevia el selector de IA y en Slots en español se abrevia «Dejar el asiento». Las ocho capturas en `es_es` son de lobby y no cubren traducciones de resultados. La captura de saldo muestra 10,3K CD y el registro indica el valor exacto 10.275. El indicador `live_cd_lobby_refresh_ok` lee la proyección del servidor; la captura aporta la comprobación visual de que el cliente cambió.

`CobbleRoyaleQaClient` despacha `qaMode=full_playthrough` a `GrandFullPlaythroughQa`. Su flujo predeterminado de galería mide renderizado y algunas interacciones, por lo que sus resultados se usaron como contexto histórico y se evaluaron las partidas con el arnés específico.

Los doce juegos de puntos registraron CobbleDollars intactos en las comprobaciones de inicio y fin. Las pruebas de privacidad son observaciones de los casos registrados y de la proyección del servidor, del cliente o de ambas según la ruta. Las imágenes fijas muestran poses y controles; solo una secuencia o muestras temporales permiten juzgar la continuidad de una animación. No hay `latest.log`, diario SQLite del mundo ni resultados Gradle/XML de esa ejecución publicados en `full_playthrough/`. El [informe](RUNTIME_QA_REPORT.md), el [resumen de la galería](art/runtime_qa/grand_v3.2/08_ingame/qa_runtime_summary.json) y los [benchmarks](art/runtime_qa/grand_v3.2/10_performance/) corresponden a la campaña anterior.

## Fase 5 · Causas y correcciones

- Los cinco clásicos consultaban `ServerLevel.getBlockEntity` directamente desde `END_CLIENT_TICK`. El bytecode de `Level.getBlockEntity` en Minecraft 1.21.1 devuelve `null` en un nivel servidor si el hilo actual no coincide con el del nivel. La espera nunca podía observar giro ni resultado. El arnés toma ahora una instantánea inmutable en el hilo del servidor, distingue los estados nominales y registra el estado de ambos lados y el saldo ante un timeout.
- El ID canónico de la casilla 00 se deriva de `Bet.straight(Pocket.DOUBLE_ZERO)`. El 37 es el número interno del bolsillo. Una regresión comprueba el clic en la casilla propia de la variante americana y su ausencia en la europea.
- Slots separa el dibujo del modal de la capa anterior para que los números del carrete no se superpongan a las reglas enviadas por el servidor. La primera repetición también mostró que los nueve símbolos finales del gabinete 3D se superponían a sus relieves decorativos. Las caras opacas del resultado cubren el relieve y colocan cada símbolo en el centro de su celda.
- Crash usa el tick de fin real para congelar la altura y el tiempo tras un choque o tras la última eyección. El texto, la proyección de pantalla y el estado visual público comparten la altura final real. Una prueba cubre la discrepancia después de la eyección y otra aserción comprueba el tiempo terminal del choque. El arnés espera el estado terminal también en el cliente y usa una cámara local lateral para observar el modelo sin desalojar al jugador.
- El modo de repetición permite seleccionar IDs, crea su evidencia en una carpeta separada y comprueba el resultado de cada recorrido. [Script de repetición](tools/replay_v32_affected.sh)

## Fase 6 · Repetición dirigida

La primera sesión repitió los cinco clásicos. Las siguientes se limitaron al gabinete de Slots y a la verificación de Crash. Los clientes corrieron en Cloud con Minecraft 1.21.1, Fabric 0.20.1, Temurin 21 y renderizado OpenGL por software en Xvfb.

| Juego | Apuesta o entrada | Retorno bruto | Saldo CD inicial → final | Resultado observado |
| --- | ---: | ---: | --- | --- |
| Slots | 25 | 0 | 10.000 → 9.975 | Nueve símbolos, sin línea ganadora, mismo valor empaquetado en servidor y cliente. |
| Blackjack | 50 | 100 | 9.975 → 10.025 | Plantarse con 12, crupier descubierto con 25 y pago confirmado. |
| Texas Hold’em | 100 | 65 | 10.025 → 9.990 | Cuatro acciones, cinco comunitarias y cierre contra CobbleBot. Los 65 CD son la parte de la entrada que quedó en la pila. |
| Ruleta europea | 20 | 0 | 9.990 → 9.970 | Rojo y 17, giro, 11 negro e historial 11 en servidor y cliente. |
| Ruleta americana | 20 | 0 | 9.970 → 9.950 | Negro y 00, giro, 7 rojo e historial 7 en servidor y cliente. |

Los cinco recorridos volvieron al lobby con el control de reinicio esperado. La foto puntual del flop de la repetición de Hold’em se tomó un fotograma antes de que el cliente lo dibujara. El terminal muestra las cinco cartas y el log registra el flop en el servidor. El arnés sincroniza ahora esa captura con las cartas públicas del cliente. [Evidencia de los cinco clásicos](art/runtime_qa/grand_v3.2/cloud_replay/classics/)

La segunda partida de Slots confirmó la corrección del gabinete y un caso de premio. La diagonal ascendente de Poké Balls pagó 50 CD brutos sobre 25 apostados. El saldo pasó de 10.000 a 10.025 y servidor y cliente registraron la misma cuadrícula de nueve símbolos. [Tabla de pagos](art/runtime_qa/grand_v3.2/cloud_replay/slots_crash/01_slots/01b_paytable_modal.png) · [Gabinete 3D](art/runtime_qa/grand_v3.2/cloud_replay/slots_crash/01_slots/03b_3d_cabinet_result.png)

El primer recorrido de Crash cerró cuatro rondas. Algunas tomas 3D apuntaron al vacío porque la cámara local interpolaba desde la posición inicial de la entidad. Al corregir esa posición, un intento intermedio terminó después de dos rondas al pasar al siguiente embarque antes del acuse del lobby. El arnés final espera el control habilitado en cada transición. [Logs del intento de cámara](art/runtime_qa/grand_v3.2/cloud_replay/crash_camera_retry/)

La repetición final de Crash completó las cuatro rutas. La A chocó a ×2,79 con 18 muestras de revisión estable y sin el punto de choque en los datos en vuelo. La B eyectó a ×1,30 y acreditó 8 puntos. El servidor, el indicador y la línea de resultado coincidieron en la altura real. La C dejó diez imágenes desde una cámara lateral fija, con el cohete subiendo de la base y regresando a su posición de reposo al reiniciar. La D reabrió la GUI durante el vuelo y terminó con la eyección. El jugador terminó en lobby con 16 puntos gratuitos y 10.000 CD antes y después. [Capturas y registros de Crash](art/runtime_qa/grand_v3.2/cloud_replay/crash_final/)

El script usa un mundo superplano desechable y la cuenta de prueba de CobbleDollars. Para repetir con la GPU local de Antigravity, desde un escritorio con Java 21 y Python 3:

```bash
tools/replay_v32_affected.sh
tools/replay_v32_affected.sh 16
```

En los compactos queda pendiente una partida completa en la interfaz. Quedan fuera de esta repetición la combinación Sodium/Iris, todos los ángulos con GPU física y rutas que dependen de múltiples jugadores reales o estados aleatorios raros.

## Fase 7 · Validación y distribución

En la primera ejecución JUnit falló la prueba de reproducibilidad de la IA avanzada cuando coincidió con carga de Minecraft. El reloj real puede recortar sus simulaciones Monte Carlo de forma distinta entre dos ejecuciones de la misma semilla. La prueba de semilla fija controla ahora ese reloj. La prueba separada de presupuesto y el agente instalado siguen usando el reloj real.

| Validación en Cloud | Resultado |
| --- | --- |
| `./gradlew -PenableQaClient=true clean build compileQaJava runGameTest` | 263 JUnit en 44 suites, 30 GameTests con CobbleDollars Beta 5.1 y arnés compilado. |
| `./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest` | 30 GameTests con CobbleDollars Beta 6.1. |
| `verifyReleaseJar` y verificación SHA-256 | JAR Fabric remapeado, 3.132.986 bytes. |
| `verify_casino_art.py`, `VerifyGrandLayout` y `VerifyGrandVisualPose` | Recursos verificados, 336 configuraciones de interfaz y 336 sectores de rueda, además de orientaciones de moneda y dados. |

El JAR se generó como `build/libs/cobble-royale-casino-0.1.0-alpha.jar`. El SHA-256 de la compilación en Cloud es `916e5184c3a04ee37c5d00496ce052d9065055c90590f35e0c969eac90ade971`. El binario generado en Cloud y su suma se adjuntaron en la rama de entrega. [Descargar JAR](art/runtime_qa/grand_v3.2/cloud_replay/distribution/cobble-royale-casino-0.1.0-alpha.jar?raw=1) · [SHA-256](art/runtime_qa/grand_v3.2/cloud_replay/distribution/cobble-royale-casino-0.1.0-alpha.jar.sha256)

El primer intento de GitHub Actions se detuvo antes de compilar por respuestas HTTP 429 de Maven Central. Los resultados de validación de la tabla corresponden a Codex Cloud. [Ejecución de GitHub Actions](https://github.com/XshonsiV2/casino/actions/runs/47238512793)
