# Autoridad del servidor y fronteras de red (V4.3)

Inventario verificado de canales, payloads, reglas de validación en servidor y proyecciones público/privado al cierre de la Fase 4 (`7a6161e`).

---

## 1. Canales de red registrados

| Protocolo | Canal (`ResourceLocation`) | Dirección | Codec / Límites en cable | Validaciones en servidor |
| --- | --- | --- | --- | --- |
| Clásico v2 (`PROTOCOL_VERSION=2`) | `cobbleroyale:table_action_v2` | C2S | `version==2`, `BlockPos`, `revision>=0`, `action` (`[a-z0-9_]+`, ≤40), `amount` (`[0-9]*`, ≤32), `option` (`[a-zA-Z0-9_:-]*`, ≤40) | `CobbleRoyale.canAct()` (vivo, no removido, no espectador, en `PlayerList`, `allowPlayerAction` 20/20t), chunk cargado, `inRange` (≤10 bloques), `runtime.isWatching(id, session)`, `ACTION_COOLDOWN_TICKS=2`, revisión exacta (`initialRevision` aleatoria de 58 bits), sentado, fase/turno/límites |
| Clásico v2 | `cobbleroyale:table_visual_snapshot_v2` / `table_snapshot_v2` | S2C | `lines≤64`, `controls≤64`, `cards≤21`, `rouletteChips≤288`, `rouletteHistory≤12` | Proyección individual por destinatario (`TableSnapshotBuilder`); espectadores (`!sitting`) reciben `viewerId=null` y cero controles de juego |
| Clásico v2 | `cobbleroyale:table_notice_v2` | S2C | `BlockPos`, `TableText` (`key≤96`, `args≤12`, `argLen≤192`) | Avisos localizados por destinatario |
| Legacy v1 | `cobbleroyale:table_action` / `table_snapshot` | C2S / S2C | Drena buffer vacío | Sólo notifica incompatibilidad de protocolo; cero mutación de estado |
| Grand V3.1 (`PROTOCOL_VERSION_V3=4`) | `cobbleroyale:minigame_action_v3` | C2S | `version==4`, `BlockPos`, `sessionId` (`[a-fA-F0-9-]*`, ≤40), `revision>=0`, `gameId`/`actionId` (`[a-z0-9_]+`, ≤40), `option` (`[a-zA-Z0-9_.:,-]*`, ≤64) | `CobbleRoyale.canAct()`, chunk cargado, `inRange` (≤12 bloques), `runtime.isWatching(id, session)`, `sessionId` exacto, `gameId` exacto, `ACTION_COOLDOWN_TICKS=2` (descarte silencioso), revisión exacta (o `sameFlightStop` en `[phaseFirstRevision, revision]` para Crash), canal economía si financiado, snapshot previo con mismo `wager`, sentado, juego habilitado |
| Grand V3.1 | `cobbleroyale:minigame_snapshot_v3` | S2C | `fields≤48` (`val≤192`), `cards≤24` (`CardCode`), `lines≤48`, `controls≤32`, `seatCount≤seatCapacity≤16`, `sessionPoints≤100_000` | Separación explícita `publicFields`/`privateFields` y `publicCards`/`privateCards`; no sentados reciben mapas/listas privadas vacías |
| Grand V4.1 Economía | `cobbleroyale:minigame_economy_snapshot_v41` | S2C | Envuelve `MinigameSnapshotPayload` | Obligatorio cuando `economy_mode=="cobbledollars"`; impide que clientes sin soporte visual de apuesta entren en mesas Grand financiadas |
| Grand V3.1 | `cobbleroyale:minigame_notice_v3` | S2C | `BlockPos`, `sessionId`, `TableText` | Aviso ligado a sesión |
| Sincronización de bloque | `ClientboundBlockEntityDataPacket` (`GrandVisualState` v2) | S2C | `publicCards≤24`, `ints≤24`, `strings≤16` (`val≤64`), lista negra de claves privadas (`secret`, `seed`, `rng`, `hole`, `private`, `own_`, `deck`, `future`, `hidden_board`, `mine_positions`) | Invariantes de privacidad en constructor y `readFromTag`: Mines (`hazardMask==0 && triggered==-1` fuera de `showing`), Crash (sin `crash_tick`/`crash_altitude_basis` fuera de `showing`), Stud (≤1 carta en `playing`), Red Dog (≤2 en `playing`), Hi-Lo (≤1), Poker/Omaha (≤5) |

