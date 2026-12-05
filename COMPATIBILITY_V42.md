# Compatibilidad de Cobble Royale V4.2

El perfil objetivo es Minecraft 1.21.1, Java 21, Fabric Loader 0.20.1, Fabric API 0.116.18+1.21.1 y Cobblemon 1.8.4+1.21.1. Los perfiles de CobbleDollars son Beta 5.1 (`cqsHXSXe`) y Beta 6.1 (`NQdxKsW7`). Consulta la evidencia V4.2 para distinguir cliente integrado, servidor dedicado y recorridos multijugador.

Fabric requiere CobbleDollars incluso para mesas de práctica. Con la dependencia instalada, `economyEnabled: false` desactiva reservas y premios persistentes. `demoOnlyMode: true` fuerza práctica. Si falla el enlace del proveedor o no se puede verificar un guardado, el servidor rechaza apuestas persistentes y registra la causa. `minigameWagers` conserva su esquema 6. Los doce juegos adicionales funcionan con práctica por defecto.

| Perfil | Estado | Evidencia |
| --- | --- | --- |
| Beta 5.1, servidor dedicado | PASS | 34 GameTests incluidos los benchmarks. |
| Beta 5.1, cliente integrado | PASS | Once recorridos financiados cotejados antes y después de reabrir el mundo. |
| Beta 6.1, servidor dedicado | PASS | 31 GameTests. |
| Beta 6.1, cliente integrado | PASS | Cinco ciclos compactos en `es_mx` a 854×480. Los saldos, apuestas y retornos están cotejados. |
| Beta 6.1, Coin Flip financiado | PASS | `es_es`, 1920×1080 y escala 3. El saldo y el testigo del diario coincidieron al volver a abrir el mundo. |
| CobbleDollars ausente | PASS | En un arranque con el proveedor retirado, Fabric detectó la dependencia y detuvo el inicio. `logs/provider-absent.log`. |
| CobbleDollars instalado con economía desactivada | PASS | Dos clientes en servidor dedicado completaron una ronda de práctica y volvieron a entrar. |
| Sodium 0.6.13 e Iris 1.8.8 | PASS | Ambos mods cargaron y Coin Flip completó el ciclo en `es_es` con llvmpipe. Iris indicó que los shaders estaban desactivados. |
| Shaders activos y GPU física | NOT RUN | El perfil de renderizado se ejecutó con OpenGL por software. |
| Otras versiones de CobbleDollars o Cobblemon | NOT RUN | Los mínimos de carga del descriptor y las firmas verificadas por el adaptador acotan el perfil. |

Las versiones mínimas del descriptor representan los requisitos de carga. La matriz por juego identifica la cobertura funcional. [Instalación](INSTALACION.md) · [Matriz de juegos](QA_V42_MATRIX.csv)
