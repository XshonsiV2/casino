# Casinomon Royale 1.0.0 — CobbleDollars Default-Funding Correction & Certification Report

**Repository:** `XshonsiV2/casino`  
**Branch:** `release/v1.0.0`  
**Release Artifact:** `build/libs/casinomon-royale-1.0.0.jar`  
**Artifact SHA-256:** `b7fd53f55f2f08bb930ca2689cf4a432337ad0eae0cbe65b682eeaa42bde1841`  
**Minecraft / Fabric:** `1.21.1` / Fabric Loader `0.20.1` / Fabric API `0.116.18+1.21.1` / Java `21`  
**CobbleDollars Matrix Certified:** `2.0.0+Beta-5.1+1.21.1` (`cqsHXSXe`) & `2.0.0+Beta-6.1+1.21.1` (`NQdxKsW7`)

---

## 1. Causa raíz (Root Cause)

La auditoría confirmó cinco defectos acoplados que provocaban que una instalación existente o con límites/archivos específicos mostrara **«Práctica»** en juegos Grand V3 aun con CobbleDollars compatible instalado:

1. **Ausencia de modelo explícito de intención administrativa (Schema 6):** `CasinoConfig` utilizaba la presencia/ausencia de una clave en `minigameWagers` como único indicador para decidir entre financiación con CobbleDollars y modo práctica (`minigameWager(id)` devolvía `null` si la clave faltaba).
2. **Herencia silenciosa de V4.2 (`minigameWagers: {}`):** Las instalaciones previas de Cobble Royale V4.2 (schema 6, commit `7ed2c02`) generaban por defecto `"minigameWagers": {}`. Al actualizar a 1.0.0 (antes de esta corrección), schema 6 solo inyectaba defaults cuando el campo `minigameWagers` estaba completamente ausente; por tanto, un mapa `{}` o parcial quedaba en práctica sin advertencia diagnóstica ni mecanismo guiado de migración.
3. **Degradación silenciosa a práctica en límites incompatibles (Caso K):** Cuando `maximumRoundTotal < 1000`, `defaultMinigameWagersForJson()` omitía `"omaha"` del mapa `minigameWagers`, devolviendo `null` y haciendo que `MinigameSession.fundRound()` iniciara rondas de práctica en lugar de bloquear con un estado explícito de error de configuración.
4. **Degradación silenciosa en `disabledDefaults()` (Caso L):** Si `config/cobbleroyale.json` fallaba al cargarse (por ejemplo por claves inválidas `*_grand`), `CobbleRoyale.readConfig()` recurría a `CasinoConfig.disabledDefaults()`, que anteriormente usaba `minigameWagers = Map.of()` y provocaba `economy_status = "practice"` en mesas V3 en lugar de `disabled` (fail-closed).
5. **Falso positivo en pruebas heredadas:** `GrandFundedValidationGameTest` reescribía `minigameWagers` en disco para inyectar el juego probado; de hecho, en la reproducción inicial en caliente contra un directorio `build/run/gameTest` que conservaba un `config/cobbleroyale.json` histórico con `"minigameWagers": {}`, `GrandFundedValidationGameTest` pasaba sus 12 pruebas parcheadas mientras `fundedMinesShiftDismountForfeitsWithoutCrash` fallaba por leer `null`.

---

## 2. Configuraciones que producían «Práctica» (Reproducción Fase A — 15 fixtures reales)

