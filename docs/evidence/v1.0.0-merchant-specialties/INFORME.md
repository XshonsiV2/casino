# Especialidades comerciales de Casinomon Royale

Cada aldeano ofrece una sola categoría. El catálogo tiene **49 ofertas con Cobblemon** y **53 con CobbleCuisine**. Los pines, muebles, cápsulas y contratos reutilizan el arte y los modelos de Royale. Los Ateliers, las profesiones y las posiciones de los puestos conservan sus identificadores y sus recursos originales.

| Aldeano | Especialidad | Selección | Ofertas base / ampliadas | CD por lote |
|---|---|---|---:|---:|
| Cashier | Galería de Pines Royale | Diez pines Pokémon esmaltados, de Bellsprout a Porygon | 10 / 10 | 2.200–25.500 |
| Chip Dealer | Atelier de Diseño Royale | Tapiz, lámpara, expositor, vitrina, escultura astral y reloj de salón | 6 / 6 | 5.200–28.000 |
| Banker | Cámara Acorazada Royale | Cuatro fósiles restaurables y herramientas de habilidad | 6 / 6 | 22.000–138.000 |
| Prize Dealer | Salón de Contratos Royale | Eevee, Scyther, Dratini, Rotom, Ditto y Porygon | 6 / 6 | 34.000–128.000 |
| TM Instructor | Salón de MT Royale | Refuerzo, Meteorobola, Bola de Polen, Viento Afín, Espacio Raro y Vasta Fuerza | 6 / 6 | 10.500–34.000 |
| Battle Gear | Armería Táctica Royale | Musgo Brillante, Roca Lluvia, Roca Helada, Cinta Experto, Metrónomo y Amuleto Puro | 6 / 6 | 6.800–31.000 |
| Snackmaster | Mesa Gourmet Royale | Confitería, té especial y pastel Pokémon. CobbleCuisine añade dos postres, un té y una ensalada | 3 / 7 | 1.900–9.400 |
| Mr. Lucky | Cápsulas de Mr. Lucky | Seis cápsulas de recompensa aleatoria | 6 / 6 | 7.000–540.000 |

[Precios, cantidades, existencias y motivo de cada oferta](catalogo-balance.csv)

## Investigación de disponibilidad comercial

El servidor aislado cargó Fabric 0.20.1, Minecraft 1.21.1 y los mods del perfil instalado de Cobbleverse. Registró 21.542 IDs de objetos y 298 contenedores de mods, incluidas bibliotecas y módulos anidados. El registro contiene 757 IDs de Cobblemon 1.8.4, 4.676 de TM Craft 1.4.19, 199 de CobbleCuisine 2.2.0-alpha1 y 213 de LumyMon 0.6.6. Los nombres de modelos por sí solos no se usaron como prueba de que se pudiera comprar o entregar un objeto. [Registro completo comprimido](registro-cobbleverse.txt.gz) · [Conteo por espacio de nombres](registro-por-namespace.tsv) · [Versiones cargadas](mods-cargados.tsv)

