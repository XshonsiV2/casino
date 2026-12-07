# Formato del diario de Cobble Royale V4.3

El diario pertenece a un mundo y a un único worker. Los futuros de mutación sólo se completan con éxito después de forzar el archivo y aplicar la operación en memoria. Las operaciones de cada jugador se aplican por ID en orden, con un testigo NBT que vincula el UUID del diario y el ID de operación al saldo guardado. En un mundo integrado, se exige además el testigo en la copia del propietario en `level.dat`.

## Cabecera y tramas

Los enteros se codifican en big endian. La cabecera consta de 24 bytes. Los ocho primeros son `CROYALE1` o `CROYALE2`, seguidos del UUID del diario, con dos enteros de 64 bits. Cada trama consta de longitud de carga útil (32 bits), CRC32C (32 bits) y carga útil. El límite de una trama JSON sigue siendo 2 MiB.

- `CROYALE1` contiene eventos JSON UTF-8 `RESERVE`, `CONFIRM`, `CANCEL`, `RESULT` y `REFUND`. Un `CHECKPOINT` JSON histórico puede ocupar la primera trama. Guarda el siguiente ID, marcas de confirmación, estadísticas y las rondas cerradas por tipo. Los diarios nuevos usan este formato hasta su primera compactación.
- `CROYALE2` exige un checkpoint binario completo inmediatamente después de la cabecera. Siguen los mismos eventos JSON. La apertura valida el checkpoint antes de reproducir eventos o emitir reembolsos de recuperación.

## Checkpoint segmentado

Cada segmento de datos tiene un byte de tipo `1`, su índice de 32 bits empezando en cero y hasta 64 KiB de datos. Los registros pueden cruzar un límite de segmento. La trama final tiene tipo `2`, número de segmentos y 32 bytes SHA-256 calculados sobre la cabecera y todas las cargas útiles de datos, con sus tipos e índices, en orden. Se comprueban CRC32C, secuencia, número, tamaño, integridad global y coherencia de los registros. CRC y SHA detectan corrupción accidental. El formato carece de autenticación criptográfica frente a modificaciones maliciosas.

El flujo de datos empieza con el siguiente ID de operación (64 bits) y cuatro contadores de 32 bits para rondas, marcas, estadísticas y recibos. A continuación vienen las secciones en ese orden.

| Sección | Registro |
| --- | --- |
| Rondas | UUID, tipo `1` devuelta, `2` comprometida sin huella histórica o `3` comprometida con huella SHA-256 de 32 bytes. |
| Marcas de confirmación | UUID de jugador e ID confirmado de 64 bits. |
| Estadísticas | UUID de jugador, rondas de 64 bits, importe apostado e importe acreditado. |
| Recibos | ID de 64 bits, UUID de ronda, UUID de jugador, importe, tipo `1` reserva confirmada, `2` reserva cancelada o `3` crédito confirmado. Las reservas incluyen el UUID de solicitud. |

Los importes usan longitud de 16 bits y bytes en complemento a dos, con signo no negativo. El límite de una reserva es 8.192 bits. Los agregados permiten 1.032 bytes para la suma de importes a lo largo del rango de IDs. Los UUID, marcas, estadísticas y recibos duplicados se rechazan. Los recibos aportan idempotencia de reserva y confirmación también después del reinicio. La huella conserva la respuesta idempotente para un resultado idéntico cuyo resultado original era conocido.

## Confirmación agrupada

El worker puede forzar juntas hasta 32 mutaciones consecutivas que ya llegaron a su cola. Se escribe cada trama con su límite y CRC propios, en orden FIFO. Las consultas y reemplazos son barreras. Un grupo no publica futuros de éxito ni el indicador de operaciones pendientes antes del `force(true)`. Si se interrumpe una escritura o falla el forzado, las operaciones afectadas fallan, el archivo conserva la evidencia y el diagnóstico muestra los contadores previos a ese grupo. La apertura vuelve a validar las tramas completas y concilia lo recuperado con los testigos.

## Orden de escrituras y recuperación

1. El worker rehúsa compactar mientras exista una ronda abierta o una operación pendiente, incluidos créditos de jugadores desconectados.
2. Mantiene el bloqueo lateral estable y los bloqueos del archivo activo y temporal. Escribe el temporal en el mismo directorio y ejecuta `force(true)`.
3. Reemplaza el archivo activo con un movimiento atómico. Conserva el descriptor bloqueado del nuevo archivo y fuerza el directorio antes de informar éxito.
4. Al abrir, el archivo activo es la fuente de verdad. Un temporal huérfano se conserva si falta el activo o su validación falla. Un marcador persistido en el bloqueo lateral evita recrear un diario inicializado si desaparece el archivo activo.

Una trama ordinaria incompleta al final se recorta y se fuerza. Una longitud inválida o un checksum incorrecto en una trama completa causa error. Los cortes dentro del checkpoint segmentado nunca se tratan como una cola ordinaria. El V1 histórico carece de un marcador que distinga un archivo reducido justo a la cabecera de un diario legítimo sin eventos. También carece de checksum para los campos de longitud de las tramas. Un cierre abrupto del proceso puede dejar una trama completa visible aunque el proceso anterior aún no hubiera confirmado su escritura. Se reproduce y se reconcilia con el testigo del jugador.

La memoria auxiliar de codificación es proporcional a un segmento y a un registro. Los índices residentes crecen con las rondas, recibos y jugadores retenidos. La compactación reduce el archivo y el trabajo de reproducción. Las pruebas mantienen la retención histórica.
