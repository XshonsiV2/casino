# Rendimiento y memoria V4.2

Las mediciones de cliente corresponden a Linux, Temurin 21.0.13.1, Xvfb y llvmpipe. El contenedor tenía 8 GiB de memoria y cuota de dos CPU. La prueba de cliente registra FPS, 1 % low y percentiles por frame. La de servidor mide tiempo trabajado por tick y estima TPS con tope de 20. Los valores describen el hardware observado y la actividad de los arneses.

El diagnóstico del servidor contabiliza guardados `INSTANT`, latencia media y máxima, solicitudes admitidas, devoluciones pendientes y confirmaciones en curso. Las escrituras de Minecraft permanecen en su hilo previsto. La verificación del archivo y el diario usan workers propios. La desconexión limpia la verificación pendiente del jugador. El renderer conserva geometría, atlas, culling y animaciones.

La señal 137 de V4 coincide con la convención de salida por SIGKILL. El historial conservado carece de contador contemporáneo de OOM y de información de la señal que permitan atribuir la causa. Los arranques de V4.2 conservan contador de memoria del cgroup, RSS, estado de salida y evidencia incremental. La espera por una recarga de idioma se vincula ahora al futuro de Minecraft y al resultado del overlay.

La ejecución continua de los 17 juegos Grand completó la recarga de `es_es` en 21.560 ms después de jugar el catálogo. El cliente siguió capturando y guardó el mundo. Registró 2.224 muestras, 11,42 FPS medios, 1,42 FPS de 1 % low y tiempos de cuadro p50/p95/p99 de 68,16/169,35/247,58 ms. El pico del cgroup fue 5.653 MiB y los contadores de OOM quedaron sin incremento. El entorno denegó el acceso a `dmesg`. [Evidencia reproducible](ENGINEERING_V42_REPORT.md)

El arnés de resistencia verifica el journal real y su fsync con 2, 5, 10 y 20 identidades sintéticas. Comprueba reservas repetidas, resultados, pérdidas, reembolsos, confirmaciones, compactación y reaperturas. JFR registra el proceso. El perfil de resistencia del diario complementa a las pruebas de servidor y clientes. [Verificación](ENGINEERING_V42_REPORT.md)

## Medidas registradas

| Escenario | MSPT p50 | MSPT p95 | MSPT p99 | Máximo | Muestras |
| --- | ---: | ---: | ---: | ---: | ---: |
| 12 mesas activas simuladas | 0,9550 | 4,3369 | 21,0877 | 53,2261 | 160 |
| 20 mesas activas simuladas | 1,4293 | 8,2131 | 66,0102 | 192,8110 | 160 |

El escenario de 20 mesas procesó 133 acciones, 160 instantáneas y 27 confirmaciones durables. Los 27 guardados inmediatos tuvieron una media de 5,9036 ms. Los dos escenarios estimaron 20 TPS con tope de 20 y los valores p99 y máximo muestran las demoras puntuales. Los logs incluyen escalones de mesas inactivas y GC. La durabilidad aún requiere guardar las entidades en el hilo servidor.

El objetivo operativo es sostener 20 TPS con p95 inferior al presupuesto de 50 ms por tick y una cola que vuelva a vaciarse bajo carga representativa. Esta pasada simulada cumplió el presupuesto p95. Los picos y la falta de un ensayo público sostenido mantienen abierta la revisión de latencia.

La primera ejecución con dos clientes y tres daemons de Gradle llegó al límite de 8 GiB. El cgroup registró un proceso terminado por OOM. El segundo intento lanzó los dos clientes directamente, con 1.550 MiB de heap máximo por cliente. Completó la ronda y las dos reconexiones con un pico muestreado de 7.720 MiB y sin incrementos de OOM. El contador agregado de recepción en loopback aumentó 3.243.883 bytes durante esa ejecución. Incluye el arranque, la transferencia de chunks, las partidas y las reconexiones.

La prueba de diario aislado se ejecutó en `fc34a2f`. Duró 1.800 segundos, ejecutó 2.051 ciclos y reabrió 29 veces. Todos los lotes muestreados acabaron con cero operaciones pendientes. La presión de memoria de la primera prueba con dos clientes generó un intervalo sin muestras de 170 segundos. El log conserva ese intervalo y las operaciones posteriores. JFR registró 1.623 muestras de CPU del proceso, con mediana de 0,332 % y máximo de 36,213 % según el denominador de la JVM.
