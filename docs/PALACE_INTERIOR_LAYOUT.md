# Distribución Interior — Grand Royale Palace (`96 × 28 × 96`)

> Documento histórico de la expansión interior. La [reconstrucción de los edificios](VENUE_RECONSTRUCTION.md) documenta las plantillas activas y la validación de esta rama.

**Rama:** `design/v1.0.0-interior-expansion`  
**Dimensiones exteriores:** `96 × 28 × 96` (intactas, 0 voladizos fuera de `y=0`, fachada, cúpula acristalada y fuente Poké Ball central intactas)  
**Segmentos NBT:** 9 (`segment_0_0.nbt` .. `segment_2_2.nbt`, `DataVersion 3955`)  
**Bloques totales:** `35.254`  
**Anclajes totales:** **`372`** (`28` mesas de juego cubriendo `17/17` juegos + `344` anclajes de mobiliario: `153` reutilizados de `14/14` originales + `191` nuevos cubriendo `30/30` piezas de expansión)  
**Celdas transitables verificadas (BFS):** `6.692`  
**Garantías geométricas (Fase I + Fase M):** `0` voladizos exteriores, `0` decoraciones murales sobre cristal o aire, `100%` mesas y asientos alcanzables por BFS, perímetros de mesas especiales preservados (`19/20`, `17/20`, `22/26`, `25/26`).

---

## Composición por Zonas

1. **Entrada y Recepción (`x=32..63, z=10..24`):**
   - Mostrador unificado (`2× royale_reception` + `casino_counter`) flanqueado por 8 postes adyacentes con cuerda de terciopelo continua (`royale_velvet_stanchion` en `x=37..40` y `x=56..59`, pulido en Fase M para continuidad real de cuerdas), 2 directorios iluminados de zonas (`royale_zone_directory`), 2 atriles de bienvenida (`royale_lectern_welcome`), 2 relojes monumentales (`royale_grand_clock`), 2 bancos tapizados (`royale_ottoman_bench`), 2 estandartes de pie (`royale_vip_standard`), 2 árboles de cerezo interior (`royale_blossom_tree`) y una gran araña de cristal (`royale_grand_chandelier`).
2. **Salas de Espera Oeste y Este (`x=5..30` y `x=65..90`, `z=10..24`):**
   - Conjuntos lounge simétricos: `2× royale_settee`, `royale_coffee_table`, `2× royale_lounge_armchair`, `royale_bistro_table` con 4 sillas de terciopelo, `royale_accent_fountain` ornamental, `royale_vitrine`, `royale_trophy_shelf`, `royale_medal_display`, esculturas elementales pareadas (Llama + Marea al Oeste; Astral + Naturaleza al Este), `royale_blossom_tree` en esquinas, `royale_grand_chandelier` y apliques/tapices en todos los entrepaños.
3. **Plaza Central (`x=32..63, z=25..57`):**
   - Fuente Poké Ball 3D y cúpula octogonal **intactas**. Periferia enriquecida con `4× royale_planter_bench`, `4` esculturas elementales cardinales, `4× royale_elemental_lamp` y `4× royale_grand_chandelier`, preservando íntegros los ejes cardinales de 5 bloques de ancho.
4. **Ala Oeste — Juegos Rápidos (`z=26..42`), Cartas (`z=44..60`) y VIP Póker (`z=62..78`):**
   - Todas las mesas en sus coordenadas exactas.
   - **VIP Póker** elevado a santuario privado con `royale_vip_booth` + `royale_vip_table`, `royale_crown_monument`, `royale_trophy_shelf`, `royale_medal_display`, `royale_grand_clock`, `2× royale_vip_standard`, `royale_lectern_welcome`, `royale_trophy_vitrine` y `2× royale_grand_chandelier`.
5. **Ala Este — Galería de Slots (`z=26..42`), Especiales (`z=44..60`) y VIP Ruletas (`z=62..78`):**
   - Los 12 slots, Mines, Crash (perímetro 360° `25/26`), Limbo, Ruleta Europea y Ruleta Americana permanecen en sus coordenadas certificadas.
   - **VIP Ruletas** espeja el prestigio de Póker con banqueta semicircular VIP, mesa de conversación VIP, monumento de la corona, estantería de trofeos, medallas, reloj monumental, estandartes y 2 grandes arañas de cristal.
6. **Gran Bar y Salón Social (`x=32..63, z=58..78`):**
   - Contrabarra simétrica pulida en Fase M: `royale_trophy_vitrine` centrada justo detrás del barman (`x=48`) flanqueada simétricamente por `6× royale_bar_backbar` (`3` al oeste + `3` al este, sin librerías vanilla), `4× royale_bistro_table`, `4× royale_bar_high_table`, `2× royale_loveseat`, `2× royale_settee`, `2× royale_planter_divider`, `royale_blossom_tree` y `royale_grand_chandelier`.
7. **Espina Trasera y Bóveda VIP (`z=80..90`):**
   - Bóveda VIP equipada con `royale_vip_booth`, `royale_crown_monument`, `2× royale_trophy_vitrine`, tapices y apliques validados exclusivamente sobre muros sólidos opacos (`0` anclajes sobre ventanas); oficina administrativa con `2× royale_trophy_shelf`, `royale_grand_clock` y `royale_medal_display`; sala de personal con `2× royale_bistro_table`; pasillo de servicio iluminado con `5× royale_wall_sconce`.

**Nota de seguridad de mundos existentes (Fase H):** Las 9 plantillas NBT actualizadas se aplican únicamente a nuevas colocaciones (`/casino structure place`) y nuevas generaciones de mundo. No se sobrescriben ni modifican edificios ya generados en mundos existentes.
