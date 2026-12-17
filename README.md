# Casinomon Royale

**Casinomon Royale 1.0.1** es un mod Fabric de casino Pokémon de lujo para **Minecraft 1.21.1** y **Java 21**, diseñado para integrarse de forma nativa con **Cobblemon** y **CobbleDollars**. Incluye **17 juegos autorizados en servidor**, **31 montajes 3D Grand**, **14 familias de mobiliario**, **5 variantes compactas**, **17 interfaces Art Déco Pokémon**, **15 efectos de sonido originales** y **2 edificios monumentales con generación natural en el Overworld**: **Grand Royale Palace** y **Salon Royale**.

En instalaciones nuevas, los 5 juegos clásicos y los 12 minijuegos Grand operan con **CobbleDollars virtuales** por defecto (`100 CD` en 11 minijuegos Grand y `1.000 CD` en Omaha), conservando compatibilidad total con servidores que configuren práctica (`"minigameWagers": {}` o `"demoOnlyMode": true`). Las rondas se autorizan en el servidor con durabilidad `fsync` + testigo y la moneda permanece siempre dentro de Minecraft.

> **Compatibilidad garantizada:** Para preservar al 100 % los mundos, saldos, estadísticas, diarios económicos (`cobbleroyale-economy.journal`), configuraciones (`config/cobbleroyale.json`), comandos (`/casino`) y bloques/entidades de versiones anteriores de desarrollo, el identificador técnico interno del mod se mantiene en `cobbleroyale`.

Las interfaces y subtítulos de audio están sincronizados en inglés, español de España y español de México (`435` claves). [Instalación y actualización](INSTALACION.md) · [Verificación 1.0.1](docs/release/1.0.1.md) · [Notas de lanzamiento 1.0.0](RELEASE_NOTES_V1.0.0.md) · [Certificación 1.0.0](docs/RELEASE_CERTIFICATION_V1.0.0.md) · [Changelog](CHANGELOG.md) · [Compatibilidad](docs/COMPATIBILITY_V43.md) · [Migración](docs/MIGRATION_V43.md) · [Limitaciones conocidas](docs/KNOWN_ISSUES_V43.md)

---

## Catálogo de 17 juegos

### 5 juegos clásicos (CobbleDollars o Práctica · Protocolo v2)
Disponibles en versión compacta y en montajes monumentales **Grand** (`slots_grand`, `blackjack_grand`, `poker_grand`, `european_roulette_grand_v3`, `american_roulette_grand_v3`, más las ruletas grandes `5×2` heredadas):

- **Tragamonedas 3×3 (*Pokédex Royale*)**: gabinete tecnológico con 5 líneas premiadas autorizadas por el servidor y tabla de pagos sincronizada.
- **Blackjack (*Luxury Trainer Club*)**: 6 mazos, crupier planta en 17 blando, Blackjack natural `3:2`, `Pedir`, `Plantarse`, `Doblar` y `Dividir`.
- **Póker Texas Hold’em (*Elite Four Poker Lounge*)**: modos `vs IA` (5 perfiles de `CobbleBot`), `1v1` y mesa abierta hasta 9 jugadores con privacidad estricta de cartas ocultas.
- **Ruleta Europea (*Poké Ball Royal Wheel*, `0`) y Ruleta Americana (*Ultra Ball Royal Wheel*, `0` y `00`)**: tableros completos (`157` / `158` apuestas), historial de 12 resultados y fichas 3D.

### 12 minijuegos Grand (CobbleDollars por defecto o Práctica · Protocolo v4)
Cada mesa cuenta con identidad Pokémon propia, modelo 3D dedicado e interfaz renovada con HUD económico autoritativo de 10 estados:

