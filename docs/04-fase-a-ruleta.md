# Evidencia de validación · Límite 10M y Fase A (Ruleta)

## Resumen de resultados

| Comprobación | Resultado | Detalle |
| --- | --- | --- |
| `./gradlew clean build` | PASS | 200 pruebas JUnit (0 fallos), 7/7 GameTests, `verifyReleaseJar` en verde. |
| Cobblemon `1.8.4` + CobbleDollars `Beta-5.1` | PASS | 7/7 GameTests aprobados. |
| Cobblemon `1.8.1` + CobbleDollars `Beta-5.1` | PASS | 7/7 GameTests aprobados (`-Pcobblemon_release=gBW3vLC7`). |
| Cobblemon `1.8.4` + CobbleDollars `Beta-6` | PASS | 7/7 GameTests aprobados (`-Pcobbledollars_release=yWsg35wD`). |
| Cobblemon `1.8.4` + CobbleDollars `Beta-6.1` | PASS | 7/7 GameTests aprobados (`-Pcobbledollars_release=NQdxKsW7`). |
| Benchmark 128 mesas en reposo | PASS | `p95` entre `0,1280 ms` y `0,3552 ms` (objetivo `< 50 ms`, sin regresión respecto a la línea base de `0,3059–0,6577 ms`). |
| Invariante matemática de ruleta | PASS | 157 apuestas válidas europeas (`36/37`) y 158 americanas (`36/38`) verificadas por enumeración completa. |
| Geometría e interfaz (`1920×1080`, `854×480`, escalas 1–4 y auto) | PASS | Rueda `≥ 45 %` de la altura útil en todas las escalas; modo apilado (`≥ 150 px` y celdas `≥ 16 px`) y respaldo automático a 2 pestañas (`Mesa`/`Rueda`) en ventanas pequeñas. |
| Paridad de traducciones (`en_us`, `es_es`, `es_mx`) | PASS | Mismas claves, valores no vacíos y marcadores `%s` idénticos verificados por `TranslationParityTest`. |

## Benchmark de 128 mesas en reposo (`-PcasinoBenchmark runGameTest`)

| Par | Escenario | p50 MSPT | p95 MSPT | p99 MSPT | Máximo MSPT | Heap (MiB) |
| ---: | --- | ---: | ---: | ---: | ---: | ---: |
| 1 | Base | 0,1421 | 0,2358 | 0,3341 | 1,0416 | 1300 |
| 1 | 128 mesas | 0,1662 | 0,3552 | 0,8113 | 34,0581 | 701 |
| 2 | Base | 0,1068 | 0,1574 | 0,2396 | 0,3029 | 721 |
| 2 | 128 mesas | 0,1317 | 0,2181 | 0,2565 | 0,3780 | 709 |
| 3 | Base | 0,0740 | 0,1064 | 0,2218 | 0,3785 | 725 |
| 3 | 128 mesas | 0,0864 | 0,1280 | 0,1566 | 0,2113 | 733 |

## Capturas en cliente real (Minecraft 1.21.1 · `es_es` · `1280×720` · escala GUI 2)

- [Ruleta europea interactiva con fichas y resultado ganador](media/fase-a-ruleta-europea.webp)
- [Ruleta americana con disposición `00` arriba / `0` abajo y trío `0-00-2`](media/fase-a-ruleta-americana.webp)
- [Zoom de rueda y bola en movimiento durante `SPINNING`](media/fase-a-ruleta-giro.webp)

> Nota: la captura exterior 3D de las mesas grandes (`european_roulette_grand` y `american_roulette_grand`) quedó pendiente de una segunda toma limpia en pantalla activa porque el compositor Wayland pausó la ventana tras el bloqueo automático de pantalla; su colocación multibloque `5×2`, los 6 taburetes, el asiento por taburete, la serialización de fichas/historial y el desmontaje completo están verificados en `CasinoWorldTest.placesSeatsAndClearsGrandRouletteMultiblock`.
