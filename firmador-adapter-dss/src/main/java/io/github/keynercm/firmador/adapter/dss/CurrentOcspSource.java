package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.model.x509.revocation.ocsp.OCSP;
import eu.europa.esig.dss.spi.x509.revocation.RevocationSource;
import eu.europa.esig.dss.spi.x509.revocation.RevocationToken;
import java.io.Serial;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;

/**
 * Fuente OCSP que solo entrega respuestas vigentes.
 *
 * <p>Las consultas OCSP van por HTTP y sin <i>nonce</i> (riesgo aceptado: no todos los servidores
 * lo admiten). Sin otra revisión, alguien en la red podría reenviar una respuesta vieja que todavía
 * decía «vigente» de un certificado ya revocado. DSS revisa la firma y el emisor de la respuesta,
 * pero no sus fechas: aquí se exige que la respuesta no venga del futuro y que no haya pasado su
 * {@code nextUpdate}, o, si no lo trae, que sea de las últimas 24 horas. Una respuesta que no
 * cumple se descarta como si no hubiera llegado, y DSS sigue con la CRL; sin datos de revocación,
 * la firma se detiene (falla segura, ADR 0003).
 */
final class CurrentOcspSource implements RevocationSource<OCSP> {

  @Serial private static final long serialVersionUID = 1L;

  /** Diferencia de hora tolerada entre este equipo y el servidor OCSP. */
  static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

  /** Antigüedad máxima de una respuesta que no indica hasta cuándo vale. */
  static final Duration MAX_AGE_WITHOUT_NEXT_UPDATE = Duration.ofHours(24);

  private final RevocationSource<OCSP> delegate;

  /**
   * Envuelve una fuente OCSP.
   *
   * @param delegate fuente que consulta al servidor
   */
  CurrentOcspSource(RevocationSource<OCSP> delegate) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
  }

  @Override
  public RevocationToken<OCSP> getRevocationToken(
      CertificateToken certificate, CertificateToken issuer) {
    RevocationToken<OCSP> token = delegate.getRevocationToken(certificate, issuer);
    if (token == null || isCurrent(token.getThisUpdate(), token.getNextUpdate(), Instant.now())) {
      return token;
    }
    return null;
  }

  /**
   * Si una respuesta vale en este momento.
   *
   * @param thisUpdate desde cuándo vale el estado que informa
   * @param nextUpdate hasta cuándo vale, o {@code null} si no lo indica
   * @param now hora de este equipo
   * @return si está vigente, con la tolerancia de {@link #CLOCK_SKEW}
   */
  static boolean isCurrent(Date thisUpdate, Date nextUpdate, Instant now) {
    if (thisUpdate == null || thisUpdate.toInstant().isAfter(now.plus(CLOCK_SKEW))) {
      return false;
    }
    if (nextUpdate != null) {
      return !now.isAfter(nextUpdate.toInstant().plus(CLOCK_SKEW));
    }
    return !thisUpdate.toInstant().isBefore(now.minus(MAX_AGE_WITHOUT_NEXT_UPDATE));
  }
}
