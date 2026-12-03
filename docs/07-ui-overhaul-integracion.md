# Cobble Royale Casino — Integración del Rediseño UI/UX (`design/ui-overhaul`)

## 1. División de responsabilidades y frontera con Codex

| Área | Responsable | Estado en `design/ui-overhaul` |
|---|---|---|
| Interfaces 2D, Design System, componentes, iconografía, atlas `textures/gui/`, animaciones 2D | **Antigravity** | Implementado y verificado |
| Motores de juego, IA, seguridad, economía, networking v2, persistencia y optimización del servidor | **Antigravity** | Conservado y enriquecido sin romper protocolo v2 |
| Modelado 3D (`models/`, `blockstates/`, `.bbmodel`), `textures/block/`, `textures/entity/`, `CasinoTableRenderer`, `CasinoRenderers`, colisiones (`CasinoTableBlock`) | **Codex** | **0 archivos modificados** en esta rama (cero conflictos) |

## 2. Sistema de diseño global

Paleta maestra definida en `RoyalePalette.java`:
- Obsidiana `#101216` · Negro carbón `#191C22` · Verde esmeralda oscuro `#103E30` · Verde tapete `#19533D`
- Oro antiguo `#C49A52` · Oro brillante `#E8C77A` · Marfil `#F1E7D3` · Burdeos `#641F35`

Identidades cromáticas independientes (`GameTheme.java`):
- **Tragamonedas**: obsidiana, púrpura oscuro y dorado brillante.
- **Blackjack**: tapete verde clásico, marfil y madera nogal cálida.
- **Póker**: esmeralda oscuro, bronce envejecido y obsidiana.
- **Ruleta europea**: verde esmeralda elegante, madera caoba oscura y oro antiguo (`0`).
- **Ruleta americana**: burdeos profundo, carbón y oro brillante (`0` y `00`).

## 3. Arquitectura modular del cliente

```text
src/client/java/com/xshonsi/cobbleroyale/client/
  ui/
    theme/       RoyalePalette, GameTheme
    animation/   UiMotion (reloj monotónico en ms, easeOutCubic, easeInOut, reducedMotion)
    components/  ControlVisualState (7 estados), RoyaleChrome, RoyaleButton
    layout/      UiRect, LayoutCache, BlackjackTableLayout, PokerOvalLayout
  render/
    textures/    RoyaleTextures, RoyaleIcons (atlas 16x16 + avatares 20x20)
    cards/       CardRenderer (reverso exclusivo Cobble Royale, reparto y volteo)
    chips/       ChipRenderer (atlas ui_chips.png + botón Dealer D + pilas)
    effects/     TableEffectsRenderer (líneas premiadas reales y luces de marquesina)
  screen/
    slots/       SlotsTableView (gabinete completo, palanca física, tabla de pagos del servidor)
    blackjack/   BlackjackTableView (mesa física, reparto/zapato/fichas, manos divididas lado a lado)
    poker/       PokerTableView (mesa ovalada dinámica 1vIA / 1v1 / hasta 9 jugadores)
    roulette/    RouletteTableView (EU/US diferenciadas, cero solapamiento en giro)
    CasinoTableScreen (coordinador ligero invalidado por eventos)
```

## 4. Texturas 2D originales e iconografía

Generadas de forma determinista sin dependencias externas con `python3 tools/generate_ui_atlases.py` (exclusivamente en `src/main/resources/assets/cobbleroyale/textures/gui/`, sin textos incrustados ni fotos ni emojis):