| Caso | Fixture | Pre-fix (Schema 6) | Post-fix (Schema 7) | `economy_status` en runtime | Reserva / Débito / Crédito |
|---|---|---|---|---|---|
| **A** | Sin archivo (instalación limpia) | 12/12 financiados | `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **B** | Schema 5 sin `minigameWagers` | 12/12 financiados | Migrado → `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **C** | Schema 6 sin `minigameWagers` | 12/12 financiados | Migrado → `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **D** | Schema 6 con `minigameWagers: {}` | **0/12 (práctica silenciosa)** | Preservado → `PRACTICE` + WARN guía | `practice` | No / No / No |
| **E** | Schema 6 con solo 1 ID (`coin_flip`) | **1/12 (11 en práctica silenciosa)** | Preservado → `CUSTOM` + WARN listando 11 IDs | `available` (1) / `practice` (11) | Sí en `coin_flip` / No en 11 |
| **F** | Schema 6 parcial (4/12 IDs) | **4/12 (8 en práctica silenciosa)** | Preservado → `CUSTOM` + WARN listando 8 IDs | `available` (4) / `practice` (8) | Sí en 4 / No en 8 |
| **G** | Schema 6 con los 12 defaults | 12/12 financiados | Migrado → `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **H** | `demoOnlyMode=true` | 0/12 (práctica) | `DEFAULT_FUNDED` + `demoOnlyMode=true` | `practice` | No / No / No |
| **I** | `economyEnabled=false` | 12 wagers, economía apagada | `DEFAULT_FUNDED` + `economyEnabled=false` | `disabled` (fail-closed) | No / No / No (bloqueado) |
| **J** | Límites custom (`250..5000`) sin wagers | 12/12 adaptados (250 / 1000) | Migrado → `DEFAULT_FUNDED` (250 / 1000) | `available` | Sí / Sí / Sí |
| **K** | `maximumRoundTotal=500 < 1000` (Omaha) | **11/12 (Omaha degradado a práctica)** | `DEFAULT_FUNDED` → Omaha `UNCONFIGURED_WAGER` | `config_error` (fail-closed) | No en Omaha (bloqueado) / Sí en 11 |
| **L** | Claves erróneas `*_grand` | Excepción → `disabledDefaults()` (`{}` → **práctica**) | Excepción → `disabledDefaults()` (`DEFAULT_FUNDED`, `eco=false`) | `disabled` (fail-closed) | No / No / No (bloqueado) |
| **M1** | Histórico real `main` (schema 4) | 12/12 financiados | Migrado → `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **M2** | Histórico real `v3.0` (schema 5) | 12/12 financiados | Migrado → `DEFAULT_FUNDED` (12/12) | `available` | Sí / Sí / Sí |
| **M3** | Histórico real `v4.2` (schema 6 `{}`) | **0/12 (práctica silenciosa)** | Preservado → `PRACTICE` + WARN + comando admin | `practice` | No / No / No |

---

## 3. Configuraciones que siguen intencionalmente en práctica

- `demoOnlyMode: true` (práctica explícita global para los 17 juegos).
- `minigameFundingPolicy: "PRACTICE"` (incluidos archivos históricos con `minigameWagers: {}` como Caso D y Caso M3).
- Juegos no listados bajo `minigameFundingPolicy: "CUSTOM"` (Casos E y F), con `WARN` destacado al arranque enumerando los IDs sin financiación.
- Mesas clásicas existentes en mundo con bandera NBT persistente `CasinoBlockEntity.PracticeMode=true` (Caso 5); jamás se limpia automáticamente.

---

## 4. Migraciones realizadas (Schema 7 y herramientas administrativas)

- **`MinigameFundingPolicy`** (`DEFAULT_FUNDED`, `CUSTOM`, `PRACTICE`) introducido en `CasinoConfig` **Schema 7**.
- **`CasinoConfig.resolveMinigameFunding(MinigameId)`** devuelve estado explícito (`FUNDED`, `EXPLICIT_PRACTICE`, `UNCONFIGURED_WAGER`), prohibiendo la degradación silenciosa a práctica en modo `DEFAULT_FUNDED`.
- **Migración automática segura (`schemaVersion < 7` → `7`):**
  - Config sin `minigameWagers` → `DEFAULT_FUNDED` con defaults adaptados (`100 CD` × 11, `1000 CD` Omaha).
  - Config con los 12 IDs equivalentes a defaults → `DEFAULT_FUNDED`.
  - Config con `{}` → `PRACTICE` preservado + `WARN` explícito con comando guiado.
  - Config parcial o custom → `CUSTOM` preservado + `WARN` listando exactamente los IDs sin financiación.
- **Migración administrativa explícita y confirmable (`EconomyConfigMigrator`):**
  - `/casino admin economy migrate-default-wagers inspect` — muestra tabla de cambios por juego y genera token vinculado al actor con TTL de 60 s.
  - `/casino admin economy migrate-default-wagers confirm <token>` — valida permiso admin, actor, expiración y hash SHA-256 en disco; crea backup atómico verificado `cobbleroyale.json.bak-<timestamp>-<id>`; aplica `DEFAULT_FUNDED` sin tocar saldos, journal, mundos ni estadísticas; reversible restaurando el backup + `/casino admin reload`.
- **Auditoría administrativa de solo lectura para los 5 juegos clásicos:**
  - `/casino admin economy tables` — enumera todas las mesas clásicas cargadas (`compact`, `grand_roulette`, `grand_classic`) mediante `ServerBlockEntityEvents.BLOCK_ENTITY_LOAD/UNLOAD`, mostrando dimensión, posición, `GameKind`, `PracticeMode`, estado del proveedor y estado económico efectivo sin mutar estado.
- **HUD fail-closed (`GrandPresentationAdapter` + 3 idiomas `en_us`/`es_es`/`es_mx`):**
  - Nuevo estado explícito `config_error` (`EconomyTone.ERROR`) distinto de `practice` y de todos los fallos del proveedor (`disabled`, `paused`, `storage_failed`, `provider_missing`, `provider_incompatible`).

---

## 5. Configuraciones NO modificadas automáticamente

- `minigameWagers: {}` en configs históricas (Casos D, M3): **no** se activan apuestas automáticamente.
- Mapas parciales/custom (Casos E, F): **no** se rellenan silenciosamente las claves faltantes.
- `economyEnabled: false` y `demoOnlyMode: true`: preservados intactos incluso si el admin ejecuta `migrate-default-wagers`.
- `CasinoBlockEntity.PracticeMode=true` en NBT de mundos existentes: preservado intacto.
- Saldos CobbleDollars, `cobbleroyale-economy.journal`, `playerdata/*.dat`, estadísticas, probabilidades, modelos, texturas, sonidos, arquitectura de Palace/Salon y las 13 plantillas `.nbt` (verificadas con 0 `PracticeMode=true` y 0 IDs `*_grand`).

---

## 6. Matriz real 17/17 (Instalación limpia, perfil aislado Modrinth-like, cero parches a `minigameWagers`)

Perfil desechable `build/qa/disposable_modrinth_profile` arrancado con directorio `config/` vacío. Casinomon Royale 1.0.0 creó naturalmente `config/cobbleroyale.json` (Schema 7, `DEFAULT_FUNDED`, 12/12 wagers). Todos los 17 juegos se ejecutaron con débito real, liquidación real, journal y witness reales (CobbleDollars `2.0.0+Beta-5.1+1.21.1`; paridad completa 17/17 adicionalmente certificada en `CleanInstallDefaultFundingGameTest` tanto en **Beta 5.1** como en **Beta 6.1**):

| # | Juego | Tipo de mesa | Wager (CD) | Estado HUD | Saldo antes | Débito | Saldo tras débito | Resultado | Payout (CD) | Saldo después | Journal Op ID | Witness (`journal:op:ambiguous`) | CobbleDollars | Config | Resultado |
|---:|---|---|---:|---|---:|---:|---:|---|---:|---:|---:|---|---|---|---|
| 1 | `coin_flip` | `coin_flip_grand` (Grand V3) | 100 | `available` | 50,000 | 100 | 49,900 | `miss` | 0 | 49,900 | 1 | `639bc4e1-…:1:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 2 | `hilo` | `hilo_grand` (Grand V3) | 100 | `available` | 49,900 | 100 | 49,800 | `completed` | 100 | 49,900 | 3 | `639bc4e1-…:3:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 3 | `chuck_a_luck` | `chuck_a_luck_grand` (Grand V3) | 100 | `available` | 49,900 | 100 | 49,800 | `matches_0` | 0 | 49,800 | 4 | `639bc4e1-…:4:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 4 | `red_dog` | `red_dog_grand` (Grand V3) | 100 | `available` | 49,800 | 100 | 49,700 | `out_of_spread` | 0 | 49,700 | 5 | `639bc4e1-…:5:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 5 | `fan_tan` | `fan_tan_grand` (Grand V3) | 100 | `available` | 49,700 | 100 | 49,600 | `miss` | 0 | 49,600 | 6 | `639bc4e1-…:6:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 6 | `andar_bahar` | `andar_bahar_grand` (Grand V3) | 100 | `available` | 49,600 | 100 | 49,500 | `bahar` | 0 | 49,500 | 7 | `639bc4e1-…:7:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 7 | `boule` | `boule_grand` (Grand V3) | 100 | `available` | 49,500 | 100 | 49,400 | `completed` | 0 | 49,400 | 8 | `639bc4e1-…:8:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 8 | `stud` | `stud_grand` (Grand V3) | 100 | `available` | 49,400 | 100 | 49,300 | `completed` | 0 | 49,300 | 9 | `639bc4e1-…:9:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 9 | `mines` | `mines_grand` (Grand V3) | 100 | `available` | 49,300 | 100 | 49,200 | `hazard` | 0 | 49,200 | 10 | `639bc4e1-…:10:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 10 | `limbo` | `limbo_grand` (Grand V3) | 100 | `available` | 49,200 | 100 | 49,100 | `hit` | 194 | 49,294 | 12 | `639bc4e1-…:12:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 11 | `crash` | `crash_grand` (Grand V3) | 100 | `available` | 49,294 | 100 | 49,194 | `all_ejected` | 97 | 49,291 | 14 | `639bc4e1-…:14:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 12 | `omaha` | `omaha_grand` (Grand V3) | 1000 | `available` | 49,291 | 1000 | 48,291 | `completed` | 990 | 49,281 | 16 | `639bc4e1-…:16:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 13 | `slots` | `slots` (Compact Classic) | 100 | `available` | 49,281 | 100 | 49,181 | `settled` | 0 | 49,181 | 17 | `639bc4e1-…:17:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 14 | `blackjack` | `blackjack` (Compact Classic) | 100 | `available` | 49,181 | 100 | 49,081 | `settled` | 0 | 49,081 | 18 | `639bc4e1-…:18:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 15 | `european_roulette` | `european_roulette` (Compact Classic) | 100 | `available` | 49,081 | 100 | 48,981 | `settled` | 0 | 48,981 | 19 | `639bc4e1-…:19:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 16 | `american_roulette` | `american_roulette` (Compact Classic) | 100 | `available` | 48,981 | 100 | 48,881 | `settled` | 200 | 49,081 | 21 | `639bc4e1-…:21:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |
| 17 | `poker` | `poker` (Compact Classic) | 100 | `available` | 49,081 | 100 | 48,981 | `settled` | 95 | 49,076 | 23 | `639bc4e1-…:23:false` | `2.0.0+Beta-5.1+1.21.1` | Clean Schema 7 `DEFAULT_FUNDED` | **PASS** |

### Casos adicionales en cliente real aislado (Fase H Casos 2–6 & Fase I)

- **Caso 2 (Schema 5 histórico sin `minigameWagers`):** Migrado a `DEFAULT_FUNDED`, `coin_flip` jugó financiado (`49,076` → `-100` → `+200` → `49,176`, op `25`, **PASS**).
- **Caso 3 (Schema 6 `{}` histórico V4.2):** Preservado como `PRACTICE`, `coin_flip` en práctica (`49,176` → `49,176`, op `25` sin cambios, **PASS**).
- **Caso 4 (Schema 6 parcial):** Preservado como `CUSTOM`: `mines` financiado con 250 CD (`49,176` → `-250` → `+303` → `49,229`, op `27`, **PASS**) y `limbo` en práctica (`49,229` → `49,229`, **PASS**).
- **Caso 5 (Mesa clásica existente con NBT `PracticeMode=true`):** Bandera conservada, HUD mostró `Practice`/`Demo`, `/casino admin economy tables` reportó `PRACTICE_TABLE_FLAG` sin mutar la mesa, saldo intacto (`49,229` → `49,229`, **PASS**).
- **Caso 6 (Salon Royale + Grand Royale Palace + variantes):** `salon_royale` (79 anchors) y `grand_royale_palace` (197 anchors) colocados con éxito; **26/26** mesas clásicas auditadas en `FUNDED_COBBLEDOLLARS` con **0** `PracticeMode=true`; mesas V3 en Salon (`red_dog` @ `128, -59, 35`) y Palace (`coin_flip` @ `230, -59, 30`) verificadas `available` con `100 CD` (**PASS**).

---

## 7. Capturas reales (HUD en cliente Minecraft 1.21.1)

Todas las 24 capturas reales se generaron en `build/qa/default_funding_audit/screenshots/`:
- 17 capturas de instalación limpia (`case1_coin_flip_hud.png` .. `case1_omaha_hud.png`, `case1_classic_slots_hud.png` .. `case1_classic_poker_hud.png`)
- 7 capturas de casos históricos y recintos (`case2_schema5_hud.png`, `case3_schema6_empty_hud.png`, `case4_partial_mines_funded_hud.png`, `case4_partial_limbo_practice_hud.png`, `case5_classic_practice_flag_hud.png`, `case6_salon_v3_hud.png`, `case6_palace_v3_hud.png`)
- Reporte estructurado completo: `build/qa/default_funding_audit/report.json` (`"overall": "PASS"`, `"failures": []`).

---

## 8. Matriz de regresión (Fase J)

| Suite / Verificación | Resultado | Detalle |
|---|---|---|
| JUnit completo (`:test -x runGameTest`) | **528 / 528 PASS** | Incluye `PhaseAConfigReproductionTest`, `EconomyConfigMigratorTest`, `CanonicalEconomicIdsAndNbtAuditTest`, `CasinoConfigTest`, `RealV42MigrationCertificationTest`, `CobbleDollarsCompatibilityTest`, `EconomicHudAndPrivacyTest`, `TranslationParityTest`, `ReleaseMetadataAndVersionTest` contra JAR final, crash recovery y privacidad |
| Fabric GameTests — CobbleDollars `2.0.0+Beta-5.1+1.21.1` (`cqsHXSXe`) | **85 / 85 PASS** | Arranque con directorio `config/` vacío; incluye `CleanInstallDefaultFundingGameTest` (17/17 sin parchear config + auditoría clásica) y `HistoricalUpgradeFundingGameTest` (Casos B–M + migración admin confirmada) |
| Fabric GameTests — CobbleDollars `2.0.0+Beta-6.1+1.21.1` (`NQdxKsW7`) | **85 / 85 PASS** | Arranque con directorio `config/` vacío; paridad idéntica con Beta 5.1 |
| Cliente aislado Modrinth-like (`DefaultFundingAuditQa`) | **17 / 17 PASS + Casos 2–6 PASS** | `overall=PASS`, `failures=0`, 24 capturas reales |
| `verifyReleaseJar` | **PASS** | `casinomon-royale-1.0.0.jar` — SHA-256 `b7fd53f55f2f08bb930ca2689cf4a432337ad0eae0cbe65b682eeaa42bde1841` |
| Búsqueda previa al build (`Free points`, `practice`, `PracticeMode`, `minigameWagers`, `economy_mode`, `economy_status`) | **PASS** | Cero restos de `Free points`/`free-points` en `src/main` y `src/client`; todos los usos verificados |
