# Rendimiento V4.1

## Servidor dedicado

Se ejecutó `./gradlew -PcasinoBenchmark=true runGameTest` con Java 21, Minecraft 1.21.1, CobbleDollars Beta 5.1 y una cuota de dos CPU. Cada escalón de mesas inactivas usa 100 muestras tras un calentamiento. La carga activa usa 12 mesas y 12 jugadores simulados del servidor, con 160 muestras. Los percentiles son el tiempo de trabajo por tick. Los TPS reportados se estiman a partir de ese tiempo con tope de 20.

| Escenario | p50 MSPT | p95 MSPT | p99 MSPT | TPS | Heap usado MiB |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 mesa inactiva | 0,1402 | 0,2185 | 0,4161 | 20,00 | 1057 |
| 10 mesas inactivas | 0,0955 | 0,1819 | 0,2004 | 20,00 | 1060 |
| 25 mesas inactivas | 0,0970 | 0,2124 | 0,3230 | 20,00 | 1063 |
| 50 mesas inactivas | 0,0943 | 0,1683 | 0,2398 | 20,00 | 1066 |
| 100 mesas inactivas | 0,1154 | 0,5897 | 0,7395 | 20,00 | 1071 |
| 250 mesas inactivas | 0,1197 | 0,2552 | 0,2755 | 20,00 | 1074 |
| 12 mesas activas | 1,2202 | 5,4638 | 41,4715 | 20,00 | 1040 |

El escenario activo registró 72 acciones, 97 instantáneas, 16 operaciones económicas y 16 checkpoints. El máximo fue 57,8107 ms. Dos ejecuciones previas registraron p95 de 3,5619 y 22,8256 ms y máximos de 65,2912 y 99,0659 ms, respectivamente. Las muestras por escalón comparten una JVM y un orden de ejecución. El calentamiento, el trabajo de los perfiles y el entorno pueden sesgar la comparación entre tamaños. Falta aislar la contribución de los guardados `INSTANT` y las colas bajo carga sostenida. El benchmark cuenta instantáneas y no mide bytes de red. Los registros de las tres pasadas están en `logs/`.

## Cliente

OpenGL se comprobó con Mesa 25.0.7, llvmpipe LLVM 19.1.7 y Xvfb. Los tiempos de cuadro incluyen el trabajo real del arnés, transiciones y captura. El 1 % low se calcula como la inversa del promedio de los tiempos del 1 % de cuadros más lentos. La primera pasada de 1280×720 produjo 233 muestras y registró 7,90 FPS medios, 1,32 FPS de 1 % low y p50/p95/p99 de 92,22/307,56/558,79 ms. Las métricas finales por grupo se guardan en `playthrough_log.json`. El fichero `opengl.log` identifica el renderer. La GPU física y su VRAM quedan como NOT RUN.

En las ejecuciones registradas, el intervalo entre el primer aviso de recarga y el final de la carga de recursos de Cobblemon osciló entre 14 y 20 segundos. La creación del mundo desechable empezó en el mismo segundo. Los tiempos tienen resolución de un segundo y salen del log de arranque. Cada ejecución registra una sola recarga del gestor de recursos durante ese arranque. El fichero `client/startup-resource-timings.csv` conserva los marcadores y sus diferencias.

## Cambios y límites

La optimización aplicada al arnés limita retención de muestras, divide recursos por arranque, evita recargas de idioma entre grupos y escribe sus resultados incrementalmente. La tasa de instantáneas conserva la telemetría de vuelo y el limitador global. La preservación de geometrías, texturas y grupos se comprueba contra V4. Quedan pendientes perfiles comparables de asignaciones por frame y tick, tiempo de recarga aislado, paquetes en bytes y escalones de mesas activas superiores a 12. [Memoria](MEMORY_V41_REPORT.md)

La inspección de `GrandAssemblyRenderer` encontró una caché de mallas por especificación registrada y seguimiento por entidad mediante referencias débiles. Ambas se limpian en la recarga de recursos. El dibujo utiliza el atlas de bloques y comprueba distancia y frustum sobre la caja del conjunto, que puede extenderse más allá del bloque raíz. `MinigameBlockEntity` sólo avanza el reloj visual en fases activas y la sesión retorna temprano cuando el vestíbulo está vacío. Las operaciones del diario usan su propio escritor. La comprobación de checkpoint también va a un trabajador. El guardado de jugador solicitado por `INSTANT` permanece en el hilo de Minecraft y es una ruta de interés para perfilar antes de alterar la persistencia.
