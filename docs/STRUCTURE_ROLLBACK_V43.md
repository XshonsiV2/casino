# Colocación Transaccional, Snapshots, Rollback y Seguridad Administrativa · Cobble Royale V4.3 (Fases 6B, 6C, 6D, 6I)

Este documento detalla el endurecimiento transaccional de `GrandStructurePlacer`, la optimización de snapshots (`CompactVolumeSnapshot`), las pruebas de integridad de rollback en mundos reales de Minecraft 1.21.1 y el refuerzo de los comandos administrativos.

## 1. Reproducción del hallazgo estático de Fase 6B y corrección

### 1.1 Defecto reproducido antes de la corrección
En la implementación heredada de `GrandStructurePlacer`, el bucle de colocación envolvía `placeSegment()` en `try/catch (RuntimeException)`, pero la fase posterior de verificación de anclajes (`world.verifyAnchor(...)`) se ejecutaba **fuera** del bloque `try/catch` que invocaba `rollbackAndFail()`. Mediante inyección de fallos en `GrandStructureTransactionalTest.verifyAnchorExceptionTriggersFullRollback`, se reprodujo que una `RuntimeException` lanzada en `verifyAnchor()` escapaba sin deshacer las mutaciones ya aplicadas, dejando una estructura parcialmente colocada en el mundo.

### 1.2 Nuevo ciclo de vida transaccional
`GrandStructurePlacer` aplica ahora un ciclo uniforme de siete fases tanto para colocación (`PLACE`) como para eliminación (`REMOVE`):

`INSPECT → VALIDATE → PREPARE → SNAPSHOT → PLACE/REMOVE → VERIFY → COMMIT / ROLLBACK`

Reglas invariantes aplicadas:
1. **Cero mutaciones antes de snapshot completo:** Ningún bloque ni entidad se modifica si falla la inspección, la validación de permisos/límites/regiones activas, la confirmación, la detección de mesas activas/financiadas, la preparación o la captura completa de bloques/NBT/entidades.
2. **Envoltura total desde la primera mutación:** Cualquier excepción en escritura del marcador en vuelo, despeje, colocación/eliminación de cualquier segmento (primero, intermedio o último), escritura de BlockEntities, verificación de anclajes (`verifyAnchor`) o limpieza/commit entra determinísticamente en `rollbackAndFail()`.
3. **Clasificación explícita de resultados (`PlacementOutcome`):**

| `PlacementOutcome` | Mutación ocurrida | Estado del mundo tras finalizar | Evidencia / intervención |
| --- | --- | --- | --- |
| `SUCCESS` | Sí (completa y verificada) | Estructura colocada o eliminada al 100 % | Marcador en vuelo borrado |
| `CONFIRMATION_REQUIRED` | No | Intacto | Token emitido vinculado al `ConfirmationActor` |
| `FAILED_NO_MUTATION` | No | Intacto | Fallo previo a mutación (preflight, snapshot, entidades, mesas activas) |
| `ROLLED_BACK_COMPLETE` | Sí, revertida al 100 % | Restauración exacta verificada | Incidente registrado en buffer; marcador borrado |
| `ROLLED_BACK_INCOMPLETE` | Sí, fallo durante restauración | Restauración parcial con posiciones fallidas muestreadas | Incidente + snapshot retenido + marcador conservado |
| `AMBIGUOUS_REQUIRES_ADMIN` | Sí, excepción inesperada durante rollback o fallo de commit/limpieza | Estado incierto que requiere inspección manual | Incidente + snapshot retenido + marcador conservado |

4. **Preservación de evidencia:** Cuando un rollback falla (`ROLLED_BACK_INCOMPLETE` o `AMBIGUOUS_REQUIRES_ADMIN`), el colocador **nunca** elimina el marcador de diagnóstico ni descarta el snapshot fallido: registra un `PlacementIncident` en un buffer circular acotado (`MAX_INCIDENTS = 32`, con muestra de hasta `16` posiciones fallidas) y retiene hasta `4` `CompactVolumeSnapshot` para inspección administrativa.

## 2. Política conservadora ante caída dura del servidor (JVM crash)

Un rollback en memoria **no equivale** a recuperación durable ante un `SIGKILL` o corte eléctrico a mitad de colocación.

