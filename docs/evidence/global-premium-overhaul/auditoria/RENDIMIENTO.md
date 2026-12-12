# Comparación de microbenchmarks de CPU

Base de Merchants V5.0 ef339e0 y copia aislada del candidato del rediseño, tomada el 12 de diciembre de 2026 a las 00:43 de Bogotá. Se ejecutaron las dos copias en secuencia, con AMD Ryzen 5 5600G, afinidad Linux 7–11, Java 21.0.13.1, repositorios Gradle fuera de línea y los mismos límites de trabajadores y memoria. La compilación y las ocho pasadas de calentamiento de geometría precedieron las muestras. Durante las mediciones hubo procesos de verificación del proyecto en otros JVM. [Geometría, 12 muestras por revisión](bench-geometria-cpu.csv) · [Motores y codecs, 2.000 muestras por escenario](bench-juegos-cpu.csv) · [Resumen](bench-cpu-resumen.json)

| Escenario | Base | Candidato |
| --- | ---: | ---: |
| 61 manifiestos Grand, mediana de tiempo de pared | 255,541 ms | 308,000 ms |
| 61 manifiestos Grand, mediana de CPU del hilo | 229,720 ms | 255,697 ms |
| 61 manifiestos Grand, mediana de asignación del hilo | 195.951.608 B | 196.059.248 B |
| Hold’em, 20 decisiones en serie, p99 | 3.991,511 µs | 1.931,125 µs |
| Omaha, 20 decisiones en serie, p99 | 8.573,157 µs | 4.785,263 µs |
| Codec ruleta espectador, p99 | 21,222 µs | 55,617 µs |
| Codec Omaha espectador, p99 | 55,039 µs | 76,010 µs |
| Codec Omaha sentado, p99 | 10,831 µs | 16,986 µs |

Los archivos Java de los motores, GrandAssemblySpec y los manifiestos medidos son idénticos byte por byte entre copias. Los paquetes de los tres ejemplos quedaron en 59, 154 y 180 bytes. La asignación mediana de geometría cambió un 0,055 %. El tiempo de pared y las colas de latencia variaron en ambos sentidos. Con estas corridas y la carga concurrente, las variaciones temporales quedan sin atribución a los cambios comerciales o de interfaz.

Estos microbenchmarks miden el análisis de geometría, decisiones de IA y codecs de los juegos. Las métricas de FPS, GPU, MSPT con clientes activos, heap del servidor, renderizado de las tarjetas y latencia de compras pendientes requieren carga y escenas dentro de Minecraft. El benchmark histórico del proyecto mide otros escenarios y se conserva como referencia separada de estas cifras. [Rendimiento histórico](../../../PERFORMANCE_V43_REPORT.md)

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk \
taskset -c 7-11 ./gradlew --offline --no-daemon --console=plain --max-workers=3 \
  -Dorg.gradle.jvmargs=-Xmx2g benchmarkGrandGeometry benchmarkCasinoFixtures -x runGameTest
```

El script [leer-benchmarks.py](leer-benchmarks.py) extrae las dos tablas de los logs Gradle. La misma configuración se usó para ambos estados del repositorio.

## Regresión focalizada independiente

La copia aislada del candidato pasó 11 pruebas sin fallos en las suites de persistencia/selección del mercado (7), codec comercial (3) y paridad de traducciones (1). La ejecución focalizada excluyó explícitamente GameTest. La primera ejecución más amplia detectó que la prueba heredada esperaba 32 × 32 para las nuevas texturas volumétricas de 64 × 64 y que la copia de trabajo de laboratorio omitía fuentes de Atelier. La expectativa de recursos y la inclusión de arte editable en la validación integral se comprueban en la fase de integración. [Resultado focalizado](unidades-focalizadas.json)
