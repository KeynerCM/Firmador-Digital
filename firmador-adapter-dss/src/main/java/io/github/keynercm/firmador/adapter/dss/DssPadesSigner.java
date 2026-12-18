package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.enumerations.EncryptionAlgorithm;
import eu.europa.esig.dss.enumerations.ImageScaling;
import eu.europa.esig.dss.enumerations.MimeTypeEnum;
import eu.europa.esig.dss.enumerations.SignatureAlgorithm;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.model.SignatureValue;
import eu.europa.esig.dss.model.ToBeSigned;
import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.pades.PAdESSignatureParameters;
import eu.europa.esig.dss.pades.SignatureFieldParameters;
import eu.europa.esig.dss.pades.SignatureImageParameters;
import eu.europa.esig.dss.pades.signature.PAdESService;
import eu.europa.esig.dss.spi.DSSUtils;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampPlacement;
import java.security.PublicKey;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Firma PDF en formato PAdES Baseline con EU DSS.
 *
 * <p>El flujo es el de firma con un dispositivo externo: DSS calcula los datos a firmar, el {@link
 * SignatureToken} los firma con la llave de la tarjeta y DSS incrusta el valor de la firma, el
 * sello de tiempo y, según el nivel, los datos de validación y el sello de tiempo de documento.
 */
public final class DssPadesSigner implements PdfSigner {

  /** Posición de {@code nonRepudiation} en {@code X509Certificate.getKeyUsage()}. */
  private static final int NON_REPUDIATION = 1;

  /** Espacio reservado para la firma CMS (incluye el sello de tiempo y la cadena). */
  static final int SIGNATURE_CONTENT_SIZE = 32_768;

  /** Resumen de la firma: el que firma la tarjeta y el que declara la firma CMS. */
  private static final DigestAlgorithm DIGEST = DigestAlgorithm.DEFAULT;

  /** {@link #DIGEST} con el nombre de DSS, derivado de él para que no se separen. */
  private static final eu.europa.esig.dss.enumerations.DigestAlgorithm DSS_DIGEST =
      eu.europa.esig.dss.enumerations.DigestAlgorithm.forJavaName(DIGEST.javaName());

  private final DssTrustServices services;

  /**
   * Crea el firmador.
   *
   * @param services anclas de confianza, TSA y fuentes de revocación
   */
  public DssPadesSigner(DssTrustServices services) {
    this.services = Objects.requireNonNull(services, "services");
  }

  @Override
  public PdfDocument sign(
      SignatureRequest request,
      Optional<RenderedStamp> appearance,
      SignatureToken token,
      SignatureLevel level) {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(appearance, "appearance");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(level, "level");
    if (level.hasTrustedTime() && services.timestampSource().isEmpty()) {
      throw new SigningException(tr("No hay una autoridad de sellado de tiempo configurada."));
    }

    PAdESSignatureParameters parameters = parameters(request, level);
    requireSigningCertificate(parameters.getSigningCertificate());
    // Antes de usar la tarjeta: con una llave que no se sabe firmar, el PIN no llega a pedirse.
    SignatureAlgorithm algorithm =
        signatureAlgorithm(parameters.getSigningCertificate().getPublicKey());
    appearance.ifPresent(stamp -> parameters.setImageParameters(imageParameters(stamp)));
    DSSDocument document = new InMemoryDocument(request.document().content());

    try (PdfObjFactories.Session session = PdfObjFactories.open()) {
      PAdESService service = createService(session);
      ToBeSigned dataToSign = service.getDataToSign(document, parameters);
      byte[] value = token.sign(request.key(), dataToSign.getBytes(), DIGEST);
      SignatureValue signatureValue = new SignatureValue(algorithm, value);
      DSSDocument signed = service.signDocument(document, parameters, signatureValue);
      return PdfDocument.of(request.document().name(), DSSUtils.toByteArray(signed));
    } catch (SigningException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new SigningException(describe(e), e);
    }
  }

  private PAdESService createService(PdfObjFactories.Session session) {
    PAdESService service = new PAdESService(CertificateVerifiers.forSigning(services));
    service.setPdfObjFactory(session.factory());
    services.timestampSource().ifPresent(service::setTspSource);
    return service;
  }

