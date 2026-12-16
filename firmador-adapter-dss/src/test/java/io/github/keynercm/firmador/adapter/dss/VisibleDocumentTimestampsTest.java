package io.github.keynercm.firmador.adapter.dss;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.cos.COSDictionary;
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
      form.setFields(List.of(field));
      document.save(out);
      return out.toByteArray();
    }
  }

  @Test
  void aDocumentTimestampWithAVisibleAppearanceIsDetected() throws IOException {
    assertThat(
            VisibleDocumentTimestamps.present(
                pdfWithSignatureField("DocTimeStamp", new PDRectangle(50, 50, 300, 80), true)))
        .isTrue();
  }

  @Test
  void anInvisibleDocumentTimestampOrAVisibleSignatureIsNormal() throws IOException {
    assertThat(
            VisibleDocumentTimestamps.present(
                pdfWithSignatureField("DocTimeStamp", new PDRectangle(0, 0, 0, 0), true)))
        .isFalse();
    assertThat(
            VisibleDocumentTimestamps.present(
                pdfWithSignatureField("DocTimeStamp", new PDRectangle(50, 50, 300, 80), false)))
        .isFalse();
    assertThat(
            VisibleDocumentTimestamps.present(
                pdfWithSignatureField("Sig", new PDRectangle(50, 50, 300, 80), true)))
        .isFalse();
  }
}
