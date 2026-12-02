# Cambios

## 0.1.0-alpha

### Interfaces con temática Cobblemon

- Las cinco pantallas usan marcos y botones en relieve. La apuesta se
  introduce arriba y el pie muestra el saldo y el último pago recibido
  durante la vista de mesa.
- La tragamonedas tiene marquesina `999`, tres carretes, palanca y sprites
  originales de Brote, Gota y Brasa. El botón **Girar** ocupa el centro
  del pie de la máquina, entre el saldo y el último pago.
- Blackjack y póker muestran cartas ilustradas sobre su propio tapete. El
  servidor decide qué caras puede ver cada jugador.
- Las ruletas muestran su rueda animada y un tablero que permite seleccionar
  el número de la apuesta directa, incluido el `00` de la americana.

### Revisión de calidad de Minecraft

- La pantalla adapta los controles al tamaño de ventana, conserva el foco al
  redimensionar y admite navegación por teclado y narración.
- Los textos de la mesa se dibujan nítidos y el resultado distingue el total
  apostado del saldo aún en custodia.
- El servidor conserva una vista de mesa por jugador, omite actualizaciones
  idénticas y libera la suscripción al cerrar la pantalla. El asiento sigue
  disponible para reabrir la vista.
- Los asientos conservan la posición del jugador a ras de suelo y se
  excluyen del registro de vehículos al guardar.
- Los carretes, la rueda y la bola frenan hacia el resultado confirmado según
  la duración de ronda sincronizada por el servidor.
- El journal limita el trabajo en cola y termina las confirmaciones aceptadas
  durante el apagado. Las pruebas de recuperación cubren cierres forzados en
  cuatro puntos de persistencia.
- Se añadió un perfil opcional para medir MSPT con 128 mesas en reposo, fuentes
  editables para Blockbench y revisión de modelos en Blender.
- La compilación verifica el JAR remapeado y genera su archivo SHA-256.
  GitHub Actions conserva ambos archivos junto con los informes de prueba.

### Alfa inicial

- Tragamonedas, blackjack, ruleta europea, ruleta americana y Texas Hold’em.
- Mesas colocables, asientos, espectadores, sonido posicional e interfaz en
  inglés, español de España y español de México.
- CobbleDollars como única moneda, con custodia recuperable y estadísticas
  derivadas del journal.

Los identificadores de bloques y entidades, los formatos de guardado y las
versiones de dependencias son compatibles con el alfa inicial.
