# ADR-001 · Integración con CobbleDollars

**Estado** Aceptado para el diseño en CP0 · **Fecha** 2 de diciembre de 2026

## Contexto

El saldo reside en CobbleDollars y usa `java.math.BigInteger`. El casino
necesita consultar y mutar ese saldo en Fabric 1.21.1. Las betas 5.1, 6
y 6.1 exponen la misma interfaz pública del jugador y llevan la sincronización
del saldo por los datos de entidad. La superficie comprobada carece de un
identificador de operación y de un acuse de guardado durable. Su método por
UUID para jugadores desconectados consulta ganancias pendientes de ingreso,
separadas del saldo utilizable. [Evidencia y artefactos](../analysis/cobbledollars-integration.md).

## Opciones evaluadas

| Opción | Consecuencias |
| --- | --- |
| A · Enlace directo con `modImplementation` | Verificación de tipos en compilación. Vincula el addon a una interfaz sin contrato de estabilidad publicado. La aplicación del saldo sigue dependiendo de la persistencia de CobbleDollars. |
| B · Enlace mediante `MethodHandle` | Aísla resolución de miembros y validación al arranque. La llamada reutiliza los handles y conserva intacto el tipo `BigInteger`. Exige pruebas funcionales por versión y resolver la durabilidad fuera del mecanismo de enlace. |
| C · Comandos elevados | Añade permisos y semántica dependiente de comandos localizados. El saldo se puede mostrar en formato abreviado y el resultado del comando carece de confirmación durable con ID de operación. |

## Decisión

Usar **B**, con un único adaptador de servidor. Al arrancar, el adaptador
identificará el mod y su versión, resolverá la interfaz pública
`fr.harmex.cobbledollars.common.utils.CobbleDollarsPlayer` y comprobará estas
firmas mediante `MethodHandles.publicLookup()`.

| Operación | Firma pública |
| --- | --- |
| Lectura | `cobbleDollars$getCobbleDollars() → BigInteger` |
| Escritura | `cobbleDollars$setCobbleDollars(BigInteger) → void` |

La adaptación se resuelve una vez y se comprueba que `ServerPlayer` implemente
la interfaz tras la aplicación de los mixins. La verificación de versiones
interpretará la designación Beta del descriptor, que contiene dos signos `+`. Se
registrará un aviso para versiones anteriores a Beta-5.1. Si falla la
detección de la superficie requerida, se deshabilitarán las operaciones
económicas del casino y se registrará el motivo.

Las lecturas y mutaciones se realizan en el hilo del servidor. Cada débito
comprueba importe y fondos de nuevo junto con la mutación, tras confirmar la
preparación durable del journal de forma asíncrona. Todas las operaciones
del casino reciben un ID persistente. Los pagos a jugadores desconectados se
mantienen como obligaciones pendientes en el journal para su resolución
cuando el jugador esté conectado. Los comandos quedan disponibles para el
diagnóstico de administradores conforme a los permisos del proveedor.

## Consecuencias

Se verificará que la sincronización normal del proveedor actualice el HUD.
Un setter exitoso confirma únicamente la mutación en memoria. Un fallo entre la escritura
del journal y el guardado del saldo puede dejar una operación ambigua. Comparar
el saldo posterior con el anterior es insuficiente en presencia de comandos,
compras y otros cambios de saldo. Una entrada ambigua se conserva para
diagnóstico sin reintento automático.

Antes de habilitar apuestas, las pruebas de integración deben comprobar
que cada aplicación deja evidencia durable vinculada al ID de transacción. Una vía candidata
es un marcador que se guarde atómicamente con el saldo y cuya persistencia
pueda confirmarse. También hace falta probar el orden entre ese guardado y
los estados del journal, con apagados en cada transición. El diseño debe
mantener el I/O del casino fuera del tick y tratar desconexiones, guardados
de proveedor y reinicios. Si la integración no ofrece esa garantía ni una
equivalente, las apuestas permanecen deshabilitadas.
