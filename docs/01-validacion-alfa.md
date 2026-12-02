# Validación de Cobble Royale Casino 0.1.0-alpha

La compilación de referencia usa Java 21, Gradle 8.14.3, Loom 1.13.6,
Fabric Loader 0.20.1 y Fabric API 0.116.18+1.21.1. El artefacto del build
contiene el código y los recursos del mod. Se comprobó que el JAR carece de
clases o JAR embebidos de Cobblemon y CobbleDollars.

## Compilación y pruebas

```sh
./gradlew clean build
./gradlew -Pcobblemon_release=gBW3vLC7 runGameTest
./gradlew -Pcobbledollars_release=yWsg35wD runGameTest
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
```

`clean build` ejecutó **32 pruebas JUnit**, con cero fallos, errores u omisiones.
Las pruebas cubren reglas y pagos de los cinco juegos, conservación del bote de
Texas Hold’em, paquetes, configuración, reapertura del journal, verificación
de archivos de jugador y estadísticas sin duplicados.

| Cobblemon Fabric | CobbleDollars Fabric | GameTests dedicados |
| --- | --- | --- |
| 1.8.4 | Beta-5.1 | 5 aprobados |
| 1.8.1 | Beta-5.1 | 5 aprobados |
| 1.8.4 | Beta-6 | 5 aprobados |
| 1.8.4 | Beta-6.1 | 5 aprobados |

Extracto del servidor dedicado en la compilación base.

```text
========= 5 GAME TESTS COMPLETE IN 2.267 s ======================
All 5 required tests passed :)
BUILD SUCCESSFUL in 55s
```

La raíz `build/run/gameTest/<id-Cobblemon>-<id-CobbleDollars>/reports/results.xml`
contiene el informe de ejecución de cada combinación. La prueba económica
ejecuta la reserva, verifica que sigue provisional antes del guardado
nativo, confirma el resultado, aplica el pago y recarga el saldo y el marcador
desde el NBT del jugador. Las otras pruebas verifican la colocación de los
cinco bloques, la sincronización visual y el montaje y retirada del asiento.

Nombre del artefacto `build/libs/cobble-royale-casino-0.1.0-alpha.jar`.
SHA-256 de la compilación comprobada
`22e7a134cfedeef53d06f49a2308a76b488ffc233b0e195c6132fec7c1e0f4c7`.

La compilación incluye el cliente. Los GameTests del servidor usan
jugadores de prueba integrados. Queda pendiente una sesión con varios
clientes reales y una prueba de carga sostenida con mesas concurrentes.
