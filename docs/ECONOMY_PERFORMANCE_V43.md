# Fase 2C · rendimiento de la economía

Base de producción `a9ea0af8f5603d01c735165f63e06ba8774452cb`, rama `engineering/v4.3-journal` al cierre de 2B. Java 21, Minecraft 1.21.1, Fabric, Cobblemon 1.8.4 y NVMe/Btrfs local. El laboratorio de Minecraft usa CobbleDollars Beta 5.1 con jugadores simulados. La regresión final también ejecuta Beta 6.1.

## Cambio y garantías

El diario agrupa hasta 32 mutaciones contiguas que ya están admitidas al ejecutar el worker. Comparte un `force(true)` para las tramas que escribió el grupo. Mantiene FIFO, límites de admisión y cupos reservados de liquidación. Las lecturas, diagnósticos y compactación impiden adelantar mutaciones. Un futuro de éxito y el indicador leído por el polling se publican después del forzado. Si falla el grupo, los futuros fallan y el diagnóstico conserva los últimos recuentos confirmados. El replay puede encontrar un prefijo completo de un grupo sin acuse. Reconcilia esos eventos con el testigo de jugador igual que tras una escritura individual. [Formato](JOURNAL_FORMAT_V43.md)

Se conservan el formato de tramas, los checksums, el checkpoint V4.3, los bloqueos y la política de orden por jugador. Los GameTests de modos verifican el guardado nativo y `instantResaveNeeded` al cambiar de `STRICT` a `INSTANT`.

## Diseño del laboratorio

- **Diario aislado.** 400 rondas por serie, 1, 5, 10, 20, 50 y 100 clientes virtuales, tres series de 20. Cada cliente hace reserva, confirmación, resultado, consulta del crédito y confirmación, sin llamadas a Minecraft. Se valida la suma exacta por jugador y un diario sin trabajo pendiente al final. El pico muestral de cola se toma al admitir cada reserva. [Línea base](benchmarks/v43/economy-journal-before.csv) · [Final](benchmarks/v43/economy-journal-after.csv)
- **Fabric GameTest.** 1, 5, 10, 20, 50 y 100 mesas con jugador simulado. El mismo laboratorio añade acciones cada cuatro ticks, calienta 40 ticks y registra 160. `STRICT` fuerza un guardado vanilla de todos los jugadores cada 20 ticks sólo en el arnés de QA, porque el test acelerado no alcanza el intervalo normal. `INSTANT` mide los guardados iniciados por la economía. La métrica `tps` se deriva del tiempo medio de tick y se acota a 20. Quedan registrados MSPT, GC, heap, colas y pendientes muestreados, operaciones, guardados y snapshots. Las muestras de una mesa registraron acciones y cero operaciones económicas en esta configuración. Su rendimiento económico se comprueba con la serie de un cliente del diario aislado. [CSV Fabric](benchmarks/v43/economy-server.csv)
- **JFR.** Las grabaciones incluyen arranque y todos los lotes de cada perfil. Se extrajeron CPU, GC, asignaciones muestreadas, bloqueos, pausas y pilas con forzado de archivos. Las grabaciones crudas quedan en `build/v43-2c` de la copia de QA. La exportación publicada excluye rutas, argumentos privados y variables de entorno. [Resumen JFR](benchmarks/v43/economy-jfr-summary.json)

## Resultados y alcance

Con 20 clientes del diario aislado, la mediana de tres series pasó de **138,87 a 1.292,00 rondas/s** (9,3×). El p95 mediano bajó de 147,27 a 17,65 ms y el p99 mediano de 153,25 a 18,69 ms. Con un cliente se midieron 132,30 y 130,67 rondas/s. Con 100 clientes, 139,15 y 2.773,85. Todos los historiales de referencia terminaron conciliados. El arnés de carga mide rondas del diario, no pagos por segundo de un servidor con clientes conectados.

