package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.pades.validation.PDFDocumentValidator;
import eu.europa.esig.dss.pdf.modifications.DefaultPdfDifferencesFinder;
import eu.europa.esig.dss.pdf.pdfbox.PdfBoxDefaultObjectFactory;
import eu.europa.esig.dss.pdf.pdfbox.PdfBoxDocumentReader;
import eu.europa.esig.dss.simplereport.SimpleReport;
import eu.europa.esig.dss.validation.reports.Reports;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.io.IOException;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/** Valida las firmas PAdES de un PDF con EU DSS y los servicios de confianza indicados. */
public final class DssSignatureValidator implements SignatureValidator {

  /**
   * Páginas que DSS compara a ojo por omisión entre la revisión firmada y el documento final; en
   * documentos más largos se salta la comparación.
   */
  static final int DSS_VISUAL_COMPARISON_PAGES = 10;

  private final DssTrustServices services;

  /**
   * Crea el validador.
   *
   * @param services anclas de confianza y fuentes de revocación
   */
  public DssSignatureValidator(DssTrustServices services) {
    this.services = Objects.requireNonNull(services, "services");
  }

  /**
   * {@inheritDoc}
   *
   * <p>Llenar un formulario después de firmar es un cambio permitido; solo la comparación visual
   * revela si cambió lo que se ve (<em>shadow replace</em>, pdf-insecurity.org). Como DSS no
   * compara a ojo documentos de más de {@value #DSS_VISUAL_COMPARISON_PAGES} páginas, si alguna
   * firma tiene ese tipo de cambio sin diferencia visual y el documento es más largo, se valida
   * otra vez comparando todas las páginas. Los documentos sin cambios de ese tipo no pagan esa
   * segunda pasada.
   */
  @Override
  public ValidationReport validate(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    try {
      DSSDocument content = new InMemoryDocument(document.content());
      boolean trailingData = TrailingData.present(document.content());
      ValidationReport report = validate(content, OptionalInt.empty(), trailingData);
      if (needsFullVisualComparison(report)) {
        int pages = pageCount(content);
        if (pages > DSS_VISUAL_COMPARISON_PAGES) {
          report = validate(content, OptionalInt.of(pages), trailingData);
        }
      }
      return report;
    } catch (SigningException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new SigningException("No se pudo validar el documento: " + e.getMessage(), e);
    }
  }

  private ValidationReport validate(
      DSSDocument content, OptionalInt visualComparisonPages, boolean trailingData) {
    PDFDocumentValidator validator = new PDFDocumentValidator(content);
    validator.setCertificateVerifier(CertificateVerifiers.forValidation(services));
    visualComparisonPages.ifPresent(pages -> {
      DefaultPdfDifferencesFinder differences = new DefaultPdfDifferencesFinder();
      differences.setMaximalPagesAmountForVisualComparison(pages);
      PdfBoxDefaultObjectFactory factory = new PdfBoxDefaultObjectFactory();
      factory.setPdfDifferencesFinder(differences);
      validator.setPdfObjFactory(factory);
    });
    Reports reports = validator.validateDocument();
    return toReport(reports.getSimpleReport(), reports.getDiagnosticData(), trailingData);
  }

  /** Alguna firma tiene firmas o campos llenados después, sin que DSS haya visto diferencias. */
  static boolean needsFullVisualComparison(ValidationReport report) {
    return report.signatures().stream()
        .map(SignatureCheck::details)
        .flatMap(Optional::stream)
        .map(SignatureDetails::laterChanges)
        .anyMatch(changes ->
            changes.contains(LaterChange.SIGNATURES_OR_FORM_FILL)
                && !changes.contains(LaterChange.VISUAL_DIFFERENCE));
  }

  private static int pageCount(DSSDocument content) {
    try (PdfBoxDocumentReader reader = new PdfBoxDocumentReader(content)) {
      return reader.getNumberOfPages();
    } catch (IOException e) {
      throw new SigningException("No se pudo leer el documento: " + e.getMessage(), e);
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
