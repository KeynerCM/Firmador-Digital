package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Invariantes del dominio que pidió la auditoría (v1 §5.1). */
class DomainInvariantsTest {

  private static final StampElement RULE =
      new StampElement.Rule(new StampBox(0, 0, 1, 1), "#000000");

  @Test
  void aStampMeasuresAtLeastOnePointPerSide() {
    assertThatThrownBy(() -> new StampTemplate("Mínima", 0.5, 50, List.of(RULE)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("entre 1 y 600");
    assertThatCode(() -> new StampTemplate("Mínima", 1, 1, List.of(RULE)))
        .doesNotThrowAnyException();
  }

  @Test
  void stampTextCannotHideControlOrDirectionCharacters() {
    StampBox box = new StampBox(0, 0, 100, 20);
    // Los caracteres de dirección se arman al ejecutar: escritos en el código podrían esconderlo.
    String rightToLeftOverride = Character.toString(0x202E);
    String rightToLeftMark = Character.toString(0x200F);
    for (String text :
        new String[] {
          "Firma" + rightToLeftOverride + "odot", "Firma\u0007", "A" + rightToLeftMark + "b"
        }) {
      assertThatThrownBy(() -> new StampElement.Text(box, text, 10, false, "#000000"))
          .as(text)
          .hasMessageContaining("caracteres de control o de dirección");
    }
  }

  @Test
  void aPngNeedsItsFullEightByteSignature() {
    StampBox box = new StampBox(0, 0, 10, 10);

    assertThatThrownBy(() -> new StampElement.Image(box, new byte[] {(byte) 0x89, 'P', 'N', 'G'}))
        .hasMessageContaining("PNG o JPEG");
    assertThatCode(() -> new StampElement.Image(box, StampModelTest.PNG))
        .doesNotThrowAnyException();
  }

  @Test
  void misspelledVariablesAreReportedInsteadOfPrintedAsTheyAre() {
    for (String text : new String[] {"{Nombre}", "{fecha_hora}", "{}", "{cedula2}"}) {
      assertThatThrownBy(() -> StampValues.requireKnownVariables("Firmado por " + text))
          .as(text)
          .hasMessageContaining("Variable desconocida");
    }
    assertThatCode(() -> StampValues.requireKnownVariables("{nombre} · {fecha}"))
        .doesNotThrowAnyException();
  }

  @Test
  void aRelativePositionNeedsAPositiveHeightAndPageCount() {
    StampPlacement placement = new StampPlacement(1, 10, 10, 100);
    PageSize letter = new PageSize(612, 792);

    assertThatThrownBy(() -> RelativeStampPosition.from(placement, letter, Double.NaN, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RelativeStampPosition.from(placement, letter, 40, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aValidationNeedsADocumentNameAndARealSha256() {
    ValidationReport report = new ValidationReport(List.of());
    Instant now = Instant.parse("2026-12-17T12:00:00Z");

    assertThatThrownBy(() -> new DocumentValidation(" ", "0".repeat(64), 1, now, report))
        .hasMessageContaining("nombre");
    assertThatThrownBy(() -> new DocumentValidation("a.pdf", "ABC", 1, now, report))
        .hasMessageContaining("SHA-256");
    assertThatThrownBy(() -> new DocumentValidation("a.pdf", "A".repeat(64), 1, now, report))
        .hasMessageContaining("SHA-256");
    assertThatThrownBy(() ->
            PdfDocument.of(" ", "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
        .hasMessageContaining("nombre");
  }
}
