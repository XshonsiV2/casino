# Cobble Royale V3.3 · Informe de integración

La rama de arte parte de `b166f8d35c4de4d6fea4f4a5ef15c4227194902e`, el último commit del handoff verificado de gameplay V3.2. El cambio abarca los 17 juegos, 14 muebles, 17 pantallas, 58 grupos de movimiento y los dos edificios. Las referencias visuales se usaron para definir formas y acabados originales de cerámica, acero, madera Apricorn, arcilla y piedra. [Notas de dirección](art/cobblemon_v33/reference_notes/direction.md)

## Recursos e integración

| Comprobación | Resultado |
| --- | --- |
| JAR Fabric remapeado | **PASS** · `verifyReleaseJar`, 3.129.382 bytes y SHA-256 `24cfd26ada4fd7a0ad7ff5530ce993e5fea905e4b8b775e4f3f2228de9dee69e`. |
| JUnit | **PASS** · 263 pruebas en 44 suites. |
| Fabric GameTest | **PASS** · 30/30 en CobbleDollars Beta 5.1 y 30/30 en Beta 6.1. |
| Recursos Minecraft Java 1.21.1 | **PASS** · 31 ensamblajes, 797 partes y 58 grupos con texturas y referencias verificadas. |
| Contrato V3.2 | **PASS** · Las 31 definiciones coinciden con el manifiesto congelado, incluidos IDs, focos de interacción, colisiones, asientos, aperturas y giros. |
| Generación determinista | **PASS** · Los modelos Java, fuentes Blockbench, texturas, traducciones y NBT se regeneraron en el checkout de integración con diff limpio. |
| Poses | **PASS** · 336 posiciones de rueda en cuatro orientaciones, ocho caras de moneda, 24 orientaciones de dados y dos escalas. |
| Layout | **PASS** · 336 configuraciones de diseño verificadas. |
| Grand Royale Palace | **PASS** de colocación · 96×96×28, 9/9 segmentos, 180 anclajes, 13.370 celdas alcanzables en la auditoría de rutas. |
| Salón Royale | **PASS** de colocación · 48×56×23, 4/4 segmentos, 69 anclajes, 3.297 celdas alcanzables. |
| Construcción NBT | **PASS** · 13 segmentos, 249 anclajes, 62.233 bloques, DataVersion 3955 y SHA-256 por segmento. |
| Mundo guardado tras la colocación | **PASS** · 62.233 celdas con sus identificadores de bloque y propiedades declaradas coinciden con los NBT, incluidas las azaleas persistentes. |

La fachada del Palace ganó un pórtico de Liga escalonado, ventanales altos y galerías de cubierta. El Salón usa una marquesina regional y una cubierta longitudinal cerámica. La zonificación y los itinerarios conservan los puntos de acceso de las dos plantillas. La última pasada corroboró que las azaleas de ambos accesos permanecen después de guardar el mundo. [Láminas de edificios](GALERIA_V33.md#buildings) · [Comparación con el mundo guardado](art/cobblemon_v33/ingame/structures/saved-world-compare.json) · [Manifiestos y costes](art/cobblemon_v33/manifests/assets.json)

[Descarga del JAR](art/cobblemon_v33/distribution/cobble-royale-casino-0.1.0-alpha.jar?raw=1) · [Archivo SHA-256](art/cobblemon_v33/distribution/cobble-royale-casino-0.1.0-alpha.jar.sha256) · [Resumen de integración](art/cobblemon_v33/qa/integration.json)

## Gameplay y revisión

La pasada final en Minecraft Java 1.21.1 completó 20 rondas entre los 17 juegos y produjo 124 capturas. Verificó el paso por estado terminal y el regreso a los controles de inicio, además de las cinco variantes compactas en modo lobby. Las comprobaciones de saldo y privacidad cubrieron CobbleDollars, los puntos gratuitos, las manos privadas, Mines y la telemetría de Crash. Las repeticiones completaron cuatro rondas adicionales de Crash y una de Red Dog. [Partidas y resultados](art/cobblemon_v33/ingame/playthrough/playthrough_log.json) · [Cuadros terminales de Crash](art/cobblemon_v33/ingame/crash-terminal) · [Resultado de Red Dog](art/cobblemon_v33/ingame/red-dog/09_red_dog/03_terminal_result.webp)

La revisión independiente comparó 31 pares de modelos, ambos edificios y las 17 pantallas. Se corrigieron los soportes del candelabro, las uniones de Fan-Tan, la legibilidad de mesas y rótulos, el glifo de Stud, el oscurecimiento duplicado de las pantallas de puntos y la superposición de fichas sobre cifras de ruleta. Las etiquetas del resultado de Slots identifican la fila central autorizada, las mesas clásicas identifican el saldo CD y Red Dog localiza sus resultados en inglés y los dos archivos de español. [Revisión independiente](ART_V33_INDEPENDENT_REVIEW.md) · [Matriz de aceptación](art/cobblemon_v33/qa/asset-matrix.csv)

Las 31 comparativas se hicieron desde los JSON y texturas activos. Las poses de estudio son inspecciones sintéticas. La galería de Minecraft y los registros de las rondas documentan ejecución real por separado. [Galería](GALERIA_V33.md) · [Índice de las 17 pantallas](art/cobblemon_v33/ui/index.md)

## Coste y alcance

Los quads combinados de bloque, inventario y movimiento bajaron de 88.499 a 84.525. La columna subió de 829 a 1.057 quads por el collar elemental que interrumpe el estriado continuo. Su geometría permanece horneada y su estimación de memoria de texturas baja de 7.168 a 6.144 bytes. Los aumentos porcentuales de textura superiores al 20 % en algunas piezas corresponden a mapas regionales pequeños y compartidos. La alfombra emplea un mapa 48×48 y reduce sus quads en un 93,14 %. [Inventario por asset](art/cobblemon_v33/manifests/assets.json)

El cliente Cloud utilizó Mesa llvmpipe. Quedaron pendientes la comparación de rendimiento sobre la misma GPU física, shaders externos, los recorridos multijugador completos de todos los juegos y la matriz completa de tamaños, escalas e idiomas en el cliente. La validación estática de los layouts cubre más configuraciones que la pasada visual grabada. Las tomas de los cuatro lados y de los interiores del Palace presentan cortes cuando el cliente agota la espera de renderizado. Las vistas NBT cubren la envolvente completa. [Capturas de los edificios](art/cobblemon_v33/ingame/structures) · [Láminas NBT](GALERIA_V33.md#buildings) · [Manual de QA](MANUAL_QA_V33.md)
