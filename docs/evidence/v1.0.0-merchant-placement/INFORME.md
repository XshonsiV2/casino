# Merchant V4.2

Base auditada `c0ad9503d16d3d274d1180efdee82f8b63e9f1fb`. Minecraft 1.21.1, Fabric Loader 0.20.1, Cobblemon 1.8.4 y Java 21. Fecha de QA 10 de diciembre de 2026.

## Ofertas, precios y duplicados

La [matriz completa](auditoria-ofertas.csv) registra las 161 ofertas por ID. Incluye el artículo, la cantidad, el coste exacto en CD o recursos, el stock, la dependencia y los estados de los tres perfiles. Se extrajo con `MerchantCatalog` y el registro de ítems de Minecraft en ejecución. Los resultados base coinciden fila por fila con un segundo volcado de un cliente sin opcionales. Las 131 filas del catálogo de referencia se complementan con 6 trueques, 6 contratos y 18 ofertas de objetos nativos.

| Comerciante | Base | Con opcionales | Cobbleverse | Rango base CD por oferta | Rango con opcionales CD por oferta | Trueques base |
|---|---:|---:|---:|---:|---:|---:|
| Cashier | 10 | 10 | 1 | 500–18.000 | 500–18.000 | 0 |
| Chip Dealer | 10 | 10 | 0 | 2.000–10.000 | 2.000–10.000 | 0 |
| Banker | 14 | 14 | 4 | 12.000–250.000 | 12.000–250.000 | 0 |
| Prize Dealer | 24 | 24 | 24 | 8.000–250.000 | 8.000–250.000 | 3 |
| TM Instructor | 10 | 24 | 14 | 15.000–200.000 | 1.000–200.000 | 0 |
| Battle Gear | 30 | 30 | 4 | 500–20.000 | 500–20.000 | 3 |
| Snackmaster | 8 | 31 | 26 | 800–3.000 | 800–1.000.000 | 0 |
| Mr. Lucky | 18 | 18 | 8 | 2.000–2.500.000 | 2.000–2.500.000 | 0 |
| **Total** | **124** | **161** | **81** | | | **6** |

El precio mostrado es por lote. La interfaz Royale aplica el mismo precio y acceso por oferta a cualquier nivel y perfil de jugador. El saldo y el stock restante pueden impedir una compra. La configuración del servidor admite precios por ID de oferta, puertas para CD, Pokémon y trueques, y activación por comerciante. La matriz usa los valores predeterminados auditados. El perfil opcional añade TM Craft 1.4.19 y CobbleCuisine 2.2.0-alpha1. La configuración local de un servidor puede diferir.

Los nombres de las antiguas filas de fichas, billetes y efectivo son identificadores históricos. Las recompensas actuales son los objetos concretos de `provider_price_replacements.json`. Por ejemplo, `ref_011_chip_dealer_basic_chip` entrega una `cobblemon:poke_ball` por 2.000 CD. Las seis conversiones vigentes son unidireccionales. Battle Gear acepta 2 esmeraldas por 4 bayas Zidra, u 8 esmeraldas por una Cinta Fuerte o unas Gafas Especiales. Prize Dealer acepta 6 diamantes por un Fósil Helix o un Fósil Domo, y 10 por un Ámbar Viejo. Cada fila documenta su cantidad y moneda efectiva.

