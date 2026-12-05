# Seguridad y autoridad V4.1

| Control | Evidencia | Estado |
| --- | --- | --- |
| Débito y retornos decididos por servidor | Los juegos Grand delegan la reserva a `MinigameSession`. La entrada configurada y el retorno del motor se combinan en `BigInteger`. JUnit de financiación cubre los doce controladores. | PASS |
| Confirmación grupal | Cada participante de Stud y Omaha confirma los términos de su entrada. `GroupWagerConsentTest` comprueba renuncias, caducidad, cambio de precio, cambio de modo y grupo diferente. | PARTIAL |
| Repetición y revisiones | Las acciones de minijuego se vinculan a `sessionId`, posición, ID del juego y revisión. El flujo de Crash admite una eyección de la misma fase de vuelo a través de cambios de revisión causados por otro pasajero. El motor acepta una eyección por pasajero. | PARTIAL |
| Radio, dimensión, espectador y entidades | Las rutas de Fabric exigen nivel activo, bloque cargado y radio. Las sesiones verifican espectador, registro de observador y asiento. Las pruebas de spam, asiento doble y vigilancia ejecutan el lado servidor. | PARTIAL |
| Cartas ocultas | JUnit de proyecciones y GameTest de Hold'em multijugador. Stud y Omaha filtran manos por receptor y la sesión proyecta como espectador si se pierde el asiento. | PASS |
| Mines y Crash | Las pruebas inspeccionan la máscara visual de Mines y la telemetría pública en vuelo. El punto futuro de Crash permanece en el motor. | PASS |
| Importes y límites | Configuración y motores prueban límites, importes no positivos, entradas fuera de rango, duplicados e identificación 0/00. | PASS |
| Estado persistido | GameTests y JUnit sanitizan NBT visual, verifican checkpoints y prueban recuperación del proceso con diario y testigo. | PASS |
| Conexión, salida y reinicio | GameTests prueban salida en Hold'em, reubicación de asiento, pérdida de entidad y créditos. JUnit reabre diarios interrumpidos. | PARTIAL |
| Permisos | Los comandos administrativos usan `adminPermissionLevel`. La colocación exige `structureAdminPermissionLevel` y la confirmación se vincula al operador y dimensión. JUnit comprueba límites. | PARTIAL |
| Devolución con el diario saturado | GameTest agota los permisos de admisión del diario. Una petición duplicada comparte el mismo futuro. Cuando se restablece el acceso, el saldo y el testigo guardados acreditan una sola devolución. | PASS |
| Configuración durante el juego | GameTest recarga el archivo del servidor mientras la ruleta tiene una apuesta de práctica abierta. La ronda termina con la modalidad aceptada y el saldo previo. El siguiente vestíbulo adopta la configuración nueva. | PASS |
| Límites operativos de almacenamiento | La compactación con bloqueo, la recuperación de proceso y los checkpoints tienen regresiones. Falta una prueba sostenida que llene la cola mediante carga de disco y clientes reales. | PARTIAL |

Los estados PASS corresponden a las propiedades enumeradas. La verificación de un servidor con varios clientes reales, desconexiones e interrupciones durante cada ruta financiada sigue reflejada en la matriz. [Matriz de juegos](QA_V41_MATRIX.csv)
