# Cola Férrea sobre la Poké Ball del Palace

La instalación se apoya en la cima roja de la Poké Ball central, en la plaza de Grand Royale Palace. El anclaje invisible está en la coordenada local `(48, 11, 41)`, inmediatamente encima del concreto rojo `(48, 10, 41)`. La pata de apoyo descansa sobre la esfera y la otra queda levantada. La figura se incluye al generar o colocar el Palace. Los Palace que ya tienen este anclaje muestran la figura actualizada al cargar el nuevo JAR.

## Pose y materiales

La figura usa el modelo y la gorra de Ash de Cobblemon. La escultura oculta las orejas, amplía ligeramente cabeza y torso y conserva la gorra cerrada. La mirada baja hacia el atrio y la pata adelantada compensa la inclinación del torso. La escala es 2,68 veces la del modelo de Cobblemon.

La cola usa una malla facetada de 26 caras que pasa de tonos dorados al metal satinado. Dos estelas acompañan su punta. Cinco rayos rodean la figura a distintas alturas y pulsan en secuencia. Cada rayo tiene un núcleo de amarillo intenso y un halo degradado. El efecto conserva el color y el halo en el renderizado normal. El resplandor adicional depende del procesamiento de cada shader.

- [Pose, geometría y trazados](../src/main/resources/assets/cobbleroyale/iron_tail/art.json)
- [Mallas de la cola y del aura en Blockbench](../art/iron_tail/iron_tail_effects.bbmodel)
- [Mallas, materiales y emisión animada en Blender](../art/iron_tail/iron_tail_effects.blend)

## Integración y pruebas

El segmento `grand_v3/venue_v3/grand_royale_palace/segment_1_1.nbt` añade un bloque de anclaje. Una comparación del segmento con la versión anterior verifica que todos los bloques previos de la esfera y de la plaza conservan su posición, material y estado. Las otras ocho piezas del Palace y las piezas del Salon siguen usando sus plantillas previas. Las pruebas de mundo verifican el bloque, su entidad de renderizado y su orientación en las cuatro rotaciones, además de la colocación administrativa.

La revisión visual cubre la entrada, los dos laterales, la vista desde abajo y la perspectiva aérea. La vista cenital permite comprobar que la gorra cubre la parte superior de la cabeza. La vista cercana muestra el contacto de la pata con el concreto de la Poké Ball. Las ocho vistas se capturaron en el perfil `CASINO PRUEBAS` de Modrinth App con Iris y Complementary Reimagined r5.10.1. La comparación del mismo encuadre en el cliente de desarrollo muestra que el aura también se dibuja sin shaders, con un amarillo más tenue.

Con Java 21 pasaron 542 pruebas JUnit y 101 GameTests en un mundo de prueba nuevo. El SHA-256 del JAR coincide con el cargado en Modrinth.

- [Entrada](evidence/palace-iron-tail/01-entrada.webp)
- [Lateral oeste](evidence/palace-iron-tail/02-lateral-oeste.webp)
- [Lateral este](evidence/palace-iron-tail/03-lateral-este.webp)
- [Perspectiva elevada](evidence/palace-iron-tail/04-elevada.webp)
- [Primer plano del apoyo](evidence/palace-iron-tail/05-apoyo.webp)
- [Vista nocturna](evidence/palace-iron-tail/06-nocturna.webp)
- [Desde abajo](evidence/palace-iron-tail/07-desde-abajo.webp)
- [Vista cenital](evidence/palace-iron-tail/08-cenital.webp)
- [Primer plano sin shaders](evidence/palace-iron-tail/09-sin-shaders.webp)
- [Registro de Minecraft](evidence/palace-iron-tail/minecraft-modrinth.json)
- [GameTests](evidence/palace-iron-tail/gametest.xml) y [SHA-256 del JAR](evidence/palace-iron-tail/JAR.sha256)
