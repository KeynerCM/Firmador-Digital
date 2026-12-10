package io.github.keynercm.firmador.adapter.token;

/**
 * Fuente del PIN para tokens PKCS#11.
 *
 * <p>Cada llamada debe devolver un arreglo nuevo; el adaptador lo borra después de usarlo. El PIN
 * nunca se guarda ni se registra.
 */
@FunctionalInterface
public interface PinSource {

  /**
   * Pide el PIN al usuario.
   *
   * @return el PIN; el adaptador sobrescribe el arreglo con ceros después de usarlo
   */
  char[] readPin();
}
