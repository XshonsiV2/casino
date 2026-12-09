# Procedencia Artística (`provenance.md`) — Merchant Expansion V3

**Proyecto:** Casinomon Royale (`cobbleroyale`, v1.0.0)  
**Rama:** `design/v1.0.0-merchant-expansion`  
**Fecha:** 2026-12-09  

## Declaración de Originalidad y No Derivación

1. **Cero activos derivados de Casino Rocket:** Ningún píxel, textura PNG, modelo JSON, archivo `.bbmodel`, clase Java ni archivo de datos de `casinorocket-1.0.0.jar` (`c54e6fef...`) fue copiado, modificado o reutilizado. `casinorocket-1.0.0.jar` fue consultado **exclusivamente mediante inspección estática de bytecode (`javap`)** como referente funcional de categorías, roles y catálogo de datos.
2. **Ocho overlays de profesión `64×64` (`F1–F2`):**
   - **Herramienta:** `tools/generate_merchant_skins_f1_f2.py` (Python 3 + Pillow) sobre mapa UV derivado directamente de `net.minecraft.client.model.VillagerModel.createBodyModel()` de Minecraft 1.21.1 (`officialMojangMappings`).
   - **Rutas generadas:** `src/main/resources/assets/cobbleroyale/textures/entity/{villager,zombie_villager}/profession/royale_*.png` + `.png.mcmeta` (`{"villager":{"hat":"full"}}`), más copias fuente en `docs/evidence/v1.0.0-merchants/sources/skins/`.
   - **Validación automática:** 8/8 PNG `64×64 RGBA`, `0` píxeles fuera de regiones UV válidas, `0` oclusión de rostro/nariz, legibilidad verificada a `32 px` sobre biomas `plains`, `desert`, `jungle` y `snow`.
3. **Ocho bloques de la familia `Royale Trade Atelier` (`F3–F4`):**
   - **Herramienta:** `tools/generate_atelier_f3_f4.py` (Python 3 + Pillow + exportador nativo `.bbmodel` v4.10 y modelos Minecraft 1.21.1 JSON).
   - **Geometría original `1×1`:** Mostrador de madera oscura, zócalo de mármol marfil, molduras de latón/oro envejecido, libro de registro abierto, bandeja ornamental específica de cada profesión y lámpara de latón cálida (sin `BlockEntity`, `lightLevel` moderado `10`), con 8 variantes de acento cromático y emblema propio.
   - **Fuentes editables:** `docs/evidence/v1.0.0-merchants/sources/atelier/royale_trade_atelier_*.bbmodel` y `art/grand_v3/blockbench/royale_trade_atelier_*.bbmodel`.
4. **Transparencia sobre el paquete conceptual previo:** Los binarios de `Casinomon_Royale_Comerciantes_Concept_Pack_v1.zip` (`6d2c0db2...`) no estaban adjuntos en el ZIP reconstruido (`Casinomon_Royale_Merchants_V3_Reconstruido.zip`); los diseños se elaboraron originalmente siguiendo íntegramente la dirección artística, paleta y requisitos descritos en `INFORME_AUDITORIA_ARTISTICA.md` y `PROMPT_CODEX_V3.md`.
