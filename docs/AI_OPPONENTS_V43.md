# Agentes de Hold’em y Omaha

La sesión construye el contexto del bot a partir de su propia mano, cartas comunitarias reveladas, turno, acciones legales y apuestas de la mesa. Las cartas privadas del rival y la parte futura del mazo quedan fuera del contexto. Los dos modos añaden el bot cuando hay un solo participante humano. No usan saldos de CobbleDollars para elegir acciones.

| Motor | Trabajo por decisión y límites |
| --- | --- |
| Hold’em, principiante, conservador, equilibrado e imprevisible | Una evaluación heurística y hasta dos extracciones RNG para variación y conducta. Los perfiles conservan sus umbrales existentes. |
| Hold’em, avanzado | Hasta 40 simulaciones de cartas hipotéticas con un máximo de cinco rivales en el contexto artificial. Se comprobaron 282 extracciones como máximo en el escenario heads-up y 602 en el escenario artificial preflop. El presupuesto de 10 ms se comprueba periódicamente, antes de los lotes sucesivos de simulaciones. |
| Omaha | Preflop heurístico sin RNG. Posflop hasta 24 simulaciones frente a un rival hipotético, con hasta 144 extracciones y 2.880 evaluaciones de cinco cartas. El tope de trabajo se mide por simulaciones, sin guarda de reloj. |

La comparación absoluta de `nanoTime()` podía interrumpir la simulación antes de tiempo al cruzar el límite de 64 bits. El cálculo usa la resta entre lecturas para medir duración. El fixture con reloj controlado observó 51 extracciones en la versión anterior y 282 en la corregida. Otro fixture modifica cartas del oponente y comunitarias aún ocultas en dos rondas, conserva el contexto proyectado e induce la misma decisión con la misma semilla hasta el revelado. La acción emitida debe pertenecer al conjunto permitido por el motor.

Java 21 pasó la regresión focalizada. El laboratorio usa un reloj controlado y cuenta el trabajo. Un límite comprobado entre lotes no equivale a garantizar una duración máxima de cada decisión en un servidor bajo carga. Omaha estima la fuerza frente a un rival hipotético. La cobertura de estos fixtures no valida decisiones exhaustivas con clientes gráficos reales. [Auditoría](GAME_ENGINE_AUDIT_V43.md) · [Mapa](architecture/GAME_ENGINE_MAP_V43.md)
