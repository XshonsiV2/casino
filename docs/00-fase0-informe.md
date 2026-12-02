# CP0 · Reconocimiento de referencias

**Proyecto** Cobble Royale Casino · **Fecha** 2 de diciembre de 2026 · **Estado** Informe de fase 0

El objetivo es un mod Fabric 1.21.1 con cinco juegos, mesas 3D compartidas y
CobbleDollars virtuales como única moneda. Esta fase verifica las referencias,
las versiones y las garantías disponibles para la integración económica. El
repositorio partía de `41378bb`, con un README y un archivo vacío llamado
`reference`. Los dos JAR llegaron en el adjunto `MECASINO.zip`. El directorio
`reference/` sustituye ese archivo y queda ignorado por Git junto con `libs/`.

## Referencias verificadas

| Archivo | Versión y licencia | SHA-256 |
| --- | --- | --- |
| `MECASINO.zip` | Contenedor entregado por el usuario | `8af7e412c5b139336ac0cf386c1e229e3335f40214ec3fff86cea04fd6a05150` |
| `casinorocket-1.0.0.jar` | Fabric 1.0.0 · MIT, `LICENSE_casinorocket` | `c54e6fefc9210dd3bd31c535acfcfa6aba5df06bf50a79f573be2ff2a5d09b65` |
| `CobbleDollars-fabric-2.0.0+Beta-5.1+1.21.1.jar` | Fabric 2.0.0+Beta-5.1+1.21.1 · todos los derechos reservados, según `fabric.mod.json` | `5d8690980ecc79b5f33005dd274d148d0b9b7713ff5e8223c7011aa8bb08401a` |

`unzip -tq reference/MECASINO.zip` confirmó la integridad del contenedor. Las
copias extraídas quedaron en `reference/_extracted/MECASINO/` con permisos de
solo lectura. El JAR base de CobbleDollars coincide también con el SHA-512
publicado por Modrinth. [Registro de CobbleDollars](https://api.modrinth.com/v2/version/cqsHXSXe).

## Hallazgos

- **Casino Rocket.** Su artefacto incluye tragamonedas, blackjack y gachapon.
  Sirve para estudiar la coordinación entre bloques, entidades de bloque, menús
  y red. Cobble Royale parte de reglas, recursos y modelos propios, con cinco
  juegos y animaciones físicas ligadas al estado autoritativo de la mesa.
  [Inventario y diagrama](analysis/casino-rocket.md).
- **CobbleDollars.** El saldo es un `BigInteger` y existe una superficie pública
  observable en las tres betas revisadas. La dependencia controla su
  persistencia y sincronización. Una mutación visible en el juego y un asiento
  escrito en el journal representan operaciones de almacenamiento distintas.
  [Firmas, HUD y persistencia](analysis/cobbledollars-integration.md).
- **Cobblemon y versiones.** La compilación prevista usa la publicación Fabric
  1.8.4 de Minecraft 1.21.1 (`MdwFAVRL:PdOzYHKU`). La matriz incluye la
  comprobación con Fabric 1.8.1 (`MdwFAVRL:gBW3vLC7`) y CobbleDollars
  Beta-5.1 (`s7N7AsqL:cqsHXSXe`), Beta-6 y Beta-6.1. Los dos JAR de
  Cobblemon elevan el mínimo efectivo de Fabric Loader a `0.17.2`, exigen
  Fabric API `0.116.6+1.21.1` o superior e incluyen Fabric Language Kotlin.
  Los identificadores de ítems, sonidos y tags se consultaron en los JAR.
  La búsqueda de nombre e ID en Modrinth y CurseForge permitió mantener
  Cobble Royale Casino y `cobbleroyale`.
  [Matriz, registros y búsqueda de nombre](analysis/cobblemon-stack.md).

## Decisión y riesgos

El ADR-001 elige un adaptador de `MethodHandle` sobre miembros públicos de
CobbleDollars, con detección al arranque y mutaciones en el hilo del servidor.
La aceptación de versiones dependerá de comprobar el contrato funcional
además de las firmas. [ADR-001](adr/001-integracion-economica.md).

- **Saldo, custodia y fallos.** El journal local puede conservar la intención
  de una operación, pero el saldo por sí solo deja ambiguo si CobbleDollars
  aplicó y persistió el cambio, porque también lo modifican otras operaciones.
  La recuperación de débitos y pagos requiere una confirmación durable
  vinculada a la transacción o una garantía equivalente demostrada con fallos
  inducidos. La capacidad de apostar queda condicionada a esa garantía.
- **Servidor y cliente.** El contrato observado en JAR se comprobará en un
  servidor dedicado y en clientes de la matriz. Las pruebas cubrirán
  desconexión, actualización del HUD, saldos de alta precisión y acciones
  sobre una misma mesa.
- **Arte y licencias.** Se producirán modelos y texturas propios. Los recursos
  de Cobblemon se referenciarán por ID. El ZIP y todos los JAR de terceros
  permanecen locales.

## Evidencia y cierre

CP0 comprende metadatos de plataformas, hashes, inventarios de JAR e inspección
estática de la superficie económica. Las pruebas de compilación y ejecución
corresponden a las fases de implementación, con casos de reinicio y fallos de
persistencia como condición para habilitar apuestas.

Los dos JAR requeridos están presentes. El punto de control queda a la espera de
«continúa» para iniciar la siguiente fase.
