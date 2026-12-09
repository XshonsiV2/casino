# Migración desde Cobble Royale V4.2 a V4.3.0

## 1. Garantías de compatibilidad verificadas

Cobble Royale **4.3.0** conserva el **100 % de los identificadores persistentes** de V4.2 (`cobbleroyale:*`):

- **Bloques y variantes:** los 5 clásicos compactos, los 6 bloques decorativos Art Déco, las 2 ruletas Grand heredadas `5×2` y los **31 ensamblajes multibloque Grand** (17 mesas/máquinas + 14 muebles).
- **Block Entities y entidades:** `cobbleroyale:table`, `cobbleroyale:minigame_table`, `cobbleroyale:seat`.
- **Datos de jugador (`.dat`):** etiqueta `CobbleDollars` y testigo `CobbleRoyaleEconomy` (`PlayerWitness`) totalmente compatibles sin migración manual.
- **Diario económico (`world/data/cobbleroyale-economy.journal`):** lectura directa del formato V1 (`CROYALE1`) de V4.2, preservando identidad UUID, estadísticas (`PlayerStatistics`), créditos pendientes y recibos históricos. La compactación explícita (`/casino admin compact`) actualiza atómicamente a V2 (`CROYALE2`) solo cuando no existen operaciones pendientes.
- **Casinos construidos en V4.2:** **nunca se reconstruyen ni sobrescriben automáticamente**. Los chunks ya explorados permanecen intactos y la generación natural sigue desactivada por defecto (`v3NaturalGenerationEnabled: false`).

## 2. Reglas de configuración (`config/cobbleroyale.json`)

Cobble Royale 4.3.0 utiliza `schemaVersion: 6`:

| Estado de `minigameWagers` en tu archivo | Comportamiento en V4.3.0 |
|---|---|
| Instalación nueva (sin archivo) | Crea `schemaVersion: 6` con apuestas CobbleDollars activas en las 12 mesas Grand (`100 CD` en 11 juegos, `1.000 CD` en Omaha). |
| Servidor V4.2 con `"minigameWagers": {}` explícito | **Se respeta intacto** (`Map.of()`, modo práctica). V4.3.0 **nunca** convierte silenciosamente un servidor en práctica a apuestas reales. |
| Config personalizada (`{"coin_flip": 25, ...}`) | Se conservan exactamente tus entradas configuradas. |
| Campo `minigameWagers` ausente en `schemaVersion: 6` o migrado desde `schemaVersion <= 5` | Aplica los valores por defecto CobbleDollars adaptados automáticamente a tus límites `[minimumWager, min(maximumWager, maximumRoundTotal)]` (si tu tope es `< 1000`, Omaha se omite con advertencia sin romper la carga). |
| `"minigameWagers": null` o tipo/valor inválido | Rechazo seguro fail-closed con diagnóstico explícito en el log (el servidor no habilita apuestas con configuración corrupta). |
| `demoOnlyMode: true` | Todas las mesas operan en modo práctica (sin CobbleDollars). |
| `economyEnabled: false` | Bloquea toda operación financiada con aviso claro en el HUD (`Economía desact.`). |

Si deseas activar CobbleDollars en las 12 mesas Grand en un servidor actualizado desde V4.2 que tenía `"minigameWagers": {}`, edita `config/cobbleroyale.json` sustituyendo `{}` por las entradas deseadas (o elimina la clave `minigameWagers` para adoptar los defaults de V4.3.0) y ejecuta `/casino admin reload`.

## 3. Procedimiento recomendado de respaldo y actualización

1. **Detén el servidor limpiamente** (`/stop`) asegurando que no queden rondas activas.
2. **Realiza una copia de seguridad completa** de:
   - `world/` (especialmente `world/playerdata/`, `world/data/cobbleroyale-economy.journal` y `world/region/`).
   - `config/cobbleroyale.json`.
   - `mods/cobble-royale-casino-4.2.0.jar`.
3. **Comprueba dependencias requeridas:**
   - Minecraft `1.21.1`, Java `21`, Fabric Loader `>= 0.17.2`, Fabric API `>= 0.116.6+1.21.1`.
   - Cobblemon `>= 1.8.0` (probado en `1.8.4+1.21.1`).
   - CobbleDollars `>= 2.0.0 < 3.0.0` (mínimo verificado: `2.0.0+Beta-5.1+1.21.1`; probado en `Beta 5.1` y `Beta 6.1`).
4. **Reemplaza el JAR** en `mods/` (elimina `cobble-royale-casino-4.2.0.jar` y coloca `cobble-royale-casino-4.3.0.jar`) tanto en servidor como en clientes.
5. **Inicia el servidor** y comprueba en el log:
   - `Initializing Cobble Royale Casino v4.3.0`
   - `Verified CobbleDollars <versión> runtime contract`
   - `Cobble Royale economy enabled with CobbleDollars`
6. **Verifica en juego:** ejecuta `/casino admin status` y `/casino admin diagnostics` confirmando `Economy=AVAILABLE`, `PendingOps=0` y mesas heredadas operativas.

## 4. Recuperación y vuelta atrás (Rollback)

- **Antes de ejecutar `/casino admin compact`:** el diario sigue en formato V1 (`CROYALE1`). Si necesitas revertir a V4.2, detén el servidor, restaura el JAR 4.2.0 y tu copia de `config/cobbleroyale.json`.
- **Después de ejecutar `/casino admin compact` (formato V2 `CROYALE2`):** V4.2 no lee checkpoints segmentados V2. Para volver a V4.2 debes restaurar la copia de seguridad coherente completa de `world/` (playerdata + journal juntos — **nunca** restaures un `.dat` antiguo con un diario más reciente, ya que el testigo fail-closed pausará la economía para impedir doble gasto).
- **Si aparece `Economy=PAUSED` tras una caída física:** inspecciona el log del servidor, no borres `cobbleroyale-economy.journal` ni `.compact.tmp`, verifica que `world/playerdata/` y `world/data/cobbleroyale-economy.journal` pertenezcan a la misma instantánea de respaldo y reinicia tras corregir el fallo de almacenamiento.

## 5. Evidencia de laboratorio V4.2 → V4.3

Verificado de forma reproducible en `RealV42MigrationCertificationTest` y `CasinoJournalSegmentedCheckpointTest`:
- Config real V4.2 (`schemaVersion: 6`, `minigameWagers: {}`, `STRICT`, límites personalizados, sin bloque `worldgen`) → conserva exactamente práctica `{}`, `STRICT` y todos los límites, inicializando `worldgen` desactivado.
- Diario binario V1 (`CROYALE1`) con rondas liquidadas + crédito pendiente (`op 4`) + `.dat` V4.2 (`witness=3`, saldo `1.100 CD`) → recupera crédito `+150 CD` exactamente una vez (`1.250 CD`), conserva estadísticas (`2` rondas, `150` apostados, `400` pagados), compacta limpiamente a V2 (`CROYALE2`) y reabre sin pérdidas.
- NBT heredado de `CasinoBlockEntity` y `MinigameBlockEntity` (`V3Version: 1`) y los 31 identificadores de catálogo validados al 100%.
