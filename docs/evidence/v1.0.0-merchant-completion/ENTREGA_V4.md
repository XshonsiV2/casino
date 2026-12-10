# Casinomon Royale — Merchant Expansion V4 — Informe de Entrega (`ENTREGA_V4.md`)

- **Rama aislada:** `engineering/v1.0.0-merchant-completion` (base `9f0f13d6658291c72b92975ae0396d4e33cfd964`)
- **JAR de pruebas separado:** `/home/xshonsi/Proyectos/Minecraft/Cobble-Royale/dist/testing/casinomon-royale-1.0.0-merchant-completion-v4-test.jar`
- **SHA-256 del JAR:** `0c2df2ed21549d7b10f578a03c3d6b5d34051261d94510319dbb9a9ed745f2fa`
- **Alcance congelado preservado:** `0` cambios a los 17 motores, RTP/probabilidades, Daily Quest, mobiliario aprobado, plantillas Palace/Salon, worldgen ni `dist/v1.0.0/`.
- **Cambio acotado autorizado por el usuario en economía/journal:** Añadido `CasinoEconomy.merchantPayment(...)`, `CasinoJournal.merchantPayment(...)` (consulta durable por ID compatible con compactación, sin alterar estadísticas de apuestas) y `MerchantItemReceiptMixin` + `MerchantItemDelivery` (recibo persistente compartido en `playerdata/<uuid>.dat` con fsync).

---

## Estado Funcional Real y Bloqueos Restantes (Sin Declarar Completitud Falsa)

De acuerdo con la regla de entrega V4 (*"No declares terminada la expansión comercial si las compras con CobbleDollars y las recompensas Pokémon siguen desactivadas. Identifica expresamente cualquier bloqueo restante"*), el estado real es:

1. **Compras de objetos con CobbleDollars (`CD_FOR_ITEM`) — IMPLEMENTADAS Y VERIFICADAS CON 3 `SIGKILL` REALES (OPT-IN EN CONFIG):**
   - Los 8 comerciantes tienen funciones diferenciadas (`20` sustituciones con precios exactos de la tienda estándar de CobbleDollars Beta 5.1/6.1 + `69` ofertas compatibles + `6` trueques 1-vía = `95` ofertas activables con dependencias, `36` filas propietarias sin equivalente archivadas y `3` sorteos deshabilitados en referencia fuera de UI).
   - El protocolo de recuperación de 2 fases (pago en `CasinoJournal` + entrega con recibo en `playerdata` + reanudación automática) superó las **3 ventanas de caída `SIGKILL`** y la compra simultánea con **2 clientes gráficos reales**.
   - **Nota explícita de configuración:** `cdPurchasesEnabled` sigue en `false` en `MerchantConfig.defaults()` únicamente para no modificar las pruebas V3 existentes (`MerchantExpansionUnitTest:143`, `MerchantExpansionGameTest:126`), tal como exige la regla *"No modificar pruebas existentes para forzar resultados positivos"*. Un servidor activa compras reales de objetos poniendo `"cdPurchasesEnabled": true` en `config/cobbleroyale_merchants.json` una vez aprobado `BALANCE.md`.

2. **Recompensas Pokémon (`GACHA_POKEMON`) — BLOQUEADAS INTENCIONALMENTE POR DOS MOTIVOS DOCUMENTADOS:**
   - **Bloqueo técnico de durabilidad (`RECUPERACION.md`):** En Cobblemon `1.8.4`, `FileBackedPokemonStoreFactory.save` encola escrituras asíncronas sin acuse durable síncrono, y una criatura entregada puede moverse, intercambiarse o liberarse antes de una caída, impidiendo garantizar recuperación exactamente-una-vez tras `SIGKILL` sin un escritor con checkpoint verificable en Cobblemon.
   - **Bloqueo de balance (`BALANCE.md`):** Los precios propuestos para los 3 sorteos visibles (`Común 5.000 CD`, `Poco común 50.000 CD`, `Raro 500.000 CD`) aún requieren aprobación explícita del propietario.
   - Por ello, aunque los **268** Pokémon válidos, la exclusión de `alolan_pikachu` y `netherite_gholdengo`, la entrega nativa Party/PC y la **vista previa 3D de Cobblemon** en `RoyaleMerchantScreen` están implementados y probados, la compra de sorteos Pokémon permanece en `LOCKED_GATE_POKEMON` (`pokemonRewardsEnabled=false`).

---

## Artefactos de Evidencia en `docs/evidence/v1.0.0-merchant-completion/`

- `BALANCE.md`, `matriz-comerciantes.csv` (137 filas), `matriz-pokemon.csv` (270 filas: 268 válidas + 2 excluidas)
- `RECUPERACION.md`, `PRUEBAS.md`, `ENTREGA_V4.md`, `SHA256SUMS.txt`
- `crash_evidence/01-precommit-{before,after}.json`, `02-delivery-{before,after}.json`, `03-predelivery-{before,after}.json`
- `screenshots/multiplayer/` (2 clientes simultáneos `before/confirm/after/replay`, `gui_es_compact.png`, post-SIGKILL)
- `screenshots/v4_ui/` (`ui_mr_lucky_pokemon_preview.png` con render 3D Cobblemon, `ui_battle_gear_active.png`, `ui_prize_dealer_active.png`, `ui_tm_instructor_missing_dep.png`)
