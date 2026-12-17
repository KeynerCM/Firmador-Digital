package io.github.keynercm.firmador.adapter.pdfbox;

import static io.github.keynercm.firmador.adapter.pdfbox.Texts.tr;

import io.github.keynercm.firmador.domain.ActiveContent;
import io.github.keynercm.firmador.domain.PdfContentInspector;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/**
 * Busca contenido activo con PDFBox leyendo la estructura del PDF, sin ejecutar nada.
 *
 * <p>Recorre todos los objetos que se alcanzan desde el tráiler del documento (catálogo, páginas,
 * anotaciones, campos de formulario, marcadores, árboles de nombres y las acciones encadenadas con
 * {@code /Next}, también cuando son una lista) y clasifica cada diccionario. El recorrido visita
 * cada objeto una sola vez y tiene un tope: si un PDF hostil lo alcanza, el resultado incluye
 * {@link ActiveContent#INCOMPLETE_INSPECTION} en lugar de dar por revisado lo que no se miró.
 */
public final class PdfBoxContentInspector implements PdfContentInspector {

  /** Objetos que se visitan como máximo. */
  static final int MAX_OBJECTS = 1_000_000;

  private static final COSName XFA = COSName.getPDFName("XFA");
  private static final COSName ON_INSTANTIATE = COSName.getPDFName("OnInstantiate");
  private static final COSName OC_PROPERTIES = COSName.getPDFName("OCProperties");
  private static final COSName OCGS = COSName.getPDFName("OCGs");
  private static final COSName REFERENCE = COSName.getPDFName("Ref");
  private static final COSName COLLECTION = COSName.getPDFName("Collection");

  private static final Set<String> EXTERNAL_ACTIONS =
      Set.of("GoToR", "GoToE", "ImportData", "SubmitForm");
  private static final Set<String> MULTIMEDIA_ACTIONS =
      Set.of("Rendition", "Movie", "Sound", "RichMediaExecute");
  private static final Set<String> MULTIMEDIA_ANNOTATIONS =
      Set.of("RichMedia", "3D", "Screen", "Movie", "Sound");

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
      if (!walk(pdf.getDocument().getTrailer(), found, MAX_OBJECTS)) {
        found.add(ActiveContent.INCOMPLETE_INSPECTION);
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

  /**
   * Recorre la estructura desde un objeto y clasifica cada diccionario.
   *
   * @param root objeto inicial
   * @param found contenido activo encontrado
   * @param maxObjects objetos que se visitan como máximo
   * @return si se recorrió todo; falso si se alcanzó el tope
   */
  static boolean walk(COSBase root, Set<ActiveContent> found, int maxObjects) {
    Set<COSBase> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    Deque<COSBase> pending = new ArrayDeque<>();
    pending.push(root);
    int remaining = maxObjects;
    while (!pending.isEmpty()) {
      COSBase node = pending.pop();
      if (node instanceof COSObject reference) {
        node = reference.getObject();
      }
      if (node == null || !visited.add(node)) {
        continue;
      }
      if (--remaining < 0) {
        return false;
      }
      if (node instanceof COSDictionary dictionary) {
        classify(dictionary, found);
        for (COSBase value : dictionary.getValues()) {
          push(pending, value);
        }
      } else if (node instanceof COSArray array) {
        for (COSBase value : array) {
          push(pending, value);
        }
      }
    }
    return true;
  }

  /**
   * Encola solo lo que puede contener diccionarios: los números, nombres y textos no se recorren ni
   * cuentan para el tope. Las listas de PDFBox pueden tener posiciones vacías.
   */
  private static void push(Deque<COSBase> pending, COSBase value) {
    if (value instanceof COSDictionary || value instanceof COSArray || value instanceof COSObject) {
      pending.push(value);
    }
  }

  private static void classify(COSDictionary dictionary, Set<ActiveContent> found) {
    // Set.of no admite consultar por null: sin /S o /Subtype se compara con texto vacío.
    String action = Objects.requireNonNullElse(dictionary.getNameAsString(COSName.S), "");
    if ("JavaScript".equals(action)
        || dictionary.containsKey(COSName.JS)
        || dictionary.containsKey(ON_INSTANTIATE)) {
      found.add(ActiveContent.JAVASCRIPT);
    }
    if ("Launch".equals(action)) {
      found.add(ActiveContent.LAUNCH_ACTIONS);
    }
    String type = Objects.requireNonNullElse(dictionary.getNameAsString(COSName.TYPE), "");
    if (EXTERNAL_ACTIONS.contains(action)
        || (dictionary instanceof COSStream && dictionary.containsKey(COSName.F))
        || dictionary.containsKey(REFERENCE)
        || ("Filespec".equals(type) && !dictionary.containsKey(COSName.EF))) {
      // Un flujo con /F toma sus datos de un archivo externo; un XObject con /Ref muestra una
      // página de otro documento; una especificación de archivo sin /EF apunta a un archivo
      // externo (por ejemplo, un archivo asociado /AF).
      found.add(ActiveContent.EXTERNAL_ACTIONS);
    }
    String subtype = Objects.requireNonNullElse(dictionary.getNameAsString(COSName.SUBTYPE), "");
    if (MULTIMEDIA_ACTIONS.contains(action) || MULTIMEDIA_ANNOTATIONS.contains(subtype)) {
      found.add(ActiveContent.MULTIMEDIA);
    }
    if ("FileAttachment".equals(subtype)
        || dictionary.containsKey(COSName.EF)
        || dictionary.containsKey(COLLECTION)) {
      // /Collection convierte el PDF en un portafolio, que muestra sus archivos en lugar del
      // documento.
      found.add(ActiveContent.EMBEDDED_FILES);
    }
    if (dictionary.containsKey(XFA)) {
      found.add(ActiveContent.XFA_FORMS);
    }
    boolean layers =
        dictionary.getDictionaryObject(OC_PROPERTIES) instanceof COSDictionary properties
            && properties.getDictionaryObject(OCGS) instanceof COSArray groups
            && groups.size() > 0;
    if (layers || "Hide".equals(action) || "SetOCGState".equals(action)) {
      // /Hide y /SetOCGState muestran u ocultan partes del documento, igual que las capas.
      found.add(ActiveContent.OPTIONAL_CONTENT);
    }
  }
}
