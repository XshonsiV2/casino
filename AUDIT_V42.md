# Auditoría de Cobble Royale V4.2

La revisión parte de `6084972329a74b56fbd35d18a0cb70900de9a776`. Se validaron el JAR, el archivo de evidencias y el bundle de V4.1. La rama remota V4.1 apunta al mismo commit. El historial se transfirió con la API de objetos Git y se comprobó el SHA de cada objeto publicado.

| Prioridad | Ubicación | Hallazgo y alcance | Corrección o verificación |
| --- | --- | --- | --- |
| P0 | `CasinoJournal.openFile`, `compactIfSafe` | Un bloqueo de inodo deja al nombre expuesto al cambio de descriptor durante un reemplazo. Un archivo existente de cero bytes se inicializaba como diario nuevo. | Bloqueo estable antes de abrir, bloqueo de datos conservado y rechazo de cabecera incompleta. Los tests cubren ambos casos. |
| P0 | `CasinoEconomy.confirmAfterCheckpoint`, `PlayerCheckpoint` | La copia de propietario en `level.dat` puede conservar un testigo anterior al del archivo de jugador. Confirmar sólo ese segundo archivo permite una recuperación ambigua. Además, un saldo negativo parseaba como válido. | Se verifica la copia del propietario en mundos integrados y se aplican límites de saldo al validar el NBT. La lectura y el `force` permanecen en el worker. |
| P0 | `CasinoServer.reload`, `CasinoEconomy.compactJournal` | Una recarga intentaba reemplazar un servicio pausado que todavía poseía el diario. Un fallo de I/O en la compactación podía demorar la pausa hasta la siguiente escritura. | La recarga conserva el estado pausado. La compactación propaga el fallo al servicio y el comando de diagnósticos conserva el acceso a contadores. |
| P1 | `CobbleRoyale.onAction`, `CasinoServer.onDisconnect` | La ruta de red no comprobaba la identidad de la instancia activa de jugador. La verificación pendiente al entrar podía retener jugadores desconectados mientras hubiera trabajo de otras cuentas. | Ambas rutas vinculan el objeto al jugador activo y limitan con el reloj de servidor. Desconectar limpia la comprobación de entrada y conserva las operaciones durables. |
| P1 | `GrandFullPlaythroughQa`, `tools/replay_v41.sh` | La prueba de cliente sólo verificaba el saldo financiado de Coin Flip. | Se añadieron restauración del mundo y comprobaciones de saldo, resultado, IDs, diario y testigo para las demás mesas. La matriz distingue los recorridos que realmente terminaron. |
| P2 | `CobbleRoyaleQaClient` | El arnés esperaba que se vaciara una cola global de renderizado. Ese criterio no confirmaba la preparación de las secciones de Palace. | Se comprueba la sección dentro del campo visual y se registra el resultado junto a cada toma. La configuración de captura pertenece al arnés. |
| P2 | `CasinoEconomy.savePlayerCheckpoint`, `CasinoJournal` | Los guardados `INSTANT` deben usar el hilo principal y carecían de medición directa en el diagnóstico. | Se exponen tiempo medio y máximo, solicitudes admitidas, devoluciones pendientes y checkpoints en curso. El log de servidor conserva el detalle de fallos. |
| P2 | `CasinoJournal.compactIfSafe` | Las tumbas de rondas se preservan para idempotencia. El checkpoint está acotado a un frame de 2 MiB. | El rechazo conserva el diario original. Queda pendiente medir retención con muchas más rondas y diseñar una compactación compatible de varios frames. |
| P3 | `.github/workflows/build.yml` | El sumario leía atributos ausentes en XML de GameTest y la CI no repetía el JAR para compararlo. | Se cuentan los casos anidados y se verifican remapeo reproducible, geometrías y estructuras. |

## Alcance adicional inspeccionado

- Los dos protocolos mantienen sus IDs y la privacidad depende de la proyección por jugador y asiento. Las sesiones clásicas ya usan una revisión inicial aleatoria por instancia. Los minijuegos verifican un identificador de sesión.
- El adaptador enlaza métodos de CobbleDollars con `MethodHandle`. Fabric exige la dependencia. `economyEnabled` afecta al uso del proveedor después de cargar ambos mods.
- Las reglas de los 17 juegos, las traducciones, las rutas de recursos, modelos, animaciones y las plantillas NBT se cotejan con los contratos previos. La generación natural se conserva desactivada por defecto. [Reglas y límites económicos](ECONOMY_V41_REPORT.md)
- El renderizador ya usa caché de geometría, atlas, frustum y distancia sobre el volumen de cada montaje. Se midieron las rutas del arnés antes de proponer cambios de calidad visual.
