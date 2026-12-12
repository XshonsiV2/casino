# Verificación del rediseño

El JAR probado en Modrinth coincide con la suma SHA-256 de la compilación verificada. Las imágenes de referencia y del rediseño usan Minecraft Java 1.21.1 a 1900 × 1032 con shaders desactivados. La partida de prueba del perfil CASINO PRUEBAS se creó desde cero.

| Verificación | Resultado |
|---|---|
| Java 21, Gradle `test` | 542 pruebas unitarias aprobadas |
| Fabric `runGameTest` | 101 pruebas aprobadas con CobbleDollars Beta-5.1 |
| Worldgen por segmentos | Ambos edificios, cuatro rotaciones, todas sus piezas Grand orientadas y verificadas en servidor |
| Comando registrado | `/casino admin structure place` comprobado para ambos edificios |
| Comerciantes | Ocho por edificio, poses y acceso frontal válidos, reinstalación idempotente |
| Vitrinas | Cinco figuras, especie verificada en los datos del objeto y orientación comprobada en cada rotación |
| Compatibilidad | Prueba de una plantilla histórica del Salon y verificación del contenido de los 26 NBT en el JAR |
| Modrinth App | Fabric Loader 0.20.1, Cobblemon 1.8.4, CobbleDollars Beta-6.1, ocho vendedores y 359/140 anclajes verificados |
| Capturas reales | 17 de referencia y 65 de los edificios reconstruidos |
| JAR | `verifyReleaseJar` y comprobación independiente de la suma SHA-256 |

## Reproducción

Con Java 21, ejecutar los comandos en una copia de trabajo aislada. Para repetir el conjunto de GameTests, se usa un directorio de ejecución nuevo o se aparta el directorio de prueba de la ejecución anterior.

```bash
python tools/grand_v3_structures.py --check
./gradlew test runGameTest verifyReleaseJar
./gradlew -PenableQaClient remapVenueQaJar
```

La tarea de captura genera un JAR de QA separado en `build/venue-qa`. En el perfil de pruebas se instala junto al JAR verificado para que el cliente cree una partida plana nueva y genere la serie de capturas. Los techos se retiran al final únicamente en esa partida de QA. El JAR de distribución queda en `build/libs`.

- [Informe de GameTests](gametest.xml)
- [SHA-256 del JAR](JAR.sha256)
- [Registro de Modrinth](minecraft-modrinth.json)
