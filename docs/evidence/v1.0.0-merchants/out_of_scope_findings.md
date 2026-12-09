# Hallazgos Fuera de Alcance (`out_of_scope_findings.md`)

Elementos observados en código congelado o dependencias durante la auditoría F0–F9 que **no se modificaron** conforme a la Sección 1 (Alcance Congelado):

1. **`CasinoEconomy` no expone consulta pública de estado durable por `roundId` tras reinicio:** Al estar congelado `CasinoEconomy.java`, el módulo de comerciantes no añade métodos a `CasinoEconomy` ni `CasinoJournal`; en su lugar congela operaciones en `ECONOMY_PREPARED` tras crash como `AMBIGUOUS_DEBIT -> MANUAL_REVIEW_REQUIRED` y mantiene `cdPurchasesEnabled=false` por defecto.
2. **Warnings de `makeMockServerPlayerInLevel()` deprecado en GameTests preexistentes:** Presente en 4 clases de `src/gametest/` anteriores; documentado sin alterar tests congelados.
3. **Incompatibilidad Loom `1.13.6` vs Sodium `0.8.13` / Iris `1.8.14-beta.1` del perfil COBBLEVERSE:** Ya documentado en la expansión interior; se mantiene intacto `build.gradle` (`fabric-loom 1.13.6`).
4. **Ausencia de binarios originales de `Casinomon_Royale_Comerciantes_Concept_Pack_v1.zip`:** El ZIP proporcionado (`Casinomon_Royale_Merchants_V3_Reconstruido.zip`) no incluye las 6 láminas PNG ni los prototipos previos; todo el arte entregado en esta rama es creación original en la paleta Royale siguiendo fielmente la descripción de diseño documentada en `INFORME_AUDITORIA_ARTISTICA.md` y `PROMPT_CODEX_V3.md`.
