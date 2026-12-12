# Distribución Interior — Salon Royale (`48 × 23 × 56`)

> Documento histórico de la expansión interior. La [reconstrucción de los edificios](VENUE_RECONSTRUCTION.md) documenta las plantillas activas y la validación de esta rama.

**Rama:** `design/v1.0.0-interior-expansion`  
**Dimensiones exteriores:** `48 × 23 × 56` (intactas, 0 voladizos fuera de `y=0`, fachada, cúpula acristalada y fuente Poké Ball central intactas)  
**Segmentos NBT:** 4 (`segment_0_0.nbt` .. `segment_1_1.nbt`, `DataVersion 3955`)  
**Bloques totales:** `10.377`  
**Anclajes totales:** **`136`** (`15` mesas de juego cubriendo `8/8` juegos + `121` anclajes de mobiliario: `61` reutilizados de `14/14` originales + `60` nuevos cubriendo `24/30` piezas curadas para escala boutique)  
**Celdas transitables verificadas (BFS):** `1.760`  
**Garantías geométricas (Fase I + Fase M):** `0` voladizos exteriores, `0` decoraciones murales sobre cristal o aire, `100%` mesas y asientos alcanzables por BFS.

---

## Filosofía Boutique (Íntimo y Proporcionado)

Salon Royale conserva deliberadamente una atmósfera más recogida, cálida y despejada que el Palace, evitando aglomeraciones y seleccionando piezas compactas (`1×1` y `2×1`) que visten muros, rincones y zonas sociales manteniendo pasillos de `2–4` bloques:

1. **Recepción y Entrada (`x=3..28, z=8..16`):**
   - Mostrador `royale_reception` complementado con `royale_zone_directory`, `royale_lectern_welcome`, `royale_grand_clock`, `2× royale_velvet_stanchion` flanqueando la alfombra carmesí central, `royale_blossom_tree` y `royale_grand_chandelier` en el eje de llegada.
2. **Sala de Espera Este (`x=29..44, z=8..16`):**
   - Dos sofás enfrentados en torno a `royale_coffee_table`, flanqueados por `2× royale_lounge_armchair`, `royale_vitrine`, `royale_medal_display`, `royale_trophy_vitrine`, `royale_blossom_tree`, tapices y apliques murales.
3. **Plaza Central (`x=16..31, z=17..37`):**
   - Fuente Poké Ball central y cúpula **intactas**. Las 4 columnas se realzan con las 4 esculturas elementales cardinales (`flame`, `tide`, `nature`, `astral`) y un banco bajo `royale_ottoman_bench` en el borde sur que no corta la línea de visión.
4. **Salón de Cartas Oeste (`x=3..15, z=17..42`):**
   - Las 4 mesas de cartas intactas, enriquecidas con `royale_planter_divider`, `royale_trophy_shelf`, `2× royale_lounge_armchair` de descanso lateral y apliques/tapices en pared oeste y tabique sur.
5. **Galería de Slots y Bahía Especial Este (`x=32..44, z=17..42`):**
   - 8 slots + Coin Flip + Mines intactos, enmarcados por `2× royale_elemental_lamp`, `royale_ottoman_bench` en pasillo interior, `royale_trophy_vitrine` y decoración mural superior.
6. **Bar en Herradura y Salón Bistró (`x=16..31, z=38..52`):**
   - Contrabarra simétrica pulida en Fase M: `royale_trophy_vitrine` centrada (`x=24`) flanqueada por `4× royale_bar_backbar` iluminados (`2` oeste + `2` este, sin librerías vanilla), `2× royale_bistro_table` con lámpara central, `2× royale_bar_high_table`, `2× royale_blossom_tree` y `royale_grand_chandelier`.
7. **Salón VIP de Ruleta Europea (`x=33..44, z=44..52`):**
   - Arco VIP enmarcado con `2× royale_vip_standard`, `royale_medal_display`, `royale_grand_chandelier`, sofá y decoración mural.

**Nota de seguridad de mundos existentes (Fase H):** Las 4 plantillas NBT actualizadas se aplican únicamente a nuevas colocaciones y generaciones; ningún Salon Royale ya construido en mundos previos se modifica automáticamente.
