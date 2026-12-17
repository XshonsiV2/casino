# Instalación de Casinomon Royale 1.0.1

Usa **Minecraft Java 1.21.1, Java 21 y Fabric**. El conjunto certificado utiliza Fabric Loader `>=0.17.2` (probado `0.20.1`), Fabric API `>=0.116.6+1.21.1` (probado `0.116.18+1.21.1`), Cobblemon `>=1.8.0` (probado `1.8.4+1.21.1`) y CobbleDollars `>=2.0.0 <3.0.0` (certificado en **Beta 5.1** y **Beta 6.1**). Consulta la [guía completa de instalación 1.0.0](docs/INSTALLATION_V1.0.0.md) y la [matriz de compatibilidad](docs/COMPATIBILITY_V43.md).

1. Descarga `casinomon-royale-1.0.1.jar` y su archivo `.sha256`. Comprueba la integridad con `sha256sum -c casinomon-royale-1.0.1.jar.sha256` en Linux o `Get-FileHash .\casinomon-royale-1.0.1.jar -Algorithm SHA256` en PowerShell.
2. Si estás actualizando desde una versión anterior, detén Minecraft o el servidor y crea una copia de seguridad completa de la carpeta del mundo (incluidos `playerdata/` y `data/cobbleroyale-economy.journal*`) y de `config/cobbleroyale.json`.
3. Retira cualquier JAR antiguo de la carpeta `mods/` y coloca `casinomon-royale-1.0.1.jar` junto con Fabric API, Cobblemon y CobbleDollars (mismas versiones en servidor y clientes).
4. Al actualizar desde 1.0.0, revisa `config/cobbleroyale.json` del servidor o de tu instancia local. Para activar los casinos en el Overworld, cambia `"v3NaturalGenerationEnabled": false` a `true`. Las configuraciones nuevas ya lo activan. Conserva el resto del archivo.
5. Inicia Minecraft o el servidor y verifica en consola `Initializing Casinomon Royale v1.0.1` y `/casino admin diagnostics` si tienes permisos de operador. En modo creativo encontrarás el catálogo en la pestaña **Casinomon Royale**.
6. En instalaciones nuevas, los 17 juegos tienen entradas en CobbleDollars activas por defecto (`100 CD` en 11 minijuegos Grand y `1.000 CD` en Omaha). Las instalaciones actualizadas preservan sus saldos, estadísticas, bloques, estructuras y configuración `config/cobbleroyale.json` existentes (el identificador interno `cobbleroyale` y los comandos `/casino` se mantienen sin cambios).

## Comprobar la generación

Con la generación de estructuras habilitada, explora chunks nuevos. Los edificios necesitan terreno apto y pueden quedar lejos del punto de aparición. En el Overworld puedes buscarlos con permisos para ejecutar comandos.

```mcfunction
/locate structure cobbleroyale:grand_royale_palace
/locate structure cobbleroyale:salon_royale
```
