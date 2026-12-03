# CONTRATO DE EXPANSIÓN GRAND V3 — LEER EN AMBOS AGENTES

## Base y coordinación
Repositorio `XshonsiV2/casino`; base publicada por Antigravity `origin/engineering/production-hardening` = `bddeb5e0be929ae10a0e1b2cdbe1063c3080efa4` (confirmar con Git). Minecraft 1.21.1, Java 21, Fabric, Cobblemon, CobbleDollars. El informe reporta 189 JUnit y 26 GameTests, no verificados independientemente en este paquete. Versión 0.1.0-alpha, no cambiar. La ampliación V3 introduce los doce juegos de la última lista; los demás sugeridos antes (Craps, Baccarat, Big Six, Bingo, Sic Bo, Dragon Tiger, Derby, Keno, Plinko, etc.) quedan en backlog, no se añaden de oficio.

### Límite de alcance
Los doce juegos nuevos serán minijuegos de Minecraft con puntos de ronda gratuitos, no comprables, no transferibles, no canjeables ni convertibles en CobbleDollars, dinero u objetos comerciables. El backend existente se conserva. Los resultados serán aleatorios o por reglas de cartas, sin ventaja dinámica de la casa, personalización de probabilidades, autoclick/autoplay, bonos por pérdidas, rachas incentivadas ni monetización. Nada de sitios de apuestas, criptomonedas o pagos. La presentación es artística, no una reproducción de marcas de casinos reales. No usar activos ajenos sin permiso. No presentar variantes de reglas como oficiales; fijar la variante elegida en el contrato de cada juego.

## Git y dependencias entre agentes
1. Antigravity crea `engineering/grand-v3-games` desde la base de ingeniería; primera entrega pequeña: `V3_CONTRACT.md`, catálogo de identificadores y DTO de snapshots/acciones versionados, con ejemplos JSON sintéticos. Publica SHA cuando sea seguro. Este es el único punto de sincronización inicial.
2. Codex crea `design/3d-final-overhaul` desde la base común de ingeniería (si ya existe, preservar trabajo y revisar ancestro). Lee la primera entrega del contrato por Git sin fusionar toda la rama de Antigravity. Modela en paralelo usando IDs y fixtures. No crear un motor alternativo ni producir resultados en cliente. Si el contrato aún no está publicado, trabajar modelos, texturas, plantas y exportadores con fixtures locales claramente marcados; diferir adaptadores hasta disponer del contrato real.
3. Antigravity implementa motores y registro lógico; Codex implementa modelos/UI/estructuras y exporta manifiesto de dimensiones/partes/anclajes. Los archivos compartidos `CasinoBlocks`, registro de juegos, `CasinoFurnitureShapes`, lenguajes, snapshots y serialización tienen dueño explícito: Antigravity mantiene API/registro funcional y Codex entrega cambios visuales/manifest y traducciones de presentación; cambios imprescindibles de ambos en un mismo archivo se hacen en commits aislados con nota de integración. Antigravity es dueño de la adaptación multibloque funcional y la conexión final de IDs; Codex proporciona geometría, datos de offsets y colisiones y puede añadir adaptadores cliente. Evitar redefinir registros de un juego en dos ramas.
4. Antigravity sube `engineering/grand-v3-games` y Codex `design/3d-final-overhaul` con handoffs, si el push no provoca arranque de Minecraft no autorizado en la rama artística. Integración después en `integration/grand-v3`, a partir de ingeniería V3, fusionando arte sin reemplazar archivos completos. No main, no release, no force push. Si existe otra rama con trabajo, no sobrescribirla.

## Contrato común
IDs abajo son propuestas estables, sujetos a inspección de nombres existentes; ratificar una sola vez antes de implementar. Usar namespace real `cobbleroyale`. Registrar `game_id`, IDs de raíz/parte/ítem grand, footprint XYZ, orientación/anchor/pivot, asientos y puntos de interacción, esquema de acciones y snapshots, fases, validación, claves de idioma, rutas de texturas, reglas de visibilidad y versionado. Contrato aditivo; no romper protocolo v2 ni IDs de partidas existentes. Los campos exactos deben derivarse del código real, no de adivinanzas. No enviar información secreta (minas, cartas, secuencias futuras) a quien no corresponda. Snapshot público y privado por destinatario, identificador de sesión/ronda, revisión monotónica y estado final autorizado. Arte solo consume estado público/privado permitido; no inventa valores.

## Catálogo de objetivos físicos (ancho×fondo×alto, bloques)
| ID lógico propuesto | Nombre de diseño | Escala objetivo | Geometría característica |
|---|---|---|---|
| `crash` | Crash · Royale Launch | 7×4×5 | cohete, torre, riel, contador y estación de control |
| `mines` | Mines · Emerald Vault | 5×5×2 | tablero 5×5 en volumen, tapas, gemas y cámara de tesoro |
| `hilo` | Hi-Lo · Crown Duel | 4×3×2 | atril doble, dispensador y cartas grandes |
| `limbo` | Limbo · Astral Observatory | 5×3×4 | arco Art Déco, esfera astral, escala y consola |
| `coin_flip` | Coin Flip · Royal Mint | 4×3×4 | prensa monumental, moneda en 3D y pedestal |
| `chuck_a_luck` | Chuck-a-Luck · Golden Cage | 5×3×4 | jaula dorada, tres dados, patas y barandilla |
| `fan_tan` | Fan-Tan · Jade Chamber | 5×3×2 | bandeja de fichas, cuenco, cuatro sectores y biombo |
| `omaha` | Omaha · Imperial Table | 7×4×2 | mesa oval monumental, asientos, bandejas y baraja |
| `stud` | Stud de cinco cartas · Sovereign Court | 6×3×2 | mesa semicircular, atril de crupier y bandejas |
| `red_dog` | Red Dog · Scarlet Hound | 5×3×2 | mesa roja, emblema de sabueso y tres atriles |
| `andar_bahar` | Andar Bahar · Twin Palaces | 6×3×2 | mesa simétrica con dos alas, baraja central y columnas |
| `boule` | Boule · Nine Crowns | 6×5×3 | rueda francesa de nueve sectores, bola y mesa de selección |

Los tamaños son objetivos de diseño que requieren validar ocupación, asientos y rotación; no prometer que el motor existente soporta cada footprint sin adaptar. La variante grande de cada juego debe ocupar varios bloques reales, no una malla gigante con hitbox de un bloque. Mantener IDs antiguos/compatibilidad. El catálogo original permanece: Slots Grand 2×2×3, Blackjack Grand 5×3×2, Póker Grand 7×4×2, ruletas 7×3×2 preferidas (mínimo 5×2×2 existente). La decoración pequeña solo se permite por función.

## Fases de implementación
- A: Coin Flip, Hi-Lo, Chuck-a-Luck, Red Dog.
- B: Fan-Tan, Andar Bahar, Boule, Stud de cinco cartas.
- C: Mines, Limbo, Crash, Omaha. La variante de Omaha tiene más requisitos de evaluación y privacidad, no hacerla como copia superficial de Hold'em.
Completar fases por vertical (motor + contrato + adaptador + modelo + UI + estructura), no doce stubs. Si se agotan recursos, publicar progreso real y señalar IDs no implementados; no registrar piezas vacías ni declarar completadas funciones pendientes.
