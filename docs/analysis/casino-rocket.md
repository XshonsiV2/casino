# Casino Rocket · análisis de referencia

Se inspeccionó `casinorocket-1.0.0.jar` del ZIP suministrado. Su SHA-256 es `c54e6fefc9210dd3bd31c535acfcfa6aba5df06bf50a79f573be2ff2a5d09b65`. Su SHA-512 coincide con el de la publicación oficial `cNABNHK1`. El archivo `LICENSE_casinorocket` contiene la licencia MIT y el aviso de copyright de AndrésPR de 2025. El análisis es estático y las explicaciones del flujo usan el commit contemporáneo `9acca790` del repositorio del autor. [Ficha de la versión](https://modrinth.com/mod/casino-rocket/version/1.0.0) · [Metadatos y hash oficiales](https://api.modrinth.com/v2/version/cNABNHK1) · [Código fuente de referencia](https://github.com/AndresPR512/Casino-Rocket-1.21.1/tree/9acca790f79db5686cdbb160230bf415fba387bb)

## Plataforma y arquitectura

`fabric.mod.json` declara `casinorocket` 1.0.0, entorno `*`, Minecraft `~1.21.1`, Java `>=21`, Loader `>=0.16.14`, Fabric API `*`, Cobblemon `>=1.6.1` y CobbleDollars `>=2.0.0+Beta-5.1`. Registra puntos de entrada común, cliente y generación de datos. El manifiesto del JAR registra Gradle 8.14.2, Loom 1.11.8 y el namespace intermediary. La ficha y el Gradle fuente identifican además Cloth Config 15.0.140. La inicialización carga Auto Config con un serializador Gson particionado, así que Cloth Config es una dependencia efectiva aunque falte en el manifiesto Fabric. Sus archivos en `config/casinorocket/` cubren fichas, máquinas, premios y parámetros de tragamonedas. [Dependencias de la versión](https://modrinth.com/mod/casino-rocket/version/1.0.0?dep=1) · [Configuración de Gradle](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/build.gradle)

```mermaid
flowchart LR
    subgraph Cliente
        Modelo[Modelos JSON y texturas animadas]
        Pantalla[Menús, carretes y cartas dibujados en pantalla]
    end
    subgraph Servidor
        Bloque[Interacción con el bloque]
        Entidad[Entidad de bloque y menú]
        Red[Receptores de acciones]
        Juegos[Reglas de tragamonedas y blackjack]
        Datos[Estado NBT por jugador]
        Gacha[Gachapón y monedas de ítem]
        Comercio[Comerciantes, fichas y billetes]
    end
    Bloque --> Entidad --> Pantalla
    Bloque --> Modelo
    Bloque --> Gacha
    Pantalla -->|Solicitudes C2S| Red --> Juegos --> Datos
    Juegos -->|Estado y resultado S2C| Pantalla
    Comercio -->|Ofertas NBT y canje de billetes| Economia[CobbleDollars]
    Comercio -->|Depósitos y retiros con fichas| Datos
```

### Bloques, entidades y renderizado

Hay siete clases personalizadas de bloque para juegos o canje. Son las mesas de blackjack y fichas, la tragamonedas y cuatro máquinas de gachapón (normal, Pokémon, peluches y eventos). `ModBlockEntities` registra tres entidades de bloque, `BlackjackTableEntity`, `ChipTableEntity` y `SlotMachineEntity`. Las entidades abren menús y blackjack conserva además un controlador por jugador en memoria. El gachapón opera mediante la interacción con su bloque. Se encontraron modelos horneados de Minecraft y una capa `cutout` para aparatos. La inspección de las clases y del registro de cliente no encontró un `BlockEntityRenderer` para juegos ni uso efectivo de GeckoLib. Los carretes, las cartas y la mascota de tragamonedas se dibujan en la interfaz. Los mixins y la sincronización de trajes atienden a los aldeanos decorativos. [Bloques y registro](https://github.com/AndresPR512/Casino-Rocket-1.21.1/tree/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/block) · [Inicializador de cliente](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/CasinoRocketClient.java)

| Modelo del JAR | Elementos cúbicos | Textura y UV |
| --- | ---: | --- |
| Mesa de blackjack | 17 | Atlas de 64 × 64 px. 102 caras con UV explícita en la cuadrícula de modelo de 0 a 16. |
| Mesa de fichas | 103 | Atlas de 64 × 64 px. 618 caras con UV explícita en la misma cuadrícula. |
| Tragamonedas | 17 en el modelo completo, 4 en la mitad inferior y 13 en la superior | Tiras PNG de 64 × 896 y 64 × 128 px con fotogramas de 64 × 64. `.png.mcmeta` marca 2 y 4 ticks por fotograma, respectivamente, sin interpolación. |
| Gachapón (cada variante) | 74 en el modelo completo, 14 en la mitad inferior y 60 en la superior | Texturas de 16, 32, 64 y 128 px. Las caras declaran su UV con coordenadas fraccionarias donde corresponde. |

Los modelos personalizados tienen crédito de exportación de Blockbench. Los `blockstates` giran el modelo según los cuatro rumbos y seleccionan la mitad en las máquinas de dos bloques. La animación `.mcmeta` recorre la textura del gabinete de forma independiente de cada ronda. Fuentes del JAR en `assets/casinorocket/{blockstates,models/block,textures/block}`.

### Interfaces, red y partidas

- **Menús.** Se registran seis parejas de `HandledScreen` y `ScreenHandler` para tragamonedas, ajustes de tragamonedas, depósito, retiro, blackjack y canje o monedero. Los bloques abren los menús desde el servidor mediante una fábrica de pantalla extendida. Gachapón se activa mediante interacción en el mundo. [Registro de menús](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/CasinoRocketClient.java)
- **Red.** Hay 11 peticiones de juego C2S tipadas para navegar entre menús, depositar, retirar, girar, ajustar apuesta o líneas y actuar en blackjack. Los cuatro payloads de juego S2C transmiten saldo, ajustes, resultado de giro y estado de blackjack. La apariencia de aldeanos tiene un payload S2C adicional. El servidor calcula el resultado del giro y envía la matriz de símbolos junto con el saldo. [Registro de paquetes](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/network/CasinoRocketPackets.java) · [Receptor de giro](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/network/c2s_handlers/slots/DoSpinReceiver.java)
- **Participación.** Blackjack y tragamonedas guardan un UUID de ocupación por bloque y envían el resultado o estado de juego al jugador de la sesión. El servidor admite usuarios en aparatos distintos. El código inspeccionado no muestra asientos, espectadores ni una ronda compartida entre varios usuarios de la misma mesa. [Entidades de bloque](https://github.com/AndresPR512/Casino-Rocket-1.21.1/tree/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/block/entity/custom)

### Economía y datos

- **CobbleDollars.** Para redimir billetes, `BillItem` invoca `cobbledollars give` a través de Brigadier con permisos elevados. Para vender billetes, fichas y otros ítems, las tiendas usan la profesión `cobbledollars:cobble_merchant` y generan ofertas NBT con precios como cadenas. El blackjack y la tragamonedas apuestan contra saldos internos `long`, derivados de las fichas y contabilizados por UUID en `PersistentState` del Overworld. Las monedas de gachapón son ítems separados. [Canje de billetes](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/item/custom/BillItem.java) · [Ofertas de comercio](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/villager/VillagerTradeHelper.java) · [Estado persistente](https://github.com/AndresPR512/Casino-Rocket-1.21.1/tree/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/data)
- **Datos del juego.** El JAR incluye 32 tablas de botín de bloques, 99 recetas (60 de cortapiedras, 33 con forma y 6 sin forma), 98 avances de recetas y cuatro tags de Minecraft para herramientas, muros y puestos de trabajo. Los rankings de tragamonedas, blackjack y gachapón se alimentan de datos de jugador y se publican mediante comandos. [Ficha del autor](https://modrinth.com/mod/casino-rocket)
- **Audio y traducciones.** `sounds.json` registra 21 eventos para mecánicas y música, con 21 archivos OGG y cuatro entradas `jukebox_song`. `en_us.json` es el único idioma incluido y tiene 186 claves para bloques, ítems, GUI, botones, mensajes, tooltips, sonidos, pestañas y aldeanos. Fuentes del JAR en `assets/casinorocket/{sounds,lang}` y `data/casinorocket/jukebox_song`.

## Técnicas aplicables y decisiones para Cobble Royale

1. Los JSON de bloque permiten rotar la geometría y hornear las partes fijas. Las mesas de Cobble Royale usarán modelos y texturas originales. Sus `BlockEntityRenderer` mostrarán las partes móviles de la ronda y mascotas propias en el mundo. Las fichas tendrán una función visual.
2. La fábrica de menús y los payloads tipados permiten que el servidor relacione una acción con el aparato. Cobble Royale comprobará dimensión, proximidad, ocupación y fase, y creará vistas para jugadores y espectadores con el estado que corresponda. Tendrá tragamonedas, blackjack, ambas ruletas y Texas Hold’em.
3. El giro de Casino Rocket 1.0.0 calcula el premio en el servidor y el cliente busca la posición visual correspondiente en su tira local. Los carretes se cargan desde la configuración local de cada lado, por lo que distintas configuraciones pueden producir una presentación inconsistente. El cambio publicado en el repositorio como 1.0.1 añadió sincronización y cambió la resolución visual. En Cobble Royale, los eventos de una ronda persistida fijarán el resultado y los símbolos que debe mostrar cada cliente. [Cambios de 1.0.1 en el código fuente](https://github.com/AndresPR512/Casino-Rocket-1.21.1/commit/4c8127a112444174009e4c15d8dd77b147d7a576)
4. En el canje de billetes de Casino Rocket, el comando y el consumo del ítem son pasos separados y el código no comprueba el resultado del comando antes del consumo. Los saldos NBT de juego y la ronda en memoria tampoco aportan evidencia de un registro transaccional recuperable. Cobble Royale usará el saldo de CobbleDollars con identificadores idempotentes y una política de recuperación definida en el ADR económico. [Canje de billetes](https://github.com/AndresPR512/Casino-Rocket-1.21.1/blob/9acca790f79db5686cdbb160230bf415fba387bb/src/main/java/net/andrespr/casinorocket/item/custom/BillItem.java)
5. Las 17 claves de subtítulos declaradas en `sounds.json` quedan sin correspondencia exacta en `en_us.json`. El prefijo declarado es `sounds.` y las traducciones relacionadas usan `sound.`. La referencia también incluye títulos de menús y mensajes literales. Cobble Royale comprobará la correspondencia de recursos y traducciones `en_us`, `es_es` y `es_mx`, incluidos los subtítulos. [Recursos de idioma](https://github.com/AndresPR512/Casino-Rocket-1.21.1/tree/9acca790f79db5686cdbb160230bf415fba387bb/src/main/resources/assets/casinorocket/lang)
