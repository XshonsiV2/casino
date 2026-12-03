# Notas de Versión e Instalación — Cobble Royale Casino (Next-Gen Update)

**Rama:** `feat/next-gen-update` (pendiente de autorización para fusión en `main`)  
**Versión de artefacto:** `cobble-royale-casino-0.1.0-alpha.jar`  
**SHA-256 verificado (`verifyReleaseJar`):**  
`3eb151dff49bfe2c22d4be78d9f59c63e3202f8d643706f20d5ed9c7aaedcf30`

## Instalación

1. Instala **Minecraft 1.21.1**, **Java 21** y **Fabric Loader ≥ 0.17.2** (probado en `0.20.1`).
2. Coloca en `mods/` (cliente y servidor):
   - `cobble-royale-casino-0.1.0-alpha.jar`
   - `fabric-api` (`0.116.18+1.21.1` o compatible 1.21.1)
   - `Cobblemon` (`>= 1.8.0`, probado en `1.8.4+1.21.1`)
   - `CobbleDollars` (`2.0.0+Beta-5.1` o `2.0.0+Beta-6.1` para 1.21.1)
3. Inicia el juego o servidor. Se generará/migrará `config/cobbleroyale.json` a esquema `v5` con:
   - `economyEnabled: true` y `settlementMode: "INSTANT"`
   - `demoOnlyMode: false`, `disabledGames: []`, `maxRoundsPerSession: 0`
   - `defaultPokerAiProfile: "BALANCED"`, `soundEnabled: true`, `soundVolume: 0.55`
4. Comandos útiles:
   - `/casino balance` · `/casino stats`
   - `/casino admin status` · `/casino admin reload`

## Matriz de pruebas realmente ejecutadas

| Comando | Resultado | Detalle |
| --- | --- | --- |
| `./gradlew clean build` | **PASS** | 225/225 JUnit + 8/8 GameTests (CobbleDollars Beta-5.1) + `verifyReleaseJar` |
| `./gradlew runGameTest -Pcobbledollars_release=NQdxKsW7` | **PASS** | 8/8 GameTests con CobbleDollars `2.0.0+Beta-6.1+1.21.1` |
| `./gradlew --console=plain -PcasinoBenchmark runGameTest` | **PASS** | 10/10 GameTests (128 mesas pareadas + escalado 1/16/64/128 mesas) |
| `python3 tools/generate_casino_sounds.py` | **PASS** | 7 archivos `.ogg` sintetizados con `ffmpeg`/`libvorbis` |
| `python3 tools/export_casino_blockbench.py build/blockbench-verify` | **PASS** | 9 proyectos `.bbmodel` exportados y validados |

## Compatibilidad, incompatibilidades conocidas y limitaciones del entorno

- **Verificado en ejecución:** Minecraft 1.21.1, Java 21, Fabric Loader 0.20.1, Fabric API 0.116.18, Cobblemon 1.8.4, CobbleDollars Beta-5.1 y Beta-6.1, servidor dedicado/GameTest y traducción completa en `en_us`, `es_es`, `es_mx`.
- **No verificado en ejecución (pendiente de prueba con los mods instalados):** Sodium, Iris, Lithium, FerriteCore e ImmediatelyFast. El renderizador utiliza `BlockEntityRenderer` estándar de Minecraft (`RenderType.entityCutoutNoCull` y `LightTexture.FULL_BRIGHT`) sin mixins invasivos sobre el pipeline de renderizado ni `@Overwrite`, pero no se afirma compatibilidad certificada hasta probarlos en vivo.
- **Limitaciones del entorno de compilación:** `blender` y Python `Pillow` (`PIL`) no están instalados en el host, por lo que no se re-ejecutaron `tools/review_casino_blender.py` ni `tools/generate_casino_assets.py`. Los archivos `.blend` y PNG originales del repositorio se conservan sincronizados y los `.bbmodel` se validaron con `export_casino_blockbench.py`.
- **Protocolo de red:** Protocolo `v2`; clientes `v1` reciben aviso localizado claro al interactuar con una mesa.
