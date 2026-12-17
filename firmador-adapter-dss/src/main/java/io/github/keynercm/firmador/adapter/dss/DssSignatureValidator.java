package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.pades.validation.PDFDocumentValidator;
import eu.europa.esig.dss.pdf.PdfMemoryUsageSetting;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;

/** Valida las firmas PAdES de un PDF con EU DSS y los servicios de confianza indicados. */
public final class DssSignatureValidator implements SignatureValidator {

  /**
   * Páginas que DSS compara a ojo por omisión entre la revisión firmada y el documento final; en
   * documentos más largos se salta la comparación.
   */
  static final int DSS_VISUAL_COMPARISON_PAGES = 10;

  /**
   * Páginas que se comparan como máximo (unos 60 segundos). Más allá, o si el documento declara un
   * número de páginas que no se puede creer, la comparación no se hace y se advierte.
   */
  static final int MAX_VISUAL_COMPARISON_PAGES = 1_000;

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
   * firma tiene campos llenados después sin diferencia visual y el documento es más largo, se
   * valida otra vez comparando todas las páginas. Ni los documentos sin cambios ni los cofirmados
   * pagan esa segunda pasada, que en 500 páginas tarda unos 30 segundos.
   */
  @Override
  public ValidationReport validate(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    try {
      // Una sola copia de los bytes: con un documento de 100 MiB, cada copia cuenta.
      byte[] bytes = document.content();
      boolean trailingData = TrailingData.present(bytes);
      DSSDocument content = new InMemoryDocument(bytes);
      ValidationReport report = validate(content, OptionalInt.empty(), trailingData);
      if (needsFullVisualComparison(report)) {
        int pages = pageCount(content);
        if (pages > MAX_VISUAL_COMPARISON_PAGES) {
          report = notVisuallyCompared(report);
        } else if (pages > DSS_VISUAL_COMPARISON_PAGES) {
          report = validate(content, OptionalInt.of(pages), trailingData);
        }
      }
      if (!report.signatures().isEmpty()) {
        switch (VisibleDocumentTimestamps.check(bytes)) {
          case VISIBLE ->
              report = withChange(report, LaterChange.VISIBLE_DOCUMENT_TIMESTAMP, changes -> true);
          case INCOMPLETE ->
              report = withChange(report, LaterChange.NOT_FULLY_INSPECTED, changes -> true);
          case NONE -> {}
        }
      }
      return report;
    } catch (SigningException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new SigningException(tr("No se pudo validar el documento."), e);
    }
  }

  private ValidationReport validate(
      DSSDocument content, OptionalInt visualComparisonPages, boolean trailingData) {
    try (PdfObjFactories.Session session = PdfObjFactories.open(visualComparisonPages)) {
      PDFDocumentValidator validator = new PDFDocumentValidator(content);
      validator.setCertificateVerifier(CertificateVerifiers.forValidation(services));
      validator.setPdfObjFactory(session.factory());
      Reports reports = validator.validateDocument();
      return toReport(reports.getSimpleReport(), reports.getDiagnosticData(), trailingData);
    }
  }

  /**
   * Alguna firma tiene campos llenados después, sin que DSS haya visto diferencias. Cofirmar no
   * cuenta: DSS deja fuera de la comparación las anotaciones nuevas, como el sello de otra firma,
   * así que compararlo todo no aportaría nada.
   */
  static boolean needsFullVisualComparison(ValidationReport report) {
    return report.signatures().stream()
        .map(SignatureCheck::details)
        .flatMap(Optional::stream)
        .map(SignatureDetails::laterChanges)
        .anyMatch(changes ->
            changes.contains(LaterChange.FORM_FILL)
                && !changes.contains(LaterChange.VISUAL_DIFFERENCE));
  }

  /**
   * Agrega {@link LaterChange#NOT_VISUALLY_COMPARED} a las firmas con campos llenados después que
   * no se pudieron comparar a ojo.
   */
  static ValidationReport notVisuallyCompared(ValidationReport report) {
    return withChange(
        report,
        LaterChange.NOT_VISUALLY_COMPARED,
        changes ->
            changes.contains(LaterChange.FORM_FILL)
                && !changes.contains(LaterChange.VISUAL_DIFFERENCE));
  }

  /** Agrega un cambio posterior a las firmas con detalle cuyos cambios cumplen la condición. */
  static ValidationReport withChange(
      ValidationReport report, LaterChange change, Predicate<Set<LaterChange>> applies) {
    return new ValidationReport(
        report.signatures().stream()
            .map(check -> {
              Optional<SignatureDetails> details = check.details();
              if (details.isEmpty() || !applies.test(details.get().laterChanges())) {
                return check;
              }
              SignatureDetails current = details.get();
              EnumSet<LaterChange> changes = EnumSet.noneOf(LaterChange.class);
              changes.addAll(current.laterChanges());
              changes.add(change);
              SignatureDetails marked =
                  new SignatureDetails(
                      current.certificateChain(),
                      current.chainTrusted(),
                      current.signatureIntact(),
                      current.signedDataIntact(),
                      current.revocation(),
                      current.timestamps(),
                      changes,
                      current.errors(),
                      current.warnings());
              return new SignatureCheck(
                  check.id(),
                  check.signerName(),
                  check.indication(),
                  check.subIndication(),
                  check.level(),
                  check.signingTime(),
                  Optional.of(marked));
            })
            .toList());
  }

  private static int pageCount(DSSDocument content) {
    // En archivos temporales, como el resto de la validación: el documento ya está en memoria una
    // vez y puede pesar 100 MiB.
    try (PdfBoxDocumentReader reader =
        new PdfBoxDocumentReader(content, null, PdfMemoryUsageSetting.fileOnly())) {
      return reader.getNumberOfPages();
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo leer el documento."), e);
    }
  }

  private static ValidationReport toReport(
      SimpleReport report, DiagnosticData diagnostic, boolean trailingData) {
    List<SignatureCheck> checks =
        report.getSignatureIdList().stream()
            .map(id ->
                new SignatureCheck(
                    id,
                    Optional.ofNullable(report.getSignedBy(id))
                        .orElseGet(() -> tr("(desconocido)")),
                    LevelMapping.fromDss(report.getIndication(id)),
                    Optional.ofNullable(report.getSubIndication(id)).map(Enum::name),
                    LevelMapping.fromDss(report.getSignatureFormat(id)),
                    Optional.ofNullable(report.getSigningTime(id)).map(Date::toInstant),
                    Optional.of(SignatureDetailsMapper.map(id, report, diagnostic, trailingData))))
            .toList();
    return new ValidationReport(checks);
  }
}
