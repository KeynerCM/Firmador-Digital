package io.github.keynercm.firmador.adapter.dss;

import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;

/**
 * Detecta sellos de tiempo de documento con superficie visible.
 *
 * <p>Un sello de tiempo de documento ({@code /DocTimeStamp}) no tiene nada que mostrar: su campo
 * debería ser invisible. DSS acepta como cambio permitido agregar uno después de una firma y deja
 * fuera de la comparación visual las anotaciones nuevas, así que un sello con superficie podría
 * tapar contenido firmado sin advertencia (auditoría SEC-A2). Se revisan los campos del formulario
 * y también las anotaciones de cada página, porque un widget puede estar en la página sin figurar
 * en el formulario. Basta la superficie: aunque no tenga apariencia propia ({@code /AP}), un lector
 * puede dibujarle borde y fondo.
 */
final class VisibleDocumentTimestamps {

  /** Resultado de la revisión. */
  enum Result {
    /** Ningún sello de tiempo de documento tiene superficie. */
    NONE,
    /** Alguno tiene superficie. */
    VISIBLE,
    /** El documento tiene demasiados campos o anotaciones para revisarlos todos. */
    INCOMPLETE
  }

  private static final COSName DOC_TIME_STAMP = COSName.getPDFName("DocTimeStamp");
  private static final COSName RFC3161 = COSName.getPDFName("ETSI.RFC3161");

  /** Campos y anotaciones que se revisan como máximo. */
  static final int MAX_ITEMS = 20_000;

  private VisibleDocumentTimestamps() {}

  /**
   * Revisa los sellos de tiempo de documento.
   *
   * @param content bytes del PDF
   * @return si alguno es visible, ninguno o si no se pudo revisar todo
   */
  static Result check(byte[] content) {
    try (PDDocument pdf =
        Loader.loadPDF(content, "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
      int checked = 0;
      PDAcroForm form = pdf.getDocumentCatalog().getAcroForm(null);
      if (form != null) {
        for (PDField field : form.getFieldTree()) {
          if (++checked > MAX_ITEMS) {
            return Result.INCOMPLETE;
          }
          COSDictionary dictionary = field.getCOSObject();
          if (isDocumentTimestamp(dictionary) && anyWidgetHasArea(dictionary)) {
            return Result.VISIBLE;
          }
        }
      }
      for (PDPage page : pdf.getPages()) {
        if (!(page.getCOSObject().getDictionaryObject(COSName.ANNOTS) instanceof COSArray annots)) {
          continue;
        }
        for (COSBase item : annots) {
          if (++checked > MAX_ITEMS) {
            return Result.INCOMPLETE;
          }
          if (resolve(item) instanceof COSDictionary widget
              && hasArea(widget)
              && (isDocumentTimestamp(widget) || parentIsDocumentTimestamp(widget))) {
            return Result.VISIBLE;
          }
        }
      }
      return Result.NONE;
    } catch (IOException | RuntimeException e) {
      // Si PDFBox no puede leer el documento, DSS informará el problema en la validación.
      return Result.NONE;
    }
  }

  /** El campo (o el widget fusionado con él) tiene como valor un sello de tiempo de documento. */
  private static boolean isDocumentTimestamp(COSDictionary field) {
    if (!(field.getDictionaryObject(COSName.V) instanceof COSDictionary value)) {
      return false;
    }
    return DOC_TIME_STAMP.equals(value.getCOSName(COSName.TYPE))
        || RFC3161.equals(value.getCOSName(COSName.SUB_FILTER));
  }

  /** Sigue una referencia indirecta hasta su objeto. */
  private static COSBase resolve(COSBase item) {
    return item instanceof COSObject reference ? reference.getObject() : item;
  }

  private static boolean parentIsDocumentTimestamp(COSDictionary widget) {
    return widget.getDictionaryObject(COSName.PARENT) instanceof COSDictionary parent
        && isDocumentTimestamp(parent);
  }

  /** El campo es su propio widget o alguno de sus hijos tiene superficie. */
  private static boolean anyWidgetHasArea(COSDictionary field) {
    if (hasArea(field)) {
      return true;
    }
    if (field.getDictionaryObject(COSName.KIDS) instanceof COSArray kids) {
      for (COSBase kid : kids) {
        if (resolve(kid) instanceof COSDictionary widget && hasArea(widget)) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean hasArea(COSDictionary annotation) {
    if (!(annotation.getDictionaryObject(COSName.RECT) instanceof COSArray array)
        || array.size() < 4) {
      return false;
    }
    // PDFBox ordena las esquinas, así que un rectángulo invertido también cuenta.
    PDRectangle rectangle = new PDRectangle(array);
    return Math.abs(rectangle.getWidth()) > 0 && Math.abs(rectangle.getHeight()) > 0;
  }
}
