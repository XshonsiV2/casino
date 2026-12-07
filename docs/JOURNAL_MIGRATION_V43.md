# Apertura y migración del diario V4.3

V4.2 y la fase 2A escriben `CROYALE1` con el mismo formato de disco. La apertura usa el lector histórico y conserva el UUID y la secuencia de operaciones. Admite diarios de eventos y diarios con un checkpoint al principio seguido de eventos. Un reinicio recupera las rondas abiertas de acuerdo con las reglas existentes. [Formato](JOURNAL_FORMAT_V43.md)

## Procedimiento

1. Detén el servidor y toma una copia coherente del mundo. Incluye `data/cobbleroyale-economy.journal`, su archivo `.lock`, si existe, `playerdata` y `level.dat` con sus respaldos. Conserva cualquier `.compact.tmp` como evidencia. Guarda la copia fuera del directorio activo.
2. Ensaya la apertura con la versión nueva en una copia aislada del mundo. Coteja identidad, rondas cerradas, marcas de confirmación, estadísticas y operaciones pendientes con los diagnósticos del servidor.
3. Si deseas cambiar a `CROYALE2`, ejecuta explícitamente `/casino admin compact` cuando no queden operaciones pendientes ni rondas abiertas. Una reapertura ordinaria conserva el formato anterior. Coteja otra vez los diagnósticos tras reiniciar el servidor de QA.
4. Antes de usar el guardado en producción, conserva la copia previa. La posibilidad de abrir V1 con una versión anterior depende también de la compatibilidad de Minecraft y CobbleDollars con el guardado completo.

Las versiones anteriores rechazan `CROYALE2`. Para volver a una versión anterior, restaura la copia coherente del mundo completo. Una restauración retrocede todas las operaciones posteriores al respaldo. Combinar únicamente el diario antiguo con los testigos y saldos actuales puede producir inconsistencias y pausar la economía.

## Interrupciones e historial

Antes del reemplazo, el archivo activo sigue siendo el anterior. Tras un reemplazo atómico y la sincronización del directorio, el activo contiene el checkpoint nuevo. En caso de fallo, copia todos los archivos de evidencia con el servidor detenido y examina la copia. Si el principal está ausente, corrupto o hay discrepancias con los testigos, restaura una copia coherente que puedas verificar. El sistema conserva el temporal cuando no puede validar el archivo principal.

Los checkpoints V1 históricos contenían los IDs de las rondas cerradas, estadísticas y marcas, pero ya habían descartado los recibos y las huellas de resultados. V4.3 conserva lo que existe y mantiene bloqueados los IDs cerrados. Los recibos de eventos presentes después de aquel checkpoint se migran íntegros.

Los fixtures deterministas `v42-pending-credit.crj` y `phase-2a-checkpoint-and-tail.crj` se regeneran con `python3 tools/journal_legacy_fixtures.py`. Las pruebas montan copias temporales y verifican la apertura, el rechazo de compactación con crédito pendiente, la transición explícita y la reapertura. [Fixtures](../src/test/resources/journal)
