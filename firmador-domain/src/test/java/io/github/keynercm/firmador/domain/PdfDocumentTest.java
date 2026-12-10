package io.github.keynercm.firmador.domain;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PdfDocumentTest {

  private static final byte[] PDF = "%PDF-1.7\n%%EOF".getBytes(US_ASCII);

  @Test
  void acceptsContentWithPdfHeaderAndCopiesIt() {
    byte[] input = PDF.clone();
    PdfDocument document = PdfDocument.of("a.pdf", input);

    input[0] = 'X';

    assertThat(document.content()).isEqualTo(PDF);
    assertThat(document.name()).isEqualTo("a.pdf");
    assertThat(document.size()).isEqualTo(PDF.length);
  }

  @Test
  void rejectsContentThatIsNotAPdf() {
    assertThatThrownBy(() -> PdfDocument.of("a.pdf", "hello".getBytes(US_ASCII)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("no es un documento PDF");
    assertThatThrownBy(() -> PdfDocument.of("a.pdf", new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void contentCannotBeModifiedFromOutside() {
    PdfDocument document = PdfDocument.of("a.pdf", PDF);

    document.content()[0] = 'X';

    assertThat(document.content()).isEqualTo(PDF);
  }

  @Test
  void comparesByNameAndContent() {
    PdfDocument document = PdfDocument.of("a.pdf", PDF);

    assertThat(document)
        .isEqualTo(PdfDocument.of("a.pdf", PDF))
        .hasSameHashCodeAs(PdfDocument.of("a.pdf", PDF))
        .isNotEqualTo(PdfDocument.of("b.pdf", PDF));
    assertThat(document.toString()).contains("a.pdf").contains(PDF.length + " bytes");
  }
}
