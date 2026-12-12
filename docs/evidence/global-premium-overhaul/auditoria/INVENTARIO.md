# Inventario previo al rediseño

Revisión auditada `ef339e0909003aa59362a2b6457f9cfaea0c0a89`, base de Merchant V5.0. El inventario abre los blobs de esa revisión y registra sus tamaños, identificadores Git y SHA-256. Lee Java por declaraciones y líneas, JSON por estructura, PNG por dimensiones, Ogg por firma y NBT mediante sus campos de tamaño, versión, bloques y entidades. El resultado cubre **2.407 archivos**, incluidas 149 archivos Java comunes, 38 archivos Java de cliente, 76 archivos Java de JUnit, 18 de GameTests, 1.355 modelos, 388 texturas o metadatos de textura, 13 plantillas y 16 recursos de sonido. Los tres idiomas tienen **689 claves** cada uno. La lectura estática encontró cero errores de sintaxis o firma en los recursos examinados. [Inventario por archivo](inventario-archivos.csv) · [Inventario de textos](inventario-textos.csv) · [Conteos, dependencias y NBT](inventario-resumen.json)

El punto de entrada es `CobbleRoyale` y, en el cliente, `CobbleRoyaleClient`. `TableSession` coordina los cinco motores clásicos y `MinigameSession` los doce Grand. `CasinoEconomy` conecta las sesiones con `CasinoJournal` y `CobbleDollarsAdapter`. Las ventas usan `MerchantService`, `MerchantMarket` y `MerchantOperationLedger`. Las familias de presentación son `CasinoTableScreen`, `GrandTableScreen` y `RoyaleMerchantScreen`; los dos primeros tienen adaptadores, vistas internas, acciones y estados por juego. El inventario del archivo mide cobertura estática. Detectar código obsoleto exige localizar referencias, entrada Fabric, registro, llamadas indirectas, carga de recursos o pruebas de regresión antes de retirarlo. [Mapa de motores](../../../architecture/GAME_ENGINE_MAP_V43.md) · [Persistencia comercial V5.0](../../v1.0.0-rotating-market/PERSISTENCIA.md)

## Motores y pantallas

La última matriz ejecutada de esta base incluye **551 JUnit y 98 GameTests** en cada combinación cubierta. Las verificaciones de juego que figuran abajo son criterios para el rediseño; cada cambio requiere su ejecución y capturas a las escalas indicadas. Pruebas unitarias, mundo real, cliente gráfico y carga servidor acreditan cosas distintas. [Matriz ejecutada](../../v1.0.0-rotating-market/pruebas/matriz-pruebas.json) · [Reglas del servidor](../../../GAME_RULES_V43.md) · [Auditoría por motor](../../../GAME_ENGINE_AUDIT_V43.md)