- Antes de la primera mutación en disco/mundo, `GrandStructurePlacer` escribe un marcador asesor en `<world>/data/cobbleroyale_structure_inflight.json` con estructura, origen, rotación, operación y marca temporal.
- Si la operación termina en `SUCCESS` o `ROLLED_BACK_COMPLETE`, el marcador se borra.
- Si el proceso cae a mitad de la mutación, al arrancar de nuevo (`ServerLifecycleEvents.SERVER_STARTED`), `inspectStartupCrashMarker()` detecta el marcador, lo registra como alerta de estado ambiguo y lo expone en `/casino admin structure status`.
- **Política conservadora deliberada:** El mod **nunca** sobrescribe automáticamente bloques al reiniciar, porque un administrador o jugador podría haber intervenido o restaurado la región manualmente tras la caída. La decisión de recuperar desde copia de seguridad o ejecutar `/casino admin structure remove` permanece bajo control explícito del administrador.

## 3. Optimización de snapshots (`CompactVolumeSnapshot`, Fase 6C)

En Fase 5, la captura almacenaba un objeto `BlockPos` y un `BlockSnapshot` por cada posición del volumen (decenas de megabytes de heap y `95,5–96,4 MB` de asignaciones de hilo en Palace). En Fase 6 se introdujo `CompactVolumeSnapshot` + recorrido agrupado por chunk en `ServerLevel`:

- **Paleta deduplicada:** `IdentityHashMap<BlockState, Integer>` para estados de Minecraft (con respaldo `HashMap` para tokens de prueba por igualdad).
- **Índice plano compacto:** `short[volume]` (2 bytes por bloque, orden `Y → Z → X`), con promoción automática a `int[volume]` únicamente si el volumen supera `32.767` estados distintos.
- **BlockEntities dispersos:** `Map<Integer, CompoundTag>` instanciado únicamente para índices que realmente poseen un `BlockEntity` (el aire y los bloques simples consumen `0` bytes NBT).
- **Vía rápida por secciones de chunk (`LevelChunkSection.hasOnlyAir()`):** En captura real sobre `ServerLevel`, el escáner agrupa el volumen por chunk y sección de 16 bloques; las secciones vacías (`hasOnlyAir()`) saltan el recorrido entero en O(1) porque el array `short[]` ya se inicializa en el índice `0` (`Blocks.AIR.defaultBlockState()`).
- **Sincronicidad segura en hilo servidor:** Toda mutación del mundo permanece estrictamente en el hilo principal del servidor (`ServerLevel`), evitando corrupción por ediciones concurrentes entre ticks, descarga parcial de chunks o acceso desde hilos no autorizados. Con la optimización, la colocación completa baja a `~99–108 ms` (una sola pausa acotada y atómica), haciendo innecesaria una máquina de estados multi-tick con riesgo de carreras.

### Comparativa medida (Fase 5 vs Fase 6 en `ServerLevel` real)

| Estructura | Volumen | Colocación Fase 5 → Fase 6 (Beta 5.1 / 6.1) | Asignaciones hilo Fase 5 → Fase 6 | Captura snapshot (Fase 6) | Memoria heap snapshot (Fase 6) | Rollback real 100 % (Fase 6) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| **Salon Royale** | `61.824` | `283,1 ms → 111,44 / 108,47 ms` (`-60,6 % / -61,7 %`) | `35,0–35,9 MB → 16,44 / 16,28 MB` (`-53,3 %`) | `0,45 / 0,43 ms` | `121 KB` (`2,0 B/pos`) | `95,48 / 108,43 ms` (`61.824/61.824`) |
| **Grand Royale Palace** | `258.048` | `365,6 ms → 104,21 / 107,71 ms` (`-71,5 % / -70,5 %`) | `95,5–96,4 MB → 44,73 / 43,57 MB` (`-53,2 %`) | `0,98 / 1,23 ms` | `504 KB` (`2,0 B/pos`) | `93,86 / 88,67 ms` (`258.048/258.048`) |

## 4. Corrección de defectos reales de rollback y pruebas de integridad (Fase 6D)

Durante las pruebas en `ServerLevel` real (`GrandWorldgenAndRollbackGameTest`) se detectaron y corrigieron dos defectos importantes de integración con Minecraft 1.21.1:

1. **Falsos negativos de `Level.setBlock(...)` en estados idénticos:** En Minecraft vanilla, `level.setBlock(pos, state, flags)` devuelve `false` cuando el bloque ya tenía el mismo `BlockState`. El colocador anterior interpretaba ese `false` como fallo de restauración. Ahora la restauración compara `currentState.equals(expectedState)`, omite escrituras redundantes (sin dejar de restaurar NBT si hay `BlockEntity`) y evita falsos errores.
2. **Prevención de duplicación de ítems en contenedores:** Antes de reemplazar o revertir bloques que contienen inventarios (`Container` / `Clearable`), se invoca `Clearable.tryClear(blockEntity)` junto con los flags `Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE` y el contexto `AbstractGrandMultiblock.runWhileClearing(...)`. Así ningún cofre suelta su contenido al suelo durante el despeje ni duplica ítems al restaurarse su NBT original.

