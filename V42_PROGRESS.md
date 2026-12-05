# Progreso V4.2

Se verificó el bundle V4.1 y se publicó `engineering/v4.1-full-hardening` en el SHA exacto `6084972329a74b56fbd35d18a0cb70900de9a776`. La rama de trabajo es `engineering/v4.2-production-ready`.

| Área | Estado de trabajo |
| --- | --- |
| Persistencia | Bloqueo estable del diario, rechazo de cabeceras truncadas, comprobación del testigo del propietario en `level.dat` y pausa persistente ante recarga. |
| Red | Verificación de la instancia activa del jugador, límite por tick de servidor y limpieza de verificaciones al desconectar. |
| QA | Fronteras adicionales por terminación de procesos, recorridos de dinero virtual con reinicio, prueba de dos clientes y arnés de diario con JFR. |
| Arte y edificios | Recursos V4 preservados. Las tomas del arnés esperan las secciones que entran en el campo visual y registran qué áreas están disponibles. |
| Empaquetado | Versión `4.2.0` y pipeline con integridad de recursos, XML, dos perfiles CobbleDollars y comparación del JAR remapeado. |

Los once recorridos financiados pendientes completaron 14 rondas con cotejo del saldo, diario y testigo después de reabrir el mundo. La resistencia del diario completó 1.800 segundos, 2.051 ciclos y 29 reaperturas. El primer intento con dos clientes alcanzó el límite de memoria. La repetición con dos JVM directas completó la ronda y ambas reconexiones.

Coin Flip repitió la liquidación financiada con Beta 6.1 a 1920×1080 y reabrió un cuarto mundo. La ejecución final del Palace guardó 15 tomas con cero secciones y mallas pendientes. Los recorridos e incidencias se consignan en la matriz y en el informe de ingeniería.

El primer grupo financiado falló al cargar una configuración incompleta creada por el arnés. Se corrigió la plantilla para que use la migración a esquema 6. El primer intento de reabrir Crash dejó el cliente esperando al servidor. El volcado muestra que el servidor seguía procesando ticks. La repetición usa la secuencia de desconexión vanilla. Los intentos se conservan en las evidencias.

Los resultados finales, los SHA y los casos pendientes se consolidan en el informe de ingeniería. [Auditoría](AUDIT_V42.md)
