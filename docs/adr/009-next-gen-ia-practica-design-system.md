# ADR-009 · Arquitectura Next-Gen: IA modular, modos práctica/educativos, Design System y gobernanza administrativa

**Estado** Implementado en la rama `feat/next-gen-update` (esquema de configuración v5)

## Contexto

La auditoría técnica de Fase 0 ([05-auditoria-next-gen.md](../05-auditoria-next-gen.md))
identificó cinco retos estructurales para escalar Cobble Royale Casino a servidores
multijugador exigentes sin sacrificar claridad ni garantías económicas:

1. `CasinoTableScreen.java` (1 364 LOC) acoplaba estado, parseo, red, componentes y
   renderizado de los cinco juegos.
2. `HoldemAi.java` carecía de perfiles de dificultad diferenciados, estados explícitos,
   explicaciones educativas y modo entrenamiento sin CobbleDollars.
3. No existían modos práctica/demostración ni herramientas educativas integradas
   para Blackjack, Ruleta (comparativa EU vs US y simulador estadístico) ni Tragamonedas.
4. Faltaban controles administrativos por juego, modo solo demostración y límites de
   sesión, así como control independiente de volumen/audio.
5. `CasinoTableRenderer` y `CasinoBlockEntity` realizaban asignaciones evitables en
   cada frame y paquete de sincronización.

## Decisión

1. **Cobble Royale Design System (`client/screen`)**:
   - `TableUiState`: parseo puro y desacoplado de `TableSnapshot`.
   - `TableClientBridge`: despacho de paquetes y gestión de timeouts de confirmación.
   - `CasinoUiComponents`: cabecera, medidores, monedas compactas, insignias (`IA`, `D`)
     y diálogos modales reutilizables.
   - Preferencia de movimiento reducido (`M` y respeto a `screenEffectScale`).
2. **Paquete puro `com.xshonsi.cobbleroyale.ai` (cero imports de Minecraft)**:
   - `PokerAgent`, `AiProfile` (5 perfiles verificables: `BEGINNER`, `CONSERVATIVE`,
     `BALANCED`, `UNPREDICTABLE`, `ADVANCED`) y `ProfilePokerAgent` con presupuesto
     acotado, validación estricta de acciones legales y respaldo seguro. El perfil
     `ADVANCED` estima equity por Monte Carlo acotado exclusivamente sobre cartas
     desconocidas (sin acceso al mazo ni cartas ocultas de rivales).
   - `HandExplanation`, `BlackjackTutor`, `RouletteSimulator` (solo observación
     estadística, cero predicción) y `CasinoCharacterFsm` (pausado en `IDLE` cuando
     no hay jugadores cerca).
3. **Modo práctica/demostración sin CobbleDollars (`TableSession`)**:
   - Disponible en los cinco juegos mediante `practice_toggle` (o forzado globalmente
     con `demoOnlyMode: true`), sin invocar `CasinoEconomy.reserve`, `commitResult`
     ni `CasinoJournal`.
4. **Gobernanza administrativa y audio (`CasinoConfig` v5, `CasinoEffects`)**:
   - Esquema v5 con migración automática v0–v4 → v5 añadiendo `demoOnlyMode`,
     `disabledGames`, `maxRoundsPerSession`, `defaultPokerAiProfile`, `soundEnabled`
     y `soundVolume`, más `/casino admin status`.
   - Tres nuevos sonidos originales (`ui_click`, `chip_place`, `card_flip`) generados
     con `tools/generate_casino_sounds.py` y `ffmpeg`.
5. **Optimizaciones sin asignaciones en rutas calientes**:
   - Cachés estáticas `POCKET_CACHE[38]`, `EURO_WHEEL_INDEX[38]`, `AMER_WHEEL_INDEX[38]`
     y anchors `straight` en `CasinoTableRenderer`; array de historial cacheado en
     `CasinoBlockEntity`; retorno inmediato en `TableSession.pruneViewers()` sin
     copias en mesas vacías.

## Consecuencias

- Todas las invariantes de `CasinoEconomy`, `CasinoJournal` y `CobbleDollarsAdapter`
  (`BigInteger`, `ADR-002`, `ADR-007`) permanecen intactas.
- El protocolo de red sigue siendo v2 sin rupturas de compatibilidad.
- La batería completa alcanza 225 pruebas JUnit + 8 GameTests (Beta-5.1 y Beta-6.1)
  + 2 benchmarks GameTest (128 mesas pareadas y escalado 1/16/64/128) en verde.
