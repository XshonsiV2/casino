# Cobble Royale Casino

Mod de entretenimiento para **Minecraft 1.21.1 (Fabric)** con economía virtual basada exclusivamente en **CobbleDollars** para servidores y mundos con **Cobblemon**.

Incluye cinco juegos físicos colocables en el mundo —**Tragamonedas (5 líneas)**, **Blackjack**, **Póker Texas Hold’em (vs IA, 1v1 y multijugador hasta 9 plazas)**, **Ruleta Europea** y **Ruleta Americana**—, dos mesas grandes multibloque `5×2` con taburetes integrados y seis piezas de mobiliario Art Déco colocables (`Silla de terciopelo`, `Silla de respaldo alto`, `Asiento de crupier`, `Lámpara Art Déco`, `Mostrador de casino` y `Autómata Cobble Royale`).

Todas las partidas, probabilidades y premios están controlados al 100 % por el servidor, usando únicamente moneda virtual del juego sin ninguna relación con dinero real. Interfaz disponible en **English (`en_us`)**, **Español de España (`es_es`)** y **Español de México (`es_mx`)**.

## Características principales

- **5 juegos completos con identidad propia**:
  - **Tragamonedas 3×3 (5 líneas)**: gabinete físico con palanca interactiva, 5 líneas premiadas iluminadas por el servidor y tabla de pagos dinámica sincronizada desde la configuración del servidor.
  - **Blackjack**: 6 mazos, el crupier planta en 17 blando, Blackjack natural `3:2`, `Pedir`, `Plantarse`, `Doblar`, `Dividir` (manos lado a lado con indicador de mano activa) y detección precisa de victoria, empate (`Push`) y devolución parcial.
  - **Póker Texas Hold’em**: mesa ovalada adaptable a `vs IA` (5 perfiles de `CobbleBot`: Novato, Prudente, Equilibrada, Agresiva y Avanzada), `1v1` y mesa abierta hasta 9 jugadores, con botón de repartidor `D`, ciegas, bote en vivo y estricta privacidad de cartas ocultas.
  - **Ruleta Europea (`0`) y Ruleta Americana (`0` y `00`)**: tablero interactivo completo (`157` / `158` apuestas internas y externas), rueda ampliada sin solapamiento durante el giro, selector de 7 fichas (`10` a `10M`), deshacer/limpiar/repetir/doblar, historial de las últimas 12 salidas y mesas grandes multibloque `5×2`.
- **Mobiliario Art Déco de Cobble Royale**: 33 modelos de bloque y 13 ítems con texturas pixel art originales, asientos funcionales, iluminación cálida (`Lámpara Art Déco`, nivel 14) y compatibilidad verificada con **Sodium** e **Iris**.
- **Economía virtual segura y recuperable**: integración directa con CobbleDollars, modo `INSTANT` por defecto (~1–2 ticks con checkpoint durable) o `STRICT`, journal atómico con recuperación tras fallos, protección contra duplicación, repetición de paquetes y acciones fuera de turno, además de modo **Práctica** sin coste persistente por mesa.
- **Alto rendimiento en servidor y cliente**: mesas inactivas con coste mínimo (`p95 ≤ 0,10 ms` hasta 250 mesas con `0 GC`, `p95 = 1,17 ms` en carga activa multijugador con 12 mesas simultáneas), ruta rápida sin trabajo en reposo en economía, evaluador de póker sin asignaciones para IA (`0,12 ms` p50 en `ADVANCED`), cachés sin asignaciones en el renderizador 3D y `LayoutCache` en pantallas 2D.

## Requisitos y dependencias

| Componente | Versión requerida |
| --- | --- |
| Minecraft | `1.21.1` |
| Java | `21` o superior |
| Fabric Loader | `>= 0.17.2` (probado en `0.20.1`) |
| Fabric API | `*` (probado en `0.116.18+1.21.1`) |
| Cobblemon | `>= 1.8.0` (probado en `1.8.4+1.21.1`) |
| CobbleDollars | `*` (probado en `2.0.0+Beta-5.1` y `2.0.0+Beta-6.1`) |

## Instalación breve

1. Instala **Java 21**, **Minecraft 1.21.1** y **Fabric Loader** (`>= 0.17.2`).
2. Coloca en la carpeta `mods/` del cliente y del servidor:
   - `cobble-royale-casino-<versión>.jar`
   - **Fabric API**, **Cobblemon** y **CobbleDollars**
3. Inicia el juego o servidor para generar `config/cobbleroyale.json` (con `economyEnabled: true` y `settlementMode: "INSTANT"` activos por defecto).
4. Fabrica cualquier mesa o mueble de Cobble Royale (o tómalos de la pestaña creativa **Cobble Royale Casino**), haz clic derecho para observar o sentarte, elige tu apuesta en CobbleDollars virtuales y juega.

## Comandos

- `/casino` — Muestra la ayuda del mod.
- `/casino balance` — Consulta tu saldo exacto de CobbleDollars.
- `/casino stats` — Muestra rondas, total apostado y total pagado registrados en el journal.
- `/casino admin status` *(nivel OP 2)* — Muestra el estado actual de economía, modo de liquidación, modo demo, perfil IA por defecto y juegos desactivados.
- `/casino admin diagnostics` *(nivel OP 2)* — Muestra diagnóstico de solo lectura de mesas registradas/activas/bloqueadas, asientos, espectadores, estado de economía, operaciones pendientes del journal y último error.
- `/casino admin recover` *(nivel OP 2)* — Recupera de forma controlada únicamente mesas bloqueadas reembolsando rondas no confirmadas mediante el journal.
- `/casino admin reload` *(nivel OP 2)* — Recarga `config/cobbleroyale.json` en caliente.

## Compilación y pruebas

```sh
./gradlew clean build
./gradlew test
./gradlew runGameTest
```

- Las fuentes editables de **Blockbench** (`.bbmodel`), **Blender** (`.blend`), capturas de validación y scripts reproducibles de arte están en [`art/`](art/documentation/coleccion.md).
- La documentación de arquitectura, contratos de red v2, persistencia y benchmarks está en [`docs/`](docs/02-rendimiento.md).
- Las descripciones preparadas para publicación están en [`docs/release/MODRINTH.md`](docs/release/MODRINTH.md) y [`docs/release/CURSEFORGE.md`](docs/release/CURSEFORGE.md).

## Licencia

El código original se distribuye bajo licencia [MIT](LICENSE). El arte y el audio originales se distribuyen con todos los derechos reservados.
