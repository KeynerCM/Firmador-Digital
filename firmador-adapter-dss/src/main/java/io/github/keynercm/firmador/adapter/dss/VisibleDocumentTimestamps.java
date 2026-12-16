package io.github.keynercm.firmador.adapter.dss;

import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;

/**
 * Detecta sellos de tiempo de documento con apariencia visible.
 *
 * <p>Un sello de tiempo de documento ({@code /DocTimeStamp}) no tiene nada que mostrar: su campo
 * debería ser invisible. DSS acepta como cambio permitido agregar uno después de una firma y deja
 * fuera de la comparación visual las anotaciones nuevas, así que un sello con apariencia podría
 * tapar contenido firmado sin advertencia (auditoría SEC-A2).
 */
final class VisibleDocumentTimestamps {

  private static final COSName DOC_TIME_STAMP = COSName.getPDFName("DocTimeStamp");
  private static final COSName RFC3161 = COSName.getPDFName("ETSI.RFC3161");

  /** Campos de firma que se revisan como máximo. */
  static final int MAX_FIELDS = 2_000;

  private VisibleDocumentTimestamps() {}

  /**
   * Indica si algún sello de tiempo de documento tiene un rectángulo con superficie y apariencia.
   *
   * @param content bytes del PDF
   * @return {@code true} si hay alguno visible
   */
  static boolean present(byte[] content) {
    try (PDDocument pdf =
        Loader.loadPDF(content, "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
      PDAcroForm form = pdf.getDocumentCatalog().getAcroForm(null);
      if (form == null) {
        return false;
      }
      int checked = 0;
      for (PDField field : form.getFieldTree()) {
        if (++checked > MAX_FIELDS) {
          return false;
        }
        if (field instanceof PDSignatureField signature
            && isDocumentTimestamp(signature.getCOSObject().getDictionaryObject(COSName.V))
            && signature.getWidgets().stream()
                .anyMatch(widget ->
                    hasArea(widget.getRectangle())
                        && widget.getCOSObject().containsKey(COSName.AP))) {
          return true;
        }
      }
      return false;
    } catch (IOException | RuntimeException e) {
      // Si PDFBox no puede leer el documento, DSS informará el problema en la validación.
      return false;
    }
  }

  private static boolean isDocumentTimestamp(COSBase value) {
    if (!(value instanceof COSDictionary dictionary)) {
      return false;
    }
    return DOC_TIME_STAMP.equals(dictionary.getCOSName(COSName.TYPE))
        || RFC3161.equals(dictionary.getCOSName(COSName.SUB_FILTER));
  }

  private static boolean hasArea(PDRectangle rectangle) {
    return rectangle != null && rectangle.getWidth() > 0 && rectangle.getHeight() > 0;
  }
}
