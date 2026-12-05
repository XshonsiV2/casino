# Memoria de QA V4.1

El recorrido V4 registró una terminación 137 durante una recarga de idioma después de 118 capturas. El registro disponible no incluye `memory.events`, un volcado de heap, uso nativo de OpenGL ni registro de la señal. El código indica terminación por SIGKILL y es compatible con un límite del contenedor, una intervención externa o la terminación del proceso por su supervisor. La causa histórica queda como PARTIAL.

Los máximos de la configuración original eran 3 GiB para el daemon Gradle y 4 GiB para el cliente de QA. A esos límites se añadían memoria nativa JVM, recursos del renderizador, cache del sistema de archivos y descargas. Los máximos de heap representan capacidad y el consumo real se obtuvo mediante muestreo cuando el cliente arrancó. No hay evidencia de retención de heap a largo plazo en el incidente histórico.

La configuración de QA separa los grupos por arranque, elige el idioma en `options.txt`, usa 3 GiB de heap de cliente y 1.400 MiB de heap de Gradle, y guarda el JSON de forma incremental. Las imágenes se cierran después de cada escritura. El muestreo incluye RSS Java, `memory.current` y contadores de OOM del cgroup de 8 GiB. El límite del cgroup incluye procesos, caché de páginas y memoria del kernel asociada. El RSS puede incluir páginas compartidas y no equivale a memoria nativa.

El entorno de compilación se ejecuta con dos CPU de cuota. Los GameTests dedicados y los recorridos gráficos se ejecutan por separado para que la comparación se pueda reproducir.

## Muestras

Durante la recarga inicial del primer grupo, `jcmd VM.native_memory` registró 2.145 MiB comprometidos por Native Memory Tracking, con 1.762 MiB de heap comprometido. La diferencia rastreada fue de 383 MiB. `GC.heap_info` registró 1.438.720 KiB usados. Las bibliotecas externas y el OpenGL por software tienen asignaciones que Native Memory Tracking puede omitir.

El máximo muestreado del cgroup fue 6.525 MiB en el primer grupo de cinco mesas compactas. El máximo de RSS de un proceso Java fue 3.720 MiB durante la repetición de los clásicos Grand. Las 14 ejecuciones con contadores de inicio y fin registraron cero incrementos en `oom` y `oom_kill`. El primer intento ultrapanorámico terminó al interrumpirse el entorno durante la creación del mundo y conserva estado NOT RUN. La repetición completó un ciclo.

`client/client-measurements.csv` incluye máximos, contadores y percentiles de frame. Los informes por grupo conservan la serie original. La investigación de la señal histórica sigue abierta con la evidencia disponible. [Rendimiento](PERFORMANCE_V41_REPORT.md)
