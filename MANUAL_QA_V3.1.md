# Manual de Pruebas Personales — Cobble Royale Grand V3.1 (`MANUAL_QA_V3.1.md`)

Esta guía ordenada permite al propietario validar en **Minecraft 1.21.1 real** todos los sistemas de **Cobble Royale Grand V3.1** (rama `integration/grand-v3.1`).

> **Advertencia importante sobre estructuras:** Realiza **siempre** las primeras pruebas de colocación de **Grand Royale Palace** (`96×96×28`) y **Salón Royale** (`48×56×23`) en un **mundo desechable (creativo/superflat o copia de seguridad)** antes de ejecutar comandos de colocación en un mundo de producción.

---

## 1. Instalación y arranque

### Requisitos
- **Minecraft:** `1.21.1`
- **Java:** `21` (requerido por Fabric y por el mod)
- **Fabric Loader:** `>= 0.17.2` (compilado contra `0.20.1`)
- **Fabric API:** compatible con `1.21.1` (compilado contra `0.116.18+1.21.1`)
- **Cobblemon:** `>= 1.8.0`
- **CobbleDollars:** versión compatible con Minecraft `1.21.1`

### Pasos de comprobación
1. Copia `cobble-royale-casino-0.1.0-alpha.jar` en la carpeta `mods/` del cliente (y del servidor si pruebas multijugador).
2. Verifica el hash SHA-256 contra `SHA256.txt`:
   ```bash
   sha256sum mods/cobble-royale-casino-0.1.0-alpha.jar
   ```
3. Inicia Minecraft 1.21.1 y entra en un mundo nuevo desechable en modo Creativo con trucos activados.
4. Revisa `logs/latest.log`:
   - Debe arrancar sin errores de registro de bloques, modelos faltantes (`Missing model`) ni excepciones de Cobble Royale.
5. Ejecuta en el chat:
   ```text
   /casino
   /casino admin status
   /casino admin diagnostics
   ```
   - Verifica que responden con mensajes traducidos (en `en_us`, `es_es` o `es_mx` según el idioma del cliente).

---

## 2. Inventario creativo

