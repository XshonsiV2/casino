# Rendimiento de mesas y cliente

**Resultado** PASS para el escenario de reposo. La prueba dedicada registró
1 200 ticks completos en seis ventanas. Todos estuvieron por debajo del
presupuesto de 50 ms por tick en esta ejecución.

## Reproducción

Con Java 21 y las dependencias fijadas en el repositorio.

```sh
./gradlew --console=plain -PcasinoBenchmark runGameTest
```

La prueba añade `casinoidlebenchmark.paired_ticks` al servidor GameTest.
El log está en `build/run/gameTest/benchmark/PdOzYHKU-cqsHXSXe/logs/latest.log`
y el resultado JUnit XML está en `reports/results.xml` dentro del mismo
directorio de ejecución. Busca `Casino benchmark pair=` para recuperar
los datos. El comando estándar `./gradlew runGameTest` incluye el conjunto
funcional.

La arena plana de GameTest tiene semilla 0 y las reglas de prueba de
Minecraft, que deshabilitan generación de criaturas, clima y ticks
aleatorios. Se colocan 128 bloques en dos niveles de la misma zona de
8 × 8. La comparación alterna cuarzo y bloques de casino en las mismas
coordenadas. Los cinco tipos de mesa rotan en la colocación. Se comprueba
que cada bloque esté en un chunk que procesa ticks. El mismo proceso de
servidor ejecuta los tres pares en orden base/mesas, mesas/base y base/mesas.

Cada ventana empieza con 150 ticks de calentamiento y recoge 200 muestras.
Se usa el último tick concluido de `MinecraftServer.getTickTimesNanos()`,
tal como se registra en `MinecraftServer.tickServer` de 1.21.1. Se excluyen
las colocaciones y las transiciones entre ventanas. Los percentiles usan
el rango entero superior. La prueba comprueba la arena y la lectura de
muestras. El presupuesto de 50 ms se interpreta en el informe.

## Medición del 2 de diciembre de 2026

Linux x86_64 en Intel Xeon Platinum 8573C, con cuota efectiva de dos CPU y
8 GiB de memoria para el contenedor, Java Temurin 21.0.13.1+2 y heap máximo
de 2 048 MiB. Minecraft 1.21.1, Loader 0.20.1, Fabric API 0.116.18+1.21.1,
Cobblemon Fabric 1.8.4 y CobbleDollars Beta-5.1. Pasaron los seis GameTests
de la ejecución, incluido el de medición.

| Par | Escenario | p50 MSPT | p95 MSPT | p99 MSPT | Máximo MSPT | Heap al cerrar MiB |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 1 | Base | 0,4073 | 0,6671 | 0,9144 | 2,3639 | 861 |
| 1 | 128 mesas | 0,4092 | 0,6577 | 0,8131 | 19,3358 | 870 |
| 2 | Base | 0,1465 | 0,2668 | 0,3213 | 0,3943 | 882 |
| 2 | 128 mesas | 0,2618 | 0,4140 | 0,6627 | 0,7523 | 876 |
| 3 | Base | 0,1521 | 0,3087 | 0,4018 | 0,4706 | 887 |
| 3 | 128 mesas | 0,1746 | 0,3059 | 0,4372 | 7,0000 | 892 |

Se observaron cero recolecciones de basura de la JVM durante las seis
ventanas. El p95 de las mesas osciló entre 0,3059 y 0,6577 ms. La diferencia
con la base cambió entre pares. Los números describen esta ejecución
compartida y el heap corresponde a todo el servidor dentro de cada ventana.

## Cobertura

La base ya carga el mod y las dependencias. Mide el efecto de colocar mesas
inactivas en ese mismo servidor. No hubo jugadores, asientos ocupados,
rondas activas ni reservas durante la medición. El servidor GameTest ejecuta
los ticks sin la espera de un servidor normal. El informe compara el tiempo
de procesamiento por tick con el presupuesto de 20 TPS.

Quedan pendientes la carga con espectadores y mesas activas, las esperas
de red y guardado, el perfil de asignaciones y CPU, y el tiempo de cuadro
del cliente con mods de renderizado.


## Cliente en Minecraft

Se midieron dos ventanas de diez segundos con F3 + L a 1120 × 630, escala
de interfaz 2, renderizado por software llvmpipe, límite de 60 FPS y distancia
de renderizado de cuatro chunks. El mundo plano tenía cinco bloques de casino
colocados y las dos ventanas mantuvieron la misma cámara. En la segunda se
abrió la pantalla de tragamonedas al comienzo, así que su muestra incluye
la transición. Se leyó `ticktime` de `client/metrics/ticking.csv` en los perfiles
generados por Minecraft y se convirtió a milisegundos. [Muestras](media/perfil-cliente.csv).

