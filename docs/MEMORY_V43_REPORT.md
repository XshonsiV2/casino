# Memoria V4.3

Las cifras corresponden a muestras agregadas con una JVM Java 21 por cliente. RSS es memoria residente del proceso. El total comprometido de Native Memory Tracking incluye el heap y otras regiones de HotSpot. VRAM es el máximo agregado de la GPU del equipo medido por `nvidia-smi`, incluyendo el compositor. [Evidencia](benchmarks/v43/performance/client-hardware.json)

| Cliente Fabric a 1080p | Referencia | Posterior |
| --- | ---: | ---: |
| RSS máximo muestreado, KiB | 4.211.788 | 4.221.884 |
| Total NMT comprometido máximo, MB | 3.283 | 3.310 |
| VRAM de host máxima muestreada, MiB | 1.601 | 1.595 |
| GPU máxima muestreada | 85 % | 87 % |
| Pausas GC acumuladas de JFR, ms | 1.817,1 | 1.501,4 |

La geometría asignó 174,7 MB por las 31 especificaciones después de la optimización, frente a 711,3 MB en la referencia. El volumen liberable de asignaciones temporales de esa prueba se distingue de la memoria retenida por el catálogo. En JFR el peso de asignaciones atribuido a `drawFaces` superó 42 GB estimados durante la ejecución de referencia. Es un peso de muestreo acumulado, distinto del heap máximo y del volumen residente. En el candidato quedó fuera del resumen de las doce rutas principales. [Muestras de geometría](benchmarks/v43/performance/geometry.csv) · [JFR](benchmarks/v43/performance/client-fabric-jfr.json)

## Ciclos y retención

| Verificación | Estado y alcance |
| --- | --- |
| Apertura y cierre de interfaz | PASS. Doce ciclos de Slots antes y después en cliente real. |
| Colocación y eliminación | PASS en QA de una mesa aislada, con cobertura adicional de limpieza multibloque en JUnit y GameTests. |
| Recarga de recursos y reapertura de mundo | PASS. Dos recargas en la galería seguida del cierre del mundo y la apertura de otro mundo vacío. |
| Desconexión y reconexión | PASS en GameTests de ciclo de vida y privacidad con ambos perfiles de CobbleDollars. |
| Sesión dedicada extendida y reconexión | PASS. Dos clientes compartieron doce rondas en 3 min 18 s y reconectaron como espectadores. [Dedicado](benchmarks/v43/performance/dedicated-soak.json) |
| Carga y descarga prolongada de chunks y prueba de retención del heap en dedicado | NOT RUN. |

Los rigs se acotan al catálogo y se invalidan al recargar. Los trackers Grand se guardan en un mapa con claves débiles y sus valores contienen estado temporal sin retener la entidad. Los cierres de sesión se desregistran del runtime y el ciclo de parada elimina el runtime del servidor. Los resultados de una sesión corta permiten verificar ciclos y máximos observados. Para evaluar crecimiento permanente se necesitan más muestras bajo una carga repetida y comparable.

El ciclo real de cliente registró **1.572 → 1.594 → 1.614 MB** de heap tras GC completo en la galería y las dos recargas. Bajó a **1.551 MB** tras cerrar el mundo y registró **1.681 MB** en el mundo nuevo. El arnés fuerza GC sólo en esta prueba de ciclo, fuera de las ventanas de frametime. [Muestras de ciclo](benchmarks/v43/performance/client-hardware.json)