Se examinaron 187 archivos de mods y datapacks, 6.212 plantillas NBT y cuatro documentos de intercambios. Se extrajeron las ventas `CobbleMerchantShop`, las recetas de comerciantes vanilla que llevan `Offers.Recipes.sell` y las listas de tienda del proveedor. El resultado contiene 716 productos de venta y 80 precios de recompra, con trazabilidad al archivo de origen. Hubo cero coincidencias con las 53 ofertas seleccionadas, incluso al comparar los movimientos con sus variantes de TM Craft. La búsqueda excluye tiendas privadas, cambios de un administrador y archivos de partidas personales. El botín y la fabricación siguen siendo formas posibles de conseguir algunos productos. [Ventas extraídas](tiendas-cobbleverse.json.gz) · [SHA-256 de las fuentes comerciales](fuentes-tiendas.sha256) · [Cobbleverse](https://modrinth.com/modpack/cobbleverse/version/DxzQzMLR) · [Cobblemon](https://modrinth.com/mod/cobblemon)

## Criterios de balance

- **Colección y decoración.** El precio cubre el lote y aumenta con la rareza visual, el tamaño y el papel de la pieza en la colección. Los pines de entrada tienen 6–7 unidades y las piezas de exposición más selectas tienen 1–2.
- **Bóveda y equipamiento.** Se cobra más por usos persistentes o difíciles de sustituir. El parche de habilidad tiene una unidad por reposición. El Musgo Brillante es un consumible en lote de dos. El Amuleto Puro es reutilizable y cuesta 31.000 CD.
- **Contratos y cápsulas.** La compra garantizada tiene un coste mayor que una cápsula básica y menor que perseguir una especie concreta con tiradas repetidas. Por ejemplo, en el pool común Scyther tiene peso 1 sobre 92. Una cápsula de 7.000 CD da un gasto esperado de 644.000 CD para esa especie, frente a 42.500 CD por su contrato fijo. Los niveles, IV y probabilidades se conservan.
- **MT y degustación.** Las MT cuestan más según su influencia táctica y cada compra entrega un disco nativo listo para su uso normal. La carta gastronómica se vende por porción o lote pequeño. El banco de Cobbleverse recompra el Pastel Pokémon por 120 CD frente a los 7.400 CD de la oferta. Los demás productos seleccionados carecen de una entrada de recompra en la configuración examinada.

Son valores iniciales por oferta, calibrados con utilidad, rareza, disponibilidad y compatibilidad con el catálogo conocido. La frecuencia de reposición existente y los ajustes de precio por ID del servidor siguen aplicándose. Los ID de las ofertas conservadas tienen el mismo producto, incluidos los pines reasignados de Prize Dealer a Cashier. Las órdenes antiguas ya registradas se resuelven con el producto e importe guardados en el recibo.

## Implementación

La pantalla de comercio muestra el nombre y la especialidad del puesto. Los modelos de los productos se ven en el panel de detalle, junto con los nombres traducidos. Las ofertas de CobbleCuisine aparecen al cargar esa dependencia. Las MT usan la pila y el componente de movimiento del registro nativo de Cobblemon. La orden conserva el ID del movimiento para reconstruir la misma recompensa durante la recuperación de la compra.

## Verificación

| Entorno aislado con Java 21, Fabric y Minecraft 1.21.1 | Resultado |
|---|---:|
| JUnit | 543/543 |
| GameTests con CobbleDollars Beta 5.1 | 97/97 |
| GameTests con CobbleDollars Beta 6.1 | 97/97 |
| GameTests con Beta 5.1, CobbleCuisine 2.2.0-alpha1 y TM Craft 1.4.19 | 97/97 |

Los GameTests comprobaron las 49 y 53 ofertas según las dependencias, las seis MT con su movimiento nativo y la compra con dos jugadores, incluida la protección ante repetición y la reducción de existencias. `verifyReleaseJar` validó `casinomon-royale-1.0.0.jar` con SHA-256 `a21af4596a5292705ae2dfa441bd2e6a4228179209613c17fda8d95ee66d0d93`.

Se revisaron los ocho escaparates en español en Minecraft a 1280 × 720 y escala de interfaz 2. A 1920 × 1080, en un mundo aislado del perfil `CASINO PRUEBAS` de Modrinth App, el JAR final entregó la MT Refuerzo al comprarla. El saldo bajó de 100.000 a 89.500 CD, las existencias pasaron de 4 a 3 y la orden `native_tm_helpinghand` quedó completada con el movimiento `cobblemon:helpinghand`. Al cerrar Minecraft se restauró el JAR original del perfil y se comprobó su igualdad byte a byte. [Galería de los ocho comercios](capturas/galeria-base.jpg) · [Compra en Modrinth](capturas/modrinth-tm.webp)
