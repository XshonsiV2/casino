# Casinomon Royale 1.0.0 — Notas de Lanzamiento

**Casinomon Royale 1.0.0** es el lanzamiento comercial oficial del mod de casino Pokémon de lujo para **Minecraft 1.21.1 (Fabric · Java 21 · Cobblemon 1.8.4 · CobbleDollars Beta 5.1 y Beta 6.1)**.

---

## Aspectos destacados

- **Identidad oficial Casinomon Royale 1.0.0:** Nuevo icono Art Déco Pokémon Luxury (`256×256`), metadatos Fabric actualizados, mensajes de servidor/bienvenida y localización completa sincronizada (`en_us`, `es_es`, `es_mx`, `435` claves).
- **17 juegos autorizados en servidor con CobbleDollars (y Práctica opcional):**
  - *5 clásicos:* Slots (*Pokédex Royale*), Blackjack (*Luxury Trainer Club*), Texas Hold’em (*Elite Four*, hasta 9 jugadores o IA), Ruleta Europea (*Poké Ball Royal Wheel*) y Ruleta Americana (*Ultra Ball Royal Wheel*).
  - *12 minijuegos Grand:* Coin Flip, Hi-Lo, Chuck-a-Luck (4 plazas), Red Dog, Fan-Tan (4 plazas), Andar Bahar, Boule (6 plazas), Caribbean Stud (4 plazas), Mines, Limbo, Crash (6 plazas) y Omaha (6 plazas).
- **31 modelos 3D Grand, 14 familias de mobiliario, 5 variantes compactas y 15 sonidos originales:** Diseño coherente Art Déco Pokémon en todas las mesas, mobiliario, animaciones suavizadas, efectos elementales moderados y audio `.ogg` original.
- **Grand Royale Palace y Salon Royale:** Dos casinos monumentales (`197` anclajes / `28` mesas y `79` anclajes / `15` mesas) con colocación administrativa transaccional con rollback completo (`/casino admin structure place`) y generación natural nativa 1.21.1 opcional (desactivada por defecto mediante `"v3NaturalGenerationEnabled": false`).
- **Economía certificada y compatibilidad total:** Diario `CROYALE2` con `fsync` + testigo de jugador, recuperación física ante caídas abruptas, privacidad estricta en multijugador y compatibilidad total con mundos, saldos, estadísticas, diarios y configuraciones anteriores (identificador técnico `cobbleroyale` y comandos `/casino` preservados).

---

## Verificación del artefacto oficial `1.0.0`

- **Archivo:** `casinomon-royale-1.0.0.jar` (`dist/v1.0.0/casinomon-royale-1.0.0.jar`)
- **Tamaño:** `3.070.216` bytes (`2,93 MiB`)
- **SHA-256 (idéntico bit a bit en 2 compilaciones limpias independientes):**
  `929dcfa794c6c1cc2ce2a1f61b5afde082adacf770d61696124a2b8dda60f98c`
- **JUnit (Java 21):** `522 / 522 PASS` (`66` suites).
- **Fabric GameTests (CobbleDollars Beta 5.1):** `82 / 82 PASS` (`27,89 s`).
- **Fabric GameTests (CobbleDollars Beta 6.1):** `82 / 82 PASS` (`27,99 s`).
- **`verifyReleaseJar`:** **PASS**.

---

## Documentación

- [Guía de instalación 1.0.0](docs/INSTALLATION_V1.0.0.md)
- [Certificación 1.0.0](docs/RELEASE_CERTIFICATION_V1.0.0.md)
- [Historial de cambios](CHANGELOG.md)
- [Compatibilidad](docs/COMPATIBILITY_V43.md)
- [Migración y respaldos](docs/MIGRATION_V43.md)
- [Limitaciones conocidas](docs/KNOWN_ISSUES_V43.md)
