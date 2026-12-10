# Recuperación de compras comerciales

## Objetos

1. El servidor resuelve la oferta, la autorización de jugador y comerciante, el token de sesión, el precio, el stock y la capacidad de inventario. Escribe la intención con importe y recompensa exacta antes de llamar a `CasinoEconomy.reserve`.
2. `reserve` confirma el débito en la economía existente. Se comprueba de nuevo la elegibilidad y capacidad antes de cerrar el pago. Si la compra se interrumpe antes del resultado, el journal existente recupera la ronda abierta y autoriza su reembolso.
3. El journal coteja por ID la reserva, cuenta, importe y huella del resultado. Un resultado comercial válido da derecho a la entrega y queda fuera de las estadísticas de apuestas. El formato del journal y los resultados de los juegos conservan su semántica.
4. El inventario y el último recibo de compra del jugador se guardan juntos mediante el guardado de Minecraft. Al confirmar el archivo se fuerza el guardado antes de completar la operación comercial. Una entrega retomada cuyo recibo ya existe verifica el guardado sin insertar otro objeto. Se admite una sola compra pendiente por jugador.
5. Si el jugador sale o pierde espacio después del cierre económico, su pedido pagado permanece pendiente hasta que pueda ser entregado. El stock se reserva durante la tramitación y se refleja en las demás sesiones. El ciclo de reabastecimiento de los aldeanos sigue siendo de la sesión del mundo y se reinicia al volver a arrancar.

La transición inicial y el comprobante evitan que el journal y el ledger comercial tengan que confirmarse en una única escritura entre archivos. La garantía se apoya en el orden de las transiciones y en el comprobante que comparte el checkpoint con la entrega. Las pruebas de `SIGKILL` se realizan con procesos y jugadores desechables. [Pruebas](PRUEBAS.md)

## Pokémon

La entrega nativa de Cobblemon se verifica por ID de operación en Party y PC. El retorno de `add` confirma una modificación en memoria. En Cobblemon 1.8.4, `FileBackedPokemonStoreFactory.save` encola la escritura y retorna sin un acuse durable. Una criatura ya expuesta puede cambiar de almacenamiento, intercambiarse o liberarse. Buscar su UUID en Party y PC después de una caída carece de información suficiente para decidir si debe volver a entregarse.

Para activar las compras se requiere una integración con un backend de Cobblemon que conserve un recibo de la inserción por ID y confirme la persistencia antes de liberar la criatura al jugador. La alternativa para el almacenamiento de archivos es esperar un checkpoint verificable en el mismo escritor de Cobblemon y bloquear cualquier traslado, intercambio o liberación de esa criatura hasta finalizar la transacción. Cada backend debe pasar las interrupciones antes y después del checkpoint. El cobro puede reutilizar el nuevo estado verificable del journal. Los precios de los sorteos requieren aprobación separada.
