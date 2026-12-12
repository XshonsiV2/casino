# Cápsulas Royale tridimensionales

Cada cápsula tiene base, tapa, cierre y núcleo. El acabado combina pintura de píxel sobre un atlas de 64 × 64 con volúmenes escalonados que se distinguen desde la mano y el inventario. Se conservaron los seis identificadores de inventario y sus tablas de premios.

| Cápsula | Acabado y silueta | Cubos | Caras |
|---|---|---:|---:|
| Común | Esmalte rojo, base marfil y pulsador circular | 26 | 142 |
| Poco común | Laca esmeralda, montura plateada y abrazaderas laterales | 33 | 182 |
| Rara | Zafiro, aletas de latón y cierre en estrella | 32 | 176 |
| Bonus | Rosa, base nacarada y lazo irisado | 31 | 172 |
| Ultrarrara | Obsidiana violeta con tres fragmentos de cristal asimétricos | 34 | 190 |
| Legendaria | Relicario de obsidiana con columnas doradas y prisma ámbar | 34 | 190 |

Los modelos Java incluyen transformaciones de inventario, primera y tercera persona para ambas manos, suelo, marco y cabeza. Los modelos de la base y la tapa reutilizan el atlas del artículo. Los proyectos de Blockbench contienen ambos grupos y la textura PNG integrada. La verificación del MCP de Blender devolvió conexión rechazada y un complemento desactualizado. El generador local exporta las fuentes Blockbench y los modelos Java con las mismas coordenadas. [Fuentes editables y generador](../../../../art/global_overhaul/capsules/)

## Canje y efectos

El servidor envía la aparición a quien canjeó una cápsula una vez confirmada la entrega nativa. El paquete contiene el identificador de especie y los aspectos del Pokémon entregado. La tapa y la base se separan en una animación breve, seguida de la especie real con el visor de Cobblemon. Un sonido y una ráfaga corta de partículas acompañan cada canje. La duración es de 43 ticks en el cliente y se puede limitar mediante el ajuste de efectos de Minecraft. El visor no genera una entidad adicional ni modifica las probabilidades, los recibos o el destino del canje.

## Prueba visual reproducible

Se usó el renderizador nativo de Minecraft 1.21.1 y Cobblemon 1.8.4 con Fabric y Java 21. El arnés de desarrollo crea un mundo superplano desechable, prepara seis ejemplos y ejecuta `use` en el servidor integrado. Verifica que cada cápsula adquirida se consume y que el equipo de Cobblemon recibe exactamente un Pokémon.

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew --offline \
  -PenableQaClient=true -PqaMode=capsule_art -PqaUsername=CapsuleVisualQA \
  -PqaRunDir=run/capsule-art-qa -PqaGalleryOut=build/capsule-art-evidence \
  -PqaWidth=1280 -PqaHeight=720 -PqaScale=2 runQaClient
```

El arnés y los mundos de prueba quedan fuera del JAR distribuible. [Referencia anterior en Mr. Lucky](../../v1.0.0-rotating-market/capturas/mr_lucky.webp) · [Cápsulas en inventario](inventario.webp) · [Cápsulas en mano](en-mano.webp) · [Apertura y revelaciones](apertura.webp) · [Canjes reproducidos](canjes.csv)
