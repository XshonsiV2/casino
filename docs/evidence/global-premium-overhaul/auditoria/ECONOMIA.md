# Economía de referencia y sensibilidad del rediseño

La base es Merchant V5.0 en ef339e0. Los precios del candidato para el rediseño se verificaron contra el catálogo activo. El análisis cruza reglas de los motores, catálogo comercial, validación de recompensas Pokémon y el catálogo local de Daily Quest en 0fa045b. Los datos describen configuraciones y escenarios reproducibles. La actividad, los saldos y el ingreso de un servidor real requieren telemetría propia. [Datos calculados](escenarios-economicos.json) · [Analizador](economia.py)

## Circuito de CobbleDollars

| Flujos | Autoridad y punto de auditoría |
| --- | --- |
| Reservar una apuesta, pagar un resultado y reembolsar una ronda | CasinoEconomy y CasinoJournal. Coinciden la revisión de ronda, el testigo de saldo y el débito o crédito aplicado una vez por identificador. |
| Cobrar una oferta comercial | MerchantService valida lote, rol, ciclo, stock, saldo e inventario. La reserva y entrega se recuperan con MerchantOperationLedger, transacción CD y checkpoint del jugador. En la base el producto Pokémon es un ítem y el espacio de equipo/PC se verifica al canjearlo. |
| Abrir un premio Pokémon comprado | PokemonClaimReceipts reserva el UUID de orden antes de la entrega en Cobblemon. Verificar capacidad antes del cargo y volver a comprobarla al abrir es coherente con la transferencia del ítem y los cambios posteriores de inventario. |
| Misiones y logros de entrenamiento | La revisión estudiada de Daily Quest define 800 misiones y diez hitos únicos que suman 715.000 CD. Su configuración de dificultad selecciona tres franjas diarias y una opcional, además de cuatro semanales y una opcional. Cada tarea tiene su importe y peso registrados. Los hitos son un ingreso puntual. |
| Otra entrada o salida de saldo | Bancos CobbleDollars, comercio entre jugadores, otros mods y acciones de administración dependen del perfil. Se pueden medir aparte mediante sumas por causa. |

El mínimo de apuesta del casino es 1 CD y el máximo predeterminado por apuesta o ronda es 10.000.000 CD. El valor predeterminado para las mesas Grand de apuesta fija es 100 CD, y Omaha usa una entrada divisible por su pila inicial de fichas. La política explícita permite práctica, valores financiados automáticos o personalizados. Los puntos de práctica y fichas internas pertenecen a esos modos y estados de juego. En el comercio el precio y saldo se expresan en CobbleDollars. La política PRACTICE expresa la excepción gratuita y su valor debe mantenerse separado en la GUI.

La identidad contable útil es **variación = ingreso externo + pagos brutos de juegos − apuestas − compras + devoluciones**, con clasificación para evitar contar un reembolso dos veces. El flujo de una cápsula consume CD en la compra y entrega un Pokémon al abrir. En la auditoría de reventa del paquete instalado, el mayor retorno indirecto favorable hasta dos recetas fue 1.500 CD por un lote de 6.600 CD, suponiendo los demás ingredientes gratuitos. Las configuraciones de terceros necesitan su propia matriz de reventa. [Cruce anterior de recetas y recompras](../../v1.0.0-rotating-market/AUDITORIA-NATIVA.md)

## Reglas y retorno

Las configuraciones base auditadas de ejemplo dan retorno bruto esperado de **95,691 %** para slots a cinco líneas, **97,297 %** para una apuesta exterior de ruleta europea, **94,737 %** para la americana y **92,130 %** para Chuck-a-Luck. Cara o sello y Fan-Tan devuelven **100 %** en las reglas base. Boule directo da **100 %**, Boule exterior **88,889 %** y Andar Bahar da **95 %** al elegir un lado antes de conocer la carta objetivo. El oráculo de escenarios de Minas, Limbo y Crash utiliza sus probabilidades combinatorias y retornos enteros, con topes y truncamiento. En Blackjack, Hold’em, Hi-Lo, Red Dog, Stud y Omaha el retorno depende de estrategia o distribución de asientos. Debe evaluarse con una política explícita antes de cambiar tasas o pagos. [Reglas de los 17 juegos](../../../GAME_RULES_V43.md) · [Datos de laboratorio](../../../benchmarks/v43/game-math.csv)

## Cápsulas y rareza

| Nivel comercial | Precio base | Precio activo en el rediseño | Stock activo, igual a V5 por ciclo | Stock alternativo sugerido | Entradas válidas / peso |
| --- | ---: | ---: | ---: | ---: | ---: |
| Común | 7.000 | 25.000 | 8 | 6 | 45 / 92 |
| Poco común | 23.000 | 52.000 | 6 | 4 | 41 / 121 |
| Raro | 56.000 | 85.000 | 4 | 3 | 46 / 124 |
| Bonus | 38.000 | 72.000 | 3 | 2 | 43 / 162 |
| Ultrarraro | 170.000 | 265.000 | 2 | 1 | 45 / 516 |
| Legendario | 540.000 | 850.000 | 1 | 1 | 48 / 1.553 |