| Juego | Ruta autoritativa | Criterio de aceptación |
| --- | --- | --- |
| Tragamonedas | `SlotGame`, `SlotRules`, `TableSession` | Cinco líneas y jackpot visibles solo cuando pagan. Cuadrícula, luces del gabinete y recibo coinciden tras reiniciar. |
| Blackjack | `BlackjackRound`, `TableSession` | Mano y carta tapada coherentes, split/double financiados, botones habilitados por turno y resultado por mano. |
| Ruleta europea | `RouletteGame`, `RouletteLayout` | Las 37 casillas y sus colores corresponden con la apuesta, la rueda animada y el pago final. |
| Ruleta americana | `RouletteGame`, `RouletteLayout` | Las 38 casillas mantienen 0 y 00 distintos en tablero, rueda, historial y liquidación. |
| Texas Hold’em | `HoldemRound`, `TableSession` | Privacidad de cartas, orientación por asiento, ciegas y pozos laterales. Los empates conservan CD. |
| Cara o sello | `CoinFlipHandler`, `CoinFlipRound` | Resultado coherente con la moneda en tres vistas y una liquidación por tirada. |
| Hi-Lo | `HiLoHandler`, `HiLoRound` | Empates, escalera, retiro y cartas ocultas se comportan según el zapato y el servidor. |
| Chuck-a-Luck | `ChuckALuckHandler`, `ChuckALuckRound` | Dados visibles para todos y coincidencias privadas por asiento; un pago por jugador. |
| Red Dog | `RedDogHandler`, `RedDogRound` | Diferenciar pareja obligatoria, consecutivas y elección con intervalo. Las acciones desde otro asiento se rechazan. |
| Fan-Tan | `FanTanHandler`, `FanTanRound` | Sector visible coincide con el resto oculto. Las selecciones de otros asientos permanecen privadas. |
| Andar Bahar | `AndarBaharHandler`, `AndarBaharRound` | Bandejas alternan y la carta decisiva sigue visible en repartos largos. |
| Boule | `BouleHandler`, `BouleRound` | Sector y apuestas exteriores coinciden con la rueda y el historial; el cinco dorado se distingue. |
| Caribbean Stud | `StudHandler`, `StudRound` | Una carta pública del crupier, decisiones privadas y aviso de calificación; prueba con retiro y pago. |
| Minas | `MinesHandler`, `MinesRound` | Celdas ocultas, retiro tras acierto y visual de derrota. Rechazar doble activación y acciones desde otro asiento. |
| Limbo | `LimboHandler`, `LimboRound` | Introducción decimal localizada, objetivo válido, dial independiente de resolución y redondeo correcto. |
| Crash | `CrashHandler`, `CrashRound` | Telemetría y retiro con dos clientes. El tick del choque prevalece y no aparecen datos futuros. |
| Omaha | `OmahaHandler`, `OmahaRound` | Exactamente dos cartas privadas y tres comunes, pot-limit, empates y fichas internas reconciliados a CD. |

## Tiendas y NPC

`MerchantRegistry` registra ocho profesiones y ocho ateliers. `GrandMerchantStations` coloca ocho instancias en cada estructura. Las figuras `royale_automaton_grand` del vestíbulo constan como ensamblajes decorativos con ancla. El catálogo conserva IDs estables por artículo o variante. Con CobbleCuisine la base contiene 618 ofertas; sin él, 562. Seis cápsulas usan la única ruta de canje con recibo de reclamación. [Catálogo base](../../v1.0.0-rotating-market/catalogo-completo.csv) · [Capturas de referencia de las ocho tiendas](../../v1.0.0-rotating-market/capturas/galeria.jpg)

| NPC | Ofertas base con dependencias | Criterio de aceptación adicional |
| --- | ---: | --- |
| Cashier, Galería de pines | 119 | Imagen distinguible por especie, precio y costo de lote. |
| Chip Dealer, Atelier de diseño | 42 | Modelo y escala coherentes con el objeto colocable y su colisión. |
| Banker, Cámara acorazada | 41 | Aviso de alto impacto, stock bajo y precio en CD exactos. |
| Prize Dealer, Contratos | 200 | Especie o forma garantizada, nivel e IV coherentes con el recibo; validar espacio Pokémon. |
| TM Instructor, Salón de MT | 100 | Icono del artículo y movimiento nativo válidos sin doblar ventas de TM Craft auditadas. |
| Battle Gear, Armería | 50 | Nombre y función sin solapamiento de interfaz; entrega de la cantidad indicada. |
| Snackmaster, Mesa gourmet | 60 | Texto correcto en tres idiomas, dependencias ausentes ocultas y cuatro productos base funcionales. |
| Mr. Lucky, Cápsulas | 6 | Modelo individual por nivel, probabilidades de servidor, rotación y agotamiento. La muestra Pokémon queda identificada como ejemplo. |

Aceptación común de las ocho interfaces. Máximo seis tarjetas de oferta en una cuadrícula 3×2, stock y rareza visibles, confirmación, precio y saldo formateados, cuenta regresiva de renovación sincronizada. Probar selección, compra rechazada, inventario lleno, venta simultánea por dos puestos y reconexión. El servidor valida ciclo, permisos y cantidades. El tamaño y orientación de las vistas previas requieren casos pequeños, grandes, voladores, cuadrúpedos, regionales y shiny en cliente, con ocupación de marco medible entre 65 y 80 % en el encuadre inicial. La precisión de los ocho nombres y textos se comprueba en EN_US, ES_ES y ES_MX a 1080p, 4K y ventana pequeña.

## Edificios, audio y dependencias

