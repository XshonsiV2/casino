# Informe de ingeniería de Cobble Royale V4.1

Rama `engineering/v4.1-full-hardening` desde `6bff7ccc18213fa54be3085826fb88f3238353da`. La versión de la compilación es `4.1.0-rc.1`. El candidato conserva la identidad y los recursos de V4. La aceptación global se clasifica como PARTIAL mientras queden rutas financiadas y clientes reales por verificar.

## Cambios

- Se compartieron `CasinoEconomy`, el diario, los checkpoints y el testigo entre los catálogos. Los doce juegos adicionales seleccionan práctica o una entrada fija configurable. Las manos de Stud y Omaha con varios participantes exigen confirmación individual. [Economía](ECONOMY_V41_REPORT.md)
- La compactación retiene los bloqueos durante el reemplazo. Las devoluciones saturadas se conservan para reintento. La primera ejecución de GameTest detectó un bloqueo entre una devolución y el hilo servidor. El código y el caso se corrigieron y las repeticiones continuaron hasta el cierre. [Auditoría](AUDIT_V41.md)
- Las rondas clásicas fijan la modalidad al aceptar la primera apuesta. Los cambios de modalidad o importe en un vestíbulo invalidan las acciones de una vista anterior. Las proyecciones privadas requieren el asiento y Crash conserva sus revisiones estructurales durante la telemetría. [Seguridad](SECURITY_V41_REPORT.md)
- Los lotes gráficos se ejecutan con idioma elegido al arranque, snapshots por partida y muestreo de memoria. La misma lógica de los cinco clásicos recorre las mesas Grand y sus variantes compactas. [Rendimiento](PERFORMANCE_V41_REPORT.md) · [Memoria](MEMORY_V41_REPORT.md)
- Las comparaciones de recursos conservan los 17 ensamblajes de juegos, 14 de mobiliario, 58 grupos de movimiento, 249 anclajes y 13 segmentos. La geometría y las interacciones de V4 siguen siendo la referencia. [Matriz](QA_V41_MATRIX.csv)

## Verificación del candidato

| Evidencia | Estado | Resultado |
| --- | --- | --- |
| JUnit | PASS | 379 pruebas en 46 suites, 0 fallos, errores u omitidas |
| GameTests Beta 5.1 | PASS | 34/34, incluidos tres escenarios de benchmark |
| GameTests Beta 6.1 | PASS | 31/31 |
| JAR | PASS | 2.914.014 bytes. La recompilación completa produjo el mismo archivo byte por byte. La comprobación incluye namespace intermediario, 13 NBT, cero JAR incrustados y cero clases QA |
| Catálogo Grand | PASS | Se completó al menos un ciclo real en cliente para cada uno de los 17 juegos. La matriz indica qué reglas adicionales se comprobaron mediante JUnit o GameTest |
| Saldos en los clásicos | PASS | Diez partidas Grand y compactas cotejaron saldo inicial y final con la apuesta y el retorno comunicado por el servidor |
| Devoluciones y recarga de configuración | PASS | Ambos perfiles dedicados comprobaron una sola devolución tras saturar el diario y preservaron el saldo durante una recarga con apuesta de práctica abierta |
| Coin Flip financiado | PASS | La victoria reservó 25 CD, acreditó 50 CD brutos y guardó 10.025 CD. La repetición de derrota guardó 9.975 CD desde 10.000 CD. Ambas cotejaron guardado, diario y testigo |
| Crash | PASS | Choque natural, eyección manual, cuatro cuadros distintos de vuelo 3D y reapertura con eyección durante la cuarta ronda. El saldo de práctica permaneció intacto |
| Compactas | PASS | Cinco rondas en `es_mx`, 854×480 y escala 4, más repetición de Blackjack con «Quedarse» y carta del crupier oculta |
| Geometría lógica | PASS | 480 configuraciones Grand, cinco resoluciones objetivo por escalas 1–4 y Auto en la suite clásica, y 336 sectores de rueda |
| Edificios colocados y guardados | PASS | 249 anclajes, 13 segmentos y 66.145 bloques comparados con el guardado. Cero diferencias |
| Fachadas en cliente | PARTIAL | El frente de Palace se ve completo. Las vistas laterales siguen recortadas al agotarse la espera de la cola de secciones |
| Aceptación global | PARTIAL | Cobertura por juego y entorno en la matriz y los pendientes |

