package io.github.keynercm.firmador.adapter.token;

/**
 * Fuente del PIN para tokens PKCS#11.
 *
 * <p>Cada llamada debe devolver un arreglo nuevo. El arreglo se entrega a DSS y al proveedor
 * SunPKCS11, que lo usan para abrir la sesión con la tarjeta; la aplicación no lo guarda ni lo
 * registra. Borrarlo de memoria al terminar está pendiente de revisión (modelo de amenazas, T4).
 */
@FunctionalInterface
public interface PinSource {

  /**
   * Pide el PIN al usuario.
   *
   * @return el PIN
   */
  char[] readPin();
}
