# ADR-005 · Protocolo v2, apuestas canónicas de ruleta y límite de 10.000.000

**Estado** Implementado (Fase A)

## Contexto

La versión alfa inicial (`0.1.0-alpha`) utilizaba un límite de apuesta de `100.000` CobbleDollars, un esquema de configuración v1 y un protocolo de red v1 en el que la ruleta solo aceptaba números plenos mediante un campo de texto (`bet_exact` con `ControlInput.WAGER_AND_OPTION`) y 12 botones de apuestas exteriores (`bet_<outside>`). Ese modelo impedía realizar apuestas internas estándar (caballo, calle, cuadro, seisena, tríos y primeros cuatro), no sincronizaba las fichas colocadas sobre el paño ni el historial de salidas y carecía de control explícito de versión de protocolo.

## Decisión

1. **Esquema de configuración v2 (`CasinoConfig`)**:
   - `maximumWager` sube por defecto de `100.000` a `10.000.000` CobbleDollars.
   - Se añade el campo opcional `maximumRoundTotal` (por defecto igual a `maximumWager`), aplicado a la suma de apuestas por jugador en una ronda de ruleta; en el resto de juegos el límite se aplica por apuesta o mano.
   - `bettingTicks` por defecto sube de `400` a `600` ticks (30 s).
   - Al migrar desde esquema `1`, si `maximumWager` conservaba el valor antiguo por defecto (`100.000`), se promueve a `10.000.000`; si el administrador lo personalizó, se respeta y se informa una vez en el registro. Los valores previos de `bettingTicks` se conservan.

2. **Modelo canónico de ruleta (`RouletteLayout`, `Bet`, `RouletteBoardGeometry`)**:
   - Toda apuesta se representa como un conjunto inmutable de casillas con tipo (`STRAIGHT`, `SPLIT`, `STREET`, `TRIO`, `CORNER`, `FIRST_FOUR`, `SIX_LINE`, `OUTSIDE`) e identificador canónico único con casillas ordenadas (`0 < 00 < 1 < ... < 36`), por ejemplo `straight:17`, `split:17-20`, `street:16`, `corner:17-18-20-21`, `sixline:16`, `trio:0-00-2`, `firstfour:0-1-2-3`, `outside:red`.
   - Las adyacencias se generan desde la geometría 2D del paño (`RouletteLayout`), corrigiendo la disposición americana (`00` arriba junto a `3` y `2`; `0` abajo junto a `2` y `1`; trío `0-00-2` habilitado y «basket» desactivado).
   - Todas las apuestas válidas (157 europeas y 158 americanas) cumplen la invariante `casillas × multiplicador_total / casillas_rueda = 36/37` (europea) y `36/38` (americana).

3. **Protocolo de red v2 (`CasinoNetworking.PROTOCOL_VERSION = 2`)**:
   - Los canales pasan a identificadores versionados (`table_action_v2`, `table_snapshot_v2`, `table_visual_snapshot_v2`, `table_notice_v2`) y anteponen la versión del protocolo en cada códec.
   - El servidor mantiene los canales heredados v1 únicamente para detectar clientes antiguos y rechazarlos con el mensaje localizado `casino.cobbleroyale.protocol.incompatible`.
   - Se elimina `ControlInput.WAGER_AND_OPTION` y el campo «Casilla»; la ruleta usa `roulette_bet`, `roulette_undo`, `roulette_clear`, `roulette_repeat` y `roulette_double`, acumulando fichas por zona y validando saldo, límite individual, límite de ronda y `rouletteBetsPerPlayer` en el servidor.
   - `TableVisualSnapshot` incluye `RouletteState` (estado de apuestas abiertas, fichas agregadas por zona/jugador e historial de las últimas 12 salidas).

## Consecuencias

- Clientes y servidores deben compartir la versión de protocolo `2`; los clientes v1 reciben un aviso claro al interactuar con una mesa en lugar de sufrir errores silenciosos de decodificación.
- Las pruebas de motor y geometría viven aisladas sin dependencias de Minecraft y comparten exactamente la misma normalización entre la pantalla 2D y el renderizador 3D del mundo.
