# Galería y validación de Cobble Royale

## Estudio de Blender

![Colección Art Déco de Cobble Royale](../renders/coleccion.webp)

El estudio muestra los cinco muebles compactos y las dos mesas 5 × 2 con sus taburetes. La escena usa los cuboides, UV y PNG de producción y las poses neutras de los componentes móviles. [Primer plano del gabinete](../renders/gabinete.webp) · [Frente, espalda, perfil y vista cenital](../renders/revision-ortografica.webp)

## Minecraft 1.21.1

![Comparación de la tragamonedas en el mismo mundo](../renders/minecraft/comparativa-slots.webp)

![Comparación de la ruleta grande en el mismo mundo](../renders/minecraft/comparativa-ruleta.webp)

Las dos comparaciones usan capturas `F2` con el mismo mundo y la misma cámara en `210d28f` y `design/3d-assets`. [Escenario de prueba](../renders/minecraft/coleccion.webp) · [Mesas de cartas](../renders/minecraft/cartas.webp)

| Comprobación | Evidencia |
| --- | --- |
| Día y noche | Escenario exterior con luz de Minecraft y una lámpara en la escena nocturna. [Gabinete de noche](../renders/minecraft/noche.webp) |
| Juntas y rotaciones de las mesas grandes | Se revisaron las partes en Norte, Este, Sur y Oeste. Se comprobó la continuidad de las UV en las juntas de ambos tapetes. [Cuatro rotaciones](../renders/minecraft/rotaciones.webp) · [Vista cenital](../renders/minecraft/ruleta-cenital.webp) |
| Asiento y selección | Un jugador se montó en un taburete del cuerpo americano. El GameTest comprueba el centro del asiento, la eliminación íntegra del conjunto y los límites de todas las formas con los cuatro rumbos. [Jugador en la mesa](../renders/minecraft/asiento.webp) |
| Animaciones | El mundo local recibió instantáneas de fase para revisar símbolo, reparto, bola, fichas e indicador `00`. La prueba de paquetes comprueba fase, duración y resultado recibidos desde el servidor. [Secuencia en juego](../renders/minecraft/animacion.webp) |
| Presentación de ítems | Los siete ítems se revisaron juntos en la cuadrícula del inventario. El verificador comprueba las transformaciones de las siete vistas de cada modelo. [Inventario](../renders/minecraft/inventario.webp) |
| Sodium e Iris | Se repitió la vista de la ruleta grande con Sodium 0.6.13 e Iris 1.8.8, paquetes de shaders desactivados y OpenGL 4.5 en Mesa llvmpipe. [Captura del cliente](../renders/minecraft/sodium-iris.webp) |

`./gradlew build` completó 216 pruebas JUnit y 9 GameTests con Fabric. `verifyReleaseJar` validó el JAR remapeado. El verificador de arte recorrió 27 modelos de bloque, 7 ítems y 148 estados. Blockbench 5.2.4 abrió 44 proyectos. Su exportador Java conservó los cuboides, las caras y las UV en las 32 comparaciones de producción e inventario. Blender 4.3.2 abrió la escena con 38 texturas empaquetadas y renderizó la colección en perspectiva y en las vistas de inspección.
