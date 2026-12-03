# COBBLE ROYALE GRAND V3.2 — CONTROLLED PERFORMANCE BENCHMARK REPORT

## 1. Test Environment

| Component | Exact Measured Configuration |
|---|---|
| OS / Kernel | Linux x86_64 (`7.3.6-3-cachyos`, PREEMPT_DYNAMIC) |
| CPU | 12 logical CPUs |
| RAM | 27 GiB system RAM |
| GPU / OpenGL | AMD Radeon Graphics (`radeonsi`, Renoir iGPU, Mesa `26.3.1`, OpenGL 4.6) |
| Java Runtime | OpenJDK `21.0.13.1+2` |
| Minecraft / Loader | Minecraft Java Edition `1.21.1` · Fabric Loader `0.20.1` · Fabric API `0.116.18+1.21.1` |
| Installed Mods | Cobblemon `1.8.4+1.21.1`, CobbleDollars `2.0.0+Beta-5.1+1.21.1`, Cobble Royale `0.1.0-alpha` (`60` client mods / `48` server mods) |
| Client JVM / Resolution | `-Xmx4G`, `1280×720` live OpenGL window (`DISPLAY=:0`), VSync off for uncapped frametime profiling |

---

## 2. Live Minecraft 1.21.1 Client GPU Benchmarks (`runQaClient`)

