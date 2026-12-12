# Administración V4.2

`config/cobbleroyale.json` migra al esquema 6. Para habilitar entradas de CobbleDollars, incorpora las claves a la configuración que genera el servidor. Por ejemplo, `"minigameWagers": {"coin_flip": 25, "crash": 50, "omaha": 1000}`. Cada valor es un entero positivo comprendido entre `minimumWager` y `maximumWager`. El total de una ronda grupal se limita a `maximumRoundTotal`. Omaha exige una entrada divisible entre 1.000.

`demoOnlyMode` fuerza práctica. `economyEnabled: false` deshabilita las operaciones persistentes. `disabledGames` deshabilita juegos por ID. `/casino admin reload` aplica la nueva configuración a rondas futuras. Las entradas y reglas de una ronda activa se fijan al comenzar. Las mesas financiadas requieren el cliente con el canal económico Grand para mostrar el importe y la denominación.

- `/casino admin status` muestra la configuración efectiva.
- `/casino admin diagnostics` muestra mesas, cola del diario, operaciones y testigos.
- `/casino admin compact` compacta cuando el diario carece de rondas abiertas y operaciones pendientes. El sistema de archivos debe admitir reemplazos atómicos.
- `/casino admin recover` recupera mesas reconocidas como bloqueadas. Conserva los registros de la sesión y del mundo antes de intervenir en un incidente de almacenamiento.
- `/casino admin structure inspect <id> [origin]` comprueba que la zona esté lista para la colocación sin mutar el mundo.
- `/casino admin structure place <id> [origin] [rotation] [confirm <token>]` aplica la colocación transaccional o emite un token de confirmación vinculado al emisor (`ConfirmationActor`, 30 s) cuando hay interferencias. Bloquea de forma estricta si existen mesas con sesiones activas, jugadores sentados o liquidaciones económicas pendientes.
- `/casino admin structure remove <id> [origin] [rotation] [confirm <token>]` elimina un edificio de forma transaccional con rollback ante fallos y el mismo bloqueo económico.
- `/casino admin structure merchants <id> <x> <y> <z> <rotation>` añade los puestos de comerciantes a un casino existente. Conserva los bloques y omite los puestos ocupados o con chunks sin cargar. [Coordenadas y procedimiento de Merchant V4.2](evidence/v1.0.0-merchant-placement/INFORME.md#distribución-física)
- `/casino admin structure status` informa de operaciones en curso, marcadores de caída tras reinicio, métricas de generación natural e incidentes recientes.
- `/casinomerchant status` muestra el ciclo vigente y el estado de pagos. La configuración de mercado premium conserva los ajustes existentes y agrega `stockOverrides` por ID de oferta y `specialSlotWeights` para EPIC, LEGENDARY y EXCLUSIVE. Usa `rotationIntervalSeconds` para el calendario y `rotationZone` para su hora local. La rotación inicial es diaria a medianoche de Bogotá. Los lotes y las reservas existentes se mantienen hasta su corte.
- `/casino stats` agrega apuestas y retornos financiados del jugador. Los puntos de práctica quedan fuera de estas estadísticas.

## Generación natural de casinos (`worldgen`)

La generación natural está **desactivada por defecto** (`"v3NaturalGenerationEnabled": false`). El bloque opcional `"worldgen"` de `config/cobbleroyale.json` (esquema 6, retrocompatible) controla:

- `palaceEnabled` (`true`) y `salonEnabled` (`true`): habilitación individual cuando el interruptor maestro está activo.
- `palaceSpacingChunks` (`96`), `palaceSeparationChunks` (`64`), `salonSpacingChunks` (`72`), `salonSeparationChunks` (`48`) y `minInterCasinoChunks` (`24`): separación entre estructuras iguales y entre Palace y Salón.
- `minSpawnDistanceBlocks` (`512`), `minY` (`62`), `maxY` (`128`), `maxTerrainSlope` (`6`).
- `allowedBiomes` (`minecraft:plains`, `minecraft:sunflower_plains`, `minecraft:meadow`, `minecraft:savanna`, `minecraft:cherry_grove`) y `allowedDimensions` (`minecraft:overworld`).

**Semántica operativa:**
- Activar o desactivar `v3NaturalGenerationEnabled`, los edificios o restringir `allowedBiomes` / `allowedDimensions` se aplica inmediatamente con `/casino admin reload` **solo para chunks nuevos todavía no generados**. Nunca regenera ni sobrescribe chunks ya explorados.
- Cambiar `palaceSpacingChunks`/`palaceSeparationChunks` o `salonSpacingChunks`/`salonSeparationChunks` en un mundo existente modifica el grid de candidatos para chunks nuevos y conviene aplicarlo antes de explorar o tras reiniciar el servidor.
- Añadir biomas fuera de los cinco biomas Overworld integrados requiere sobrescribir el tag de datapack `#cobbleroyale:has_structure/grand_casino` y reiniciar el servidor. [Informe de generación natural](WORLDGEN_V43_REPORT.md)

`INSTANT` solicita un guardado del jugador inmediatamente. `STRICT` espera el guardado vanilla. En ambos modos el diario confirma después de comprobar el testigo durable. Un archivo de jugador restaurado junto con un diario de otro momento puede pausar la economía. Restaura el conjunto completo desde una copia coherente y conserva los archivos de diagnóstico. [Modelo de recuperación](../ECONOMY_V41_REPORT.md)

## Diagnóstico y copias de seguridad

`/casino admin diagnostics` incluye solicitudes admitidas por el diario, devoluciones pendientes, checkpoints en curso y tiempos medio y máximo de guardado `INSTANT`. Consulta el registro de servidor para identificar un fallo de almacenamiento. Conserva una copia coherente del mundo antes de intervenir. Si la economía está pausada por un testigo ambiguo o un fallo de escritura, se mantiene pausada durante una recarga de configuración. Tras corregir el almacenamiento y revisar los archivos, reinicia el servidor de forma controlada.

El archivo `.journal.lock` mantiene el bloqueo estable mientras la economía usa el mundo. La copia de seguridad se toma con el servidor detenido e incluye el diario, `playerdata/` y `level.dat`. Un archivo de diario preexistente con cabecera incompleta requiere restaurar un conjunto coherente. [Auditoría V4.2](../AUDIT_V42.md)
