# Servidor, economía, red e IA · V4.3

## GameTest acelerado

Cada serie usa un mundo aislado y sólo los generadores de benchmark. Las seis escalas sin sesión registran 100 ticks tras 60 de calentamiento por escala. La mezcla activa usa un jugador simulado por mesa, cuatro juegos clásicos y un agente Hold’em donde corresponde. Registra 160 ticks tras 40 de calentamiento, con acciones cada cuatro ticks. En `STRICT` el arnés solicita ocho guardados vanilla por escala para alcanzar el caso que se mediría en una sesión más larga. El campo `tps` se calcula a partir de la duración media del tick y se limita a 20. El ritmo real de estos GameTests acelerados es distinto. [Inactivas](benchmarks/v43/performance/server-idle.csv) · [Activas](benchmarks/v43/performance/server-active.csv)

Las series `base`, `after` y `final` corresponden respectivamente al código de producción en `2321166`, `8bb1859` y `0cd8a2f`. El arnés se añadió en `827a605`.

| Carga activa | p50 base → final, ms | p95 | p99 | Máximo |
| --- | ---: | ---: | ---: | ---: |
| INSTANT, 20 | 0,49 → 0,36 | 4,36 → 1,34 | 16,13 → 5,49 | 26,79 → 13,15 |
| STRICT, 20 | 1,52 → 0,44 | 40,64 → 30,36 | 101,51 → 101,14 | 114,92 → 121,33 |
| INSTANT, 100 | 1,07 → 1,27 | 5,49 → 6,48 | 14,49 → 13,08 | 18,56 → 16,83 |
| STRICT, 100 | 1,11 → 0,87 | 48,45 → 17,46 | 721,71 → 516,37 | 747,51 → 628,59 |

El objetivo orientativo de p99 inferior a 50 ms se observó con 20 mesas activas en `INSTANT` en la referencia y las dos pasadas posteriores. `STRICT` obtuvo p99 de **101,51, 89,67 y 101,14 ms** a esa escala. El p99 de las seis escalas inactivas quedó por debajo de 0,61 ms en las tres series. La carga activa se limita a juegos clásicos con jugadores simulados. Los GameTests funcionales ejercitan los demás motores, financiación, desconexiones y espectadores en escenarios separados.

## Persistencia

En `STRICT` con 20 mesas, los ocho guardados generales acumularon **707, 643 y 770 ms**. Con 100 mesas, acumularon **4.015, 3.243 y 3.875 ms**. El pico muestreado de operaciones pendientes con 20 mesas fue **40, 40 y 42**. En `INSTANT`, los guardados individuales con 20 mesas duraron en promedio **6,27, 5,40 y 6,01 ms** por serie. Las diferencias de p99 se interpretan junto a los máximos, cantidades de operaciones y guardados de cada ventana.

JFR encuentra `CasinoJournal.forceAppends`, `PlayerCheckpoint.forceDirectory` y `PlayerCheckpoint.isDurable` en las pilas de forzado. La verificación del testigo y el orden de guardado y confirmación siguen vigentes. Las llamadas a las APIs de guardado Vanilla se mantienen en el hilo permitido. El valor histórico de **9,3×** de la fase 2C corresponde al throughput del diario aislado con 20 clientes simulados. [JFR base](benchmarks/v43/performance/server-base-jfr.json) · [JFR intermedio](benchmarks/v43/performance/server-after-jfr.json) · [JFR final](benchmarks/v43/performance/server-final-jfr.json) · [Fase 2C](ECONOMY_PERFORMANCE_V43.md)

## Red

Los dos caminos de snapshot construyen una proyección por destinatario y suprimen actualizaciones periódicas idénticas. Una apertura, respuesta a una acción o cambio de estado conserva la entrega. Se revisaron los codecs de acción, snapshots compactos y visuales, avisos y economía de minijuegos. La sincronización del bloque usa el contrato visual público. Se conservan los límites de campos y tarjetas, la verificación de posición y revisión y la selección de información privada antes de la serialización. Un delta requeriría protocolo versionado y nueva cobertura de reconexión.

En las muestras aisladas, el codec de Ruleta de espectador escribió **59 B**. Omaha escribió **154 B** para el espectador y **180 B** para el asiento con los valores de prueba. Son tamaños antes del framing y la compresión. Los labs activos registran snapshots enviados por el runtime. [Codec e IA](benchmarks/v43/performance/ai-network-fixtures.csv)

