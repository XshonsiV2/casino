# ADR-007 · Liquidación instantánea (`INSTANT`/`STRICT`) y primer uso

**Estado** Implementado (esquema de configuración v3)

## Contexto

Con [ADR-002](002-journal-checkpoints.md), Cobble Royale arrancaba con
`economyEnabled: false` y esperaba al guardado automático de Minecraft
(hasta unos 5–5,7 minutos, `reservationTicks = 6800`) antes de confirmar
cada débito o crédito contra el marcador en `playerdata/<uuid>.dat`.

En el uso real (tanto en mundos locales como en servidores recién instalados),
esto provocaba dos bloqueos inmediatos:

1. Al instalar el mod junto con CobbleDollars (incluyendo `2.0.0+Beta-6.1`),
   todas las máquinas (tragamonedas, blackjack, póker y ruletas) rechazaban
   las apuestas mostrando un aviso genérico de economía no disponible hasta
   editar manualmente `config/cobbleroyale.json` y reiniciar.
2. Incluso al activar `economyEnabled: true`, cada ronda quedaba detenida en
   fase `FUNDING` esperando el guardado periódico de Minecraft, y una segunda
   ronda consecutiva no podía aplicarse hasta confirmarse el pago de la
   anterior.

## Decisión

1. **Activación por defecto en primer uso**: `CasinoConfig.defaults()` inicia
   con `economyEnabled = true` y `settlementMode = SettlementMode.INSTANT`.
   Cuando el archivo de configuración está corrupto o no se puede leer,
   `CobbleRoyale` sigue fallando en modo seguro (`CasinoConfig.disabledDefaults()`,
   con `economyEnabled = false`).
2. **Esquema v3 y migración segura**: `CasinoConfig.SCHEMA` sube a `3`. Los
   archivos de esquema `0`, `1` y `2` se migran automáticamente a `3`
   añadiendo `settlementMode = "INSTANT"` si no existe y preservando el valor
   explícito de `economyEnabled` del administrador.
3. **Dos modos de liquidación (`SettlementMode`)**:
   - `INSTANT` (por defecto): tras mutar en el hilo de servidor el saldo de
     CobbleDollars y el marcador `PlayerWitness`, `CasinoEconomy` invoca
     el guardado individual nativo de Minecraft (`PlayerList.save(player)`
     mediante `PlayerListSaveMixin`) y, si el jugador es el anfitrión de un
     mundo local (`server.isSingleplayerOwner`), actualiza también el tag de
     jugador en `level.dat` mediante `LevelStorageAccess.saveDataTag(...)`
     sin guardar chunks. Inmediatamente después ejecuta la misma verificación
     asíncrona `PlayerCheckpoint.isDurable(...)` (lectura NBT + `FileChannel.force`
     en archivo y directorio) y confirma la operación en `CasinoJournal`.
   - `STRICT`: conserva el comportamiento original de ADR-002 sin forzar
     guardados individuales de jugador, esperando al guardado periódico
     nativo de Minecraft.
4. **Sondeo inmediato de pagos y recarga en caliente**: `commitResult` pone
   `pollDelay = 0` al persistir el resultado en el journal para acreditar y
   confirmar pagos en el siguiente tick. `/casino admin reload` aplica los
   cambios de `settlementMode` en caliente y abre `CasinoEconomy` sin
   requerir reinicio cuando `economyEnabled` pasa de `false` a `true`.
5. **Diagnóstico claro de indisponibilidad**: `CasinoEconomy.Availability` y
   `CasinoServer.unavailableReasonKey()` distinguen entre economía desactivada
   en configuración (`economy.disabled`), arranque en curso (`economy.starting`),
   ausencia/incompatibilidad de CobbleDollars (`economy.provider_missing`) y
   fallo del journal o del sistema de archivos (`economy.storage_failed`).

## Consecuencias

- Las invariantes del journal y del marcador (`ADR-002`) se mantienen intactas:
  ninguna operación se confirma en `CasinoJournal` sin que `PlayerCheckpoint.isDurable`
  verifique y sincronice a disco el archivo `.dat` del jugador con el saldo y
  el marcador exactos.
- En modo `INSTANT`, el jugador puede jugar rondas consecutivas en las cinco
  máquinas con latencia de confirmación de ~1–2 ticks (~50–100 ms) tanto en
  servidores dedicados como en mundos locales.
- Los administradores que prefieran cero escrituras de `playerdata` disparadas
  por el casino pueden fijar `"settlementMode": "STRICT"` en
  `config/cobbleroyale.json` y recargar con `/casino admin reload`.
