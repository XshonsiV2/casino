# Progreso V4.1

Rama `engineering/v4.1-full-hardening`, base `6bff7ccc18213fa54be3085826fb88f3238353da`. Fase actual J. Empaquetado y verificación de `4.1.0-rc.1`.

| Fase | Estado | Evidencia |
| --- | --- | --- |
| A. Auditoría | PASS | Inventario P0 a P3 con causa, impacto, corrección y verificación por hallazgo. |
| B. Economía | PARTIAL | Servicio y diario compartidos. Doce controladores financiables. Partidas financiadas en los cinco clásicos y Coin Flip. |
| C. Juegos | PARTIAL | Los 17 ciclos Grand se completaron. La matriz identifica las reglas y rutas pendientes. |
| D. Autoridad y seguridad | PARTIAL | Privacidad, concurrencia simulada, recuperación, cadencia y configuración. Falta el recorrido dedicado con varios clientes reales. |
| E. Cliente y UX | PARTIAL | Cinco compactas jugadas. Muestras en tres idiomas, cinco resoluciones y escalas 1–4 y Auto. |
| F. Rendimiento y memoria | PARTIAL | Percentiles de frame y tick, 250 mesas inactivas, memoria nativa JVM y cgroup. La señal 137 histórica queda sin causa confirmada. |
| G. Edificios | PARTIAL | 249 anclajes, 13 segmentos y 66.145 bloques cotejados con el guardado. Recorte visual en tomas laterales de Palace. |
| H. Pruebas | PARTIAL | 379 JUnit, 34 GameTests Beta 5.1 y 31 Beta 6.1, verificaciones de recursos, snapshots y partidas en cliente. |
| I. Compatibilidad | PARTIAL | Servidor Beta 5.1 y 6.1. Cliente Beta 5.1. |
| J. Empaquetado | PASS | JAR remapeado reproducible, SHA-256, manifiesto, documentación y rama en Git bundle. |

## Código, decisiones y verificaciones

- Servicio económico compartido en `CasinoEconomy`, `CasinoJournal`, `TableSession` y `MinigameSession`. Los doce controladores adicionales usan `minigameWagers` para la entrada fija. La migración conserva los puntos fuera del saldo persistente. Stud y Omaha requieren confirmación individual. `e077327`, `16fed86`, `76102d6`, `3916fbb` y `ff4adbf`.
- El primer GameTest de devolución quedó esperando un futuro que dependía del mismo hilo. Se conservó el volcado y se desacopló la confirmación durable del siguiente tick. `a3720ef` y `02d2fc7`.
- Los escenarios cliente de `GrandFullPlaythroughQa` se dividieron por idioma y grupos. El primer intento financiado registró una pérdida válida y una apertura de GUI incompleta en la evidencia. La repetición registró la apertura, una victoria y su guardado. Una última repetición confirmó la derrota. `fdef5f0`, `04c37af`, `3b618e9`, `5a57204` y `018b1ed`.
- El código de cliente, las traducciones y sus pruebas cubren la denominación, cinco compactas y la reapertura de Crash en vuelo. El primer grupo de Crash completó tres rutas y quedó bloqueado al volver a embarcar. Se añadió respuesta al limitar acciones y la campaña final completó las cuatro. `f4095c7`, `53e8b81`, `a07908f` y `0d9f1c3`.
- `040db4d` añadió las regresiones de cola saturada y recarga de configuración. El caso de devolución verifica saldo y testigo tras una sola acreditación. El verificador de Coin Flip admite el diario y guardado exportados.
- La comparación con V4 comprobó los archivos de geometría, modelos, texturas, blockstates y estructuras. Los informes y la matriz enlazan el alcance de cada prueba. Las capturas son de entornos de QA desechables.

La próxima validación cubre las 11 rutas financiadas restantes con clientes reales, junto con recargas, desconexiones y reingresos. Queda medir carga activa sostenida y capturar ambos laterales de Palace completos. [Pendientes](KNOWN_ISSUES_V41.md)