| Estado | Muestras | p50 (ms) | p95 (ms) | p99 (ms) | Máximo (ms) |
| --- | ---: | ---: | ---: | ---: | ---: |
| Mesa cerrada | 331 | 24,67 | 57,88 | 79,80 | 133,74 |
| Pantalla abierta | 286 | 31,10 | 60,96 | 73,57 | 84,80 |

**FAIL** para el presupuesto de 16,7 ms en este escenario virtual. Estos datos
cubren una muestra por estado con GPU por software. El coste no permite
aislar el panel del resto del cuadro. Quedaron pendientes la repetición con
hardware gráfico y un escenario de carga multijugador.

---

## Comparación Next-Gen (Fase 0 vs Fase 6/8 — 2 de diciembre de 2026)

Misma máquina (Linux x86_64, 12 CPUs, Temurin Java 21.0.13.1+2-LTS, Minecraft
1.21.1, Fabric Loader 0.20.1, Cobblemon 1.8.4, CobbleDollars Beta-5.1),
ejecutando `./gradlew --console=plain -PcasinoBenchmark runGameTest`.

### 1. Comparación pareada antes/después (128 mesas inactivas, 0 GC)

| Par | Fase 0 p95 (ms) | Fase 8 p95 (ms) | Fase 8 máx. (ms) | Fase 8 Heap MiB | GC |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 (128 mesas) | 0,2440 | 0,1657 | 0,2096 | 1 021 | 0 |
| 2 (128 mesas) | 0,2071 | 0,1971 | 0,2569 | 1 029 | 0 |
| 3 (128 mesas) | 0,1128 | 0,1688 | 0,1891 | 1 045 | 0 |

### 2. Matriz de escalado con reloj visual activo (`casinoidlebenchmark.scaling_1_16_64_128`)

| Mesas activas | Muestras | p50 MSPT (ms) | p95 MSPT (ms) | p99 MSPT (ms) | Máx. MSPT (ms) | Heap MiB | GC |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 100 | 0,1771 | 0,2577 | 0,3299 | 1,1042 | 1 570 | 0 |
| 16 | 100 | 0,1364 | 0,2023 | 0,2602 | 0,3732 | 1 574 | 0 |
| 64 | 100 | 0,1212 | 0,1919 | 0,2215 | 0,2418 | 1 578 | 0 |
| 128 | 100 | 0,1191 | 0,2111 | 0,2404 | 0,2431 | 1 582 | 0 |

Todos los escenarios se mantienen por debajo de `0,26 ms` en p95 (< 0,6 % del
presupuesto de `50 ms` por tick a 20 TPS) con cero recolecciones de basura.

---

## Comparación Final de Integración — Antes vs Después (1 / 10 / 50 / 100 mesas)

Misma máquina (Linux x86_64, 12 CPUs, Temurin Java 21.0.13.1+2-LTS, Minecraft
1.21.1, Fabric Loader 0.20.1, Cobblemon 1.8.4, CobbleDollars Beta-5.1),
ejecutando `./gradlew -PcasinoBenchmark=true runGameTest` antes y después de las
optimizaciones de integración (`TableSession.tick()` con guarda de reposo,
eliminación de emisores educativos por snapshot, cachés sin asignación en
`CasinoTableRenderer` y `RouletteTableView`, y omisión de `shouldRender()` en
mesas de cartas inactivas).

### 1. Matriz de escalado `1 / 10 / 50 / 100` mesas (`casinoidlebenchmark.scaling_1_10_50_100`)

| Mesas | Antes p50 (ms) | Después p50 (ms) | Antes p95 (ms) | Después p95 (ms) | Antes máx. (ms) | Después máx. (ms) | GC |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 0,2411 | 0,1269 | 0,4169 | 0,3821 | 1,6745 | 1,7391 | 0 → 0 |
| 10 | 0,1586 | 0,1110 | 0,2391 | 0,1547 | 0,2791 | 0,7343 | 0 → 0 |
| 50 | 0,2086 | 0,1074 | 0,2470 | 0,1424 | 0,2877 | 0,1769 | 0 → 0 |
| 100 | 0,1886 | 0,0985 | 0,3476 | 0,1438 | 0,9699 | 0,1820 | 0 → 0 |

### 2. Comparación pareada con 128 mesas inactivas (`casinoidlebenchmark.paired_ticks`)

