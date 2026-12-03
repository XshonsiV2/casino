# COBBLE ROYALE GRAND V3.2 — DIRECCIÓN ARTÍSTICA, FAMILIAS Y ASSET BRIEFS (GATE 0 & GATE 1)

> **Estado**: Contrato de dirección artística V3.2 para la colección de 31 ensamblajes Grand (17 juegos + 14 piezas de mobiliario/arquitectura).  
> **Restricción de compatibilidad**: Todo rediseño 3D conserva exactamente `block_id`, `item_id`, `root_part`, `root_xyz`, `width_depth_height`, conjunto de celdas (`parts`), colisiones base, `seats`, `anchors_xyz_voxels`, `rotation` y pivotes/canales de `motion` para garantizar compatibilidad total con mundos guardados y las 13 plantillas NBT activas (`grand_royale_palace` y `salon_royale`).

---

## 1. Identidad Artística Global: GRAND ROYALE — ART DÉCO INDUSTRIAL DE LUJO

- **Lenguaje formal**: Volúmenes escalonados (*stepped setbacks*), molduras biseladas, estriado vertical metálico (*reeding/fluting*), remates radiales (*sunburst*), zócalos oscuros de anclaje al suelo, bastidores metálicos remachados en instrumentos y carpintería empanelada con doble relieve.
- **Compatibilidad voxel (Minecraft 1.21.1 + Cobblemon)**: Densidad texel 16×16 por bloque en materiales arquitectónicos, lectura limpia desde 3–12 bloques sin ruido de alta frecuencia, contraste claro entre base estructural, superficie jugable y mecanismo móvil.
- **Principio anti-cajas**: Se eliminan losas planas sin remate, laterales monolíticos sin moldura, bases con bloques inferiores flotantes expuestos y siluetas duplicadas entre mesas hermanas.

### Paleta Calibrada V3.2 (para iluminación real de Minecraft + estudio Blender)

| Rol | Material | Hex V3.2 | Acabado / Textura 16×16 |
|---|---|---|---|
| Base estructural oscura | `ebony` | `#1C1A20` | Madera ebonizada con veta sutil vertical |
| Nogal profundo | `walnut` | `#4A2E23` | Veta continua suave (sin rayas cebra) |
| Nogal corte / bisel | `walnut_end` | `#66432F` | Anillos finos calibrados sin alto contraste |
| Nogal cálido / detalle | `amberwood` | `#8A5B3A` | Flautas y acentos de carpintería |
| Latón envejecido | `brass_dark` | `#7E5C34` | Cepillado satinado oscuro + micro-pátina |
| Latón pulido | `brass` | `#BA9355` | Brillo direccional limpio sin bandas duras |
| Oro Art Déco | `gold` | `#DFBE77` | Filigranas, coronas y marcos de foco |
| Cobre aeroespacial | `copper` | `#B26E4D` | Cepillado cálido con pátina controlada |
| Níquel / acero pulido | `nickel` | `#A4AEAC` | Cojinetes, ejes, collarines mecánicos |
| Mármol claro | `marble` | `#CFC7B9` | Vetas orgánicas suaves (sin rayas diagonales repetitivas) |
| Pórfido imperial | `porphyry` | `#5E3F4C` | Piedra noble burdeos-grisácea veteada |
| Obsidiana pulida | `obsidian` | `#181E25` | Pozos, zócalos de instrumento y pantallas |
| Terciopelo esmeralda | `felt` | `#1B5443` | Tejido fino con siesta suave (sin bandas) |
| Terciopelo petróleo | `lake` | `#1E4654` | Mesas astrales e imperiales |
| Terciopelo burdeos | `burgundy` | `#712B42` | Tapicería, carpas y mesas reales |
| Terciopelo carmesí oscuro | `oxblood` | `#4A1F31` | Cojines, descansabrazos acolchados |
| Jade / Esmeralda | `jade` | `#2F7F6C` | Bóveda Mines, Cámara Fan-Tan, casilla 0 |
| Lapislázuli | `lapis` | `#2C627C` | Globos astrales y acristalamiento de mirillas |
| Rubí | `ruby` | `#A33140` | Aletas cohete, casillas rojas, botones |
| Marfil / Porcelana | `ivory` | `#E6DAB8` | Fuselaje, dados, carretes, bola, tarjetas |
| Luminarias (`shade:false`) | `amber` / `mint` / `opal` | `#FFD08A` / `#9CE0BA` / `#F5E5C2` | Difusor esmerilado con halo suave y marco cálido |
| Cristal biselado | `glass` | `#88B8B8` | Reflejo diagonal limpio + borde fino en marco |

