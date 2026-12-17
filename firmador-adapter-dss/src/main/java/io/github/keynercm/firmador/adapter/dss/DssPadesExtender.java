package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.pades.PAdESSignatureParameters;
import eu.europa.esig.dss.pades.signature.PAdESService;
import eu.europa.esig.dss.spi.DSSUtils;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureExtender;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SigningException;
import java.util.Locale;
import java.util.Objects;

/**
 * Amplía firmas PAdES existentes con EU DSS (RF-09): agrega, según haga falta, el sello de tiempo
 * de la firma, los datos de validación (certificados, OCSP y CRL) y el sello de tiempo de documento
 * que da validez a largo plazo.
 */
public final class DssPadesExtender implements SignatureExtender {

  private final DssTrustServices services;

  /**
   * Crea el ampliador.
   *
   * @param services anclas de confianza, TSA y fuentes de revocación
   */
  public DssPadesExtender(DssTrustServices services) {
    this.services = Objects.requireNonNull(services, "services");
  }

  @Override
  public PdfDocument extend(PdfDocument document, SignatureLevel level) {
    Objects.requireNonNull(document, "document");
    Objects.requireNonNull(level, "level");
    if (!level.hasTrustedTime()) {
      throw new IllegalArgumentException("Solo se puede ampliar a B-T o a un nivel superior");
    }
    if (services.timestampSource().isEmpty()) {
      throw new SigningException(tr("No hay una autoridad de sellado de tiempo configurada."));
    }
    PAdESSignatureParameters parameters = new PAdESSignatureParameters();
    parameters.setSignatureLevel(LevelMapping.toDss(level));
    try (PdfObjFactories.Session session = PdfObjFactories.open()) {
      PAdESService service = new PAdESService(CertificateVerifiers.forSigning(services));
      service.setPdfObjFactory(session.factory());
      services.timestampSource().ifPresent(service::setTspSource);
      DSSDocument extended =
          service.extendDocument(new InMemoryDocument(document.content()), parameters);
      return PdfDocument.of(document.name(), DSSUtils.toByteArray(extended));
    } catch (RuntimeException e) {
      throw new SigningException(describe(e), e);
    }
  }

  /**
   * Explica el error sin el texto técnico de DSS, que puede traer rutas, direcciones o datos de
   * certificados (amenaza T12); la causa queda adjunta y se ve con {@code --depurar}.
   */
  private static String describe(RuntimeException e) {
    String lower = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
    // «revoked» va antes que «revocation»: un certificado revocado no es un problema de conexión.
    if (lower.contains("revoked")) {
      return tr("Algún certificado de las firmas está revocado; no se puede ampliar.");
    }
    if (lower.contains("timestamp") || lower.contains("tsp")) {
      return tr(
          "No se pudo obtener el sello de tiempo de la TSA configurada (la TSA SINPE, salvo que"
              + " la haya cambiado en Ajustes). Verifique la conexión a internet e intente de"
              + " nuevo.");
    }
    if (lower.contains("revocation") || lower.contains("ocsp") || lower.contains("crl")) {
      return tr(
          "No se pudieron obtener los datos de revocación (OCSP/CRL) de algún certificado."
              + " Verifique la conexión a internet.");
    }
    return tr("No se pudieron ampliar las firmas del documento.");
  }
}
