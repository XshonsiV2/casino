# Cola Férrea sobre la Poké Ball del Palace

La instalación se apoya en la cima roja de la Poké Ball central, en la plaza de Grand Royale Palace. El anclaje invisible está en la coordenada local `(48, 11, 41)`, inmediatamente encima del concreto rojo `(48, 10, 41)`. La pata de apoyo descansa sobre la esfera y la otra queda levantada. La figura se incluye al generar o colocar el Palace. Los edificios ya guardados conservan su plantilla histórica.

## Pose y materiales

La pose 3 de la referencia guía la inclinación del cuerpo, la pata levantada, la expresión y la cola extendida. La geometría y la gorra original se resuelven en Minecraft a través de la variante incluida con Cobblemon. El proyecto define doce ajustes de articulación, una capa de puntadas, un mapa de plata y tres arcos con pulsación. La escala es 2,45 veces la del modelo de Cobblemon. Los arcos comparten la articulación de la punta de la cola y tienen un núcleo claro y un halo dorado.

- [Pose, escala y trazados de los arcos](../src/main/resources/assets/cobbleroyale/iron_tail/art.json)
- [Mallas editables de los arcos en Blockbench](../art/iron_tail/iron_tail_effects.bbmodel)
- [Curvas, materiales y emisión animada en Blender](../art/iron_tail/iron_tail_effects.blend)

## Integración y pruebas

El segmento `grand_v3/venue_v3/grand_royale_palace/segment_1_1.nbt` añade un bloque de anclaje. Una comparación del segmento con la versión anterior verifica que todos los bloques previos de la esfera y de la plaza conservan su posición, material y estado. Las otras ocho piezas del Palace y las piezas del Salon siguen usando sus plantillas previas. Las pruebas de mundo verifican el bloque, su entidad de renderizado y su orientación en las cuatro rotaciones, además de la colocación administrativa.

Pasaron 542 pruebas JUnit y 101 GameTests con Java 21. Una ejecución inicial de JUnit registró un bloqueo de archivo en `MaxWagerIntegrationTest`. La repetición completa pasó con el mismo JAR. `verifyReleaseJar` comprobó la composición del JAR. En Modrinth App se usó una partida plana nueva del perfil `CASINO PRUEBAS` con Minecraft 1.21.1, Fabric y Cobblemon 1.8.4. El perfil recuperó su configuración anterior al cerrar.

- [Entrada](evidence/palace-iron-tail/01-entrada.webp)
- [Lateral oeste](evidence/palace-iron-tail/02-lateral-oeste.webp)
- [Lateral este](evidence/palace-iron-tail/03-lateral-este.webp)
- [Perspectiva elevada](evidence/palace-iron-tail/04-elevada.webp)
- [Primer plano del apoyo](evidence/palace-iron-tail/05-apoyo.webp)
- [Vista nocturna](evidence/palace-iron-tail/06-nocturna.webp)
- [Registro de Minecraft](evidence/palace-iron-tail/minecraft-modrinth.json)
- [GameTests](evidence/palace-iron-tail/gametest.xml) y [SHA-256 del JAR](evidence/palace-iron-tail/JAR.sha256)
