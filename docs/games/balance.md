# Balance de las mesas

Cobble Royale permite observar primero, tomar asiento y elegir el importe
en la misma mesa. La progresión depende del saldo disponible y del dominio
de las reglas. Cada variante tiene su propia receta de fabricación.

| Escenario con la configuración inicial | Importe de referencia | Qué comprobar |
| --- | ---: | --- |
| Primera ronda | 1 CobbleDollar | Un empate de blackjack devuelve 1 íntegro; un triple en cualquiera de las 5 líneas de tragamonedas paga de ×2 a ×40 exactos sin pérdida por redondeo. Si gana un blackjack natural, el beneficio entero es 1. |
| Sesión habitual | 100 CobbleDollars | Un blackjack natural ganador paga un beneficio de 150. La compra de Texas Hold’em equivale a 10 ciegas grandes con las ciegas iniciales de 5 y 10. |
| Límite configurable | 10 000 000 CobbleDollars | En ruleta el límite se aplica a cada apuesta (`maximumWager`) y a la suma por ronda (`maximumRoundTotal`, por defecto igual a `maximumWager`). En los demás juegos se aplica por apuesta o mano. |

La compra mínima inicial de Texas Hold’em es 10, el mayor valor entre la
apuesta mínima general y la ciega grande. Los pozos se reparten entre
participantes y liquidan la custodia completa. El cambio de saldos en el
conjunto de jugadores de la mano es cero. [Reglas de cartas](cards.md).

## Retorno y distribución

| Juego | Devolución bruta media con los pagos iniciales | Método |
| --- | ---: | --- |
| Tragamonedas (5 líneas 3×3) | 95,6910 % | Enumeración exacta de los 125 triples por línea × 5 líneas (`956 910 / 1 000 000`). |
| Ruleta europea | 97,2973 % | 36/37 para cada apuesta estándar. |
| Ruleta americana | 94,7368 % | 36/38 para cada apuesta estándar. |

Las tres tasas escalan con el importe. Por ejemplo, una apuesta de
100 CobbleDollars en tragamonedas devuelve 95,691 CobbleDollars de media
a largo plazo. La devolución real es entera y va de 0 a 20 000 para
ese importe (hasta ×200 si las cinco líneas alinean tres 9 dorados). Las
pérdidas medias de estas variantes reducen el saldo virtual de los
participantes. Un administrador que cambie los pesos o multiplicadores puede
alterar ese balance. [Reglas de máquinas y ruletas](slots-roulette.md).

Para comprobar el redondeo de blackjack se simularon 100 000 rondas por
importe. Cada escenario usa los mismos seis mazos configurados, un
participante, la semilla `4815162342` de `java.util.Random` y la política
de pedir con un total inferior a 17 y plantarse con 17 o más. Los tres
escenarios repiten la secuencia aleatoria para aislar el efecto del importe.

| Apuesta | Devolución acumulada | Devolución relativa |
| ---: | ---: | ---: |
| 1 | 92 473 | 92,473 % |
| 100 | 9 475 000 | 94,750 % |
| 100 000 | 9 475 000 000 | 94,750 % |

La diferencia es de 2,277 puntos porcentuales en esta simulación. Una
ganancia natural de 3:2 se redondea hacia abajo a CobbleDollars enteros.
La política de control deja fuera acciones como doblar y dividir. Las
tasas medidas corresponden a esa política y semilla.

Se puede reproducir desde la raíz con `./gradlew classes` y Java 21.

```sh
jshell --class-path build/classes/java/main <<'EOF'
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import java.math.BigInteger;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
for (int amount : new int[]{1, 100, 100_000}) {
    var player = new UUID(0, 1);
    var rng = new Random(4815162342L);
    var wager = BigInteger.valueOf(amount);
    var total = BigInteger.ZERO;
    for (int i = 0; i < 100_000; i++) {
        var round = new BlackjackRound(BlackjackRound.Rules.defaults(), Map.of(player, wager), rng::nextInt);
        while (!round.finished()) {
            var hand = round.view(player).players().getFirst().hands().getFirst();
            round.act(player, hand.total() < 17 ? BlackjackRound.Action.HIT : BlackjackRound.Action.STAND);
        }
        total = total.add(round.payouts().get(player));
    }
    System.out.printf("%d %s%n", amount, total);
}
/exit
EOF
```

## Ritmo de juego

| Configuración inicial | Ticks | A 20 TPS |
| --- | ---: | ---: |
| Ventana de apuestas compartidas | 600 | 30 s |
| Turno de cartas | 600 | 30 s |
| Animación de resolución | 80 | 4 s |
| Resultado visible | 140 | 7 s |
| Límite para confirmar la reserva | 6 800 | 5 min 40 s |

La ronda de tragamonedas, blackjack en solitario y póker `vs IA` pasan a
reservar al recibir la apuesta. En modo `settlementMode: "INSTANT"` (por
defecto, ver [ADR-007](../adr/007-liquidacion-instantanea-y-primer-uso.md)),
la confirmación durable contra `playerdata` ocurre en ~1–2 ticks (~50–100 ms);
en modo `STRICT`, la mesa espera al guardado nativo de Minecraft (hasta 5 min
40 s). A 10 TPS las ventanas en segundos se duplican. El servidor controla los
plazos y las probabilidades con independencia del ritmo de renderizado del
cliente. [Diseño de persistencia](../adr/002-journal-checkpoints.md).
