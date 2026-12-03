# ENGINEERING V3 HANDOFF — Cobble Royale Grand V3

**Responsable de ingeniería:** Antigravity  
**Rama base verificada:** `origin/engineering/production-hardening` (`bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4`)  
**Rama de ingeniería V3:** `engineering/grand-v3-games`  
**Versión del mod:** `0.1.0-alpha` (sin cambios)  
**Estado de push a remoto:** **NO pusheado automáticamente** porque `.github/workflows/build.yml` ejecuta `clean build` y `runGameTest` (arranque de Minecraft headless) en todo evento `push`. La rama está lista en el repositorio Git local (`/home/xshonsi/.gemini/antigravity/scratch/casino`) para lectura directa por Codex sin disparar CI no autorizado.

---

## 1. Frontera de archivos con Codex (0 conflictos en arte/UI)

Verificado contra `bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4`:
- `src/client/**`: **0 archivos modificados** (`compileClientJava` verde)
- `src/main/resources/assets/cobbleroyale/models/**`: **0 archivos modificados**
- `src/main/resources/assets/cobbleroyale/blockstates/**`: **0 archivos modificados**
- `src/main/resources/assets/cobbleroyale/textures/**`: **0 archivos modificados**
- `tools/**` y `.github/workflows/**`: **0 archivos modificados** (checks CI intactos)

---

## 2. Contrato, reglas y fixtures publicados

- Contrato compartido: [`V3_CONTRACT.md`](V3_CONTRACT.md) (commit `15ff939`)
- Decisiones de reglas por juego: [`RULES_V3.md`](RULES_V3.md) (commit `15ff939`)
- Catálogo y fixtures JSON sintéticos: `docs/v3/fixtures/catalog.json` + 12 archivos `docs/v3/fixtures/<game_id>.json`
- Protocolo aditivo versionado (`PROTOCOL_VERSION_V3 = 3`, sin ordinales de enum en wire):
  - C2S: `cobbleroyale:minigame_action_v3` (`MinigameActionPayload`)
  - S2C: `cobbleroyale:minigame_snapshot_v3` (`MinigameSnapshotPayload`)
  - S2C: `cobbleroyale:minigame_notice_v3` (`MinigameNoticePayload`)
- Protocolo v2 (`PROTOCOL_VERSION = 2`) y los 5 juegos originales con CobbleDollars (`slots`, `blackjack`, `european_roulette`, `american_roulette`, `poker`) y ruletas grandes 5×2 permanecen **100 % intactos**.

---

## 3. Registro de bloques, entidades, arquitectura y seguridad

- **Bloques y entidad V3 (`MinigameBlocks`)**:
  - 12 bloques raíz con ítem y loot table: `cobbleroyale:<game_id>_grand` (`FACING`, `PushReaction.BLOCK`, único poseedor de `MinigameBlockEntity` y ticker).
  - 12 bloques secundarios sin ítem, sin `BlockEntity` y sin ticker: `cobbleroyale:<game_id>_grand_part` (`FACING`, `ox`, `oy`, `oz`, `PushReaction.BLOCK`, resolución O(1) al controlador raíz mediante `GrandMinigameGeometry`).
  - `BlockEntityType`: `cobbleroyale:minigame_table` (`MinigameBlockEntity`).
  - Colocación atómica con validación de volumen `W×D×H` y chunks cargados, rollback completo ante fallo parcial, limpieza anti-reentrancia (`ThreadLocal<Boolean>`) y drop único en supervivencia.
  - Política de reinicio/descarga: las rondas gratuitas activas se cancelan limpiamente en `setRemoved()`/`close()` sin crear asientos huérfanos ni entradas de economía.
- **Orquestación y seguridad (`MinigameSession`, `SessionHandle`, `CasinoServer`)**:
  - Composición vía `MinigameRegistry` + interfaz `MinigameHandler` (sin switch monolítico en `TableSession`).
  - Puntos gratuitos de sesión (`0..10_000`) no comprables, no transferibles, no canjeables; cero llamadas a `CasinoEconomy` o `CasinoJournal`; reseteo al levantarse, desconectarse o reiniciar.
  - Protección unificada de doble asiento entre mesas v2 y v3 (`SessionHandle` en `CasinoServer`), rate limit de 2 ticks por jugador/mesa, rechazo de espectadores/muertos/fuera de rango/revisiones obsoletas o futuras, y sanitización estricta de NBT en `MinigameBlockEntity.loadAdditional()`.
  - Validadores de integración para manifiestos de Codex (`V3ManifestValidator`: footprints, anclajes, worldgen `cobbleroyale:*`, dimensiones permitidas y detección de estructuras huérfanas).
- **Traducciones**: claves V3 añadidas con paridad exacta en `en_us.json`, `es_es.json` y `es_mx.json` (`TranslationParityTest` PASS).

---

## 4. Estado por juego (12 IDs V3)

Nota de aceptación: el motor, contrato, registro, acciones/snapshots, seguridad, multibloque lógico y pruebas JUnit están implementados para los 12 IDs; se clasifican como **`parcial`** hasta recibir e integrar los modelos/texturas/blockstates/UI cliente de Codex y ejecutar QA runtime autorizado.

