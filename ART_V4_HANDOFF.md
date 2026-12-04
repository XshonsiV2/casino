# Cobble Royale V4 · Handoff

Rama `design/cobblemon-v4-overhaul`, desde V3.3 `47e423dc45539ba66da555a11afaac1dbcaa0e2c`. El contrato de referencia es V3.2 `b166f8d35c4de4d6fea4f4a5ef15c4227194902e`. El arte sigue entrando al mod por el namespace y las rutas existentes de `grand_v3`. Consulta [galería](GALERIA_V4.md) e [informe de verificación](ART_V4_REPORT.md).

## Fuentes

- La geometría reproducible vive en [grand_v4_models.py](tools/grand_v4_models.py). Se aplica sobre los tableros, mecanismos y rig de los generadores anteriores. Edita ahí al cambiar el modelo que entra al juego. Los [31 proyectos Blockbench](art/grand_v3/blockbench) y la [escena con texturas empaquetadas](art/cobblemon_v4/studio/cobble-royale-v4.blend) son fuentes de estudio editables y vistas de la misma exportación. Si editas una escena manualmente, traslada el cambio al generador antes de regenerar.
- Las superficies pintadas se construyen en [grand_v4_textures.py](tools/grand_v4_textures.py). Las cinco superficies clásicas y el atlas compartido Grand se generan por separado. [Superficies clásicas](tools/generate_ui_atlases.py) · [atlas Grand](tools/generate_grand_v3_ui.py).
- [grand_v4_architecture.py](tools/grand_v4_architecture.py) modifica las fachadas, cubiertas y pisos después de colocar los anclajes originales. El exportador compara el conjunto completo de coordenadas accesibles antes y después. [Exportador de estructuras](tools/grand_v3_structures.py) · [estructura activa](src/main/resources/data/cobbleroyale/structure/grand_v3).

## Regenerar y comprobar

Usa Java 21, Gradle Wrapper 8.14.3, Python 3 con Pillow y NumPy, y Blender 4.3.2 si vas a recrear la escena. El compilado de Fabric conserva el identificador y la versión declarada del mod.

```bash
git worktree add --detach ../casino-v32-contract b166f8d35c4de4d6fea4f4a5ef15c4227194902e
git worktree add --detach ../casino-v33-baseline 47e423dc45539ba66da555a11afaac1dbcaa0e2c
python3 tools/generate_grand_v3.py
python3 tools/grand_v3_structures.py
python3 tools/generate_grand_v3_ui.py
PYTHONPATH=tools python3 -c 'from generate_ui_atlases import build_felts, build_marquee; build_felts(); build_marquee()'
python3 tools/verify_casino_art.py
python3 tools/verify_grand_v3.py
python3 tools/verify_grand_v33.py ../casino-v32-contract
./gradlew -PenableQaClient=true test compileGametestJava compileQaJava verifyReleaseJar -x runGameTest
python3 tools/verify_grand_v4.py ../casino-v33-baseline --report build/qa/v4-metrics.json \
  --jar build/libs/cobble-royale-casino-0.1.0-alpha.jar
./gradlew runGameTest
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
python3 tools/grand_v4_evidence.py ../casino-v33-baseline build/qa/v4-renders
blender -b --python tools/grand_v32_blender_studio.py -- --worker-mode save_blend \
  --root-dir "$PWD" --tag V4 --out-file "$PWD/build/qa/v4-renders/cobble-royale-v4.blend"
```

Para una pasada dirigida en cliente, usa `-PqaMode=v4_supplement` con un directorio de ejecución nuevo. Guarda `lang:es_mx` en `options.txt` antes del arranque. La variante fuerza escala 4 a 854×480 para investigar recortes por debajo del mínimo que el menú de Minecraft suele aplicar. La alternativa `full_playthrough` recorre las 17 partidas en un mundo desechable, con entradas de usuario automatizadas. [Arnés de cliente](src/qa/java/com/xshonsi/cobbleroyale/qa).

El bundle de entrega es incremental y presupone que el repositorio ya dispone de `47e423d`. Puedes incorporar su rama con `git fetch Cobble_Royale_V4.bundle design/cobblemon-v4-overhaul:design/cobblemon-v4-overhaul`.
