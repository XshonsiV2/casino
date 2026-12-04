# Administración V4.1

`config/cobbleroyale.json` migra al esquema 6. Para habilitar entradas de CobbleDollars, incorpora las claves a la configuración que genera el servidor. Por ejemplo, `"minigameWagers": {"coin_flip": 25, "crash": 50, "omaha": 1000}`. Cada valor es un entero positivo comprendido entre `minimumWager` y `maximumWager`. El total de una ronda grupal se limita a `maximumRoundTotal`. Omaha exige una entrada divisible entre 1.000.

`demoOnlyMode` fuerza práctica. `economyEnabled: false` deshabilita las operaciones persistentes. `disabledGames` deshabilita juegos por ID. `/casino admin reload` aplica la nueva configuración a rondas futuras. Las entradas y reglas de una ronda activa se fijan al comenzar. Las mesas financiadas requieren el cliente V4.1 para mostrar el importe y la denominación.

- `/casino admin status` muestra la configuración efectiva.
- `/casino admin diagnostics` muestra mesas, cola del diario, operaciones y testigos.
- `/casino admin compact` compacta cuando el diario carece de rondas abiertas y operaciones pendientes. El sistema de archivos debe admitir reemplazos atómicos.
- `/casino admin recover` recupera mesas reconocidas como bloqueadas. Conserva los registros de la sesión y del mundo antes de intervenir en un incidente de almacenamiento.
- `/casino admin structure inspect <id>` comprueba que la zona esté lista para la colocación. `/casino admin structure place <id>` aplica la colocación o emite la confirmación cuando hay interferencias.
- `/casino stats` agrega apuestas y retornos financiados del jugador. Los puntos de práctica quedan fuera de estas estadísticas.

`INSTANT` solicita un guardado del jugador inmediatamente. `STRICT` espera el guardado vanilla. En ambos modos el diario confirma después de comprobar el testigo durable. Un archivo de jugador restaurado junto con un diario de otro momento puede pausar la economía. Restaura el conjunto completo desde una copia coherente y conserva los archivos de diagnóstico. [Modelo de recuperación](../ECONOMY_V41_REPORT.md)
