package io.github.keynercm.firmador.adapter.pdfbox;

import static io.github.keynercm.firmador.adapter.pdfbox.Texts.tr;

import io.github.keynercm.firmador.domain.ActiveContent;
import io.github.keynercm.firmador.domain.PdfContentInspector;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/**
 * Busca contenido activo con PDFBox leyendo la estructura del PDF, sin ejecutar nada.
 *
 * <p>Revisa el catálogo (acciones al abrir, árboles de JavaScript y de archivos incrustados, XFA) y
 * las acciones de las páginas y de sus anotaciones. Los recorridos están acotados para que un PDF
 * hostil no cuelgue la revisión.
 */
public final class PdfBoxContentInspector implements PdfContentInspector {

  /** Páginas que se revisan como máximo. */
  static final int MAX_PAGES = 5_000;

  /** Anotaciones por página que se revisan como máximo. */
  static final int MAX_ANNOTATIONS = 2_000;

  /** Acciones encadenadas (/Next) que se siguen como máximo. */
  static final int MAX_CHAINED_ACTIONS = 50;

  private static final COSName XFA = COSName.getPDFName("XFA");

  /** Crea el inspector. */
  public PdfBoxContentInspector() {
    // Sin estado.
  }

  @Override
  public Set<ActiveContent> inspect(PdfDocument document) {
    Objects.requireNonNull(document, "document");
    try (PDDocument pdf =
        Loader.loadPDF(
            document.content(), "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
      Set<ActiveContent> found = EnumSet.noneOf(ActiveContent.class);
      inspectCatalog(pdf.getDocumentCatalog().getCOSObject(), found);
      int pages = 0;
      for (PDPage page : pdf.getPages()) {
        if (++pages > MAX_PAGES) {
          break;
        }
        inspectPage(page.getCOSObject(), found);
      }
      return Collections.unmodifiableSet(found);
    } catch (InvalidPasswordException e) {
      throw new SigningException(
          tr("El documento está protegido con contraseña. Quite la protección antes de firmarlo."),
          e);
    } catch (IOException | RuntimeException e) {
      // PDFBox lanza excepciones de ejecución ante estructuras dañadas (por ejemplo, un árbol de
      // páginas que declara más páginas de las que tiene); se contienen aquí con un mensaje.
      throw new SigningException(tr("No se pudo leer el documento PDF."), e);
    }
  }

  private static void inspectCatalog(COSDictionary catalog, Set<ActiveContent> found) {
    COSDictionary names = dictionary(catalog.getDictionaryObject(COSName.NAMES));
    if (names != null) {
      if (names.containsKey(COSName.JAVA_SCRIPT)) {
        found.add(ActiveContent.JAVASCRIPT);
      }
      if (names.containsKey(COSName.EMBEDDED_FILES)) {
        found.add(ActiveContent.EMBEDDED_FILES);
      }
    }
    inspectAction(catalog.getDictionaryObject(COSName.OPEN_ACTION), found);
    inspectAdditionalActions(catalog, found);
    COSDictionary form = dictionary(catalog.getDictionaryObject(COSName.ACRO_FORM));
    if (form != null && form.containsKey(XFA)) {
      found.add(ActiveContent.XFA_FORMS);
    }
  }

  private static void inspectPage(COSDictionary page, Set<ActiveContent> found) {
    inspectAdditionalActions(page, found);
    if (!(page.getDictionaryObject(COSName.ANNOTS) instanceof COSArray annotations)) {
      return;
    }
    int count = Math.min(annotations.size(), MAX_ANNOTATIONS);
    for (int index = 0; index < count; index++) {
      COSDictionary annotation = dictionary(annotations.getObject(index));
      if (annotation == null) {
        continue;
      }
      if ("FileAttachment".equals(annotation.getNameAsString(COSName.SUBTYPE))) {
        found.add(ActiveContent.EMBEDDED_FILES);
      }
      inspectAction(annotation.getDictionaryObject(COSName.A), found);
      inspectAdditionalActions(annotation, found);
    }
  }

  private static void inspectAdditionalActions(COSDictionary owner, Set<ActiveContent> found) {
    COSDictionary actions = dictionary(owner.getDictionaryObject(COSName.AA));
    if (actions == null) {
      return;
    }
    for (COSName trigger : actions.keySet()) {
      inspectAction(actions.getDictionaryObject(trigger), found);
    }
  }

  /** Clasifica una acción y las que se encadenan con /Next. */
  private static void inspectAction(COSBase value, Set<ActiveContent> found) {
    COSBase current = value;
    for (int step = 0; step < MAX_CHAINED_ACTIONS && current != null; step++) {
      COSDictionary action = dictionary(current);
      if (action == null) {
        if (current instanceof COSArray array && array.size() > 0) {
          current = array.getObject(0);
          continue;
        }
        return;
      }
      String type = action.getNameAsString(COSName.S);
      if ("JavaScript".equals(type)) {
        found.add(ActiveContent.JAVASCRIPT);
      } else if ("Launch".equals(type)) {
        found.add(ActiveContent.LAUNCH_ACTIONS);
      }
      current = action.getDictionaryObject(COSName.NEXT);
    }
  }

  private static COSDictionary dictionary(COSBase value) {
    return value instanceof COSDictionary dictionary ? dictionary : null;
  }
}