| Fase | `game_id` | Bloque raíz / Parte | Footprint | Estado | Commit ingeniería | Siguiente paso |
|---|---|---|---|---|---|---|
| A | `coin_flip` | `coin_flip_grand` / `coin_flip_grand_part` | `4×3×4` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `d0d71a0` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| A | `hilo` | `hilo_grand` / `hilo_grand_part` | `4×3×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `d0d71a0` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| A | `chuck_a_luck` | `chuck_a_luck_grand` / `chuck_a_luck_grand_part` | `5×3×4` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `d0d71a0` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| A | `red_dog` | `red_dog_grand` / `red_dog_grand_part` | `5×3×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `d0d71a0` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| B | `fan_tan` | `fan_tan_grand` / `fan_tan_grand_part` | `5×3×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `633c03e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| B | `andar_bahar` | `andar_bahar_grand` / `andar_bahar_grand_part` | `6×3×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `633c03e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| B | `boule` | `boule_grand` / `boule_grand_part` | `6×5×3` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `633c03e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| B | `stud` | `stud_grand` / `stud_grand_part` | `6×3×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `633c03e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| C | `mines` | `mines_grand` / `mines_grand_part` | `5×5×2` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `285be9e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| C | `limbo` | `limbo_grand` / `limbo_grand_part` | `5×3×4` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `285be9e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| C | `crash` | `crash_grand` / `crash_grand_part` | `7×4×5` | `parcial` (motor+red+multibloque+tests listos; falta arte/UI Codex) | `285be9e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |
| C | `omaha` | `omaha_grand` / `omaha_grand_part` | `7×4×2` | `parcial` (motor 2+3+IA acotada+red+multibloque+tests listos; falta arte/UI Codex) | `285be9e` | Integrar modelos/UI en `integration/grand-v3` + GameTest runtime |

---

## 5. Resultados reales de verificación (PASS / FAIL / NOT RUN)

| Check | Estado | Evidencia real |
|---|---|---|
| Grafo Gradle (`--dry-run`) | **PASS** | Confirmado que `test compileGametestJava verifyReleaseJar -x runGameTest` excluye `runGameTest`, `runClient` y `runServer`. |
| Compilación `compileJava`, `compileClientJava`, `compileTestJava`, `compileGametestJava` | **PASS** | 0 errores; `src/client` intacto; `CasinoGrandV3GameTest` compilado y registrado en `src/gametest/resources/fabric.mod.json`. |
| JUnit puros (`./gradlew test -x runGameTest`) | **PASS** | **230 tests, 0 failures, 0 errors, 0 skipped** (189 existentes + 41 nuevos V3 incluyendo paridad de traducciones). |
| Integridad arte existente (`python3 tools/verify_casino_art.py`) | **PASS** | 33 modelos de bloque, 13 ítems, 172 estados de bloque verificados sin regresiones. |
| Empaquetado seguro (`verifyReleaseJar`) | **PASS** | `build/libs/cobble-royale-casino-0.1.0-alpha.jar` (`SHA-256: d47c07293aeeafb9f8c44895580f84381f5d6aa2e1162aa288186c9c578446c3`). |
| GameTests headless (`runGameTest` Beta-5.1 y Beta-6.1) | **NOT RUN** | Bloqueado deliberadamente hasta autorización expresa del dueño (política de no iniciar Minecraft en fase paralela). |
| Benchmarks V3 en runtime (`-PcasinoBenchmark=true runGameTest`) | **NOT RUN** | Pendiente de autorización; las mediciones previas (250 mesas inactivas / 12 activas) se conservan únicamente como línea base histórica v2. |
| QA visual cliente (Sodium / Iris) | **NOT RUN** | Pendiente de entrega de arte/UI de Codex e integración en `integration/grand-v3`. |

---

## 6. Instrucciones seguras de sincronización e integración

### 6.1 Cómo lee Codex el contrato sin fusionar toda la rama ni disparar CI
En este mismo repositorio local (`/home/xshonsi/.gemini/antigravity/scratch/casino`):
```bash
git checkout -b design/3d-final-overhaul bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4
git checkout 15ff939 -- V3_CONTRACT.md RULES_V3.md docs/v3/fixtures
```

### 6.2 Push remoto (cuando el dueño autorice ejecutar CI con GameTests)
> **Aviso CI:** `.github/workflows/build.yml` ejecuta `clean build` + `runGameTest` en cualquier `push`. No se ha ejecutado `git push` automáticamente para evitar arrancar Minecraft en CI sin permiso.
```bash
git push -u origin engineering/grand-v3-games
```

### 6.3 Integración futura tras recibir `ART_HANDOFF.md` en `design/3d-final-overhaul`
```bash
git checkout -b integration/grand-v3 engineering/grand-v3-games
git merge --no-ff --no-commit design/3d-final-overhaul
# Resolver conflictos manualmente (especialmente lang/*.json y manifiestos; nunca usar ours/theirs a archivo completo)
# Validar manifiestos con V3ManifestValidator y recursos con verify_casino_art.py
# Con autorización del dueño: ejecutar ./gradlew test, runGameTest (Beta-5.1 y Beta-6.1) y verifyReleaseJar
```
