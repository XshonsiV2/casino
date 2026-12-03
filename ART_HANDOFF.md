# Cobble Royale Grand V3

Rama de entrega `design/3d-final-overhaul` sobre `bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4` de `XshonsiV2/casino`. Antigravity mantiene el registro funcional, los motores, las sesiones y el protocolo. Los registros y snapshots Grand V3 se conectan en la rama de ingeniería. [Contrato compartido](art/grand_v3/V3_CONTRATO_COMPARTIDO.md)

## Catálogo y conexión

[ART_PROGRESS.md](ART_PROGRESS.md) enumera los 17 juegos y los 14 muebles con sus dimensiones, IDs y número de piezas. Las fuentes Blockbench están en `art/grand_v3/blockbench/`. Los manifiestos de `art/grand_v3/manifests/` incluyen las variantes legadas, las colisiones por bloque, los asientos, los puntos de interacción, los pivotes y las cuatro rotaciones.

- Cada montaje usa un ID de bloque con estados `facing` y `part=p_x_y_z`. El ítem y la sesión pertenecen a la raíz. Las colisiones están en vóxeles de 0 a 16 en la orientación norte. Gira cada forma sobre el centro del bloque y coloca las celdas con los offsets de la orientación correspondiente. `royale_vitrine` usa la capa `cutout`.
- Los modelos de bloque Java están en `assets/cobbleroyale/models/block/grand_v3/`. Carga las piezas de `motion/` una vez y aplica el pivote sobre las coordenadas relativas a la raíz. Los 58 grupos incluyen carretes y palanca, ruedas y bolas, reparto, moneda, dados, tapas, puntero y cohete. Los clips de Blockbench son poses de autoría. El evento sincronizado determina la activación y el resultado final. Los componentes de revelado llevan su propia condición en el manifiesto.
- `GrandTableScreen` recibe una `GrandPresentation` del adaptador cliente. El adaptador valida sesión, destinatario y revisión antes de actualizar la pantalla y conserva el estado pendiente hasta la confirmación correspondiente. El servidor decide los datos visibles y habilita acciones. La pantalla bloquea un segundo envío pendiente y limpia sus datos al desconectarse. Las cartas privadas pertenecen a la vista del destinatario. Los recursos de presentación cubren `en_us`, `es_es` y `es_mx`.
- Slots ya muestra el máximo por línea de los tríos recibidos mediante `slots.rule`. El snapshot actual aporta los multiplicadores y el modal muestra ese valor por línea.
- Las raíces, los registros, la conexión de render y los adaptadores V3 quedan pendientes del contrato de Antigravity. Las colocaciones de los taburetes se vinculan a su mesa en los manifiestos de estructura para que la sesión propietaria resuelva el asiento.

| Interfaz | Orden de celdas de arriba abajo y de izquierda a derecha |
|---|---|
| Coin Flip / Hi-Lo | Corona, sol / mayor, carta actual, menor |
| Chuck-a-Luck / Red Dog | Tres dados y seis selectores / límite, comparación, límite |
| Fan-Tan / Boule | Cuatro selectores / nueve sectores |
| Andar Bahar | Carta central en el centro de la primera fila y un lado en cada fila siguiente |
| Stud / Omaha | Cartas públicas y mano propia / cinco comunitarias y cuatro propias |
| Mines | Cuadrícula de 25 celdas con revelado individual |
| Limbo / Crash | Objetivo y resultado / lectura central y telemetría confirmada |

## Edificios

| Edificio | Ancho × fondo × alto | Inventario | Segmentos |
|---|---:|---|---:|
| Grand Royale Palace | 96×96×28 | 19 máquinas y mesas de los 17 juegos, 180 anclajes amueblados | 9 |
| Salón Royale | 48×56×23 | 9 máquinas y mesas de 8 juegos, 69 anclajes amueblados | 4 |

Las 13 plantillas Java 1.21.1, DataVersion 3955, están en `art/grand_v3/structures/staging/data/cobbleroyale/structure/grand_v3/`. Los JSON de edificio contienen el inventario, las cajas envolventes, los orígenes de cada segmento, el estado raíz/parte, los asientos, la paleta y los SHA-256. El Salón incorpora una fachada descargada con permiso MIT. [Créditos y trazabilidad](art/grand_v3/structures/STRUCTURE_CREDITS.md)

Para la integración posterior, activa las plantillas cuando existan todos los estados de bloque. Con autorización de ejecución y el volumen disponible, coloca cada `template` del manifiesto mediante `/place template <ID> <X> <Y> <Z>` en un origen común más el offset de su segmento, con rotación y espejo por defecto. Usa el conjunto completo de segmentos para reconstruir la planta. La generación queda desactivada.

## Verificación y Git

- Geometría, UV, colisiones declaradas, blockstates, inventario, rotaciones, NBT, paletas y enlaces de asientos pasaron el verificador de arte y el cotejo con los recursos de Java 1.21.1. Se comprobaron 240 combinaciones de vistas, tamaños y escalas GUI y 16.651 posiciones transitables entre ambos edificios.
- `compileJava compileClientJava remapJar verifyReleaseJar` pasó tras revisar el grafo con `--dry-run`. JAR `cobble-royale-casino-0.1.0-alpha.jar`, SHA-256 `b9f5c2109f1b34639d7299ba4bfae5d4b6db0e60c0f4d5a65c69423893edbd2f`. Las plantillas usan IDs de integración y permanecen en staging fuera del JAR.
- Cliente, servidor, GameTests, colocación, render, colisiones y rendimiento en juego quedaron **NOT RUN** por orden del propietario.
- El commit `1a992bf44987a9a07d7705c4f3fe0e031e915454` conserva la entrega artística original. El inventario de Git confirma 31 fuentes Blockbench, 797 piezas estáticas, 58 grupos de movimiento, 73 texturas y 13 plantillas NBT. La publicación del handoff usa `[skip ci]` para respetar la orden de mantener Minecraft y las pruebas sin ejecutar. [Rama de entrega](https://github.com/XshonsiV2/casino/tree/design/3d-final-overhaul)

Para regenerar los recursos usa `tools/generate_grand_v3.py`, `tools/generate_grand_v3_ui.py`, `tools/grand_v3_structures.py` y `tools/grand_v3_plates.py`. Los generadores de arte usan Pillow y las láminas ortográficas usan NumPy. `tools/verify_casino_art.py --baseline bddeb5e` verifica el legado y Grand V3.
