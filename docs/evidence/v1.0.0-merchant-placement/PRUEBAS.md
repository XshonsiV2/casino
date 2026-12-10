# Pruebas y artefacto de Merchant V4.2

## JUnit y GameTests

Se ejecutaron las suites en copias aisladas con Java 21, Gradle 8.14.3 y Minecraft 1.21.1. El commit de partida contenía 542 pruebas JUnit y 94 GameTests por perfil. Se conservó cada prueba heredada y se añadieron tres GameTests. Cubren la colocación por segmentos en ambos edificios rotados, la actualización de una estructura histórica con un bloque del jugador en un puesto y los intentos de canje de una cápsula y un contrato tras retirar el Pokémon del almacenamiento original.

| Suite | Resultado | Evidencia |
|---|---:|---|
| JUnit | 542/542 | [Recuento de Gradle](pruebas/junit.txt) |
| GameTests con CobbleDollars Beta 5.1 | 97/97 | [XML](pruebas/gametest-base.xml) |
| GameTests con Beta 5.1 y los dos opcionales | 97/97 | [XML](pruebas/gametest-optional.xml) |
| GameTests con CobbleDollars Beta 6.1 | 97/97 | [XML](pruebas/gametest-beta61.xml) |

```sh
./gradlew --offline test runGameTest verifyReleaseJar
./gradlew --offline -Pcobbledollars_release=NQdxKsW7 runGameTest
./gradlew --offline -I docs/evidence/v1.0.0-merchant-placement/pruebas/dependencias-opcionales.init.gradle \
  "-PmerchantQaModsDir=/ruta/al/directorio/mods" runGameTest
```

El tercer comando usa TM Craft 1.4.19+1.8.4 y CobbleCuisine 2.2.0-alpha1 con Beta 5.1. El contraste de Cobbleverse se ejecutó aparte con esas dependencias y con los marcadores LumyMon 0.6.6 y Cobbleverse Badges 1.3. Verificó los 161 estados del catálogo sin cargar otros mods del pack. El catálogo base se volvió a volcar desde un cliente sin opcionales.

## Cliente de juego

Se inspeccionaron ambos casinos en Minecraft 1.21.1 a 1280 × 720 y 1600 × 900. La [galería](capturas/galeria.jpg) y las 16 capturas individuales a 1600 × 900 documentan la ubicación de cada aldeano y su Atelier. Los edificios se colocaron con `GrandStructurePlacer` en un mundo plano nuevo.

Se cargó el JAR de entrega en el perfil **CASINO PRUEBAS** de Modrinth App, en una copia exclusiva del mundo de QA. Se comprobó la coexistencia de Daily Quest 1.2.0, Fabric, Cobblemon 1.8.4 y CobbleDollars Beta 6.1. A 1920 × 1080 se revisó el [cajero del Salon](capturas/modrinth_salon_cashier.webp), la apertura de su comercio y la [compra de una cápsula común](capturas/modrinth_compra_capsula.webp). La compra pasó de 100.000 a 95.000 CD de prueba, bajó el stock de 16 a 15 y escribió una orden `COMPLETED` por una cápsula. El canje consumió la unidad y entregó un Scyther de nivel 10 al equipo con su recibo por UUID de compra. El comando de actualización reportó los ocho puestos del Salon como `PRESENT`. Tras cerrar y volver a cargar el mundo, un segundo intento con el mismo UUID de compra fue rechazado. Al terminar se restauró el JAR anterior del perfil. El mundo `Merchant V4.2 JAR QA` queda disponible como copia aislada. [Registro de la sesión](pruebas/modrinth.txt)

## JAR

[Descargar JAR](casinomon-royale-1.0.0-merchant-v4.2-test.jar) · [SHA-256](SHA256SUMS)

`verifyReleaseJar` validó el artefacto remapeado y su manifiesto. La comprobación incluye que el JAR excluya las clases de JUnit, GameTests y el cliente de QA.

```sh
sha256sum -c SHA256SUMS
```
