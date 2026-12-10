package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.enumerations.EncryptionAlgorithm;
import eu.europa.esig.dss.enumerations.SignatureAlgorithm;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.model.SignatureValue;
import eu.europa.esig.dss.model.ToBeSigned;
import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.pades.PAdESSignatureParameters;
import eu.europa.esig.dss.pades.signature.PAdESService;
import eu.europa.esig.dss.service.http.commons.TimestampDataLoader;
import eu.europa.esig.dss.service.tsp.OnlineTSPSource;
import eu.europa.esig.dss.spi.DSSUtils;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import java.util.List;
import java.util.Objects;

/**
 * Firma PDF en formato PAdES Baseline con EU DSS.
 *
 * <p>El flujo es el de firma con un dispositivo externo: DSS calcula los datos a firmar, el {@link
 * SignatureToken} los firma con la llave de la tarjeta y DSS incrusta el valor de la firma, el
 * sello de tiempo y, según el nivel, los datos de validación y el sello de tiempo de documento.
 */
public final class DssPadesSigner implements PdfSigner {

  /** Espacio reservado para la firma CMS (incluye el sello de tiempo y la cadena). */
  static final int SIGNATURE_CONTENT_SIZE = 32_768;

  private static final DigestAlgorithm DIGEST = DigestAlgorithm.DEFAULT;

  private final DssSettings settings;

  /**
   * Crea el firmador.
   *
   * @param settings TSA y tiempos de espera
   */
  public DssPadesSigner(DssSettings settings) {
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  @Override
  public PdfDocument sign(SignatureRequest request, SignatureToken token, SignatureLevel level) {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(level, "level");
    if (level.hasTrustedTime() && settings.timestampAuthority().isEmpty()) {
      throw new SigningException("No hay una autoridad de sellado de tiempo configurada.");
    }

    PAdESService service = createService();
    PAdESSignatureParameters parameters = parameters(request, level);
    DSSDocument document = new InMemoryDocument(request.document().content());

    try {
      ToBeSigned dataToSign = service.getDataToSign(document, parameters);
      byte[] value = token.sign(request.key(), dataToSign.getBytes(), DIGEST);
      SignatureValue signatureValue =
          new SignatureValue(signatureAlgorithm(parameters.getSigningCertificate()), value);
      DSSDocument signed = service.signDocument(document, parameters, signatureValue);
      return PdfDocument.of(request.document().name(), DSSUtils.toByteArray(signed));
    } catch (SigningException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new SigningException(describe(e), e);
    }
  }

  private PAdESService createService() {
    PAdESService service = new PAdESService(CertificateVerifiers.forSigning(settings));
    settings
        .timestampAuthority()
        .ifPresent(uri -> {
          TimestampDataLoader loader = new TimestampDataLoader();
          CertificateVerifiers.configureTimeouts(
              loader, Math.toIntExact(settings.networkTimeout().toMillis()));
          service.setTspSource(new OnlineTSPSource(uri.toString(), loader));
        });
    return service;
  }

  private static PAdESSignatureParameters parameters(
      SignatureRequest request, SignatureLevel level) {
    SigningKey key = request.key();
    List<CertificateToken> chain =
        key.certificateChain().stream().map(DssPadesSigner::toToken).toList();

    PAdESSignatureParameters parameters = new PAdESSignatureParameters();
    parameters.setSignatureLevel(LevelMapping.toDss(level));
    parameters.setDigestAlgorithm(eu.europa.esig.dss.enumerations.DigestAlgorithm.SHA256);
    parameters.setSigningCertificate(chain.getFirst());
    parameters.setCertificateChain(chain);
    parameters.setContentSize(SIGNATURE_CONTENT_SIZE);
    request.reason().ifPresent(parameters::setReason);
    request.location().ifPresent(parameters::setLocation);
    return parameters;
  }

  private static CertificateToken toToken(EncodedCertificate certificate) {
    return DSSUtils.loadCertificate(certificate.der());
  }

  private static SignatureAlgorithm signatureAlgorithm(CertificateToken certificate) {
    EncryptionAlgorithm encryption = EncryptionAlgorithm.forKey(certificate.getPublicKey());
    return SignatureAlgorithm.getAlgorithm(
        encryption, eu.europa.esig.dss.enumerations.DigestAlgorithm.SHA256);
  }

  private static String describe(RuntimeException e) {
    String detail = String.valueOf(e.getMessage());
    String lower = detail.toLowerCase(java.util.Locale.ROOT);
    if (lower.contains("timestamp") || lower.contains("tsp")) {
      return "No se pudo obtener el sello de tiempo de la TSA SINPE. Verifique la conexión a"
          + " internet e intente de nuevo. Detalle: "
          + detail;
    }
    if (lower.contains("revocation") || lower.contains("ocsp") || lower.contains("crl")) {
      return "No se pudo verificar el estado de revocación del certificado (OCSP/CRL). Verifique"
          + " la conexión a internet. Detalle: "
          + detail;
    }
    return "No se pudo firmar el documento. Detalle: " + detail;
  }
}
