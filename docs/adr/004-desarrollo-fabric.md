# ADR-004 · Entorno de desarrollo Fabric con Cobblemon

## Contexto

El proyecto usa mappings oficiales de Mojang. Las publicaciones de Cobblemon en Modrinth vienen en el namespace intermediary y anidan Fabric Language Kotlin, GraalJS y MongoDB. Durante el remapeo de los mods de desarrollo, Loom elimina los JAR anidados de sus copias. El POM de Modrinth omite esas dependencias. Un primer arranque dedicado falló al cargar `kotlin/io/CloseableKt`. Al restaurar las bibliotecas, la reflexión de Kotlin falló al buscar `net.minecraft.class_2960` en el entorno Mojang. [Fuentes de Loom 1.13.6](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.13.6/fabric-loom-1.13.6-sources.jar) · [POM de Cobblemon 1.8.4](https://api.modrinth.com/maven/maven/modrinth/MdwFAVRL/PdOzYHKU/MdwFAVRL-PdOzYHKU.pom)

## Opciones

- Usar Loom con mappings Mojang, habilitar su remapeo de metadatos Kotlin y declarar las bibliotecas de ejecución que requiere Cobblemon.
- Probar solo con JAR del namespace intermediary en una instalación publicada. Esa opción deja sin cobertura el flujo de desarrollo `runClient` y los GameTests de Loom.
- Generar y mantener copias modificadas de los JAR. Ese flujo requiere una transformación adicional y mantenimiento por versión.

## Decisión

Aplicar el plugin Gradle Kotlin JVM 2.2.20 para activar `KotlinClasspathService` y `KotlinMetadataTinyRemapperExtension` de Loom. El código del mod usa Java 21. Añadir Fabric Language Kotlin 1.13.6+kotlin.2.2.20, GraalJS 22.3.0 y MongoDB Driver Sync 4.10.2 al entorno de ejecución de Gradle en las versiones que usa Cobblemon. Clasificar ICU4J 73.2 como biblioteca del servidor de desarrollo conserva el acceso de Showdown a ICU cuando Loom filtra las bibliotecas exclusivas del cliente. El JAR publicado de Cobble Royale conserva sus dependencias declaradas en `fabric.mod.json`. [Configuración Fabric de Cobblemon 1.8.4](https://gitlab.com/cable-mc/cobblemon/-/blob/1.8.4/fabric/build.gradle.kts) · [Fuentes de Loom](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.13.6/fabric-loom-1.13.6-sources.jar)

## Consecuencias

`./gradlew genSources` genera las fuentes Mojang de los source sets común y cliente. `./gradlew runGameTest` arranca Fabric en un mundo dedicado de pruebas. Las versiones de Cobblemon y CobbleDollars se pueden seleccionar con `-Pcobblemon_release` y `-Pcobbledollars_release` usando los IDs publicados de Modrinth.
