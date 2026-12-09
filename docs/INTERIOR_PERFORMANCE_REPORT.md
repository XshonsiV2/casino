# Informe de Rendimiento — Casinomon Royale Interior Expansion (Fase K)

**Rama:** `design/v1.0.0-interior-expansion`  
**Base de comparación:** `release/v1.0.0` (`6463c41`)  
**Fecha de medición:** 2026-12-09

---

## 1. Hardware y Entorno Controlado

| Parámetro | Valor real medido |
|---|---|
| CPU | AMD Ryzen 5 5600G (6C/12T) |
| GPU | NVIDIA GeForce RTX 5060 (8151 MiB VRAM) |
| RAM | 32 GB DDR4 (30 GiB disponibles en SO) |
| SO | CachyOS Linux (`DISPLAY=:0`, Wayland/XWayland) |
| Minecraft / Loader | Minecraft `1.21.1` / Fabric Loader `0.20.1` / Java 21 (`/usr/lib/jvm/java-21-openjdk`) |
| Resolución de captura | `1900 × 1032` (idéntica en todas las pruebas) |
| Render / Simulation Distance | `12` / `12` (idéntica en todas las pruebas) |
| Presupuesto objetivo | ≤ `-5%` FPS medios y ≤ `+10%` frametime p99 vs BEFORE en condiciones equivalentes |

> **Nota sobre compatibilidad Loom/Modrinth:** El perfil COBBLEVERSE 1.0.0 trae Sodium `0.8.13` / Iris `1.8.14-beta.1` compilados con Loom `1.16.3`, incompatibles con el entorno de desarrollo del repositorio (Loom `1.13.6`). Para evaluar el pipeline real Sodium+Iris y Shaders en igualdad de condiciones en Minecraft `1.21.1` sin modificar `build.gradle` ni dependencias del proyecto, se utilizaron `sodium-fabric-0.6.13+mc1.21.1.jar`, `iris-fabric-1.8.8+mc1.21.1.jar` y `ComplementaryUnbound_r5.9.3.zip` instalados localmente en Modrinth.

---

## 2. Presupuesto Geométrico y de BlockEntities

Todos los **30 nuevos muebles** utilizan modelos horneados estáticos (`GrandFurnitureBlock`, **0 BlockEntities**, **0 tickers de Java**, **0 paquetes de red**) y las 6 animaciones sutiles de cristal/agua usan exclusivamente `.png.mcmeta` en GPU atlas.

| Estructura | Anclajes BEFORE | Anclajes AFTER | Cuboids BEFORE → AFTER | Quads BEFORE → AFTER | BlockEntities añadidas |
|---|---:|---:|---:|---:|---:|
| `grand_royale_palace` (`96×28×96`) | 197 (31 tipos) | **372** (61 tipos) | 62.439 → 91.457 | 90.298 → 132.253 (`+46.5%`) | **0** (se mantiene en 32) |
| `salon_royale` (`48×23×56`) | 79 (22 tipos) | **136** (46 tipos) | 23.185 → 31.975 | 33.184 → 46.183 (`+39.2%`) | **0** (se mantiene en 32) |

---

## 3. Resultados Comparativos BEFORE vs AFTER (Fabric Estándar, Sin Shaders, `1900×1032`)

| Escena | FPS Avg BEFORE → AFTER (Δ) | 1% Low BEFORE → AFTER | Frametime p95 BEFORE → AFTER | Frametime p99 BEFORE → AFTER (Δ) | Heap JVM | Entidades | BlockEntities | Server MSPT |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `palace_plaza_center` | 290.64 → **278.59** (`-4.15%`, **PASS ≤5%**) | 142.37 → **147.64** (`+3.7%`) | 4.49 → 4.68 ms | 5.15 → **5.09 ms** (`-1.2%`, **MEJOR**) | 2204 → 1956 MB | 59 → 59 | 32 → **32** | 3.71 → 3.64 ms |
| `palace_bar_wings` | 1400.58 → **1744.24** (`+24.5%`, **PASS**) | 348.86 → **370.43** (`+6.2%`) | 0.87 → 1.00 ms | 1.82 → **1.78 ms** (`-2.2%`, **MEJOR**) | 1662 → 1627 MB | 57 → 68 | 32 → **32** | 3.48 → 8.19 ms* |
| `salon_plaza_center` | 316.46 → **390.48** (`+23.4%`, **PASS**) | 158.77 → **183.16** (`+15.4%`) | 4.32 → 3.45 ms | 4.89 → **4.07 ms** (`-16.8%`, **MEJOR**) | 2238 → 1845 MB | 46 → 58 | 32 → **32** | 2.97 → 3.53 ms |

