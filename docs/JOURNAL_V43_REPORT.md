# Fase 2B · almacenamiento y recuperación

La compactación V4.3 transmite un checkpoint de longitud variable en segmentos de 64 KiB y publica el conjunto mediante reemplazo atómico tras forzarlo a disco. Conserva el UUID, las rondas cerradas, el orden y recibos de operaciones conocidos, las marcas de jugadores y las estadísticas. Con un crédito pendiente o una ronda abierta, la compactación se rechaza y se conserva el historial. [Formato](JOURNAL_FORMAT_V43.md) · [Migración](JOURNAL_MIGRATION_V43.md)

Se evaluó aumentar el tamaño de una sola trama, usar varios archivos coordinados o escribir segmentos dentro del reemplazo existente. Una trama más grande exige materializar todo el checkpoint y vuelve a traer un techo de archivo. Varios archivos requieren publicar y recuperar un manifiesto y gestionar más artefactos. Los segmentos en el mismo archivo reutilizan el protocolo de reemplazo, añaden validación global y acotan la memoria auxiliar. El coste residente de los índices históricos sigue siendo lineal.

## Revisión de la fase 2A

Se revisaron `b7fdd9e`, `3574f07`, `7ed9001`, `7b28e99` y `bb73efb`. El GameTest de bloqueo confirmó dos esperas de cinco segundos consecutivas bajo almacenamiento bloqueado (10.001 ms). El cierre usa ahora una espera de cinco segundos para el drenaje combinado. El worker mantiene el cierre en cola hasta completar lo admitido, aunque la espera de Minecraft expire. El arnés restaura el polling de la misma instancia que aisló, sólo desde el test que lo adquirió, y espera el cierre del diario reabierto antes de eliminar sus archivos temporales.

Las pruebas de 2A y su código se cotejaron para la pausa de reembolsos, reapertura de rondas abiertas, guardas de callbacks tardíos de financiación y guardado, y conservación de sub-botes de Omaha. El watchdog de sesión y los guards de identidad se revisaron en código. Las pruebas existentes cubren los estados y desenlaces relevantes y el arnés de conservación. No se añadió una inyección específica en cada callback tardío de cada tipo de mesa.

## Evidencia de almacenamiento

| Estado | Verificación |
| --- | --- |
| PASS | Regresión JUnit Java 21. 419 pruebas, sin fallos ni omisiones. |
| PASS | GameTests Fabric Beta 5.1 `cqsHXSXe` y Beta 6.1 `NQdxKsW7`. 39/39 en cada perfil. |
| PASS | `verifyReleaseJar`. SHA-256 `3a87158bd0cf2163a61451c72226652ac179a7363bdfaf0fa5d9ff13edf74f47`. |
| PASS | Procesos JVM abortados antes y durante append, antes y después de forzar, y alrededor del reemplazo y de la sincronización del directorio. Prueba de bloqueo entre procesos y reapertura inmediata. |
| PASS | Segmentos perdidos, repetidos, desordenados, truncados o con CRC alterado, alteración de identidad y digest, corte del cierre y conservación de evidencia. |
| PASS | Error de reemplazo y falta de reemplazo atómico inyectados. Directorio no utilizable real. Escritura incompleta por ENOSPC simulado. Almacenamiento lento y saturación inducidos con cola acotada. |
| PASS | Fixtures V4.2 y 2A, crédito desconectado, estadísticas y testigos incoherentes. La prueba GameTest cubre desconexión, reinicio y reconexión con el proveedor real. |
| PARTIAL | Los abortos demuestran muerte del proceso y las inyecciones ejercitan las rutas de I/O. No simulan corte eléctrico, fallo de controlador ni un volumen físico agotado. |
| NOT RUN | Cliente gráfico, propietario de mundo integrado en vivo y comportamiento en sistemas de archivos ajenos al entorno de prueba. |

## Escala de historial

Java 21, JVM `-Xms256m -Xmx2500m`, AMD Ryzen 5 5600G. Las pruebas sintéticas generan tramas históricas válidas mediante escritura con búfer. Las rondas durables usan `CasinoJournal` con cuatro eventos forzados por ronda, en secuencia. Se midieron en almacenamiento local NVMe/Btrfs y en tmpfs para distinguir el coste de la llamada al sistema del almacenamiento persistente. Las cifras de tmpfs carecen de persistencia ante un reinicio del host.

Sólo las cadenas UUID de una colección JSON de rondas ocupan `39 × rondas − 1` bytes antes de las llaves y otros campos. Con 53.774 rondas ya rebasan 2 MiB. La regresión con 55.000 IDs demostró el rechazo en 2A y la compactación y reapertura en 2B. Las mediciones hasta 1.000.000 preservaron los recuentos, importes y marcas, retuvieron los recibos esperados y recuperaron un reembolso pendiente al reabrir. Los CSV incluyen bytes, carga, apertura, compactación, recuperación, pico muestral de heap, incremento residente tras GC, p50/p95/p99, recuento de índices y estadísticas.

- [NVMe/Btrfs, 10.000 rondas durables](benchmarks/v43/journal-durable-nvme.csv). La carga de 100.000 rondas durables en NVMe se interrumpió tras obtener el escenario de 10.000. El millón de rondas se validó con el generador sintético.
- [NVMe/Btrfs, 10.000, 100.000 y 1.000.000 de rondas sintéticas](benchmarks/v43/journal-synthetic-nvme.csv).
- [tmpfs, 10.000 y 100.000 rondas con las llamadas `force` de producción](benchmarks/v43/journal-durable-tmpfs.csv).
- [tmpfs, 10.000, 100.000 y 1.000.000 de rondas sintéticas](benchmarks/v43/journal-synthetic-tmpfs.csv).

Para reproducir, compila `tools/JournalScale.java`, `service/journal/*.java` y `service/stats/PlayerStatistics.java` con Java 21 y Gson 2.11.0, y ejecuta `JournalScale <directorio-nuevo> synthetic 10000 100000 1000000` o `JournalScale <directorio-nuevo> durable 10000` con las clases y Gson en el classpath. Usa un directorio de QA en el sistema de archivos que quieras medir. El rendimiento de la fase sintética se refiere a la generación de tramas, mientras que las columnas de apertura, compactación y recuperación llaman al motor real. El heap es una muestra del proceso y los tiempos incluyen la JVM y el sistema de archivos de esa ejecución. No se midieron ticks de Minecraft en este arnés.
