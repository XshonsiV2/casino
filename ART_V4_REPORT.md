# Cobble Royale V4 · Informe de entrega

Verificación del 4 de diciembre de 2026. Candidato Fabric para Minecraft Java 1.21.1 y Java 21. Base visual V3.3 `47e423dc45539ba66da555a11afaac1dbcaa0e2c`. El código y los recursos del JAR corresponden a `0821c10`. Los commits siguientes documentan y empaquetan las pruebas. [Handoff](ART_V4_HANDOFF.md) · [Galería](GALERIA_V4.md).

## Cambios

- **17 juegos.** Slots tiene cabina con patas separadas y módulo superior de diagnóstico. Blackjack se apoya en raíces con hojas y flor posterior. Poker y Omaha usan arquerías y prismas distintos. Voltorb y Electrode separan gabinete cuadrado y vaso circular. Las máquinas de mecanismos reciben nuevos soportes y carcasas, desde la prensa Meowth y los imanes de Chuck hasta las aletas Rotom y las superficies de excavación de Mines. [Comparativas](art/cobblemon_v4/before_after)
- **14 muebles.** Mostrador con retornos de expedición, autómata facetado, corona Clefairy, lámpara de dos ramas, sofá de tres plazas, celosía, columna, tapiz, taburete, vitrina y cuatro señales diferenciadas. [Colección](art/cobblemon_v4/studio/collection.webp)
- **Dos edificios.** Palace gana un sistema de ventanales de doble altura aparente, pórtico profundo, cubiertas con cuatro lucernarios y recorridos de piso por zonas. Salón gana escalinatas de cubierta, marquesina baja, ventanales ámbar y un interior de estación. El mapa de accesibilidad del generador conserva exactamente 13.370 posiciones de Palace y 3.297 de Salón. [Plantas](art/cobblemon_v4/planos)
- **17 interfaces y cinco vistas compactas.** El sistema compartido integra paneles regionales, lecturas numéricas y controles. Blackjack separa zonas públicas, privadas y de acción. Slots conserva las cinco filas de pagos a escala pequeña. En ruleta la ayuda contextual ocupa la banda del historial mientras se señala una zona. Crash muestra el valor autorizado sobre una gráfica que ocupa todo el ancho. Las abreviaturas compactas se tradujeron en los tres locales. El diff del candidato conserva el código de servidor y el descriptor de Fabric. [Matriz](art/cobblemon_v4/qa/matriz-v4.csv)

## Métricas del export

| Medición | V3.3 | V4 |
| --- | ---: | ---: |
| Quads estáticos | 58.459 | 42.953 |
| Quads animados | 13.991 | 13.861 |
| Quads de objetos | 12.075 | 9.413 |
| Quads totales | 84.525 | 66.227 |
| Memoria RGBA de texturas únicas de ensamblaje estimada | 207.872 B | 196.608 B |
| Celdas registradas | 797 | 797 |
| Grupos de movimiento | 58 | 58 |
| Bloques serializados de ambos edificios | 62.233 | 66.145 |
| Tamaño del JAR | 3.129.382 B documentados | 2.887.397 B medidos |

La reducción agregada de quads es del 21,6 %. Los conteos suman los modelos exportados de cada activo una vez. La memoria RGBA es una estimación de sus sprites únicos sin mipmaps ni relleno del atlas. El arnés de llvmpipe obtuvo 30 a 43 fotogramas por escena. En la galería obtuvo 12,8 FPS medios y p95 de 125,51 ms. Palace registró un p95 de 82,76 ms con secciones aún en carga. Las cifras describen esta ejecución y su modo de render. [Métricas por activo](art/cobblemon_v4/qa/metrics.json)

## Verificación

| Estado | Comprobación | Resultado |
| --- | --- | --- |
| PASS | Regeneración de mallas, texturas, NBT y atlas | Diff vacío |
| PASS | Contratos V3.2 y V3.3, Java y paleta vanilla 1.21.1 | 31 ensamblajes, 797 celdas, 58 grupos, 84 sectores de rueda, 13 segmentos, DataVersion 3955 |
| PASS | Importación de fuentes | 31 proyectos abiertos en Blockbench 5.2.4. Escena reabierta en Blender 4.3.2 con 111 imágenes empaquetadas |
| PASS | JUnit | 263 pruebas en 44 suites, cero fallos, errores u omitidas |
| PASS | GameTests CobbleDollars | 30/30 en Beta 5.1 y 30/30 en Beta 6.1 |
| PASS | Colocación real y guardado | 249 anclajes verificados al colocar. Los 66.145 bloques de los NBT concuerdan con el guardado del mundo desechable |
| PASS | Cliente dirigido y compactas | 35 ensamblajes en galería, incluidos cuatro adicionales para orientación de Slots. Ascenso y eyección manual de Crash. Cinco mesas clásicas compactas abiertas en es_mx a 854×480 y 214×120 lógicos. Pagos de Slots abiertos |
| PASS | JAR Fabric remapeado y `verifyReleaseJar` | `90d461677b54a3a31f48cbfa8ff8b315b030d9b048d614eede5b545f307cb94a` |
| FAIL | Resumen final del recorrido integral | El cliente produjo 118 capturas, incluidas las 17 partidas y cinco aperturas compactas. El proceso terminó con código 137 durante la recarga de es_es y carece del resumen global. Algunas capturas preceden al último ajuste clásico |
| FAIL | Cobertura visual exterior de Palace | Seis tomas alcanzaron el límite de espera de secciones. Hay recortes visibles en al menos una fachada. El guardado y los renders NBT cubren esa parte por separado |
| NOT RUN | Cobertura exhaustiva en cliente | Todas las combinaciones de idiomas, escalas y estados, asientos, orientaciones y poses; multijugador exhaustivo; GPU física y shaders |

El informe registra por separado el JAR, la ejecución y la aceptación artística. Las limitaciones del recorrido integral y de las fachadas impiden declarar cierre global V4.0. La [matriz](art/cobblemon_v4/qa/matriz-v4.csv) distingue la verificación ejecutada del estado de aceptación de cada elemento.
