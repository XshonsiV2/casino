# Balance de los comerciantes de Royale

La matriz registra las 137 filas, incluidas las seis de trueque. La columna de duplicados marca resultados con más de una forma de adquisición. Las 36 filas incompatibles y los tres sorteos Pokémon deshabilitados en la referencia quedan fuera de la interfaz comercial. [Matriz por oferta](matriz-comerciantes.csv)

| Comerciante | Especialidad | Compras CD | Trueques | Vistas de Pokémon | Archivadas |
|---|---|---:|---:|---:|---:|
| Cashier | Consumibles de entrenamiento inicial | 3 | 0 | 0 | 7 |
| Chip Dealer | Poké Balls de captura | 10 | 0 | 0 | 0 |
| Banker | Entrenamiento avanzado | 4 | 0 | 0 | 10 |
| Prize Dealer | Fósiles | 5 | 3 | 0 | 10 |
| TM Instructor | MT con TMCraft | 14 | 0 | 0 | 0 |
| Battle Gear | Combate, objetos equipables y bayas | 27 | 3 | 0 | 0 |
| Snackmaster | Comida con CobbleCuisine | 23 | 0 | 0 | 0 |
| Mr. Lucky | Poké Balls especiales y recompensas aleatorias | 3 | 0 | 3 | 12 |

## Precios y arbitraje

- Las 20 sustituciones toman el precio exacto por unidad de la configuración inicial generada por la tienda de CobbleDollars Beta 5.1 y Beta 6.1. Las dos tiendas coinciden para las 20 recompensas. Cada producto sustituto cumple la especialidad asignada a su comerciante. Los precios de fichas, billetes y sorteos de Casino Rocket quedan como evidencia histórica. [Sustituciones en el catálogo](../../../src/main/resources/data/cobbleroyale/merchants/provider_price_replacements.json)
- Las 69 compras compatibles existentes conservan el precio y la cantidad de la referencia. Las 14 MT requieren TMCraft 1.4.19+1.8.4 y las 23 comidas requieren CobbleCuisine 2.2.0-alpha1 en la combinación probada. El servidor consulta el registro real de cada objeto. [TMCraft](https://modrinth.com/version/aZiPJqde) · [CobbleCuisine](https://modrinth.com/version/TrpdaPfQ)
- Las seis parejas duplicadas ofrecen el mismo objeto por dos costes diferentes. En el banco estándar de ambos perfiles una esmeralda se vende por 750 CD. El trueque de cuatro bayas Zidra por dos esmeraldas cuesta 1.500 CD de oportunidad frente a 2.000 CD por cuatro compras unitarias. Una Cinta Fuerte o unas Gafas Especiales cuestan ocho esmeraldas en trueque, equivalentes a 6.000 CD de oportunidad frente a 2.500 CD por compra. El banco estándar carece de una cotización de diamantes para comparar los tres fósiles con trueque. [Configuración de bancos de CobbleDollars](https://harmex.gitbook.io/cobbledollars/datapack/banks.md)
- El catálogo comercial vende por CD y ofrece trueques de esmeraldas o diamantes por recompensas. En los bancos estándar inspeccionados, la única compra del banco es la esmeralda y las recompensas del catálogo carecen de una arista de regreso a esmeraldas, diamantes o CD. La conclusión cubre ambos perfiles con sus tablas originales. Los bancos, tiendas, recetas y tablas añadidos por otros paquetes pueden cambiar ese grafo.
- Los pins y tokens restantes carecen de un reemplazo compatible con un precio comprobable. Las funciones de cajero y banquero pasan a consumibles de entrenamiento con precios de proveedor, sin introducir fichas, billetes ni canjes de moneda adicionales.

## Recompensas Pokémon

Se cotejaron 270 filas originales. La propuesta conserva los atributos y el peso individual de 268 entradas. La validación de Cobblemon 1.8.4 rechaza `alolan_pikachu` y `netherite_gholdengo`. Los porcentajes de la matriz se calculan dentro de cada conjunto válido. La semántica shiny se conserva en `1/2048`, `1/512` o garantizado, según la fila. [Matriz Pokémon](matriz-pokemon.csv)

| Conjunto | Válidos | Peso válido total | Precio CD de referencia | Estado de compra |
|---|---:|---:|---:|---|
| Común | 45 | 92 | 5.000 | Vista previa |
| Poco común | 41 | 121 | 50.000 | Vista previa |
| Raro | 46 | 124 | 500.000 | Vista previa |
| Ultrararo | 45 | 516 | 2.500.000 | Deshabilitado en referencia |
| Legendario | 48 | 1.553 | 10.000.000 | Deshabilitado en referencia |
| Extra | 43 | 162 | 10.000 | Deshabilitado en referencia |

Los precios de los tres sorteos visibles siguen siendo valores de propuesta. La revisión carece de una valoración comparable de cada especie o forma y de una aprobación de esos precios. El catálogo auditado carece de compras directas de Pokémon.
