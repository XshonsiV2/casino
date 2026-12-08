# Fase 4 · Seguridad multijugador y autoridad del servidor (V4.3)

**Rama:** `engineering/v4.3-multiplayer-security` · **Base:** `463a0adde44785b9de16886b0655acebd21e478b`  
**Código verificado:** `7a6161e` (commits `9b2947d`, `5466b32`, `7a6161e`)  
**Entorno:** Minecraft 1.21.1 · Java 21 · Fabric Loader 0.20.1 · Fabric API 0.116.18+1.21.1 · Cobblemon 1.8.4 · CobbleDollars Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`).  
**Referencias:** [Autoridad de red](NETWORK_AUTHORITY_V43.md) · [Matriz multijugador](MULTIPLAYER_QA_V43.csv) · [Matriz de los 17 juegos](GAME_TEST_MATRIX_V43.csv) · [Grafo](architecture/GRAPHIFY_SUMMARY.md)

---

## 1. Defectos confirmados y corregidos

| ID | Severidad | Subfase | Componente | Hallazgo confirmado | Corrección y evidencia |
| --- | --- | --- | --- | --- | --- |
| **MP-01** | Alta | 4E / 4C | `GrandAssemblySpec`, `MinigameBlockEntity` | `GrandAssemblySpec.seatWorldPos()` hacía `Math.floorMod(seatIndex, dirSeats.size())`. En mesas Grand cuya capacidad supera los taburetes del manifiesto (Crash 6/1, Chuck-a-Luck 4/1, Boule 6/4, Fan-Tan 4/3), las plazas adicionales colisionaban sobre un asiento ya ocupado y eran rechazadas; además el círculo de respaldo de radio `2.2` caía dentro de la geometría del multibloque. | `seatWorldPos()` devuelve `null` fuera de rango (según su propio contrato) y `MinigameBlockEntity.mount()` calcula plazas libres en el perímetro rotado exterior (`findPerimeterSeatPos`). Verificado en `MultiplayerSecurityGameTest.multiplayerCrashSixPlayersSimultaneousEjectAndPrivacy` (6/6 plazas sentadas). (`5466b32`) |
| **MP-02** | Alta | 4C / 4G | `TableSession`, `MinigameSession` | `isStuck()` / `isStuckForDiagnostics()` marcaba una mesa en `PLAYING` (o `SHOWING` en V3) como bloqueada en cuanto `seats` quedaba vacío (`noOnlineSeats`). Si un jugador se desconectaba al recibir una mala mano y un administrador ejecutaba `/casino admin recover` antes del timeout natural, la mesa reembolsaba la ronda en lugar de liquidarla por timeout/forfeit. | `TableSession.isStuck()` exige `age >= max(2 * actionTicks, 600)` en `PLAYING`; `MinigameSession.isStuckForDiagnostics()` nunca marca `SHOWING` por falta de asientos y exige el watchdog completo en `PLAYING` financiado. Verificado en `MultiplayerSecurityGameTest.defensiveNetworkBoundariesRateLimitAndRecoveryGuard`. (`9b2947d`) |
| **MP-03** | Alta | 4C / 4A | `TableSession` | En `beginFunding()` tras `CompletableFuture.allOf(...)` y en `fund()` (Split/Double de Blackjack), los callbacks no revalidaban que los participantes financiados siguieran conectados, vivos, en alcance y sentados (`player(id) != null && seated(player)`), y `tick()` sólo vigilaba entradas `!isDone()` durante `FUNDING`. | `tick()` vigila `player(id) == null || !seated(participant)` para toda la tanda en `FUNDING`; `beginFunding()` y `fund()` revalidan presencia, fase y asiento al completarse la reserva antes de iniciar o mutar la ronda, reembolsando y reiniciando si alguien partió. (`9b2947d`) |
| **MP-04** | Media | 4A / 4F | `TableSession`, `MinigameSession`, `CobbleRoyale` | `interact()` omitía `INTERACT_COOLDOWN_TICKS` cuando `wantsSeat` era verdadero (`preferredSeat >= 0 && !seated`), permitiendo a un jugador no sentado amplificar snapshots por cada clic, y no consultaba `CasinoServer.allowPlayerAction`. `MinigameSession.onAction()` reenviaba snapshots completos en rechazos por cooldown, y `/casino stats` + `/casino balance` carecían de límite de tasa (el primero encola lecturas en el executor del diario). | Cooldown de `interact()` aplicado sin excepción `!wantsSeat`, límite global `allowPlayerAction` en `interact()`, `/casino balance` y `/casino stats`, y descarte silencioso en cooldown de `MinigameSession.onAction()`. Verificado en `defensiveNetworkBoundariesRateLimitAndRecoveryGuard` y `adminCommandsEnforcePermissionsAndRateLimitPlayerQueries`. (`9b2947d`) |
| **MP-05** | Media | 4C | `CobbleRoyale` | Se escuchaba desconexión y cambio de dimensión, pero no muerte ni reaparición (`ServerLivingEntityEvents.AFTER_DEATH`, `ServerPlayerEvents.AFTER_RESPAWN`), dejando asientos y observadores residuales hasta el barrido periódico cada 20 ticks. | Registrados ambos eventos en `CobbleRoyale.onInitialize()` para invocar `onPlayerLeave(player)` de inmediato. (`9b2947d`) |
| **MP-06** | Media | 4A / 4C | `CasinoBlockEntity`, `MinigameBlockEntity`, `GrandRouletteBlock` | `CasinoBlockEntity.mount()` (ramas Grand Roulette y compacta) no comprobaba `serverLevel.isLoaded(...)` ni `hasOccupiedSeatAt(...)`; `GrandRouletteBlock.useWithoutItem()` accedía a `getBlockEntity(controllerPos)` sin `level.isLoaded(controllerPos)`; y `interact()` en ambos BlockEntities asignaba perezosamente una sesión antes de rechazar a jugadores en `GameType.SPECTATOR`. | Añadidos guardas `isLoaded`, `hasOccupiedSeatAt` y rechazo previo `player.isSpectator()` antes de crear sesiones. Verificado en `defensiveNetworkBoundariesRateLimitAndRecoveryGuard`. (`9b2947d`, `5466b32`) |
| **MP-07** | Baja | 4B | `TableSession` | En Blackjack, `snapshot()` pasaba `id` en lugar de `sitting ? id : null` a `TableSnapshotBuilder.projectBlackjack`, exponiendo `own_score`/`active_hand` si un jugador abandonaba el asiento y permanecía observando. | Uniformado a `sitting ? id : null` (idéntico a Texas Hold'em). Verificado en `MultiplayerSecurityAndPrivacyTest.blackjackHidesDealerHoleCardAndIsolatesSpectatorProjection`. (`9b2947d`) |
| **MP-08** | Baja | 4G | `CobbleRoyale` | `/casino admin compact` devolvía `failure.getMessage()` crudo al chat (posible exposición de rutas del sistema de archivos) y no registraba la traza de error en el log del servidor. | Registra `LOGGER.error("Admin journal compaction failed", failure)` y responde con el mensaje genérico localizado `casino.cobbleroyale.economy.failed`. (`9b2947d`) |

---

## 2. Riesgos hipotéticos evaluados y descartados o documentados

- **Andar Bahar (`joker_card` / `starting_side` visible en `STAGING`):** En Andar Bahar el comodín se coloca boca arriba antes de elegir lado; la cara de inicio tiene ~51,5 % de acierto, pero el pago es `1.90x` en ambos lados (EV máximo ~0,9785 < 1,0), por lo que no existe ventaja positiva para el jugador. Se conservaron intactas las reglas.
- **Session binding en protocolo clásico v2 (`TableAction`):** Aunque `TableAction` no transporta un campo UUID `sessionId` explícito (a diferencia de `MinigameActionPayload` V3.1), cada `TableSession` inicializa `initialRevision = ThreadLocalRandom.current().nextLong(1L << 58)` y rechaza cualquier revisión distinta (o fuera de `[initialRevision, revision]` para `close`), haciendo inviable reutilizar paquetes entre sesiones en el mismo `BlockPos` ($p \approx 2^{-58}$).
- **Fugas en logs del servidor:** Auditoría exhaustiva de todas las llamadas `LOGGER.*` y ausencia total de `System.out`/`System.err` en `src/main/java`; ninguna entrada imprime cartas privadas, semillas RNG, posiciones de minas ni puntos de choque de Crash.
- **Datos de IA (`ProfilePokerAgent`, `BoundedOmahaAgent`):** Ambos agentes consumen exclusivamente vistas filtradas (`PublicContext.fromView(round.view(aiId), aiId)`) sin acceso al mazo restante ni a cartas privadas de oponentes.

---

## 3. Cobertura de privacidad (4B), financiación de los 17 juegos (4D) e integración multijugador (4E)

- **Privacidad demostrada por destinatario (JUnit + GameTest):** Texas Hold'em (9 jugadores + espectador + IA + manos foldeadas ocultas incluso en showdown), Omaha (6 jugadores + espectador + IA + manos foldeadas ocultas), Caribbean Stud (4 jugadores + espectador + decisiones individuales aisladas + 4 cartas ocultas del crupier), Blackjack (carta oculta del crupier + espectador uniforme), Mines (máscara sin `'H'`, `revealed_hazard_mask=0`, cancelación limpia), Crash (6 jinetes + `crash_tick`/`crash_altitude_basis` ausentes en snapshot y `getUpdateTag` hasta `SHOWING`), Hi-Lo (solo carta actual), Andar Bahar (elecciones privadas en `STAGING`, solo cartas ya repartidas en `PLAYING`).
- **Validación financiada completa con CobbleDollars reales (4D):**
  - Los **12 minijuegos Grand** ejecutados de extremo a extremo con CobbleDollars reales, diario real, archivo `.dat` + `PlayerWitness` real y `PlayerStatistics` reales en `GrandFundedValidationGameTest.allTwelveGrandMinigamesFunded` (en Beta 5.1 y Beta 6.1).
  - **Blackjack financiado con `SPLIT` (+100) y `DOUBLE` (+100)** verificado de extremo a extremo en `GrandFundedValidationGameTest.fundedBlackjackSplitAndDoubleEndToEnd` (apuesta acumulada 300, saldo, `.dat` + testigo y estadísticas).
  - Los otros 4 juegos clásicos (Slots, Ruleta europea, Ruleta americana, Texas Hold'em) confirmados además con pruebas multijugador y de mesas simultáneas.
- **Integración multijugador con jugadores simulados `ServerPlayer` (4E):**
  - 9 jugadores + espectador en Texas Hold'em (`multiplayerHoldemNinePlayersPrivacyTurnOrderAndConservation`).
  - 6 jugadores + espectador en Omaha financiado con `GroupWagerConsent` y desconexión en turno (`multiplayerOmahaSixPlayersConsentPrivacyDisconnectAndConservation`).
  - 4 jugadores + espectador en Caribbean Stud financiado con `GroupWagerConsent` y mezcla play/fold/salida (`multiplayerStudFourPlayersConsentPrivacyAndSettlement`).
  - 6 jugadores + espectador en Crash financiado con retiros simultáneos en la misma revisión (`multiplayerCrashSixPlayersSimultaneousEjectAndPrivacy`).
  - 2 mesas simultáneas de Ruleta europea y americana con 4 jugadores + 2 espectadores (`simultaneousEuropeanAndAmericanRouletteTablesAndSpectators`).

---

## 4. Evidencia de regresión final (4I)

| Verificación | Resultado | Detalle exacto |
| --- | --- | --- |
| JUnit completo (Java 21, copia aislada) | **PASS** | **476 / 476** pruebas (56 suites), 0 fallos, 0 errores, 0 omitidas |
| Fabric GameTest — CobbleDollars Beta 5.1 (`cqsHXSXe`) | **PASS** | **72 / 72** pruebas (0 fallos) |
| Fabric GameTest — CobbleDollars Beta 6.1 (`NQdxKsW7`) | **PASS** | **72 / 72** pruebas (0 fallos) |
| `./gradlew verifyReleaseJar` | **PASS** | `cobble-royale-casino-4.2.0.jar`, SHA-256 `eb81dc3efb2143422210d8d11359e8debb7ce80f36111d01e2ba727b49763587` |
| Cliente gráfico real (4H) | **NOT RUN** | Entorno sin sesión gráfica interactiva; no se usa Prism Launcher ni mundos personales |

---

## 5. Limitaciones y riesgos residuales

- **Tipo de cliente probado:** Todas las pruebas GameTest ejecutan `ServerPlayer` simulados con canales Netty embebidos (`EmbeddedChannel` + `RegistrationPayload`), no clientes gráficos reales conectados por TCP real ni pruebas visuales de pantallas/animaciones en vivo (**4H: NOT RUN**).
- **Alcance de red externa:** No se midieron latencias de red WAN/LAN reales ni reconexión TCP desde cliente gráfico en vivo.
- **Permisos de estructura en consola/bloques de comandos:** Los tokens de confirmación de `GrandStructurePlacer` vinculan `actorId == null` para fuentes sin entidad jugador; `structureAdminPermissionLevel` por defecto es `3` (por encima del nivel `2` de bloques de comandos), pero si un administrador rebaja manualmente ese valor a `2`, los bloques de comandos compartirían el ámbito `actorId == null`.
