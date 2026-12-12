# Pruebas de Casinomon Royale Premium

## Partidas y comercios

El cliente de Minecraft 1.21.1 recorrió **los 17 juegos financiados** con CobbleDollars Beta 6.1 a 1280 × 720. Abrió sus interfaces y completó 20 rondas, con cuatro recorridos en Crash. Al reabrir el mundo aislado coincidieron el saldo de 10.289 CD y la operación 34. El arnés registró cero defectos. [Resultados por mesa](recorrido-17-juegos.json) · [Capturas de los 17 juegos](juegos/) · [Capturas de referencia de juegos](../../../../art/runtime_qa/grand_v3.2/full_playthrough/)

En el perfil CASINO PRUEBAS de Modrinth App se abrieron los ocho comercios en el Salón a 854 × 480. Las capturas conservadas corresponden a la primera compilación integrada. La segunda inspección se hizo con un cliente Fabric a 3840 × 2160 con escala 8, incluidos los ajustes al temporizador y los nombres de las tarjetas. Se examinó la lista de probabilidades del bonus y las vistas de Rattata, Slowpoke de Galar, Onix y Pidgey. La captura tras arrastrar Rattata muestra que la interacción modifica el ángulo. [Referencia comercial V5.0](../../v1.0.0-rotating-market/capturas/galeria.jpg) · [Modrinth a 854 × 480](modrinth/) · [Tiendas y retratos a 4K](tiendas-4k/)

Dos clientes gráficos enviaron con 16 ms de diferencia la compra de una cápsula común cuya existencia se fijó en 1 en un servidor dedicado de QA. Cada cliente consultó a un aldeano diferente. Ambos vieron el stock agotado y solo un cliente pagó 25.000 CD y recibió una unidad. La ventana diaria de ambas sesiones tuvo el mismo ID y la misma hora de renovación. [Validación de Carrera](concurrencia.json) · [Cliente A](concurrencia-A.webp) · [Cliente B](concurrencia-B.webp)

## Balance y tiempos medidos

El CSV de 180 días usa la selección real del servidor en los perfiles base y ampliado. Los precios se pueden sobrescribir por ID. Las tasas de aparición comercial se calculan por ciclo y las probabilidades de recompensa se calculan con el pool Cobblemon validado. [Simulación diaria](simulacion-mercado-180-dias.csv) · [Economía y precios](../auditoria/ECONOMIA.md)

La pasada de 17 juegos registró 16.384 fotogramas con media de 87,95 FPS y p95 de 19,44 ms. Los microbenchmarks de CPU compararon ambas revisiones en el mismo equipo, con otras JVM de verificación activas durante parte de la medición. Es una medición de desarrollo. La comparativa controlada de CPU y GPU del cliente y la carga multijugador mixta quedan pendientes. [Resultados de rendimiento](../auditoria/RENDIMIENTO.md)

## Regresión automatizada y artefacto

| Perfil | Resultado |
|---|---:|
| JUnit, Java 21 | 556/556 |
| GameTests, CobbleDollars Beta 5.1 | 99/99 |
| GameTests, CobbleDollars Beta 6.1 | 99/99 |
| GameTests, Beta 5.1 con CobbleCuisine y TM Craft | 99/99 |

El perfil ampliado pasó en aislamiento. Una ejecución anterior con varios clientes y pruebas en paralelo produjo tres fallos en escenarios de economía y desconexión. Los archivos de prueba y los motores correspondientes coincidían con el candidato. Este resultado tiene cobertura de regresión y deja pendiente medir carga mixta sostenida. [Matriz comprobada](matriz-pruebas.json)

`verifyReleaseJar` validó el JAR Fabric remapeado de versión pública 1.0.0. SHA-256 `5d6de1f0e1fe1676a1ef12b4045644e500de4a9d81336e9e8088c637864c0b2b`.
