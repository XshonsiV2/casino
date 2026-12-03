# Cobble Royale Grand V3.1 · Handoff de arte

La rama `design/grand-v3.1-perfection` parte de `febd359519c1925b2ebb500e4abaa5443749aae0`. Las fuentes Blockbench, los recursos Java, los manifiestos activos y los NBT corresponden a esa rama de diseño. El repositorio remoto todavía no ofrecía `V3.1_VISUAL_CONTRACT.md` en `engineering/grand-v3.1-hardening` en la última comprobación antes del cierre.

## Catálogo y auditoría de arte

Se cotejaron individualmente los 31 diseños con V3. La columna de revisión registra la lectura de silueta, proporciones, diferenciación, material, detalle o movimiento que motivó cada intervención. El exportador conserva UV por tramo de 16 vóxeles y elimina caras cubiertas. Los signos y numerales usan UV de placa para conservar el dibujo a través de las juntas.

| Diseño | ID base de bloque e ítem en `cobbleroyale` | Ancho × fondo × alto | Revisión V3 y cambio V3.1 |
|---|---|---:|---|
| Royale Three-Reel | `slots_grand` | 2×2×3 | Carcasa y ventana útiles. Cartela esmaltada, cámaras con bandas de porcelana, columnas con collarines y retorno inferior. En resolución se proyectan las nueve celdas confirmadas. |
| Emerald Salon | `blackjack_grand` | 5×3×2 | Buen frente curvo. Conserva el escalonado y recibe cinco apoyos de terciopelo, plinto de mármol del crupier, descartes y paño esmeralda. |
| Crown Hold’em | `poker_grand` | 7×4×2 | Mesa plana emparentada con Omaha. Óvalo sobre pedestal central estriado con travesaños y botón del crupier. Cinco zonas comunitarias y dos por asiento. |
| Continental Wheel | `european_roulette_grand_v3` | 7×3×2 | Rueda de nogal y marfil sobre basamento de mármol. Pista hundida, gualderas, cubo escalonado y separadores entre sectores. |
| Liberty Wheel | `american_roulette_grand_v3` | 7×3×2 | Sustituye el parentesco con Continental por un cuerpo achaflanado, plinto de pórfido, pista de níquel y cajas de instrumentos. Incluye 0 y 00. |
| Royal Mint | `coin_flip_grand` | 4×3×4 | Conserva el pórtico y la moneda labrada en ambas caras. Añade diales de cojinetes, contrapesos y bandeja de acuñación. Reposo de canto. |
| Crown Duel | `hilo_grand` | 4×3×2 | Conserva el atril central. Los dos laterales ganan placas de esmalte legibles, pilastras de mármol y un travesaño bajo. |
| Golden Cage | `chuck_a_luck_grand` | 5×3×4 | Se afina la jaula abierta con refuerzo en las costillas, cojinetes visibles y aros forjados. Cada dado recibe su propia orientación confirmada. |
| Scarlet Hound | `red_dog_grand` | 5×3×2 | Conserva el relieve del sabueso. El podio corrido y las ménsulas de pórfido unen tres atriles bajos de cobre. |
| Jade Chamber | `fan_tan_grand` | 5×3×2 | El cuenco destaca sobre un pedestal de jade, con compartimentos y canales de conteo. La tapa conserva su movimiento autorizado y el cuenco se muestra vacío en el mundo. |
| Twin Palaces | `andar_bahar_grand` | 6×3×2 | Dos cimentaciones simétricas y pozo central. Abanico y clave única en Andar, rombo y clave doble en Bahar. |
| Nine Crowns | `boule_grand` | 6×5×3 | Tazón de mármol con contrafuerte facetado y base de pórfido. Nueve posiciones y colores derivados del orden del motor. |
| Sovereign Court | `stud_grand` | 6×3×2 | Frente en gradería, paños individuales y pared del crupier con paneles. Zona pública y mano propia diferenciadas en pantalla. |
| Emerald Vault | `mines_grand` | 5×5×2 | Veinticinco tapas y bisagras conservadas, nuevos tiradores, escudos y plintos. El mundo representa siempre la cuadrícula cerrada con los datos V3. |
| Astral Observatory | `limbo_grand` | 5×3×4 | Armilar de meridianos separados, ecuador, globo, escala logarítmica rotulada y aguja en el plano delantero. |
| Royale Launch | `crash_grand` | 7×4×5 | Conserva la plataforma escalonada. Añade carril graduado, dos bandas del fuselaje y lectura de altitud confirmada. |
| Imperial Table | `omaha_grand` | 7×4×2 | Tablero achaflanado y dos caballetes de pórfido, travesaño corrido de cobre y alojamientos de servicio. Cuatro posiciones privadas por asiento. |
| Royale Reception | `royale_reception` | 4×2×2 | Conserva el mostrador envolvente. Mármol, cajones de servicio, libro de registro y campana en relieve. |
| Royale Chandelier | `royale_chandelier` | 3×3×3 | Coronas concéntricas con pantallas de luz miel y ópalo. Collar de cristal y brazos en capas. |
| Royale Doorman | `royale_automaton_grand` | 2×2×3 | Pose y chistera reconocibles. Pajarita, chaleco, cejas metálicas, articulaciones y llave de carga visible. |
| Royale Settee | `royale_settee` | 3×2×2 | Conserva los tres cojines y apoyabrazos. Añade costuras, capitoné con sombra y faldón de cobre. |
| Royale Lattice | `royale_screen` | 3×1×3 | Trama de rombos escalonados y pilastras, con huecos entre elementos y sin ampliar la huella. |
| Royale Column | `royale_column` | 2×2×5 | Fuste de mármol acanalado con basamento y capiteles de pórfido y latón. |
| Royale Standing Lamp | `royale_floor_lamp` | 1×1×3 | Linterna de ópalo en jaula octogonal, con reflejos, bridas y montantes. |
| Royale Cabinet of Curiosities | `royale_vitrine` | 3×2×2 | Vitrina cutout con brillos escasos. Exhibe una esmeralda, un planetario y un alambique de siluetas diferenciadas. |
| Royale Marquetry Carpet | `royale_carpet` | 3×3×1 | Conserva el rombo. Incorpora una cenefa baja, motivos radiales y paneles laterales. |
| Royale Table Perch | `royale_table_perch` | 1×1×1 | Cojín con costura, patas con ferrules y travesaños. Conserva el punto de montaje. |
| Cards | `royale_sign_cards` | 2×1×2 | Esmalte burdeos y remate romboidal. |
| Classics | `royale_sign_classic` | 2×1×2 | Esmalte esmeralda y remate trapezoidal. |
| Mechanisms | `royale_sign_mechanisms` | 2×1×2 | Esmalte petróleo y perfil con dos bandas de níquel. |
| Royale | `royale_sign_royale` | 2×1×2 | Esmalte ciruela y remate en abanico. |

