# Los siete contratos Royale en 3D

Los contratos de Eevee, Scyther, Dratini, Rotom, Ditto y Porygon, junto con el contrato genérico del mercado, usan ahora un folio encuadernado. La cubierta conserva los siete archivos originales, comprobados byte por byte, y los mismos IDs de inventario. Cada folio tiene páginas, lomo con nervios, contracubierta, esquineras metálicas y cierre. El atlas compartido separa papel, metal, sello y forro.

Cada modelo exporta 14 cubos y 79 caras. Se verificaron ocho transformaciones por modelo, incluidas mano derecha e izquierda en primera y tercera persona, inventario, suelo y marco. Los proyectos Blockbench contienen ambos mapas de textura integrados. [Fuentes editables y generador](../../../../art/global_overhaul/folios/)

La galería de desarrollo usa los siete ítems registrados y el renderizador de inventario nativo de Minecraft 1.21.1. Se ejecuta desde el menú inicial sin abrir un mundo. [Galería de contratos](inventario.webp)

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew --offline \
  -PenableQaClient=true -PqaMode=folio_art -PqaUsername=FolioVisualQA \
  -PqaRunDir=run/folio-art-qa -PqaGalleryOut=build/folio-art-evidence \
  -PqaWidth=1280 -PqaHeight=720 -PqaScale=2 runQaClient
```
