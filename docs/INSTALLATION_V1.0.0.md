# Guía de Instalación — Casinomon Royale 1.0.0

## 1. Artefacto oficial de distribución

- **Archivo:** `casinomon-royale-1.0.0.jar`
- **Ruta en distribución:** `dist/v1.0.0/casinomon-royale-1.0.0.jar`
- **Tamaño:** `3.070.216` bytes (`2,93 MiB`)
- **SHA-256:** `929dcfa794c6c1cc2ce2a1f61b5afde082adacf770d61696124a2b8dda60f98c`

Comprobación de integridad en Linux:

```bash
(cd dist/v1.0.0 && sha256sum -c casinomon-royale-1.0.0.jar.sha256)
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
3. Si actualizas desde una build previa de desarrollo, **respalda primero** `saves/<mundo>/` y `config/cobbleroyale.json`, y retira cualquier JAR anterior de `mods/`.
4. Abre la carpeta de la instancia (**Opciones → Abrir carpeta → `mods/`**) y copia `dist/v1.0.0/casinomon-royale-1.0.0.jar`.
5. Inicia Minecraft y confirma en el menú de mods **Casinomon Royale 1.0.0** y en el log `Initializing Casinomon Royale v1.0.0`.

## 4. Instalación en servidor dedicado Fabric 1.21.1

1. Detén el servidor y realiza copia de seguridad completa de `world/` (incluidos `world/playerdata/`, `world/data/cobbleroyale-economy.journal*`) y `config/cobbleroyale.json`.
2. Retira versiones anteriores de `mods/` y coloca `casinomon-royale-1.0.0.jar` tanto en el servidor como en los clientes.
3. Arranca con **Java 21** y comprueba `/casino admin status` y `/casino admin diagnostics`.

## 5. Compatibilidad de actualización y configuración (`config/cobbleroyale.json`)

- **Identificador interno estable:** El mod mantiene el ID interno `cobbleroyale` y el archivo `config/cobbleroyale.json`, por lo que todos los bloques, entidades, mundos, saldos, diarios y estadísticas previos cargan sin migraciones destructivas.
- **Comandos:** Se conservan todos los comandos `/casino`.
- **Generación natural:** Permanece desactivada por defecto (`"v3NaturalGenerationEnabled": false`); actívala y reinicia para generar **Grand Royale Palace** y **Salon Royale** en chunks nuevos.
