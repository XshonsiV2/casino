# Pruebas y Verificación — Merchant Expansion V4 (`PRUEBAS.md`)

- **Rama:** `engineering/v1.0.0-merchant-completion` (desde `9f0f13d6658291c72b92975ae0396d4e33cfd964`)
- **Toolchain:** Java 21 (`/usr/lib/jvm/java-21-openjdk`), Minecraft `1.21.1`, Fabric Loader `0.20.1`, Fabric API `0.116.18+1.21.1`, Cobblemon `1.8.4+1.21.1`
- **JAR de pruebas separado:** `/home/xshonsi/Proyectos/Minecraft/Cobble-Royale/dist/testing/casinomon-royale-1.0.0-merchant-completion-v4-test.jar`
- **SHA-256:** `0c2df2ed21549d7b10f578a03c3d6b5d34051261d94510319dbb9a9ed745f2fa` (`0` clases de test/QA/JUnit)

---

## 1. Regresión Automatizada (Sin Modificar Pruebas Existentes)

| Suite | Perfil / Mods | Resultado | Detalle |
|---|---|---|---:|
| JUnit (`./gradlew test`) | Base | **PASS** | **541 / 541** (`540` existentes + `CasinoJournalTest` de consulta/compactación de pago comercial) |
| GameTests (`runGameTest`) | CobbleDollars Beta 5.1 sin opcionales | **PASS** | **93 / 93** (`91` existentes + `merchant_completion_resolves_replacements_and_optional_items` + `merchant_completion_validates_268_and_uses_native_pc`) |
| GameTests (`runGameTest -PmerchantQaOptional`) | CobbleDollars Beta 5.1 + `tmcraft 1.4.19+1.8.4` + `cobblecuisine 2.2.0-alpha1` | **PASS** | **93 / 93** (las 14 MT y 23 comidas pasan a activas cuando las dependencias están presentes) |
| GameTests (`runGameTest -Pcobbledollars_release=NQdxKsW7`) | CobbleDollars Beta 6.1 | **PASS** | **93 / 93** (`34.88 s`) |
| Integridad de artefacto (`verifyReleaseJar`) | Release JAR limpio | **PASS** | `0` clases prohibidas (`Test`, `QaClient`, `DedicatedMerchantQa`, `gametest`, `junit`); incluye `provider_price_replacements.json` |

---

## 2. Sesión Real Multijugador con Dos Clientes Gráficos Simultáneos

Servidor dedicado real (`127.0.0.1:25576`) con `cdPurchasesEnabled=true`, `pokemonRewardsEnabled=false`, `itemForItemTradesEnabled=true` y dos clientes gráficos simultáneos (`MerchantQA_A` en `960×540` escala 2 y `MerchantQA_B` en `1280×720` escala 3):

- **Estado inicial:** Ambos jugadores con `10.000 CD`, `0` Poké Balls, stock del Chip Dealer en `16/16` (`2.000 CD` cada Poké Ball).
- **Compra simultánea al mismo comerciante:**
  - `MerchantQA_A`: `10.000 -> 8.000 CD`, `0 -> 1` Poké Ball, stock visible `14/16`.
  - `MerchantQA_B`: `10.000 -> 8.000 CD`, `0 -> 1` Poké Ball, stock visible `14/16`.
- **Replay de paquetes (`replay.txt` / `replay.png`):** Reenvío del paquete `PurchaseRequestPayload` con token consumido rechazado por el servidor; saldos (`8.000 CD`), inventarios (`1` Poké Ball) y stock (`14/16`) intactos.
- **Evidencias:** `screenshots/multiplayer/merchant_{a,b}_{before,confirm,after,replay}.{png,txt}`, `screenshots/multiplayer/gui_es_compact.png`, `screenshots/multiplayer/merchant_b_r2_observe_es.png`.

---

## 3. Pruebas Reales de Interrupción `SIGKILL` (`kill -9`) en Servidor Dedicado

Todas las caídas se ejecutaron con `kill -9` sobre el proceso real `KnotServer` detenido en puntos exactos vía JDWP (`127.0.0.1:5006`), verificando `playerdata/<uuid>.dat`, `cobbleroyale-economy.journal` y `operations.ndjson` antes y después del reinicio y reconexión real de `MerchantQA_A`:

| Escenario `SIGKILL` | Punto de Corte | Estado Antes de Reiniciar | Estado Tras Reinicio + Reconexión | Evidencia |
|---|---|---|---|---|
| **#1 Pre-commit (`c957dc44-...`)** | Tras `CasinoEconomy.reserve()` (`8000 -> 6000 CD`) y **antes** de `CasinoJournal.commitResult()` | `cobbledollars: 6000`, `poke_balls: 1`, orden en `ITEM_PAYMENT_PENDING` | Journal reembolsa automáticamente (`6000 -> 8000 CD`), `poke_balls: 1`, orden `CANCELLED` (`CasinoJournal payment: REFUNDED`) | `crash_evidence/01-precommit-before.json` -> `01-precommit-after.json` |
| **#2 Post-checkpoint (`a47f13a0-...`)** | Tras `commitResult()` y tras guardar objeto + recibo en `playerdata`, **antes** de marcar `COMPLETED` en `operations.ndjson` | `cobbledollars: 6000`, `poke_balls: 2`, `receipt: a47f13a0-...`, orden en `ITEM_DELIVERY_PENDING` | Al reconectar, detecta recibo durable, **0 duplicación** (`poke_balls: 2`), **0 doble débito** (`6000 CD`), orden `COMPLETED` | `crash_evidence/02-delivery-before.json` -> `02-delivery-after.json` |
| **#3 Pre-delivery (`e1d830a8-...`)** | Tras `commitResult()` (`6000 -> 4000 CD`) y **en la entrada** de `MerchantItemDelivery.deliver()` (antes de mutar inventario/recibo) | `cobbledollars: 4000`, `poke_balls: 2`, `receipt: a47f13a0-...` (anterior), orden en `ITEM_DELIVERY_PENDING` | Al reconectar, entrega automáticamente la Poké Ball pagada (`poke_balls: 3`), **0 doble débito** (`4000 CD`), guarda nuevo `receipt: e1d830a8-...`, orden `COMPLETED` | `crash_evidence/03-predelivery-before.json` -> `03-predelivery-after.json` |

---

## 4. Recompensas Pokémon (268 Válidos + 2 Excluidos) y Vista Previa 3D

- **Validación en vivo contra Cobblemon 1.8.4 (`merchant_completion_validates_268_and_uses_native_pc`):** Exactamente **268** filas aceptadas y **2** excluidas (`alolan_pikachu`, `netherite_gholdengo`).
- **Entrega nativa Party (6 ranuras) -> PC nativo + reintento idempotente:** Verificado en GameTest (`ALREADY_PRESENT` con el mismo UUID persistente).
- **Vista previa 3D Cobblemon en `RoyaleMerchantScreen`:** Verificada en `screenshots/v4_ui/ui_mr_lucky_pokemon_preview.png` usando `PokemonGuiUtilsKt.drawProfilePokemon`.
