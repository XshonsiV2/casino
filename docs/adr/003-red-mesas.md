# ADR-003 · Red y vistas de mesa

**Estado** Implementado en el alfa

## Contexto

La mesa comparte reglas y estado entre participantes y espectadores. En
póker, cada participante necesita sus cartas privadas y el resto de
clientes solo recibe información visible desde su asiento. Las acciones
llegan con un intervalo entre su envío y su procesamiento.

## Opciones

| Opción | Consecuencias |
| --- | --- |
| Enviar el estado completo de la mesa y filtrarlo en la pantalla | El cliente recibe datos sensibles antes de decidir qué dibujar. |
| Enviar una vista por destinatario y recibir propuestas de acción | El servidor decide qué mostrar y conserva toda la información privada de la ronda. Se requiere una revisión de la mesa para asociar las propuestas con la vista que las originó. |

## Decisión

Cada vista contiene posición, revisión, claves de traducción, argumentos y
controles disponibles. El servidor construye la vista con el UUID del
destinatario. El estado de la partida, los saldos y el resultado se deciden
en el servidor. El cliente solo solicita una acción con la revisión
observada, el importe decimal cuando aplica y un objetivo de apuesta
opcional. Fabric entrega las acciones del cliente en el hilo del servidor.
[API de red de Fabric](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-networking-api-v1/4.3.1+d30f6a7919/fabric-networking-api-v1-4.3.1+d30f6a7919-sources.jar).

La ruta de entrada verifica que la posición esté cargada y a distancia
válida. La mesa interpreta el ID y comprueba la posición del usuario en la
partida, la fase, la revisión, los fondos y los límites vigentes. El codec
limita el tamaño de cadenas y listas. Los importes viajan como decimales
de hasta 32 dígitos y se interpretan como `BigInteger` antes de su
validación.

## Consecuencias

Las revisiones antiguas solicitan una vista actualizada. Solo la interacción
con el bloque abre la pantalla. Los mensajes puntuales se envían al
destinatario y aparecen dentro de la pantalla activa o en la barra de
acción del juego. El cliente usa los paquetes de idioma instalados para
mostrar las etiquetas y avisos.


Cada jugador conserva una sola vista activa. Abrir otra mesa reemplaza la
anterior. El cierre acepta una revisión emitida por esa mesa activa, aunque
la ronda haya avanzado. Cerrar libera únicamente la vista. El asiento se
mantiene hasta desmontar o dejar la mesa. Desconexión, cambio de dimensión y
descarga de la mesa liberan las referencias del servidor.

Las actualizaciones periódicas se limitan a los jugadores que están viendo la
mesa. Si no cambia la revisión, el texto o los controles, se omite el envío.
La apertura y las respuestas a una acción se entregan de forma explícita.
