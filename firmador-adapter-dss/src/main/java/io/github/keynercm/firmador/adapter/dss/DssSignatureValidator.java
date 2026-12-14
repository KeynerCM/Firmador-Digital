package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.pades.validation.PDFDocumentValidator;
import eu.europa.esig.dss.simplereport.SimpleReport;
import eu.europa.esig.dss.validation.reports.Reports;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Valida las firmas PAdES de un PDF con EU DSS y los servicios de confianza indicados. */
public final class DssSignatureValidator implements SignatureValidator {

  private final DssTrustServices services;

  /**
   * Crea el validador.
   *
   * @param services anclas de confianza y fuentes de revocación
   */
  public DssSignatureValidator(DssTrustServices services) {
    this.services = Objects.requireNonNull(services, "services");
  }

  @Override
  public ValidationReport validate(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    try {
      PDFDocumentValidator validator =
          new PDFDocumentValidator(new InMemoryDocument(document.content()));
      validator.setCertificateVerifier(CertificateVerifiers.forValidation(services));
      Reports reports = validator.validateDocument();
      return toReport(
          reports.getSimpleReport(),
          reports.getDiagnosticData(),
          TrailingData.present(document.content()));
    } catch (SigningException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new SigningException("No se pudo validar el documento: " + e.getMessage(), e);
    }
  }

  private static ValidationReport toReport(
      SimpleReport report, DiagnosticData diagnostic, boolean trailingData) {
    List<SignatureCheck> checks =
        report.getSignatureIdList().stream()
            .map(id ->
                new SignatureCheck(
                    id,
                    Optional.ofNullable(report.getSignedBy(id)).orElse("(desconocido)"),
                    LevelMapping.fromDss(report.getIndication(id)),
                    Optional.ofNullable(report.getSubIndication(id)).map(Enum::name),
                    LevelMapping.fromDss(report.getSignatureFormat(id)),
                    Optional.ofNullable(report.getSigningTime(id)).map(Date::toInstant),
                    Optional.of(SignatureDetailsMapper.map(id, report, diagnostic, trailingData))))
            .toList();
    return new ValidationReport(checks);
  }
}