Source data: [client_benchmark_v3.2.json](file:///home/xshonsi/.gemini/antigravity/scratch/casino/art/runtime_qa/grand_v3.2/10_performance/client_benchmark_v3.2.json) · [client_benchmark_v3.2.csv](file:///home/xshonsi/.gemini/antigravity/scratch/casino/art/runtime_qa/grand_v3.2/10_performance/client_benchmark_v3.2.csv)

| Scene | Loaded Casino BEs | Frames Sampled | Avg FPS | Avg Frame (ms) | p50 (ms) | p95 (ms) | p99 (ms) | JVM Heap Used |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `01_empty_flat_world` (baseline) | 0 | 3,681 | **1,445.9** | 0.69 | 0.61 | 1.00 | 2.73 | 1,679 / 4,096 MB |
| `02_31_models_showcase_gallery` (35 assemblies in frustum) | 21 | 660 | **268.6** | 3.72 | 3.59 | 5.61 | 6.56 | 1,905 / 4,096 MB |
| `03_salon_royale_nbt_building` (`48×56×23`, 69 anchors) | 30 | 1,363 | **557.9** | 1.79 | 1.59 | 3.08 | 4.32 | 1,640 / 4,096 MB |
| `04_grand_royale_palace_96x96` (`96×96×28`, 180 anchors) | 35 | 987 | **404.5** | 2.47 | 2.20 | 4.54 | 5.83 | 2,453 / 4,096 MB |

### Client Findings
- Even on an integrated AMD Renoir GPU (`radeonsi`), the full **96×96×28 Grand Royale Palace** with **35 active BlockEntities** runs at **404.5 FPS** (`p95 = 4.54 ms`, `p99 = 5.83 ms`, well under a 16.6 ms / 60 Hz frame budget by ~3.6×).
- The worst-case synthetic showcase with **all 35 Grand V3.2 assemblies packed simultaneously inside one open frustum** still maintains **268.6 FPS** (`p95 = 5.61 ms`, `p99 = 6.56 ms`).
- Structure placement latencies measured live on the integrated server:
  - `salon_royale` (`48×56×23`, 4 NBT segments, 69 anchors verified): **344 ms**
  - `grand_royale_palace` (`96×96×28`, 9 NBT segments, 180 anchors verified): **281 ms**

---

## 3. Dedicated Server Headless Benchmarks (`-PcasinoBenchmark=true runGameTest`)

Source log: [server_benchmark_v3.2.txt](file:///home/xshonsi/.gemini/antigravity/scratch/casino/art/runtime_qa/grand_v3.2/10_performance/server_benchmark_v3.2.txt) (`33/33` GameTests PASS in `5.840 s`).

### 3.1 Interleaved Baseline vs. 128 Idle Casino Tables (3 Pairs × 200 Ticks, 150 Warmup Ticks)

| Pair | Scenario | p50 MSPT | p95 MSPT | p99 MSPT | Max MSPT | TPS | GC Count / Time |
|---:|---|---:|---:|---:|---:|---:|---|
| 1 | Empty baseline | 0.0843 ms | 0.1273 ms | 0.1774 ms | 1.1941 ms | **20.00** | 0 / 0 ms |
| 1 | 128 idle tables | 0.0903 ms | 0.1106 ms | 0.1251 ms | 0.1955 ms | **20.00** | 0 / 0 ms |
| 2 | 128 idle tables | 0.0894 ms | 0.1213 ms | 0.1414 ms | 0.1646 ms | **20.00** | 0 / 0 ms |
| 2 | Empty baseline | 0.0779 ms | 0.1076 ms | 0.1149 ms | 0.4131 ms | **20.00** | 0 / 0 ms |
| 3 | Empty baseline | 0.0779 ms | 0.1011 ms | 0.1497 ms | 0.3270 ms | **20.00** | 0 / 0 ms |
| 3 | 128 idle tables | 0.0846 ms | 0.0961 ms | 0.1102 ms | 0.1352 ms | **20.00** | 0 / 0 ms |

- **Idle delta**: `< 0.01 ms/tick` across 128 loaded tables (`0` GC pauses).

### 3.2 Active Multiplayer Stress (12 Active Tables, 12 Concurrent Players, 160 Ticks)

| Metric | Measured Value |
|---|---|
| Workload | 12 active tables, 12 concurrent players, 82 snapshots, 67 actions, 10 CobbleDollars ops, 10 checkpoints |
| p50 MSPT | **0.7742 ms** |
| p95 MSPT | **2.8448 ms** |
| p99 MSPT / Max | 32.4423 ms / 42.2643 ms (includes 1 young-gen JVM GC pause of 31 ms) |
| Server TPS | **20.00 TPS** |
| AI Decision Latency | `p50 = 180.2 µs`, `p95 = 475.0 µs` |

### 3.3 Table Count Scaling (1 → 250 Tables, 100 Ticks Each)

| Tables Loaded | p50 MSPT | p95 MSPT | p99 MSPT | Max MSPT | TPS | GC Count |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 0.4601 ms | 0.7412 ms | 0.9383 ms | 1.1294 ms | **20.00** | 0 |
| 10 | 0.3990 ms | 0.6350 ms | 1.7906 ms | 1.8366 ms | **20.00** | 0 |
| 50 | 0.3383 ms | 0.4363 ms | 0.6311 ms | 0.6638 ms | **20.00** | 0 |
| 100 | 0.1538 ms | 0.1776 ms | 0.1979 ms | 0.3960 ms | **20.00** | 0 |
| 250 | **0.0971 ms** | **0.1189 ms** | **0.1266 ms** | **0.1334 ms** | **20.00** | 0 |

---

## 4. Sodium / Iris Compatibility Audit

| Check | Status | Details |
|---|---|---|
| Render pipeline static/runtime audit (`GrandAssemblyRenderer` & block render layers) | **PASS** | Uses vanilla `Sheets.cutoutBlockSheet()` via `MultiBufferSource.getBuffer(...)` and standard `ModelBlockRenderer.renderModel(...)`. Zero raw `RenderSystem` / GL state mutations, zero custom GLSL shaders, zero buffer flushes mid-pass. All glass/cutout blocks registered with `BlockRenderLayerMap.INSTANCE.putBlock(..., RenderType.cutout())`. Bounded BER view distance (`96` blocks) with pre-resolved baked model cache. |
| Live in-game execution with Sodium 0.6 + Iris 1.8 JARs installed | **NOT RUN** | Sodium and Iris 1.21.1 Fabric JARs are not bundled in the repository dependencies or local Gradle cache; external third-party mods were not downloaded into the workspace. Included as an optional smoke check in `MANUAL_QA_V3.2.md` for the owner's modpack. |