1. Abre el inventario creativo y navega a la pestaña **Cobble Royale**.
2. Confirma que aparecen los **44 bloques/ítems** organizados sin texturas moradas/negras ni claves sin traducir:
   - **5 mesas clásicas compactas:** `slots`, `blackjack`, `poker`, `european_roulette`, `american_roulette`.
   - **2 ruletas Grand V2:** `european_roulette_grand`, `american_roulette_grand`.
   - **5 mesas clásicas Grand V3:** `slots_grand`, `blackjack_grand`, `poker_grand`, `european_roulette_grand_v3`, `american_roulette_grand_v3`.
   - **12 minijuegos Grand V3 (gratuitos):** `coin_flip_grand`, `hilo_grand`, `chuck_a_luck_grand`, `red_dog_grand`, `fan_tan_grand`, `andar_bahar_grand`, `boule_grand`, `stud_grand`, `mines_grand`, `limbo_grand`, `crash_grand`, `omaha_grand`.
   - **6 decoraciones clásicas:** `velvet_chair`, `high_back_chair`, `dealer_stool`, `art_deco_lamp`, `casino_counter`, `royale_automaton`.
   - **14 muebles Grand V3:** `royale_reception`, `royale_chandelier`, `royale_automaton_grand`, `royale_settee`, `royale_screen`, `royale_column`, `royale_floor_lamp`, `royale_vitrine`, `royale_carpet`, `royale_table_perch`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`, `royale_sign_royale`.

---

## 3. Los 31 modelos Grand

1. Coloca una zona plana iluminada y despliega los **17 juegos Grand** y los **14 muebles Grand**.
2. Comprueba visualmente en cada pieza:
   - Siluetas completas sin caras invertidas, huecos inesperados ni z-fighting.
   - `royale_vitrine` muestra su cristal transparente (`cutout`) con la esmeralda, planetario y alambique en su interior.
   - `royale_chandelier` y `royale_floor_lamp` emiten luz cálida según sus `light_hint`.
   - Los 4 carteles (`royale_sign_*`) muestran sus textos esmaltados legibles sin recortes de UV.
   - `european_roulette_grand_v3` y `american_roulette_grand_v3` presentan diseños diferenciados (nogal/marfil vs cuerpo achaflanado/pórfido/níquel con `0` y `00`).

---

## 4. Colisiones y rotaciones

1. Coloca al menos una mesa asimétrica (`slots_grand`, `american_roulette_grand_v3`, `crash_grand`, `mines_grand`, `royale_reception`, `royale_settee`) en las **4 orientaciones** (Norte, Sur, Este, Oeste).
2. Activa hitboxes/contornos y camina alrededor de cada modelo:
   - Ninguna colisión invisible sobresale de la huella visible.
   - No atraviesas partes sólidas de las mesas ni quedas atrapado al rodearlas.
3. Intenta empujar una mesa Grand con un **pistón normal y un pistón pegajoso**:
   - Debe ser inamovible (`PushReaction.BLOCK`) sin desarmar partes.
4. Intenta colocar una mesa Grand junto a un muro donde no quepa entera:
   - La colocación debe cancelarse limpiamente sin dejar bloques parciales y, en Supervivencia, sin perder el ítem.

---

## 5. Asientos

1. Coloca un `royale_table_perch` en la posición de asiento junto a una mesa Grand (o usa los asientos dentro de Salón Royale / Grand Royale Palace).
   - Haz clic derecho en el taburete: debes sentarte mirando la mesa y abrir directamente su interfaz vinculado a ese asiento.
2. Coloca un `royale_table_perch` aislado (lejos de cualquier mesa) y un `royale_settee`:
   - Haz clic derecho: debes poder sentarte cómodamente sin abrir una interfaz ajena y levantarte con `Shift`.
3. Coloca un bloque sólido justo encima de un taburete e intenta sentarte:
   - Debe impedir sentarse para evitar asfixia.
4. Verifica con `/execute as @e[type=cobbleroyale:seat] run say seat` (o F3) que **no se acumulan entidades `CasinoSeat` duplicadas** al sentarse y levantarse repetidamente.

---

## 6. Los 17 juegos

### 6.1 Cinco juegos clásicos (conectados a CobbleDollars)
Comprueba `/casino balance` antes y después de rondas reales (y también en modo práctica):
1. **Slots** (`slots` / `slots_grand`): gira con apuesta válida; verifica 5 líneas de pago y pago exacto.
2. **Blackjack** (`blackjack` / `blackjack_grand`): prueba `Hit`, `Stand`, `Double`, `Split`, `Push` y natural 21.
3. **Texas Hold'em Poker** (`poker` / `poker_grand`): prueba modo vs IA (`CobbleBot`) y 1v1 si tienes 2 clientes.
4. **Ruleta Europea** (`european_roulette` / `european_roulette_grand` / `european_roulette_grand_v3`): apuesta a pleno, color y docena; verifica 37 casillas (`0..36`).
5. **Ruleta Americana** (`american_roulette` / `american_roulette_grand` / `american_roulette_grand_v3`): verifica 38 casillas con **`0` y `00` diferenciados**.

### 6.2 Doce minijuegos Grand gratuitos (puntos de sesión — cero CobbleDollars)
Verifica que tu saldo de `/casino balance` **NO cambia nunca** al jugar estos 12 juegos y que los puntos no se compran, transfieren ni canjean:
6. **Coin Flip** (`coin_flip_grand`): elige Crown/Crest y confirma resultado y puntos de sesión.
7. **Hi-Lo** (`hilo_grand`): inicia ronda, adivina `Higher`/`Lower` y prueba `Cash Out`.
8. **Chuck-a-Luck** (`chuck_a_luck_grand`): elige número `1..6` y verifica los 3 dados revelados.
9. **Red Dog** (`red_dog_grand`): comprueba cartas límite, spread y robo de la 3.ª carta.
10. **Fan-Tan** (`fan_tan_grand`): elige sector `1..4` y verifica sector ganador.
11. **Andar Bahar** (`andar_bahar_grand`): elige Andar o Bahar; comprueba carta central y reparto alterno por alas.
12. **Boule** (`boule_grand`): prueba números `1..9` y zonas externas paginadas (incluyendo el `5` dorado).
13. **Caribbean Stud** (`stud_grand`): verifica 5 cartas propias privadas y solo 1 carta visible del crupier antes del showdown.
14. **Mines** (`mines_grand`): selecciona cantidad de minas, revela casillas seguras, prueba cobro voluntario, prueba detonar mina y prueba **cancelar** (al cancelar NO debe revelar dónde estaban las minas ocultas).
15. **Limbo** (`limbo_grand`): ajusta el objetivo con los botones de paso, lanza y verifica acierto/fallo y barra logarítmica.
16. **Crash** (`crash_grand`): aborda el vuelo, observa la altitud creciente, prueba eyectarte antes del choque y prueba dejar que choque.
17. **Omaha** (`omaha_grand`): verifica 4 cartas propias privadas, mesa comunitaria de hasta 5 cartas y acciones paginadas (`Check`/`Call`/`Raise`/`All-in`/`Fold`).

---

## 7. Interfaces

1. Prueba **4 escalas GUI** (`1`, `2`, `3`, `4` o `Auto`) y cambia el tamaño de ventana en `GrandTableScreen` y `CasinoTableScreen`:
   - Sin botones inaccesibles, sin textos cortados ilegalmente ni componentes superpuestos.
2. En **Boule** y **Omaha**, utiliza los botones de paginación `‹` y `›` para recorrer todas las acciones autorizadas; haz clic en una acción en página 2 y verifica que la paginación no desaparece durante la espera.
3. Prueba botones con confirmación (`all_in`, `cancel`, `leave` durante partida activa):
   - Debe mostrar `Confirm` / `Go Back` y cancelar confirmación con `ESC`.
4. Provoca un aviso del servidor (por ejemplo, intentar sentarte cuando ya hay partida en curso o sin asiento libre):
   - El aviso debe mostrarse en la barra de estado **sin bloquear los demás botones**.
5. Prueba cambiar el idioma de Minecraft entre **English (US)**, **Español (España)** y **Español (México)**:
   - Cero claves crudas (`screen.cobbleroyale.*` o `casino.cobbleroyale.*`).

---

## 8. Animaciones

Comprueba que la animación 3D del mundo **coincide siempre exactamente** con el resultado de la interfaz del servidor:
1. **Slots Grand (`slots_grand`)**: al terminar el giro, la ventana frontal muestra exactamente los **9 símbolos confirmados** (3 carretes × 3 filas) que aparecen en la pantalla.
2. **Ruletas Europea y Americana Grand (`*_roulette_grand_v3`)**: la bola cae exactamente en el sector correspondiente al número ganador (incluido `0` y `00` en Americana) en las 4 orientaciones.
3. **Coin Flip (`coin_flip_grand`)**: reposa de canto en lobby y gira para mostrar la cara ganadora exacta (`Crown` o `Crest`).
4. **Chuck-a-Luck (`chuck_a_luck_grand`)**: la jaula gira y cada uno de los 3 dados queda orientado con su cara superior exacta.
5. **Boule (`boule_grand`)**: el rotor y la bola aterrizan en el sector `1..9` exacto.
6. **Fan-Tan (`fan_tan_grand`)**: la tapa se desplaza al resolverse la ronda; el cuenco no filtra contadores antes de tiempo.
7. **Limbo (`limbo_grand`)**: la aguja se alinea con el valor confirmado `1.00..100.00` sobre la escala logarítmica.
8. **Crash (`crash_grand`)**: el cohete asciende en tiempo real durante el vuelo, conserva la altitud final tanto en choque como en eyección total y vuelve a la plataforma en lobby o cancelación.
9. **Mines (`mines_grand`)**: las **25 tapas del mundo permanecen cerradas** para no filtrar celdas privadas a espectadores externos.
10. **Cancelaciones y reinicios**: cancelar cualquier ronda o cambiar de ronda devuelve los mecanismos a pose de reposo sin arrastrar resultados antiguos.

---

## 9. Colocación de ambos edificios

> **Recordatorio:** Prueba esto primero en un **mundo desechable**.
> Requiere permisos administrativos (`adminPermissionLevel` por defecto `2` para listar/inspeccionar; `structureAdminPermissionLevel` por defecto `3` para colocar/confirmar).

### Comandos exactos disponibles en el mod
```text
/casino admin structure list
/casino admin structure inspect salon_royale
/casino admin structure inspect salon_royale <x> <y> <z>
/casino admin structure inspect grand_royale_palace
/casino admin structure inspect grand_royale_palace <x> <y> <z>
/casino admin structure place salon_royale
/casino admin structure place salon_royale <x> <y> <z>
/casino admin structure place grand_royale_palace
/casino admin structure place grand_royale_palace <x> <y> <z>
/casino admin structure confirm <token>
```

### Escenarios a comprobar
1. **Listado e inspección no destructiva:**
   - Ejecuta `/casino admin structure list` -> debe listar `grand_royale_palace, salon_royale`.
   - Ejecuta `/casino admin structure inspect salon_royale ~ ~ ~` -> muestra volumen, chunks afectados, bloques no-aire, contenedores, construcciones y entidades sin modificar el mundo.
2. **Protección contra sobrescritura accidental:**
   - Coloca un **cofre con ítems** y un **aldeano o marco** dentro del área de `salon_royale`.
   - Ejecuta `/casino admin structure place salon_royale ~ ~ ~`:
     - Debe **detenerse** sin destruir el cofre ni el aldeano, mostrar advertencias y devolver un token temporal (30 s): `/casino admin structure confirm <token>`.
   - Verifica que el cofre sigue intacto antes de confirmar.
3. **Bloqueo duro ante bloques indestructibles o chunks descargados:**
   - Coloca un bloque de `bedrock` dentro de la huella y ejecuta `inspect` / `place`: debe rechazarlo como **BLOCKER** sin emitir token de confirmación.
4. **Colocación completa confirmada:**
   - En terreno despejado (o tras confirmar el token), coloca primero **Salón Royale** (`48×56×23`, 4 segmentos, 69 anclajes) y luego **Grand Royale Palace** (`96×96×28`, 9 segmentos, 180 anclajes) en zonas separadas con chunks cargados (`render distance >= 8`).
   - Recorre exteriores, accesos, iluminación y confirma que las mesas y muebles interiores son interactuables y transitables.
5. **Worldgen natural:**
   - Verifica en `config/cobbleroyale.json` que `v3NaturalGenerationEnabled` es `false` por defecto (la generación natural automática está desactivada por defecto y su integración en vivo no ha sido certificada todavía).

---

## 10. Destrucción de multibloques

1. En **Supervivencia**, rompe una mesa Grand (p. ej. `mines_grand` o `boule_grand`) golpeando la **parte raíz**:
   - Todas las partes desaparecen y cae **exactamente 1 ítem**.
2. Colócala de nuevo y rómpela golpeando una **parte secundaria**:
   - Todas las partes desaparecen y cae **exactamente 1 ítem** (sin duplicación y sin pérdida del ítem).
3. **Prueba en borde de chunk descargado (`GrandMultiblockCleanupLedger`):**
   - Coloca una mesa ancha (`crash_grand` o `omaha_grand`) cruzando un límite de chunk (`F3+G`).
   - En un servidor o reduciendo la distancia de simulación/render (o usando `/forceload` en un chunk y alejándote hasta descargar el chunk vecino), rompe la mesa cuando una de sus mitades esté en el chunk descargado.
   - Regresa para recargar el chunk vecino: las partes huérfanas deben limpiarse automáticamente al cargar el chunk (revisa el log `Reconciled ... orphaned multiblock part(s)`).
   - Coloca una mesa nueva en exactamente la misma posición antes de recargar el chunk vecino si quieres comprobar además que la nueva estructura **no** se borra.

---

## 11. Persistencia

1. Realiza varias apuestas reales en mesas clásicas y revisa `/casino stats` y `/casino admin diagnostics`.
2. Con todas las mesas en `LOBBY` (0 rondas abiertas y 0 operaciones pendientes), ejecuta:
   ```text
   /casino admin compact
   ```
   - Debe confirmar la compactación del journal (`bytesBefore -> bytesAfter`).
3. Reinicia completamente el servidor/mundo y vuelve a ejecutar:
   - `/casino stats` (tus estadísticas acumuladas deben conservarse íntegras).
   - `/casino admin diagnostics` (0 mesas atascadas, 0 operaciones pendientes).
4. Comandos administrativos adicionales disponibles para pruebas:
   ```text
   /casino balance
   /casino stats
   /casino admin status
   /casino admin diagnostics
   /casino admin recover
   /casino admin compact
   /casino admin reload
   ```

---

## 12. Multijugador

Con **2 o más clientes** conectados a un servidor dedicado (o LAN):
1. **Privacidad de Mines:** Jugador A abre una partida de Mines y revela casillas seguras. Jugador B abre la mesa como espectador:
   - Jugador B NO debe ver botones de juego ni celdas ocultas; en el mundo 3D todas las tapas siguen cerradas.
2. **Privacidad de Stud y Omaha:** Jugadores A y B participan juntos:
   - Cada uno ve exclusivamente sus propias cartas privadas (5 en Stud, 4 en Omaha) y nunca las del otro jugador.
3. **Desconexión y reconexión:**
   - Jugador A se desconecta durante una ronda activa: su asiento debe liberarse limpiamente y la mesa no debe quedar bloqueada.
4. **Protocolo V3.1 y sesiones:**
   - Cierra y vuelve a abrir una mesa; verifica que acciones retrasadas de la sesión previa nunca afectan a la sesión nueva.

---

## 13. Rendimiento

> **Nota honesta:** No se han ejecutado benchmarks in-game de V3.1 antes de esta entrega; estas pruebas son la primera medición real.

1. Dentro de **Salón Royale** y **Grand Royale Palace**, activa `F3` y mide:
   - **FPS del cliente** mirando al vestíbulo completo (en reposo y con 2–3 mesas animándose simultáneamente).
   - **MSPT / TPS del servidor** (`/spark` o pantalla de depuración de servidor integrado) con todas las mesas en reposo y luego con mesas activas.
2. Aléjate más de 96 bloques y vuelve: confirma que el culling de distancia y frustum mantiene estables los FPS sin parpadeos al entrar en pantalla los bloques en borde de chunk.

---

## 14. Sodium e Iris

> **Nota honesta:** La compatibilidad de Grand V3.1 con **Sodium** e **Iris** no ha sido validada en ejecución real; esta prueba certifica su comportamiento visual.

1. Instala **Sodium** (para Fabric 1.21.1) y revisa:
   - Que todos los 31 modelos estáticos y los 58 grupos en movimiento de `GrandAssemblyRenderer` se renderizan sin desaparecer ni parpadear.
   - Que `royale_vitrine` conserva su transparencia `cutout`.
   - Que los 9 símbolos de `slots_grand` y las bolas de ruleta/boule se ven correctamente.
2. Añade **Iris** + un shaderpack habitual (p. ej. Complementary o BSL) y verifica:
   - Iluminación de piezas móviles frente a piezas estáticas.
   - Sombras en exteriores/interiores de Grand Royale Palace y Salón Royale.
   - Ausencia de glitches en los tapetes, fichas 3D y aguja de Limbo / cohete de Crash.