- **Coin Flip · Poké Token** (`coin_flip_grand`)
- **Hi-Lo · Trainer Card Terminal** (`hilo_grand`)
- **Chuck-a-Luck · Electric Dice Chamber** (`chuck_a_luck_grand`) — 4 plazas
- **Red Dog · Fire-Type Card Table** (`red_dog_grand`)
- **Fan-Tan · Johto Fortune Pavilion** (`fan_tan_grand`) — 4 plazas
- **Andar Bahar · Hoenn Dual Card Shrine** (`andar_bahar_grand`)
- **Boule · Elemental Sphere Arena** (`boule_grand`) — 6 plazas
- **Caribbean Stud · Alola Resort Table** (`stud_grand`) — 4 plazas con privacidad estricta
- **Mines · Underground Exploration Terminal** (`mines_grand`) — privacidad estricta del tablero oculto
- **Limbo · Psychic Energy Reactor** (`limbo_grand`)
- **Crash · Celestial Flight Simulator** (`crash_grand`) — 6 plazas sin exposición anticipada del punto de choque
- **Omaha · Champion’s Royal Poker Table** (`omaha_grand`) — 6 plazas, evaluación exacta 2+3 y privacidad de 4 cartas propias

---

## 31 modelos Grand, mobiliario, arquitectura y generación natural