---

## 2. Reglas de autoridad por interacción

1. **Identidad:** Siempre procede de `context.player()` de Fabric o de `ServerPlayer` del servidor; ningún payload C2S acepta UUID de otro jugador.
2. **Interacción física (`useWithoutItem` → `interact`):**
   - Rechaza `player.isSpectator()`, dimensión distinta, jugador muerto/removido, fuera de rango (`10` bloques clásico / `12` Grand) y chunks de controlador no cargados (`GrandRouletteBlock`, `GrandClassicGameBlock`, `GrandMinigameBlock`) **antes** de asignar sesión.
   - Protegida por `INTERACT_COOLDOWN_TICKS=2` (sin exención para reintentos de asiento) y límite global `CasinoServer.allowPlayerAction()` (20 acciones / 20 ticks).
3. **Asientos y concurrencia entre mesas:**
   - `CasinoServer.seatedTables` garantiza un solo asiento por jugador en todo el servidor (`prepareSeat` → `tryReleaseSeat`).
   - `tryReleaseSeat` rechaza liberar asiento mientras el jugador está en `FUNDING` (o `pending` en Split/Double de Blackjack).
   - Desconexión, cambio de dimensión, muerte (`AFTER_DEATH`) y reaparición (`AFTER_RESPAWN`) invocan `CasinoServer.onPlayerLeave()` inmediatamente.
   - `CasinoBlockEntity.mount()` y `MinigameBlockEntity.mount()` verifican chunks cargados, colisión y ausencia de `CasinoSeat` ocupado en el ancla; `MinigameBlockEntity.mount()` resuelve plazas excedentes sobre el perímetro libre exterior.
4. **Consentimiento y financiación:**
   - `GroupWagerConsent` liga jugadores exactos, apuesta y modo con TTL de 200 ticks y se invalida al entrar/salir asientos, cambiar modo o recargar la apuesta de lobby.
   - Ningún juego genera resultado RNG antes de confirmar la reserva en `CasinoEconomy` → `CasinoJournal` (excepto la carta pública comodín de Andar Bahar en `STAGING`, que no decide el resultado).
   - `TableSession` y `MinigameSession` revalidan presencia y asiento de los participantes tras completarse el futuro de financiación; si alguien partió, reembolsan la ronda y reinician sin quedar bloqueados.
5. **Comandos y administración (`/casino`):**
   - `/casino balance` y `/casino stats`: requieren jugador y pasan por `allowPlayerAction` (20/20 ticks).
   - `/casino admin *`: protegidos por `CasinoConfig.adminPermissionLevel` (rango validado `[2, 4]`, defecto `2`).
   - `/casino admin structure place|confirm`: protegidos por `structureAdminPermissionLevel` (`[2, 4]`, defecto `3`), límite de volumen (`[10_000, 1_000_000]`, defecto `300_000`), preflight no destructivo, bloqueo de regiones solapadas, rollback completo y token criptográfico (`SecureRandom`) de un solo uso ligado a actor, dimensión y TTL de 600 ticks.
   - `/casino admin compact`: bloqueado si hay reservas/reembolsos/checkpoints en vuelo o rondas abiertas; registra excepciones en log sin filtrar rutas al chat.
   - `/casino admin recover`: sólo recupera mesas que superen el watchdog real (`FUNDING`/`SAVING` o `PLAYING` estancado más allá del doble del tiempo de turno/watchdog), impidiendo reembolsar manos activas abandonadas antes de su liquidación por timeout.