| Área | Base encontrada | Criterio de aceptación después del cambio |
| --- | --- | --- |
| Grand Royale Palace | 28 raíces de juego, ocho puestos, 18 hitos de ruta; 96 × 28 × 96 según manifiesto. | Entradas y circulación con colisión comprobada; cada ancla de juego, mesa y puesto funciona en las cuatro orientaciones. |
| Salón Royale | 15 raíces de juego, ocho puestos, diez hitos de ruta; 48 × 23 × 56 según manifiesto. | Compras y juegos accesibles desde las rutas; validación en una estructura nueva y una existente. |
| Ambientación y efectos | Registro de sonido y archivos Ogg del namespace. | Evidencia de autoría/licencia, escala de volumen independiente y polifonía medida en dos juegos simultáneos. |
| Persistencia económica | `CasinoEconomy`, `CasinoJournal`, `PlayerWitness`; registro comercial separado. | Conservación exacta, cargo y entrega únicos. Chequear cierre forzado entre reserva, confirmación del proveedor, entrega y cambio de ciclo. |
| Cobblemon y Fabric | Java 21; Minecraft 1.21.1; Fabric API 0.116.18, Loader de trabajo 0.20.1, Loom 1.13.6. Cobblemon probado 1.8.4. | Recompilar y ejecutar contra instalación real. Las API internas de render y almacenamiento necesitan confirmar firma y comportamiento en el JAR soportado. |
| CobbleDollars y complementos | Beta 5.1 y 6.1 son perfiles certificados; CobbleCuisine 2.2.0-alpha1 y TM Craft 1.4.19 opcionales. | Carga base y con opciones, sin borrar configuraciones de usuario. Importes con enteros grandes y cobro sin moneda paralela. |
| Rendimiento | Informes anteriores de cliente, servidor, journal y geometría con hardware y configuraciones concretas. | Construcción, escenas, semilla, escala, clientes, shaders, hardware y parámetros constantes para comparar. Registrar p50/p95/p99, FPS y tiempos de frame, MSPT, heap y asignaciones, CPU/GPU y latencia. |

Los planos marcan las raíces del manifiesto y los puestos de taller con coordenadas locales. Las propuestas de circulación dan prioridad a los hitos existentes. En Palace, recepción → plaza central → salas por tipo de juego → bar/VIP. En Salón, recepción → plaza norte → cartas al oeste o slots al este → plaza sur → especiales, bar y ruleta VIP. Antes de mover un mueble o un taller, verificar su ancla, la transformación por orientación y cómo afecta a la franja de paso. [Puntos con coordenadas](puntos-planos.csv) · [Plano Palace](grand_royale_palace.svg) · [Plano Salón](salon_royale.svg) · [Planos arquitectónicos existentes](../../../../art/grand_v3/structures/) · [Benchmark histórico](../../../PERFORMANCE_V43_REPORT.md)

## Hallazgos con impacto de implementación

- La tienda base deja todo el surtido rotativo en lista y da acceso a más de seis productos por rol. Pasa de cuatro horas a una ventana diaria migrable sin cambiar la identidad de una orden ni reponer por cambio de cliente.
- El catálogo de datos tiene 270 filas Pokémon. El registro Cobblemon válido en las pruebas de 1.8.4 tiene 268. Mostrar la probabilidad de datos sin validarlos antes altera el denominador de dos cápsulas. [Probabilidades calculadas](probabilidades-capsulas.csv)
- En la base, los modelos de cápsula apuntaban a `item/generated`. Ese tipo sí sirve para iconos y pines. Los contenedores físicos necesitan volumen, transformaciones y comprobación en mano, suelo, marco e inventario.
- La vía de compra valida inventario de objetos y la vía de apertura comprueba equipo/PC. Existe una comprobación de capacidad sin mutación en `PokemonRewardDelivery.hasStorageCapacity`. Para incorporar el requisito de espacio Pokémon previo al cargo, aplicarlo solo a cápsulas y contratos a la vez que se conserva el chequeo durante el canje.
- La evidencia histórica compara escenarios concretos; no representa el rendimiento del rediseño. La base física disponible mide ocho pantallas comerciales y la carrera de última unidad con dos clientes, pero una reconstrucción visual de los 17 juegos necesita recorrido y capturas de esa revisión.
