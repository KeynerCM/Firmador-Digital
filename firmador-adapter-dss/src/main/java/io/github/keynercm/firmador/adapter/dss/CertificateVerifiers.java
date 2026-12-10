package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.alert.ExceptionOnStatusAlert;
import eu.europa.esig.dss.alert.LogOnStatusAlert;
import eu.europa.esig.dss.spi.validation.CertificateVerifier;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource;
import org.slf4j.event.Level;

/** Construye los verificadores de certificados de DSS a partir de los servicios de confianza. */
final class CertificateVerifiers {

  private CertificateVerifiers() {}

  /**
   * Verificador para firmar: cualquier falta de datos de revocación, certificado revocado, vencido
   * o sello de tiempo inválido detiene la firma (falla segura, ADR 0003).
   */
  static CertificateVerifier forSigning(DssTrustServices services) {
    CommonCertificateVerifier verifier = base(services);
    verifier.setAlertOnMissingRevocationData(new ExceptionOnStatusAlert());
    verifier.setAlertOnRevokedCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnInvalidTimestamp(new ExceptionOnStatusAlert());
    verifier.setAlertOnExpiredCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnNotYetValidCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnNoRevocationAfterBestSignatureTime(new LogOnStatusAlert(Level.WARN));
    return verifier;
  }

  /** Verificador para validar: los problemas se reflejan en el informe, no como excepciones. */
  static CertificateVerifier forValidation(DssTrustServices services) {
    CommonCertificateVerifier verifier = base(services);
    verifier.setAlertOnMissingRevocationData(new LogOnStatusAlert(Level.WARN));
    verifier.setAlertOnRevokedCertificate(new LogOnStatusAlert(Level.WARN));
    verifier.setAlertOnInvalidTimestamp(new LogOnStatusAlert(Level.WARN));
    return verifier;
  }

  private static CommonCertificateVerifier base(DssTrustServices services) {
    CommonTrustedCertificateSource trusted = new CommonTrustedCertificateSource();
    services.trustAnchors().forEach(trusted::addCertificate);

    CommonCertificateVerifier verifier = new CommonCertificateVerifier();
    verifier.setTrustedCertSources(trusted);
    services.aiaSource().ifPresent(verifier::setAIASource);
    services.ocspSource().ifPresent(verifier::setOcspSource);
    services.crlSource().ifPresent(verifier::setCrlSource);
    verifier.setCheckRevocationForUntrustedChains(false);
    return verifier;
  }
}
