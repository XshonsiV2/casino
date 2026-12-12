# Reconstrucción de Grand Royale Palace y Salon Royale

Se trabajó sobre `a1f8bb6`, la revisión de `design/v1.0.0-merchant-placement` que ya incorpora las estaciones de comerciantes en generación natural y colocación manual. La referencia gráfica del Palace guio el eje de llegada y la zonificación de las alas. Para Salon se usaron la planta del edificio existente, sus vistas históricas y sus dimensiones reales.

| Comprobación | Palace anterior | Palace nuevo | Salon anterior | Salon nuevo |
|---|---:|---:|---:|---:|
| Dimensiones X × Y × Z | 96 × 28 × 96 | 96 × 28 × 96 | 48 × 23 × 56 | 48 × 23 × 56 |
| Plantillas activas | 9 | 9 | 4 | 4 |
| Estaciones de juego | 28 | 28 | 15 | 15 |
| Tipos de juego | 17 | 17 | 8 | 8 |
| Anclajes Grand | 372 | 359 | 136 | 140 |
| Comerciantes | 8 | 8 | 8 | 8 |
| Vitrinas con figuras Pokémon | 0 | 4 | 0 | 1 |
| Celdas alcanzables con el mismo criterio BFS | 6.692 | 6.732 | 1.760 | 1.753 |

Las cifras históricas de BFS provienen del generador base. La auditoría nueva también bloquea el volumen de los comerciantes. El recuento de anclajes excluye los puestos de comerciante y las vitrinas de Cobblemon. Los puestos se construyen sobre Ateliers de un bloque con una celda frontal libre. Todas las coordenadas son locales a la plantilla mirando al norte.

## Grand Royale Palace

La recepción se dividió en dos mostradores bajos a ambos lados de un eje continuo de cinco bloques desde la entrada hasta la plaza. El ala noroeste combina banca, canje de fichas y un salón con fuente decorativa, vitrinas de Eevee y Vulpix y mobiliario de descanso. La galería noreste agrupa premios, MT, equipo de combate y la tienda de Mr. Lucky alrededor de un pasillo de cuatro bloques. Los nichos tienen acabados propios en cobre, madera y terracota. Squirtle y Growlithe señalan las vitrinas de la galería.

| Zona | Límites locales X, Z | Cambio de distribución |
|---|---|---|
| Recepción | 32–63, 10–24 | Dos mostradores y Caja a un lado del eje visual |
| Banca y salón oeste | 5–30, 10–24 | Banco, canje, fuente secundaria y exposición |
| Mercado Pokémon | 65–90, 10–24 | Cuatro Ateliers con vitrinas y acceso mediante la arquería |
| Plaza central | 32–63, 25–57 | Fuente Poké Ball, rutas radiales y paso al bar |
| Juegos rápidos | 5–30, 26–42 | Coin Flip, Chuck-a-Luck y Fan Tan |
| Cartas | 5–30, 44–60 | Blackjack, Stud, Red Dog, HiLo y Andar Bahar |
| VIP Poker | 5–30, 62–78 | Hold'em y Omaha orientados hacia diferentes lados, con salón al fondo |
| Galería de máquinas | 65–90, 26–42 | Doce máquinas en bancos enfrentados con un eje de seis bloques |
| Juegos especiales | 65–90, 44–60 | Mines, Crash, Limbo y Boule con circulación alrededor de cada mesa |
| VIP Ruletas | 65–90, 62–78 | Ruletas europea y americana con accesos diferenciados |
| Gran bar | 32–63, 58–78 | Snackmaster integrado en la barra, con asiento y pedido en puntos separados |
| Servicios y bóveda | 5–90, 80–90 | Conexión transitable a baños, almacén, sala de personal, oficina y bóveda |

[Plano cenital del Palace](evidence/venue-reconstruction/plans/palace_blueprint_topdown.png)

La plantilla de la plaza central incorpora una figura de Pikachu en Cola Férrea sobre la fuente original. [Integración y capturas de Cola Férrea](PALACE_IRON_TAIL.md).