---

## 2. Sistema de Identidad por 6 Familias Visuales (§09)

1. **Royal Classics** (`slots`, `blackjack`, `poker`, `european_roulette`, `american_roulette`): Nogal tallado, terciopelo esmeralda/petróleo, latón/oro y mármol.
2. **Mechanical Instruments** (`coin_flip`, `chuck_a_luck`, `boule`): Acero/ébano oscuro, latón y cobre, cojinetes/engranajes visibles, coronas arquitectónicas escalonadas.
3. **Royal Card Chambers** (`hilo`, `red_dog`, `andar_bahar`, `fan_tan`, `stud`, `omaha`): Seis siluetas completamente distintas (duelo gemelo con atriles, sabueso escalonado, pórticos dobles Andar/Bahar, biombo calado y cuenco de jade, tribunal en herradura, mesa imperial con torres de servicio laterales).
4. **Astral Engineering** (`limbo`, `crash`): Azul petróleo, cobre y latón, anillos armilares, torre de lanzamiento reticulada con grúa y consola de telemetría graduada.
5. **Emerald Vault** (`mines`): Piedra oscura/obsidiana, jade/esmeralda, pórtico acorazado con arcos Art Déco y 25 compuertas articuladas con cerrojo y bisagra.
6. **Palace Furnishings** (14 piezas `royale_*`): Mobiliario palaciego coherente (abanicos radiales, molduras escalonadas, estriado metálico) sin repetir geometría.

---

## 3. Gate 0 — Asset Briefs de Héroes y Prioridades V3.2