| Par | Escenario | Antes p50 (ms) | Después p50 (ms) | Antes p95 (ms) | Después p95 (ms) | GC |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 1 | 128 mesas inactivas | 0,1651 | 0,1026 | 0,2176 | 0,1359 | 0 → 0 |
| 2 | 128 mesas inactivas | 0,1484 | 0,1002 | 0,2682 | 0,1226 | 0 → 0 |
| 3 | 128 mesas inactivas | 0,1468 | 0,0980 | 0,2296 | 0,1260 | 0 → 0 |

Con 100 mesas el p95 cayó un **58,6 %** (`0,3476 ms → 0,1438 ms`, menos del
`0,29 %` del presupuesto de `50 ms` por tick a 20 TPS) y con 128 mesas inactivas
el p95 se mantiene en `0,1226–0,1359 ms` con **0 GC**. Los 6 bloques decorativos
Art Déco no asignan `BlockEntity` (`0 ms` de tick de servidor y `0` draw calls
de `BlockEntityRenderer`).

---

## Benchmarks de Endurecimiento de Producción (`engineering/production-hardening` — 3 de diciembre de 2026)

Misma máquina (Linux x86_64, 12 CPUs, Temurin Java 21.0.13.1+2-LTS, Minecraft
1.21.1, Fabric Loader 0.20.1, Fabric API 0.116.18, Cobblemon 1.8.4,
CobbleDollars Beta-5.1), midiendo `./gradlew -PcasinoBenchmark=true runGameTest`
**antes** (`bf1d40d`) y **después** de:
- ruta rápida sin trabajo en reposo en `CasinoEconomy.tick()` (evita consultas al hilo del journal cuando no hay operaciones pendientes),
- evaluador directo O(N) sin asignaciones en `PokerHandRank.bestScoreOf(...)` para rollouts Monte Carlo de IA,
- caché de instancias `ProfilePokerAgent` por perfil y `pruneViewers()` sin asignaciones innecesarias.

### 1. Escalado de mesas en servidor (`1 / 10 / 50 / 100 / 250` mesas, con precalentamiento JIT)

| Mesas | Antes p50 (ms) | Después p50 (ms) | Antes p95 (ms) | Después p95 (ms) | Después p99 (ms) | Después máx. (ms) | TPS | Heap MiB | GC |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 0,5419 *(frío)* | 0,0765 | 0,9600 *(frío)* | 0,1047 | 0,2540 | 0,3123 | 20,00 | 833 | 0 |
| 10 | 0,2949 | 0,0766 | 0,4911 | 0,0857 | 0,0922 | 0,1066 | 20,00 | 833 | 0 |
| 50 | 0,2559 | 0,0780 | 0,3640 | 0,0907 | 0,1241 | 0,1598 | 20,00 | 837 | 0 |
| 100 | 0,0850 | 0,0800 | 0,1031 | 0,0887 | 0,0942 | 0,1176 | 20,00 | 841 | 0 |
| 250 | — *(no medido)* | 0,0883 | — *(no medido)* | 0,1002 | 0,1045 | 0,1243 | 20,00 | 841 | 0 |

Con 100 mesas el p95 bajó adicionalmente un **14,0 %** (`0,1031 ms → 0,0887 ms`) y
el p99 un **21,4 %** (`0,1198 ms → 0,0942 ms`). A escala de **250 mesas simultáneas**
el servidor mantiene `p95 = 0,1002 ms` (`0,20 %` del presupuesto de `50 ms` a 20 TPS)
con `0 GC`.

### 2. Escenario de carga activa multijuego (`casinoidlebenchmark.active_multi_game`)

12 mesas activas simultáneas (3 Tragamonedas, 3 Blackjack, 3 Ruletas Europea/Americana,
3 Póker vs IA) con 12 jugadores concurrentes operando con CobbleDollars reales,
checkpoints durables, envíos de snapshot y decisiones de IA:

| Escenario | Muestras | p50 MSPT (ms) | p95 MSPT (ms) | p99 MSPT (ms) | Máx. MSPT (ms) | TPS | Snapshots | Acciones | Ops economía | Checkpoints | IA `ADVANCED` p50 / p95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 12 mesas activas + 12 jugadores | 160 | 0,4416 | 1,1713 | 3,0365 | 3,2085 | 20,00 | 76 | 64 | 10 | 10 | `115,8 µs` / `312,8 µs` |

Todas las muestras permanecen muy por debajo del presupuesto de `50 ms` por tick
(`p95 = 1,17 ms`, `2,3 %` del presupuesto) y cada decisión de IA `ADVANCED` (40
simulaciones Monte Carlo de 7 cartas) toma `0,116 ms` de mediana (`0,313 ms` p95).
