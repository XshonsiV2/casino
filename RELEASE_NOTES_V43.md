# Cobble Royale V4.3.0 — Notas de Lanzamiento

**Cobble Royale 4.3.0** es la actualización más completa del mod hasta la fecha para **Minecraft 1.21.1 (Fabric · Java 21 · Cobblemon 1.8.4 · CobbleDollars Beta 5.1 / Beta 6.1)**.

---

## Novedades principales

### 1. Rediseño visual AAA y dirección de arte Pokémon
- **17 interfaces completamente renovadas** con estética Art Déco Pokémon de lujo, jerarquía clara, respuesta inmediata y soporte verificado para inglés, español de España y español de México (`435` claves sincronizadas).
- **31 modelos 3D Grand y 14 familias de mobiliario** con identidad individual para cada juego: *Pokédex Royale* (Slots), *Poké Ball Royal Wheel* (Ruleta Europea), *Ultra Ball Royal Wheel* (Ruleta Americana), *Electric Dice Chamber* (Chuck-a-Luck), *Underground Exploration Terminal* (Mines), *Psychic Energy Reactor* (Limbo), *Celestial Flight Simulator* (Crash), *Elite Four* (Texas Hold’em), *Champion’s Royal Table* (Omaha) y más.
- **15 efectos de sonido originales** (`.ogg`) con controles de volumen nativos y subtítulos bilingües, junto a animaciones suavizadas y efectos elementales discretos solo durante partidas activas.

### 2. Arquitectura renovada y generación natural en Minecraft 1.21.1
- **Grand Royale Palace (`96×28×96`, `197` anclajes, `28` mesas)** y **Salon Royale (`48×23×56`, `79` anclajes, `15` mesas)** rediseñados en zonas temáticas alrededor de la plaza central con fuente Poké Ball.
- **Generación natural integrada nativamente** para mundos nuevos (desactivada por defecto con `"v3NaturalGenerationEnabled": false` hasta que el administrador la active en `config/cobbleroyale.json`).
- **Colocación y eliminación administrativa transaccional** con snapshots compactos (hasta `-71,5 %` menos tiempo de colocación) y rollback íntegro de bloques, cofres, NBT y entidades.

### 3. Economía CobbleDollars unificada en los 17 juegos y durabilidad certificada
- **CobbleDollars activo por defecto en los 17 juegos** en instalaciones nuevas (respetando `"minigameWagers": {}` y `"demoOnlyMode": true` en servidores que elijan práctica).
- **HUD económico autoritativo** con 10 estados claros y sin etiquetas legadas de `"Free points"`; saldos privados visibles únicamente para el jugador sentado.
- **Compatibilidad verificada en CobbleDollars Beta 5.1 y Beta 6.1**, con protección fail-closed ante proveedores incompatibles o versiones fuera de rango (`>=2.0.0 <3.0.0`).
- **Recuperación tras caída física (`SIGKILL`) certificada** en procesos aislados y diario binario compacto `CROYALE2` retrocompatible con mundos `V4.2`.

---

## Verificación de calidad del artefacto `4.3.0`

- **JUnit (Java 21):** `522 / 522 PASS` (`66` suites).
- **Fabric GameTests (CobbleDollars Beta 5.1):** `82 / 82 PASS`.
- **Fabric GameTests (CobbleDollars Beta 6.1):** `82 / 82 PASS`.
- **Cliente real RTX 5060 (Fabric 1.21.1):** `17/17` juegos completados en vivo con CobbleDollars (`0` defectos), persistencia tras cierre/reapertura verificada y `207,4 FPS` promedio (`87,2 FPS` 1% low).
- **Reproducibilidad y `verifyReleaseJar`:** **PASS** — `cobble-royale-casino-4.3.0.jar` (`3.068.894` bytes, SHA-256 `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d`) idéntico bit a bit en dos compilaciones limpias independientes.

---

## Documentación de referencia

- [Instalación](docs/INSTALLATION_V43.md)
- [Migración desde V4.2](docs/MIGRATION_V43.md)
- [Compatibilidad](docs/COMPATIBILITY_V43.md)
- [Certificación final](docs/RELEASE_CERTIFICATION_V43.md)
- [Limitaciones conocidas](docs/KNOWN_ISSUES_V43.md)
- [Historial de cambios completo](CHANGELOG_V43.md)
