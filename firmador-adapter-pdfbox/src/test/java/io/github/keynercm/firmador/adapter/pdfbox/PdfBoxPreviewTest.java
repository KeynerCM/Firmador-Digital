package io.github.keynercm.firmador.adapter.pdfbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PdfBoxPreviewTest {

  private static final PdfBoxPreview PREVIEW = new PdfBoxPreview();
  private static PdfDocument twoPages;

  @BeforeAll
  static void createDocument() throws IOException {
    try (PDDocument document = new PDDocument()) {
      document.addPage(new PDPage(PDRectangle.LETTER));
      PDPage landscape = new PDPage(PDRectangle.A4);
      landscape.setRotation(90);
      document.addPage(landscape);
      twoPages = PdfDocument.of("dos-paginas.pdf", save(document));
    }
  }

  private static byte[] save(PDDocument document) throws IOException {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      document.save(out);
      return out.toByteArray();
    }
  }

  @Test
  void reportsVisiblePageSizesIncludingRotation() {
    assertThat(PREVIEW.pageSizes(twoPages))
        .containsExactly(
            new PageSize(PDRectangle.LETTER.getWidth(), PDRectangle.LETTER.getHeight()),
            new PageSize(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
  }

  @Test
  void rejectsAPageWithoutAreaWithAMessage() throws IOException {
    // Hallazgo del fuzzing: un recuadro sin superficie dejaba escapar IllegalArgumentException.
    PdfDocument flat;
    try (PDDocument document = new PDDocument()) {
      document.addPage(new PDPage(PDRectangle.LETTER));
      document.addPage(new PDPage(new PDRectangle(0, 0, 612, 0)));
      flat = PdfDocument.of("sin-alto.pdf", save(document));
    }

    assertThatThrownBy(() -> PREVIEW.pageSizes(flat))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("La página 2 del documento no tiene un tamaño válido");
    assertThatThrownBy(() -> PREVIEW.renderPage(flat, 2, 1.0))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("página 2");
    assertThat(PREVIEW.renderPage(flat, 1, 0.25).widthPixels()).isPositive();
  }

  @Test
  void rejectsABrokenPageTreeWithAMessage() throws IOException {
    // Hallazgo del fuzzing: el árbol declara una página que no tiene y PDFBox lanzaba
    // IllegalStateException al pedirla.
    PdfDocument broken;
    try (PDDocument document = new PDDocument()) {
      document.addPage(new PDPage(PDRectangle.LETTER));
      COSDictionary pages = document.getDocumentCatalog().getPages().getCOSObject();
      pages.setItem(COSName.KIDS, new COSArray());
      pages.setInt(COSName.COUNT, 1);
      broken = PdfDocument.of("arbol-roto.pdf", save(document));
    }

    assertThatThrownBy(() -> PREVIEW.renderPage(broken, 1, 1.0))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("No se pudo dibujar la página 1");
  }

  @Test
  void aForgedPageCountDoesNotReserveMemoryForMillionsOfPages() throws IOException {
    PdfDocument forged;
    try (PDDocument document = new PDDocument()) {
      document.addPage(new PDPage());
      document.getPages().getCOSObject().setInt(COSName.COUNT, 500_000_000);
      forged = PdfDocument.of("cuenta-falsa.pdf", save(document));
    }

    assertThat(PREVIEW.pageSizes(forged)).hasSize(1);
  }

  @Test
  void countsThePixelsOfEachSideRoundedUpLikeTheRenderer() {
    // Hallazgo del fuzzing: el producto de los puntos es pequeño, la imagen no.
    PageSize sliver = new PageSize(1e9, 0.001);

    assertThat(sliver.width() * sliver.height()).isLessThan(PdfBoxPreview.MAX_PIXELS);
    assertThat(PdfBoxPreview.pixels(sliver, 1.0)).isGreaterThan(PdfBoxPreview.MAX_PIXELS);
    assertThat(PdfBoxPreview.pixels(new PageSize(612, 792), 1.0)).isEqualTo(612.0 * 792);
    assertThat(PdfBoxPreview.pixels(new PageSize(0.2, 0.2), 1.0)).isEqualTo(1.0);
  }

  @Test
  void refusesToDrawASliverPageInsteadOfRunningOutOfMemory() throws IOException {
    PdfDocument sliver;
    try (PDDocument document = new PDDocument()) {
      // 10⁹ × 0,001 puntos: el producto (10⁶) pasaba el límite; la imagen no cabe en memoria.
      document.addPage(new PDPage(new PDRectangle(1e9f, 0.001f)));
      sliver = PdfDocument.of("tira.pdf", save(document));
    }

    assertThatThrownBy(() -> PREVIEW.renderPage(sliver, 1, 0.25))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("demasiado grande");
  }

  @Test
  void rendersAPageAtTheRequestedScale() throws IOException {
    PageImage image = PREVIEW.renderPage(twoPages, 1, 1.0);

    assertThat(image.widthPixels()).isEqualTo(612);
    assertThat(image.heightPixels()).isEqualTo(792);
    assertThat(ImageIO.read(new ByteArrayInputStream(image.png())).getWidth()).isEqualTo(612);
    assertThat(PREVIEW.renderPage(twoPages, 1, 0.5).widthPixels()).isEqualTo(306);
  }

  @Test
  void rejectsPagesThatDoNotExistAndInvalidScales() {
    assertThatThrownBy(() -> PREVIEW.renderPage(twoPages, 3, 1.0))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no existe");
    assertThatThrownBy(() -> PREVIEW.renderPage(twoPages, 1, 4.5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> PREVIEW.renderPage(twoPages, 1, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void explainsThatPasswordProtectedDocumentsCannotBeOpened() throws IOException {
    PdfDocument protectedDocument;
    try (PDDocument document = new PDDocument()) {
      document.addPage(new PDPage());
      StandardProtectionPolicy policy =
          new StandardProtectionPolicy("propietario", "usuario", new AccessPermission());
      policy.setEncryptionKeyLength(256);
      document.protect(policy);
      protectedDocument = PdfDocument.of("protegido.pdf", save(document));
    }

    assertThatThrownBy(() -> PREVIEW.pageSizes(protectedDocument))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("contraseña");
  }

  @Test
  void reportsDamagedDocuments() {
    PdfDocument damaged =
        PdfDocument.of(
            "danado.pdf", "%PDF-1.7\nesto no es un PDF".getBytes(StandardCharsets.US_ASCII));

    assertThatThrownBy(() -> PREVIEW.pageSizes(damaged)).isInstanceOf(SigningException.class);
  }
}
