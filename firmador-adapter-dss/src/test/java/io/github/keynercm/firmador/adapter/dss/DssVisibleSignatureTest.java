package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.dss.testing.TestDocuments;
import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampPlacement;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;
import org.junit.jupiter.api.Test;

/** Firma visible: el sello dibujado queda como apariencia del campo, en la posición pedida. */
class DssVisibleSignatureTest {

  private static final PdfDocument UNSIGNED = TestDocuments.blankPdf("visible.pdf");

  private static byte[] stampPng() throws IOException {
    BufferedImage image = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(new Color(0x2E75B6));
    graphics.fillRect(0, 0, 400, 200);
    graphics.dispose();
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    }
  }

  private static PdfDocument signVisible(TestPki pki, StampPlacement placement) throws IOException {
    RenderedStamp stamp = new RenderedStamp(stampPng(), placement, placement.width() / 2);
    return new DssPadesSigner(pki.trustServices())
        .sign(
            SignatureRequest.of(UNSIGNED, pki.signingKey()),
            Optional.of(stamp),
            pki.token(),
            SignatureLevel.B_LTA);
  }

  @Test
  void placesTheStampWhereRequestedAndStillValidatesAtLta() throws IOException {
    TestPki pki = TestPki.create();
    StampPlacement placement = new StampPlacement(1, 300, 600, 180);

    PdfDocument signed = signVisible(pki, placement);

    SignatureCheck check =
        new DssSignatureValidator(pki.trustServices()).validate(signed).signatures().getFirst();
    assertThat(check.indication()).isEqualTo(Indication.TOTAL_PASSED);
    assertThat(check.level()).contains(SignatureLevel.B_LTA);

    try (PDDocument pdf = Loader.loadPDF(signed.content())) {
      // En LTA hay dos campos: la firma (visible) y el sello de tiempo del documento (invisible).
      List<PDAnnotationWidget> visible =
          pdf.getSignatureFields().stream()
              .map(PDSignatureField::getWidgets)
              .flatMap(List::stream)
              .filter(widget -> widget.getRectangle().getWidth() > 0)
              .toList();
      assertThat(pdf.getSignatureFields()).hasSize(2);
      assertThat(visible).hasSize(1);
      PDAnnotationWidget widget = visible.getFirst();
      assertThat(widget.getAppearance()).isNotNull();
      PDRectangle rectangle = widget.getRectangle();
      // Origen arriba a la izquierda en el dominio; abajo a la izquierda en PDF (página de 792 pt).
      assertThat(rectangle.getLowerLeftX())
          .isCloseTo(300f, org.assertj.core.data.Offset.offset(0.5f));
      assertThat(rectangle.getUpperRightY())
          .isCloseTo(792f - 600f, org.assertj.core.data.Offset.offset(0.5f));
      assertThat(rectangle.getWidth()).isCloseTo(180f, org.assertj.core.data.Offset.offset(0.5f));
      assertThat(rectangle.getHeight()).isCloseTo(90f, org.assertj.core.data.Offset.offset(0.5f));
      assertThat(pdf.getPage(0).getAnnotations()).contains(widget);
    }
  }

  @Test
  void refusesAPageThatDoesNotExist() {
    TestPki pki = TestPki.create();

    assertThatThrownBy(() -> signVisible(pki, new StampPlacement(5, 10, 10, 100)))
        .isInstanceOf(SigningException.class);
  }
}