El contraste abarcó el `default_shop.json`, `bank.json` y las ofertas `CobbleMerchantShop` de los NBT de las tiendas del perfil local de Cobbleverse. La [huella de fuentes](fuentes-cobbleverse.sha256) identifica la revisión de los datapacks y configuraciones examinados. Se omitieron **80 filas** que entregaban los mismos productos sin variantes de componentes. El filtro se activa con los marcadores `cobbleversebadges` y `lumymon`, cubre tanto la interfaz Royale como el registro de trueques vanilla, y se comprobó con los dos mods cargados. Chip Dealer queda como puesto decorativo en ese perfil. La coincidencia de un objeto en botín se documenta aparte, con una fuente por fila. El botín aleatorio de exploración y la compra con precio fijo tienen rutas distintas. El inventario de tiendas comparado corresponde a la revisión documentada del pack. [Ficha oficial de Cobbleverse](https://modrinth.com/modpack/cobbleverse)

### Balance pendiente

El CSV marca 78 casos para revisión según la diferencia con el menor precio unitario comparable del pack, una diferencia absoluta de al menos el 50 % o un coste de al menos 500.000 CD. Una Poké Ball cuesta 2.000 CD en Royale y desde 300 CD en la muestra de Cobbleverse, una diferencia del 566,67 %. La Piedra Lunar cuesta 20.000 CD frente a 3.000 CD, una diferencia del 566,67 %. El curry de legumbres de Snackmaster cuesta 1.000.000 CD con CobbleCuisine y requiere medir ingresos y disponibilidad para interpretar ese importe. Ninguna compra directa comparable alcanza un retorno del 100 % al cruzarla con la recompra del banco de la configuración observada. Es una comparación entre perfiles con requisitos de acceso distintos. Los precios del catálogo conservan los importes del commit base.

## Cápsulas y contratos Pokémon

[Las seis cápsulas](capsulas.csv) entregan una unidad física por compra y un Pokémon por canje. `common` cuesta 5.000 CD, `uncommon` 35.000, `rare` 150.000, `ultrarare` 750.000, `legendary` 2.500.000 y `bonus` 25.000. El pool validado tiene 268 entradas. Se excluyen `alolan_pikachu` por carecer de esa forma y `netherite_gholdengo` porque el registro de referencia carece de esa especie. Los seis contratos del Prize Dealer fijan la especie. Eevee cuesta 75.000 CD, Scyther 65.000, Dratini 120.000, Rotom 180.000, Ditto 220.000 y Porygon 250.000.

`MerchantService` prepara la recompensa antes del débito y conserva la orden, el pago y el recibo de entrega de inventario. La cápsula o el contrato se canjean después con clic derecho. Al canjear, el servidor crea de forma exclusiva y sincroniza un recibo por UUID de compra en `data/cobbleroyale_merchants/pokemon_claims/` antes de insertar el Pokémon en el almacenamiento nativo. El bloqueo es por mundo y compra, incluso si el objeto pasa a otro jugador o el Pokémon se libera. Los recibos incluyen el UUID del jugador que inició el canje.

Si el guardado de Cobblemon queda en estado incierto tras crear el recibo, el canje se bloquea para revisión administrativa. Cobblemon y el recibo son dos persistencias independientes. Una interrupción en esa ventana puede dejar una compra pendiente de revisión, por lo que se debe conservar el recibo y verificar el historial de la orden y del Pokémon antes de compensarla. Para objetos anteriores a esta versión, el primer intento puede incorporar el recibo si el Pokémon original todavía está en el equipo o el PC. Un canje histórico que ya perdió toda huella en ese almacenamiento no se puede reconstruir a partir de la cápsula o el contrato.

## Distribución física

Cada origen es la esquina de la estructura con el nivel del suelo en `y=0`. Las coordenadas son del Atelier. El aldeano aparece centrado en la columna, por encima de la mesa, con la profesión registrada y la misma orientación. Los nombres reutilizan las traducciones `en_us`, `es_es` y `es_mx`. Las posiciones se comprobaron en los NBT activos contra el suelo, el espacio superior y el acceso frontal. Los edificios carecen de arena de combate y sala de entrenamiento propias. Los servicios correspondientes aprovechan zonas contiguas a las salas de juego y de espera.

| Comerciante | Grand Royale Palace (x, y, z) | Ubicación y frente | Salon Royale (x, y, z) | Ubicación y frente |
|---|---|---|---|---|
| Cashier | (44, 1, 14) | Recepción, N | (12, 1, 10) | Recepción, N |
| Chip Dealer | (66, 1, 30) | Acceso a tragamonedas, O | (38, 1, 17) | Acceso a tragamonedas, S |
| Banker | (16, 1, 17) | Salón de espera oeste, E | (9, 1, 16) | Antesala oeste, E |
| Prize Dealer | (74, 1, 14) | Vitrinas de la galería este, S | (41, 1, 13) | Trofeos de espera este, O |
| TM Instructor | (76, 1, 16) | Salón de espera este, O | (31, 1, 15) | Salón de espera este, E |
| Battle Gear | (74, 1, 52) | Juegos especiales, S | (35, 1, 35) | Juegos especiales, N |
| Snackmaster | (44, 1, 66) | Bar, E | (23, 1, 43) | Bar, N |
| Mr. Lucky | (86, 1, 65) | Acceso a ruleta VIP, O | (41, 1, 43) | Acceso a ruleta VIP, O |

En generación natural, se colocan las estaciones al terminar el segmento NBT que contiene la columna, dentro del chunk que se está generando. El origen y la rotación normalizada son los mismos que usan las plantillas. Las piezas históricas deserializadas conservan su comportamiento original. La colocación manual que ya usa el proyecto incluye las mesas y aldeanos en la misma operación con rollback.

En un casino existente, un administrador puede ejecutar `/casino admin structure merchants <casino> <x> <y> <z> <rotation>`. Usa `grand_royale_palace` o `salon_royale`, la coordenada del origen del edificio en el piso y `NONE`, `CLOCKWISE_90`, `CLOCKWISE_180` o `COUNTERCLOCKWISE_90`. El comando requiere el permiso configurado para administrar estructuras. Comprueba la recepción y los espacios cargados. Devuelve `PLACED`, `PRESENT`, `OBSTRUCTED` o `UNLOADED` por puesto. Puede repetirse tras cargar los chunks o despejar manualmente un puesto. Los NPC instalados usan un UUID determinista por dimensión, edificio, origen y rol. El comando deja en su sitio los bloques y aldeanos existentes.

## Evidencia

- [Capturas del cliente Minecraft](capturas/) con las 16 estaciones en los dos edificios de un mundo plano aislado, colocados con el flujo manual de producción.
- [Pruebas, entorno y artefacto](PRUEBAS.md).
