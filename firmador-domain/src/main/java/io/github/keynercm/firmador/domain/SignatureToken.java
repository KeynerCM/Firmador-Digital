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

  /** Libera el dispositivo. */
  @Override
  void close();
}
