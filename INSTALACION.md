# Instalación de Cobble Royale V4.1

Usa **Minecraft Java 1.21.1, Java 21 y Fabric**. El conjunto verificado usa Fabric Loader 0.20.1, Fabric API 0.116.18+1.21.1 y Cobblemon 1.8.4+1.21.1. Elige CobbleDollars Beta 5.1 o Beta 6.1 para 1.21.1 según la cobertura documentada. [Matriz de compatibilidad](COMPATIBILITY_V41.md)

1. Descarga `cobble-royale-casino-4.1.0-rc.1.jar` y su archivo `.sha256`. Comprueba el SHA-256 desde la carpeta de descarga con `sha256sum -c cobble-royale-casino-4.1.0-rc.1.jar.sha256` en Linux o con `Get-FileHash .\cobble-royale-casino-4.1.0-rc.1.jar -Algorithm SHA256` en PowerShell.
2. Detén Minecraft y el servidor si estás actualizando. Guarda una copia del mundo completo y de `config/cobbleroyale.json`, incluido el diario junto con los datos de jugador.
3. Sustituye el JAR anterior en la carpeta `mods/` de la instancia Fabric. Instala Fabric API, Cobblemon y CobbleDollars. En multijugador usa las mismas versiones del mod y las dependencias en el servidor y los clientes.
4. Arranca el mundo y comprueba `/casino admin diagnostics` si tienes permisos de operador. En una instalación nueva el catálogo está en la pestaña creativa Cobble Royale.
5. Si vas a habilitar rondas financiadas en los minijuegos adicionales, edita `minigameWagers` y recarga. La actualización preserva los saldos existentes y el modo de práctica de esas mesas. [Administración](docs/ADMIN_V41.md)
