# Aplicación de las pautas de Minecraft

La revisión parte del alfa `b76feec`. Mantiene Minecraft 1.21.1, Java 21,
Gradle 8.14.3, Loom 1.13.6, mappings Mojang, Fabric API 0.116.18+1.21.1 y
Fabric Loader mínimo 0.17.2. Registramos esta revisión contra Loader 0.20.1.
El JAR se instala en servidor y clientes. [Dependencias y versiones](analysis/cobblemon-stack.md).

## Alcance y criterios

Un jugador abre la mesa colocada, toma asiento y elige acciones según su vista
del servidor. El cierre de pantalla libera esa vista. El servidor conserva la
autoridad de la ronda y confirma los fondos con el saldo de CobbleDollars.
El cliente presenta únicamente la información pública de la mesa y la propia
de su asiento. Cada ID de registro y formato de datos conserva su significado.

| Estado | Propietario | Ciclo de vida y criterio |
| --- | --- | --- |
| Mesa y asientos | Mundo y sesión en el servidor | El bloque registra la mesa. La pose de asiento se limpia al desmontar o descargar el bloque. |
| Vista | Jugador en el servidor | Abrir otra mesa sustituye la vista. Cerrar, desconectar y cambiar de dimensión liberan la anterior. |
| Economía | Journal por mundo y NBT por jugador | Las autorizaciones, el resultado y los pagos se recuperan tras el reinicio sin volver a aplicar un marcador confirmado. |
| Render | Cliente, por entidad de bloque visible | El cliente interpola el tiempo de la fase sincronizada. El servidor decide el resultado y su duración. |

Para el servidor se fija un objetivo de permanecer por debajo de 50 ms por tick
en el escenario medido. Para una revisión de cliente a 60 FPS, 16,7 ms es el
presupuesto de cuadro. [Escenario, límites y datos](02-rendimiento.md).

Los asientos son entidades temporales. El mixin de asiento actúa al final de
`ServerPlayer.addAdditionalSaveData` y retira el registro de vehículo solo si
el jugador monta un asiento del casino. Un evento de desconexión por sí solo
dejaría fuera los autoguardados que ocurren mientras alguien está sentado.
El GameTest verifica la altura y la ausencia del asiento en el NBT.

## Evidencia por fase

