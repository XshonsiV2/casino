# Galería de pines y mobiliario Royale

| Comerciante | Ofertas heredadas | Incorporaciones | Total | Meta orientativa |
|---|---:|---:|---:|---:|
| Cashier | 10 | 109 | 119 | 150 |
| Chip Dealer | 6 | 36 | 42 | 80 |

Los 109 pines nuevos tienen dibujos originales de 32 × 32 píxeles sobre un borde común de latón. Cada pieza tiene silueta propia y esmaltes que identifican la especie. Se cubren las nueve generaciones con series como Kanto inicial, Bosques de Johto, Mecánica de Hoenn, Noche de Alola y Campos de Paldea. Las 109 especies se comprobaron contra los archivos de especies de Cobblemon Fabric 1.8.4. Sus nombres se resuelven con traducciones de Cobblemon. Cobblemon publica los nombres canónicos en inglés y español de España y aplica su respaldo de idioma cuando una entrada falta en español de México. El texto alrededor del nombre se traduce en los tres idiomas de Royale. [Hoja de contacto de los dibujos](galeria-original.webp)

Se reutilizaron 36 modelos 3D de piezas que el jugador puede colocar. El surtido incluye iluminación mural y de mesa, tapicería, mesas, vitrinas, jardineras, esculturas y dos piezas monumentales. Se excluyeron los asientos que se enlazan con motores de juego, los carteles contextuales parecidos entre sí y los bloques de puestos, administración y generación. La auditoría resolvió los padres de modelos, comprobó sus texturas y distinguió las geometrías también frente a las seis piezas heredadas. El catálogo de mobiliario queda por debajo de 80 porque se limitó a piezas existentes aprobadas con geometría y función ornamental propias. La colección de pines quedó en 119 al cerrar la muestra de dibujos originales para la verificación integrada, 31 por debajo de la meta. [Selección de mobiliario](furniture.txt) · [Dibujos editables](pins.txt)

## Exclusividad y balance

Se cruzaron los 145 IDs nuevos con las ofertas heredadas y la auditoría de Cobbleverse, que registró 21.542 IDs, 716 productos de venta y 80 de recompra. El resultado dio cero coincidencias en los listados de venta y recompra auditados. Los pines tienen nuevos IDs de Royale cuya procedencia es `RoyalePinSeries`. Para el mobiliario, la matriz enlaza su modelo de inventario y su registro o manifiesto. Las tiendas privadas y extensiones no incluidas en el perfil quedan fuera de la muestra. [Matriz por oferta](matriz-exclusividad-royale.csv) · [Auditoría del perfil Cobbleverse](../../v1.0.0-merchant-specialties/INFORME.md)

Los pines cuestan 3.150–29.000 CD. El precio refleja rareza de la colección, demanda esperada y detalle visual. Su unidad de venta siempre es una pieza. Las seis rarezas tienen pesos 24, 16, 10, 6, 3 y 2 y de 18 a una unidad por ciclo. El mobiliario cuesta 3.200–34.800 CD. Piezas que se usan en conjuntos, como sillas, alfombras y lámparas, tienen mayor stock que un monumento o una fuente. Ambos conjuntos se entregan como artículos estéticos. El mobiliario Grand reutiliza la colocación multibloque y la entrega de su propia pieza al retirarlo.

Las 36 piezas de mobiliario también pueden fabricarse con sus recetas Royale. Comprar cubre la disponibilidad inmediata y evita reunir los materiales. Ningún pin tiene receta de fabricación. En las 57 recetas de Royale no aparece ninguna de las 145 incorporaciones como ingrediente directo. Tampoco se hallaron referencias literales a estos productos en 11.860 recetas de 183 archivos de mods y datapacks de Cobbleverse. La matriz registra la receta que produce cada mueble y las 145 ofertas carecen de una vía de recompra en las fuentes auditadas. Estas comprobaciones identifican las rutas conocidas de fabricación, conversión y reventa por ID.

La herramienta de auditoría lee los dibujos, las ofertas, el JAR local verificado de Cobblemon y los registros publicados en el repositorio. Valida 109 siluetas distintas, los modelos 3D y sus referencias. La hoja de contacto permite revisar el arte fuera del juego. [Generador y verificador](generate_royale.py)