  private static PAdESSignatureParameters parameters(
      SignatureRequest request, SignatureLevel level) {
    SigningKey key = request.key();
    List<CertificateToken> chain =
        key.certificateChain().stream().map(DssPadesSigner::toToken).toList();

    PAdESSignatureParameters parameters = new PAdESSignatureParameters();
    parameters.setSignatureLevel(LevelMapping.toDss(level));
    parameters.setDigestAlgorithm(DSS_DIGEST);
    parameters.setSigningCertificate(chain.getFirst());
    parameters.setCertificateChain(chain);
    parameters.setContentSize(SIGNATURE_CONTENT_SIZE);
    request.reason().ifPresent(parameters::setReason);
    request.location().ifPresent(parameters::setLocation);
    return parameters;
  }

  /**
   * Apariencia de la firma visible: el sello ya dibujado ocupa todo el campo, cuyo origen está en
   * la esquina superior izquierda de la página, como en {@link StampPlacement}.
   */
  static SignatureImageParameters imageParameters(RenderedStamp stamp) {
    StampPlacement placement = stamp.placement();
    SignatureFieldParameters field = new SignatureFieldParameters();
    field.setPage(placement.page());
    field.setOriginX((float) placement.x());
    field.setOriginY((float) placement.y());
    field.setWidth((float) placement.width());
    field.setHeight((float) stamp.height());

    SignatureImageParameters image = new SignatureImageParameters();
    image.setImage(new InMemoryDocument(stamp.png(), "sello.png", MimeTypeEnum.PNG));
    image.setImageScaling(ImageScaling.STRETCH);
    image.setFieldParameters(field);
    return image;
  }

  /**
   * El certificado tiene que ser de firma (no repudio): el de autenticación de la tarjeta no sirve
   * para firmar documentos. El caso de uso ya lo revisa; aquí se repite para quien use el adaptador
   * directamente (auditoría SEC-M10).
   */
  private static void requireSigningCertificate(CertificateToken certificate) {
    boolean[] keyUsage = certificate.getCertificate().getKeyUsage();
    if (keyUsage == null || keyUsage.length <= NON_REPUDIATION || !keyUsage[NON_REPUDIATION]) {
      throw new SigningException(
          tr(
              "El certificado seleccionado es de autenticación, no de firma. Elija el"
                  + " certificado de firma."));
    }
  }

  private static CertificateToken toToken(EncodedCertificate certificate) {
    return DSSUtils.loadCertificate(certificate.der());
  }

  /**
   * Algoritmo de la firma para la llave del certificado y {@link #DIGEST}.
   *
   * @throws SigningException si la llave es de un tipo que no firma con ese resumen (por ejemplo,
   *     EdDSA, que lleva su propio resumen, o una llave de intercambio como X25519)
   */
  static SignatureAlgorithm signatureAlgorithm(PublicKey key) {
    SignatureAlgorithm algorithm;
    try {
      algorithm = SignatureAlgorithm.getAlgorithm(EncryptionAlgorithm.forKey(key), DSS_DIGEST);
    } catch (IllegalArgumentException e) {
      algorithm = null;
    }
    if (algorithm == null) {
      throw new SigningException(
          tr(
              "La llave del certificado es de un tipo que Firmador no sabe usar para firmar (%s).",
              key.getAlgorithm()));
    }
    return algorithm;
  }

  /**
   * Explica el error sin el texto técnico de DSS, que puede traer rutas, direcciones o datos de
   * certificados (amenaza T12); la causa queda adjunta y se ve con {@code --depurar}.
   */
  private static String describe(RuntimeException e) {
    String lower = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
    // «revoked» va antes que «revocation»: un certificado revocado no es un problema de conexión.
    if (lower.contains("revoked")) {
      return tr("El certificado de firma o uno de su cadena está revocado; no se puede firmar.");
    }
    if (lower.contains("timestamp") || lower.contains("tsp")) {
      return tr(
          "No se pudo obtener el sello de tiempo de la TSA configurada (la TSA SINPE, salvo que"
              + " la haya cambiado en Ajustes). Verifique la conexión a internet e intente de"
              + " nuevo.");
    }
    if (lower.contains("page")) {
      return tr("No se pudo ubicar el sello: revise el número de página y la posición.");
    }
    if (lower.contains("revocation") || lower.contains("ocsp") || lower.contains("crl")) {
      return tr(
          "No se pudo verificar el estado de revocación del certificado (OCSP/CRL). Verifique la"
              + " conexión a internet.");
    }
    return tr("No se pudo firmar el documento.");
  }
}
