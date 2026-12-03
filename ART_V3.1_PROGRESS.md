# Cobble Royale Grand V3.1 · Progreso

Rama `design/grand-v3.1-perfection` desde `origin/integration/grand-v3` en `febd359519c1925b2ebb500e4abaa5443749aae0`.

## Completado

- Auditoría de los 31 modelos y rediseño del catálogo con fuentes Blockbench, materiales y exportaciones Java. Incluye las mismas 797 partes y 58 grupos, con dimensiones, colisiones, pivotes, asientos y anclajes de V3.
- Compases y poses públicas del renderizador, caché de mallas, frustum orientado y agrupación de estados neutros. Mines permanece cerrado en mundo con V3.
- Doce layouts Grand, localización, navegación, espera y confirmación. Las acciones autorizadas adicionales comparten la paginación de cuatro controles.
- Actualización de ambas construcciones y exportación de sus 13 NBT, 39 láminas, comparación contra V3 y catálogo de Blender.
- Compilación segura, 233 pruebas JUnit, 336 configuraciones GUI y comprobaciones de los exports, colisiones, posiciones finales y plantillas.

## Decisiones y pendientes

El contrato visual V3.1 aún está pendiente de publicación. El cliente usa los datos que V2/V3 ya autorizan. Los campos pendientes de Mines, Crash, cartas y eventos de ronda están en el handoff. La resolución de movimiento se verificó offline; las pruebas gráficas de ejecución y cualquier medición de FPS requieren una validación independiente.

Se usaron fuentes propias y se conservó la licencia de la fachada de Sofía. Las láminas comparan los modelos Java y las vistas de arquitectura se componen desde los NBT activos.

## Archivos afectados

- `art/grand_v3/{blockbench,manifests,structures,plates/v3.1,studio}`
- `tools/generate_grand_v3*.py`, generadores `tools/grand_v3_*.py` y verificadores offline
- `src/main/resources/assets/cobbleroyale/` y `src/main/resources/data/cobbleroyale/{grand_v3,structure/grand_v3}`
- Render y pantallas Grand en `src/client/java/`
- [Handoff para Antigravity](ART_V3.1_HANDOFF.md)

Último commit de referencia antes de la entrega artística: `febd359519c1925b2ebb500e4abaa5443749aae0`.