| Atlas | Dimensiones | Contenido |
|---|---|---|
| `ui_icons.png` | `256×32` | 16 iconos pixel-art 16×16 con margen limpio (ficha, cartas, saldo, premio, apuesta, bote, asiento, espectador, jugador, sonido on/off, cerrar, volver, info, error, conexión) |
| `ui_chips.png` | `128×32` | 7 fichas por denominación (`10`..`10M`) + botón físico de Dealer (`D`) |
| `ai_avatars.png` | `144×24` | 6 retratos pixel-art 20×20 en celdas con padding 24×24 (jugador + 5 perfiles de IA) |
| `cards.png` | `64×48` | Anverso marfil, reverso exclusivo Cobble Royale y 4 palos nítidos 8×8 |
| `slot_symbols.png` | `128×32` | 5 símbolos 24×24 con contorno definido (Poké Ball, Super Ball, Ultra Ball, Baya, Estrella) |
| `marquee.png` | `96×24` | Marquesina metálica con bombillas cálidas y emblema central sin texto |
| `felt_*.png` (×5) | `64×64` | Tapetes tejidos y respaldo de gabinete ajustados a la paleta de cada juego |

## 5. Contrato cliente-servidor (Protocolo v2 intacto)

Sin modificar el formato binario v2 (`TableSnapshot`, `TableVisualSnapshot`, `TableControl`), `TableSession.java` añade 3 claves estructuradas `TableText` para eliminar cualquier suposición del cliente:

1. **`casino.cobbleroyale.slots.rule` (`symbolId`, `tripleMultiplier`)**: transmite los multiplicadores efectivos del servidor en cada `TableSnapshot` de Slots. `SlotsTableView` **no usa `SlotRules.defaults()`**; muestra los valores exactos configurados en el servidor.
2. **`casino.cobbleroyale.blackjack.active_hand` (`activeIndex`, `handCount`)**: emitido cuando el jugador divide mano (`Split`), permitiendo resaltar con contorno dorado discreto la mano activa mientras se muestran todas las manos lado a lado.
3. **`casino.cobbleroyale.poker.blinds` (`smallBlind`, `bigBlind`)**: emitido en mesas de Póker para mostrar ciegas y bote real (calculado sumando `committed` de todos los asientos) en el centro de la mesa ovalada.

## 6. Limpieza visual (Pantallas sin saturación)

- Eliminados de la interfaz de juego: botón/modal de guía educativa en Blackjack, barra permanente de consejos de Blackjack, modal estadístico de Ruleta y párrafos largos de explicación en mesa.
- Conservada únicamente la tabla de pagos de Tragamonedas como modal secundario funcional alimentado por el servidor, más mensajes concisos de estado (`Girar`, `Jugar`, `Saldo`, `Premio`, `Apuesta`, `Bote`, `Tu turno`, `Procesando`, `Espectador`, `Saldo insuficiente`, `Esperando rival`).

## 7. Optimización y verificación ejecutada

- **Optimización cliente**: `LayoutCache` evita recalcular geometrías por frame (en prueba de 5.000 frames: **1 fallo / 4.999 aciertos = 99,98% hit rate**); `TableUiState` cachea el formateo compacto/exacto de cantidades cuando la cadena bruta y el `Locale` no cambian; `CasinoTableScreen` reconstruye widgets solo al cambiar controles o redimensionar.
- **Pruebas automatizadas ejecutadas**:
  - `./gradlew clean build` (Temurin JDK 21): **313/313 JUnit PASS** (incluyendo `UiOverhaulLayoutTest` sobre **21 combinaciones** de resolución/escala: 720p, 1080p, 1440p, 4K, 16:10, 21:9 y ventanas compactas `854×480` escalas 1–4, 2–9 asientos en Póker y 1–4 manos divididas en Blackjack) + **8/8 GameTests PASS** (CobbleDollars Beta-5.1) + `verifyReleaseJar` PASS.
  - `./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest`: **8/8 GameTests PASS** con CobbleDollars `2.0.0+Beta-6.1+1.21.1`.
- **Artefacto verificado**: `build/libs/cobble-royale-casino-0.1.0-alpha.jar` (`SHA-256: 106b6b2f0dc6e9a3113448fc149c546df15ddb48a9c8a7046a19e077c568c7e4`).
- **Limitación honesta de QA visual**: la validación en cliente gráfico con GPU (capturas en vivo y compatibilidad con Sodium/Iris) debe confirmarse abriendo el cliente en Modrinth (`CASINO PRUEBAS`), ya que el entorno automatizado ejecuta pruebas headless sin ventana gráfica de Minecraft.
