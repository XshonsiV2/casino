# Verificación de Cobble Royale 4.2.0

V4.2 procede de `engineering/v4.1-full-hardening` en `6084972329a74b56fbd35d18a0cb70900de9a776`. Se recuperó y publicó esa rama con los SHA originales. Los verificadores comprobaron los artefactos de V4.1. La rama nueva es `engineering/v4.2-production-ready`.

## Cambios comprobados

- El diario conserva un bloqueo estable al reemplazar el archivo y rechaza cabeceras existentes incompletas. La compactación informa fallos de I/O y pausa nuevas operaciones si la escritura falla. La recarga de configuración conserva una pausa por almacenamiento o testigo.
- Los mundos integrados verifican el testigo tanto en `playerdata` como en `level.dat` antes de confirmar. Las regresiones ejercitan la reserva antes de publicar el NBT, reembolsos, liquidación y recuperación después de reinicios. El caso dedicado de saturación confirma una sola devolución.
- Las acciones de red se vinculan al objeto de jugador conectado al servidor activo. El límite usa ticks de servidor y al desconectar se elimina la comprobación pendiente de entrada. Los créditos del diario se conservan.
- El arnés guarda el estado por juego y reabre el mundo para verificar el saldo y el testigo. Los doce minijuegos adicionales conservan práctica por defecto en los mundos normales.
- Se preservaron 31 montajes, 58 grupos de movimiento, modelos, texturas, colisiones, identificadores y plantillas. El verificador de V4 cotejó 13 NBT y completó la comparación de contratos con el JAR remapeado. [Auditoría](AUDIT_V42.md)

## Once recorridos financiados

Hi-Lo, Chuck-a-Luck, Red Dog, Fan-Tan, Andar Bahar, Boule, Stud, Mines, Limbo, Crash y Omaha completaron los recorridos que estaban pendientes en V4.1. El verificador coteja reserva, débito confirmado, resultado, crédito cuando corresponde y saldo después de reabrir el mundo. Cada prueba incluye su fixture sintético con diario, archivo de jugador y `level.dat`. Crash completó choque natural, retiro manual y reapertura en vuelo, entre sus cuatro rutas. Los registros muestran victorias y derrotas. Las devoluciones se verificaron también con GameTests y procesos interrumpidos. La cobertura por desenlace y por asiento figura en la matriz. [Matriz de juegos](QA_V42_MATRIX.csv)

El primer grupo mostró un error de plantilla del arnés durante la configuración. El primer reinicio de Crash requirió seguir la secuencia de desconexión vanilla. Se conservaron los registros y el volcado. Durante otra ejecución se editó el script que la inició y su envoltorio terminó con código 127 después de que el cliente completara el juego y el reinicio. El cotejo independiente aprobó los cinco saldos de ese grupo desde su diario y NBT. La primera captura terminal de Coin Flip aún mostraba la confirmación pendiente. El arnés esperó cuadros adicionales y la repetición mostró el emblema ganador, el retorno y el botón de nueva ronda. Cada estado queda registrado en las evidencias.

## Resultados del candidato

| Área | Estado | Evidencia |
| --- | --- | --- |
| JUnit | PASS | 385 pruebas, 46 suites, 0 fallos, errores u omitidas. |
| GameTest Beta 5.1 | PASS | 34 de 34, incluidos tres benchmarks. La repetición con 20 mesas activas también completó los 34 casos. |
| GameTest Beta 6.1 | PASS | 31 de 31. |
| Recorridos financiados pendientes | PASS | Once juegos, 14 rondas, tres reaperturas y saldo coherente con los archivos persistentes. |
| Coin Flip adicional con Beta 6.1 | PASS | Una ronda financiada a 1920×1080, `es_es` y escala 3. Saldo y testigo cotejados al reabrir un cuarto mundo. |
| Catálogo Grand y recarga de idioma | PASS | Los 17 juegos completaron el recorrido. La recarga de `es_es` posterior duró 21,56 s y el cliente continuó hasta guardar sus resultados. |
| Cinco compactas y saldos clásicos | PASS | Las cinco compactas completaron el ciclo con Beta 6.1, `es_mx`, 854×480 y escala 4. Diez partidas clásicas de ambas campañas cumplieron saldo inicial menos apuesta más retorno igual a saldo final. |
| Sodium e Iris | PASS | Coin Flip completó un recorrido en `es_es` con Sodium 0.6.13, Iris 1.8.8 y shaders desactivados, sobre llvmpipe. |
| Jugadores reales | PASS | Dos clientes Fabric en servidor dedicado por loopback offline. Cada uno apostó 25 fichas de práctica y recibió la casilla 5. Ambos reconectaron como espectadores. |
| Resistencia del diario | PASS | 1.800 segundos, 2.051 ciclos, 29 reaperturas y cero operaciones pendientes al cerrar cada lote muestreado. |
| Guardado de edificios | PASS | 249 anclajes, 13 segmentos y 66.145 bloques cotejados con el mundo guardado, sin diferencias. |
| Capturas de Palace | PASS | Quince tomas con cero secciones pendientes. Incluyen frente, parte posterior, ambos laterales, cubierta, vistas de salones, entrada y aérea. Se corrigió el recorte de frente y lateral este tras cargar las secciones, preparar la geometría y esperar cuadros completos. |
| JAR | PASS | El remapeo de la recompilación coincide byte por byte. Incluye 13 plantillas NBT y excluye clases de QA y JAR incrustados. |
| Aceptación para servidores públicos | PARTIAL | Pendientes de concurrencia superior a dos clientes, resistencia prolongada y verificación operativa. |

SHA-256 del JAR `32d9535b1ebf097c186de6c479b4b1590ef00e7bfcd8a0a250cff17f47a1f2c4`. El archivo `release/contents.json` registra los commits de compilación y la recompilación equivalente. Las revisiones posteriores se circunscriben al arnés, la CI y los informes. Los 17 juegos tienen una liquidación en cliente con saldo comprobado. En los doce minijuegos adicionales se verificó también la reapertura del mundo.

## Repetición

```sh
./gradlew test compileGametestJava verifyReleaseJar -x runGameTest
./gradlew -PcasinoBenchmark=true -PcasinoActiveTables=20 runGameTest
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
./gradlew --rerun-tasks verifyReleaseJar -x runGameTest
tools/replay_v41.sh build/qa/funded-42 en_us 1280 720 2 funded 07,08,09,10,11
tools/qa_v42_dedicated.sh build/qa/dedicated-42
```

Para cotejar una evidencia exportada, ejecuta `python3 tools/verify_v42_wallets.py <grupo> --world <grupo>/wallet-fixture`. El arnés del diario usa `tools/JournalSoak.java` con las clases compiladas del mod y Gson en su classpath. Recibe un directorio nuevo y la duración en segundos.

[Compatibilidad](COMPATIBILITY_V42.md) · [Economía](ECONOMY_V42_REPORT.md) · [Instalación](INSTALACION.md) · [Rendimiento](PERFORMANCE_V42_REPORT.md) · [Seguridad](SECURITY_V42_REPORT.md)
