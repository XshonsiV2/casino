# Alcance pendiente de V4.2

**Aceptación global PARTIAL.** El JAR se identifica como `4.2.0`. La cobertura restante afecta a la certificación para servidores públicos.

| Área | Estado | Prueba pendiente |
| --- | --- | --- |
| 5, 10 y 20 conexiones reales | NOT RUN | Cloud tiene dos CPU y 8 GiB. El ensayo de dos clientes completó con un pico muestreado de 7.720 MiB después de eliminar los daemons de cliente. Los escenarios de más identidades se ejercitaron mediante simulación y el arnés de diario. |
| Interrupción multijugador financiada | PARTIAL | Los doce minijuegos adicionales se verificaron en un cliente integrado. Falta desconectar, destruir mesas y cambiar de dimensión durante una liquidación en un servidor dedicado con varios clientes. |
| Almacenamiento en carga pública | PARTIAL | Hay inyección de saturación, escrituras incompletas, I/O en compactación y caída de procesos. Faltan una carga sostenida de disco lento o lleno y una interrupción del proceso de Minecraft entre cada frontera de guardado. |
| Resistencia de 2 horas | PARTIAL | El diario aislado se ejecutó durante 30 minutos. La campaña de dos horas requiere un resultado completo. |
| Resistencia de 24 horas | NOT RUN | Requiere una ventana dedicada con espacio y recursos reservados para Minecraft y la instrumentación. |
| Compactación a gran escala | PARTIAL | El checkpoint actual tiene un límite de tamaño de frame. El comando conserva datos y explica el rechazo al llegar al límite. Queda medir la retención a escala pública. |
| Latencia con carga | PARTIAL | Con 20 mesas simuladas se observaron 66,0 ms de p99 y 192,8 ms de máximo. Falta medir la cola de guardados con carga pública sostenida. |
| Accesibilidad y audio | PARTIAL | Se probaron disposiciones y controles en partidas. Faltan navegación exhaustiva por teclado, escucha física y todas las combinaciones de idioma y escala. |
| GPU física y shaders | NOT RUN | Cloud usa llvmpipe. La prueba de compatibilidad de renderizador documenta versiones y perfil real. |
| Generación natural | PARTIAL | Contratos y pruebas de posicionamiento cubiertos. La generación permanece desactivada por defecto hasta una campaña en mundos de supervivencia. |
| Código 137 histórico | PARTIAL | El incidente carece de contadores históricos de memoria, datos nativos y registro de la señal. Los ensayos nuevos conservan esa telemetría donde está disponible. |
