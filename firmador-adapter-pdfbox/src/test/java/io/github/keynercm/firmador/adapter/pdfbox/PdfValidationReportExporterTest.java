package io.github.keynercm.firmador.adapter.pdfbox;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class PdfValidationReportExporterTest {

  private static final Instant SIGNED = Instant.parse("2026-12-10T20:15:30Z");
  private static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");
  private static final PdfValidationReportExporter EXPORTER =
      new PdfValidationReportExporter(COSTA_RICA, "Firmador Digital 0.5.0");

  static SignatureCheck validSignature(String name) {
    SignatureDetails details =
        new SignatureDetails(
            List.of(
                new CertificateInfo(
                    name,
                    Optional.of("CPF-01-0000-0000"),
                    "CA SINPE - PERSONA FISICA v2",
                    "0a1b2c",
                    SIGNED.minusSeconds(86_400 * 300L),
                    SIGNED.plusSeconds(86_400 * 300L))),
            true,
            true,
            true,
            new RevocationInfo(
                RevocationInfo.Status.GOOD,
                Optional.of("OCSP"),
                Optional.of(SIGNED),
                Optional.empty()),
            List.of(
                new TimestampInfo(TimestampInfo.Kind.SIGNATURE, SIGNED, "TSA SINPE v3", true),
                new TimestampInfo(
                    TimestampInfo.Kind.DOCUMENT, SIGNED.plusSeconds(4), "TSA SINPE v3", true)),
            Set.of(),
            List.of(),
            List.of());
    return new SignatureCheck(
        "S-1",
        name,
        Indication.TOTAL_PASSED,
        Optional.empty(),
        Optional.of(SignatureLevel.B_LTA),
        Optional.of(SIGNED),
        Optional.of(details));
  }

  static SignatureCheck basicSignature() {
    SignatureDetails details =
        new SignatureDetails(
            List.of(),
            true,
            true,
            false,
            RevocationInfo.unknown(),
            List.of(),
            Set.of(LaterChange.UNDEFINED),
            List.of("The signature is not intact!\u0007"),
            List.of("The signing time is not certified."));
    return new SignatureCheck(
        "S-2",
        "OTRA PERSONA",
        Indication.TOTAL_FAILED,
        Optional.of("HASH_FAILURE"),
        Optional.of(SignatureLevel.B_B),
        Optional.empty(),
        Optional.of(details));
  }

  private static String text(byte[] pdf) throws IOException {
    try (PDDocument document = Loader.loadPDF(pdf)) {
      return new PDFTextStripper().getText(document);
    }
  }

  @Test
  void describesTheDocumentAndEachSignatureInSpanish() throws IOException {
    DocumentValidation validation =
        new DocumentValidation(
            "contrato.pdf",
            "ab".repeat(32),
            12_345,
            SIGNED,
            new ValidationReport(List.of(validSignature("MARÍA PÉREZ"), basicSignature())));

    String text = text(EXPORTER.export(validation));

    assertThat(text)
        .contains("Informe de validación de firmas")
        .contains("contrato.pdf")
        .contains("ab".repeat(32))
        .contains("12 345 bytes")
        .contains("1 de 2 firmas son válidas a largo plazo.")
        .contains("Firma 1 de 2 · Firma válida a largo plazo")
        .contains("MARÍA PÉREZ")
        .contains("CPF-01-0000-0000")
        .contains("PAdES-BASELINE-LTA")
        .contains("10/12/2026 14:15:30 (UTC-06:00)")
        .contains("Vigente, no revocado · según OCSP")
        .contains("Sello de tiempo de documento")
        .contains("Ninguno: el documento no cambió después de esta firma")
        .contains("Firma 2 de 2 · Firma inválida")
        .contains("TOTAL_FAILED / HASH_FAILURE")
        .contains("Sin sello de tiempo")
        .contains("El contenido firmado fue alterado o no se encontró")
        .contains("Hay cambios no clasificados")
        .contains("Atención")
        .contains("The signature is not intact!")
        .contains("Página 1 de");
  }

  @Test
  void manySignaturesFlowOverSeveralPagesWithNumberedFooters() throws IOException {
    DocumentValidation validation =
        new DocumentValidation(
            "largo.pdf",
            "00".repeat(32),
            1,
            SIGNED,
            new ValidationReport(Collections.nCopies(12, validSignature("PERSONA"))));

    byte[] pdf = EXPORTER.export(validation);

    try (PDDocument document = Loader.loadPDF(pdf)) {
      int pages = document.getNumberOfPages();
      assertThat(pages).isGreaterThan(2);
      assertThat(new PDFTextStripper().getText(document))
          .contains("Página " + pages + " de " + pages);
      assertThat(document.getDocumentInformation().getTitle())
          .isEqualTo("Informe de validación: largo.pdf");
    }
  }

  @Test
  void documentWithoutSignaturesSaysSo() throws IOException {
    DocumentValidation validation =
        new DocumentValidation(
            "vacio.pdf", "00".repeat(32), 1, SIGNED, new ValidationReport(List.of()));

    assertThat(text(EXPORTER.export(validation))).contains("El documento no tiene firmas.");
  }

  @Test
  void hostileTextsAreCleanedAndShortened() throws IOException {
    String hostile = "A\u0000B\nC" + "x".repeat(1000) + "😀";
    SignatureCheck check =
        new SignatureCheck(
            "S-3",
            hostile,
            Indication.INDETERMINATE,
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    String text =
        text(
            EXPORTER.export(
                new DocumentValidation(
                    hostile, "00".repeat(32), 1, SIGNED, new ValidationReport(List.of(check)))));

    assertThat(PdfValidationReportExporter.clean(hostile)).startsWith("A B C").hasSize(301);
    assertThat(text).contains("No corresponde a un nivel PAdES Baseline");
    assertThat(EXPORTER.format()).isEqualTo(ReportFormat.PDF);
  }

  @Test
  @Timeout(10)
  void aHugeDocumentNameIsShortenedAndDoesNotStallTheReport() throws IOException {
    // Auditoría v2 (V2-A1): el nombre llegaba sin recortar al ajuste de líneas, que era cúbico.
    String name = "x".repeat(200_000) + ".pdf";

    String text =
        text(
            EXPORTER.export(
                new DocumentValidation(
                    name,
                    "00".repeat(32),
                    1,
                    SIGNED,
                    new ValidationReport(List.of(validSignature("ANA PÉREZ"))))));

    assertThat(text).contains("…").doesNotContain("x".repeat(400));
  }

  @Test
  void aLongTimestampAuthorityNameNeverHidesThatTheTimestampIsNotValid() throws IOException {
    // SEC-A9: el nombre se recortaba junto con lo que venía detrás.
    String longName = "TSA " + "x".repeat(290);
    SignatureCheck base = validSignature("ANA PÉREZ");
    SignatureDetails details = base.details().orElseThrow();
    SignatureDetails withInvalidTimestamp =
        new SignatureDetails(
            details.certificateChain(),
            details.chainTrusted(),
            details.signatureIntact(),
            details.signedDataIntact(),
            details.revocation(),
            List.of(new TimestampInfo(TimestampInfo.Kind.SIGNATURE, SIGNED, longName, false)),
            details.laterChanges(),
            details.errors(),
            details.warnings());
    SignatureCheck check =
        new SignatureCheck(
            base.id(),
            base.signerName(),
            base.indication(),
            base.subIndication(),
            base.level(),
            base.signingTime(),
            Optional.of(withInvalidTimestamp));

    String text =
        text(
            EXPORTER.export(
                new DocumentValidation(
                    "a.pdf", "00".repeat(32), 1, SIGNED, new ValidationReport(List.of(check)))));

    assertThat(text.replaceAll("\\s+", " ")).contains("no válido");
  }

  @Test
  void textDirectionCharactersCannotDisguiseANameInTheReport() {
    assertThat(PdfValidationReportExporter.visibleText("ANA\u202Efdp.exe"))
        .isEqualTo("ANA fdp.exe");
    assertThat(PdfValidationReportExporter.clean("a\u2066b\u2028c")).isEqualTo("a b c");
  }
}