**PASS en dedicado real.** Dos clientes ejecutaron una ronda de Ruleta europea en práctica, vieron el mismo resultado y volvieron como espectadores tras reconectar. El loopback del host registró **4,29 MB y 12.983 paquetes en 109 s**, incluyendo arranque, carga y reconexión. El muestreo TCP encontró cuatro conexiones con contadores separados. Durante los asientos simultáneos, las consultas de 100 ticks dieron p99 entre **15,6 y 24,9 ms**. La consulta que abarcó las reconexiones llegó a **63,2 ms**. Los contadores TCP muestreados son mínimos de cada conexión y el agregado del host incluye el tráfico local ajeno al juego. [Dedicado](benchmarks/v43/performance/dedicated-loopback.json)

**PASS en sesión extendida.** Los mismos dos clientes completaron **12 rondas en 3 min 18 s** de conexión simultánea, coincidieron en los doce resultados y volvieron como espectadores. En 97 consultas de 100 ticks que se solapan, tomadas después de la conexión de ambos y antes de las desconexiones, el p99 osciló entre **4,1 y 24,4 ms**, con mediana de **10,6 ms**. El loopback completo registró **7,20 MB y 41.987 paquetes en 294 s**. [Sesión extendida](benchmarks/v43/performance/dedicated-soak.json)

## IA

| Contexto de flop | p50 posterior | p95 posterior | p99 base → posterior | Asignación media base → posterior |
| --- | ---: | ---: | ---: | ---: |
| Hold’em avanzado, 9 asientos | 41,9 µs | 46,2 µs | 136,8 → 58,6 µs | 43.736 → 9.176 B |
| Omaha, 6 asientos | 128,4 µs | 140,0 µs | 276,6 → 182,7 µs | 420.504 → 5.784 B |
| 20 decisiones Hold’em en serie | 0,421 ms | 0,559 ms | 0,988 → 0,994 ms | 874.105 → 182.906 B |
| 20 decisiones Omaha en serie | 2,563 ms | 2,735 ms | 5,608 → 2,938 ms | 8.410.080 → 115.680 B |

Dos mil muestras por fixture tras mil de calentamiento, con contextos públicos y semillas fijas. Las ráfagas se miden en serie para estimar el coste en un hilo lógico. El evaluador compartido usa contadores de rango empaquetados y deriva de las cartas observadas la máscara de cada palo. Coincidió con el evaluador anterior en las **2.598.960 manos de cinco cartas** y en 100.000 manos de seis y siete cartas. La regresión incluye un oráculo independiente. Hold’em avanzado conserva el límite de rollouts y el presupuesto temporal. Omaha conserva las 24 iteraciones postflop y la selección legal de dos cartas propias y tres de mesa. [CSV](benchmarks/v43/performance/ai-network-fixtures.csv)

## Colocación de casinos

| Estructura | Volumen | Colocación real, base → posterior | Restauración aislada |
| --- | ---: | ---: | ---: |
| Salón | 61.824 | 351,9 → 283,1 ms | 33,5 ms |
| Palace | 258.048 | 389,7 → 365,6 ms | 43,2 ms |

La colocación se midió de extremo a extremo en el hilo servidor de dos mundos superplanos desechables. Las cifras de restauración incluyen inspección, captura, colocación simulada y recuperación íntegra del volumen tras un fallo de verificación. El fixture restaura en memoria y el test funcional existente verifica que el NBT de muestra sobreviva. En Minecraft, cada posición del volumen guarda coordenada y estado, y cada block entity existente añade una captura NBT. Después se colocan los segmentos y se confirman los anclajes. Un rollback real recorre las posiciones al revés, vuelve a cargar los NBT afectados y reconcilia entidades. Una fase de colocación futura puede instrumentar esos tramos por separado antes de plantear cambios en el colocador. [Colocación real](benchmarks/v43/performance/client-hardware.json) · [Recuperación aislada](benchmarks/v43/performance/structure-rollback.csv)

La JVM registró entre **35,0 y 35,9 MB** de asignaciones en el hilo durante la colocación del Salón y entre **95,5 y 96,4 MB** durante la del Palace en tres pasadas adicionales. La medida abarca captura, NBT, segmentos y validación en conjunto.
