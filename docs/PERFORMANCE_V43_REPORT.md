# Cobble Royale V4.3 · rendimiento

La fase 5 parte de `2321166b4659fd07811170d01dac95e61bc951ad` y se publica en `engineering/v4.3-performance`. El entorno medido fue Minecraft 1.21.1, Java 21, Fabric Loader 0.20.1 y Cobblemon 1.8.4, en un Ryzen 5 5600G con RTX 5060 de 8 GiB. Se emplearon mundos desechables y Gradle Loom.

## Cambios con evidencia

- **Arranque Grand.** La unión de formas posterga la optimización del volumen hasta el final y comparte la forma de selección simétrica. Doce muestras tras ocho iteraciones de calentamiento sobre los 31 manifiestos dieron una mediana de **529,55 → 138,98 ms**, CPU del hilo **519,77 → 136,20 ms** y asignaciones **711,3 → 174,7 MB** por catálogo. La prueba verifica 3.188 combinaciones de parte y orientación para colisión y contorno. [Muestras](benchmarks/v43/performance/geometry.csv)
- **Render Grand.** Se transforma la normal una vez por cara, se reutiliza el vector de transformación en el hilo de renderizado y se usa el evento visual junto al reloj existente. En la captura Fabric de referencia, `drawFaces` encabezó las asignaciones Grand muestreadas por JFR. En la captura posterior quedó fuera de las primeras doce entradas. Las colas de frame cambiaron en ambos sentidos dependiendo de la escena. [Cliente](CLIENT_RENDERING_V43.md) · [JFR](benchmarks/v43/performance/client-fabric-jfr.json)
- **Evaluador de póker.** El cálculo compartido de máscaras y rangos redujo las asignaciones de Omaha de **420.504 a 5.784 B** por decisión del fixture. El p99 de veinte decisiones de Omaha en serie pasó de **5,61 a 2,94 ms**. La comparación exhaustiva de manos de cinco cartas mantuvo los resultados previos. [Servidor e IA](SERVER_BENCHMARK_V43.md)
- **Servidor y persistencia.** Las mesas sin sesión ya evitan trabajo de sesión, y ambas familias de sesión tienen retornos tempranos en reposo sin espectadores ni asientos. En carga, las sesiones conservan los controles de presencia, financiación, plazos y watchdogs. Un cambio de cadencia requeriría demostrar un ahorro y preservar esas transiciones. En la referencia, `STRICT` superó 50 ms de p99 a 20 mesas, coincidiendo con guardados generales periódicos en el laboratorio. [Servidor](SERVER_BENCHMARK_V43.md)

## Cobertura y verificación

| Subfase | Estado | Evidencia |
| --- | --- | --- |
| 5A · Referencia | PARTIAL | Nueve escenas físicas y los tres laboratorios de servidor. JFR, memoria y telemetría de GPU disponibles. La latencia de GPU por draw call queda sin atribución. |
| 5B · Tick | PASS | Inspección de sesiones y block entities, retornos tempranos, prueba de geometría y medición de mesas inactivas. |
| 5C · Economía | PASS | `INSTANT` y `STRICT` reproducidos con colas y guardados. Se preservó la confirmación de durabilidad. |
| 5D · Renderizado | PARTIAL | Se verificó el catálogo de 31 modelos y la ruta común Grand. Las cinco compactas comparten renderer; una se midió de forma individual. Contadores de draw calls y triángulos por modelo pendientes. |
| 5E · Animación | PARTIAL | Galería con estados sintéticos y Crash real, incluyendo ascenso y salida manual. No se midieron 17 rondas reales concurrentes. |
| 5F · Memoria | PARTIAL | Memoria de cliente y perfiles de GC/allocaciones. El alcance exacto de ciclos figura en el informe de memoria. |
| 5G · Red | PARTIAL | Proyección por destinatario y codec medidos, más dos clientes reales con contadores TCP y reconexión. Quedan pendientes bytes por familia de payload en un servidor concurrido. |
| 5H · IA | PASS | Contextos públicos de Hold’em y Omaha con mesas llenas, latencia y asignaciones por decisión y ráfaga serial. |
| 5I · Cliente | PARTIAL | Nueve escenas a 1080p con Fabric, Sodium, Sodium + Iris sin shader y con Complementary Reimagined. Las partidas reales simultáneas de los 17 juegos quedan pendientes. |
| 5J · Estrés | PARTIAL | Escalas 1/5/10/20/50/100 en GameTests acelerados y doce rondas con dos clientes reales. Queda pendiente la prueba prolongada a escala con clientes físicos, espectadores y cambios de chunks combinados. |
| 5K · Estructuras | PARTIAL | Colocación real y restauración de volúmenes sobre fixture. El tiempo de rollback con bloques y entidades reales queda pendiente. |
| 5L · Objetivos | PARTIAL | Menos asignaciones de geometría y render Grand. Sin mejora general confirmada de MSPT o FPS en todas las condiciones. |
| 5M · Regresión | PASS | 478/478 JUnit, 72/72 GameTests con cada Beta de CobbleDollars y `verifyReleaseJar`. |

[Traspaso](HANDOFF_V43.md) · [Memoria](MEMORY_V43_REPORT.md) · [Subgrafo](architecture/performance-v43-graph.json)

## Reproducción

Con Java 21 y cachés Gradle del proyecto, desde un worktree aislado:

```bash
./gradlew --offline -x runGameTest benchmarkGrandGeometry benchmarkCasinoFixtures
bash tools/performance_v43_server.sh confirmacion
bash tools/performance_v43_client.sh confirmacion
python3 tools/performance_v43_evidence.py
```

Las capturas JFR sin filtrar y los logs completos quedan en `build/v43-5/`. Los resúmenes publicados contienen métricas agregadas y nombres de símbolos. Para volver a medir la referencia, usa el arnés de `827a605` antes de las optimizaciones de producción. El recolector de evidencia usa las etiquetas de las series de este informe.

El artefacto verificado fue `cobble-royale-casino-4.2.0.jar`, SHA-256 `db430d568c4596c0a8591542488a44fea2f7facd9427a6ee4ca5892eedd7719d`. La suite preservó las 476 pruebas previas y añadió dos para geometría y rollback completo. [Resultados de regresión](benchmarks/v43/performance/regression.json)
