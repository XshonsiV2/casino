# Rendimiento del arte en el cliente

## Presupuesto por pieza

La comparación estática cuenta caras en los JSON. Para las mesas grandes se suman las diez partes del cuerpo y se muestra el taburete por separado. La columna de quads dinámicos cuenta los que envía `CasinoTableRenderer` cuando la mesa está visible, en reposo y con el historial vacío. Las mediciones corresponden a la base `210d28f` y al arte nuevo.

| Pieza | Cuboides horneados antes → ahora | Caras horneadas antes → ahora | Quads dinámicos antes → ahora |
| --- | ---: | ---: | ---: |
| Tragamonedas | 14 → 31 | 84 → 139 | 49 → 22 |
| Blackjack | 12 → 44 | 72 → 202 | 50 → 0 |
| Póker | 12 → 62 | 72 → 278 | 50 → 0 |
| Ruleta compacta, cada variante | 11 → 43 | 66 → 198 | 88 → 13 |
| Ruleta europea grande, cuerpo | 50 → 200 | 300 → 566 | 169 → 13 |
| Ruleta americana grande, cuerpo | 50 → 200 | 300 → 566 | 170 → 13 |
| Taburete integrado, cada uno | 5 → 20 | 30 → 102 | 0 → 0 |

El aumento de caras horneadas corresponde a siluetas escalonadas, soportes y molduras. Minecraft reúne esas caras con la malla del chunk. El generador elimina caras completamente tapadas y evita crear caras en cortes internos del multibloque. El historial activo pasa de glifos construidos en el renderer a una textura que usa un quad por número, además de su marco y fondo. El renderer conserva un presupuesto de distancia de 48 bloques y descarta el conjunto dinámico de la ruleta grande usando su caja visible.

El JAR pasó de 445 719 a 601 032 bytes. El coste adicional está en los modelos y las texturas de producción. Los `.bbmodel`, los `.blend` y la galería permanecen en el árbol de arte fuera del JAR.

## Perfil de Minecraft 1.21.1

Se abrió el mismo mundo de prueba con cada revisión, usando Fabric Loader 0.20.1, Java 21, Mesa llvmpipe y una cuota de dos CPU. El escenario tiene cinco estaciones compactas y cinco mesas grandes. Se mantuvieron la cámara, la hora fija 4200, la ventana de 1280 × 720, la interfaz oculta, el límite de 60 FPS y cinco chunks de renderizado. La cámara del perfil está en `128.230 -57.570 120.850` en modo espectador y mira hacia el centro de la colección. Cada revisión produjo dos ventanas de diez segundos con `F3 + L`. Se convirtió `client/metrics/ticking.csv` de nanosegundos a milisegundos.

| Revisión | Ventana | Muestras | Mediana (ms) | p95 (ms) | p99 (ms) | Máximo (ms) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `210d28f` | 1 | 165 | 57,16 | 107,37 | 179,36 | 369,25 |
| `210d28f` | 2 | 298 | 29,50 | 64,19 | 80,31 | 197,38 |
| `design/3d-assets` | 1 | 200 | 38,71 | 110,54 | 165,79 | 286,16 |
| `design/3d-assets` | 2 | 237 | 41,71 | 60,85 | 67,37 | 106,36 |

Las medianas y los p95 varían en ambas direcciones entre ventanas. Los máximos y p99 observados fueron menores con el arte nuevo. Estas muestras miden todo el cliente en el contenedor compartido y dejan abierta la comparación de FPS en hardware gráfico. [Muestras del perfil](perfil-cliente.csv)

Para repetir el recuento de caras, ejecuta `python3 tools/verify_casino_art.py --baseline 210d28f`.
