# Colección Art Déco de Cobble Royale

La colección usa nogal ahumado, laca caoba, latón patinado y herrajes de acero. El tapete verde identifica la ruleta europea y el burdeos identifica la americana. Las molduras escalonadas y las incrustaciones geométricas se repiten en gabinetes, mesas y taburetes. Las superficies llevan grano, costuras y tornillería en píxel. La geometría concentra el volumen en los perfiles, apoyos y mandos que se distinguen a la distancia de juego.

## Auditoría y decisiones

| Recurso original | Intervención |
| --- | --- |
| Gabinete de tragamonedas | Reconstrucción con zócalo, gabinete lacado, bandeja, marquesina, mando y tres ventanas con nueve símbolos visibles. La fuente ornamental permite estudiar una corona y columnas alternativas. El gabinete compacto es el que utiliza el bloque registrado. |
| Mesas de blackjack y póker | Reconstrucción de las siluetas de media luna y óvalo. El crupier de blackjack tiene una bandeja y un mazo. El póker tiene una bandeja central, cinco posiciones comunitarias y marcas alrededor del tapete. |
| Ruletas compactas | Reconstrucción de pedestal, paño y cazoleta. Las dos ruedas se generan desde `RouletteGame.wheelOrder` y `RouletteRules`. La americana contiene `0` y `00` y usa aro de acero con tapete burdeos. |
| Ruletas 5 × 2 y taburetes | Las variantes repetían el mismo bloque en la superficie. Cada mesa sale ahora de una geometría continua con tres soportes y un paño numerado dividido entre las diez piezas existentes. Los taburetes integrados conservan el centro y la cota de asiento. |
| UV y presentación | Cada ítem tiene transformaciones para GUI, suelo, marco, primera persona y tercera persona. Los ítems de las mesas grandes muestran una maqueta completa de la mesa. |
| `textures/gui` y `textures/entity` | Se revisaron el atlas de símbolos de 24 px, las cartas y los tapetes de pantalla. Los carretes del gabinete usan los símbolos existentes y la pantalla de ruleta usa las mismas texturas de rueda numerada que el mundo. El atlas físico lleva un reverso de carta y glifos para el historial. |
| Renderer y escena anterior de Blender | El brazo, los carretes, la bola, el rotor, las cartas, las fichas y los indicadores usan el renderer. El aro, el paño, los marcos y la carcasa del historial pasan a modelos horneados. El `.blend` anterior en `docs/media` contiene los cinco bloques compactos. La escena de esta rama incorpora ambas mesas grandes, sus taburetes y poses neutras del rotor y los carretes. |

Los identificadores de bloque, ítem y entidad, la huella 5 × 2, los offsets de `GrandRoulettePart`, la colocación de los seis taburetes y los formatos de guardado siguen el registro existente. Las nuevas formas de selección y colisión giran según `facing` y se mantienen dentro de cada bloque. Las sillas de respaldo bajo y alto, el asiento de crupier, la lámpara, el mostrador y el autómata de cabeza, torso y brazos articulables son fuentes decorativas para integrar más adelante con Antigravity. Para mobiliario adicional, el acabado del mostrador sirve para estudiar una vitrina o una barrera, y la trama de los paños se puede adaptar a una alfombra. Estas extensiones y cualquier cambio de huella requieren una decisión de integración aparte.

## Archivos y exportación

- Los montajes de Blockbench incluyen PNG incrustados y pivotes. Los proyectos bajo `java/` son las partes estáticas que exportan a Java Block/Item. `inventory/` contiene los proyectos de presentación de tragamonedas y ruletas. Blackjack y póker llevan su presentación en sus proyectos principales. [Fuentes de Blockbench](../blockbench/)
- La escena de Blender contiene colecciones por pieza, materiales empaquetados con muestreo de vecino más cercano, y cámaras frontal, trasera, lateral, cenital y en perspectiva. La colección de prototipos se activa desde el Outliner. Las lámparas de estudio sirven para presentar la geometría del mod. [Escena de Blender](../blender/cobble-royale.blend)
- El arte de producción reside en los directorios de Fabric. Los modelos y texturas decorativos, la escena de Blender y los renders quedan en `art/`, fuera del JAR. [Recursos de Fabric](../../src/main/resources/assets/cobbleroyale/)

El generador de arte es reproducible con Python 3, Pillow y un JDK 21. El exportador de ruleta llama a las clases de geometría Java para imprimir las casillas interiores, las apuestas exteriores y el orden de la rueda. Las dos texturas del paño grande son de 512 × 256 para conservar los rótulos en una superficie 5 × 2. Las ruedas son de 256 × 256 para leer los números, y la mayor parte de los materiales repetibles es de 16 × 16 o 32 × 32.

```sh
python3 tools/generate_casino_assets.py
python3 tools/export_casino_blockbench.py
python3 tools/verify_casino_art.py --baseline 210d28f
blender --background --factory-startup --python-exit-code 1 \
  --python tools/review_casino_blender.py -- \
  --scene art/blender/cobble-royale.blend --preview /tmp/coleccion.png
./gradlew build
```

Para conservar una edición manual de Blockbench al regenerar, traslada la geometría y sus UV a `tools/casino_world_art.py`. El JSON de producción y el `.bbmodel` se reconstruyen desde ahí. Edita la mesa 5 × 2 en el montaje completo para revisar juntas, o abre sus piezas bajo `roulette/java/` para exportar un bloque. El generador corta los cuboides en los límites originales, interpola las UV e ignora las caras de corte. `tools/casino_pixel_art.py` contiene las paletas y patrones. `--game slots --view profile` aísla el gabinete en Blender. `--view top` permite comparar el paño y la rueda desde arriba.

## Animación en el mundo

El renderer recibe la fase, el resultado oficial y la duración de `CasinoBlockEntity`. Los ticks parciales interpolan el tirón de palanca, el desplazamiento de cada carrete, la órbita de la bola y el reparto de cartas boca abajo. El índice de rueda se toma del orden canónico y se alinea con la bola al finalizar. Las fichas nuevas se interpolan desde la actualización que comunica el servidor y cada pila conserva las denominaciones existentes. El importe del control físico lleva una placa `BET`; los importes del jugador se consultan en la interfaz de la mesa.

La marquesina, el historial y el indicador ganador usan brillo a nivel de vértice. Las luminarias del estudio son independientes. En reposo la rueda y los carretes conservan una pose fija y las mesas de cartas se dibujan como bloques. El renderer de la mesa grande usa los límites de la huella para descartar por frustum y distancia. El remapeo del JAR y las pruebas de Fabric se ejecutan con Minecraft 1.21.1.

[Galería de renders y capturas](evidencia.md) · [Comparación de rendimiento](rendimiento.md)