## Salon Royale

La sección suroeste de 108 bloques entre X=3–14 y Z=44–52 tenía 100 celdas alcanzables y poca actividad de servicio. La división interior deja el servicio detrás de un tabique y abre el mercado hacia cartas por el norte y hacia el bar por el este. El nuevo paso oriental permite seguir por el corredor incluso con un jugador frente a un Atelier. Los cuatro comerciantes de especialidad comparten el pabellón. Bulbasaur marca su acceso y las piezas altas se concentran en el perímetro.

| Zona | Límites locales X, Z | Uso |
|---|---|---|
| Recepción | 3–19, 8–16 | Caja, banca y fichas en línea con un acceso propio |
| Sala de espera | 29–44, 8–16 | Asientos y mesa desplazada para acceder a los sofás |
| Cartas | 3–15, 17–42 | Cuatro mesas compactas y paso frontal hacia el mercado |
| Plaza | 16–31, 17–37 | Fuente y corredores laterales |
| Máquinas y especiales | 32–44, 17–42 | Ocho máquinas, Coin Flip y Mines |
| Bar | 16–31, 38–52 | Barra con puesto central de Snackmaster |
| Mercado | 8–15, 44–52 | Cuatro comerciantes y dos entradas de cuatro bloques |
| Servicio | 3–6, 44–52 | Servicio detrás del tabique con acceso desde el mercado |
| VIP Ruleta | 33–44, 44–52 | Ruleta europea con dos arcos de acceso desde el bar y el ala de especiales |

Se conservaron las quince estaciones de la planta boutique. Blackjack, HiLo, Red Dog y Andar Bahar comparten una misma sala y sus accesos existentes. Las máquinas enfrentadas permiten un corredor central de tres bloques. Coin Flip y Mines caben en la bahía oriental y una sola ruleta ocupa el salón VIP. Esta selección preserva espacio para el mercado, el descanso y los dos accesos del anexo.

[Plano cenital del Salon](evidence/venue-reconstruction/plans/salon_blueprint_topdown.png)

## Colisiones, interacción y persistencia

El generador usa las formas y poses por rotación de los manifiestos Grand. Comprueba solapamientos de partes, dimensiones, soportes de suelo y de pared, asientos, accesos a mesas, puestos y vitrinas. El BFS parte de la entrada con dos bloques libres de altura y toma las puertas de madera como transitables al abrirlas. Se reservan las tres celdas verticales de cada comerciante. Para las mesas especiales, quedan 19/20 posiciones libres en Chuck-a-Luck, 17/20 en Fan Tan, 25/26 en Crash y 21/26 en Boule. Los datos de alcance por celda son conservadores para modelos de colisión parcial.

| Accesibilidad comprobada | Palace | Salon |
|---|---:|---:|
| Asientos asociados a juegos | 73 | 32 |
| Asientos en mobiliario Grand | 67 | 17 |
| Sillas y bancos de un bloque | 39 | 14 |
| Tramos principales verificados | 6 | 6 |
| Destinos conectados por BFS | 20 | 11 |

Cada plantilla nueva está en `grand_v3/venue_v2/`. Las 13 rutas NBT históricas siguen empacadas para que piezas de edificios guardadas en mundos anteriores conserven su plantilla y sus estaciones. La máscara de suelo de cada edificio coincide exactamente con la histórica. La instalación manual en edificios antiguos sigue siendo explícita. El identificador estable del vendedor vincula dimensión, edificio, origen y especialidad. Las vitrinas contienen modelos de objeto de Cobblemon.

El control de calidad usa mundos aislados. El cliente vuelve a generar ambos edificios en una partida plana nueva y retira los techos de esa partida para las vistas cenitales e isométricas. La colocación mediante comandos mantiene sus permisos y confirmaciones. Los JAR de producción y de captura tienen tareas independientes.

- [Inventario, matriz de cobertura y coordenadas](evidence/venue-reconstruction/INVENTARIO.md)
- [Comparativas y capturas de Minecraft](evidence/venue-reconstruction/README.md)
