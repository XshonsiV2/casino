# Consolidación de Casinomon Royale 1.0

La integración usa Premium Overhaul como base funcional y conserva los dos historiales completos. Incluye los ocho comercios, la rotación diaria y el stock compartido, los modelos de recompensa y la reconstrucción de Palace y Salon. Pikachu conserva la gorra de Ash y la cola metálica sobre la Poké Ball original del atrio.

## Importe manual de las apuestas

Las cinco mesas clásicas mantienen su entrada numérica. Las doce mesas Grand financiadas muestran un campo de importe para los jugadores sentados en el vestíbulo. El servidor valida el nuevo valor y lo publica antes de permitir que la ronda empiece. Su límite es el menor entre el máximo por apuesta y el máximo por ronda. Omaha requiere múltiplos de 1.000 CD. El cambio borra el consentimiento previo del grupo y el inicio de la ronda fija el importe. La mesa recupera su importe predeterminado al quedar vacía.

## Precios del mercado

La revisión 7 del catálogo sube aproximadamente un 10 % los precios base de las 618 ofertas, con redondeo al múltiplo de 50 CD más cercano. El pin de Bellsprout pasa de 2.200 a 2.400 CD, el contrato de Ralts de 21.800 a 24.000 CD y la cápsula Poké de 25.000 a 27.500 CD. Los precios definidos por el administrador en `priceOverridesCd` siguen teniendo prioridad.

## Validación de los comercios

Las ocho pantallas corresponden a aldeanos del Salon Royale reconstruido en un mundo de prueba nuevo del perfil CASINO PRUEBAS. La sesión registró una ventana de mercado de 86.400 segundos en la zona America/Bogota. Las capturas muestran los siete contratos en 3D y las seis cápsulas en mano, apertura y revelación. Cada cápsula entregó un ejemplar a través de Cobblemon.

- [Registro de los ocho comercios y las 28 capturas](evidence/consolidacion-1.0/comercios/merchant_qa.json)
- [Mercado y vista previa de Mr. Lucky](evidence/consolidacion-1.0/comercios/market_mr_lucky.webp)
- [Siete contratos 3D](evidence/consolidacion-1.0/comercios/folios.webp)
- [Seis entregas de cápsulas](evidence/consolidacion-1.0/comercios/capsules/claims.csv)

## Recorrido, arquitectura y persistencia

El JAR verificado ejecutó 20 rondas en las 17 mesas en Modrinth App con Minecraft 1.21.1 y CobbleDollars Beta 6.1. El servidor registró los importes escritos en las cinco mesas clásicas y confirmó 125 CD en once mesas Grand y 2.000 CD en Omaha. Al guardar y reabrir el mundo coincidieron el saldo de 10.252 CD y la operación 33.

La colocación en otro mundo de QA verificó 359 anclajes del Palace y 140 del Salon, con ocho comerciantes por edificio. Las ocho vistas del atrio se tomaron con Iris y Complementary Reimagined. El arnés verificó el mismo SHA-256 del JAR en las tres sesiones.

- [Recorrido de los 17 juegos](evidence/consolidacion-1.0/recorrido-17-juegos.json)
- [Capturas del recorrido](evidence/consolidacion-1.0/juegos/)
- [Registro de la colocación](evidence/consolidacion-1.0/palace.json)
- [Pikachu y Poké Ball con shaders](evidence/consolidacion-1.0/palace/05-apoyo.webp)

## Pruebas automatizadas y compilación

Java 21 ejecutó 556 pruebas JUnit y 103 GameTests en cada perfil de CobbleDollars, Beta 5.1 y Beta 6.1. Los GameTests verifican el saldo y el diario económico, la privacidad de la información de mesa, el stock compartido entre dos compradores y el rechazo de peticiones de un ciclo anterior.

- [Matriz de pruebas](evidence/consolidacion-1.0/resultados.json)
- [GameTests Beta 5.1](evidence/consolidacion-1.0/gametest-beta51.xml) · [GameTests Beta 6.1](evidence/consolidacion-1.0/gametest-beta61.xml)
- [Inventario de los 13 modelos 3D del JAR](evidence/consolidacion-1.0/contenido-del-jar.json) · [SHA-256](evidence/consolidacion-1.0/JAR.sha256)
