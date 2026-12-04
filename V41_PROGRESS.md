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
