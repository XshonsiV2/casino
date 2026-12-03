# Cobble Royale Casino

Mod para Minecraft 1.21.1 con Fabric, Cobblemon y CobbleDollars virtuales.
Incluye tragamonedas, blackjack, ruleta europea, ruleta americana y póker
Texas Hold’em. Las máquinas y mesas se colocan en el mundo y cuentan con
animación, sonido, asientos y modo espectador. Interfaz en inglés, español
de España y español de México.

## Instalación y juego

El artefacto `cobble-royale-casino` del workflow contiene el JAR remapeado y
su SHA-256. [Ejecuciones de GitHub Actions](https://github.com/XshonsiV2/casino/actions/workflows/build.yml).

1. Instala Java 21 y Fabric Loader 0.17.2 o superior. Usa Minecraft 1.21.1.
2. Instala el JAR de Cobble Royale, Fabric API, Cobblemon 1.8.x y CobbleDollars
   en los clientes y el servidor. La matriz de versiones está en el
   [análisis técnico](docs/analysis/cobblemon-stack.md).
3. Inicia el juego o servidor para generar `config/cobbleroyale.json`.
   La economía viene activada por defecto (`economyEnabled: true`) con
   liquidación instantánea durable (`settlementMode: "INSTANT"`), de modo
   que todas las mesas funcionan en cuanto CobbleDollars está instalado.
   Si prefieres esperar al guardado periódico nativo de Minecraft, cambia
   `settlementMode` a `"STRICT"`. El entorno de almacenamiento necesita
   confirmación de archivos y directorios; el mod pausa las operaciones si
   no puede comprobar un guardado. [Persistencia y recuperación](docs/adr/002-journal-checkpoints.md)
   y [Liquidación instantánea y primer uso](docs/adr/007-liquidacion-instantanea-y-primer-uso.md).
4. Fabrica un bloque de casino o búscalo en la pestaña creativa. Haz clic
   derecho para observar la mesa. Toma asiento, elige tu apuesta y juega.
   Los pagos se acreditan al saldo de CobbleDollars.

Los tiempos están expresados en ticks. Al cerrar las apuestas de una mesa,
el servidor comprueba las reservas del grupo en paralelo. En modo `INSTANT`
(por defecto), el jugador se guarda y verifica de forma durable al instante
(~1–2 ticks); en modo `STRICT`, la ronda espera al guardado periódico de
Minecraft (hasta unos cinco minutos). Los premios para jugadores ausentes
quedan pendientes hasta su regreso. `/casino balance` muestra el saldo exacto
y `/casino stats` muestra los resultados registrados. `/casino admin reload`
recarga las reglas (incluido `settlementMode` y la activación de la economía).

## Desarrollo

La [colección Art Déco](art/documentation/coleccion.md) incluye las fuentes
editables, las capturas de Minecraft y el proceso de exportación.

```sh
./gradlew build
./gradlew runGameTest
```

La matriz ejecutada y la ubicación del JAR se registran en el informe de
validación. [Validación inicial de la versión alfa](docs/01-validacion-alfa.md).

La revisión de calidad detalla la interfaz, la recuperación, los modelos
editables, el rendimiento y el empaquetado. [Pautas de Minecraft aplicadas](docs/03-calidad-minecraft.md).

La [fase de reconocimiento](docs/00-fase0-informe.md) identifica los
artefactos de referencia y sus licencias. Los JAR de terceros se descargan
desde sus distribuidores a la caché de Gradle. El ZIP de referencia y sus
archivos extraídos se mantienen en `reference/`.

El código original se distribuye bajo [MIT](LICENSE). El arte y el audio
originales se distribuyen con todos los derechos reservados.