- **31 montajes multibloque Grand**: 17 mesas/máquinas monumentales y 14 piezas de mobiliario sin coste de `BlockEntity` ni ticker (`royale_automaton_grand`, `royale_carpet`, `royale_chandelier`, `royale_column`, `royale_floor_lamp`, `royale_reception`, `royale_screen`, `royale_settee`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`, `royale_sign_royale`, `royale_table_perch`, `royale_vitrine`).
- **Integridad multibloque**: protección contra pistones (`PushReaction.BLOCK`), colisiones rotadas por bloque desde manifiestos, colocación atómica con rollback y reembolso en supervivencia, prevención de asientos duplicados y reconciliación persistente (`GrandMultiblockCleanupLedger`).
- **2 edificios monumentales (13 plantillas NBT Java 1.21.1, DataVersion 3955, 276 anclajes)**:
  - **Grand Royale Palace** (`grand_royale_palace`): `96×28×96`, 9 segmentos, `359` anclajes (`28` mesas/máquinas), plaza central con fuente Poké Ball y zonas temáticas.
  - **Salon Royale** (`salon_royale`): `48×23×56`, 4 segmentos, `140` anclajes (`15` mesas/máquinas).
- **Motor transaccional de estructuras (`GrandStructurePlacer`)**: ciclo completo `INSPECT → VALIDATE → PREPARE → SNAPSHOT → PLACE/REMOVE → VERIFY → COMMIT / ROLLBACK` con `CompactVolumeSnapshot`, restauración íntegra de bloques/NBT/inventarios/entidades y confirmaciones vinculadas al actor (`ConfirmationActor`).
- **Generación natural en el Overworld.** Desde 1.0.1, ambos casinos pueden aparecer en terreno nuevo y apto si el mundo permite estructuras. La distancia depende de la semilla.
- **Actualización desde 1.0.0.** Si `config/cobbleroyale.json` ya contiene `"v3NaturalGenerationEnabled": false`, cambia solo ese valor a `true` en el servidor o en tu instancia local y reinicia. Los chunks ya generados se conservan.
- Con permisos de comandos, busca los edificios desde el Overworld con `/locate structure cobbleroyale:grand_royale_palace` y `/locate structure cobbleroyale:salon_royale`.

---

## Seguridad, persistencia y contratos

- **Autoridad de red y privacidad**: protocolo clásico v2 y tramas Grand (`version = 4`) con vinculación estricta por `sessionId`, límite de tasa global, validación de distancia/dimensión y proyección privada por destinatario (cero fugas a espectadores o clientes no autorizados).
- **Economía CobbleDollars y recuperación física (`CROYALE2`)**: reservas, liquidaciones y reembolsos atómicos con checkpoints `fsync` + `PlayerWitness`, verificación tri-estado ante reconexión/caída, recuperación certificada ante `SIGKILL` y compactación segura (`CasinoJournal.compactIfSafe()`).

---

## Requisitos y dependencias

Requiere **Minecraft 1.21.1**, **Java 21**, **Fabric Loader `>=0.17.2`**, **Fabric API `>=0.116.6+1.21.1`**, **Cobblemon `>=1.8.0`** (certificado `1.8.4`) y **CobbleDollars `>=2.0.0 <3.0.0`** (certificado **Beta 5.1** y **Beta 6.1**) en servidor y cliente. Detalles completos en [docs/COMPATIBILITY_V43.md](docs/COMPATIBILITY_V43.md).

## Configuración (`config/cobbleroyale.json`)

- `economyEnabled`, `settlementMode` (`INSTANT` | `STRICT`), `demoOnlyMode`, `disabledGames`, `maxRoundsPerSession`.
- `minigameWagers` define el importe inicial en CobbleDollars por juego. Con el campo ausente se usan 100 CD y 1.000 CD en Omaha, ajustados a los límites configurados. En las mesas financiadas, un jugador sentado puede aplicar otro importe en el vestíbulo. Omaha acepta múltiplos de 1.000 CD. Un objeto vacío indica práctica y un valor inválido desactiva la financiación correspondiente.
- `adminPermissionLevel` (por defecto `2`, rango `2..4`) y `structureAdminPermissionLevel` (por defecto `3`, rango `2..4`).
- `maxStructurePlacementVolume` (por defecto `300000`, rango `10000..1000000`).
- `v3NaturalGenerationEnabled` (por defecto `true`) y objeto `worldgen` para biomas, separación y cotas.

---

## Comandos

- `/casino` — Muestra la ayuda de Casinomon Royale.
- `/casino balance` — Consulta tu saldo de CobbleDollars.
- `/casino stats` — Consulta rondas, total apostado y total pagado en rondas financiadas.
- `/casino admin status` *(OP `adminPermissionLevel`)* — Estado de economía, liquidación, modo demo, IA y juegos desactivados.
- `/casino admin diagnostics` *(OP `adminPermissionLevel`)* — Diagnóstico de solo lectura de mesas, asientos, espectadores, economía, compatibilidad de proveedor y journal.
- `/casino admin recover` *(OP `adminPermissionLevel`)* — Recuperación controlada de mesas bloqueadas (protege rondas activas).
- `/casino admin compact` *(OP `adminPermissionLevel`)* — Compactación atómica segura del journal económico (`CROYALE2`).
- `/casino admin reload` *(OP `adminPermissionLevel`)* — Recarga en caliente de `config/cobbleroyale.json`.
- `/casino admin structure list|inspect|place|remove|confirm|status` *(OP `adminPermissionLevel` / `structureAdminPermissionLevel`)* — Gestión transaccional segura de `grand_royale_palace` y `salon_royale`.

---

## Compilación y pruebas independientes

```sh
./gradlew test compileGametestJava verifyReleaseJar -x runGameTest
./gradlew runGameTest -Pcobbledollars_release=cqsHXSXe
./gradlew runGameTest -Pcobbledollars_release=NQdxKsW7
```

- Documentación y evidencia técnica: [Certificación 1.0.0](docs/RELEASE_CERTIFICATION_V1.0.0.md) · [Auditoría histórica V4.3](docs/FINAL_CODE_AUDIT_V43.md) · [Matriz QA](docs/FINAL_QA_MATRIX_V43.csv) · [Dirección de arte](docs/ART_DIRECTION_V43.md) · [Worldgen](docs/WORLDGEN_V43_REPORT.md) · [Migración](docs/MIGRATION_V43.md).
- [Consolidación de Premium y Palace](docs/CONSOLIDACION_1.0.md)
- Descripciones de publicación bilingües (ES/EN): [`docs/release/MODRINTH.md`](docs/release/MODRINTH.md) y [`docs/release/CURSEFORGE.md`](docs/release/CURSEFORGE.md).

## Licencia

El código original se distribuye bajo licencia [MIT](LICENSE). La fachada adaptada de *Salon Royale* incluye atribución y licencia MIT en `data/cobbleroyale/grand_v3/structures/credits.json`. El arte y audio originales se distribuyen con todos los derechos reservados.
