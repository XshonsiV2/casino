# Merchant V5.0 de Casinomon Royale

Casinomon Royale conserva la versión pública `1.0.0`. Merchant V5.0 amplía sus ocho catálogos a **562 ofertas base** y **618 con CobbleCuisine**. En un ciclo aparecen **115 ofertas base** y **126 con CobbleCuisine**. La renovación está fijada a las 00:00, 04:00, 08:00, 12:00, 16:00 y 20:00 de Bogotá.

| Comercio | Total con todas las dependencias | Por ciclo |
|---|---:|---:|
| Cashier | 119 | 20 |
| Chip Dealer | 42 | 15 |
| Banker | 41 | 15 |
| Prize Dealer | 200 | 20 |
| TM Instructor | 100 | 20 |
| Battle Gear | 50 | 15 |
| Snackmaster | 60 | 15 |
| Mr. Lucky | 6 | 6 |

Snackmaster tiene cuatro ofertas por ciclo cuando CobbleCuisine está ausente. Las seis cápsulas de Mr. Lucky mantienen sus pools y probabilidades. El catálogo conserva los IDs de las 53 ofertas anteriores. Los 109 pines nuevos tienen siluetas originales distintas. Chip Dealer reutiliza decoración tridimensional colocable. El contrato genérico nuevo se personaliza con la especie y, cuando corresponde, la forma regional. [Catálogo CSV](catalogo-completo.csv) · [Catálogo JSON](catalogo-completo.json) · [Matriz de exclusividad](matriz-exclusividad.csv)

El cruce de registro y tiendas usa 21.542 IDs y 716 ventas del perfil instalado de Cobbleverse. La auditoría económica inspeccionó reventas y conversiones de hasta dos pasos de fabricación. El mayor retorno favorable estimado fue 1.500 CD por un lote de 6.600 CD con los otros ingredientes gratuitos. Los catálogos de Banker y Battle Gear dejan fuera productos ya comercializados y materiales cuya conversión o uso rompe su especialidad. En los pines y el mobiliario conservamos piezas distintas con arte comprobado; sus metas orientativas quedan abiertas a nuevas piezas de esa calidad. [Auditoría nativa y balance](AUDITORIA-NATIVA.md) · [Auditoría de artículos Royale](royale/)

## Simulación de 180 días

Se ejecutaron 1.080 ciclos por perfil con el selector de producción y semilla fija. Las 562 ofertas base y las 618 del perfil ampliado aparecieron al menos una vez. En ambas simulaciones la mayor ausencia fue de 20 ciclos para un contrato. Las seis cápsulas estuvieron presentes en los 1.080 ciclos. El CSV registra aparición, rareza, peso y mayor ausencia de cada SKU. [Estadísticas completas](simulacion-180-dias.csv) · [Distribución por rareza](distribucion-rareza.json)

## Operación

El servidor autoriza cada compra mediante su ciclo y su permiso de un solo uso. El stock se comparte entre las sedes dentro del mundo. El panel muestra la cuenta regresiva, precio, rareza, existencias y agotados, con búsqueda y filtro por rareza. El cliente y el servidor deben instalar el mismo JAR para usar el protocolo comercial V5.0. [Ciclo, reserva y recuperación](PERSISTENCIA.md) · [Ocho escaparates en Modrinth](capturas/galeria.jpg)

## Pruebas verificadas

| Entorno aislado con Java 21 y Minecraft 1.21.1 | Resultado |
|---|---:|
| JUnit | 551/551 |
| GameTests con CobbleDollars Beta 5.1 | 98/98 |
| GameTests con CobbleDollars Beta 6.1 | 98/98 |
| GameTests con Beta 5.1, CobbleCuisine y TM Craft | 98/98 |

En Modrinth App se revisaron los ocho catálogos en español a 1920 × 1080. El ajuste posterior de paridad completó los nombres en inglés de platos de CobbleCuisine. Dos clientes gráficos adicionales, a 960 × 540, probaron la última cápsula en aldeanos diferentes con 26 ms entre solicitudes. Uno pagó 540.000 CD y recibió una cápsula. El otro recibió el aviso de agotado y no se le cobró. El reintento del ganador se rechazó. [Matriz de pruebas](pruebas/matriz-pruebas.json) · [Concurrencia](pruebas/concurrencia.json) · [Cliente A](pruebas/cliente-a.webp) · [Cliente B](pruebas/cliente-b.webp)

Después de cerrar el servidor dedicado de QA con SIGKILL, el ganador recuperó el mismo saldo de 460.000 CD y la cápsula. El ciclo y el stock 0/1 persistieron. La prueba unitaria con un proceso separado comprueba la reserva durable antes del débito, el descarte de una renovación temporal incompleta y el reinicio tras persistir el ciclo siguiente. [Recuperación dedicada](pruebas/reinicio-sigkill.json) · [Catálogo tras reiniciar](pruebas/reinicio-sigkill.webp)

`verifyReleaseJar` validó el JAR remapeado, los catálogos y sus modelos. SHA-256 `8390c974c70b5d42318c49ff59041fd3876877cb0b330e718a376ea2da035b5d`.
