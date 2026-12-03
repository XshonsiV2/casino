# Guía de Instalación — Cobble Royale Grand V3.2

## 1. Requisitos

| Componente | Versión requerida |
|---|---|
| Minecraft Java Edition | `1.21.1` |
| Java Runtime | `Java 21` o superior |
| Fabric Loader | `>= 0.17.2` (probado en `0.20.1`) |
| Fabric API | Compatible con `1.21.1` (probado en `0.116.18+1.21.1`) |
| Cobblemon | `>= 1.8.0` (probado en `1.8.4+1.21.1`) |
| CobbleDollars | Compatible con `1.21.1` (probado en `2.0.0+Beta-5.1+1.21.1`) |

---

## 2. Instalación en Cliente (Singleplayer / LAN / Multijugador)

1. Asegúrate de tener instalado el perfil **Fabric 1.21.1** con **Java 21**.
2. Copia en tu carpeta `.minecraft/mods/` (o la carpeta `mods/` de tu instancia de Prism/Modrinth/CurseForge):
   - `fabric-api` (`1.21.1`)
   - `cobblemon` (`1.21.1`)
   - `cobbledollars` (`1.21.1`)
   - **`cobble-royale-casino-0.1.0-alpha.jar`**
3. (Recomendado) Verifica la integridad del archivo con `SHA256.txt`:
   - Linux / macOS:
     ```bash
     sha256sum -c SHA256.txt
     ```
   - Windows (PowerShell):
     ```powershell
     Get-FileHash .\cobble-royale-casino-0.1.0-alpha.jar -Algorithm SHA256
     ```
4. Inicia Minecraft 1.21.1. Todos los bloques estarán disponibles en la pestaña creativa **Cobble Royale** y los muebles decorativos contarán con recetas en modo Supervivencia.

---

## 3. Instalación en Servidor Dedicado Fabric 1.21.1

1. Instala exactamente las mismas versiones de **Fabric Loader**, **Fabric API**, **Cobblemon**, **CobbleDollars** y **`cobble-royale-casino-0.1.0-alpha.jar`** en la carpeta `mods/` del servidor y de todos los clientes.
2. El archivo de configuración se genera automáticamente en `config/cobbleroyale.json` al primer arranque.
3. Comandos administrativos útiles (nivel OP 2 por defecto):
   - `/casino admin status` — estado general del mod y de la economía CobbleDollars.
   - `/casino admin diagnostics` — diagnóstico de sesiones activas, mesas y journal.
   - `/casino admin structure inspect salon_royale` — inspección previa no destructiva.
   - `/casino admin structure place salon_royale` — coloca el edificio **Salón Royale** (`48×56×23`, 69 anclajes).
   - `/casino admin structure place grand_royale_palace` — coloca el edificio **Grand Royale Palace** (`96×96×28`, 180 anclajes).

> **Nota sobre economía:** Los **5 juegos clásicos** (`Slots`, `Blackjack`, `Hold'em`, `Ruleta Europea`, `Ruleta Americana`, tanto compactos como Grand V3) utilizan **CobbleDollars** virtuales del servidor (o modo Práctica). Los **12 minijuegos Grand V3** (`Coin Flip`, `Hi-Lo`, `Chuck-a-Luck`, `Red Dog`, `Fan-Tan`, `Andar Bahar`, `Boule`, `Stud`, `Mines`, `Limbo`, `Crash`, `Omaha`) operan con **puntos gratuitos de sesión** completamente independientes de CobbleDollars.
