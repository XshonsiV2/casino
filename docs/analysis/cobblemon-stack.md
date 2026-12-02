# Verificación de Cobblemon y Fabric

Consulta del 2 de diciembre de 2026. Se contrastaron catálogos oficiales, metadatos Maven y los JAR Fabric de Cobblemon para Minecraft 1.21.1. El tamaño y los hashes SHA-1 y SHA-512 de los dos JAR locales coinciden con los publicados por Modrinth. Las rutas Maven de los dos JAR y de CobbleDollars Beta-5.1 responden con una redirección a una descarga disponible. La compilación del mod y el arranque dedicado se comprobarán después de CP0. [Cobblemon 1.8.4](https://api.modrinth.com/v2/version/PdOzYHKU) · [Cobblemon 1.8.1](https://api.modrinth.com/v2/version/gBW3vLC7)

## Nombre y Mod ID

**Cobble Royale Casino** y **`cobbleroyale`** quedan como nombre e ID propuestos. El nombre exacto devuelve cero proyectos en ambos catálogos. Los accesos directos a `cobbleroyale` y `cobble-royale-casino` devolvieron HTTP 404. La búsqueda del ID en CurseForge devolvió cuatro coincidencias aproximadas de otros proyectos. La comprobación cubre fichas públicas y slugs indexados. [Modrinth por nombre](https://api.modrinth.com/v2/search?query=Cobble%20Royale%20Casino) · [Modrinth por ID](https://api.modrinth.com/v2/search?query=cobbleroyale) · [CurseForge por nombre](https://www.curseforge.com/minecraft/search?search=Cobble%20Royale%20Casino) · [CurseForge por ID](https://www.curseforge.com/minecraft/search?search=cobbleroyale)

## Versiones para la matriz de validación

| Componente | Versión verificada y uso previsto | Fuente |
| --- | --- | --- |
| Minecraft y Java | Minecraft **1.21.1** con toolchain **Java 21** y mappings oficiales Mojang. Los dos JAR declaran `minecraft: 1.21.1` y `java: 21` en `fabric.mod.json`. | [Cobblemon 1.8.4](https://api.modrinth.com/v2/version/PdOzYHKU) · [Cobblemon 1.8.1](https://api.modrinth.com/v2/version/gBW3vLC7) |
| Gradle y Loom | **Gradle 8.14.3** y **Loom 1.13.6**. El descriptor del plugin indica API Gradle 8.14 y JVM 21. | [Distribuciones de Gradle](https://services.gradle.org/versions/all) · [Descriptor de Loom](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.13.6/fabric-loom-1.13.6.module) |
| Fabric Loader | **0.20.1** figura como estable para 1.21.1 en Fabric Meta. Los JAR de Cobblemon elevan el mínimo efectivo a **0.17.2**. | [Fabric Meta para 1.21.1](https://meta.fabricmc.net/v2/versions/loader/1.21.1) |
| Fabric API | **0.116.18+1.21.1**, la última publicación de la rama pedida según Maven. El mínimo que declaran ambas versiones de Cobblemon es **0.116.6+1.21.1**. | [Metadatos Maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml) · [POM de 0.116.18](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.116.18+1.21.1/fabric-api-0.116.18+1.21.1.pom) |
| Cobblemon de compilación | **1.8.4**, último 1.8.x Fabric listado para Minecraft 1.21.1. Modrinth muestra el número de versión `1.8.4F` y el JAR usa `1.8.4+1.21.1`. Coordenada `maven.modrinth:MdwFAVRL:PdOzYHKU`. | [Versión](https://api.modrinth.com/v2/version/PdOzYHKU) · [POM](https://api.modrinth.com/maven/maven/modrinth/MdwFAVRL/PdOzYHKU/MdwFAVRL-PdOzYHKU.pom) |
| Cobblemon de compatibilidad | **1.8.1**. Coordenada `maven.modrinth:MdwFAVRL:gBW3vLC7`. Los dos JAR declaran ID `cobblemon`, entorno `*` y licencia `MPL-2.0`. | [Versión](https://api.modrinth.com/v2/version/gBW3vLC7) · [POM](https://api.modrinth.com/maven/maven/modrinth/MdwFAVRL/gBW3vLC7/MdwFAVRL-gBW3vLC7.pom) |
| Fabric Language Kotlin | Ambos JAR anidan `META-INF/jars/fabric-language-kotlin-1.13.6+kotlin.2.2.20.jar`. El metadato del JAR anidado confirma ID `fabric-language-kotlin` y versión **1.13.6+kotlin.2.2.20**. | [Maven de Fabric](https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/1.13.6+kotlin.2.2.20/) · [Artefacto Cobblemon 1.8.4](https://api.modrinth.com/v2/version/PdOzYHKU) |
| CobbleDollars de referencia | **2.0.0+Beta-5.1**, coordenada `maven.modrinth:s7N7AsqL:cqsHXSXe`. | [Versión](https://api.modrinth.com/v2/version/cqsHXSXe) · [POM](https://api.modrinth.com/maven/maven/modrinth/s7N7AsqL/cqsHXSXe/s7N7AsqL-cqsHXSXe.pom) |
| CobbleDollars de compatibilidad | **2.0.0+Beta-6**, coordenada `maven.modrinth:s7N7AsqL:yWsg35wD`. **2.0.0+Beta-6.1**, coordenada `maven.modrinth:s7N7AsqL:NQdxKsW7`. | [Beta-6](https://api.modrinth.com/v2/version/yWsg35wD) · [Beta-6.1](https://api.modrinth.com/v2/version/NQdxKsW7) |

En esta combinación Fabric Language Kotlin ya llega con Cobblemon. Los POM de Modrinth inspeccionados carecen de dependencias transitivas declaradas. Fabric API y las dependencias directas del mod se resolverán explícitamente en Gradle. [POM de Cobblemon 1.8.4](https://api.modrinth.com/maven/maven/modrinth/MdwFAVRL/PdOzYHKU/MdwFAVRL-PdOzYHKU.pom) · [POM de CobbleDollars Beta-5.1](https://api.modrinth.com/maven/maven/modrinth/s7N7AsqL/cqsHXSXe/s7N7AsqL-cqsHXSXe.pom)

Loom 1.13.6 incluye `fabricApi.configureDataGeneration()` y `fabricApi.configureTests(...)`. Sus fuentes confirman el source set `gametest` cuando se habilita su creación y un run de GameTest heredado del servidor. El POM de Fabric API 0.116.18 declara `fabric-gametest-api-v1` 2.0.5+6fc22b9919. Para la primera validación corresponde habilitar el GameTest de servidor y desactivar la opción de GameTest del cliente, habilitada por defecto en Loom. [Fuentes publicadas de Loom](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.13.6/fabric-loom-1.13.6-sources.jar) · [POM de Fabric API](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.116.18+1.21.1/fabric-api-0.116.18+1.21.1.pom)

## Referencias de registro para decoración

Los seis IDs de ítem aparecen en el tag `data/cobblemon/tags/item/poke_balls.json` y tienen modelo de inventario en `assets/cobblemon/models/item/` en ambos JAR. El código oficial de ambas versiones registra cada ítem a partir del nombre de su Poké Ball. [Registro en 1.8.1](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.1/common/src/main/kotlin/com/cobblemon/mod/common/CobblemonItems.kt) · [Registro en 1.8.4](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.4/common/src/main/kotlin/com/cobblemon/mod/common/CobblemonItems.kt) · [Nombres en 1.8.4](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.4/common/src/main/kotlin/com/cobblemon/mod/common/api/pokeball/PokeBalls.kt)

| Ítem | ID de registro |
| --- | --- |
| Poké Ball | `cobblemon:poke_ball` |
| Great Ball | `cobblemon:great_ball` |
| Ultra Ball | `cobblemon:ultra_ball` |
| Master Ball | `cobblemon:master_ball` |
| Luxury Ball | `cobblemon:luxury_ball` |
| Premier Ball | `cobblemon:premier_ball` |

Sonidos con registro verificado en `CobblemonSounds` y definición en `assets/cobblemon/sounds.json` de ambas versiones, aptos para seleccionar como referencias en ejecución. [Registro en 1.8.1](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.1/common/src/main/kotlin/com/cobblemon/mod/common/CobblemonSounds.kt) · [Registro en 1.8.4](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.4/common/src/main/kotlin/com/cobblemon/mod/common/CobblemonSounds.kt)

| Uso posible | ID de evento |
| --- | --- |
| Controles | `cobblemon:gui.click`, `cobblemon:pc.click` |
| Confirmación visual | `cobblemon:gui.levelup`, `cobblemon:poke_ball.send_out` |
| Movimiento de una pieza decorativa | `cobblemon:poke_ball.hit`, `cobblemon:poke_ball.throw` |
| Detalle ambiental de monedas | `cobblemon:block.relic_coin_pouch.place` |

Tags de ítems presentes en los dos artefactos. Los tags agrupan recursos decorativos para recetas o selección de ambientación. La economía del casino usa exclusivamente saldos de CobbleDollars. [Artefacto 1.8.1](https://api.modrinth.com/v2/version/gBW3vLC7) · [Artefacto 1.8.4](https://api.modrinth.com/v2/version/PdOzYHKU)

| Tag | Contenido comprobado |
| --- | --- |
| `#cobblemon:poke_balls` | Las seis bolas de la tabla y el tag anidado `#cobblemon:ancient_poke_balls`. |
| `#cobblemon:tier_1_poke_balls` a `#cobblemon:tier_5_poke_balls` | Ejemplos de membresía: Poké Ball y Premier en nivel 1, Great en nivel 2, Ultra y Luxury en nivel 3 y Master en nivel 5. |
| `#cobblemon:apricorns` | Siete colores de bonguris. |
| `#cobblemon:berries` | Ocho ítems de baya en los dos artefactos inspeccionados. |

Las referencias de ítems y sonidos se resolverán mediante los registros en ejecución. Los modelos, texturas y audio propios del casino se producirán aparte.
