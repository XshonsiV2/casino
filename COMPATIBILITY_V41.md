# Compatibilidad V4.1

| Configuración | Componentes | Estado |
| --- | --- | --- |
| Servidor dedicado, perfil Beta 5.1 | Minecraft 1.21.1, Java Temurin 21.0.13.1, Fabric Loader 0.20.1, Fabric API 0.116.18+1.21.1, Cobblemon 1.8.4+1.21.1, CobbleDollars 2.0.0+Beta-5.1+1.21.1 | PASS en la suite dedicada |
| Servidor dedicado, perfil Beta 6.1 | Mismo conjunto con CobbleDollars 2.0.0+Beta-6.1+1.21.1 | PASS en la suite dedicada |
| Cliente integrado contra Beta 5.1 | Misma matriz con renderizado OpenGL por software | PARTIAL. Cobertura por ejecución en la matriz de juegos |
| Cliente Beta 6.1 | Interfaz, HUD y carga de recursos | NOT RUN |
| Actualización de mundos | NBT compatibilidad 1.21.1, carga de fixtures heredados, 249 anclajes y 13 segmentos | PARTIAL. Evidencia automatizada y colocación según el informe |
| Fabric Loader 0.17.2 y Fabric API 0.116.6+1.21.1 | Requisitos mínimos declarados para resolución de dependencias | NOT RUN |
| Mod sin CobbleDollars | Dependencia Fabric obligatoria también para instalaciones de práctica | NOT RUN |
| Sodium, Iris, shaders o GPU física | Perfiles externos al conjunto medido | NOT RUN |

Los IDs de los perfiles reproducibles de CobbleDollars son `cqsHXSXe` y `NQdxKsW7`. Cobblemon se comprueba con `PdOzYHKU`. [Instalación](INSTALACION.md)
