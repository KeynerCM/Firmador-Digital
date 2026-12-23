package io.github.keynercm.firmador.domain;

import java.util.List;

/**
 * Puerto hacia un dispositivo que guarda llaves de firma (tarjeta, token o almacén del sistema).
 *
 * <p>La implementación decide cómo se pide el PIN; el dominio nunca lo recibe.
 */
public interface SignatureToken extends AutoCloseable {

  /**
   * Lista las llaves disponibles en el dispositivo.
   *
   * @return llaves encontradas; vacía si no hay ninguna
   * @throws SigningException si no se puede acceder al dispositivo
   */
  List<SigningKey> signingKeys();

  /**
   * Firma datos con la llave indicada. El dispositivo calcula el resumen y aplica la llave privada.
   *
   * @param key llave con la que se firma; debe provenir de {@link #signingKeys()}
   * @param dataToSign datos a firmar (atributos firmados de la firma CMS)
   * @param digestAlgorithm algoritmo de resumen
   * @return valor de la firma
   * @throws SigningException si la firma falla, por ejemplo por PIN incorrecto o tarjeta retirada
   */
  byte[] sign(SigningKey key, byte[] dataToSign, DigestAlgorithm digestAlgorithm);

  /**
   * Indica si el dispositivo puede quedar abierto entre leer las llaves y firmar, para no volver a
   * leerlas antes de cada firma. Solo cuando conservarlo abierto no cambia cuándo se pide el PIN:
   * en el almacén de Windows lo decide el sistema, igual que si se abriera de nuevo. Una sesión
   * PKCS#11 iniciada, en cambio, firmaría sin volver a pedirlo, así que no se conserva.
   *
   * @return si se puede conservar abierto; por omisión, no
   */
  default boolean reusable() {
    return false;
  }

  /** Libera el dispositivo. */
  @Override
  void close();
}
