# Limitaciones y Cuestiones Conocidas — Cobble Royale V4.3.0

Ninguno de los elementos siguientes constituye un defecto bloqueante P0/P1/P2 de seguridad, privacidad, corrupción de mundos o pérdida/duplicación de saldo. Se documentan de forma transparente antes del lanzamiento estable `4.3.0`.

## 1. Diseño económico de juegos de apuesta única (no bloqueante)

- **Caribbean Stud (`stud_grand`) y Red Dog (`red_dog_grand`) en modo CobbleDollars:** Ambos minijuegos utilizan una única entrada fija inicial sin una segunda ronda de apuesta de igualación/subida. En consecuencia:
  - En `Stud`, retirarse (`fold`) devuelve `0 CD` mientras jugar (`play`) devuelve al menos `0 CD` y reintegra `1.0×` cuando el crupier no califica (~43,7 % de las manos); además las victorias pagan `2.0×` plano (RTP óptimo ~75,4 %).
  - En `Red Dog`, pasar (`pass`) devuelve `0 CD` frente a ~97,0 % de retorno esperado al pedir la tercera carta.
  - Se conservaron las reglas y tablas de pago exactas verificadas en fases anteriores sin cambios arbitrarios; cualquier revisión futura de doble apuesta o tabla escalonada corresponde a V4.4+.

## 2. Regla de all-in corto en `OmahaRound` (inalcanzable en runtime actual)

- En `OmahaRound.java`, si existieran stacks iniciales desiguales, un all-in parcial inferior a la última subida reabriría las apuestas. En producción (`OmahaHandler`), todos los participantes inician cada mano con exactamente `1.000` fichas, por lo que esta condición es inalcanzable en `4.3.0`.

## 3. Generación natural y estructuras

- **Generación natural desactivada por defecto (`v3NaturalGenerationEnabled: false`):** El administrador debe activarla explícitamente en `config/cobbleroyale.json` y reiniciar el servidor para que se aplique a **chunks nuevos**. Los chunks ya generados nunca se regeneran ni sobrescriben automáticamente.
- **Recuperación tras caída dura durante colocación administrativa (`/casino admin structure place`):** El rollback transaccional en memoria (`CompactVolumeSnapshot`) restaura al 100 % ante cualquier fallo en tiempo de ejecución. Si el proceso JVM sufre una terminación abrupta del sistema operativo a mitad de una colocación masiva, se conserva el marcador `world/data/cobbleroyale_structure_inflight.json` y se aplica una política conservadora (diagnóstico en arranque sin sobrescribir cambios posteriores de jugadores; ver [STRUCTURE_ROLLBACK_V43.md](STRUCTURE_ROLLBACK_V43.md)).
- **Estructuras de terceros en worldgen:** Se excluyen aldeas vanilla y estructuras de superficie de Cobblemon 1.8.4 mediante sets/tags nativos 1.21.1, pero el motor de estructuras de Minecraft no garantiza exclusión frente a estructuras añadidas por mods de terceros desconocidos.

## 4. Persistencia `STRICT` vs `INSTANT`

- **`INSTANT` (por defecto):** guarda únicamente al jugador afectado en el hilo servidor (`p50=1,20 ms`, `p95=4,06 ms`, `p99=43,93 ms` a 20 mesas activas en `4.3.0`, TPS `20,00`) manteniendo verificación `fsync` + `PlayerWitness`.
- **`STRICT`:** difiere la confirmación hasta el guardado general vanilla (`saveAll()`). El coste residual de latencia en el tick del guardado general procede del propio `MinecraftServer.saveEverything()` de vanilla (`p50=1,29 ms`, `p99=48,47 ms` en `4.3.0`, con picos mayores en mundos muy poblados) y no se reduce debilitando `fsync` ni la atomicidad del testigo.

## 5. Detalles visuales menores

- **Eje Y del gráfico de Crash financiado:** El multiplicador principal, la etiqueta de eyección y los mensajes de estado (`PLAYING`/`SHOWING`) muestran el multiplicador real exacto de CobbleDollars (`payout_permille`), mientras que las líneas de referencia de fondo del gráfico conservan la curva logarítmica de altitud visual.
- **Shaders (Sodium + Iris + Complementary Reimagined):** Verificados en Fase 5 (9 escenas 1920×1080); en la certificación final `4.3.0` el cliente físico RTX 5060 se ejecutó sobre Fabric puro (`207,4 FPS` promedio / `87,2 FPS` 1% low).