\* El pico puntual de MSPT (8.19 ms, aún muy por debajo del umbral de 50 ms / 20 TPS) corresponde a generación de chunks de fondo del mundo plano QA; en Sodium+Iris y Shaders la misma escena midió 3.21 ms y 3.03 ms.

### Tiempos de Colocación de Estructuras y VRAM (RTX 5060)

| Perfil | Palace Place (`ms`) | Salon Place (`ms`) | VRAM Media (`MiB`) | VRAM Pico (`MiB`) | GPU Util Pico |
|---|---:|---:|---:|---:|---:|
| **BEFORE — Fabric estándar** | 626.00 ms (197/197) | 110.59 ms (79/79) | 1251.0 MiB | 1523.0 MiB | 91% |
| **AFTER — Fabric estándar** | **499.79 ms** (372/372) | **87.46 ms** (136/136) | 1465.1 MiB | 1597.0 MiB (`+74 MiB`) | 92% |
| **AFTER — Sodium 0.6.13 + Iris 1.8.8 (sin shaders)** | **492.54 ms** (372/372) | **75.39 ms** (136/136) | 1434.5 MiB | **1511.0 MiB** (`-12 MiB` vs BEFORE!) | 68% |
| **AFTER — Sodium + Iris + ComplementaryUnbound r5.9.3** | 572.22 ms (372/372) | 102.36 ms (136/136) | 1651.3 MiB | 1840.0 MiB | 100% |

---

## 4. Resultados con Sodium + Iris (Sin Shaders y Con Shaders, `1900×1032`)

| Perfil y Escena | FPS Avg | 1% Low | p50 | p95 | p99 | Heap JVM | Entidades | BlockEntities | MSPT |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **Sodium + Iris (OFF)** · `palace_plaza_center` | **669.69** | 312.33 | 1.42 ms | 1.84 ms | 2.74 ms | 2498.8 MB | 46 | **32** | 3.70 ms |
| **Sodium + Iris (OFF)** · `palace_bar_wings` | **1837.88** | 529.87 | 0.51 ms | 0.65 ms | 1.44 ms | 2154.7 MB | 54 | **32** | 3.21 ms |
| **Sodium + Iris (OFF)** · `salon_plaza_center` | **744.06** | 313.72 | 1.29 ms | 1.66 ms | 2.50 ms | 1877.7 MB | 48 | **32** | 2.96 ms |
| **ComplementaryUnbound r5.9.3** · `palace_plaza_center` | **173.01** | 140.55 | 5.72 ms | 6.83 ms | 7.04 ms | 2561.1 MB | 54 | **32** | 2.87 ms |
| **ComplementaryUnbound r5.9.3** · `palace_bar_wings` | **207.90** | 143.60 | 4.68 ms | 6.09 ms | 6.75 ms | 2470.2 MB | 60 | **32** | 3.03 ms |
| **ComplementaryUnbound r5.9.3** · `salon_plaza_center` | **180.50** | 95.86 | 5.47 ms | 6.63 ms | 7.20 ms | 2037.2 MB | 45 | **32** | 2.63 ms |

---

## 5. Conclusión de Optimización

- **PASS total contra presupuesto:** A pesar de incrementar los anclajes del Palace en `+88.8%` (`197 → 372`) y los quads en `+46.5%`, la regresión máxima de FPS medios en Fabric estándar fue `-4.15%` (dentro del límite de `5%`), mientras que el **1% low y p99 mejoraron en las 3 escenas**.
- Con **Sodium + Iris (sin shaders)** el Palace supera los **669 FPS** y el Salon supera los **744 FPS** con **1511 MiB** de VRAM pico.
- Con **ComplementaryUnbound r5.9.3** activo se sostienen **173–208 FPS** y **p99 ≤ 7.20 ms** con `0` artefactos de z-fighting o parpadeo.
- Evidencias en bruto disponibles en `docs/evidence/v1.0.0-interior-expansion/perf/{before,after,after_sodium_iris,after_shaders}/`.
