# Actualización de los modelos 3D

La colección conserva la dirección Art Déco de Casinomon Royale. Los 61 conjuntos Grand tienen nuevos relieves y un encuadre de inventario que se ajusta a la silueta de cada modelo. Las máquinas incorporan perfiles escalonados y canales de luz. Mesas, asientos, vitrinas y señalética reciben molduras, ribetes y piezas esmaltadas. Las esculturas de Llama, Marea, Astral y Naturaleza tienen siluetas y facetas propias.

La revisión también cubre las cinco variantes compactas, las dos ruletas Grand anteriores y sus taburetes, los seis bloques de decoración clásica, los ocho talleres, las seis cápsulas, los siete folios y la Cola Férrea del Palace. El acabado de la cola combina un bisel de plata más marcado con tonos cálidos cerca de la base. La malla editable de Blockbench y el modelo de ejecución comparten los mismos vértices y caras. El estudio de Blender documenta la versión anterior.

## Fuentes y exportación

- Los exportadores de Grand e interiorismo componen los relieves sobre superficies visibles del modelo. Los adornos quedan dentro de las celdas ya ocupadas. Los manifiestos, estados de bloque, colisiones, asientos, anclajes, plantillas NBT y pivotes de animación conservan sus contratos.
- Las transformaciones del inventario Grand se calculan a partir de la silueta voxelizada. Se mantienen las transformaciones de mano, suelo y marco.
- Las tapas y bases de las cápsulas conservan sus dos variantes de apertura. Cada cápsula tiene hasta 36 cubos y 188 caras tras retirar caras internas de los anillos.
- Las fuentes editables actuales se guardan en [art/grand_v3/blockbench](../art/grand_v3/blockbench), [art/blockbench](../art/blockbench), [art/merchants/blockbench](../art/merchants/blockbench), [art/global_overhaul](../art/global_overhaul) y [art/iron_tail](../art/iron_tail).

Los exportadores se ejecutan desde la raíz del repositorio con Python y Pillow.

```sh
python3 tools/generate_grand_v3.py
python3 tools/interior_expansion_assets.py --models-only
python3 tools/generate_atelier_f3_f4.py --models-only
python3 -c 'from tools.casino_world_art import write_production_models; write_production_models()'
python3 tools/export_casino_blockbench.py
python3 art/global_overhaul/capsules/generate.py
python3 art/global_overhaul/folios/generate.py
```

## Pruebas

En una copia aislada se usa Java 21 y Minecraft 1.21.1. El cliente de desarrollo dispone de los modos de galería, interiorismo, Iron Tail, talleres, cápsulas y folios mediante `runQaClient -PenableQaClient`. Para guardar la evidencia fuera del árbol de arte, apunta `qaRunDir`, `qaGalleryOut` y `qaPerfOut` a rutas nuevas dentro de `build/`. La galería Grand usa 1280 × 720 y escala 2. Los recorridos de interiorismo y Cola Férrea solicitan 1920 × 1080 y el cliente local captura 1900 × 1032. La galería de talleres usa las cuatro orientaciones. La revisión de cápsulas y folios usa 1280 × 720 y escala 3.

El verificador histórico `verify_grand_v3.py` presupone el catálogo anterior a la ampliación de interiorismo y se detiene ante el manifiesto de la fuente de acento, también con los recursos de la rama base. Las comprobaciones de esta revisión comparan los 61 manifiestos con la rama base. Los 253 JSON de modelo modificados se verifican por referencias, límites y UV. El cliente de Minecraft muestra los modelos cargados en mundos nuevos de QA.

La revisión con Java 21 ejecutó 556 pruebas JUnit y 103 GameTests en un mundo nuevo. `verifyReleaseJar` verificó el JAR y su SHA-256. La revisión del cliente incluyó las vistas de la galería Grand, la colección de interiorismo, la escultura del Palace, las cuatro orientaciones de los ocho talleres, la apertura de los seis niveles de cápsula y el inventario de los siete folios.
