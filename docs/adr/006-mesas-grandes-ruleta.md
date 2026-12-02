# ADR-006 · Variantes grandes multibloque de ruleta (`5×2`)

**Estado** Implementado (Fase A4)

## Contexto

Las mesas de ruleta originales (`cobbleroyale:european_roulette` y `cobbleroyale:american_roulette`) ocupan un solo bloque con una rueda de `0,68` bloques de diámetro. En salas de casino amplias resultan pequeñas y poco legibles desde varios bloques de distancia, además de carecer de espacio físico para mostrar un paño con fichas 3D, un panel de historial y taburetes integrados. Al mismo tiempo, por compatibilidad (regla 4), no se pueden alterar los identificadores ni el tamaño de los bloques compactos ya colocados en mundos existentes.

## Opciones

| Opción | Consecuencias |
| --- | --- |
| Ampliar los bloques existentes `european_roulette` y `american_roulette` a multibloque | Rompe mundos existentes al invadir bloques adyacentes ya construidos. |
| Añadir variantes grandes multibloque con identificadores nuevos (`european_roulette_grand` y `american_roulette_grand`) y conservar las compactas | Compatibilidad total con mundos previos; ambas variantes comparten exactamente el mismo motor, protocolo y pantalla. |

## Decisión

1. **Nuevos identificadores de bloque e ítem**:
   - `cobbleroyale:european_roulette_grand`
   - `cobbleroyale:american_roulette_grand`
   - Las variantes compactas (`european_roulette`, `american_roulette`) permanecen intactas y abren exactamente la misma pantalla renovada de ruleta.

2. **Estructura multibloque con un único `BlockEntity`**:
   - La mesa ocupa `5` bloques de ancho por `2` de fondo (`wheel_fl/fr/bl/br` a la izquierda para la rueda de `2×2` bloques, y `felt_f1..f3/b1..b3` a la derecha para el paño de `3×2` bloques), más hasta `6` taburetes integrados (`stool_0`..`stool_5`) colocados automáticamente en las posiciones libres alrededor del frente y el extremo derecho.
   - Solo la pieza controladora (`part=wheel_fl`) crea un `CasinoBlockEntity`. Las 15 piezas secundarias son estados de bloque ligeros sin `BlockEntity`, por lo que no añaden sobrecoste de ticks en el servidor.
   - Cada parte secundaria conoce su desplazamiento local en `GrandRoulettePart`, de modo que el clic derecho delega al controlador en O(1); hacer clic derecho sobre un taburete sienta al jugador en ese asiento concreto (`seatIndex` 0..5) y abre la mesa. Romper cualquier parte desmonta limpiamente todo el multibloque soltando un único ítem en supervivencia.

3. **Renderizado 3D compartido (`CasinoTableRenderer`)**:
   - `shouldRenderOffScreen` devuelve `true` para mesas grandes a fin de evitar que la frustum culling oculte la mesa cuando el bloque controlador sale del borde de pantalla.
   - La rueda mide `1,80` bloques de diámetro (legible a más de 8 bloques de distancia), gira con bola en sentido contrario y frena en la casilla confirmada.
   - El paño `3×2` coloca las pilas de fichas 3D usando las coordenadas normalizadas de `RouletteBoardGeometry.normalized(...)`, sincronizadas mediante el `BlockEntity` (`RouletteChips` y `RouletteHistory`).
   - El marcador luminoso sobre el número ganador y el panel trasero con las últimas 12 salidas se renderizan a brillo completo (`LightTexture.FULL_BRIGHT`), acompañados de la mascota crupier animada.

## Consecuencias

- Las construcciones existentes siguen funcionando sin migración de bloques.
- El rendimiento de 128 mesas en reposo en el servidor se mantiene dentro del presupuesto porque las partes secundarias no crean entidades de bloque ni registran tickers.
- En el cliente, los segmentos del aro de la rueda grande (`GRAND_RIM`) y las geometrías normalizadas (`EURO_BOARD`, `AMER_BOARD`) se precalculan una sola vez de forma estática.
