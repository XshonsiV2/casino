# Ciclo y persistencia del mercado

El servidor usa el reloj UTC y calcula los cortes del calendario local con `rotationZone`. Los valores iniciales son `America/Bogota` y `rotationIntervalSeconds=14400`. El ciclo empieza a las 00:00, 04:00, 08:00, 12:00, 16:00 o 20:00 locales. Una zona con horario de verano omite cortes inexistentes y usa la primera ocurrencia cuando una hora se repite. El cambio de zona o intervalo toma efecto al terminar el ciclo en curso. Se conserva el último inicio persistido si el reloj retrocede.

## Selección y existencias

Cada rol tiene su propio límite de ofertas. La selección sin reemplazo usa un sorteo ponderado por oferta. Cuando un artículo supera dos veces el número mínimo de ciclos necesario para mostrar el surtido de su rol, entra en la cola prioritaria por antigüedad. Cada ciclo conserva el último turno en que apareció cada producto. Si se perdió tiempo por un apagado, se genera el ciclo vigente y el historial de exposición se conserva. Seis cápsulas ocupan las seis plazas permanentes de Mr. Lucky.

La disponibilidad de contenido se evalúa contra los registros del servidor antes de generar el surtido. Si se quita una dependencia, sus productos dejan de estar disponibles. Si se añade, entra en la selección del próximo ciclo. Deshabilitar un rol o los pagos bloquea compras inmediatamente al recargar la configuración. Los ajustes de precio conservan sus IDs y la recarga invalida los permisos de compra emitidos antes del cambio.

Para un mundo, la clave de existencias es `(inicio del ciclo, ID de oferta)`. El ID de un aldeano autentica la interacción y la distancia. Un mismo rol comparte las existencias en todas sus ubicaciones y dimensiones. Cada pedido paga por un lote, con la cantidad definida en el catálogo.

## Orden de persistencia

1. `data/cobbleroyale_merchants/market-cycle.json` guarda el inicio, la próxima renovación, las ofertas, el stock inicial y la última aparición. Se escribe en un archivo temporal, se sincroniza, se renombra atómicamente y se sincroniza el directorio antes de mostrar el ciclo.
2. El servidor valida entidad, rol, ciclo, permiso de compra de un solo uso, oferta, precio, saldo, capacidad de inventario y stock disponible. Cada reserva se registra antes del débito en el mismo registro durable que el pedido. Ese registro incluye el ID del ciclo, el precio y la recompensa ya determinada.
3. Las existencias restantes se reconstruyen con el stock inicial durable menos las reservas y ventas del mismo ciclo. Una cancelación o compensación confirmada libera su reserva. Una transacción ambigua mantiene la reserva hasta resolverse. Los pedidos pertenecen a su ciclo original incluso cuando se reintenta la entrega después del corte.
4. CobbleDollars y la entrega siguen el flujo de pago y de recibos anterior. El registro económico confirma el pago exacto. La entrega confirma el ítem y su testigo en el guardado del jugador. El canje de Pokémon mantiene su recibo único por orden. Los archivos son independientes y la recuperación consulta su evidencia durable antes de decidir.

Una escritura del ciclo que pudo fallar después del renombrado cierra ventas hasta que el servidor reabra el estado del disco. Un registro comercial corrupto requiere revisión para evitar ofrecer una unidad que ya pudo venderse. El propietario de un servidor que migre puede conservar `cobbleroyale_merchants.json` y sus desactivaciones explícitas. El temporizador antiguo en ticks se sustituye por los valores de tiempo real. Los pedidos anteriores siguen siendo recuperables con sus precios y recompensas archivados.
