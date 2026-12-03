# Independent QA & Art Critique Record — Cobble Royale Grand V3.2

Evaluado de forma independiente por **Agent E (Independent QA & Art Critic)** en modo solo lectura directamente sobre los PNG renderizados en `03_models/`, `04_materials/`, `09_before_after/` y `11_final_gallery/`, cruzados contra `.bbmodel`, manifiestos y JSON horneados.

- **Ronda 1 (pre-remediación)**: **7.4 / 10 — `NEEDS_POLISH`** (detectó flotantes mecánicos en `coin_flip`, `chuck_a_luck`, `royale_automaton_grand`, `royale_chandelier`, `limbo`, `stud`/`andar_bahar`; Z-fighting en `royale_vitrine`; frentes de cajón sobresalientes `1.10 vx` en `blackjack`/`andar_bahar`/`hilo`; carretes de `slots` y cartas verticales de `red_dog`/`hilo` en blanco; numeración de ruletas y `boule` invertida 180° desde asientos; UVs de cubos en `materials_v3.2.png` y tipografía comprimida en carteles `CLASSICS`/`MECHANISMS`).
- **Ronda 2 (post-remediación P0/P1/P2)**: **8.6 / 10 — `PASS`**
  - **0 casos de Z-fighting coplanar** en los 31 ensamblajes horneados.
  - **0 defectos estructurales flotantes** en todos los modelos héroe.
  - **Puntuaciones por eje**: Silueta y proporciones `8.6`, Lectura a distancia y coherencia MC/Cobblemon `8.5`, Materiales y texturas `8.3`, Ausencia de defectos geométricos `9.0`, Diferenciación entre hermanos `8.6`, Cohesión de colección `8.8`.
  - **Todos los modelos evaluados**: `crash (8.6)`, `slots (8.6)`, `royale_reception (8.5)`, `coin_flip (8.5)`, `royale_automaton_grand (8.5)`, `royale_chandelier (8.5)`, `european_roulette (8.5)`, `omaha (8.4)`, `chuck_a_luck (8.4)`, `andar_bahar (8.4)`, `american_roulette (8.4)`, `royale_vitrine (8.3)`, `blackjack (8.3)`, `stud (8.3)`, `poker (8.2)`, `limbo (8.2)`, `hilo (8.2)`, `red_dog (8.2)`, `royale_screen (8.2)`, `mines (8.1)`, `boule (8.1)`, `royale_settee (8.1)`, `fan_tan (8.0)`, `royale_column (8.0)`, `royale_floor_lamp (8.0)`, `royale_carpet (7.8)`, `royale_sign_* (7.7–8.4)`, `royale_table_perch (7.6)`.
  - **Higiene final ejecutada**: eliminados 2 JSON huérfanos antiguos en `models/block/grand_v3/limbo_grand/motion/pointer/` y regenerada `05_animation/poses_v3.2.png` con el puntero luminoso de `limbo` visible.
