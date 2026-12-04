# Progreso V4.1

Rama `engineering/v4.1-full-hardening`, base exacta `6bff7ccc18213fa54be3085826fb88f3238353da`.

| Fase | Estado | Evidencia |
| --- | --- | --- |
| A. Auditoría | PARTIAL | Inventario del commit base, contratos previos y primer triaje en [AUDIT_V41.md](AUDIT_V41.md). |
| B–D. Economía y autoridad | PARTIAL | Integración planificada con la única instancia de CasinoEconomy y el mismo diario por mundo. |
| E–J. QA, memoria, estructuras y empaquetado | NOT RUN | Gradle está preparando dependencias. |

Archivos iniciales `AUDIT_V41.md` y `V41_PROGRESS.md`. Los verificadores de recursos base comprobaron 17 juegos, 14 muebles, 58 grupos y 13 segmentos. El primer Gradle falló al conectar directamente. El reintento usa el proxy del entorno y el Wrapper con SHA-256 declarado.

Decisión inicial. El modo persistente se activa por juego desde configuración del servidor. Las instalaciones existentes mantienen sus rondas de práctica hasta que se habilite el modo. Las reservas y la liquidación se registran antes de revelar el resultado final.

Próxima tarea. Cerrar los defectos de diario, implantar el ciclo de reserva y liquidación de los doce juegos y verificarlo con ambas versiones del proveedor.

## Correcciones implementadas

- `e077327` mantiene el bloqueo en los dos canales del diario al compactar y reintenta devoluciones cuando la cola está saturada.
- `16fed86` añade reserva y liquidación común, configuración por juego, presentación de la unidad en cliente y casos parametrizados para los doce controladores.
- `a3720ef` corrige el bloqueo observado en el primer GameTest dedicado. El hilo servidor esperaba la devolución y el futuro dependía de ese mismo hilo. La evidencia del intento quedó en `gametest-beta51-thread-dump.txt`.
- `02d2fc7` convierte el GameTest de devolución a espera por ticks, ejecuta las rondas compactas con el flujo clásico y guarda el progreso del cliente por partida.
- `76102d6` exige confirmación individual en Stud y Omaha y verifica que el coste mostrado coincida con la ronda que se intenta iniciar.
- `fdef5f0` incluye el script de repetición por grupos y recolección de memoria de cgroup.

Últimas pruebas. 278 JUnit antes de añadir la confirmación grupal. Beta 5.1 completó 33 GameTests incluidas las tres mediciones de rendimiento. Se está comprobando Beta 6.1 y queda pendiente la pasada final de JUnit para el código con confirmación. La comparación de 31 ensamblajes y NBT V4 terminó correctamente.

Fase actual. Verificación en cliente, documentación de operación y validación del JAR final. Los artefactos de ejecución están en `/workspace/work/v41-evidence` en Cloud. El montaje `/codex` de la conversación no existe en esta máquina y el usuario del proceso carece de permisos para crearlo.
