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
3. Inicia el servidor para generar `config/cobbleroyale.json`. Para
   habilitar apuestas en un mundo de prueba, pon `economyEnabled` en `true`
   y reinicia. El entorno de almacenamiento necesita confirmación de archivos
   y directorios. El mod deshabilita las operaciones si no puede comprobar
   un guardado. [Persistencia y recuperación](docs/adr/002-journal-checkpoints.md).
4. Fabrica un bloque de casino o búscalo en la pestaña creativa. Haz clic
   derecho para observar la mesa. Toma asiento, escribe el importe y elige
   una acción. Los pagos se acreditan al saldo de CobbleDollars.

Los tiempos están expresados en ticks. Al cerrar las apuestas de una mesa,
el servidor comprueba las reservas del grupo en paralelo. La ronda espera
al guardado del jugador de Minecraft, que suele suceder hasta cinco minutos
después. Los premios para jugadores ausentes quedan pendientes hasta su
regreso. `/casino balance` muestra el saldo exacto y `/casino stats` muestra
los resultados registrados. `/casino admin reload` carga las reglas para
las rondas nuevas.

## Desarrollo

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
