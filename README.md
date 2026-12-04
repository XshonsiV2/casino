# Cobble Royale Casino

Mod de entretenimiento para **Minecraft 1.21.1 (Fabric)** diseñado para mundos y servidores con **Cobblemon**.

La actualización de arte V3.3 incluye un rediseño regional de los juegos, el mobiliario y ambos edificios. [Galería y fuentes editables](GALERIA_V33.md) · [Descarga del JAR](art/cobblemon_v33/distribution/cobble-royale-casino-0.1.0-alpha.jar?raw=1) · [Informe de integración](ART_V33_REPORT.md)

Combina **17 variantes de juego físicas colocables en el mundo** —**5 juegos clásicos con economía virtual en CobbleDollars** y **12 minijuegos Grand V3 con puntos gratuitos de sesión**—, **31 montajes multibloque monumentales Grand V3** (17 juegos y 14 piezas de mobiliario), **2 edificios completos segmentados en NBT** (*Grand Royale Palace* y *Salón Royale*), además del catálogo clásico compacto (`5` mesas, `2` ruletas grandes `5×2` y `6` piezas decorativas Art Déco).

> **Separación estricta de economía:** Únicamente los 5 juegos clásicos utilizan **CobbleDollars** virtuales del juego (o modo Práctica gratuito). Los 12 minijuegos Grand V3 usan exclusivamente puntos gratuitos de sesión acotados (`0..10 000`), no comprables, no canjeables, no transferibles y completamente aislados de `CasinoEconomy`, `CasinoJournal` y CobbleDollars. Sin relación con dinero real ni monetización.

Todas las partidas, probabilidades, turnos, privacidad de cartas y resultados están controlados al 100 % por el servidor. Interfaces diferenciadas disponibles en **English (`en_us`)**, **Español de España (`es_es`)** y **Español de México (`es_mx`)**.

---

## Catálogo de 17 juegos

### 5 juegos clásicos (economía virtual CobbleDollars o modo Práctica · Protocolo v2)
Disponibles en versión compacta y en montajes monumentales **Grand V3** (`slots_grand`, `blackjack_grand`, `poker_grand`, `european_roulette_grand_v3`, `american_roulette_grand_v3`, más las ruletas grandes `5×2` heredadas):

- **Tragamonedas 3×3 (5 líneas)**: gabinete físico con palanca, 5 líneas premiadas autorizadas por el servidor y tabla de pagos sincronizada.
- **Blackjack**: 6 mazos, crupier planta en 17 blando, Blackjack natural `3:2`, `Pedir`, `Plantarse`, `Doblar` y `Dividir`.
- **Póker Texas Hold’em**: modos `vs IA` (5 perfiles de `CobbleBot`), `1v1` y mesa abierta hasta 9 jugadores con privacidad estricta de cartas ocultas.
- **Ruleta Europea (`0`) y Ruleta Americana (`0` y `00`)**: tableros completos (`157` / `158` apuestas), distinción explícita entre `0` y `00`, historial de 12 resultados y fichas 3D.

### 12 minijuegos Grand V3 (puntos gratuitos de sesión · Protocolo v3.1)
Completamente independientes de CobbleDollars y presentados en interfaces dedicadas (`GrandTableScreen`):

- **Coin Flip · Royal Mint** (`coin_flip_grand`)
- **Hi-Lo · Crown Duel** (`hilo_grand`)
- **Chuck-a-Luck · Golden Cage** (`chuck_a_luck_grand`)
- **Red Dog · Scarlet Hound** (`red_dog_grand`)
- **Fan-Tan · Jade Chamber** (`fan_tan_grand`)
- **Andar Bahar · Twin Palaces** (`andar_bahar_grand`)
- **Boule · Nine Crowns** (`boule_grand`)
- **Five-Card Stud · Sovereign Court** (`stud_grand`)
- **Mines · Emerald Vault** (`mines_grand`) — privacidad estricta de tablero oculto en cinco fronteras
- **Limbo · Astral Observatory** (`limbo_grand`)
- **Crash · Royale Launch** (`crash_grand`) — vuelo autoritativo sin exposición anticipada del punto de choque
- **Omaha · Imperial Table** (`omaha_grand`) — evaluación exacta 2+3, privacidad de 4 cartas propias e IA acotada

