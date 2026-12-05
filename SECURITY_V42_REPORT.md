# Autoridad y privacidad del servidor V4.2

El servidor resuelve resultados, premios, montos, turnos y cambios de sesión. Antes de examinar una acción, el receptor comprueba que su instancia de `ServerPlayer` siga siendo la del jugador conectado. El control de frecuencia usa ticks del servidor. La búsqueda de la mesa parte de la dimensión activa y exige que el bloque esté cargado y dentro del alcance. Después, la sesión valida el asiento, la revisión y los controles de la fase. Los minijuegos comprueban también el ID de sesión. [Auditoría](AUDIT_V42.md)

La proyección de una mesa construye campos privados por destinatario. El estado visual del bloque usa los campos que corresponden a la fase visible. Las pruebas de privacidad comprueban la separación de manos privadas y tableros ocultos, así como los datos de Crash antes del choque. El abandono limpia la verificación de entrada y conserva las transacciones pendientes de recuperación. [Matriz de juegos](QA_V42_MATRIX.csv)

| Verificación | Estado | Evidencia |
| --- | --- | --- |
| Contratos de red, revisiones y privacidad | PASS | `MinigamePayloadV3Test`, `GrandVisualContractAndPrivacyTest`, `TableSnapshotBuilderTest` y suites de reglas. |
| Destrucción, desconexión y doble asiento | PASS | `CasinoWorldTest` y `CasinoHardeningGameTest` verifican retirada de estructuras, salida de Poker y rechazo del segundo asiento. |
| Alcance y permisos | PARTIAL | La inspección comprobó los filtros por distancia y permisos. Falta una campaña con clientes reales que cubra cada frontera de acceso. |
| Misma ronda observada por dos clientes dedicados | PASS | Dos procesos Fabric independientes seleccionaron apuestas de práctica y obtuvieron la misma casilla. Ambos abandonaron el servidor y reconectaron como espectadores. El perfil fue loopback offline. |
| Autenticación online, latencia y variaciones de dimensión con liquidación en curso | NOT RUN | Falta la campaña financiada en servidor dedicado con clientes autenticados y carga de red controlada. |
| Escalones de 5, 10 y 20 clientes reales | NOT RUN | La carga de 20 mesas se midió con jugadores simulados. El perfil de dos procesos independientes se acercó al límite de memoria de Cloud. |

Los registros económicos de la entrega usan jugadores sintéticos de QA. El comando de diagnóstico presenta recuentos agregados de mesas, operaciones y fallos de almacenamiento. [Administración](docs/ADMIN_V42.md) · [Pendientes](KNOWN_ISSUES_V42.md)