SHA-256 del JAR

```text
802019ec1b389f97f389867576eeb6bfa04ba924fe3d98f1fe5d709211459c62
```

`release/contents.json` identifica la compilación original. `release/rebuilt-source.txt` identifica la última revisión del código de producción comprobada contra esos mismos bytes. Cada recorrido gráfico conserva su revisión y su configuración.

### Cliente, idioma y escala

| Resolución | Idioma | Escala | Recorrido aprobado |
| --- | --- | --- | --- |
| 854×480 | `es_mx` | 4 | Las cinco compactas |
| 1280×720 | `en_us` | 2 | Cinco clásicos Grand y juegos 12–17 |
| 1920×1080 | `es_es` | 3 | Juegos 06–11 |
| 2560×1440 | `en_us` | 1 | Coin Flip |
| 3440×1440 | `es_mx` | Auto | Coin Flip |

La tabla cubre una muestra gráfica de cada idioma, resolución y escala solicitados. La matriz detalla los controles y resultados cubiertos por juego. `client/client-measurements.csv` conserva tamaños lógicos y métricas de las ejecuciones.

### Edificios

Salón Royale colocó cuatro segmentos y comprobó 69 anclajes. Grand Royale Palace colocó nueve segmentos y comprobó 180 anclajes. El guardado contiene 16.277 y 49.868 bloques de las plantillas, respectivamente. El colocador aplica la orientación de la plantilla. JUnit recorre las posiciones y direcciones declaradas y GameTests cubre rotaciones de mobiliario y carga de mundos heredados.

Las tomas este y oeste de Palace muestran cubiertas recortadas con los interiores a la vista. La comparación del guardado verifica los bloques de cubierta. El método vanilla que espera el arnés consulta si está vacía la cola global de secciones del renderizador. Los avisos de espera se repiten en esas tomas. El defecto observado corresponde a la presentación de secciones en el cliente durante la captura. Queda pendiente conseguir capturas laterales completas. [Auditoría](AUDIT_V41.md)

## Repetición desde la rama

Usa Java 21 y el Gradle Wrapper 8.14.3. Para separar compilación, servidor y cliente:

```sh
./gradlew -PenableQaClient=true test compileGametestJava compileQaJava verifyReleaseJar -x runGameTest
./gradlew --rerun-tasks verifyReleaseJar -x runGameTest
./gradlew -PcasinoBenchmark=true runGameTest
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
python3 tools/verify_casino_art.py
python3 tools/verify_grand_v3.py
tools/replay_v41.sh build/qa/v41-compact es_mx 854 480 4 compact 01,02,03,04,05
tools/replay_v41.sh build/qa/v41-funded en_us 1280 720 2 funded 06
python3 tools/verify_v41_saved_wallet.py build/qa/v41-funded
```

Los directorios `client/funded-en` y `client/funded-final-en` incluyen una copia del diario y guardado del jugador sintético en `wallet-fixture/`. El mismo verificador admite `--world` con esa carpeta para comprobar los dos resultados guardados desde el paquete.

La prueba de cliente necesita un display con OpenGL. Los informes de GameTest se escriben por perfil en `build/run/gameTest` y los de JUnit en `build/test-results/test`. El verificador de JAR escribe el archivo `.sha256` en `build/libs`. [Compatibilidad](COMPATIBILITY_V41.md) · [Instalación](INSTALACION.md) · [Pendientes](KNOWN_ISSUES_V41.md)
