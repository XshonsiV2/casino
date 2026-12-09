# Matriz de Compatibilidad — Cobble Royale V4.3.0

## 1. Requisitos declarados (`fabric.mod.json`)

| Dependencia | Restricción en JAR (`4.3.0`) | Versión probada y certificada | Estado |
|---|---|---|---|
| Minecraft | `1.21.1` | `1.21.1` | **PASS** |
| Java | `>=21` | OpenJDK `21.0.13.1` | **PASS** |
| Fabric Loader | `>=0.17.2` | `0.20.1` | **PASS** |
| Fabric API | `>=0.116.6+1.21.1` | `0.116.18+1.21.1` | **PASS** |
| Cobblemon | `>=1.8.0` | `1.8.4+1.21.1` (`PdOzYHKU`) | **PASS** |
| CobbleDollars | `>=2.0.0 <3.0.0` | `2.0.0+Beta-5.1+1.21.1` (`cqsHXSXe`) y `2.0.0+Beta-6.1+1.21.1` (`NQdxKsW7`) | **PASS** |

## 2. Validación de compatibilidad en tiempo de ejecución (`CobbleDollarsAdapter`)

Además del predicado SemVer de Fabric Loader (`>=2.0.0 <3.0.0`), `CobbleDollarsAdapter.link()` verifica en el arranque:

1. **Presencia del mod:** ausencia → `Availability.PROVIDER_UNAVAILABLE` (`economy.provider_missing`).
2. **Versión soportada:** acepta `2.0.0+Beta-5.1+...`, `2.0.0+Beta-6+...`, `2.0.0+Beta-6.1+...`, `2.0.0` y `2.x` (`< 3.0.0`). Rechaza de forma segura (`Availability.PROVIDER_INCOMPATIBLE`, `economy.provider_incompatible`) versiones `< 2.0.0`, `>= 3.0.0`, `2.0.0+Beta-5.0*`, `2.0.0+Beta-4*`, `2.0.0+Alpha*` y pre-releases `2.0.0-*`.
3. **Contrato ABI (`verifyCapabilities`):** verifica asignabilidad de `fr.harmex.cobbledollars.common.utils.CobbleDollarsPlayer` y `PlayerWitness` sobre `ServerPlayer`, además de las firmas exactas `BigInteger cobbleDollars$getCobbleDollars()` y `void cobbleDollars$setCobbleDollars(BigInteger)`.
4. **Comportamiento fail-closed ante incompatibilidad:** bloquea cualquier débito o crédito, impide abrir rondas financiadas, mantiene intacto `cobbleroyale-economy.journal`, muestra diagnóstico explícito en el HUD (`CD incompatible`) y en `/casino admin diagnostics` (`Economy=PROVIDER_INCOMPATIBLE`).

## 3. Entornos probados vs no probados

| Entorno / Perfil | Resultado | Alcance verificado |
|---|---|---|
| Cliente físico Fabric 1.21.1 + Cobblemon 1.8.4 + CobbleDollars Beta 5.1 (RTX 5060 8 GB, CachyOS, Java 21) | **PASS** | 17/17 juegos en vivo con CobbleDollars, 31 ensamblajes, 2 edificios, generación natural, persistencia tras cierre/reapertura, `207,4 FPS` avg / `87,2 FPS` 1% low en 4.3.0. |
| Servidor dedicado / headless Fabric 1.21.1 (GameTests Beta 5.1 y Beta 6.1) | **PASS** | 82/82 GameTests por perfil, 0 referencias a paquetes cliente (`net/minecraft/client/`, `com/xshonsi/cobbleroyale/client/`, `net/fabricmc/fabric/api/client/`) en bytecode común/servidor. |
| Servidor dedicado real + 2 clientes simultáneos con reconexión (Fase 5) | **PASS** | 12 rondas simultáneas en Ruleta europea, reconexión como espectadores, loopback verificado. |
| Sodium + Iris + Complementary Reimagined r5.9.3 (Fase 5, RTX 5060) | **PASS** | 9 escenas a 1920×1080 en Fase 5 (no se re-ejecutó con shaders tras Fase 7; la geometría/modelos siguen en pipeline estándar Fabric). |
| NeoForge / Forge / Minecraft != 1.21.1 | **NOT SUPPORTED** | Proyecto exclusivo Fabric 1.21.1 / Java 21. |
| CobbleDollars 1.x, 3.x o `< Beta-5.1` | **REJECTED (FAIL-CLOSED)** | Bloqueado por `fabric.mod.json` y `CobbleDollarsAdapter.validateVersion`. |
| Otros mods de economía externos o datapacks de worldgen de terceros | **NOT RUN / NOT CLAIMED** | No se declara compatibilidad con proveedores distintos de CobbleDollars 2.x. |
