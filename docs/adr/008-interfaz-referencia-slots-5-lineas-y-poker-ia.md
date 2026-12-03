# ADR-008 · Pantallas de referencia (Slots 5 líneas, Blackjack, Póker IA/1v1) y ruleta despejada

**Estado** Implementado (esquema de configuración v4)

## Contexto

Tras habilitar la liquidación instantánea (`ADR-007`), las pruebas reales en
Minecraft detectaron cuatro problemas prioritarios de experiencia:

1. **Ruleta en pantalla completa**: al girar (`ANIMATING`), la rueda con zoom
   se dibujaba encima del tablero sin despejarlo, mezclando números del paño
   con la rueda.
2. **Blackjack**: al apostar solo, la mesa quedaba bloqueada 30 s esperando a
   otros jugadores y ocultaba las acciones (`Pedir`, `Plantarse`, `Doblar`,
   `Dividir`), además de perder temporalmente las cartas durante una fase
   `ANIMATING` innecesaria.
3. **Tragamonedas**: dibujaba 3×3 pero solo evaluaba la línea central y usaba
   una distribución con panel lateral de texto estrecho en lugar de un gabinete
   a ancho completo con rieles `3-2-1-2-3`, tabla de pagos y botón central grande.
4. **Póker Texas Hold'em**: exigía siempre dos jugadores humanos, impidiendo
   jugar en solitario, y carecía de selector de modo `vs IA` / `1v1` / `Mesa`.

## Decisión

1. **Ruleta despejada al girar**: en vista combinada de pantalla completa,
   `RouletteStageRenderer` despeja por completo el tablero durante `ANIMATING`
   para que la rueda ampliada gire limpia en el centro del tapete (misma
   claridad que la pestaña `Rueda`).
2. **Motor de tragamonedas 3×3 con 5 líneas (`SlotPayline`)**:
   - Evalúa las 5 líneas estándar (central `1`, superior/inferior `2`,
     diagonales `3`) con pesos `{35, 26, 18, 16, 5}` y pagos de 3 iguales
     `{2×, 3×, 4×, 6×, 40×}` (`RTP exacto = 95,691 %`, máximo `200×`).
   - Empaqueta las 9 celdas en 27 bits + bandera en el `int` de estado visual
     existente sin romper compatibilidad de protocolo v2.
   - `CasinoConfig` sube a esquema `4` y migra automáticamente las reglas por
     defecto antiguas de 1 línea a 5 líneas respetando personalizaciones.
3. **Blackjack inmediato y completo**:
   - Al apostar en solitario (o cuando todos los asientos ya han apostado), la
     mano se financia y reparte al instante sin esperar 30 s; en multijugador
     se ofrece `Repartir ya`.
   - Los juegos de cartas saltan la fase vacía `ANIMATING` al finalizar para no
     ocultar las cartas del showdown.
   - Nueva interfaz a tapete completo (`ReferenceScreenLayout` +
     `ReferenceStageRenderer`) con pila de fichas, 4+ huecos por mano, totales
     en vivo del crupier y del jugador, mazo, banner central `BLACKJACK` y
     columna agrupada fija con `Jugar`, `Pedir`, `Plantarse`, `Doblar` y
     `Dividir` (100 % arte y código originales).
4. **Póker `vs IA`, `1v1` y `Mesa abierta`**:
   - Nuevo motor puro `HoldemAi` (sin imports de Minecraft, probado en 200
     manos simuladas con conservación exacta de fichas) que evalúa manos
     preflop y postflop con `PokerHandRank` y pot odds.
   - Selector de modo en lobby (`vs IA` por defecto, `1v1` limitado a 2
     humanos con arranque inmediato al entrar el segundo, y `Mesa` 2–9).
   - El asiento de IA (`AI_PLAYER_ID`) usa pila virtual de la casa y se filtra
     siempre antes de `CasinoEconomy.commitResult`, preservando íntegras todas
     las invariantes del journal y de CobbleDollars (`ADR-002`).