| Asset (ID) | Familia | Dim. (X×Z×Y) | Grupos animados | Defectos observados en V3.1 | Mejoras objetivo V3.2 | Presupuesto máx. cuboids |
|---|---|---|---|---|---|---|
| `crash` | Astral Engineering | 7×4×5 | `rocket` (1) | Remate superior de torre plano; cohete rechoncho; brazo umbilical simple; consola oscura sin relieve; tablero de telemetría escaso. | Corona Art Déco con baliza y grúa superior en torre; cohete estilizado con 4 aletas delta (X y Z), tobera acampanada, rejilla de escape en plataforma, anillo de remaches y mirilla con marco; brazo umbilical articulado con conductos; consola con diales/palancas y visera; tablero graduado con barras luminosas. | ≤ 1,600 |
| `slots` | Royal Classics | 2×2×3 | `reel_1..3`, `lever` (4) | Laterales y espalda planos de nogal liso; remate superior rectangular; carcasa de palanca simple. | Laterales con artesonado empanelado + pilastras de latón; corona superior escalonada con cresta Art Déco; caja de palanca esculpida con rosetón; tolva de monedas biselada; carretes con biseles nítidos. | ≤ 900 |
| `royale_automaton_grand` | Palace Furnishings | 2×2×3 | — (0) | Torso en bloque, brazos rectos rígidos, sombrero simple, base plana. | Frac Art Déco entallado con faldones traseros y charreteras; engranajes visibles en hombros/codos; manos enguantadas con bandeja de latón y campanilla; rostro de autómata con monóculo/visera refinada; chistera con escarapela radial; peana octagonal escalonada de mármol y latón. | ≤ 650 |
| `blackjack` | Royal Classics | 5×3×2 | `deal_card` (1) | Descansabrazos pequeños desconectados; pedestal central con bloques blancos expuestos bajo el tablero. | Borde acolchado continuo en arco con ribete dorado; zócalo central cerrado y limpio con panel frontal empotrado y pilastras; zapato y rack de fichas con molduras nítidas. | ≤ 1,100 |
| `poker` | Royal Classics | 7×4×2 | `community_deal` (1) | Sin borde perimetral acolchado; silueta demasiado cercana a Omaha. | Anillo perimetral acolchado oxblood continuo con ribete de latón y reposabrazos; pedestal tambor clásico con columnas estriadas y medallón central; bandejas laterales de fichas esculpidas. | ≤ 1,400 |
| `omaha` | Royal Classics | 7×4×2 | `community_deal` (1) | Diferenciación insuficiente frente a Hold'em más allá del color del tapete. | Mesa imperial octogonal con bordes cobre/pórfido, dos torres de servicio laterales con lámparas Art Déco integradas, ménsulas estriadas y pórtico inferior arquitectónico. | ≤ 1,500 |
| `european_roulette` | Royal Classics | 7×3×2 | `rotor`, `ball` (2) | Pedestal y faldón discretos; perímetro de rueda poco ornamentado. | Tambor de madera noble con molduras escalonadas de latón, guarda-bolas de latón pulido alrededor del plato, barandilla perimetral del tapete con casilleros de fichas. | ≤ 1,600 |
| `american_roulette` | Royal Classics | 7×3×2 | `rotor`, `ball` (2) | Bloques blancos expuestos bajo el zócalo; poca diferenciación arquitectónica frente a la continental. | Zócalo octagonal pórfido/cobre limpio y cerrado; contrafuertes curvos coronados con torreta de emblema `0/00` y arco metálico sobre la rueda; acentos cobre y níquel claramente distintos a la europea. | ≤ 1,700 |
| `mines` | Emerald Vault | 5×5×2 | `lid_1..25`, `revealed_gem` (26) | Pórtico trasero en barra plana de latón/ébano; esquinas de caja simples. | Arco de bóveda Art Déco con cresta sunburst y placas remachadas de acero/cobre; tapas con biseles, cierres de latón y marco de celda definido; gema tallada multifacética. | ≤ 2,200 |
| `limbo` | Astral Engineering | 5×3×4 | `pointer` (1) | Barra superior plana; consola minimalista; esfera astral y marcas de escala discretas. | Corona de observatorio con aguja/veleta astronómica y arcos calados; anillos armilares grabados con remaches; consola con visera, cuadrantes e indicadores luminosos; aguja esculpida con contrapeso. | ≤ 1,500 |
| `chuck_a_luck` | Mechanical Instruments | 5×3×4 | `cage`, `die_1..3` (4) | Puente superior pesado y plano; pocos detalles mecánicos en cojinetes y base. | Puente superior escalonado con frontón Art Déco y ruedas dentadas en los cojinetes laterales; anillos de refuerzo y remaches en la jaula; pozos de selección 1–6 biselados. | ≤ 1,700 |
| `coin_flip` | Mechanical Instruments | 4×3×4 | `coin` (1) | Dintel superior muy macizo; contrapesos simples. | Corona de Ceca Real con frontón escalonado y escudo central; rodamientos con engranajes y poleas de contrapeso visibles; moneda de alto relieve con canto estriado; consola con indicadores. | ≤ 1,500 |
| `royale_vitrine` | Palace Furnishings | 3×2×2 | — (0) | Techo plano de madera ruidosa; curiosidades interiores poco legibles. | Cornisa Art Déco escalonada con moldura de latón y lucernario; cajonera con tiradores dorados; 3 piezas de museo más definidas (esmeralda tallada en pedestal, astrolabio de latón, decantador cristal-cobre). | ≤ 700 |
| `royale_reception` | Palace Furnishings | 4×2×2 | — (0) | Laterales sobrios y encimera con textura de mármol rayada. | Artesonado en laterales exteriores, repisa elevada Art Déco de atención, lámparas de banquero con pantalla verde/ámbar, campanilla y libro de registro detallado, mármol veteado limpio. | ≤ 700 |
| `royale_chandelier` | Palace Furnishings | 3×3×3 | — (0) | Cuerpo central algo rígido en los brazos horizontales. | Brazos escalonados en doble curva voxel con colgantes de cristal/oro y rosetón de techo detallado. | ≤ 800 |
| Resto de 6 mesas de cartas + 10 muebles | Card Chambers / Mechanical / Furnishings | Varias | Según manifiesto | Revisión completa de silueta, molduras laterales/traseras, coronas y lectura a distancia. | Refinamiento integral en Fase E: `hilo`, `red_dog`, `fan_tan`, `andar_bahar`, `boule`, `stud`, `royale_settee`, `royale_screen`, `royale_column`, `royale_floor_lamp`, `royale_carpet`, `royale_sign_*`, `royale_table_perch`. | Presupuesto controlado |