La madera usa vetas periódicas y una variante de testa. Metales y porcelana combinan reflejos escalonados con zonas mates, y el terciopelo alterna cambios suaves de trama. Los materiales repetibles se mantienen a 16×16. El esmalte rotulado usa 64×32 y los numerales del dial 32×16. Las fuentes Blockbench llevan los PNG embebidos y los generadores están en `tools/`.

## Colocación, colisiones y estructuras

- Se cotejaron con la base los 31 IDs de bloque e ítem, IDs legados, dimensiones, raíz, 797 piezas estáticas y los parámetros `facing` y `part`. Los asientos, anclajes y volúmenes de colisión coinciden con V3, también en las cuatro orientaciones. La ornamentación nueva cabe en las piezas existentes. Algunas luces de recurso cambian de material o de ubicación dentro de esas piezas.
- Los 58 grupos conservan sus nombres, pivotes y campos de enlace. Los modelos de inventario y los modelos Java se regeneraron desde sus fuentes.
- Grand Royale Palace (96×96×28) y Salón Royale (48×56×23) mantienen 9 y 4 segmentos respectivamente. Conservaron los orígenes, IDs de plantilla, accesos y posiciones de sus 249 anclajes amueblados. Los bloques de fachada y cubierta, las claraboyas y las incrustaciones de suelo están en las copias activas y de staging. `GrandStructurePlacer` sigue en la esfera de ingeniería. [Licencia MIT y créditos de la fachada de Sofía](art/grand_v3/structures/STRUCTURE_CREDITS.md)

## Animación y campos pendientes con Antigravity

El cliente consume los campos de V2 y V3 que la base ya publicaba. La tabla siguiente describe el comportamiento entregado y los datos propuestos para el contrato de ingeniería. La propuesta no define nombres de paquete ni modifica el protocolo.