| Fase | Estado | Cambio o prueba |
| --- | --- | --- |
| 01 · Arquitectura | PASS | Ciclo de vida de vista separado de asiento y de ronda. Se conservaron los formatos de guardado. |
| 02 · Fabric y Gradle | PASS | Validación del JAR remapeado, manifiesto, recursos y SHA-256 durante el build. |
| 03 · Cobblemon | PASS | El adaptador usa miembros públicos de CobbleDollars. Se comprobó la recuperación del journal con NBT temporal y el guardado nativo con GameTest. [ADR-002](adr/002-journal-checkpoints.md) |
| 04 · Gameplay | PASS | Las reglas y pagos mantienen las pruebas unitarias. Se documentó el efecto del redondeo en blackjack con 100.000 manos por perfil. [Balance](games/balance.md) |
| 05 · GUI y HUD | PASS | 132 combinaciones en JUnit. En Minecraft se abrió la mesa en español, se conservó el importe al redimensionar y se mantuvo el asiento al reabrir. [Vista compacta](media/mesa-en-ventana-compacta.webp) |
| 06 · Blockbench | PASS · codec | Cinco proyectos editables, con 60 cuboides y 360 caras conservadas al pasar por los codecs de Blockbench 5.2.4. |
| 07 · Blender | PASS | Escena editable con texturas empaquetadas y render en Blender 4.3.2. Evalúa los modelos estáticos. |
| 08 · Animación | PASS | GameTest verifica fase, resultado y duración. Una ronda de tragamonedas en el cliente verificó apertura, reserva, guardado y resultado. [Reserva real de prueba](media/reserva-en-minecraft.webp) |
| 09 · Red | PASS | Se rechazan acciones de la vista anterior. Se omiten estados idénticos y se conservan los límites del codec. [ADR-003](adr/003-red-mesas.md) |
| 10 · Rendimiento | PASS · servidor en reposo / FAIL · objetivo de cliente | Se midieron 128 mesas en un servidor dedicado y dos perfiles de cliente. p95 de 0,31–0,66 ms en servidor con mesas y de 57,88–60,96 ms en el cliente con GPU por software. [Medición](02-rendimiento.md) |
| 11 · Pruebas | PASS | 167 casos JUnit y seis GameTests por combinación. Se terminaron cuatro procesos JVM en puntos distintos de persistencia. |
| 12 · Empaquetado | PASS | JAR validado en Cloud y GitHub Actions, con el mismo SHA-256. El workflow guarda binario, huella e informes. [Distribución](#distribución) |

La revisión de Blockbench se hizo con sus codecs. El render de Blender y las
fuentes editables se describen en el flujo de arte. La prueba de cierres forzados
termina procesos JVM de prueba que usan el journal real. Los GameTests verifican
el guardado nativo del servidor con jugadores simulados. [Arte y renderizado](analysis/arte-y-renderizado.md).

La primera prueba gráfica mostró que el fondo de Minecraft desenfocaba el
panel después de dibujarlo. Se movió el dibujo al punto de entrada de fondo
de la pantalla y se repitieron apertura, redimensionado y cierre. La prueba
con 50 CobbleDollars verificó la reserva visible, el guardado nativo y el retorno
registrado tras terminar la ronda.

## Reproducción

```sh
./gradlew clean build
./gradlew verifyReleaseJar
./gradlew -PcasinoBenchmark runGameTest
./gradlew -Ploader_version=0.17.2 runGameTest
./gradlew -Pcobblemon_release=gBW3vLC7 runGameTest
./gradlew -Pcobbledollars_release=yWsg35wD runGameTest
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
```

El build guarda resultados JUnit en `build/test-results/test/` y resultados
GameTest en `build/run/gameTest/<perfil>/reports/results.xml`. El perfil opcional
usa un directorio propio. Los scripts de arte reproducen el material desde
`src/main/resources/assets/cobbleroyale`. [Flujo de arte](analysis/arte-y-renderizado.md).

## Pruebas ejecutadas

| Cobblemon Fabric | CobbleDollars | Loader | GameTests |
| --- | --- | --- | ---: |
| 1.8.4 | Beta-5.1 | 0.20.1 | 6/6 |
| 1.8.4 | Beta-5.1 | 0.17.2 | 6/6 |
| 1.8.1 | Beta-5.1 | 0.20.1 | 6/6 |
| 1.8.4 | Beta-6 | 0.20.1 | 6/6 |
| 1.8.4 | Beta-6.1 | 0.20.1 | 6/6 |

La compilación limpia de GitHub Actions del código `6e1af19` terminó con
`BUILD SUCCESSFUL`. En local pasaron las cinco combinaciones dedicadas y
los 167 casos JUnit.
Coincidieron el SHA-256 local, el generado por CI y el del JAR instalado en
un perfil limpio del cliente. El perfil abrió un mundo guardado con Fabric
API, Cobblemon 1.8.4 y CobbleDollars Beta-5.1. Al cerrar el juego sentado, el
NBT guardó la posición a ras de suelo y omitió el vehículo temporal.
[Mesa en el JAR instalado](media/mesa-jar-instalado.webp).

```text
b7c00bb5a88f5c149f4c454032210e25371a94f1d98bc6abb094f923f15b9e3a
```

[Build de GitHub Actions](https://github.com/XshonsiV2/casino/actions/runs/46898208892) ·
[Artefacto con JAR y SHA-256](https://github.com/XshonsiV2/casino/actions/runs/46898208892/artifacts/15612297790) ·
[Informes](https://github.com/XshonsiV2/casino/actions/runs/46898208892/artifacts/15612063038).

## Distribución

**Nombre** Cobble Royale Casino · **Archivo** `cobble-royale-casino-0.1.0-alpha.jar` ·
**Tipo** alfa · **Entorno** cliente y servidor

Mesas físicas de tragamonedas, blackjack, ruleta europea, ruleta americana
y Texas Hold’em para servidores Cobblemon. Las apuestas usan exclusivamente
CobbleDollars virtuales. Dependencias de distribución: Fabric API, Cobblemon y
CobbleDollars. Código bajo MIT. Arte y audio originales con derechos reservados.

El comprobante `build/libs/cobble-royale-casino-0.1.0-alpha.jar.sha256` identifica el
JAR de cada compilación. Para regresar al alfa anterior, conserva una copia del
mundo con el journal y los datos de jugador asociados y valida la versión previa
sobre esa copia. [Cambios](../CHANGELOG.md).

CurseForge exige un icono PNG cuadrado de al menos 400 × 400 px. El icono
de distribución escala el original a 512 × 512 por vecino más próximo. La ficha
de un proyecto con solo archivos alfa tiene condiciones adicionales de distribución.
[Icono del proyecto](media/icono-512.png) · [Guía de envío de CurseForge](https://support.curseforge.com/support/solutions/articles/9000199552-project-submission-guide-and-tips).

La publicación pública en Modrinth queda **BLOCKED** por su política para
proyectos compuestos principalmente con IA generativa. La revisión del proyecto
debe respetar también sus reglas de divulgación y de imágenes de ficha.
[Reglas de contenido de Modrinth](https://modrinth.com/legal/rules).
