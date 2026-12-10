package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.domain.SignatureToken;

/** Abre el dispositivo de firma (tarjeta o token). */
@FunctionalInterface
public interface TokenProvider {

  /**
   * Abre el dispositivo; quien lo recibe debe cerrarlo.
   *
   * @return el dispositivo abierto
   */
  SignatureToken open();
}
