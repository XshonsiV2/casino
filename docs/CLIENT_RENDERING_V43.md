# Cliente y renderizado V4.3

El propio cliente informó `NVIDIA GeForce RTX 5060/PCIe/SSE2` y el arnés validó un framebuffer real de **1920 × 1080** en cada escena. Fabric base y posterior usaron la misma semilla, distancia de renderizado de 10 chunks, heap máximo de 3 GiB, VSync desactivado y ventanas de captura por ticks. Las escenas gráficas sustraen el calentamiento inicial de su ventana de muestra. Los perfiles opcionales se ejecutan en directorios independientes. [CSV por escena y perfil](benchmarks/v43/performance/client-frames.csv)

| Escena Fabric | FPS medios base → posterior | FPS 1 % low | p99 de frame, ms |
| --- | ---: | ---: | ---: |
| Mundo vacío | 2.615,6 → 2.943,7 | 288,8 → 466,1 | 1,88 → 1,05 |
| Slots compacta | 1.475,4 → 2.483,2 | 271,2 → 406,9 | 2,30 → 1,70 |
| Slots Grand | 986,2 → 1.517,4 | 219,1 → 328,3 | 2,71 → 2,12 |
| Galería Grand inactiva | 258,1 → 247,5 | 124,7 → 151,5 | 5,83 → 6,32 |
| Galería Grand, animación sintética | 249,4 → 230,6 | 132,1 → 116,0 | 6,22 → 6,98 |
| Recorrido por la galería | 311,0 → 325,7 | 90,4 → 118,4 | 8,62 → 6,72 |
| Apertura y cierre de Slots | 204,2 → 242,3 | 105,6 → 136,6 | 7,63 → 6,29 |
| Salón | 760,8 → 1.045,1 | 212,4 → 304,1 | 3,25 → 2,37 |
| Palace | 1.799,7 → 2.048,4 | 274,8 → 430,0 | 2,03 → 1,50 |

Las cifras altas del mundo vacío son llamadas a render del juego, con VSync desactivado. Cada valor proviene de una ventana y las diferencias del control vacío muestran variación entre ejecuciones. El 1 % low es el inverso de la media de los tiempos del 1 % de frames más lentos. Las ventanas con 31 modelos contienen 17 juegos, 14 muebles y cuatro repeticiones para orientación en el mundo. Las 21 block entities observadas en singular incluyen raíces extra. Las cámaras y el frustum determinan cuántas se dibujan en cada frame.

## Ruta inspeccionada

| Componente | Coste medido o comportamiento |
| --- | --- |
| 17 juegos Grand y geometría en movimiento | `GrandAssemblyRenderer` agrupa piezas horneadas por especificación. Usa una capa cutout del atlas de bloques y resuelve distancia y frustum con los límites de animación. Reutiliza transformación de posición y normal; el muestreo siguió encontrando CPU en el envío de vértices. |
| Cinco compactas, cartas, fichas y ruletas | `CasinoTableRenderer` es la ruta común. Usa capas existentes y controles de visibilidad por distancia. Se midió Slots compacta. |
| 14 muebles y decoración fija | Estados, modelos horneados y mallas de chunk para superficies fijas. Los muebles que declaran partes móviles pasan por la misma caché Grand. |
| Crash, Coin Flip, Chuck-a-Luck, Fan-Tan, Andar Bahar y Boule | Las orientaciones, pivotes, curvas, duración e interpolación se calculan a partir del mismo evento publicado y del reloj visual. La galería inyecta estados visuales activos. Algunos grupos requieren datos específicos de cada juego para alcanzar todos sus estados. |
| Texturas y recarga | El listener de recursos limpia rigs y trackers. Las piezas conservan sus modelos, capas, normales, UV, luz y overlay. |

Antes y después, Crash abrió la interfaz, ascendió y aceptó salida manual. Slots completó **12/12** aperturas y cierres. Cuatro capturas del mismo encuadre (galería, clásicos, mesas y fachada Palace) dieron RMSE normalizado entre 0,00038 y 0,01896, con variaciones de fotograma, estado visual y mundo. [Resumen de cliente y hardware](benchmarks/v43/performance/client-hardware.json)

## Perfiles gráficos

| Perfil | Estado | FPS medios y p99 de galería |
| --- | --- | --- |
| Fabric sin optimizador | PASS, nueve escenas en referencia y candidato | 247,5 FPS y 6,32 ms en candidato |
| Sodium 0.6.13 | PASS, nueve escenas | 471,3 FPS y 3,73 ms |
| Sodium 0.6.13 + Iris 1.8.8 sin shaders | PASS, nueve escenas | 407,6 FPS y 3,97 ms |
| Sodium 0.6.13 + Iris 1.8.8 con Complementary Reimagined r5.9.3 | PASS, nueve escenas | 153,3 FPS y 12,20 ms |

Las llamadas de dibujo, triángulos y tiempo GPU por modelo requieren una captura por frame con otra herramienta. Las muestras JFR disponibles miden CPU y asignaciones. [JFR](benchmarks/v43/performance/client-fabric-jfr.json)

El primer arranque con shaders dio `FAIL` porque Loom omitió las bibliotecas Java incluidas en el JAR local de Iris. El arnés expone esas bibliotecas sólo en el classpath Dev QA para la pasada con shader. Iris confirmó el nombre del shader activo y la segunda pasada completó Salón, Palace y los doce ciclos de interfaz.