---

## 31 modelos Grand, mobiliario y 2 edificios

- **31 montajes multibloque Grand V3**: 17 mesas/máquinas monumentales y 14 piezas de mobiliario sin coste de `BlockEntity` ni ticker (`royale_automaton_grand`, `royale_carpet`, `royale_chandelier`, `royale_column`, `royale_floor_lamp`, `royale_reception`, `royale_screen`, `royale_settee`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`, `royale_sign_royale`, `royale_table_perch`, `royale_vitrine`).
- **Integridad multibloque V3.1**: protección contra pistones (`PushReaction.BLOCK`), colisiones rotadas por bloque desde manifiestos, colocación atómica con rollback y reembolso en supervivencia, prevención de asientos duplicados y reconciliación persistente al cargar chunks (`GrandMultiblockCleanupLedger`) para evitar piezas huérfanas sin escaneos por tick.
- **2 edificios segmentados (13 plantillas NBT Java 1.21.1, DataVersion 3955)**:
  - **Grand Royale Palace** (`grand_royale_palace`): `96×96×28`, 9 segmentos, 180 anclajes amueblados.
  - **Salón Royale** (`salon_royale`): `48×56×23`, 4 segmentos, 69 anclajes amueblados.
- **Colocación administrativa segura en 5 fases (`GrandStructurePlacer`)**: preflight completo (altura, bordes del mundo, límite de volumen, chunks cargados, plantillas y bloqueos), inspección no destructiva, protección de construcciones/contenedores/entidades existentes mediante token de confirmación explícita, verificación real de cada `StructureTemplate.placeInWorld()`, post-verificación de los 249 anclajes y rollback completo de bloques y NBT ante fallos.
- **Generación natural (`v3NaturalGenerationEnabled`)**: **desactivada por defecto (`false`)**. Incluye arquitectura determinista de planificación de emplazamientos (`GrandWorldgenPlanner`), pendiente de validación en vivo dentro de Minecraft 1.21.1.

---

## Seguridad, persistencia y contratos

- **Contrato visual versionado V3.1**: [`V3.1_VISUAL_CONTRACT.md`](V3.1_VISUAL_CONTRACT.md) (`GrandVisualState` v2) y fixtures compartidos en `docs/v3.1/fixtures/`.
- **Red segura**: protocolo v2 intacto para juegos clásicos; protocolo v3.1 (`version = 4`) con vinculación estricta por `sessionId` en acciones y avisos para impedir que paquetes obsoletos de una sesión cerrada afecten a una nueva sesión en la misma posición, además de validación de dimensión, distancia y limitador global por jugador.
- **Economía CobbleDollars y compactación segura del journal**: reservas, liquidaciones y reembolsos atómicos con checkpoints durables (`INSTANT` o `STRICT`), más compactación atómica segura (`CasinoJournal.compactIfSafe()`) que se rechaza incondicionalmente si existen rondas abiertas u operaciones pendientes.

---

## Requisitos y dependencias

| Componente | Versión requerida |
| --- | --- |
| Minecraft | `1.21.1` |
| Java | `21` o superior |
| Fabric Loader | `>= 0.17.2` |
| Fabric API | `*` |
| Cobblemon | `>= 1.8.0` |
| CobbleDollars | `*` (para los 5 juegos clásicos) |

> **Estado de validación V3.1:** La compilación, verificación de artefactos, integridad NBT/manifiestos y la batería completa de pruebas JUnit independientes han sido verificadas. Las pruebas en tiempo de ejecución dentro de Minecraft (GameTests, cliente/servidor en vivo, compatibilidad V3.1 con shaders Sodium/Iris, generación natural en chunks y benchmarks V3.1 en juego) permanecen **NOT RUN** reservadas para validación real por el propietario.

---

## Configuración (`config/cobbleroyale.json`)

Opciones clave relevantes en V3.1:
- `economyEnabled`, `settlementMode` (`INSTANT` | `STRICT`), `demoOnlyMode`, `disabledGames`, `maxRoundsPerSession`.
- `adminPermissionLevel` (por defecto `2`, rango `2..4`): nivel OP para comandos administrativos generales.
- `structureAdminPermissionLevel` (por defecto `3`, rango `2..4`): nivel OP para colocación/confirmación de edificios.
- `maxStructurePlacementVolume` (por defecto `300000`, rango `10000..1000000`): volumen máximo permitido en colocación administrativa.
- `v3NaturalGenerationEnabled` (por defecto `false`): mantiene la generación natural desactivada.

---

## Comandos

- `/casino` — Muestra la ayuda del mod.
- `/casino balance` — Consulta tu saldo de CobbleDollars.
- `/casino stats` — Consulta rondas, total apostado y total pagado en los juegos clásicos.
- `/casino admin status` *(OP `adminPermissionLevel`)* — Estado de economía, liquidación, modo demo, IA y juegos desactivados.
- `/casino admin diagnostics` *(OP `adminPermissionLevel`)* — Diagnóstico de solo lectura de mesas, asientos, espectadores, economía y journal.
- `/casino admin recover` *(OP `adminPermissionLevel`)* — Recuperación controlada de mesas bloqueadas.
- `/casino admin compact` *(OP `adminPermissionLevel`)* — Compactación atómica segura del journal económico (solo cuando no hay operaciones pendientes).
- `/casino admin reload` *(OP `adminPermissionLevel`)* — Recarga en caliente de `config/cobbleroyale.json`.
- `/casino admin structure list` *(OP `adminPermissionLevel`)* — Lista los edificios disponibles (`grand_royale_palace`, `salon_royale`).
- `/casino admin structure inspect <estructura> [origen]` *(OP `adminPermissionLevel`)* — Inspección no destructiva de volumen, chunks, bloques, contenedores y entidades existentes.
- `/casino admin structure place <estructura> [origen]` *(OP `structureAdminPermissionLevel`)* — Coloca el edificio en 5 fases con rollback; si detecta construcciones, contenedores o entidades protegidas emite un token de confirmación sin sobrescribir.
- `/casino admin structure confirm <token>` *(OP `structureAdminPermissionLevel`)* — Confirma y ejecuta una colocación inspeccionada vinculada al operador y dimensión.

---

## Compilación y pruebas independientes

```sh
./gradlew --dry-run test compileGametestJava verifyReleaseJar -x runGameTest
./gradlew test compileGametestJava verifyReleaseJar -x runGameTest
python3 tools/verify_casino_art.py
python3 tools/verify_grand_v3.py
```

- Contrato visual V3.1 y fixtures: [`V3.1_VISUAL_CONTRACT.md`](V3.1_VISUAL_CONTRACT.md), [`docs/v3.1/fixtures/`](docs/v3.1/fixtures/visual_states.json).
- Reglas V3: [`RULES_V3.md`](RULES_V3.md) y [`V3_CONTRACT.md`](V3_CONTRACT.md).
- Descripciones de publicación: [`docs/release/MODRINTH.md`](docs/release/MODRINTH.md) y [`docs/release/CURSEFORGE.md`](docs/release/CURSEFORGE.md).

## Licencia

El código original se distribuye bajo licencia [MIT](LICENSE). La fachada adaptada de *Salón Royale* incluye atribución y licencia MIT en `data/cobbleroyale/grand_v3/structures/credits.json`. El arte y audio originales se distribuyen con todos los derechos reservados.
