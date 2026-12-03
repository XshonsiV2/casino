# Manual de Pruebas Personales — Cobble Royale Grand V3.2 (`MANUAL_QA_V3.2.md`)

Guía paso a paso para que el propietario verifique en su propia instancia de **Minecraft Java Edition 1.21.1 (Fabric)** todas las correcciones funcionales, visuales y de rendimiento de **Cobble Royale Grand V3.2** (rama `fix/grand-v3.2-runtime-qa`).

> **Advertencia de seguridad:** Realiza siempre las pruebas de colocación de edificios (`salon_royale` y `grand_royale_palace`) primero en un **mundo desechable (creativo/superplano)** o con copia de seguridad previa.

---

## 1. Instalación y arranque limpio

1. Verifica que cuentas con **Minecraft 1.21.1**, **Java 21**, **Fabric Loader >= 0.17.2**, **Fabric API**, **Cobblemon >= 1.8.0** y **CobbleDollars**.
2. Comprueba el hash SHA-256 de `cobble-royale-casino-0.1.0-alpha.jar` contra `SHA256.txt`:
   ```bash
   sha256sum cobble-royale-casino-0.1.0-alpha.jar
   ```
   Valor esperado: `1766e983573e53f887d2067891193ecf0bc4b3a03fe1b8b4af82c94002014392`.
3. Coloca el JAR en `mods/`, arranca Minecraft 1.21.1 y revisa `logs/latest.log`:
   - Debe cargar con **0 advertencias y 0 errores** de `cobbleroyale` (incluyendo `royale_table_perch`, ya corregido).

---

## 2. Verificación prioritaria: Crash (ascenso en vivo + gráfico + cohete 3D)

1. Coloca `Crash · Royale Launch` (`crash_grand`) en una zona despejada.
2. Haz clic derecho para abrir la interfaz y confirma:
   - Aparece la cápsula dorada **`Puntos gratis` / `Free points`** en la esquina superior derecha (pasa el cursor para ver el tooltip).
3. Pulsa **Unirse / Join** y luego **Embarcar / Board launch**:
   - El multiplicador debe subir de forma continua (`x1.00 → x1.15 → x1.50 → ...`) en tiempo real.
   - La curva dorada del gráfico debe ascender con fluidez ajustando dinámicamente sus marcas (`1x`, `1.5x`, `2x`, `3x`, `5x`, `10x`...), sin tramo plano y con el pie (`Altitud de vuelo` / `Flight altitude`) coincidiendo con el multiplicador central.
4. En medio del ascenso, pulsa **Eyectar / Eject**:
   - La interfaz debe aceptar el clic sin quedarse bloqueada, cambiar la curva a verde con línea punteada en tu altura de salida y acreditar puntos gratuitos de ronda.
5. Inicia una segunda ronda, aléjate 4–6 bloques o deja que otro jugador observe la plataforma desde fuera:
   - El cohete 3D debe despegar de la base circular y ascender por la guía vertical de la torre mientras la pasarela umbilical se retrae.
6. Deja que una ronda llegue al punto de choque sin eyectar:
   - La curva cambia a rojo (`Error`), se muestra la altitud final del choque y nunca se filtra antes de que ocurra.

---

## 3. Verificación prioritaria: CobbleDollars vs. puntos gratuitos

1. **5 juegos clásicos con CobbleDollars** (`slots_grand`, `blackjack_grand`, `poker_grand`, `european_roulette_grand_v3`, `american_roulette_grand_v3` y sus equivalentes compactos):
   - Otorga saldo de prueba con CobbleDollars (p. ej. `5000`).
   - Abre `slots_grand` o `blackjack_grand`: debe mostrar **`Saldo · CD`** (`Balance · CD`) actualizado en vivo y modo **`Real $`**.
   - Cambia tu saldo mediante comando o comercio de CobbleDollars con la mesa abierta en `LOBBY`: el indicador de saldo debe refrescarse automáticamente en ~1 segundo sin cerrar la pantalla.
   - Apuesta y cobra un premio: tu saldo de CobbleDollars debe descontarse y acreditarse exactamente.
2. **12 minijuegos Grand V3** (`coin_flip_grand`, `hilo_grand`, `chuck_a_luck_grand`, `red_dog_grand`, `fan_tan_grand`, `andar_bahar_grand`, `boule_grand`, `stud_grand`, `mines_grand`, `limbo_grand`, `crash_grand`, `omaha_grand`):
   - Abre cualquiera de ellos (especialmente `mines_grand`, `limbo_grand` y `omaha_grand`):
     - Confirma la cápsula **`Puntos gratis` / `Free points`** y que tu saldo real de CobbleDollars permanece intacto.
     - En **Omaha**, verifica que la etiqueta **`Comunitarias` / `Community`** se lee limpia sin recorte.
     - En **Mines**, abre varias casillas seguras: en el mundo 3D las tapas se abren revelando gemas esmeralda, mientras las minas ocultas permanecen completamente cerradas hasta terminar la ronda.

---

## 4. Inspección visual 3D, animaciones y recetas en Supervivencia

1. Despliega los modelos clave revisados en V3.2 y obsérvalos de día y de noche:
   - `royale_vitrine`: cristal limpio y transparente (`cutout`), sin parpadeo ni caras negras; los 3 objetos interiores apoyados firmemente.
   - `royale_automaton_grand`: manos enguantadas sosteniendo la bandeja de servicio sin separación.
   - `coin_flip_grand`: moneda montada sobre husillo vertical que gira al lanzar.
   - `chuck_a_luck_grand`: jaula giratoria apoyada sobre eje horizontal con muñones.
   - `limbo_grand`: astrolabio con anillos conectados y puntero luminoso que barre el dial al lanzar.
   - `european_roulette_grand_v3`, `american_roulette_grand_v3` y `boule_grand`: numerales legibles y derechos vistos desde los asientos del jugador.
   - `slots_grand`: carretes con símbolos Art Déco en relieve que giran y se detienen en los resultados confirmados.
2. En modo **Supervivencia**, abre el libro de recetas y comprueba que los **14 muebles Grand V3** (`royale_reception`, `royale_chandelier`, `royale_automaton_grand`, `royale_settee`, `royale_screen`, `royale_column`, `royale_floor_lamp`, `royale_vitrine`, `royale_carpet`, `royale_table_perch`, `royale_sign_cards`, `royale_sign_classic`, `royale_sign_mechanisms`, `royale_sign_royale`) tienen recetas crafteables únicas.

---

## 5. Edificios NBT y chequeo opcional con Sodium / Iris

1. En un mundo superplano desechable:
   ```text
   /casino admin structure place salon_royale
   /casino admin structure place grand_royale_palace
   ```
   - Confirma que ambos edificios aparecen íntegros, iluminados y con todas las mesas y asientos operativos.
2. **Chequeo opcional en tu modpack con Sodium + Iris (`NOT RUN` en entorno base):**
   - Si usas **Sodium 0.6+** e **Iris 1.8+** con shaders, comprueba que `royale_vitrine`, `crash_grand`, `limbo_grand`, `chuck_a_luck_grand` y las partes animadas de `GrandAssemblyRenderer` se renderizan sin parpadeo, sombras invertidas ni pérdida de transparencia.