### Escenarios verificados en `ServerLevel` real (GameTests en Beta 5.1 y Beta 6.1)
- **Salon Royale (`salon_rollback_real`):** Volumen con cofre cargado (`37` diamantes + `19` esmeraldas), bloque de agua, escalera con orientación específica, aldeano preexistente y jugador en la zona, sometido a excepción inyectada en `verifyAnchor()`. Resultado: `ROLLED_BACK_COMPLETE`, `61.824/61.824` bloques restaurados, inventario exacto, `0` ítems sueltos en el suelo, aldeano restaurado sin duplicados y jugador intacto (nunca eliminado).
- **Grand Royale Palace (`palace_rollback_real`):** Volumen de `258.048` posiciones con cofre (`12` lingotes de netherita), bloque adyacente externo al volumen (`DIAMOND_BLOCK`) y fallo inyectado en el último segmento. Resultado: `ROLLED_BACK_COMPLETE`, `258.048/258.048` posiciones restauradas, inventario exacto, `0` drops y bloque adyacente externo intacto.
- **Matriz de fallos por etapa (`GrandStructureTransactionalTest`):** Fallos inyectados en snapshot de bloques, captura de entidades, preparación, primer segmento, segmento intermedio, último segmento, `verifyAnchor()`, restauración parcial (`ROLLED_BACK_INCOMPLETE`), excepción durante rollback (`AMBIGUOUS_REQUIRES_ADMIN`), fallo de limpieza tras colocar y protección contra sesiones/mesas activas.

## 5. Endurecimiento administrativo y aislamiento de confirmaciones (Fase 6I)

### 5.1 Aislamiento de tokens para fuentes sin jugador (`ConfirmationActor`)
En la Fase 4 se señaló como riesgo residual que, al reducir `structureAdminPermissionLevel` a `2`, distintas fuentes administrativas sin jugador (consola, RCON, bloques de comandos en distintas ubicaciones) podían compartir un actor nulo al confirmar operaciones destructivas.

Se implementó `GrandStructurePlacer.ConfirmationActor`, que vincula cada token de confirmación (TTL de `600` ticks / `30 s`, límite de `128` confirmaciones pendientes) a:
- **Jugadores:** `player:<UUID>`.
- **Entidades no jugador:** `entity:<UUID>:<name>:<dimension>:p<permBucket>`.
- **Consola / RCON / bloques de comandos:** `nonplayer:<type>:<name>:<dimension>:<posLong>:p<permBucket>`.

De este modo, un bloque de comandos en `(x1, y1, z1)` nunca puede consumir un token generado por otro bloque de comandos en `(x2, y2, z2)`, por la consola o por RCON, incluso con nivel de permisos `2`.

### 5.2 Bloqueo estricto ante sesiones activas o liquidaciones pendientes
Se añadieron consultas explícitas en `TableSession`, `MinigameSession`, `CasinoBlockEntity` y `MinigameBlockEntity`:
- `hasActiveSession()`
- `hasPendingEconomicSettlement()`
- `seatedOccupantCount()`

Antes de cualquier operación destructiva (`place` sobre una zona existente o `remove`), `GrandStructurePlacer` escanea todos los `BlockEntity` del volumen objetivo. Si existe cualquier mesa con sesión activa, jugadores sentados o liquidación económica pendiente, la operación es **rechazada de inmediato** con `FAILED_NO_MUTATION` y sin ofrecer token de confirmación que permita saltarse la protección económica.

### 5.3 Comandos administrativos disponibles
Todos los comandos conservan la verificación de permisos de la Fase 4 (`structureAdminPermissionLevel`):
- `/casino admin structure inspect <id> [origin]` — diagnóstico no destructivo de volumen, obstáculos, contenedores, entidades y mesas activas.
- `/casino admin structure place <id> [origin] [rotation] [confirm <token>]` — colocación transaccional con confirmación obligatoria ante interferencias.
- `/casino admin structure remove <id> [origin] [rotation] [confirm <token>]` — eliminación transaccional con confirmación, rollback completo ante fallos y bloqueo si hay mesas activas o financiadas.
- `/casino admin structure status` — consulta de regiones en vuelo, marcadores de caída tras reinicio, métricas de worldgen en vivo e incidentes recientes.
