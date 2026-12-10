package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.alert.ExceptionOnStatusAlert;
import eu.europa.esig.dss.alert.LogOnStatusAlert;
import eu.europa.esig.dss.service.crl.OnlineCRLSource;
import eu.europa.esig.dss.service.http.commons.CommonsDataLoader;
import eu.europa.esig.dss.service.http.commons.OCSPDataLoader;
import eu.europa.esig.dss.service.ocsp.OnlineOCSPSource;
import eu.europa.esig.dss.spi.validation.CertificateVerifier;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource;
import eu.europa.esig.dss.spi.x509.aia.DefaultAIASource;
import org.slf4j.event.Level;

/** Construye los verificadores de certificados de DSS con la raíz de Costa Rica. */
final class CertificateVerifiers {

  private CertificateVerifiers() {}

  /**
   * Verificador para firmar: cualquier falta de datos de revocación, certificado revocado o sello
   * de tiempo inválido detiene la firma (falla segura, ADR 0003).
   */
  static CertificateVerifier forSigning(DssSettings settings) {
    CommonCertificateVerifier verifier = base(settings);
    verifier.setAlertOnMissingRevocationData(new ExceptionOnStatusAlert());
    verifier.setAlertOnRevokedCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnInvalidTimestamp(new ExceptionOnStatusAlert());
    verifier.setAlertOnExpiredCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnNotYetValidCertificate(new ExceptionOnStatusAlert());
    verifier.setAlertOnNoRevocationAfterBestSignatureTime(new LogOnStatusAlert(Level.WARN));
    return verifier;
  }

  /** Verificador para validar: los problemas se reflejan en el informe, no como excepciones. */
  static CertificateVerifier forValidation(DssSettings settings) {
    CommonCertificateVerifier verifier = base(settings);
    verifier.setAlertOnMissingRevocationData(new LogOnStatusAlert(Level.WARN));
    verifier.setAlertOnRevokedCertificate(new LogOnStatusAlert(Level.WARN));
    verifier.setAlertOnInvalidTimestamp(new LogOnStatusAlert(Level.WARN));
    return verifier;
  }

  private static CommonCertificateVerifier base(DssSettings settings) {
    int timeoutMillis = Math.toIntExact(settings.networkTimeout().toMillis());

    CommonsDataLoader dataLoader = new CommonsDataLoader();
    configureTimeouts(dataLoader, timeoutMillis);
    OCSPDataLoader ocspDataLoader = new OCSPDataLoader();
    configureTimeouts(ocspDataLoader, timeoutMillis);

    CommonTrustedCertificateSource trusted = new CommonTrustedCertificateSource();
    trusted.addCertificate(TrustAnchors.nationalRoot());

    CommonCertificateVerifier verifier = new CommonCertificateVerifier();
    verifier.setTrustedCertSources(trusted);
    verifier.setAIASource(new DefaultAIASource(dataLoader));
    verifier.setOcspSource(new OnlineOCSPSource(ocspDataLoader));
    verifier.setCrlSource(new OnlineCRLSource(dataLoader));
    verifier.setCheckRevocationForUntrustedChains(false);
    return verifier;
  }

  static void configureTimeouts(CommonsDataLoader loader, int timeoutMillis) {
    loader.setTimeoutConnection(timeoutMillis);
    loader.setTimeoutConnectionRequest(timeoutMillis);
    loader.setTimeoutResponse(timeoutMillis);
    loader.setTimeoutSocket(timeoutMillis);
  }
}