| Mecanismo | Presentación entregada con V2/V3 | Datos públicos requeridos para ampliar la sincronía |
|---|---|---|
| Slots y ruletas clásicas | Reposo, fase de movimiento y resolución a partir de las fases V2. Slots valida los nueve índices del resultado empaquetado. La bola se alinea con el orden de la rueda y baja a la pista interior. | Un identificador público de ronda y el tick de inicio permiten volver a unir observadores durante el movimiento. |
| Coin Flip, Chuck y Boule | La primera resolución válida de V3 mueve la moneda al frontal autorizado, orienta los dados y coloca la bola en su sector. Valida el índice y el número de Boule antes de representar la bola. El reinicio restaura las poses de reposo. | Inicio, resolución y cancelación distinguibles por ronda, con tick del servidor. |
| Mines | El render de mundo usa 25 tapas cerradas. Las lecturas de seguridad o peligro pertenecen a la vista del destinatario. El recurso de gema está preparado para instancias a partir de una revelación explícita. | Índice público de celda de 0 a 24 en orden de filas, ronda, revisión/tick y tipo de revelación cuando se autorice su publicación. Un observador nuevo sólo necesita las celdas ya publicadas; las casillas restantes permanecen privadas. |
| Cartas, Fan-Tan | Las cartas de mundo son neutras. Fan-Tan mueve la cubierta cuando el sector confirmado es válido; sus contadores permanecen ocultos. | Eventos discretos de reparto público con ronda, destino y código de carta público si procede. En Fan-Tan, sector y datos de conteo únicamente cuando sean públicos. |
| Limbo | La aguja aparece sólo con un resultado confirmado de 1,00 a 100,00. Usa el mismo dominio logarítmico que la escala rotulada. | Ronda y tick de resolución para una entrada sincronizada de la aguja. |
| Crash | En el mundo se conserva el punto de ignición durante el vuelo V3. La resolución normal usa la altitud publicada. La salida de todos los participantes carece de una última muestra de vuelo en el tag de mundo. La pantalla muestra la lectura autorizada actual. | Muestras públicas de tick y altitud, ordenadas por ronda. La resolución necesita tick, altitud realmente alcanzada y motivo para distinguir una parada de un choque. |

Para todos los mecanismos, una revisión de ronda permite descartar eventos antiguos al reiniciar o cancelar. Las poses y límites de movimiento se precalculan para los cuatro `facing`. En el cliente, el grafo de recursos invalida las mallas almacenadas al recargar. Las geometrías en reposo se agrupan y el frustum usa cajas relativas al recorrido de cada conjunto.

## Interfaz y puntos de integración

`GrandLayout` agrupa por mecanismo, mano privada, crupier o comunitarias. La acción confirmada, la espera, el bloqueo y la desconexión tienen estados distintos. Boule y Omaha pueden paginar las acciones autorizadas. La pantalla identifica los puntos gratis y localiza las etiquetas nuevas en `en_us`, `es_es` y `es_mx`. Crash usa un marcador para la última altitud recibida.

Archivos compartidos para revisar al integrar: `GrandAssemblyRenderer`, `CasinoRenderers`, `CasinoTableRenderer`, `GrandLayout`, `GrandTableScreen`, `GrandPresentation`, `GrandPresentationAdapter`, las tres localizaciones y los manifiestos de `data/cobbleroyale/grand_v3/`. El adaptador de presentación sigue consumiendo el mismo snapshot. Los canales, codecs, `GrandClientBridge`, motores, colocador y flujos de CI conservan la implementación de la rama base.

## Evidencia y validación

[Índice de las láminas y el archivo Blender](art/grand_v3/plates/v3.1/README.md)

- 31 conjuntos y 58 clips validados con sus UV, texturas embebidas, referencias, blockstates y pivotes. Los 13 NBT pasan el cotejo con Java 1.21.1. El trazado offline obtiene 16.637 posiciones alcanzables y verifica todos los accesos a los asientos.
- Se comprobaron 84 sectores en cuatro orientaciones, las dos caras de moneda, las seis orientaciones de dado, los límites de Limbo y Crash y la interpolación de los keyframes.
- Pasaron 336 configuraciones de layout, 233 pruebas JUnit y la compilación y el empaquetado del JAR con el grafo `compileJava compileClientJava test verifyReleaseJar -x runGameTest`. El ensayo inicial del grafo completo detectó `runGameTest`. El grafo con la exclusión se inspeccionó antes de compilar. SHA-256 del JAR local `fcf60b12d174634c70c501550126a5228103122e6a28e7d1f711e1f591d80575`.
- La comprobación de render y arquitectura fue offline. Quedan pendientes las pruebas de ejecución y la medición de FPS en juego.
