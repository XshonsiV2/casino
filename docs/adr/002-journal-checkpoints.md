# ADR-002 · Custodia y confirmación del saldo

**Estado** Implementado para la versión alfa

## Contexto

CobbleDollars guarda el saldo de un jugador conectado en el NBT de
Minecraft. Su setter actualiza en memoria un `BigInteger` y no devuelve un
acuse durable. También escribe una captura de cuentas para clasificación en
un archivo distinto. Un journal por sí solo deja indeterminado si una
mutación ocurrió y sobrevivió al reinicio. [ADR de integración](001-integracion-economica.md).

## Decisión

El casino registra cada autorización de débito o crédito en un journal del
mundo. Cada frame tiene longitud y CRC, un ID de operación creciente y
confirmación de escritura mediante `FileChannel.force`. El journal aplica
transiciones en un único escritor asíncrono. Cuando se reabre, comprueba
el historial y recorta una escritura terminal incompleta. Un frame completo
con checksum inválido detiene la economía.

El escritor admite hasta 1024 solicitudes simultáneas. Reserva 128 plazas
para confirmaciones, cancelaciones, resultados y reembolsos. El sondeo rota
por los jugadores conectados en lotes de hasta 32 y consulta una operación
pendiente por jugador. Si una confirmación encuentra la cola llena, el
sondeo vuelve a comprobar el marcador. En el apagado ordenado el escritor
cierra después de que las comprobaciones de archivos ya encoladas hayan
podido enviar sus confirmaciones.

El hilo de servidor aplica la operación de saldo autorizada y su marcador de
transacción de forma consecutiva. Un mixin de servidor conserva el marcador
en el mismo NBT que CobbleDollars y lo transfiere en `ServerPlayer.restoreFrom`.
La escritura de Minecraft serializa juntos el saldo y el marcador. Un worker
verifica ese marcador en el archivo de jugador, fuerza a disco el archivo y
su directorio, y comprueba que Minecraft no reemplazó el archivo durante la
validación. La custodia queda confirmada en el journal después de esa
verificación. La operación pendiente siguiente de un jugador debe
esperar a la confirmación de la anterior.

Tras obtener las reservas, una mesa calcula un único resultado y lo registra
junto a los pagos autorizados. La mesa muestra el resultado durable. En el
siguiente arranque, el journal conserva los pagos registrados y resuelve
las rondas abiertas con reembolsos. Un débito pendiente cuyo marcador
aparece en el saldo guardado se confirma y se reembolsa si la ronda ya se
cerró por cancelación. Si el jugador vuelve con su saldo anterior sin el
marcador, esa reserva se cancela. Los pagos pendientes se aplican al
conectarse la persona que los recibe.

## Consecuencias

La economía depende del guardado ordinario de jugadores de Minecraft y de un
sistema de archivos con identidades de archivo estables y soporte de
sincronización de directorios. El mod no inicia una escritura de archivos
de jugador en el tick. La sala agrupa los débitos de una ronda para que las
reservas de jugadores distintos puedan confirmarse en el mismo guardado.

Mantener `economyEnabled` desactivado por defecto permite configurar y
probar cada instancia antes de apostar. Un marcador ausente, conflictivo
o marcado como ambiguo ante una operación confirmada suspende la economía
para preservar el registro. Se deben respaldar conjuntamente los datos de
jugador y el journal del mundo. Tras un fallo, el journal no reanuda la
presentación visual de una mano interrumpida.

## Pruebas de interrupción

`CasinoProcessRecoveryTest` mata procesos JVM hijos con `destroyForcibly()`
una vez que llegan a un punto de interrupción. Cada caso usa un directorio
temporal, el journal del mod y archivos NBT comprimidos con `NbtIo` para
representar el saldo de un jugador. La prueba reabre el journal y ejecuta
la misma decisión de recuperación que usa el servidor.

| Punto de interrupción | Verificación tras reabrir |
| --- | --- |
| Reserva registrada antes de mutar el saldo | Cancela la reserva y conserva el saldo inicial. |
| Débito guardado antes de confirmarlo en el journal | Reconoce el marcador y autoriza un único reembolso. |
| Reembolso guardado antes de confirmarlo en el journal | Reconoce el marcador, confirma el reembolso y conserva el saldo inicial. |
| Resultado confirmado antes de aplicar el crédito | Conserva el resultado y permite aplicar una sola vez el crédito pendiente. |

Los GameTests dedicados comprueban por separado el guardado y la recarga por
Minecraft con CobbleDollars. La interrupción de un servidor dedicado en
ejecución y un corte eléctrico siguen fuera del alcance de estas pruebas.
