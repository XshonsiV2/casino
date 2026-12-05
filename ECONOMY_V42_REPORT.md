# Economía virtual V4.2

Los doce minijuegos adicionales comienzan en práctica en la configuración por defecto. Activar una entrada por juego en `minigameWagers` hace que el servidor reserve y liquide CobbleDollars en las rondas futuras. Las rondas abiertas conservan el modo, los importes y las reglas con los que comenzaron, incluso después de una recarga. Los puntos temporales de práctica viven en la sesión y el diario registra exclusivamente operaciones financiadas. [Administración](docs/ADMIN_V42.md)

La reserva durable identifica jugador, ronda y solicitud. El débito se aplica en el hilo de Minecraft y se confirma tras comprobar el testigo en el guardado del jugador. En el mundo integrado también se coteja la copia en `level.dat`. El diario vincula cada premio o devolución a una sola liquidación de ronda. Las réplicas de una solicitud conservan los mismos efectos y los importes se comprueban como `BigInteger` dentro de los límites configurados. [Contrato anterior](ECONOMY_V41_REPORT.md)

Una incoherencia entre saldo, diario y testigo pausa las operaciones afectadas. El bloqueo lateral conserva un propietario durante la compactación. Al fallar el almacenamiento se conserva el archivo anterior cuando el fallo ocurre antes de reemplazarlo y se mantiene el diagnóstico del servicio. El servidor mantiene la pausa durante una recarga. Los datos ambiguos requieren revisión administrativa. [Auditoría](AUDIT_V42.md)

| Escenario | Estado | Evidencia |
| --- | --- | --- |
| Caída antes de reservar, después de reservar y antes de publicar el NBT de débito | PASS | `CasinoProcessRecoveryTest` termina JVM hijas en las fronteras y coteja saldo, registro y trabajo pendiente al reabrir. |
| Caída con débito o devolución ya guardados y antes de la confirmación | PASS | La reapertura confirma el testigo sin duplicar el importe. El caso usa un saldo inicial superior a `Long.MAX_VALUE`. |
| Caída con resultado confirmado y crédito pendiente | PASS | El crédito se conserva y el resultado previo impide volver a cerrar la ronda como devolución. |
| Guardado `STRICT` e `INSTANT`, saturación y preservación de modalidad al recargar | PASS | GameTests dedicados con ambos perfiles Beta. |
| Escritura incompleta y fallo de I/O de compactación | PASS | JUnit distingue la cola truncada de una corrupción completa y verifica que la compactación fallida conserva los datos y el diagnóstico. |
| Liquidación financiada de los doce minijuegos | PASS | Cuatro mundos reabiertos con 15 rondas observadas. Los archivos exportados permiten verificar reservas, operaciones, resultado y saldo guardado. |
| Saldos clásicos | PASS | Diez partidas de los cinco juegos, repartidas entre clientes Grand y Compact. |
| Disco lleno, caída durante el cierre de Minecraft e interrupciones en servidor público | PARTIAL | Hay pruebas aisladas de almacenamiento y caída. Queda la campaña con fallos de disco y conexiones reales en curso. |

El modo `INSTANT` conserva el guardado de entidades en el hilo de servidor. La verificación duradera y el diario trabajan fuera de ese hilo. Los diagnósticos contabilizan guardados, su latencia y el trabajo pendiente. [Rendimiento](PERFORMANCE_V42_REPORT.md) · [Matriz](QA_V42_MATRIX.csv)
