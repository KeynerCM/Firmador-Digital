package io.github.keynercm.firmador.adapter.token;

/**
 * Fuente del PIN para tokens PKCS#11.
 *
 * <p>Cada llamada debe devolver un arreglo nuevo, que pasa a ser del token: se entrega a DSS y al
 * proveedor SunPKCS11 para abrir la sesión con la tarjeta y, apenas termina, el token lo llena de
 * ceros (modelo de amenazas, T4). La aplicación no lo guarda ni lo registra.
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
