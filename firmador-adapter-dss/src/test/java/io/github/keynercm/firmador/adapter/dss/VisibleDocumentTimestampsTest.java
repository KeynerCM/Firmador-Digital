package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;
import org.junit.jupiter.api.Test;

/** Sellos de tiempo de documento que se ven (auditoría SEC-A2). */
class VisibleDocumentTimestampsTest {

  private static byte[] pdfWithSignatureField(
      String type, PDRectangle rectangle, boolean appearance) throws IOException {
    return pdfWithSignatureField(type, rectangle, appearance, true);
  }

  private static byte[] pdfWithSignatureField(
      String type, PDRectangle rectangle, boolean appearance, boolean inForm) throws IOException {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PDPage page = new PDPage();
      document.addPage(page);
      PDAcroForm form = new PDAcroForm(document);
      document.getDocumentCatalog().setAcroForm(form);
      PDSignatureField field = new PDSignatureField(form);
      COSDictionary value = new COSDictionary();
      value.setName(COSName.TYPE, type);
      field.getCOSObject().setItem(COSName.V, value);
      PDAnnotationWidget widget = field.getWidgets().getFirst();
      widget.setRectangle(rectangle);
      widget.setPage(page);
      if (appearance) {
        PDAppearanceDictionary dictionary = new PDAppearanceDictionary();
        dictionary.setNormalAppearance(new PDAppearanceStream(document));
        widget.setAppearance(dictionary);
      }
      page.getAnnotations().add(widget);
      if (inForm) {
        form.setFields(List.of(field));
      }
      document.save(out);
      return out.toByteArray();
    }
  }

  private static VisibleDocumentTimestamps.Result check(byte[] pdf) {
    return VisibleDocumentTimestamps.check(pdf);
  }

  @Test
  void aDocumentTimestampWithAVisibleAppearanceIsDetected() throws IOException {
    assertThat(check(pdfWithSignatureField("DocTimeStamp", new PDRectangle(50, 50, 300, 80), true)))
        .isEqualTo(VisibleDocumentTimestamps.Result.VISIBLE);
  }

  @Test
  void aDocumentTimestampWithAreaButNoAppearanceIsAlsoDetected() throws IOException {
    // Auditoría v2 (V2-A2): un lector puede dibujarle borde y fondo sin /AP.
    assertThat(
            check(pdfWithSignatureField("DocTimeStamp", new PDRectangle(50, 50, 300, 80), false)))
        .isEqualTo(VisibleDocumentTimestamps.Result.VISIBLE);
  }

  @Test
  void aDocumentTimestampOnlyInThePageAnnotationsIsDetected() throws IOException {
    // Auditoría v2 (V2-A2): el widget está en /Annots de la página pero no en el formulario.
    assertThat(
            check(
                pdfWithSignatureField(
                    "DocTimeStamp", new PDRectangle(50, 50, 300, 80), true, false)))
        .isEqualTo(VisibleDocumentTimestamps.Result.VISIBLE);
  }

  @Test
  void anInvertedRectangleStillHasArea() throws IOException {
    PDRectangle inverted =
        new PDRectangle(
            new COSArray(
                List.of(new COSFloat(350), new COSFloat(130), new COSFloat(50), new COSFloat(50))));
    assertThat(check(pdfWithSignatureField("DocTimeStamp", inverted, true)))
        .isEqualTo(VisibleDocumentTimestamps.Result.VISIBLE);
  }

  @Test
  void anInvisibleDocumentTimestampOrAVisibleSignatureIsNormal() throws IOException {
    assertThat(check(pdfWithSignatureField("DocTimeStamp", new PDRectangle(0, 0, 0, 0), true)))
        .isEqualTo(VisibleDocumentTimestamps.Result.NONE);
    assertThat(check(pdfWithSignatureField("Sig", new PDRectangle(50, 50, 300, 80), true)))
        .isEqualTo(VisibleDocumentTimestamps.Result.NONE);
  }

  @Test
  void tooManyAnnotationsToCheckAreReportedInsteadOfPassing() throws IOException {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PDPage page = new PDPage();
      document.addPage(page);
      COSArray annotations = new COSArray();
      for (int i = 0; i <= VisibleDocumentTimestamps.MAX_ITEMS; i++) {
        annotations.add(new COSDictionary());
      }
      page.getCOSObject().setItem(COSName.ANNOTS, annotations);
      document.save(out);

      assertThat(check(out.toByteArray())).isEqualTo(VisibleDocumentTimestamps.Result.INCOMPLETE);
    }
  }
}
