# Guía de Instalación — Cobble Royale V4.3.0

## 1. Artefacto final de distribución

- **Archivo:** `cobble-royale-casino-4.3.0.jar`
- **Ruta en la carpeta de distribución:** `dist/v4.3.0/cobble-royale-casino-4.3.0.jar`
- **Tamaño:** `3.068.894` bytes (`2,93 MiB`)
- **SHA-256:** `e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d`

Comprobación rápida de integridad en Linux:

```bash
(cd dist/v4.3.0 && sha256sum -c cobble-royale-casino-4.3.0.jar.sha256)
```

## 2. Requisitos obligatorios

- **Minecraft Java Edition:** `1.21.1`
- **Java Runtime:** **Java 21** (OpenJDK 21+)
- **Cargador:** Fabric Loader `>=0.17.2` (probado en `0.20.1`)
- **Mods requeridos (cliente y servidor):**
  - Fabric API `>=0.116.6+1.21.1` (probado en `0.116.18+1.21.1`)
  - Cobblemon `>=1.8.0` para 1.21.1 (probado en `1.8.4+1.21.1`)
  - CobbleDollars `>=2.0.0 <3.0.0` (certificado en **Beta 5.1** `2.0.0+Beta-5.1+1.21.1` y **Beta 6.1** `2.0.0+Beta-6.1+1.21.1`)

## 3. Instalación manual en Modrinth App (recomendada)

1. Crea o selecciona una instancia de **Minecraft 1.21.1** con **Fabric Loader** (`>=0.17.2`) y **Java 21**.
2. Instala desde Modrinth dentro de esa instancia: **Fabric API**, **Cobblemon** (`1.8.4`) y **CobbleDollars** (`Beta 5.1` o `Beta 6.1`).
3. Si actualizas desde una versión anterior de Cobble Royale, **realiza primero una copia de seguridad** de la carpeta `saves/<mundo>/` y de `config/cobbleroyale.json`, y retira cualquier `cobble-royale-casino-4.2.0.jar` antiguo de la carpeta `mods/`.
4. Abre la carpeta de la instancia en Modrinth App (**Opciones → Abrir carpeta → `mods/`**) y copia el archivo `dist/v4.3.0/cobble-royale-casino-4.3.0.jar` desde la carpeta de distribución del repositorio.
5. Inicia la instancia y verifica en el menú de mods o en el registro de arranque la línea `Cobble Royale 4.3.0` y el estado con `/casino admin diagnostics`.

## 4. Instalación en servidor dedicado Fabric 1.21.1

1. Detén el servidor y crea una copia de seguridad completa de `world/` (incluidos `world/playerdata/`, `world/data/cobbleroyale-economy.journal*`) y `config/cobbleroyale.json`.
2. Elimina versiones anteriores de `cobble-royale-casino-*.jar` en `mods/`.
3. Copia `cobble-royale-casino-4.3.0.jar` en `mods/` del servidor **y** en `mods/` de cada cliente.
4. Verifica que el servidor ejecute **Java 21** y las dependencias de la sección 2.
5. Inicia el servidor y confirma en consola:
   - `Cobble Royale 4.3.0` cargado sin errores.
   - `/casino admin status` muestra `Economy=ENABLED` y `CobbleDollars` disponible.

## 5. Configuración inicial relevante (`config/cobbleroyale.json`)

- **CobbleDollars en los 17 juegos:** En instalaciones nuevas, los 5 juegos clásicos y los 12 minijuegos Grand quedan configurados con entradas en CobbleDollars por defecto (`100 CD` en 11 minijuegos Grand y `1.000 CD` en Omaha). Para poner mesas concretas en práctica, usa `"minigameWagers": {}` o `"demoOnlyMode": true`.
- **Generación natural:** Permanece **desactivada por defecto** (`"v3NaturalGenerationEnabled": false`). Para activarla en chunks nuevos, cámbiala a `true` y reinicia el servidor. Consulta [WORLDGEN_V43_REPORT.md](WORLDGEN_V43_REPORT.md) y [MIGRATION_V43.md](MIGRATION_V43.md).
- **Colocación administrativa de edificios:** Usa `/casino admin structure inspect grand_royale_palace` o `salon_royale` y `/casino admin structure place ...` (OP nivel `structureAdminPermissionLevel`, por defecto `3`).
