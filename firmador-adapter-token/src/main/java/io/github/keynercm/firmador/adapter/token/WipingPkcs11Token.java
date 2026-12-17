package io.github.keynercm.firmador.adapter.token;

import eu.europa.esig.dss.model.DSSException;
import eu.europa.esig.dss.token.PasswordInputCallback;
import eu.europa.esig.dss.token.Pkcs11SignatureToken;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Objects;

/**
 * Conexión PKCS#11 que borra el PIN de la memoria en cuanto la tarjeta lo usó (amenaza T4).
 *
 * <p>DSS entrega el arreglo del PIN a un {@code PasswordCallback}, que se queda con una copia; el
 * proveedor PKCS#11 de Java borra esa copia después del {@code C_Login}, pero el arreglo original,
 * el que devolvió el {@link PinSource}, quedaba en la memoria hasta que el recolector lo
 * reutilizara. Aquí se llena de ceros apenas termina el inicio de sesión, haya funcionado o no, y
 * también al cerrar.
 */
final class WipingPkcs11Token extends Pkcs11SignatureToken {

  private final WipingPin pin;

  /**
   * Primer slot de la lista. El constructor de DSS sin slot escribe {@code slot = 0}, que es el
   * slot con identificador 0, no el primero: falla en lectores y tokens cuyo primer slot tiene otro
   * identificador.
   */
  private WipingPkcs11Token(String library, WipingPin pin) {
    super(library, pin, -1, 0, null);
    this.pin = pin;
  }

  private WipingPkcs11Token(String library, WipingPin pin, int slotId) {
    super(library, pin, slotId);
    this.pin = pin;
  }

  /**
   * Abre la librería en el primer slot disponible.
   *
   * @param library ruta ya validada de la librería
   * @param source fuente del PIN
   * @return la conexión
   */
  static WipingPkcs11Token open(String library, PinSource source) {
    return new WipingPkcs11Token(library, new WipingPin(source));
  }

  /**
   * Abre la librería en un slot concreto.
   *
   * @param library ruta ya validada de la librería
   * @param source fuente del PIN
   * @param slotId identificador PKCS#11 del slot
   * @return la conexión
   */
  static WipingPkcs11Token open(String library, PinSource source, int slotId) {
    return new WipingPkcs11Token(library, new WipingPin(source), slotId);
  }

  /**
   * El inicio de sesión, que pide el PIN, ocurre dentro de la carga del almacén. Es sincronizado:
   * si dos hilos cargaran a la vez, el borrado del primero podría borrar el PIN recién entregado al
   * segundo antes de usarlo.
   */
  @Override
  protected synchronized KeyStore getKeyStore() throws DSSException {
    try {
      return super.getKeyStore();
    } finally {
      pin.wipe();
    }
  }

  @Override
  public void close() {
    try {
      super.close();
    } finally {
      pin.wipe();
    }
  }

  /** Entrega el PIN del {@link PinSource} y recuerda el arreglo para borrarlo después. */
  static final class WipingPin implements PasswordInputCallback {

    private final PinSource source;
    private char[] handedOut;

    WipingPin(PinSource source) {
      this.source = Objects.requireNonNull(source, "source");
    }

    @Override
    public synchronized char[] getPassword() {
      wipe();
      handedOut = source.readPin();
      return handedOut;
    }

    /** Llena de ceros el último PIN entregado, si queda alguno. */
    synchronized void wipe() {
      if (handedOut != null) {
        Arrays.fill(handedOut, '\0');
        handedOut = null;
      }
    }
  }
}
