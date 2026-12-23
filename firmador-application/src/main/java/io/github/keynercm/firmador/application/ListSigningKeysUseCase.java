package io.github.keynercm.firmador.application;

import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Lista las llaves de un dispositivo que sirven para firmar documentos. */
public final class ListSigningKeysUseCase {

  private final Clock clock;

  /**
   * Crea el caso de uso.
   *
   * @param clock reloj para evaluar la vigencia de los certificados
   */
  public ListSigningKeysUseCase(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * Devuelve las llaves de firma vigentes y con no repudio, las de vencimiento más lejano primero.
   *
   * @param token dispositivo a consultar
   * @return llaves aptas para firmar
   */
  public List<SigningKey> usableKeys(SignatureToken token) {
    Instant now = clock.instant();
    return token.signingKeys().stream()
        .filter(key -> key.isUsableForSigningAt(now))
        .sorted(Comparator.comparing(SigningKey::notAfter).reversed())
        .toList();
  }

  /**
   * Indica si una llave ya leída sigue siendo apta para firmar ahora: vigente y con no repudio.
   *
   * @param key llave leída antes
   * @return si se puede usar
   */
  public boolean isUsable(SigningKey key) {
    return key.isUsableForSigningAt(clock.instant());
  }
}
