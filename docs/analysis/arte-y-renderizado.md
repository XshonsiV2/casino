# Flujo de arte y renderizado

Las cinco estaciones ocupan un bloque. Los gabinetes llevan laca oscura, detalles de latón y acentos rojos. Las mesas de cartas usan fieltro y cuatro patas. Las ruletas usan pedestal y ruedas numeradas según su variante. El frente local está al norte y las mesas apoyan sus piezas móviles en `y = 12/16`. El icono original de 128 × 128 px usa el mismo emblema del gabinete.

| Modelo | Cuboides | Caras JSON |
| --- | ---: | ---: |
| Tragamonedas | 14 | 84 |
| Blackjack | 12 | 72 |
| Ruleta europea | 11 | 66 |
| Ruleta americana | 11 | 66 |
| Póker | 12 | 72 |
| Total | 60 | 360 |

Las 12 texturas de bloque ocupan 26.624 bytes si se decodifican como RGBA8. El atlas de detalles de 128 × 64 y las dos ruedas de 256 × 256 suman 557.056 bytes. El icono añade 65.536 bytes. La estimación usa cuatro bytes por píxel y deja fuera el empaquetado del atlas de Minecraft, mipmaps y buffers. Los modelos estáticos tienen geometría de bloque vanilla y UV de 0 a 16. Las mascotas y piezas móviles se articulan mediante transformaciones rígidas en el renderer de cliente.

## Reproducción y edición

1. Ejecuta `python3 tools/generate_casino_assets.py` con Pillow para regenerar los PNG, modelos Java, estados, recetas, botín e icono. El generador es la fuente de los recursos incluidos en el mod. Para conservar un cambio de arte en futuras regeneraciones, aplícalo también en el generador.
2. Ejecuta `python3 tools/export_casino_blockbench.py /tmp/cobbleroyale-blockbench` para obtener los cinco `.bbmodel` editables con sus PNG incrustados. Abre el proyecto deseado y usa el exportador **Java Block/Item** para revisar geometría y UV. Conserva la rotación de los cuatro rumbos en los estados de bloque al integrar los cambios. El exportador produjo archivos idénticos al repetirlo. Los codecs de proyecto y bloque Java de Blockbench 5.2.4, ejecutados en un arnés Node, conservaron los 60 cuboides, las 360 caras y sus UV y las 29 referencias a imágenes incrustadas. La revisión en la aplicación de escritorio quedó pendiente. [Codec de proyecto](https://github.com/JannisX11/blockbench/blob/a9603c8f144de07ef2fad03102fe0ef648ff014e/js/formats/bbmodel.js) · [Codec Java](https://github.com/JannisX11/blockbench/blob/a9603c8f144de07ef2fad03102fe0ef648ff014e/js/formats/java/java_block.ts)
3. Ejecuta el importador con Blender 4.3.2 para crear una escena `.blend` editable con texturas empaquetadas, un metro por bloque y cámaras de frente, perfil, espalda y perspectiva. El importador valida las mallas, las áreas de las caras y sus UV. `--game slots --view profile` permite aislar un modelo. La escena reproduce los modelos estáticos y sirve para revisar proporciones y materiales. El renderer Java conserva las piezas animadas. [Manual de Blender](https://docs.blender.org/manual/en/4.3/)

```bash
blender --background --factory-startup --python-exit-code 1 \
  --python tools/review_casino_blender.py -- \
  --scene /tmp/cobble-royale.blend --preview /tmp/cobble-royale.png
```

La escena conserva las texturas empaquetadas al abrirla desde otra ruta.
[Escena editable de Blender](../media/cobble-royale.blend) · [Render estático](../media/modelos-blender.webp).

## Animación y validación en juego

Cliente y servidor comparten la fase, el resultado, los ticks transcurridos y la duración del giro mediante el estado de la entidad de bloque. El reloj del servidor se incluye al enviar el bloque a un cliente que empieza a observarlo. Los carretes desaceleran y paran de forma escalonada sobre los símbolos confirmados. La rueda y la bola giran en direcciones opuestas hasta coincidir en la casilla confirmada. El reparto usa cartas boca abajo y el cliente anima las mascotas en reposo y durante la ronda. El radio del renderer es de 32 bloques y la geometría del borde de ruleta se calcula una vez.

| Comprobación | Resultado |
| --- | --- |
| Fuentes de bloque editables | PASS. Cinco exportaciones deterministas y comparación de ida y vuelta con los codecs de Blockbench 5.2.4. |
| Escena y render de Blender | PASS. Blender 4.3.2 creó la escena con texturas empaquetadas y renderizó las cinco piezas estáticas a 1440 × 620 px con Cycles CPU. Se revisó la imagen de perspectiva. |
| Vista en el escritorio de Blockbench | BLOCKED. La aplicación de escritorio no estaba disponible en el entorno de trabajo. |
| Vista en Minecraft | PASS. Los cinco modelos y la interfaz se abrieron en el mundo de prueba. Se completó una ronda de tragamonedas atravesando reserva, guardado, animación y resultado. [Modelos en Minecraft](../media/mesas-en-minecraft.webp) |
| Tiempo de iteración del cliente | FAIL para 60 FPS en renderizado por software. Hay mediciones de pantalla abierta y cerrada. Quedaron pendientes shaders y carga gráfica en hardware. [Medición](../02-rendimiento.md#cliente-en-minecraft) |
