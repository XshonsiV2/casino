# Exclusividad y balance del mercado nativo

Las cinco especialidades de esta auditoría suman **451 ofertas con CobbleCuisine** y **395 sin esa dependencia**, incluidas las ofertas conservadas. Las seis cápsulas, los pines y la decoración se contabilizan en la documentación general del mercado.

| Especialidad | Ofertas nuevas | Total | Meta | Selección |
|---|---:|---:|---:|---|
| Banker | 35 | 41 | 70 | Fósiles, mentas con efectos estadísticos, moldes y objetos de crianza y evolución |
| Prize Dealer | 194 | 200 | 200 | 172 especies o formas base nuevas y 22 variantes regionales, más seis contratos existentes |
| TM Instructor | 94 | 100 | 100 | MT nativas de posicionamiento, apoyo, cobertura y control |
| Battle Gear | 44 | 50 | 80 | Accesorios equipables, rocas de clima, equipo de EV y bayas de combate |
| Snackmaster | 53 | 4 / 60 | 60 | Cuatro productos base y 56 platos y bebidas con CobbleCuisine |

[Catálogo nativo y matriz de exclusividad](catalogo-nativo.csv) · [Ofertas JSON](../../../src/main/resources/data/cobbleroyale/merchants/rotating_native_offers.json) · [Fichas de los contratos](../../../src/main/resources/data/cobbleroyale/merchants/rotating_contracts.json)

## Fuentes y alcance

El cruce usa los 21.542 objetos registrados en el servidor del perfil Cobbleverse 1.0.0, los 716 productos de venta y 80 valores de recompra extraídos de ese perfil. Se abrieron los 187 archivos de mods y datapacks para comprobar rutas de recetas y etiquetas. La matriz distingue cada MT por movimiento y también comprueba los alias de TM Craft. Las MT nuevas aparecen en las definiciones nativas y en al menos un conjunto de compatibilidades de especies del JAR. [Registro de ítems](../v1.0.0-merchant-specialties/registro-cobbleverse.txt.gz) · [Ventas y recompras](../v1.0.0-merchant-specialties/tiendas-cobbleverse.json.gz) · [Cobblemon 1.8.4](https://wiki.cobblemon.com/index.php?title=1.8.4) · [CobbleCuisine 2.2.0-alpha1](https://modrinth.com/project/dlx62Wp3/version/TrpdaPfQ)

La comprobación de contratos abarcó 6.212 plantillas NBT y 182 documentos de NPC, tiendas y funciones. La búsqueda de marcadores de venta directa, intercambio o comandos de entrega de Pokémon en esos archivos no produjo coincidencias. Las especies están implementadas y tienen resolver visual en el JAR de Cobblemon. Las 22 formas regionales tienen aspecto definido y variante visual. El estado de servidores privados, tiendas configuradas por administradores y comercio entre jugadores depende de cada partida.

Banker excluye las gemas y piedras vendidas en Cobbleverse, los bloques convertibles de materiales comunes, los controles administrativos y los desbloqueos de jefes. Battle Gear tiene 83 coincidencias entre las 106 entradas de la etiqueta base de equipamiento. Las entradas restantes sin usar de esa etiqueta son utilidades de amistad o salida de encuentros, un objeto vanilla y dos referencias a grupos de ítems ya cruzados. Las megaevoluciones y artefactos de invocación de otros mods conservan sus vías de progresión. CobbleCuisine incorpora platos con recetas activas y efectos o ingredientes distintos. Se excluyeron los productos retirados, los ingredientes comunes y las variantes de apariencia. Las bongurchatas en bruto requieren datos de mejora de montura que se añaden al cocinarlas. [Bayas de Cobblemon](https://wiki.cobblemon.com/index.php/Berry) · [Bongurchatas](https://wiki.cobblemon.com/index.php/Aprijuice)

## Economía

- **Contratos.** Los nuevos Pokémon tienen nivel 13–20 e IV 9–15 por estadística. Se excluyeron legendarios, míticos, ultraentes y formas de desbloqueo especial. Los precios van de 21.500 a 66.300 CD según los atributos, la utilidad y la forma. Los contratos épicos tienen dos unidades por ciclo. Para los 98 contratos nuevos con variante exacta en el catálogo de cápsulas, el mayor precio contractual representó el 19,4 % del gasto esperado en cápsulas. La comparación nominal usa «precio por peso total, dividido por peso de la variante», antes de filtrar las filas inválidas de las cápsulas. El stock por ciclo afecta el tiempo de búsqueda. [Auditoría de las seis cápsulas](../v1.0.0-merchants/pokemon_validation/pokemon_rewards_proposal.json)
- **Fósiles y equipamiento.** Los fósiles de Galar se venden como piezas individuales que necesitan otra mitad. Los precios de objetos de uso persistente superan los de los consumibles. Las bayas conservan sus usos nativos de siembra y fabricación. La mayor exposición en los datos es la Baya Ziuela. El techo optimista de conversión es de 1.500 CD sobre 6.600 CD por lote, aun valorando en cero los otros ingredientes y asumiendo que un solo objeto comprado basta para usar cada receta.
- **MT y cocina.** Los precios de las nuevas MT reflejan sus insumos, el desbloqueo del disco, su potencia y la utilidad de control. La carta usa el número de grupos de ingredientes y una prima para las preparaciones de mayor valor. Los platos se entregan sin condimentos añadidos. Hay dos reventas directas en las cinco especialidades, la Poké Tarta por 120 CD y el Mochi de patata por 25 CD por unidad. Sus precios en Royale son 7.400 CD y 2.750 CD por dos piezas, respectivamente.

Se examinaron 11.929 documentos de recetas y 1.395 de etiquetas. Se indexaron 11.661 recetas con una salida declarada. El cálculo sigue hasta dos conversiones por oferta. La cría, el botín aleatorio, el comercio entre jugadores y las recetas dinámicas sin salidas declaradas en JSON quedan fuera de esa estimación. [Resultados](balance-nativo.json) · [Conversiones por oferta](conversiones-nativas.csv) · [Script reproducible](auditar-nativos.py)
