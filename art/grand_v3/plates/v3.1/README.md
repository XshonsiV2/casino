# Láminas Grand Royale V3.1

Las 39 láminas se generaron offline. Los modelos reproducen los polígonos, los UV y las texturas de las exportaciones Java. La figura de referencia mide 1,8 bloques.

- [Colección de los 31 modelos](coleccion.webp)
- [Láminas individuales con frente, perfil, planta e isométrica](modelos/)
- [V3 frente a V3.1 a cámara y escala iguales](comparativa-v3-v31.webp)
- [Poses neutras, finales sintéticos y clips de estudio](poses.webp)
- [Doce pantallas Grand con fixtures V3, espera y desconexión](interfaces.webp)
- [Grand Royale Palace · Exterior y dos cortes interiores](arquitectura/grand_royale_palace.webp)
- [Grand Royale Palace · Planos](arquitectura/grand_royale_palace-planos.webp)
- [Salón Royale · Exterior y dos cortes interiores](arquitectura/salon_royale.webp)
- [Salón Royale · Planos](arquitectura/salon_royale-planos.webp)
- [Colección editable de Blender con texturas empacadas](../../studio/grand-v3.1.blend)

Los exteriores y cortes reconstruyen los segmentos NBT activos y representan los bloques vanilla con colores de referencia y formas simplificadas de escaleras, muros y cadenas. Los muebles y mesas usan la geometría Java. Las interfaces se dibujan con las coordenadas del layout Java y datos sintéticos de `docs/v3/fixtures`. Los fotogramas de estudio de las cartas y la bisagra de Mines documentan posibilidades del rig.

## Reproducción

Desde la raíz del repositorio, con Python, Pillow, NumPy, JDK 21 y Blender 4.3:

```sh
python tools/generate_grand_v3.py
python tools/generate_grand_v3_ui.py
python tools/grand_v3_structures.py
mkdir -p /tmp/cobble-v3-base
git archive febd359519c1925b2ebb500e4abaa5443749aae0 | tar -x -C /tmp/cobble-v3-base
python tools/grand_v3_render.py all --baseline /tmp/cobble-v3-base
python tools/grand_v3_ui_plates.py
blender --background --python-exit-code 1 --python tools/grand_v3_blender.py
python tools/verify_grand_v31.py --baseline /tmp/cobble-v3-base
```