| Minecraft, 20 mesas | p95 antes → después | p99 antes → después | Máximo antes → después |
| --- | ---: | ---: | ---: |
| `INSTANT` | 1,31 → 2,57 ms | 19,89 → 15,94 ms | 20,71 → 30,37 ms |
| `STRICT` | 35,91 → 50,62 ms | 92,20 → 125,02 ms | 95,90 → 136,20 ms |

En `STRICT` las ocho llamadas de guardado de prueba pasaron de 643,31 a 942,94 ms acumulados en esa muestra de 20 mesas. Una ejecución anterior del candidato obtuvo 27,30 ms p95 y 90,60 ms p99, con el mismo arnés. Los ticks muestran dispersión y no demuestran una mejora reproducible de MSPT. La muestra `STRICT` final de 20 mesas no cumple el objetivo orientativo de 50 ms p95. `INSTANT` quedó por debajo de 50 ms p95 y p99 en esa configuración y mantuvo picos mayores en cargas superiores. Las mediciones con clientes simulados no certifican 20 TPS sostenidos en producción.

El cuello de botella que motivó el lote fue la serialización de forzados del diario bajo carga concurrente. En NVMe, la línea base mantuvo prácticamente el mismo throughput al aumentar los clientes y elevó la latencia por ronda. Las pruebas de saturación ya inducen un disco lento mediante un punto de control de I/O, comprueban que la cola rechaza carga nueva y dejan terminar el reembolso admitido. Los tests nuevos comprueban un solo forzado para un grupo, ausencia de acuses anticipados, diagnóstico al fallar, reapertura, indicador de pendientes y drenaje al cerrar.

Se inspeccionaron `CasinoEconomy`, `CasinoServer`, `PlayerCheckpoint`, `CobbleDollarsAdapter` y las publicaciones económicas de ambas sesiones. Se conservó la lectura del saldo vivo de CobbleDollars y la deduplicación de payloads que ya comprueba revisión y campos privados. No se cambió la frecuencia de guardado ni la red sin una señal repetible de mejora. Una caché de saldo podría ocultar mutaciones externas. Reordenar las operaciones para adelantar consultas o créditos cruzaría barreras de orden. El agrupamiento acotado conserva la cola existente y mide la mejora en la ruta donde se observó.

## Reproducción y regresión

Compila `tools/JournalConcurrency.java`, las clases del diario y `PlayerStatistics.java` con Gson 2.11.0. Ejecuta `JournalConcurrency <directorio-nuevo> 400 1 5 10 20 50 100 20 20` con la JVM `-Xms256m -Xmx1g` y el mismo sistema de archivos en ambas versiones.

```bash
./gradlew runGameTest -PcasinoBenchmark -PcasinoBenchmarkCounts=1,5,10,20,50,100 \
  -PcasinoBenchmarkMode=INSTANT -PcasinoBenchmarkRunDir=build/run/gameTest/qa-instant \
  -PcasinoBenchmarkJfr="$PWD/build/qa-instant.jfr"
```

Repite con `STRICT` y un directorio de ejecución nuevo. Usa `tools/economy_benchmark_csv.py` para extraer las filas de los logs y `tools/summarize_economy_profile.py` con el ejecutable `jfr` de Java 21 en el PATH.

| Estado | Evidencia |
| --- | --- |
| PASS | JUnit completo en Java 21, 422 pruebas sin fallos ni omisiones. |
| PASS | Beta 5.1, 45/45 GameTests por modo con 39 pruebas de regresión y seis escenarios de medición en cada ejecución. |
| PASS | Beta 6.1, 39/39 GameTests con el proveedor real. |
| PASS | `verifyReleaseJar`, SHA-256 `06fb4fec1586fc0748fe6c3fffcf5a0bb5b380527c162a15366a9b20e2086e20`. |
| PARTIAL | La prueba de economía en Minecraft cubre clientes simulados y seis tamaños. Las transacciones y latencias de detalle provienen del diario aislado. El laboratorio no mide una red ni almacenamiento remoto. |
| NOT RUN | Carga con clientes gráficos reales o servidor de producción. |
