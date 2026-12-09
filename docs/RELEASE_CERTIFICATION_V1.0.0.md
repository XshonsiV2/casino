# Certificación Oficial de Lanzamiento — Casinomon Royale 1.0.0

- **Marca comercial oficial:** `Casinomon Royale`
- **Versión oficial:** `1.0.0`
- **Identificador interno preservado:** `cobbleroyale` (retrocompatibilidad total con mundos, saldos, estadísticas, diarios `CROYALE2`, registros y `config/cobbleroyale.json`)
- **Estado:** **`STABLE READY`**
- **Rama:** `release/v1.0.0` (creada desde `release/v4.3` en `f7ba8cf`)
- **Artefacto final:** `dist/v1.0.0/casinomon-royale-1.0.0.jar`
- **Tamaño exacto:** `3.070.216` bytes (`2,93 MiB`)
- **SHA-256 (idéntico bit a bit en 2 compilaciones limpias independientes):**
  `929dcfa794c6c1cc2ce2a1f61b5afde082adacf770d61696124a2b8dda60f98c`

---

## 1. Alcance del cambio de marca (cero alteraciones funcionales)

Este lanzamiento es exclusivamente el cambio de marca comercial y versión oficial sobre la base certificada `V4.3.0` (`f7ba8cf`):

- **Actualizado:**
  - `gradle.properties` (`archives_base_name=casinomon-royale`, `mod_version=1.0.0`), `settings.gradle` (`rootProject.name = 'casinomon-royale'`), `build.gradle` (`verifyReleaseJar` valida `Casinomon Royale`, `1.0.0` y `LICENSE_casinomon-royale`).
  - `src/main/resources/fabric.mod.json` (`"name": "Casinomon Royale"`, `"version": "${version}"` → `1.0.0`, `"id": "cobbleroyale"` preservado, `"cobbledollars": ">=2.0.0 <3.0.0"`).
  - Nuevo icono oficial `256×256` RGBA (`src/main/resources/assets/cobbleroyale/icon.png`, generado de forma reproducible con `tools/generate_casinomon_icon.py`).
  - Traducciones `en_us.json`, `es_es.json` y `es_mx.json` (`itemGroup.cobbleroyale.casino`, `block.cobbleroyale.royale_automaton`, `casino.cobbleroyale.command.help`, `casino.cobbleroyale.protocol.incompatible`, `casino.cobbleroyale.v3.economy.client_required` y limpieza de etiquetas `Grand V3` en español).
  - Mensajes de servidor, hilos y trazas (`CobbleRoyale`, `CasinoConfig`, `CasinoNetworking`, `MinigameNetworking`, `CasinoEconomy`, `CasinoJournal`).
  - Documentación pública (`README.md`, `INSTALACION.md`, `CHANGELOG.md`, `RELEASE_NOTES_V1.0.0.md`, `docs/INSTALLATION_V1.0.0.md`, `docs/release/MODRINTH.md` y `docs/release/CURSEFORGE.md`).
- **Preservado sin cambios:**
  - Todos los paquetes Java (`com.xshonsi.cobbleroyale.*`), namespace `cobbleroyale`, registros de bloques/ítems/entidades, claves NBT, `config/cobbleroyale.json`, diario económico `CROYALE2`, comandos `/casino`, **Grand Royale Palace**, **Salon Royale**, arquitectura, modelos 3D, mecánicas, probabilidades, economía y `Daily Quest`.
  - Todos los informes históricos de desarrollo V4.3 (`docs/*_V43.*`, `CHANGELOG_V43.md`, `RELEASE_NOTES_V43.md`) conservados íntegros como evidencia de ingeniería.

---

## 2. Verificación ejecutada sobre `Casinomon Royale 1.0.0`

| Comprobación | Resultado | Evidencia |
|---|---|---|
| Escaneo de referencias públicas residuales (`src/`, Gradle, `README.md`, `INSTALACION.md`, Modrinth, CurseForge) | **PASS** | `0` menciones residuales al nombre anterior fuera de las aserciones negativas de `ReleaseMetadataAndVersionTest`. |
| Revisión de las 17 interfaces (`en_us`, `es_es`, `es_mx`) | **PASS** | `17/17` títulos y pestaña creativa `Casinomon Royale` verificados en los 3 idiomas; `0` residuos de marca anterior ni `"Free points"`. |
| JUnit completo (Java `21.0.13.1`, copia aislada, apuntando al JAR `1.0.0`) | **PASS** | **`522 / 522 PASS`** (`66` suites, `0` fallos, `0` errores, `0` omitidas). |
| Fabric GameTests · CobbleDollars Beta 5.1 (`cqsHXSXe`) | **PASS** | **`82 / 82 PASS`** (`27,89 s`), log verificado `Initializing Casinomon Royale v1.0.0`. |
| Fabric GameTests · CobbleDollars Beta 6.1 (`NQdxKsW7`) | **PASS** | **`82 / 82 PASS`** (`27,99 s`), log verificado `Initializing Casinomon Royale v1.0.0`. |
| `verifyReleaseJar` y versión interna `1.0.0` | **PASS** | `casinomon-royale-1.0.0.jar`, `fabric.mod.json` `version="1.0.0"`, `name="Casinomon Royale"`, `id="cobbleroyale"`, `0` clases QA/test, `0` fugas cliente en `126` clases comunes/servidor. |
| Reproducibilidad (2 compilaciones limpias independientes) | **PASS** | Build 1 y Build 2 idénticos bit a bit (`cmp -s` PASS): `3.070.216` bytes, SHA-256 `929dcfa794c6c1cc2ce2a1f61b5afde082adacf770d61696124a2b8dda60f98c`. |

Evidencia completa de auditoría de motores, economía, recuperación `SIGKILL`, migración V4.2, worldgen y QA físico en RTX 5060 preservada en [RELEASE_CERTIFICATION_V43.md](RELEASE_CERTIFICATION_V43.md), [FINAL_CODE_AUDIT_V43.md](FINAL_CODE_AUDIT_V43.md) y [FINAL_QA_MATRIX_V43.csv](FINAL_QA_MATRIX_V43.csv).
