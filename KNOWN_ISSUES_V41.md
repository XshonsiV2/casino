# Pendientes V4.1

| Área | Estado | Evidencia pendiente |
| --- | --- | --- |
| Rondas financiadas en vivo | PARTIAL | El arnés con validación de saldo y diario en cliente cubre Coin Flip. Once juegos adicionales aún requieren su recorrido financiado. Coin Flip requiere comprobar el reingreso con créditos pendientes. |
| Varios clientes reales | NOT RUN | Repetir Stud, Hold'em, Omaha, ruletas y Crash con conexiones reales a un servidor dedicado. El arnés gráfico usa un cliente integrado y los GameTests ejercitan estados de varias personas mediante jugadores simulados. |
| UX exhaustiva | PARTIAL | Completar producto cartesiano de idiomas, resoluciones, escalas, estados, teclado, ratón y asientos. La geometría lógica se comprueba por separado de los controles renderizados. |
| Memoria y señal 137 de V4 | PARTIAL | Falta correlacionar la terminación original con contadores y señales de la máquina de esa ejecución. El arnés V4.1 aporta su propia telemetría. |
| Estructuras | PARTIAL | Probar navegación humana desde todos los 249 anclajes, ciclos de carga en mundos actualizados. Las vistas laterales de Palace presentan secciones sin renderizar durante la captura. El guardado verificado contiene toda la cubierta. El colocador utiliza la orientación de las plantillas. |
| Rendimiento | PARTIAL | Obtener bytes de red, medir memoria gráfica y cargas prolongadas con más de 12 mesas activas, y caracterizar los picos de guardado en `INSTANT`. |
| Compatibilidad | NOT RUN | Cliente Beta 6.1, Fabric Loader mínimo, Sodium, Iris, shaders y GPU física. |
| Audio | NOT RUN | El cliente de QA carece de un dispositivo OpenAL. Falta escuchar los efectos durante partidas. |
| Almacenamiento extremo | PARTIAL | Medir saturación sostenida, disco lleno y fallos de reemplazo en dispositivos reales mientras juegan múltiples clientes. La saturación se inyectó mediante el límite del diario en GameTest y se comprobó la devolución en el guardado. |

La rama entrega la versión candidata `4.1.0-rc.1`. La cobertura individual y las comprobaciones ejecutadas figuran en el informe y la matriz. [Informe](ENGINEERING_V41_REPORT.md) · [Matriz](QA_V41_MATRIX.csv)