Los pesos usan las filas validadas en Cobblemon 1.8.4. Cada resultado tiene probabilidad condicional **peso / peso válido del pool**. Si dos filas describen la misma forma, nivel, IV y política shiny, una entrada de interfaz puede sumar sus pesos. En el pool legendario, ambas filas idénticas de Totodile suman 96 de 1.553. Ultrarraro contiene dos entradas de Ditto y Bonus dos de Lechonk cuyos metadatos deben conservarse o representarse explícitamente. Los títulos de rareza de cápsula describen el producto; la etiqueta nativa de una especie es independiente. La cápsula legendaria da **288/1.553** de especies con etiqueta legendaria (18,545 %) y **9/1.553** con etiqueta mítica (0,580 %). La ilustración del visor debe quedar marcada como «Especie de ejemplo». [Probabilidades por fila](probabilidades-capsulas.csv) · [Resultados equivalentes agrupados](probabilidades-resultados-agrupados.csv)

El brillo es condicional a la fila. El selector usa 1/2.048 en default, 1/512 en boosted y 100 % en yes. El porcentaje total de shiny de una cápsula se obtiene ponderando esos valores. En la legendaria es 311/24.848 (aproximadamente 1,252 %). La diversidad de especies y sus probabilidades permanecen constantes para jugadores con distinto saldo. El precio y el peso de aparición del producto en la tienda son independientes del peso interno de cada Pokémon.

La aparición diaria se calcula antes de cualquier compra. La probabilidad por cápsula comprada sigue siendo exacta. La probabilidad a lo largo de varios días también depende de cuántas veces aparece, cuánto stock queda y cuántos intentos puede pagar el jugador. A 850.000 CD el resultado concreto con peso 1 del pool legendario tiene coste esperado teórico de **1.320.050.000 CD** bajo tiradas independientes e ilimitadas. El agotamiento y la competencia hacen que esa cifra sea una referencia matemática para un objetivo de especie.

Si se venden todas las cápsulas y aparecen las seis juntas, la base retira hasta 1.412.000 CD por ciclo de cuatro horas, o 8.472.000 CD al día. Con los precios provisionales y el stock sugerido de la tabla, el techo diario bajo el mismo supuesto es **1.872.000 CD**. Limitar el número de ofertas por día o bajar la frecuencia del raro especial puede reducir más ese techo. Los precios de la tabla son los del candidato. El stock alternativo sigue siendo un escenario administrativo. Los cambios de stock deben respetar reservas de ciclos ya iniciados.

La selección diaria implementada en Mr. Lucky tiene Común, Poco común y Raro como opciones ordinarias, con una cuarta plaza para Bonus, Ultrarrara o Legendaria. Con la configuración inicial, las probabilidades de aparición de los tres candidatos al espacio especial son 4/70, 60/70 y 6/70. Tras las transiciones repetidas con los pesos por defecto y penalización del candidato del día anterior, el promedio estacionario teórico de Legendaria es 393/2.161, aproximadamente 18,19 %. El tope con todo el stock vendido es **1.068.000 CD** en día Bonus, **1.382.000 CD** en día Ultrarraro y **1.702.000 CD** en día Legendario. Sin compra o con stock parcial se retiran menos CD. Estas cifras de aparición son distintas de las probabilidades condicionales mostradas para especies al comprar una cápsula. [Verificación exacta](validacion-capsulas.json)

## Simulación de asequibilidad

Se simularon 400 jugadores por nivel de actividad durante 180 días, con semilla 1729 y doce rondas diarias de 100 CD como máximo. Se sortean con igual frecuencia slots, ruleta europea exterior, Chuck-a-Luck y cara o sello. Las misiones se extraen de los pesos por franja de la configuración real de referencia de Daily Quest y se simulan tasas de reclamación del 25 %, 60 % y 100 %. Cada jugador ahorra desde cero y vuelve a apostar solo con saldo suficiente. El modelo omite hitos, bancos, ingresos de otros mods y compras. Mide el primer día con saldo suficiente. La disponibilidad comercial se evalúa por separado.

| Precio | 25 % de misiones | 60 % de misiones | 100 % de misiones |
| --- | ---: | ---: | ---: |
| Común base, 7.000 CD | 7 días | 4 días | 2 días |
| Común provisional, 25.000 CD | 14 días | 7 días | 7 días |
| Legendaria base, 540.000 CD | 175 días, 11 de 400 | 92 días | 56 días |
| Legendaria provisional, 850.000 CD | 0 de 400 | 147 días | 89 días |
| Legendaria ancla, 3.500.000 CD | 0 de 400 | 0 de 400 | 0 de 400 |

Los días son medianas entre quienes alcanzan el precio. En el caso del 60 %, las ofertas provisionales de 52.000, 72.000, 85.000 y 265.000 CD se alcanzan en los días medianos **12, 14, 15 y 49**. En el escenario de todas las misiones, el saldo mediano a 180 días es aproximadamente 1.751.525 CD. El ancla de 3.500.000 CD queda fuera de los tres escenarios de ingresos recurrentes modelados. El piloto de 850.000 CD mantiene una separación de 34× frente a 25.000 CD y permite comprobar el acceso a partir de la distribución de saldos observada. La evaluación de impuestos o tasas adicionales requiere medir previamente ingresos y gastos efectivos por categoría y comparar cohortes de juego.

Los criterios de seguimiento del piloto son días hasta poder pagar por tramo de actividad, fracción de rotaciones agotadas, volumen efectivamente retirado, coste efectivo por especie y éxito de conciliar saldo, stock y resultado tras reconexión. La revisión debe publicar pesos y costes junto al cambio de configuración.
